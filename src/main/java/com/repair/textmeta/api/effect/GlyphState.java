package com.repair.textmeta.api.effect;

import javax.annotation.Nullable;

/**
 * 1文字ぶんの描画補正値。エフェクトは加算/乗算で書き込む(アロケーションなし)。
 * 「入力」と書かれた項目はエフェクトが読むだけ。それ以外は書き込み用。
 */
public final class GlyphState {
    /** 縁取りの太さ(px)の既定値。vanilla の光るインクや Fantasy Ending の §: §; と同じ、周囲8方向に1pxずつ。 */
    public static final float DEFAULT_OUTLINE_WIDTH = 1.0f;

    /** 位置オフセット(px) */
    public float dx, dy;
    /** 回転(ラジアン、画面上で時計回りが正) */
    public float rot;
    /** せん断(傾き)係数。x' = x + shearX*y, y' = y + shearY*x(文字中心基準) */
    public float shearX, shearY;
    /** 拡大率(乗算) */
    public float scale = 1f;
    /** 立体回転の見かけの横/縦の縮み(乗算)。1 で変化なし。 */
    public float flipX = 1f, flipY = 1f;
    /** 不透明度(乗算)。1 で変化なし。 */
    public float alpha = 1f;
    /** 0xRRGGBB の上書き色。-1 で上書きなし。 */
    public int color = -1;
    /** 縁取りの色(0xRRGGBB)。-1 で縁取りなし。 */
    public int outline = -1;
    /** 縁取りの不透明度(乗算) */
    public float outlineAlpha = 1f;
    /** 縁取りの太さ(px) */
    public float outlineWidth = DEFAULT_OUTLINE_WIDTH;
    /** にじみ度(0〜1)。 */
    public float blur;
    /** true で §k のように文字をランダムな文字に差し替えて描く。 */
    public boolean obfuscated;
    /** 別の文字に差し替える場合のコードポイント。-1 で差し替えなし。 */
    public int cp = -1;
    /**
     * 文字の差し替えをなめらかに切り替えるための「切り替え前の文字」。-1 でなし。
     * 指定すると、cp(新しい文字)は blend の割合で現れ、cp2 は 1-blend の割合で消えていく。
     */
    public int cp2 = -1;
    /** cp2 と cp の切り替えの進み具合(0〜1)。1 で新しい文字だけ。 */
    public float blend = 1f;
    /** 分裂の進み具合(0〜1)。0 より大きいと文字が細かい破片になって散らばる。 */
    public float shatter;
    /** 分裂: 散らばる距離(px)、分割数(1辺)、消えやすさ(0〜1)、乱数の種 */
    public float shatterSpread, shatterFade, shatterFall;
    public int shatterGrid, shatterSeed;

    /** 傍点(0=なし 1=点 2=丸)。位置は上、ルビが付いている場合は下。(静的な指定用) */
    public int emphasis;
    public boolean emphasisBelow;
    /** リンク(クリックで開ける)の文字か。(静的な指定用) */
    public boolean link;
    /** 下線/取り消し線の種類(0=標準 1=二重線 2=破線 3=点線)。(静的な指定用) */
    public int underline, strike;

    /** 入力: 実時間(秒)。繰り返し(クールタイム)で巻き戻らない。random の continuous=1 が使う。 */
    public double clock;
    /** 入力: この文字の元の色(0xRRGGBB)。色変化エフェクトの「無色」基準。 */
    public int baseColor = 0xFFFFFF;
    /** 入力: この文字の元のコードポイント。 */
    public int origCp = -1;
    /** 入力: 現在評価中のレイヤが対象にしている本文(shuffle のように他の文字を参照する演出用)。無ければ null。 */
    @Nullable public String layerBase;
    /** 内部用: size の積(描画側が読む)。 */
    public float layerSize = 1f;

    public void reset() {
        dx = 0; dy = 0; rot = 0; shearX = 0; shearY = 0; scale = 1f; flipX = 1f; flipY = 1f; alpha = 1f;
        color = -1; outline = -1; outlineAlpha = 1f; outlineWidth = DEFAULT_OUTLINE_WIDTH; blur = 0f; obfuscated = false; cp = -1; cp2 = -1; blend = 1f;
        shatter = 0f; shatterSpread = 0f; shatterFade = 0f; shatterFall = 0f; shatterGrid = 0; shatterSeed = 0;
        emphasis = 0; emphasisBelow = false; link = false; underline = 0; strike = 0;
        clock = 0; baseColor = 0xFFFFFF; origCp = -1; layerBase = null; layerSize = 1f;
    }

    /** 位置・形が変わるか(行列の変形が必要か)。 */
    public boolean isTransforming() {
        return dx != 0f || dy != 0f || rot != 0f || shearX != 0f || shearY != 0f || scale != 1f
                || flipX != 1f || flipY != 1f;
    }

    /**
     * 1文字ずつ個別に描く必要がある変化(色以外)があるか。
     * @param lines false なら、下線/取り消し線の種類(標準の線で代用できる互換描画では不要)を数えない
     */
    public boolean isSpecial(boolean lines) {
        return alpha != 1f || blend != 1f || outline >= 0 || blur > 0f || obfuscated || cp >= 0 || cp2 >= 0
                || shatter > 0f || emphasis != 0
                || (lines && (underline != 0 || strike != 0));
    }
}
