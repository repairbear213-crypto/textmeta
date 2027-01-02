package com.repair.textmeta.api;

import com.repair.textmeta.api.effect.GlyphState;
import com.repair.textmeta.api.effect.Timeline;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
    /** script: 上付き / 下付き。emphasis: 傍点の種類。線の種類: 二重線 / 破線 / 点線。 */
    public static final int SUPERSCRIPT = 1, SUBSCRIPT = 2;
    public static final int EMPHASIS_DOT = 1, EMPHASIS_CIRCLE = 2;
    public static final int LINE_DOUBLE = 1, LINE_DASHED = 2, LINE_DOTTED = 3;
    public static final int MAX_LINK_LENGTH = 256, MAX_FX_ADD = 4;
    private static final int LINK_COLOR = 0x5555FF;
    public static final float MIN_SIZE = 0.25f, MAX_SIZE = 4f;
    public static final int MAX_RUBY_LENGTH = 64, MAX_EXTRAS = 8, MAX_VALUE_LENGTH = 64, MAX_FX_LENGTH = 1000;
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
    private final float opacity;                // 1 = 不透明
    private final int outline;                  // 縁取りの色(0xRRGGBB)。-1 = なし
    private final float blur;                   // にじみ度(0 = なし)
    private final int script, emphasis, underlineStyle, strikeStyle;
    @Nullable private final String link;        // クリックで開く URL(http/https のみ)
    private final boolean forceColor;           // 翻訳キー定義で、元の文字に付いている色を上書きする
    private final float outlineWidth;           // 縁取りの太さ(px)
    private final float intensity;              // このレイヤの演出の強さ(0〜1)。設定の「演出の強さ」と掛け合わされる
    private final List<String> fxAdd;           // 別レイヤとして重ねる演出(fx_add)
    private final boolean wantsBase;
    private final boolean statics;              // 演出を使わない静的な描画指定を持つか
    private final boolean custom;
    private final int hash;

    private TextMeta(Builder b) {
        color = b.color; size = b.size; font = b.font; flags = b.flags; ruby = b.ruby; fx = b.fx;
        wantsBase = b.ruby != null || (b.fx != null && b.fx.contains("shuffle"));
        rubySize = b.rubySize; base = wantsBase ? b.base : null; styleKey = b.styleKey;
        opacity = b.opacity; outline = b.outline; blur = b.blur; script = b.script; emphasis = b.emphasis;
        underlineStyle = b.underlineStyle; strikeStyle = b.strikeStyle; link = b.link; forceColor = b.forceColor;
        outlineWidth = b.outlineWidth; intensity = b.intensity; fxAdd = List.copyOf(b.fxAdd);
        statics = opacity != 1f || outline >= 0 || blur > 0f || script != 0 || emphasis != 0
                || underlineStyle != 0 || strikeStyle != 0 || link != null;
        cooldownMin = b.cdMin; cooldownMax = Math.max(b.cdMin, b.cdMax);
        stagger = b.stagger; delay = b.delay; repeat = b.repeat;
        extras = b.extras.isEmpty() ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(b.extras));
        timeline = fx == null ? null : Timeline.compile(fx, extras, cooldownMin, cooldownMax, stagger, delay, repeat);
        custom = size != 1f || ruby != null || timeline != null || styleKey != null || statics;
        hash = Objects.hash(color, size, font, flags, ruby, rubySize, base, styleKey, fx, cooldownMin, cooldownMax, stagger, delay, repeat, extras,
                opacity, outline, blur, script, emphasis, underlineStyle, strikeStyle, link, forceColor, outlineWidth, intensity, fxAdd);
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
    public float opacity() { return opacity; }
    public int outline() { return outline; }
    public float blur() { return blur; }
    public int script() { return script; }
    public int emphasis() { return emphasis; }
    public int underlineStyle() { return underlineStyle; }
    public int strikeStyle() { return strikeStyle; }
    @Nullable public String link() { return link; }
    /** 翻訳キーの定義(key_styles)で、文字に元から付いている色よりもこの色を優先するか。 */
    public boolean forceColor() { return forceColor; }
    public float outlineWidth() { return outlineWidth; }
    public float intensity() { return intensity; }
    /** 別レイヤとして重ねる演出(fx_add)。 */
    public List<String> fxAdd() { return fxAdd; }

    /**
     * fx_add を別のレイヤに展開した一覧(外側→内側)。fx_add が無ければ自分だけ。
     * 追加の演出は、元のレイヤと同じ cooldown / stagger / delay / repeat / 共通パラメータを持つ独立したタイムラインとして同時に再生される。
     */
    public List<TextMeta> expand() {
        if (fxAdd.isEmpty()) return List.of(this);
        List<TextMeta> out = new ArrayList<>(1 + fxAdd.size());
        Builder self = toBuilder();
        self.fxAdd.clear();
        out.add(self.build());
        for (String spec : fxAdd) {
            Builder d = new Builder();
            d.cdMin = cooldownMin; d.cdMax = cooldownMax; d.stagger = stagger; d.delay = delay; d.repeat = repeat;
            d.extras.putAll(extras);
            d.intensity = intensity;
            d.base = base;
            d.fx(spec);
            TextMeta m = d.build();
            if (m.timeline() != null) out.add(m);
        }
        return out;
    }

    /** layers の中に fx_add を持つものがあれば展開した一覧、無ければそのまま。 */
    public static List<TextMeta> expandAll(List<TextMeta> layers) {
        boolean any = false;
        for (TextMeta m : layers) if (!m.fxAdd.isEmpty()) { any = true; break; }
        if (!any) return layers;
        List<TextMeta> out = new ArrayList<>(layers.size() + 2);
        for (TextMeta m : layers) out.addAll(m.expand());
        return out;
    }
    /** 本文(base)を保持する必要があるか(ルビ、または shuffle のように他の文字を参照する演出)。 */
    public boolean needsBase() { return wantsBase; }
    /** 不透明度・縁取り・にじみ・上付き下付き・傍点・線の種類のいずれかを持つか(演出の有無に関係なく描画に反映される)。 */
    public boolean hasStatic() { return statics; }
    /** 演出(コンパイル済み)。無ければ null。再生状態を内部に持つため描画スレッド専用。 */
    @Nullable public Timeline timeline() { return timeline; }

    public Builder toBuilder() {
        Builder b = new Builder();
        b.color = color; b.size = size; b.font = font; b.flags = flags; b.ruby = ruby; b.rubySize = rubySize;
        b.base = base; b.styleKey = styleKey; b.fx = fx; b.cdMin = cooldownMin; b.cdMax = cooldownMax; b.stagger = stagger;
        b.delay = delay; b.repeat = repeat; b.extras.putAll(extras);
        b.opacity = opacity; b.outline = outline; b.blur = blur; b.script = script; b.emphasis = emphasis;
        b.underlineStyle = underlineStyle; b.strikeStyle = strikeStyle; b.link = link; b.forceColor = forceColor;
        b.outlineWidth = outlineWidth; b.intensity = intensity; b.fxAdd.addAll(fxAdd);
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
        if (o.opacity != 1f) b.opacity = o.opacity;
        if (o.outline >= 0) b.outline = o.outline;
        if (o.blur > 0f) b.blur = o.blur;
        if (o.script != 0) b.script = o.script;
        if (o.emphasis != 0) b.emphasis = o.emphasis;
        if (o.underlineStyle != 0) b.underlineStyle = o.underlineStyle;
        if (o.strikeStyle != 0) b.strikeStyle = o.strikeStyle;
        if (o.link != null) b.link = o.link;
        if (o.forceColor) b.forceColor = true;
        if (o.outlineWidth != GlyphState.DEFAULT_OUTLINE_WIDTH) b.outlineWidth = o.outlineWidth;
        if (o.intensity != 1f) b.intensity = o.intensity;
        for (String a : o.fxAdd) if (b.fxAdd.size() < MAX_FX_ADD) b.fxAdd.add(a);     // 定義側の fx_add に、参照側の fx_add を足す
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

    public boolean isEmpty() {
        return color < 0 && size == 1f && font == null && flags == 0 && ruby == null && fx == null && styleKey == null
                && !statics && link == null && fxAdd.isEmpty();
    }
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
        if (link != null) {
            // 色の指定が無ければリンクらしい青にする。飛び先は必ずホバーで確認できる(クリック時は vanilla の確認画面が出る)
            s = s.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, link))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(link)))
                    .withUnderlined(true);
            if (color < 0) s = s.withColor(TextColor.fromRgb(LINK_COLOR));
        }
        return s;
    }

    /** vanilla部分 + (独自要素があれば)insertion に符号化したもの。単一レイヤ用。 */
    public Style toStyle() {
        Style s = vanillaStyle();
        List<TextMeta> custom = null;
        for (TextMeta m : expand()) {                        // fx_add があれば、別レイヤに展開して重ねる
            if (m.custom) { if (custom == null) custom = new ArrayList<>(); custom.add(m); }
        }
        return custom == null ? s : s.withInsertion(TextMetaCodec.encodeStack(custom));
    }

    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TextMeta t)) return false;
        return color == t.color && Float.compare(size, t.size) == 0 && flags == t.flags
                && Objects.equals(font, t.font) && Objects.equals(ruby, t.ruby) && Objects.equals(base, t.base)
                && rubySize == t.rubySize && Objects.equals(styleKey, t.styleKey) && Objects.equals(fx, t.fx)
                && cooldownMin == t.cooldownMin && cooldownMax == t.cooldownMax && stagger == t.stagger
                && delay == t.delay && repeat == t.repeat && extras.equals(t.extras)
                && opacity == t.opacity && outline == t.outline && blur == t.blur && script == t.script
                && emphasis == t.emphasis && underlineStyle == t.underlineStyle && strikeStyle == t.strikeStyle
                && Objects.equals(link, t.link) && forceColor == t.forceColor
                && outlineWidth == t.outlineWidth && intensity == t.intensity && fxAdd.equals(t.fxAdd);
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
        float opacity = 1f;
        int outline = -1;
        float blur;
        int script, emphasis, underlineStyle, strikeStyle;
        String link;
        boolean forceColor;
        float outlineWidth = GlyphState.DEFAULT_OUTLINE_WIDTH;
        float intensity = 1f;
        final List<String> fxAdd = new ArrayList<>();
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
        public Builder outlineWidth(float v) { if (Float.isFinite(v)) outlineWidth = Mth.clamp(v, 0.1f, 2f); return this; }
        public Builder intensity(float v) { if (Float.isFinite(v)) intensity = Mth.clamp(v, 0f, 1f); return this; }
        /** 別レイヤとして重ねる演出を1つ足す(空なら全部消す)。 */
        public Builder addFx(@Nullable String spec) {
            if (spec == null || spec.trim().isEmpty()) { fxAdd.clear(); return this; }
            String v = spec.trim();
            if (v.length() <= MAX_FX_LENGTH && fxAdd.size() < MAX_FX_ADD) fxAdd.add(v);
            return this;
        }
        public Builder opacity(float v) { if (Float.isFinite(v)) opacity = Mth.clamp(v, 0f, 1f); return this; }
        public Builder outline(int rgb) { outline = rgb < 0 ? -1 : (rgb & 0xFFFFFF); return this; }
        public Builder blur(float v) { if (Float.isFinite(v)) blur = Mth.clamp(v, 0f, 1f); return this; }
        public Builder script(int v) { script = (v == SUPERSCRIPT || v == SUBSCRIPT) ? v : 0; return this; }
        public Builder emphasis(int v) { emphasis = (v == EMPHASIS_DOT || v == EMPHASIS_CIRCLE) ? v : 0; return this; }
        public Builder underlineStyle(int v) { underlineStyle = Mth.clamp(v, 0, 3); return this; }
        public Builder strikeStyle(int v) { strikeStyle = Mth.clamp(v, 0, 3); return this; }
        /** http / https のみ。それ以外や長すぎる値は無効(リンクなし)にする。 */
        public Builder link(@Nullable String url) {
            if (url == null) { link = null; return this; }
            String v = url.trim();
            String l = v.toLowerCase(Locale.ROOT);
            boolean ok = (l.startsWith("https://") || l.startsWith("http://")) && v.length() <= MAX_LINK_LENGTH
                    && v.length() > 8 && v.indexOf(' ') < 0;
            link = ok ? v : null;
            return this;
        }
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
                        TextColor c = TextColor.parseColor(value.trim().toLowerCase(Locale.ROOT)).result().orElse(null);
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
                case "underline", "underlined" -> line(true, value);
                case "strike", "strikethrough" -> line(false, value);
                case "opacity", "alpha" -> { Float f = parseFloat(value); if (f != null) opacity(f); }
                case "outline", "outline_color", "edge" -> {
                    if (value != null) {
                        TextColor c = TextColor.parseColor(value.trim().toLowerCase(Locale.ROOT)).result().orElse(null);
                        if (c != null) outline(c.getValue());
                    }
                }
                case "blur", "bleed" -> { Float f = parseFloat(value); blur(f != null ? f : 0.5f); }
                case "sup", "superscript" -> script = truthy(value) ? SUPERSCRIPT : (script == SUPERSCRIPT ? 0 : script);
                case "sub", "subscript" -> script = truthy(value) ? SUBSCRIPT : (script == SUBSCRIPT ? 0 : script);
                case "script" -> {
                    String v = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
                    script = switch (v) { case "sup", "super", "superscript" -> SUPERSCRIPT; case "sub", "subscript" -> SUBSCRIPT; default -> 0; };
                }
                case "emphasis", "dots" -> {
                    String v = value == null ? "dot" : value.trim().toLowerCase(Locale.ROOT);
                    emphasis = switch (v) { case "dot", "sesame", "true", "1" -> EMPHASIS_DOT; case "circle", "ring" -> EMPHASIS_CIRCLE; default -> 0; };
                }
                case "link", "url" -> link(value);
                case "force_color", "override_color", "force" -> forceColor = truthy(value);
                case "outline_width", "outline_size" -> { Float f = parseFloat(value); if (f != null) outlineWidth(f); }
                case "intensity", "strength" -> { Float f = parseFloat(value); if (f != null) intensity(f); }
                case "fx_add", "add_fx" -> addFx(value);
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
                case "once" -> { if (truthy(value)) repeat(1); }
                default -> {
                    if (value != null) extra(key, value);
                    else if (key.startsWith("#")) {                          // 短い書き方: 色だけ  "#A0522D"
                        TextColor c = TextColor.parseColor(key).result().orElse(null);
                        if (c != null) color(c.getValue());
                    } else {                                                 // 短い書き方: 定義済みの名前付きスタイル  "wood"
                        String name = StyleRegistry.normalize(key);
                        if (name != null && StyleRegistry.get(name) != null) styleKey = name;
                    }
                }
            }
            return this;
        }

        public TextMeta build() { return new TextMeta(this); }

        /** underline / strike: 値が double・dashed・dotted なら線の種類を指定(標準の線は solid か値なし)、false で解除。 */
        private void line(boolean underline, @Nullable String value) {
            String v = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
            int style = switch (v) {
                case "double" -> LINE_DOUBLE;
                case "dashed", "dash" -> LINE_DASHED;
                case "dotted", "dot" -> LINE_DOTTED;
                default -> 0;
            };
            boolean on = style != 0 || truthy(value);
            flag(underline ? UNDERLINE : STRIKETHROUGH, on);
            if (underline) underlineStyle = on ? style : 0; else strikeStyle = on ? style : 0;
        }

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
