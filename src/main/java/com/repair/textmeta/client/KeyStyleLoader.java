package com.repair.textmeta.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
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

/**
 * assets/textmeta/key_styles.json を全リソースパックから読み込む(後のパックが優先)。
 * 形式: { "翻訳キー": "fx=wave,color=gold" }  — 値は {{…}…} の後半(メタデータ部分)と同じ書式。
 */
public final class KeyStyleLoader implements ResourceManagerReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation FILE = new ResourceLocation("textmeta", "key_styles.json");

    @Override
    public void onResourceManagerReload(ResourceManager rm) {
        Map<String, TextMeta> map = new HashMap<>();
        for (Resource r : rm.getResourceStack(FILE)) {
            try (Reader reader = r.openAsReader()) {
                JsonElement root = JsonParser.parseReader(reader);
                if (!root.isJsonObject()) continue;
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject().entrySet()) {
                    if (!e.getValue().isJsonPrimitive()) continue;
                    TextMeta m = TextMetaParser.parseMeta(e.getValue().getAsString());
                    if (m == null) { map.remove(e.getKey()); continue; }
                    map.put(e.getKey(), m);
                }
            } catch (Exception ex) {
                LOGGER.warn("[textmeta] failed to read {} from {}: {}", FILE, r.sourcePackId(), ex.toString());
            }
        }
        TextMetaApi.setKeyStyles(map);
        LOGGER.info("[textmeta] loaded {} translation key style(s)", map.size());
    }
}
