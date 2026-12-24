package com.repair.textmeta.client;

import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.repair.textmeta.api.StyleRegistry;
import com.repair.textmeta.api.TextMeta;
import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.api.TextMetaParser;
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
    private static final ResourceLocation KEY_STYLES = new ResourceLocation("textmeta", "key_styles.json");
    private static final String KEY_STYLES_DIR = "key_styles";
    private static final Pattern COLOR = Pattern.compile("(?<![A-Za-z_])(color|colour|outline)=([#A-Za-z0-9_]+)");
    private static final Pattern NAME = Pattern.compile("[a-z0-9_./-]{1,48}");

    @Override
    public void onResourceManagerReload(ResourceManager rm) {
        DefinitionFiles.beginReload();
        Map<String, Integer> order = DefinitionFiles.packOrder(rm);

        Map<String, TextMeta> defs = new HashMap<>();
        Map<String, String> bodies = new HashMap<>();
        Map<String, List<ResourceLocation>> folders = DefinitionFiles.listFolders(rm, STYLES_DIR);
        for (String ns : rm.getNamespaces()) {
            for (DefinitionFiles.Source src : DefinitionFiles.sources(rm, order, new ResourceLocation(ns, STYLES_FILE), folders.get(ns))) {
                DefinitionFiles.Loaded f = DefinitionFiles.load(src);
                if (f == null) continue;
                forEachDefinition(f, (name, body) -> {
                    if (!NAME.matcher(name).matches()) {
                        LOGGER.warn("[textmeta] invalid style name '{}' in {}", name, src.file());
                        return;
                    }
                    String key = ns + ":" + name;
                    TextMeta m = TextMetaParser.parseMeta(body);    // 定義どうしの参照は解決しない(循環防止)
                    if (m == null) { defs.remove(key); bodies.remove(key); return; }
                    warnIfEffectInvalid(key, body, m);
                    defs.put(key, scale(m, f.options().intensity()));
                    bodies.put(key, body);
                });
            }
        }
        StyleRegistry.set(defs, bodies);

        Map<String, TextMeta> keyStyles = new LinkedHashMap<>();    // 定義順を保つ(ワイルドカードの優先順位に使う)
        Map<String, String> keyBodies = new LinkedHashMap<>();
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
                TextMeta m = TextMetaParser.parseMeta(body, true);  // 名前付きスタイルの参照を解決
                if (m == null) { keyStyles.remove(key); keyBodies.remove(key); return; }
                warnIfEffectInvalid(key, body, m);
                keyStyles.put(key, scale(m, f.options().intensity()));
                keyBodies.put(key, body);
            });
        }
        TextMetaApi.setKeyStyles(keyStyles, exclusions);
        StyleRegistry.setKeyBodies(keyBodies);
        LOGGER.info("[textmeta] loaded {} named style(s) and {} translation key style(s) ({} exclusion(s))", defs.size(), keyStyles.size(), exclusions.size());
    }

    /** ファイル単位の強さ(_intensity)を、定義の演出の強さに掛け合わせる。 */
    private static TextMeta scale(TextMeta m, double fileIntensity) {
        if (fileIntensity >= 1.0) return m;
        return m.toBuilder().intensity((float) (m.intensity() * fileIntensity)).build();
    }

    /** fx を書いたのに有効な演出が1つも得られなかった場合に、原因の手がかりをログに出す。 */
    private static void warnIfEffectInvalid(String key, String body, TextMeta m) {
        Matcher color = COLOR.matcher(body);
        while (color.find()) {
            String v = color.group(2).toLowerCase(Locale.ROOT);
            if (!v.equals("none") && TextColor.parseColor(v) == null) {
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
