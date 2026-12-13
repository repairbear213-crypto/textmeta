package com.repair.textmeta.api;

import com.repair.textmeta.api.effect.Timeline;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * 文字(の連なり)に付与するメタデータ。不変。
 * color/bold/italic/underline/strike/obfuscated/font は vanilla の Style に変換(どこでも描画される)。
 * size/ruby/fx(演出)は Style#insertion に符号化して運ぶ(同期・保存が追加実装なしで動く)。
 */
public final class TextMeta {
    public static final int BOLD = 1, ITALIC = 2, UNDERLINE = 4, STRIKETHROUGH = 8, OBFUSCATED = 16;
    public static final float MIN_SIZE = 0.25f, MAX_SIZE = 4f;
    public static final int MAX_RUBY_LENGTH = 64, MAX_EXTRAS = 8, MAX_VALUE_LENGTH = 64, MAX_FX_LENGTH = 400;
    public static final TextMeta EMPTY = new Builder().build();

    private final int color;
    private final float size;
    @Nullable private final ResourceLocation font;
    private final int flags;
    @Nullable private final String ruby;
    private final float rubySize;               // 0 = 設定の既定値を使う
    @Nullable private final String base;        // ルビを振る本文(幅計算用)。パーサが自動で入れる
    @Nullable private final String styleKey;    // metadata_key(未解決の場合のみ保持。解決済みなら null)
    @Nullable private final String fx;
    private final float cooldownMin, cooldownMax, stagger, delay;
    private final int repeat;
    private final Map<String, String> extras;
    @Nullable private final Timeline timeline;
    private final boolean custom;
    private final int hash;

