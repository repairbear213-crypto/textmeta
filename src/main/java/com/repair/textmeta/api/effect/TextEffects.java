package com.repair.textmeta.api.effect;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 演出の登録所。他Modは register() で独自演出を追加できる(名前空間無しの指定は textmeta:)。 */
public final class TextEffects {
    private static final Map<ResourceLocation, TextEffectFactory> REGISTRY = new ConcurrentHashMap<>();

    private TextEffects() {}

    public static void register(ResourceLocation id, TextEffectFactory factory) { REGISTRY.put(id, factory); }

    @Nullable
    public static TextEffectFactory factory(ResourceLocation id) { return REGISTRY.get(id); }

    static { BuiltinEffects.register(); }
}
