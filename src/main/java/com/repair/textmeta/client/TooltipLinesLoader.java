package com.repair.textmeta.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * アイテムのツールチップに、翻訳キーで指定した行を追加する定義を読み込む(後のパックが優先)。
 *   assets/textmeta/tooltip_lines/任意のフォルダ/任意の名前.json
 *   { "minecraft:totem_of_undying": "tooltip.mypack.totem",
 *     "#minecraft:swords": ["tooltip.mypack.sword1", "tooltip.mypack.sword2"] }
 * キーはアイテムID、または # から始まるタグ。値は翻訳キー1つ、または配列。行はアイテム名の次に挿入される。
 * ファイル直下に "_requires" などの読み込み条件(LoadConditions)を書ける。追加した行にも translation key の定義(key_styles)が掛かる。
 */
public final class TooltipLinesLoader implements ResourceManagerReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String DIR = "tooltip_lines";

    private static volatile Map<String, List<String>> byItem = Map.of();
    private static volatile List<Object[]> byTag = List.of();   // {TagKey<Item>, List<String>}

    @Override
    public void onResourceManagerReload(ResourceManager rm) {
        Map<String, List<String>> items = new HashMap<>();
        Map<String, List<String>> tags = new HashMap<>();
        List<ResourceLocation> files = new ArrayList<>();
        for (ResourceLocation rl : rm.listResources(DIR, l -> l.getPath().endsWith(".json")).keySet()) {
            if (rl.getNamespace().equals("textmeta")) files.add(rl);
        }
        files.sort(Comparator.comparing(ResourceLocation::getPath));
        for (ResourceLocation file : files) {
            for (Resource r : rm.getResourceStack(file)) {
                try (Reader reader = r.openAsReader()) {
                    JsonElement root = JsonParser.parseReader(reader);
                    if (!root.isJsonObject()) continue;
                    JsonObject obj = root.getAsJsonObject();
                    if (!LoadConditions.passes(obj)) continue;
                    for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                        if (e.getKey().startsWith("_")) continue;
                        List<String> keys = new ArrayList<>();
                        if (e.getValue().isJsonPrimitive()) keys.add(e.getValue().getAsString());
                        else if (e.getValue().isJsonArray()) e.getValue().getAsJsonArray().forEach(x -> { if (x.isJsonPrimitive()) keys.add(x.getAsString()); });
                        String id = e.getKey();
                        Map<String, List<String>> target = id.startsWith("#") ? tags : items;
                        if (keys.isEmpty()) target.remove(id); else target.put(id, keys);
                    }
                } catch (Exception ex) {
                    LOGGER.warn("[textmeta] failed to read {} from {}: {}", file, r.sourcePackId(), ex.toString());
                }
            }
        }
        List<Object[]> tagList = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : tags.entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey().substring(1));
            if (id != null) tagList.add(new Object[]{TagKey.create(Registries.ITEM, id), e.getValue()});
        }
        byItem = Map.copyOf(items);
        byTag = List.copyOf(tagList);
        if (!items.isEmpty() || !tagList.isEmpty()) LOGGER.info("[textmeta] loaded tooltip lines for {} item(s) and {} tag(s)", items.size(), tagList.size());
    }

    /** このアイテムのツールチップに追加する翻訳キー(無ければ null)。 */
    @SuppressWarnings("unchecked")
    @Nullable
    public static List<String> keysFor(ItemStack stack) {
        Map<String, List<String>> items = byItem;
        List<Object[]> tags = byTag;
        if (items.isEmpty() && tags.isEmpty()) return null;
        List<String> out = null;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id != null) {
            List<String> k = items.get(id.toString());
            if (k != null) out = new ArrayList<>(k);
        }
        for (Object[] t : tags) {
            if (stack.is((TagKey<Item>) t[0])) {
                if (out == null) out = new ArrayList<>();
                out.addAll((List<String>) t[1]);
            }
        }
        return out;
    }
}