    private TextMeta(Builder b) {
        color = b.color; size = b.size; font = b.font; flags = b.flags; ruby = b.ruby; fx = b.fx;
        rubySize = b.rubySize; base = b.ruby == null ? null : b.base; styleKey = b.styleKey;
        cooldownMin = b.cdMin; cooldownMax = Math.max(b.cdMin, b.cdMax);
        stagger = b.stagger; delay = b.delay; repeat = b.repeat;
        extras = b.extras.isEmpty() ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(b.extras));
        timeline = fx == null ? null : Timeline.compile(fx, extras, cooldownMin, cooldownMax, stagger, delay, repeat);
        custom = size != 1f || ruby != null || timeline != null || styleKey != null;
        hash = Objects.hash(color, size, font, flags, ruby, rubySize, base, styleKey, fx, cooldownMin, cooldownMax, stagger, delay, repeat, extras);
    }

    public int color() { return color; }
    public float size() { return size; }
    @Nullable public ResourceLocation font() { return font; }
    public boolean has(int flag) { return (flags & flag) != 0; }
    @Nullable public String ruby() { return ruby; }
    public float rubySize() { return rubySize; }
    @Nullable public String base() { return base; }
    @Nullable public String styleKey() { return styleKey; }
    @Nullable public String fx() { return fx; }
    public float cooldownMin() { return cooldownMin; }
    public float cooldownMax() { return cooldownMax; }
    public float stagger() { return stagger; }
    public float delay() { return delay; }
    public int repeat() { return repeat; }
    public Map<String, String> extras() { return extras; }
    /** 演出(コンパイル済み)。無ければ null。再生状態を内部に持つため描画スレッド専用。 */
    @Nullable public Timeline timeline() { return timeline; }

    public Builder toBuilder() {
        Builder b = new Builder();
        b.color = color; b.size = size; b.font = font; b.flags = flags; b.ruby = ruby; b.rubySize = rubySize;
        b.base = base; b.styleKey = styleKey; b.fx = fx; b.cdMin = cooldownMin; b.cdMax = cooldownMax; b.stagger = stagger;
        b.delay = delay; b.repeat = repeat; b.extras.putAll(extras);
        return b;
    }

    /** 明示された(既定値と異なる)値だけを上書きして重ねる。metadata_key の解決に使う。結果の styleKey は null。 */
    public TextMeta overlay(TextMeta o) {
        Builder b = toBuilder();
        if (o.color >= 0) b.color = o.color;
        if (o.size != 1f) b.size = o.size;
        if (o.font != null) b.font = o.font;
        b.flags |= o.flags;
        if (o.ruby != null) b.ruby = o.ruby;
        if (o.rubySize > 0f) b.rubySize = o.rubySize;
        if (o.base != null) b.base = o.base;
        if (o.fx != null) b.fx = o.fx;
        if (o.cooldownMin > 0f || o.cooldownMax > 0f) { b.cdMin = o.cooldownMin; b.cdMax = o.cooldownMax; }
        if (o.stagger != 0f) b.stagger = o.stagger;
        if (o.delay != 0f) b.delay = o.delay;
        if (o.repeat != 0) b.repeat = o.repeat;
        for (Map.Entry<String, String> e : o.extras.entrySet()) b.extra(e.getKey(), e.getValue());
        b.styleKey = null;
        return b.build();
    }

    public TextMeta withoutStyleKey() {
        if (styleKey == null) return this;
        Builder b = toBuilder();
        b.styleKey = null;
        return b.build();
    }

    public TextMeta withBase(@Nullable String newBase) {
        Builder b = toBuilder();
        b.base(newBase);
        return b.build();
    }

    public boolean isEmpty() { return color < 0 && size == 1f && font == null && flags == 0 && ruby == null && fx == null && styleKey == null; }
    /** vanilla では表現できない要素(size/ruby/演出)を含むか */
    public boolean needsCustomRender() { return custom; }

    /** vanilla で表現できる部分(色・装飾・フォント)だけの Style。 */
    public Style vanillaStyle() {
        Style s = Style.EMPTY;
        if (color >= 0) s = s.withColor(TextColor.fromRgb(color));
        if (has(BOLD)) s = s.withBold(true);
        if (has(ITALIC)) s = s.withItalic(true);
        if (has(UNDERLINE)) s = s.withUnderlined(true);
        if (has(STRIKETHROUGH)) s = s.withStrikethrough(true);
        if (has(OBFUSCATED)) s = s.withObfuscated(true);
        if (font != null) s = s.withFont(font);
        return s;
    }

    /** vanilla部分 + (独自要素があれば)insertion に符号化したもの。単一レイヤ用。 */
    public Style toStyle() {
        Style s = vanillaStyle();
        return custom ? s.withInsertion(TextMetaCodec.encode(this)) : s;
    }

    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TextMeta t)) return false;
        return color == t.color && Float.compare(size, t.size) == 0 && flags == t.flags
                && Objects.equals(font, t.font) && Objects.equals(ruby, t.ruby) && Objects.equals(base, t.base)
                && rubySize == t.rubySize && Objects.equals(styleKey, t.styleKey) && Objects.equals(fx, t.fx)
                && cooldownMin == t.cooldownMin && cooldownMax == t.cooldownMax && stagger == t.stagger
                && delay == t.delay && repeat == t.repeat && extras.equals(t.extras);
    }
    @Override public int hashCode() { return hash; }

    // ------------------------------------------------------------------
    public static final class Builder {
        private static final Pattern KEY = Pattern.compile("[a-z0-9_.]{1,32}");
        int color = -1;
        float size = 1f;
        ResourceLocation font;
        int flags;
        String ruby;
        float rubySize;
        String base;
        String styleKey;
        String fx;
        float cdMin, cdMax, stagger, delay;
        int repeat;
        final Map<String, String> extras = new TreeMap<>();

        public Builder color(int rgb) { color = rgb & 0xFFFFFF; return this; }
        public Builder size(float s) { if (Float.isFinite(s)) size = Mth.clamp(s, MIN_SIZE, MAX_SIZE); return this; }
        public Builder font(@Nullable ResourceLocation f) { font = f; return this; }
        public Builder flag(int flag, boolean on) { flags = on ? (flags | flag) : (flags & ~flag); return this; }
        public Builder ruby(@Nullable String r) {
            if (r == null || r.isBlank()) { ruby = null; return this; }
            ruby = r.length() > MAX_RUBY_LENGTH ? r.substring(0, MAX_RUBY_LENGTH) : r;
            return this;
        }
        public Builder rubySize(float v) { if (Float.isFinite(v)) rubySize = v <= 0f ? 0f : Mth.clamp(v, 0.25f, 1f); return this; }
        public Builder base(@Nullable String b) {
            base = (b == null || b.isEmpty()) ? null : (b.length() > MAX_RUBY_LENGTH ? b.substring(0, MAX_RUBY_LENGTH) : b);
            return this;
        }
        public Builder styleKey(@Nullable String key) { styleKey = key == null ? null : StyleRegistry.normalize(key); return this; }
        public Builder fx(@Nullable String spec) {
            if (spec == null) { fx = null; return this; }
            String v = spec.trim();
            fx = (v.isEmpty() || v.length() > MAX_FX_LENGTH) ? null : v;
            return this;
        }
        public Builder cooldown(float min, float max) {
            if (!Float.isFinite(min) || !Float.isFinite(max)) return this;
            cdMin = Mth.clamp(min, 0f, 3600f);
            cdMax = Mth.clamp(Math.max(min, max), 0f, 3600f);
            return this;
        }
        public Builder stagger(float v) { if (Float.isFinite(v)) stagger = Mth.clamp(v, 0f, 5f); return this; }
        public Builder delay(float v) { if (Float.isFinite(v)) delay = Mth.clamp(v, 0f, 3600f); return this; }
        public Builder repeat(int v) { repeat = Mth.clamp(v, 0, 1000); return this; }
        public Builder extra(String key, String value) {
            if (KEY.matcher(key).matches() && value.length() <= MAX_VALUE_LENGTH
                    && (extras.size() < MAX_EXTRAS || extras.containsKey(key))) {
                extras.put(key, value.trim());
            }
            return this;
        }

        /** マークアップ/符号化文字列の key=value を解釈。未知のキーは演出パラメータ(extras)として保持。 */
        public Builder set(String rawKey, @Nullable String value) {
            String key = rawKey.toLowerCase(Locale.ROOT);
            switch (key) {
                case "color", "colour" -> {
                    if (value != null) {
                        TextColor c = TextColor.parseColor(value.trim().toLowerCase(Locale.ROOT));
                        if (c != null) color(c.getValue());
                    }
                }
                case "size", "font_size" -> { Float f = parseFloat(value); if (f != null) size(f); }
                case "font", "font_family" -> {
                    if (value != null) {
                        ResourceLocation r = ResourceLocation.tryParse(value.trim().toLowerCase(Locale.ROOT));
                        if (r != null) font = r;
                    }
                }
                case "bold" -> flag(BOLD, truthy(value));
                case "italic" -> flag(ITALIC, truthy(value));
                case "underline", "underlined" -> flag(UNDERLINE, truthy(value));
                case "strike", "strikethrough" -> flag(STRIKETHROUGH, truthy(value));
                case "obfuscated", "magic" -> flag(OBFUSCATED, truthy(value));
                case "format" -> {
                    if (value != null) for (String part : value.toLowerCase(Locale.ROOT).split("[|+\\s]+")) {
                        if (!part.isEmpty() && !part.equals("format")) set(part, null);
                    }
                }
                case "ruby", "rubi" -> ruby(value);
                case "metadata_key", "style", "mk" -> styleKey(value);
                case "ruby_size", "rubysize" -> { Float f = parseFloat(value); if (f != null) rubySize(f); }
                case "fx", "mod_format" -> fx(value);
                case "cooldown" -> {
                    if (value != null) {
                        String[] r = value.split("~", 2);
                        Float a = parseFloat(r[0]);
                        Float c = r.length > 1 ? parseFloat(r[1]) : a;
                        if (a != null && c != null) cooldown(a, c);
                    }
                }
                case "stagger" -> { Float f = parseFloat(value); if (f != null) stagger(f); }
                case "delay" -> { Float f = parseFloat(value); if (f != null) delay(f); }
                case "repeat" -> { Float f = parseFloat(value); if (f != null) repeat(f.intValue()); }
                default -> { if (value != null) extra(key, value); }
            }
            return this;
        }

        public TextMeta build() { return new TextMeta(this); }

        private static boolean truthy(@Nullable String v) {
            return v == null || !(v.trim().equalsIgnoreCase("false") || v.trim().equals("0"));
        }

        @Nullable static Float parseFloat(@Nullable String v) {
            if (v == null) return null;
            try {
                float f = Float.parseFloat(v.trim());
                return Float.isFinite(f) ? f : null;
            } catch (NumberFormatException e) { return null; }
        }
    }
}
