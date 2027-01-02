package com.repair.textmeta.client;

import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.repair.textmeta.api.CategoryStyles;
import com.repair.textmeta.api.KeyCopies;
import com.repair.textmeta.api.StyleRegistry;
import com.repair.textmeta.api.TextMeta;
import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.api.TextMetaParser;
import com.repair.textmeta.api.effect.Timeline;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * リソースパックから演出の定義を読み込む。値は {{…}…} の後半(メタデータ部分)と同じ書式。
 *  1) 名前付きスタイル  { "名前": "fx=wave,color=gold" }  → {{文字}metadata_key=名前} か、短く {{文字}名前,#FF8800} で参照(キーは "<名前空間>:<名前>")
 *       assets/<名前空間>/textmeta_styles.json
 *       assets/<名前空間>/textmeta_styles/任意のフォルダ/任意の名前.json   (フォルダ内は何階層でも、何ファイルに分けてもよい)
 *  2) 翻訳キー定義      { "翻訳キー": "fx=wave,color=gold" }   → 翻訳キーの訳文全体に掛かる。値に名前付きスタイルを書いて参照してもよい
 *       assets/textmeta/key_styles.json
 *       assets/textmeta/key_styles/任意のフォルダ/任意の名前.json
 *     キーに * (任意の文字列)や ? (任意の1文字)を含めるとまとめて指定できる。例: "item.minecraft.netherite_*"
 *     "!パターン": "" と書くと、そのキーをワイルドカード・実績の種類の指定から外す(値にワイルドカードを書くと、そのワイルドカードからだけ外す)
 *     "@advancement:task|goal|challenge" は実績の種類ごとの一括指定(DisplayInfoMixin)
 * 適用の順番・ファイル直下の "_requires" "_group" "_intensity" は DefinitionFiles を参照。
 * 名前付きスタイルを先に登録してから翻訳キー定義を読むため、同じ reload 内で参照が解決される。
 */
