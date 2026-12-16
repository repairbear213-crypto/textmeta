package com.repair.textmeta.client;

import net.minecraft.network.chat.Style;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

/**
 * link= の文字が、画面(Screen)の描画中にどこへ描かれたかをフレームごとに覚えておき、マウスクリックの判定に使う。
 * 描画スレッド専用。画面の描画中(ScreenEvent.Render の Pre〜Post)に描かれたものだけを覚えるので、
 * HUD のチャット(vanilla が自前でクリックを処理する)やワールド内の看板などは対象外になる。
 */
public final class LinkHits {
    private static final int MAX = 128;
    private static final float[] RECT = new float[MAX * 4];
    private static final Style[] STYLES = new Style[MAX];
    private static int n;
    private static boolean active;

    private LinkHits() {}

    static void begin() { n = 0; active = true; }
    static void end() { active = false; }
    public static boolean active() { return active; }

    /** 位置(x, y)幅 w 高さ h の文字(行列 pose で変換される前の座標)を、画面座標の矩形として覚える。 */
    public static void add(Matrix4f pose, float x, float y, float w, float h, Style style) {
        if (n >= MAX) return;
        float x0 = pose.m00() * x + pose.m10() * y + pose.m30();
        float y0 = pose.m01() * x + pose.m11() * y + pose.m31();
        float x1 = pose.m00() * (x + w) + pose.m10() * (y + h) + pose.m30();
        float y1 = pose.m01() * (x + w) + pose.m11() * (y + h) + pose.m31();
        int i = n * 4;
        RECT[i] = Math.min(x0, x1); RECT[i + 1] = Math.min(y0, y1);
        RECT[i + 2] = Math.max(x0, x1); RECT[i + 3] = Math.max(y0, y1);
        STYLES[n++] = style;
    }

    /** マウス位置(GUI 座標)にあるリンクの Style。無ければ null。 */
    @Nullable
    public static Style find(double mx, double my) {
        for (int k = n - 1; k >= 0; k--) {
            int i = k * 4;
            if (mx >= RECT[i] && mx < RECT[i + 2] && my >= RECT[i + 1] && my < RECT[i + 3]) return STYLES[k];
        }
        return null;
    }
}
