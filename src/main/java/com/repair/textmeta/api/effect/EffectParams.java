package com.repair.textmeta.api.effect;

import net.minecraft.network.chat.TextColor;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** ステップの引数(グローバルのextrasを下敷きにしたもの)。生成時に1回だけ読む想定。 */
public final class EffectParams {
    private final Map<String, String> map;

    /** 演出が読んだ引数の名前(指定の誤記を見つけるため)。 */
    private final Set<String> used = new HashSet<>();

    public EffectParams(Map<String, String> map) { this.map = map; }

    boolean wasRead(String key) { return used.contains(key); }

    private String get(String key) { used.add(key); return map.get(key); }

    public boolean has(String key) { used.add(key); return map.containsKey(key); }

    public float num(String key, float def) {
        String v = get(key);
        if (v == null) return def;
        try {
            float f = Float.parseFloat(v.trim());
            return Float.isFinite(f) ? f : def;
        } catch (NumberFormatException e) { return def; }
    }

    @Nullable
    public String str(String key, @Nullable String def) {
        String v = get(key);
        return v == null ? def : v.trim().toLowerCase(Locale.ROOT);
    }

    /** 大文字小文字を変えない文字列(表示する文章など)。 */
    @Nullable
    public String raw(String key, @Nullable String def) {
        String v = get(key);
        return v == null ? def : v.trim();
    }

    /** 真偽。"0" "false" "no" "off" が偽、それ以外(値あり)は真。 */
    public boolean flag(String key, boolean def) {
        String v = str(key, null);
        if (v == null) return def;
        return !(v.equals("0") || v.equals("false") || v.equals("no") || v.equals("off"));
    }

    /** 色。"none" は -1(元の色)。解釈できなければ def。 */
    public int color(String key, int def) {
        String v = str(key, null);
        if (v == null) return def;
        if (v.isEmpty() || v.equals("none")) return -1;
        TextColor c = TextColor.parseColor(v).result().orElse(null);
        return c == null ? def : (c.getValue() & 0xFFFFFF);
    }
}
