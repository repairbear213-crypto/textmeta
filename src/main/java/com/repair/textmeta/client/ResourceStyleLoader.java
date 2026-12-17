package com.repair.textmeta.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.repair.textmeta.api.StyleRegistry;
import com.repair.textmeta.api.TextMeta;
import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.api.TextMetaParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

/**
 * リソースパックから演出の定義を読み込む(後のパックが優先)。値は {{…}…} の後半(メタデータ部分)と同じ書式。
 *  1) 名前付きスタイル  { "名前": "fx=wave,color=gold" }  → {{文字}metadata_key=名前} で参照(キーは "<名前空間>:<名前>")
 *       assets/<名前空間>/textmeta_styles.json
 *       assets/<名前空間>/textmeta_styles/任意のフォルダ/任意の名前.json   (フォルダ内は何階層でも、何ファイルに分けてもよい)
 *  2) 翻訳キー定義      { "翻訳キー": "fx=wave,color=gold" }   → 翻訳キーの訳文全体に掛かる。値に metadata_key=名前 を書いて 1) を参照してもよい
 *       assets/textmeta/key_styles.json
 *       assets/textmeta/key_styles/任意のフォルダ/任意の名前.json
 *     キーに * (任意の文字列)や ? (任意の1文字)を含めるとまとめて指定できる。例: "item.minecraft.netherite_*"
 * 適用の順番: 単独ファイル → フォルダ内のファイル(パス順)。後から読んだものが優先され、同じファイルはパックの優先順に従う。
 * ファイル直下の "_requires" / "_requires_any" / "_excludes"(mod ID)で、条件を満たすときだけそのファイルを読み込める(LoadConditions)。
 * 名前付きスタイルを先に登録してから翻訳キー定義を読むため、同じ reload 内で参照が解決される。
 */
public final class ResourceStyleLoader implements ResourceManagerReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String STYLES_FILE = "textmeta_styles.json", STYLES_DIR = "textmeta_styles";
    private static final ResourceLocation KEY_STYLES = new ResourceLocation("textmeta", "key_styles.json");
    private static final String KEY_STYLES_DIR = "key_styles";
    private static final Pattern NAME = Pattern.compile("[a-z0-9_./-]{1,48}");

    private record Source(ResourceLocation file, Resource resource) {}

    @Override
    public void onResourceManagerReload(ResourceManager rm) {
        Map<String, TextMeta> defs = new HashMap<>();
        Map<String, String> bodies = new HashMap<>();
        Map<String, List<ResourceLocation>> folderFiles = listFolders(rm, STYLES_DIR);
        for (String ns : rm.getNamespaces()) {
            for (Source src : sources(rm, new ResourceLocation(ns, STYLES_FILE), folderFiles.get(ns))) {
                readObject(src, (name, body) -> {
                    if (!NAME.matcher(name).matches()) {
                        LOGGER.warn("[textmeta] invalid style name '{}' in {}", name, src.file());
                        return;
                    }
                    String key = ns + ":" + name;
                    TextMeta m = TextMetaParser.parseMeta(body);    // 定義どうしの参照は解決しない(循環防止)
                    if (m == null) { defs.remove(key); bodies.remove(key); return; }
                    warnIfEffectInvalid(key, body, m);
                    defs.put(key, m);
                    bodies.put(key, body);
                });
            }
        }
        StyleRegistry.set(defs, bodies);

        Map<String, TextMeta> keyStyles = new LinkedHashMap<>();    // 定義順を保つ(ワイルドカードの優先順位に使う)
        Map<String, String> keyBodies = new LinkedHashMap<>();
        for (Source src : sources(rm, KEY_STYLES, listFolders(rm, KEY_STYLES_DIR).get("textmeta"))) {
            readObject(src, (key, body) -> {
                TextMeta m = TextMetaParser.parseMeta(body, true);  // metadata_key を解決
                if (m == null) { keyStyles.remove(key); keyBodies.remove(key); return; }
                warnIfEffectInvalid(key, body, m);
                keyStyles.put(key, m);
                keyBodies.put(key, body);
            });
        }
        TextMetaApi.setKeyStyles(keyStyles);
        StyleRegistry.setKeyBodies(keyBodies);
        LOGGER.info("[textmeta] loaded {} named style(s) and {} translation key style(s)", defs.size(), keyStyles.size());
    }

    /** dir フォルダ(全パック・全階層)内の .json を、名前空間ごとにパス順で返す。 */
    private static Map<String, List<ResourceLocation>> listFolders(ResourceManager rm, String dir) {
        Map<String, List<ResourceLocation>> out = new HashMap<>();
        for (ResourceLocation rl : rm.listResources(dir, l -> l.getPath().endsWith(".json")).keySet()) {
            out.computeIfAbsent(rl.getNamespace(), k -> new ArrayList<>()).add(rl);
        }
        for (List<ResourceLocation> l : out.values()) l.sort(Comparator.comparing(ResourceLocation::getPath));
        return out;
    }

    /** 単独ファイル → フォルダ内のファイル(パス順)の順に、各ファイルをパックの優先順(低→高)で並べる。 */
    private static List<Source> sources(ResourceManager rm, ResourceLocation single, @Nullable List<ResourceLocation> folder) {
        List<Source> out = new ArrayList<>();
        for (Resource r : rm.getResourceStack(single)) out.add(new Source(single, r));
        if (folder != null) {
            for (ResourceLocation f : folder) {
                for (Resource r : rm.getResourceStack(f)) out.add(new Source(f, r));
            }
        }
        return out;
    }

    /** fx を書いたのに有効な演出が1つも得られなかった場合に、原因の手がかりをログに出す。 */
    private static void warnIfEffectInvalid(String key, String body, TextMeta m) {
        if (m.fx() == null) {
            if (body.contains("fx")) LOGGER.warn("[textmeta] '{}': 'fx' was not recognised in \"{}\"", key, body);
        } else if (m.timeline() == null) {
            LOGGER.warn("[textmeta] '{}': fx \"{}\" has no valid effect (check the names and parentheses; known effect keys are listed in /textmetademo > Effects)", key, m.fx());
        }
    }

    private static void readObject(Source src, BiConsumer<String, String> sink) {
        try (Reader reader = src.resource().openAsReader()) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) return;
            JsonObject obj = root.getAsJsonObject();
            if (!LoadConditions.passes(obj)) return;
            for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                if (e.getKey().startsWith("_")) continue;            // 読み込み条件・メモ
                if (e.getValue().isJsonPrimitive()) sink.accept(e.getKey(), e.getValue().getAsString());
            }
        } catch (Exception ex) {
            LOGGER.warn("[textmeta] failed to read {} from {}: {}", src.file(), src.resource().sourcePackId(), ex.toString());
        }
    }
}
