package com.repair.textmeta.api.effect;

/** 1文字ぶんの描画補正値。エフェクトは加算/乗算で書き込む(アロケーションなし)。 */
public final class GlyphState {
    /** 位置オフセット(px) */
    public float dx, dy;
    /** 回転(ラジアン、画面上で時計回りが正) */
    public float rot;
    /** せん断(傾き)係数。x' = x + shearX*y, y' = y + shearY*x(文字中心基準) */
    public float shearX, shearY;
    /** 拡大率(乗算) */
    public float scale = 1f;
    /** 0xRRGGBB の上書き色。-1 で上書きなし。 */
    public int color = -1;
    /** 入力: この文字の元の色(0xRRGGBB)。色変化エフェクトの「無色」基準。 */
    public int baseColor = 0xFFFFFF;

    public void reset() {
        dx = 0; dy = 0; rot = 0; shearX = 0; shearY = 0; scale = 1f; color = -1; baseColor = 0xFFFFFF;
    }

    public boolean isTransforming() {
        return dx != 0f || dy != 0f || rot != 0f || shearX != 0f || shearY != 0f || scale != 1f;
    }
}
