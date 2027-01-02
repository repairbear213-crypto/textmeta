package com.repair.textmeta.api;

import net.minecraft.ChatFormatting;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.collect.MapMaker;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 他Modから使う公開API(サーバー/クライアント両方で安全に呼べる)。 */
public final class TextMetaApi {
    private static final int MAX_DEPTH = 32, MAX_ARGS = 32;
    private static final char SENTINEL = '\uE000';
    private static final Pattern FORMAT = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");

    private static final Cache<String, Component> PARSE_CACHE = CacheBuilder.newBuilder().maximumSize(256).build();
    /** 変換済み(=二重解釈しない)ノード。弱参照・同一性比較。 */
    private static final Set<Component> DONE = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());
    private static final Map<String, Boolean> MARKUP_KEYS =
            CacheBuilder.newBuilder().maximumSize(8192).<String, Boolean>build().asMap();   // 上限を超えたら使っていないものから捨てる
    private static volatile Language markupLang;
    private static volatile Map<String, TextMeta> keyStyles = Map.of();
    private static volatile List<KeyPattern> keyPatterns = List.of();
    /** "@advancement:..." の定義(実績の種類ごとの一括指定)があるか。無ければ実績の判定を省く。 */
    private static volatile boolean advancementStyles;
    /** ワイルドカードの照合結果の記憶(翻訳キー → TextMeta / NONE)。定義の再読み込みで破棄。 */
    private static final Map<String, Object> KEY_CACHE =
            CacheBuilder.newBuilder().maximumSize(8192).<String, Object>build().asMap();   // 上限を超えたら使っていないものから捨てる
    private static final Object NONE = new Object();

    /** "item.minecraft.netherite_*" のようなワイルドカードの翻訳キー定義。* は任意の文字列、? は任意の1文字。 */
    private record KeyPattern(String source, Pattern regex, TextMeta meta, int literal) {}

    /** 一致したキーごとに中身が変わるワイルドカード定義("@copy:" の * 引き継ぎ)。 */
    private static volatile Map<String, Function<String, TextMeta>> dynamicStyles = Map.of();

    // ---------------------------------------------------------------- ボスバー
    /** "翻訳キー[bossbar=色]" か "翻訳キー[health<割合]" の形の定義。 */
    private static final Pattern BOSS_KEY =
            
            Pattern.compile("(.+)\\[(?:bossbar=(pink|blue|red|green|yellow|purple|white)|health<([0-9]{1,3}))\\]");
    /** color が null なら残り体力の条件(below % 未満)。 */
    private record BossPattern(@Nullable String color, int below, Pattern base, String source, TextMeta meta, int literal) {}
    private static volatile List<BossPattern> bossPatterns = List.of();
    private static final Map<UUID, TextMeta> BOSS_OVERRIDES = new ConcurrentHashMap<>();
    private static volatile int generation;
    private static volatile Thread forcedThread;
    private static String forcedKey;
    private static TextMeta forcedMeta;

    /**
     * client_side 専用。指定した UUID のボスバーの名前に装飾を付ける(条件指定より優先)。
     * style は key_styles と同じ書き方("color=red,fx=shake" など)。null で解除する。
     * サーバーから退出すると、すべて解除される。
     *
     * @return style を解釈できなければ false
     */
    public static boolean setBossBarStyle(UUID bossBar, @Nullable String style) {
        TextMeta meta = null;
        if (style != null) {
            meta = TextMetaParser.parseMeta(style, true);
            if (meta == null) return false;
        }
        if (meta == null) BOSS_OVERRIDES.remove(bossBar);
        else BOSS_OVERRIDES.put(bossBar, meta);
        generation++;
        return true;
    }

    public static void clearBossBarStyles() {
        BOSS_OVERRIDES.clear();
        generation++;
    }

    /** 定義や API の指定が変わるたびに増える(組み立て直しの判定用)。 */
    public static int styleGeneration() { return generation; }

    /**
     * ボスバーの名前。API の指定か、色の条件に当てはまる定義があれば、それを適用した新しい Component を返す。
     * どちらも無ければ name をそのまま返す。
     */
    public static Component bossBarName(Component name, UUID bossBar, String color, float health) {
        TextMeta meta = BOSS_OVERRIDES.get(bossBar);
        boolean fromApi = meta != null;
        String key = name.getContents() instanceof TranslatableContents tc ? tc.getKey() : null;
        if (meta == null && key != null) {
            for (BossPattern p : bossPatterns) {
                boolean met = p.color() == null ? health < p.below() : p.color().equals(color);
                if (!met || !p.base().matcher(key).matches()) continue;
                String full = key + (p.color() == null ? "[health<" + p.below() + "]" : "[bossbar=" + color + "]");
                Function<String, TextMeta> dynamic = dynamicStyles.get(p.source());
                TextMeta found = dynamic == null ? p.meta() : dynamic.apply(full);
                if (found != null) meta = found;
            }
        }
        if (meta == null) return name;
        if (key != null) {
            forcedKey = key;
            forcedMeta = meta;
            forcedThread = Thread.currentThread();
            try {
                return transform(name);
            } finally {
                forcedThread = null;
                forcedKey = null;
                forcedMeta = null;
            }
        }
        if (!fromApi) return name;
        // 翻訳キーの無い名前は、外側に装飾を載せる
        MutableComponent out = Component.empty().setStyle(meta.toStyle());
        out.append(transform(name));
        DONE.add(out);
        return out;
    }

    /** タグの更新で、分類に従うワイルドカード定義の結果が変わることがある。 */
    public static void invalidateKeyCache() {
        KEY_CACHE.clear();
        invalidateResults();
    }

    /** ワイルドカード定義 p をキーに適用するときのメタデータ。適用できなければ null。 */
    @Nullable
    private static TextMeta patternMeta(KeyPattern p, String key) {
        Function<String, TextMeta> f = dynamicStyles.get(p.source());
        return f == null ? p.meta() : f.apply(key);
    }

    /** key_styles の "!パターン" による除外。only が null ならすべてのワイルドカード・実績の種類の指定から外し、指定があればそのワイルドカードだけから外す。 */
    private record Exclusion(Pattern regex, @Nullable String only) {}
    private static volatile List<Exclusion> keyExclusions = List.of();

    private TextMetaApi() {}

    // ---------------------------------------------------------------- 生成
    /** マークアップ文字列を Component に変換。独自要素の無い部分は完全に vanilla のまま。 */
    public static MutableComponent parse(String markup) {
        MutableComponent root = Component.empty();
        for (TextMetaParser.Span s : TextMetaParser.parse(markup)) {
            root.append(literal(s.text(), s.layers()));
        }
        DONE.add(root);
        return root;
    }

    public static MutableComponent literal(String text, @Nullable TextMeta meta) {
        return literal(text, meta == null ? List.<TextMeta>of() : List.of(meta));
    }

    /**
     * 1つの文字列に、複数のレイヤ(外側→内側)を重ねて適用した Component を作る。
     * 色・装飾・フォントは内側が優先して合成し、size/ruby/演出はレイヤのスタックとして保持する。
     */
    public static MutableComponent literal(String text, List<TextMeta> layers) {
        layers = TextMeta.expandAll(layers);          // fx_add を別レイヤに展開
        Style st = Style.EMPTY;
        List<TextMeta> custom = null;
        for (TextMeta m : layers) {
            if (m.needsBase() && m.base() == null) m = m.withBase(text);
            st = m.vanillaStyle().applyTo(st);
            if (m.needsCustomRender()) {
                if (custom == null) custom = new ArrayList<>();
                custom.add(m);
            }
        }
        if (custom != null) st = st.withInsertion(TextMetaCodec.encodeStack(custom));
        MutableComponent c = Component.literal(text);
        if (st != Style.EMPTY) c.setStyle(st);
        DONE.add(c);
        return c;
    }

    /** Style に掛かっている独自レイヤ(外側→内側)。無ければ null。 */
    @Nullable
    public static TextMeta[] layers(Style style) {
        return TextMetaCodec.decodeStack(style.getInsertion());
    }

    /** Component にルビ付きの文字が含まれるか。 */
    public static boolean hasRuby(Component c) {
        return c.visit((style, text) -> {
            TextMeta[] st = TextMetaCodec.decodeStack(style.getInsertion());
            if (st != null) for (TextMeta m : st) if (m.ruby() != null) return Optional.of(Boolean.TRUE);
            return Optional.<Boolean>empty();
        }, Style.EMPTY).isPresent();
    }

    /** プレイヤー入力などをマークアップとして解釈させたくない場合のエスケープ。 */
    public static String escape(String plain) {
        StringBuilder sb = new StringBuilder(plain.length() + 4);
        for (int i = 0; i < plain.length(); i++) {
            char c = plain.charAt(i);
            if (c == '\\' || c == '{' || c == '<') sb.append('\\');
            sb.append(c);
        }
        return sb.toString();
    }

    /** 定義(リソース)が変わったときに、解釈結果のキャッシュを破棄する。 */
    public static void clearCaches() {
        invalidateResults();
        LOGGED.clear();
        PARSE_CACHE.invalidateAll();
        MARKUP_KEYS.clear();
    }

    /**
     * 既存の Component の文字に、演出を重ねる。body は {{…}…} の後半と同じ書式(例: "fx=wave,color=gold")、名前付きスタイルも書ける。
     * 内側の Component が自分で持っている色・太字などはそのまま残る。内側が別の用途の insertion(エンティティの UUID など)を
     * すでに持っている部分には、演出は付かない(その場合は文字を TextMetaApi.parse / styled で組み立てる)。
     */
    public static MutableComponent withMeta(Component c, String body) {
        TextMeta m = TextMetaParser.parseMeta(body, true);
        return m == null ? MutableComponent.create(net.minecraft.network.chat.contents.PlainTextContents.EMPTY).append(c) : withMeta(c, m);
    }

    /** 既存の Component の文字に、演出(メタデータ)を重ねる。 */
    public static MutableComponent withMeta(Component c, TextMeta meta) {
        MutableComponent out = MutableComponent.create(net.minecraft.network.chat.contents.PlainTextContents.EMPTY);
        out.setStyle(meta.toStyle());
        out.append(c);
        return out;
    }

    /** 文字列 text に、演出を付けた Component を作る(text の中の {{ }} は解釈されず、そのままの文字になる)。 */
    public static MutableComponent styled(String text, String body) {
        return withMeta(Component.literal(text), body);
    }

    /**
     * 翻訳キー → メタデータ(リソースの key_styles から読み込まれる)。
     * キーに * や ? を含むものはワイルドカードとして扱う。完全一致が優先で、ワイルドカードどうしは
     * 固定部分(* ? 以外)が長いほうが優先、同じなら後に定義したほうが優先。
     */
    public static void setKeyStyles(Map<String, TextMeta> map) { setKeyStyles(map, List.of()); }

    /**
     * @param exclusions 除外の一覧。各要素は {パターン, 対象のワイルドカード(無ければ null か空)}。
     *                   パターンに一致するキーは、(対象のワイルドカードの、または全部の)ワイルドカードと実績の種類の指定から外れる。完全一致の定義は残る
     */
    public static void setKeyStyles(Map<String, TextMeta> map, List<String[]> exclusions) {
        setKeyStyles(map, exclusions, Map.of());
    }

    /** @param dynamic map 内のワイルドカードのうち、一致したキーごとにメタデータを作るもの(結果はキーごとに記憶する) */
    public static void setKeyStyles(Map<String, TextMeta> map, List<String[]> exclusions,
                                    Map<String, Function<String, TextMeta>> dynamic) {
        dynamicStyles = Map.copyOf(dynamic);
        List<Exclusion> ex = new ArrayList<>();
        for (String[] e : exclusions) {
            String only = e.length > 1 && e[1] != null && !e[1].isBlank() ? e[1].trim() : null;
            ex.add(new Exclusion(compileKey(e[0]), only));
        }
        keyExclusions = List.copyOf(ex);
        Map<String, TextMeta> exact = new java.util.HashMap<>();
        List<KeyPattern> pats = new ArrayList<>();
        List<BossPattern> boss = new ArrayList<>();
        for (Map.Entry<String, TextMeta> e : map.entrySet()) {
            String k = e.getKey();
            Matcher cond = BOSS_KEY.matcher(k);
            if (cond.matches()) {                       // 条件付きの定義は、通常の指定とは別に持つ
                String base = cond.group(1);
                int fixed = base.length();
                if (base.indexOf('*') >= 0 || base.indexOf('?') >= 0) fixed = base.replace("*", "").replace("?", "").length();
                else fixed = Integer.MAX_VALUE;         // 完全一致を最優先
                int below = cond.group(3) == null ? 0 : Integer.parseInt(cond.group(3));
                boss.add(new BossPattern(cond.group(2), below, compileKey(base), k, e.getValue(), fixed));
                continue;
            }
            if (k.indexOf('*') < 0 && k.indexOf('?') < 0) { exact.put(k, e.getValue()); continue; }
            int literal = 0;
            for (int i = 0; i < k.length(); i++) if (k.charAt(i) != '*' && k.charAt(i) != '?') literal++;
            pats.add(new KeyPattern(k, compileKey(k), e.getValue(), literal));
        }
        // 優先度の低い順(固定部分が短い順。同じなら定義順のまま)に並べ、最後に一致したものを採用する
        pats.sort((a, b) -> Integer.compare(a.literal(), b.literal()));
        keyStyles = Map.copyOf(exact);
        keyPatterns = List.copyOf(pats);
        // 後ろほど優先: キーが具体的なもの → 体力の条件は色より後 → 体力の値が小さいもの
        boss.sort(java.util.Comparator.<BossPattern>comparingInt(BossPattern::literal)
                .thenComparingInt(p -> p.color() == null ? 1 : 0)
                .thenComparingInt(p -> -p.below()));
        bossPatterns = List.copyOf(boss);
        generation++;
        invalidateResults();
        LOGGED.clear();
        boolean adv = false;
        for (String k : exact.keySet()) if (k.startsWith("@advancement:")) { adv = true; break; }
        advancementStyles = adv;
        CategoryStyles.set(map.keySet());       // 定義順のまま渡す
        KEY_CACHE.clear();
    }

    /** "*" 任意の文字列、"?" 任意の1文字を含むキーの書き方を、正規表現にする。 */
    private static Pattern compileKey(String k) {
        StringBuilder re = new StringBuilder();
        StringBuilder lit = new StringBuilder();
        for (int i = 0; i < k.length(); i++) {
            char ch = k.charAt(i);
            if (ch == '*' || ch == '?') {
                if (lit.length() > 0) { re.append(Pattern.quote(lit.toString())); lit.setLength(0); }
                re.append(ch == '*' ? ".*" : ".");
            } else lit.append(ch);
        }
        if (lit.length() > 0) re.append(Pattern.quote(lit.toString()));
        return Pattern.compile(re.toString());
    }

    private static boolean excluded(@Nullable String patternSource, String key) {
        for (Exclusion e : keyExclusions) {
            if ((e.only() == null || e.only().equals(patternSource)) && e.regex().matcher(key).matches()) return true;
        }
        return false;
    }

    /** 翻訳キーに掛かる定義。完全一致、なければワイルドカード。無ければ null。 */
    @Nullable
    /** デバッグ用のログを出すか(ClientConfig の debugLog)。 */
    public static volatile boolean debugLog;
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final Set<String> LOGGED = Collections.newSetFromMap(
            CacheBuilder.newBuilder().maximumSize(8192).<String, Boolean>build().asMap());

    private static TextMeta keyStyle(String key) {
        TextMeta m = findKeyStyle(key);
        if (debugLog && m != null && LOGGED.add(key)) {
            LOGGER.info("[textmeta] key '{}' uses the style of '{}'", key, matchedDefinition(key));
        }
        return m;
    }

    private static TextMeta findKeyStyle(String key) {
        // ボスバー名の組み立て中だけ、そのキーの定義を差し替える(他のスレッドには影響しない)
        if (forcedThread == Thread.currentThread() && key.equals(forcedKey)) return forcedMeta;
        TextMeta m = keyStyles.get(key);
        if (m != null) return m;
        List<KeyPattern> pats = keyPatterns;
        if (!pats.isEmpty()) {
            Object c = KEY_CACHE.get(key);
            if (c != null) {
                if (c != NONE) return (TextMeta) c;
            } else {
                TextMeta found = null;
                for (KeyPattern p : pats) {
                    if (!p.regex().matcher(key).matches() || excluded(p.source(), key)) continue;
                    TextMeta pm = patternMeta(p, key);
                    if (pm != null) found = pm;
                }
                KEY_CACHE.put(key, found == null ? NONE : found);
                if (found != null) return found;
            }
        }
        // 分類での一括指定(個別のキーとワイルドカードより後)
        String selector = CategoryStyles.match(key);
        if (selector != null && !excluded(null, key)) {
            m = keyStyles.get(selector);
            if (m != null) return m;
        }
        // 実績の種類ごとの一括指定。実績の表示情報は後から届くので、結果は記憶しない
        if (advancementStyles && !excluded(null, key)) {
            String t = AdvancementTypes.titleType(key);
            if (t != null) {
                m = keyStyles.get("@advancement:" + t);
                if (m != null) return m;
            }
            t = AdvancementTypes.descriptionType(key);
            if (t != null) return keyStyles.get("@advancement:" + t + ":description");
        }
        return null;
    }

    // ---------------------------------------------------------------- 変換
    /**
     * Component ツリー内の次のものをマークアップとして解釈した新しいツリーを返す。該当が無ければ同一インスタンス。
     *  - リテラル文字列/翻訳引数の文字列に含まれる {{...}...}
     *  - 翻訳キーの訳文(lang)に含まれる {{...}...}(%s の引数は Component のまま差し込む)
     *  - key_styles.json に登録された翻訳キー(訳文全体にメタデータを付与)
     */
    public static Component transform(Component c) {
        return sub(c, 0);
    }

    /** 組み立てた結果。元の内容(hash)、定義の世代、言語が同じ間だけ使い回す。 */
    private record Result(int hash, int generation, Language language, Component value) {}

    private static final ConcurrentMap<Component, Result> RESULTS = new MapMaker().weakKeys().makeMap();
    private static volatile int resultGeneration;

    /** 定義やタグが変わったら、組み立て直す。 */
    static void invalidateResults() {
        resultGeneration++;
        RESULTS.clear();
    }

    /**
     * 描画と幅の計算に使う {@link #transform}。毎回組み直さず結果を使い回す。
     * 返した Component は共有されるので、呼び出し側で書き換えないこと。
     */
    public static Component transformForRender(Component c) {
        // ボスバー名の組み立て中と、後から情報が届く実績の分類指定は、記憶しない
        if (forcedThread == Thread.currentThread() || advancementStyles) return transform(c);
        int hash = c.hashCode();
        int generation = resultGeneration;
        Language language = Language.getInstance();
        Result r = RESULTS.get(c);
        if (r != null && r.hash() == hash && r.generation() == generation && r.language() == language) return r.value();
        Component out = transform(c);
        if (out != c) RESULTS.put(c, new Result(hash, generation, language, out));
        return out;
    }

    private static final Pattern COLOR_CODE = Pattern.compile("(?i)\u00a7[0-9A-F]");

    /**
     * 元の色を消して表示する mod(Jade など)向け。翻訳キーが失われる前に定義を適用し、
     * textmeta が指定した色は残して、それ以外の色を消した Component を返す。演出の対象でなければ null。
     */
    @Nullable
    public static MutableComponent recolorless(Component c) {
        boolean[] ours = {false};
        Component plain = uncolored(c, 0, ours);
        Component styled = transform(plain);
        if (styled == plain && !ours[0]) return null;
        MutableComponent out = Component.empty();
        styled.visit((style, text) -> {
            if (!text.isEmpty()) {
                MutableComponent part = Component.literal(COLOR_CODE.matcher(text).replaceAll("")).setStyle(style);
                DONE.add(part);
                out.append(part);
            }
            return Optional.empty();
        }, Style.EMPTY);
        DONE.add(out);
        return out;
    }

    private static Component uncolored(Component c, int depth, boolean[] ours) {
        // すでに演出が適用されている部分は、色を含めてそのまま使う
        if (isOurs(c)) { ours[0] = true; return c; }
        ComponentContents ct = c.getContents();
        if (depth > MAX_DEPTH || (ct instanceof PlainTextContents.LiteralContents && DONE.contains(c))) return c;
        if (ct instanceof TranslatableContents tc) {
            Object[] args = tc.getArgs().clone();
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Component ac) args[i] = uncolored(ac, depth + 1, ours);
            }
            ct = new TranslatableContents(tc.getKey(), tc.getFallback(), args);
        }
        MutableComponent res = MutableComponent.create(ct);
        res.setStyle(c.getStyle().withColor((net.minecraft.network.chat.TextColor) null));
        for (Component sib : c.getSiblings()) res.append(uncolored(sib, depth + 1, ours));
        return res;
    }

    /** 翻訳キーに適用される定義の名前(完全一致のキー、またはワイルドカード)。無ければ null。確認コマンド用。 */
    @Nullable
    public static String matchedDefinition(String key) {
        if (keyStyles.containsKey(key)) return key;
        String found = null;
        for (KeyPattern p : keyPatterns) {
            if (p.regex().matcher(key).matches() && !excluded(p.source(), key) && patternMeta(p, key) != null) found = p.source();
        }
        if (found != null || excluded(null, key)) return found;
        String selector = CategoryStyles.match(key);
        if (selector != null) return selector;
        if (!advancementStyles) return null;
        String t = AdvancementTypes.titleType(key);
        if (t != null && keyStyles.containsKey("@advancement:" + t)) return "@advancement:" + t;
        t = AdvancementTypes.descriptionType(key);
        String d = "@advancement:" + t + ":description";
        return t != null && keyStyles.containsKey(d) ? d : null;
    }

    private static Component sub(Component c, int depth) {
        return containsMarkup(c, depth) ? rebuild(c, depth) : c;
    }

    /** このコンポーネント自身が、すでに textmeta の演出の情報(insertion)を持っているか。 */
    private static boolean isOurs(Component c) {
        String ins = c.getStyle().getInsertion();
        return ins != null && ins.startsWith(TextMetaCodec.PREFIX);
    }

    private static boolean ownMarkup(Component c, ComponentContents ct) {
        if (ct instanceof PlainTextContents.LiteralContents lit) {
            if (DONE.contains(c)) return false;
            String t = lit.text();
            if (TextMetaParser.hasMarkup(t)) return true;
            // 文字の内容で演出を決めるルール(text_rules)。すでに演出の情報を持つ断片は、二重に処理しない
            return !TextRules.isEmpty() && !isOurs(c) && TextRules.matches(t);
        }
        if (ct instanceof TranslatableContents tc) {
            return (keyStyle(tc.getKey()) != null || templateHasMarkup(tc) || TextRules.hasKeyRules(tc.getKey())) && !DONE.contains(c);
        }
        return false;
    }

    private static boolean containsMarkup(Component c, int depth) {
        if (depth > MAX_DEPTH) return false;
        ComponentContents ct = c.getContents();
        if (ownMarkup(c, ct)) return true;
        if (ct instanceof TranslatableContents tc) {
            for (Object a : tc.getArgs()) {
                if (a instanceof Component ac) { if (containsMarkup(ac, depth + 1)) return true; }
                else if (a instanceof String s && TextMetaParser.hasMarkup(s)) return true;
            }
        }
        for (Component sib : c.getSiblings()) {
            if (containsMarkup(sib, depth + 1)) return true;
        }
        return false;
    }

    private static Component rebuild(Component c, int depth) {
        if (depth > MAX_DEPTH) return c;
        ComponentContents ct = c.getContents();
        boolean own = ownMarkup(c, ct);
        Style style = c.getStyle();
        MutableComponent res;

        if (ct instanceof PlainTextContents.LiteralContents lit && own) {
            res = MutableComponent.create(net.minecraft.network.chat.contents.PlainTextContents.EMPTY);
            String src = TextMetaParser.hasMarkup(lit.text()) ? lit.text() : TextRules.toMarkup(lit.text());
            res.append(parseCached(src != null ? src : lit.text()));
        } else if (ct instanceof TranslatableContents tc) {
            Object[] args = tc.getArgs();
            Object[] na = new Object[args.length];
            boolean changed = false;
            for (int i = 0; i < args.length; i++) {
                Object a = args[i];
                if (a instanceof Component ac) {
                    Component t = sub(ac, depth + 1);
                    changed |= t != ac;
                    na[i] = t;
                } else if (a instanceof String s && TextMetaParser.hasMarkup(s)) {
                    na[i] = parseCached(s);
                    changed = true;
                } else {
                    na[i] = a;
                }
            }
            TextMeta km = own ? keyStyle(tc.getKey()) : null;
            // legacy=ignore: 訳文の § コードを取り除いて、キー定義の色と装飾を使う
            boolean strip = km != null && "ignore".equals(km.extras().get("legacy"));
            if (strip) {
                for (int i = 0; i < na.length; i++) {
                    if (na[i] instanceof String s && s.indexOf('\u00a7') >= 0) {
                        na[i] = ChatFormatting.stripFormatting(s);
                        changed = true;
                    }
                }
                strip = template(Language.getInstance(), tc).indexOf('\u00a7') >= 0;
            }
            MutableComponent templ = own && templateHasMarkup(tc) ? fromTemplate(tc, na, strip) : null;
            if (templ == null && own && TextRules.hasKeyRules(tc.getKey()) && !templateHasMarkup(tc)) {
                templ = fromKeyRules(tc, na, km == null ? null : km.toStyle().getInsertion(), strip);
            }
            if (templ == null && strip) templ = fromTemplate(tc, na, true);
            if (templ != null) {
                res = MutableComponent.create(net.minecraft.network.chat.contents.PlainTextContents.EMPTY);
                res.append(templ);
            } else {
                res = MutableComponent.create(changed ? new TranslatableContents(tc.getKey(), tc.getFallback(), na) : tc);
            }
            if (km != null) {
                boolean all = "all".equals(km.extras().get("scope"));   // scope=all: 付け足しにも演出を掛ける
                Style ks = km.toStyle();
                Style explicit = style;
                style = style.applyTo(ks);                          // 明示スタイルを優先し、足りない部分をキー定義で補う
                // force_color が付いていれば、元の色(レアリティ色や灰色の説明文など)よりもキー定義の色を優先する
                if (km.forceColor() && ks.getColor() != null) style = style.withColor(ks.getColor());
                String foreign = explicit.getInsertion();
                if (ks.getInsertion() != null && foreign != null && !foreign.startsWith(TextMetaCodec.PREFIX)) {
                    // エンティティ名などは、同じ insertion 欄に別の用途の値(UUID)を入れている。上書きされて演出が消えないよう、
                    // 外側は元の Style(UUID・ホバーなど)のままにして、演出の情報を持つ Style は内側のコンポーネントに載せる
                    style = style.withInsertion(ks.getInsertion());
                    res.setStyle(style);
                    MutableComponent outer = MutableComponent.create(net.minecraft.network.chat.contents.PlainTextContents.EMPTY);
                    outer.setStyle(explicit);
                    outer.append(res);
                    for (Component sib : c.getSiblings()) (all ? res : outer).append(sub(sib, depth + 1));
                    DONE.add(res);
                    DONE.add(outer);
                    return outer;
                }
                if (!all && !c.getSiblings().isEmpty()) {
                    // 後ろに付け足された文(例: ワールド選択の「ゲームモード, チート, バージョン」)にまで、
                    // このキーの演出が及ばないようにする。演出は翻訳文だけに載せ、付け足しは元のスタイルのまま外側に並べる
                    res.setStyle(style);
                    MutableComponent outer = MutableComponent.create(net.minecraft.network.chat.contents.PlainTextContents.EMPTY);
                    outer.setStyle(explicit);
                    outer.append(res);
                    for (Component sib : c.getSiblings()) outer.append(sub(sib, depth + 1));
                    DONE.add(res);
                    DONE.add(outer);
                    return outer;
                }
            }
        } else {
            res = MutableComponent.create(ct);
        }
        res.setStyle(style);
        for (Component sib : c.getSiblings()) res.append(sub(sib, depth + 1));
        DONE.add(res);
        return res;
    }

    // ---------------------------------------------------------------- 翻訳テンプレート
    private static String template(Language lang, TranslatableContents tc) {
        return tc.getFallback() != null ? lang.getOrDefault(tc.getKey(), tc.getFallback()) : lang.getOrDefault(tc.getKey());
    }

    private static boolean templateHasMarkup(TranslatableContents tc) {
        Language lang = Language.getInstance();
        if (lang != markupLang) { MARKUP_KEYS.clear(); markupLang = lang; }   // 言語/リソース再読み込みで破棄
        if (tc.getFallback() != null) return TextMetaParser.hasMarkup(template(lang, tc));
        Boolean b = MARKUP_KEYS.get(tc.getKey());
        if (b == null) {
            b = TextMetaParser.hasMarkup(template(lang, tc));
            MARKUP_KEYS.put(tc.getKey(), b);
        }
        return b;
    }

    /** 訳文の %s を私用領域の文字に置き換えてからマークアップ解釈し、後で引数 Component を差し込む。 */
    @Nullable
    private static MutableComponent fromTemplate(TranslatableContents tc, Object[] args, boolean strip) {
        if (args.length > MAX_ARGS) return null;
        String fmt = template(Language.getInstance(), tc);
        if (strip) fmt = ChatFormatting.stripFormatting(fmt);
        Matcher m = FORMAT.matcher(fmt);
        StringBuilder sb = new StringBuilder();
        int last = 0, next = 0;
        try {
            while (m.find()) {
                sb.append(fmt, last, m.start());
                last = m.end();
                String spec = m.group(2);
                if ("%".equals(spec)) { sb.append('%'); continue; }
                if (!"s".equals(spec)) return null;
                String idx = m.group(1);
                int i = idx != null ? Integer.parseInt(idx) - 1 : next++;
                if (i < 0 || i >= args.length) return null;
                sb.append((char) (SENTINEL + i));
            }
        } catch (NumberFormatException e) {
            return null;
        }
        sb.append(fmt, last, fmt.length());
        Component[] comps = new Component[args.length];
        for (int i = 0; i < args.length; i++) {
            comps[i] = args[i] instanceof Component ac ? ac : Component.literal(String.valueOf(args[i]));
        }
        // マークアップが無い訳文は解釈を通さない(\ などをそのまま残す)
        String text = sb.toString();
        return fill(TextMetaParser.hasMarkup(text) ? parseCached(text) : Component.literal(text), comps);
    }

    /**
     * 翻訳キーを条件にした text_rules を、訳文の固定部分と引数のそれぞれに適用する。どこにも当てはまらなければ null。
     * @param keyInsertion キー指定の演出。ルールの演出はこれに重ねる
     */
    @Nullable
    private static MutableComponent fromKeyRules(TranslatableContents tc, Object[] processed, @Nullable String keyInsertion,
                                                 boolean strip) {
        String key = tc.getKey();
        Object[] args = tc.getArgs();
        String fmt = template(Language.getInstance(), tc);
        if (strip) fmt = ChatFormatting.stripFormatting(fmt);
        Matcher m = FORMAT.matcher(fmt);
        MutableComponent out = Component.empty();
        StringBuilder fixed = new StringBuilder();
        boolean[] hit = {false};
        int last = 0, next = 0;
        try {
            while (m.find()) {
                fixed.append(fmt, last, m.start());
                last = m.end();
                String spec = m.group(2);
                if ("%".equals(spec)) { fixed.append('%'); continue; }
                if (!"s".equals(spec)) return null;
                String idx = m.group(1);
                int i = idx != null ? Integer.parseInt(idx) - 1 : next++;
                if (i < 0 || i >= args.length) return null;
                appendRuled(out, fixed.toString(), key, keyInsertion, hit);
                fixed.setLength(0);
                Object a = args[i];
                if (a instanceof Component ac) {
                    // 文字だけの引数はルールの対象。名前などの翻訳される引数は、そのキー自身の指定のまま
                    String markup = ac.getContents() instanceof PlainTextContents.LiteralContents lit && ac.getSiblings().isEmpty()
                            && !isOurs(ac) && !TextMetaParser.hasMarkup(lit.text()) ? TextRules.toMarkup(lit.text(), key) : null;
                    if (markup == null) out.append((Component) processed[i]);
                    else {
                        MutableComponent wrap = Component.empty().setStyle(ac.getStyle());
                        wrap.append(layered(parseCached(markup), keyInsertion));
                        DONE.add(wrap);
                        out.append(wrap);
                        hit[0] = true;
                    }
                } else if (a instanceof String s && TextMetaParser.hasMarkup(s)) {
                    out.append((Component) processed[i]);
                } else {
                    appendRuled(out, String.valueOf(a), key, keyInsertion, hit);
                }
            }
        } catch (NumberFormatException e) {
            return null;
        }
        fixed.append(fmt, last, fmt.length());
        appendRuled(out, fixed.toString(), key, keyInsertion, hit);
        if (!hit[0]) return null;
        DONE.add(out);
        return out;
    }

    private static void appendRuled(MutableComponent out, String text, String key, @Nullable String keyInsertion, boolean[] hit) {
        if (text.isEmpty()) return;
        String markup = TextRules.toMarkup(text, key);
        if (markup != null) hit[0] = true;
        MutableComponent part = markup == null ? Component.literal(text) : layered(parseCached(markup), keyInsertion);
        DONE.add(part);
        out.append(part);
    }

    /** 解釈結果(共有されるので複製する)の演出を、キー指定の演出の内側に重ねる。 */
    private static MutableComponent layered(Component node, @Nullable String keyInsertion) {
        MutableComponent res = MutableComponent.create(node.getContents());
        Style style = node.getStyle();
        String own = style.getInsertion();
        if (keyInsertion != null && own != null && own.startsWith(TextMetaCodec.PREFIX)) {
            style = style.withInsertion(keyInsertion + "|" + own.substring(TextMetaCodec.PREFIX.length()));
        }
        res.setStyle(style);
        for (Component sib : node.getSiblings()) res.append(layered(sib, keyInsertion));
        DONE.add(res);
        return res;
    }

    private static MutableComponent fill(Component node, Component[] args) {
        ComponentContents ct = node.getContents();
        MutableComponent res;
        if (ct instanceof PlainTextContents.LiteralContents lit && hasSentinel(lit.text())) {
            res = MutableComponent.create(net.minecraft.network.chat.contents.PlainTextContents.EMPTY);
            String s = lit.text();
            int start = 0;
            for (int i = 0; i < s.length(); i++) {
                char ch = s.charAt(i);
                if (ch >= SENTINEL && ch < SENTINEL + MAX_ARGS) {
                    if (i > start) res.append(Component.literal(s.substring(start, i)));
                    int ai = ch - SENTINEL;
                    res.append(ai < args.length ? args[ai] : Component.empty());
                    start = i + 1;
                }
            }
            if (start < s.length()) res.append(Component.literal(s.substring(start)));
        } else {
            res = MutableComponent.create(ct);
        }
        res.setStyle(node.getStyle());
        for (Component sib : node.getSiblings()) res.append(fill(sib, args));
        DONE.add(res);
        return res;
    }

    private static boolean hasSentinel(String s) {
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= SENTINEL && ch < SENTINEL + MAX_ARGS) return true;
        }
        return false;
    }

    private static Component parseCached(String s) {
        Component c = PARSE_CACHE.getIfPresent(s);
        if (c == null) {
            c = parse(s);
            PARSE_CACHE.put(s, c);
        }
        return c;
    }
}
