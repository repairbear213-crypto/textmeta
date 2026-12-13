package com.repair.textmeta.api.effect;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 演出の登録所。他Modは register() で独自演出を追加できる(名前空間無しの指定は textmeta:)。
 * 追加した演出は、デモ画面(/textmetademo)の「Effects」タブに一覧とプレビューが自動で表示される。
 */
public final class TextEffects {
    private static final Map<ResourceLocation, TextEffectFactory> REGISTRY = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, EffectInfo> INFO = new ConcurrentHashMap<>();

    private TextEffects() {}

    public static void register(ResourceLocation id, TextEffectFactory factory) { REGISTRY.put(id, factory); }

    public static void register(ResourceLocation id, TextEffectFactory factory, EffectInfo info) {
        REGISTRY.put(id, factory);
        INFO.put(id, info);
    }

    @Nullable
    public static TextEffectFactory factory(ResourceLocation id) { return REGISTRY.get(id); }

    @Nullable
    public static EffectInfo info(ResourceLocation id) { return INFO.get(id); }

    /** 登録済みの全キー(textmeta の標準演出が先、続いて他Modの演出を名前順)。 */
    public static List<ResourceLocation> ids() {
        List<ResourceLocation> list = new ArrayList<>(REGISTRY.keySet());
        list.sort((a, b) -> {
            boolean ta = a.getNamespace().equals("textmeta"), tb = b.getNamespace().equals("textmeta");
            if (ta != tb) return ta ? -1 : 1;
            return a.compareTo(b);
        });
        return list;
    }

    static { BuiltinEffects.register(); }
}
