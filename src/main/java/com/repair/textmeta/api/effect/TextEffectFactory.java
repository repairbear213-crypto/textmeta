package com.repair.textmeta.api.effect;

@FunctionalInterface
public interface TextEffectFactory {
    TextEffect create(EffectParams params);
}
