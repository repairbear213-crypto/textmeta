package com.repair.textmeta.api;

import com.repair.textmeta.api.effect.GlyphState;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 独自メタデータ(size/ruby/演出)を Style#insertion に載せる符号化。
 * 入れ子の指定は「レイヤのスタック(外側→内側)」として  textmeta;<層0>|<層1>|...  と並べる。
 * 受信文字列は信頼しない(長さ・層数の制限、許可キーのみ、値の検証)。
 * 同じ文字列は同じ TextMeta インスタンスに復号される(演出の再生状態を保持し、run の同一性判定にも使う)。
 */
public final class TextMetaCodec {
    public static final String PREFIX = "textmeta;";
    private static final int MAX_LEN = 3000, MAX_LAYERS = 8;
    private static final TextMeta[] NONE = new TextMeta[0];
    private static final Cache<String, TextMeta> LAYERS = CacheBuilder.newBuilder().maximumSize(2048).build();
    private static final Cache<String, TextMeta[]> STACKS = CacheBuilder.newBuilder().maximumSize(2048).build();

    private TextMetaCodec() {}

    public static String encode(TextMeta m) { return encodeStack(List.of(m)); }

    public static String encodeStack(List<TextMeta> layers) {
        StringBuilder sb = new StringBuilder(PREFIX);
        for (int i = 0; i < layers.size(); i++) {
            if (i > 0) sb.append('|');
            appendLayer(sb, layers.get(i));
        }
        return sb.toString();
    }

    private static void appendLayer(StringBuilder sb, TextMeta m) {
        if (m.size() != 1f) sb.append("size=").append(m.size()).append(';');
        if (m.ruby() != null) { sb.append("ruby="); escape(sb, m.ruby()); sb.append(';'); }
        if (m.rubySize() > 0f) sb.append("ruby_size=").append(m.rubySize()).append(';');
        if (m.base() != null) { sb.append("base="); escape(sb, m.base()); sb.append(';'); }   // base は ruby か shuffle のときだけ保持される
        if (m.opacity() != 1f) sb.append("opacity=").append(m.opacity()).append(';');
        if (m.outline() >= 0) sb.append("outline=#").append(Integer.toHexString(0x1000000 | m.outline()).substring(1)).append(';');
        if (m.blur() > 0f) sb.append("blur=").append(m.blur()).append(';');
        if (m.script() != 0) sb.append("sc=").append(m.script()).append(';');
        if (m.emphasis() != 0) sb.append("em=").append(m.emphasis()).append(';');
        if (m.underlineStyle() != 0) sb.append("ul=").append(m.underlineStyle()).append(';');
        if (m.strikeStyle() != 0) sb.append("st=").append(m.strikeStyle()).append(';');
        if (m.outlineWidth() != GlyphState.DEFAULT_OUTLINE_WIDTH) sb.append("outline_width=").append(m.outlineWidth()).append(';');
        if (m.intensity() != 1f) sb.append("intensity=").append(m.intensity()).append(';');
        if (m.link() != null) { sb.append("link="); escape(sb, m.link()); sb.append(';'); }    // 画面上のクリック判定の目印(クリックの中身は Style の ClickEvent)
        if (m.styleKey() != null) { sb.append("style="); escape(sb, m.styleKey()); sb.append(';'); }
        if (m.fx() != null) { sb.append("fx="); escape(sb, m.fx()); sb.append(';'); }
        if (m.cooldownMin() > 0f || m.cooldownMax() > 0f) {
            sb.append("cooldown=").append(m.cooldownMin()).append('~').append(m.cooldownMax()).append(';');
        }
        if (m.stagger() != 0f) sb.append("stagger=").append(m.stagger()).append(';');
        if (m.delay() != 0f) sb.append("delay=").append(m.delay()).append(';');
        if (m.repeat() != 0) sb.append("repeat=").append(m.repeat()).append(';');
        for (Map.Entry<String, String> e : m.extras().entrySet()) {
            sb.append("p.").append(e.getKey()).append('=');
            escape(sb, e.getValue());
            sb.append(';');
        }
    }

