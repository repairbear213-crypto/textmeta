package com.repair.textmeta.api;

import com.google.common.cache.CacheBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * key_styles の分類指定。
 * "@enchantment:curse" / "@item:#タグ" / "@entity:分類" / "@attribute"
 * 翻訳キーごとの判定結果は記憶し、定義の再読み込みとタグの更新で作り直す。
 */
public final class CategoryStyles {
    private record Selector(String source, Predicate<String> test) {}

    private static volatile List<Selector> selectors = List.of();
    private static final Map<String, String> CACHE =                              // 該当なしは ""
            CacheBuilder.newBuilder().maximumSize(8192).<String, String>build().asMap();

    private CategoryStyles() {}

    /** 分類指定として解釈できるか。 */
    public static boolean isValid(String key) { return parse(key) != null; }

    /** 分類指定に当てはまるかの判定。分類指定として解釈できなければ null。 */
    @Nullable
    public static Predicate<String> predicate(String key) {
        Selector s = parse(key);
        return s == null ? null : s.test();
    }

    /** @param keys 定義順。複数に当てはまる場合は、後に定義したものが優先される。 */
    static void set(Collection<String> keys) {
        List<Selector> list = new ArrayList<>();
        for (String k : keys) {
            Selector s = parse(k);
            if (s != null) list.add(s);
        }
        selectors = List.copyOf(list);
        CACHE.clear();
    }

    /** タグが更新されたときに呼ぶ。 */
    public static void invalidate() { CACHE.clear(); }

    /** 翻訳キーに当てはまる分類指定。無ければ null。 */
    @Nullable
    static String match(String key) {
        List<Selector> list = selectors;
        if (list.isEmpty()) return null;
        String found = CACHE.get(key);
        if (found == null) {
            found = "";
            for (Selector s : list) if (s.test().test(key)) found = s.source();
            CACHE.put(key, found);
        }
        return found.isEmpty() ? null : found;
    }

    @Nullable
    private static Selector parse(String k) {
        if (k.equals("@enchantment:curse")) {
            Lookup<net.minecraft.world.item.enchantment.Enchantment> l = new Lookup<>(
                    () -> ForgeRegistries.ENCHANTMENTS, e -> e.getDescriptionId());
            return new Selector(k, key -> { var e = l.get(key); return e != null && e.isCurse(); });
        }
        if (k.startsWith("@item:#")) {
            ResourceLocation id = ResourceLocation.tryParse(k.substring("@item:#".length()));
            if (id == null) return null;
            TagKey<Item> tag = TagKey.create(Registries.ITEM, id);
            return new Selector(k, key -> { Item i = ITEMS.get(key); return i != null && new ItemStack(i).is(tag); });
        }
        if (k.startsWith("@entity:")) {
            String category = k.substring("@entity:".length()).toUpperCase(Locale.ROOT);
            for (net.minecraft.world.entity.MobCategory c : net.minecraft.world.entity.MobCategory.values()) {
                if (!c.name().equals(category)) continue;
                return new Selector(k, key -> { var t = ENTITIES.get(key); return t != null && t.getCategory() == c; });
            }
            return null;
        }
        if (k.equals("@attribute")) return new Selector(k, key -> ATTRIBUTES.get(key) != null);
        return null;
    }

    private static final Lookup<Item> ITEMS = new Lookup<>(() -> ForgeRegistries.ITEMS, i -> i.getDescriptionId());
    private static final Lookup<net.minecraft.world.entity.EntityType<?>> ENTITIES =
            new Lookup<>(() -> ForgeRegistries.ENTITY_TYPES, t -> t.getDescriptionId());
    private static final Lookup<net.minecraft.world.entity.ai.attributes.Attribute> ATTRIBUTES =
            new Lookup<>(() -> ForgeRegistries.ATTRIBUTES, a -> a.getDescriptionId());

    /** 翻訳キー → 登録物の対応表。最初に使うときに1回だけ作る(登録は起動時に終わっている)。 */
    private static final class Lookup<T> {
        private final java.util.function.Supplier<Iterable<T>> registry;
        private final Function<T, String> id;
        private volatile Map<String, T> map;

        Lookup(java.util.function.Supplier<Iterable<T>> registry, Function<T, String> id) {
            this.registry = registry;
            this.id = id;
        }

        @Nullable
        T get(String key) {
            Map<String, T> m = map;
            if (m == null) {
                m = new HashMap<>();
                for (T value : registry.get()) m.put(id.apply(value), value);
                map = m;
            }
            return m.get(key);
        }
    }
}
