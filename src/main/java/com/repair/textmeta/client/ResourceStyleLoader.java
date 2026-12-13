package com.repair.textmeta.client;

import com.google.gson.JsonElement;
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

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

/**
 * リソースパックから演出の定義を読み込む(後のパックが優先)。値は {{…}…} の後半(メタデータ部分)と同じ書式。
 *  1) assets/<名前空間>/textmeta_styles.json : { "名前": "fx=wave,color=gold" }
 *       → {{文字}metadata_key=名前} で参照できる名前付きスタイル(キーは "<名前空間>:<名前>")
 *  2) assets/textmeta/key_styles.json : { "翻訳キー": "fx=wave,color=gold" }
 *       → 翻訳キーの訳文全体に掛かる。値に metadata_key=名前 を書いて 1) を参照してもよい
 * 名前付きスタイルを先に登録してから翻訳キー定義を読むため、同じ reload 内で参照が解決される。
 */
public final class ResourceStyleLoader implements ResourceManagerReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String STYLES_FILE = "textmeta_styles.json";
    private static final ResourceLocation KEY_STYLES = new ResourceLocation("textmeta", "key_styles.json");
    private static final Pattern NAME = Pattern.compile("[a-z0-9_./-]{1,48}");

    @Override
    public void onResourceManagerReload(ResourceManager rm) {
        Map<String, TextMeta> defs = new HashMap<>();
        Map<String, String> bodies = new HashMap<>();
        for (String ns : rm.getNamespaces()) {
            ResourceLocation file = new ResourceLocation(ns, STYLES_FILE);
            for (Resource r : rm.getResourceStack(file)) {
                readObject(r, file, (name, body) -> {
                    if (!NAME.matcher(name).matches()) {
                        LOGGER.warn("[textmeta] invalid style name '{}' in {}:{}", name, ns, STYLES_FILE);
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

        Map<String, TextMeta> keyStyles = new HashMap<>();
        Map<String, String> keyBodies = new HashMap<>();
        for (Resource r : rm.getResourceStack(KEY_STYLES)) {
            readObject(r, KEY_STYLES, (key, body) -> {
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

    /** fx を書いたのに有効な演出が1つも得られなかった場合に、原因の手がかりをログに出す。 */
    private static void warnIfEffectInvalid(String key, String body, TextMeta m) {
        if (m.fx() == null) {
            if (body.contains("fx")) LOGGER.warn("[textmeta] '{}': 'fx' was not recognised in \"{}\"", key, body);
        } else if (m.timeline() == null) {
            LOGGER.warn("[textmeta] '{}': fx \"{}\" has no valid effect (check the names and parentheses; known effect keys are listed in /textmetademo > Effects)", key, m.fx());
        }
    }

    private static void readObject(Resource r, ResourceLocation file, BiConsumer<String, String> sink) {
        try (Reader reader = r.openAsReader()) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) return;
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject().entrySet()) {
                if (e.getValue().isJsonPrimitive()) sink.accept(e.getKey(), e.getValue().getAsString());
            }
        } catch (Exception ex) {
            LOGGER.warn("[textmeta] failed to read {} from {}: {}", file, r.sourcePackId(), ex.toString());
        }
    }
}
