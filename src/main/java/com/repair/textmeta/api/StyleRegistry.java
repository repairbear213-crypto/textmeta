package com.repair.textmeta.api;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * リソースパックで定義された「名前付きスタイル」(metadata_key)の登録所。
 * assets/<名前空間>/textmeta_styles.json: { "名前": "fx=wave,color=gold,..." } → キーは "<名前空間>:<名前>"。
 * マークアップでは {{文字}metadata_key=名前}(名前空間を省略すると textmeta:)で参照する。
 * 入力できる文字数に制限のある画面(看板・金床・チャットなど)で、長い指定を短いキーに置き換えるために使う。
 */
public final class StyleRegistry {
    private static volatile Map<String, TextMeta> defs = Map.of();
    private static volatile Map<String, String> bodies = Map.of();
    private static volatile Map<String, String> keyBodies = Map.of();

    private StyleRegistry() {}

    public static void set(Map<String, TextMeta> definitions, Map<String, String> sources) {
        defs = Map.copyOf(definitions);
        bodies = Collections.unmodifiableMap(new TreeMap<>(sources));
        TextMetaCodec.clearCache();   // 解決結果のキャッシュを破棄
        TextMetaApi.clearCaches();
    }

    public static void setKeyBodies(Map<String, String> sources) {
        keyBodies = Collections.unmodifiableMap(new TreeMap<>(sources));
    }

    /** 定義(キー → 元の記述)。表示用。 */
    public static Map<String, String> bodies() { return bodies; }

    /** 翻訳キーに対する定義(キー → 元の記述)。表示用。 */
    public static Map<String, String> keyBodies() { return keyBodies; }

    @Nullable
    public static TextMeta get(String key) { return defs.get(key); }

    /** "name" → "textmeta:name"、"ns:name" はそのまま。不正なら null。 */
    @Nullable
    public static String normalize(String raw) {
        String v = raw.trim().toLowerCase(Locale.ROOT);
        if (v.isEmpty() || v.length() > 64) return null;
        ResourceLocation r = ResourceLocation.tryParse(v.indexOf(':') < 0 ? "textmeta:" + v : v);
        return r == null ? null : r.toString();
    }

    /**
     * metadata_key を持つレイヤに定義を重ねる(明示した値が優先)。定義がまだ無ければそのまま返し、
     * キーを残しておく(描画時の復号で再度解決される)。
     */
    public static TextMeta resolve(TextMeta m) {
        String key = m.styleKey();
        if (key == null) return m;
        TextMeta def = defs.get(key);
        return def == null ? m : def.overlay(m);
    }
}
