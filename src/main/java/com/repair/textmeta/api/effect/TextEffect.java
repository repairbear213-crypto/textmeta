package com.repair.textmeta.api.effect;

/** 準備済み(パラメータ解釈済み)の演出1ステップ。不変で、スレッドセーフに評価できること。 */
public interface TextEffect {
    /** time 指定が無い場合の長さ(秒)。無限に続く演出は POSITIVE_INFINITY。 */
    default double defaultDuration() { return Double.POSITIVE_INFINITY; }

    /** @param t ステップ内の経過秒 [0, duration] */
    void apply(GlyphState out, int glyph, double t, double duration);

    /** ステップ終了後も残る状態(色変化の最終色など)。通常は何もしない=元に戻る。 */
    default void applyEnd(GlyphState out, int glyph, double duration) {}
}