    /** TextMeta形式ならレイヤ配列(外側→内側)を返す。そうでなければ null。結果は共有されるので変更しないこと。 */
    @Nullable
    public static TextMeta[] decodeStack(@Nullable String insertion) {
        if (insertion == null || insertion.length() > MAX_LEN || !insertion.startsWith(PREFIX)) return null;
        TextMeta[] st = STACKS.getIfPresent(insertion);
        if (st == null) {
            st = parseStack(insertion);
            STACKS.put(insertion, st);
        }
        return st.length == 0 ? null : st;
    }

    /** 演出の再生状態をリセットしたい場合などに(以降は新しいインスタンスで先頭から再生)。 */
    public static void clearCache() {
        LAYERS.invalidateAll();
        STACKS.invalidateAll();
    }

    private static TextMeta[] parseStack(String s) {
        List<TextMeta> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int i = PREFIX.length(), n = s.length();
        while (i <= n) {
            if (i == n) { addLayer(out, cur); break; }
            char c = s.charAt(i++);
            if (c == '\\' && i < n) { cur.append(c).append(s.charAt(i++)); continue; }   // エスケープは層の解析まで保持
            if (c == '|') { addLayer(out, cur); cur.setLength(0); if (out.size() >= MAX_LAYERS) break; }
            else cur.append(c);
        }
        return out.isEmpty() ? NONE : out.toArray(new TextMeta[0]);
    }

    private static void addLayer(List<TextMeta> out, StringBuilder raw) {
        if (raw.length() == 0) return;
        String key = raw.toString();
        TextMeta m = LAYERS.getIfPresent(key);
        if (m == null) {
            m = parseLayer(key);
            LAYERS.put(key, m);
        }
        if (m != TextMeta.EMPTY) out.add(m);
    }

    private static TextMeta parseLayer(String s) {
        TextMeta.Builder b = new TextMeta.Builder();
        StringBuilder cur = new StringBuilder();
        int i = 0, n = s.length();
        while (i < n) {
            char c = s.charAt(i++);
            if (c == '\\' && i < n) { cur.append(s.charAt(i++)); continue; }
            if (c == ';') { apply(b, cur.toString()); cur.setLength(0); }
            else cur.append(c);
        }
        if (cur.length() > 0) apply(b, cur.toString());
        TextMeta m = StyleRegistry.resolve(b.build());   // 定義が読み込まれていれば、ここで metadata_key を解決する
        return m.needsCustomRender() ? m : TextMeta.EMPTY;
    }

    private static void apply(TextMeta.Builder b, String entry) {
        int eq = entry.indexOf('=');
        if (eq <= 0) return;
        String k = entry.substring(0, eq), v = entry.substring(eq + 1);
        switch (k) {
            case "size", "ruby", "ruby_size", "style", "fx", "cooldown", "stagger", "delay", "repeat",
                    "opacity", "outline", "blur", "link", "outline_width", "intensity" -> b.set(k, v);
            case "base" -> b.base(v);
            case "sc" -> { Integer i = parseInt(v); if (i != null) b.script(i); }
            case "em" -> { Integer i = parseInt(v); if (i != null) b.emphasis(i); }
            case "ul" -> { Integer i = parseInt(v); if (i != null) b.underlineStyle(i); }
            case "st" -> { Integer i = parseInt(v); if (i != null) b.strikeStyle(i); }
            default -> { if (k.startsWith("p.")) b.extra(k.substring(2), v); }
        }
    }

    @Nullable
    private static Integer parseInt(String v) {
        try { return Integer.parseInt(v.trim()); } catch (NumberFormatException e) { return null; }
    }

    private static void escape(StringBuilder sb, String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' || c == ';' || c == '|') sb.append('\\');
            sb.append(c);
        }
    }
}
