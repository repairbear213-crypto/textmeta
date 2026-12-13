package com.repair.textmeta.api;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.collect.MapMaker;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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
    private static final Map<String, Boolean> MARKUP_KEYS = new ConcurrentHashMap<>();
    private static volatile Language markupLang;
    private static volatile Map<String, TextMeta> keyStyles = Map.of();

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
        Style st = Style.EMPTY;
        List<TextMeta> custom = null;
        for (TextMeta m : layers) {
            if (m.ruby() != null && m.base() == null) m = m.withBase(text);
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
            if (c == '\\' || c == '{') sb.append('\\');
            sb.append(c);
        }
        return sb.toString();
    }

    /** 定義(リソース)が変わったときに、解釈結果のキャッシュを破棄する。 */
    public static void clearCaches() {
        PARSE_CACHE.invalidateAll();
        MARKUP_KEYS.clear();
    }

    /** 翻訳キー → メタデータ(リソースの key_styles.json から読み込まれる)。 */
    public static void setKeyStyles(Map<String, TextMeta> map) { keyStyles = Map.copyOf(map); }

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

    private static Component sub(Component c, int depth) {
        return containsMarkup(c, depth) ? rebuild(c, depth) : c;
    }

    private static boolean ownMarkup(Component c, ComponentContents ct) {
        if (ct instanceof LiteralContents lit) return lit.text().contains("{{") && !DONE.contains(c);
        if (ct instanceof TranslatableContents tc) {
            return (keyStyles.containsKey(tc.getKey()) || templateHasMarkup(tc)) && !DONE.contains(c);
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
                else if (a instanceof String s && s.contains("{{")) return true;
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

        if (ct instanceof LiteralContents lit && own) {
            res = MutableComponent.create(ComponentContents.EMPTY);
            res.append(parseCached(lit.text()));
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
                } else if (a instanceof String s && s.contains("{{")) {
                    na[i] = parseCached(s);
                    changed = true;
                } else {
                    na[i] = a;
                }
            }
            MutableComponent templ = own && templateHasMarkup(tc) ? fromTemplate(tc, na) : null;
            if (templ != null) {
                res = MutableComponent.create(ComponentContents.EMPTY);
                res.append(templ);
            } else {
                res = MutableComponent.create(changed ? new TranslatableContents(tc.getKey(), tc.getFallback(), na) : tc);
            }
            TextMeta km = own ? keyStyles.get(tc.getKey()) : null;
            if (km != null) style = style.applyTo(km.toStyle());   // 明示スタイルを優先し、足りない部分をキー定義で補う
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
        if (tc.getFallback() != null) return template(lang, tc).contains("{{");
        Boolean b = MARKUP_KEYS.get(tc.getKey());
        if (b == null) {
            b = template(lang, tc).contains("{{");
            MARKUP_KEYS.put(tc.getKey(), b);
        }
        return b;
    }

    /** 訳文の %s を私用領域の文字に置き換えてからマークアップ解釈し、後で引数 Component を差し込む。 */
    @Nullable
    private static MutableComponent fromTemplate(TranslatableContents tc, Object[] args) {
        if (args.length > MAX_ARGS) return null;
        String fmt = template(Language.getInstance(), tc);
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
        return fill(parseCached(sb.toString()), comps);
    }

    private static MutableComponent fill(Component node, Component[] args) {
        ComponentContents ct = node.getContents();
        MutableComponent res;
        if (ct instanceof LiteralContents lit && hasSentinel(lit.text())) {
            res = MutableComponent.create(ComponentContents.EMPTY);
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