public final class ResourceStyleLoader implements ResourceManagerReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String STYLES_FILE = "textmeta_styles.json", STYLES_DIR = "textmeta_styles";
    private static final ResourceLocation KEY_STYLES = ResourceLocation.fromNamespaceAndPath("textmeta", "key_styles.json");
    private static final String KEY_STYLES_DIR = "key_styles";
    private static final Pattern COLOR = Pattern.compile("(?<![A-Za-z_])(color|colour|outline)=([#A-Za-z0-9_]+)");
    private static final Pattern NAME = Pattern.compile("[a-z0-9_./-]{1,48}");

    /** 組み込みの名前付きスタイル。color= で色を変えると、明暗の演出もその色に合わせて変わる。 */
    private static final Map<String, String> BUILT_IN = Map.of(
            "metal", "color=#C0C8D0,fx=\"fade(from=none,to=lighter,time=0.5) fade(from=lighter,to=none,time=0.5) wait(time=2.5)\",stagger=0.08",
            "cloth", "color=#E8D8C0,fx=\"wave(speed=0.4,amp=0.5)\"",
            "paper", "color=#F0E6C8,fx=\"fade(from=none,to=darker,time=1.5) fade(from=darker,to=none,time=1.5) wait(time=2)\"",
            "wood", "color=#B08050,fx=\"bob(speed=0.3,amp=0.4)\"",
            "magic", "color=#C080FF,fx=\"fade(from=none,to=lighter,time=1) fade(from=lighter,to=none,time=1)\",stagger=0.1,fx_add=\"wave(speed=0.6,amp=0.6)\"");

    @Override
    public void onResourceManagerReload(ResourceManager rm) {
        DefinitionFiles.beginReload();
        Map<String, Integer> order = DefinitionFiles.packOrder(rm);

        Map<String, TextMeta> defs = new HashMap<>();
        Map<String, String> bodies = new HashMap<>();
        // 素材の型。先に登録するので、リソースパックや他の mod が同じ名前を定義すればそちらが使われる
        Map<String, KeyCopies.Def> raw = new LinkedHashMap<>();
        BUILT_IN.forEach((name, body) -> raw.put("textmeta:" + name, new KeyCopies.Def(body, 1.0)));
        Map<String, List<ResourceLocation>> folders = DefinitionFiles.listFolders(rm, STYLES_DIR);
        for (String ns : rm.getNamespaces()) {
            for (DefinitionFiles.Source src : DefinitionFiles.sources(rm, order, ResourceLocation.fromNamespaceAndPath(ns, STYLES_FILE), folders.get(ns))) {
                DefinitionFiles.Loaded f = DefinitionFiles.load(src);
                if (f == null) continue;
                forEachDefinition(f, (name, body) -> {
                    if (!NAME.matcher(name).matches()) {
                        LOGGER.warn("[textmeta] invalid style name '{}' in {}", name, src.file());
                        return;
                    }
                    String key = ns + ":" + name;
                    String own = body;
                    // 同じ名前を元にする指定("metal": "metal,#FFD700")は、それまでの定義を引き継ぐ
                    KeyCopies.Def previous = raw.get(key);
                    if (previous != null && key.equals(parentStyle(body, ns, raw))) own = join(previous.body(), body);
                    raw.put(key, new KeyCopies.Def(own, f.options().intensity()));
                });
            }
        }
        // 継承はすべてのファイルを読んでから解決する(定義の順番やファイルを問わない)
        raw.forEach((key, def) -> {
            String body = inheritStyle(key, raw, 0);
            if (body == null) {
                LOGGER.warn("[textmeta] style '{}': styles that refer to each other are ignored", key);
                return;
            }
            TextMeta m = TextMetaParser.parseMeta(body);
            if (m == null) return;
            warnIfEffectInvalid(key, body, m);
            defs.put(key, scale(m, def.intensity()));
            bodies.put(key, body);
        });
        StyleRegistry.set(defs, bodies);

        Map<String, KeyCopies.Def> keyDefs = new LinkedHashMap<>();    // 定義順を保つ(ワイルドカードの優先順位に使う)
        List<String[]> exclusions = new ArrayList<>();
        List<ResourceLocation> keyFolder = DefinitionFiles.listFolders(rm, KEY_STYLES_DIR).get("textmeta");
        for (DefinitionFiles.Source src : DefinitionFiles.sources(rm, order, KEY_STYLES, keyFolder)) {
            DefinitionFiles.Loaded f = DefinitionFiles.load(src);
            if (f == null) continue;
            forEachDefinition(f, (key, body) -> {
                if (key.startsWith("!")) {                          // 除外: "!パターン": "" か "!パターン": "対象のワイルドカード"
                    exclusions.add(new String[]{key.substring(1), body});
                    return;
                }
                if (key.startsWith("@") && !key.startsWith("@advancement:") && !CategoryStyles.isValid(key)) {
                    LOGGER.warn("[textmeta] '{}': unknown selector (use @enchantment:curse, @item:#<tag>, @entity:<category> or @attribute)", key);
                    return;
                }
                // "@copy:" は、すべてのファイルを読んでから解決する(引き継ぎ先が後のファイルにあってもよい)
                if (!KeyCopies.isCopy(body) && TextMetaParser.parseMeta(body, true) == null) { keyDefs.remove(key); return; }
                keyDefs.put(key, new KeyCopies.Def(body, f.options().intensity()));
            });
        }

        KeyCopies copies = new KeyCopies(keyDefs, exclusions);
        Map<String, TextMeta> keyStyles = new LinkedHashMap<>();
        Map<String, String> keyBodies = new LinkedHashMap<>();
        Map<String, Function<String, TextMeta>> dynamic = new HashMap<>();
        keyDefs.forEach((key, def) -> {
            if (KeyCopies.needsCapture(key, def.body())) {          // 一致したキーごとに引き継ぎ先が変わる
                keyStyles.put(key, TextMeta.EMPTY);
                dynamic.put(key, actual -> build(copies.resolve(key, actual)));
                keyBodies.put(key, def.body());
                return;
            }
            KeyCopies.Def resolved = copies.resolve(key, key);
            TextMeta m = build(resolved);
            if (m == null) {
                LOGGER.warn("[textmeta] '{}': the key to copy from has no style (\"{}\")", key, def.body());
                return;
            }
            warnIfEffectInvalid(key, resolved.body(), m);
            keyStyles.put(key, m);
            keyBodies.put(key, def.body());
        });
        TextMetaApi.setKeyStyles(keyStyles, exclusions, dynamic);
        // 言語データがそろってから、存在しないキー名を調べる
        Set<String> written = Set.copyOf(keyDefs.keySet());
        Minecraft.getInstance().tell(() -> UnknownKeys.check(written));
        StyleRegistry.setKeyBodies(keyBodies);
        LOGGER.info("[textmeta] loaded {} named style(s) and {} translation key style(s) ({} exclusion(s))", defs.size(), keyStyles.size(), exclusions.size());
    }

    private static final Set<String> FLAGS = Set.of("bold", "italic", "underline", "underlined", "strike",
            "strikethrough", "obfuscated", "once", "sup", "sub", "force_color");

    /** 定義の先頭が別のスタイル名なら、その名前。 */
    @Nullable
    private static String parentStyle(String body, String ns, Map<String, KeyCopies.Def> raw) {
        int comma = body.indexOf(',');
        String first = (comma < 0 ? body : body.substring(0, comma)).trim();
        if (first.startsWith("style=")) first = first.substring("style=".length()).trim();
        if (first.indexOf('=') >= 0 || FLAGS.contains(first) || !first.matches("[a-z0-9_.:]+")) return null;
        if (first.contains(":")) return raw.containsKey(first) ? first : null;
        if (raw.containsKey(ns + ":" + first)) return ns + ":" + first;
        return raw.containsKey("textmeta:" + first) ? "textmeta:" + first : null;
    }

    /** 元の定義の後ろに、先頭の名前を除いた指定を足す。 */
    private static String join(String parent, String child) {
        int comma = child.indexOf(',');
        return comma < 0 ? parent : parent + "," + child.substring(comma + 1);
    }

    /** 継承をたどって展開した記述。循環していれば null。 */
    @Nullable
    private static String inheritStyle(String key, Map<String, KeyCopies.Def> raw, int depth) {
        String body = raw.get(key).body();
        String parent = parentStyle(body, key.substring(0, key.indexOf(':')), raw);
        if (parent == null || parent.equals(key)) return body;
        if (depth >= 8) return null;
        String expanded = inheritStyle(parent, raw, depth + 1);
        return expanded == null ? null : join(expanded, body);
    }

    /** 展開済みの記述からメタデータを作る。名前付きスタイルの参照も解決する。 */
    @Nullable
    private static TextMeta build(@Nullable KeyCopies.Def def) {
        if (def == null) return null;
        TextMeta m = TextMetaParser.parseMeta(def.body(), true);
        return m == null ? null : scale(m, def.intensity());
    }

    /** ファイル単位の強さ(_intensity)を、定義の演出の強さに掛け合わせる。 */
    private static TextMeta scale(TextMeta m, double fileIntensity) {
        if (fileIntensity >= 1.0) return m;
        return m.toBuilder().intensity((float) (m.intensity() * fileIntensity)).build();
    }

    /** fx を書いたのに有効な演出が1つも得られなかった場合に、原因の手がかりをログに出す。 */
    private static void warnIfEffectInvalid(String key, String body, TextMeta m) {
        warnUnknownParams(key, m);
        Matcher color = COLOR.matcher(body);
        while (color.find()) {
            String v = color.group(2).toLowerCase(Locale.ROOT);
            if (!v.equals("none") && TextColor.parseColor(v).result().orElse(null) == null) {
                LOGGER.warn("[textmeta] '{}': unknown colour '{}' in \"{}\"", key, color.group(2), body);
            }
        }
        if (m.fx() == null && body.contains("fx") && body.length() > TextMeta.MAX_FX_LENGTH) {
            LOGGER.warn("[textmeta] '{}': 'fx' was ignored, probably because it is longer than {} characters (definition: {} characters)",
                    key, TextMeta.MAX_FX_LENGTH, body.length());
        } else if (m.fx() == null) {
            if (body.contains("fx")) LOGGER.warn("[textmeta] '{}': 'fx' was not recognised in \"{}\"", key, body);
        } else if (m.timeline() == null) {
            LOGGER.warn("[textmeta] '{}': fx \"{}\" has no valid effect (check the names and parentheses; known effect keys are listed in /textmetademo > Effects)", key, m.fx());
        }
    }

    private static void warnUnknownParams(String key, TextMeta m) {
        List<String> specs = new ArrayList<>(m.fxAdd());
        if (m.fx() != null) specs.add(m.fx());
        for (String spec : specs) {
            for (String u : Timeline.unknownParams(spec)) {
                LOGGER.warn("[textmeta] '{}': unknown effect parameter {} (check the spelling)", key, u);
            }
        }
    }

    private static void forEachDefinition(DefinitionFiles.Loaded f, java.util.function.BiConsumer<String, String> sink) {
        for (Map.Entry<String, JsonElement> e : f.root().entrySet()) {
            if (e.getKey().startsWith("_")) continue;               // 読み込み条件・グループ・メモ
            if (e.getValue().isJsonPrimitive()) sink.accept(e.getKey(), e.getValue().getAsString());
        }
    }

    /** 設定画面などから、現在のリソースをもとに定義を読み直す(グループのオン・オフを反映するため)。 */
    public static void reloadNow() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        ResourceManager rm = mc.getResourceManager();
        new ResourceStyleLoader().onResourceManagerReload(rm);
        new TextRulesLoader().onResourceManagerReload(rm);
        new TooltipLinesLoader().onResourceManagerReload(rm);
    }
}
