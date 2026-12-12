package com.repair.textmeta.api.effect;

import net.minecraft.network.chat.TextColor;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Map;

/** ステップの引数(グローバルのextrasを下敷きにしたもの)。生成時に1回だけ読む想定。 */
public final class EffectParams {
    private final Map<String, String> map;

    public EffectParams(Map<String, String> map) { this.map = map; }

    public boolean has(String key) { return map.containsKey(key); }

    public float num(String key, float def) {
        String v = map.get(key);
        if (v == null) return def;
        try {
            float f = Float.parseFloat(v.trim());
            return Float.isFinite(f) ? f : def;
        } catch (NumberFormatException e) { return def; }
    }

    @Nullable
    public String str(String key, @Nullable String def) {
        String v = map.get(key);
        return v == null ? def : v.trim().toLowerCase(Locale.ROOT);
    }

    /** 色。"none" は -1(元の色)。解釈できなければ def。 */
    public int color(String key, int def) {
        String v = str(key, null);
        if (v == null) return def;
        if (v.isEmpty() || v.equals("none")) return -1;
        TextColor c = TextColor.parseColor(v);
        return c == null ? def : (c.getValue() & 0xFFFFFF);
    }
}
