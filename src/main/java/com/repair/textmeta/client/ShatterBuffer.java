package com.repair.textmeta.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.repair.textmeta.api.effect.GlyphState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * shatter 演出用。1文字(1枚の四角形)の描画を受け取り、n×n の小さな四角形(テクスチャも対応する小片)に分けて、
 * 小片ごとにずらした位置へ出力し直す。Font の公開API(drawInBatch)に「この MultiBufferSource へ描いて」と渡すだけなので、
 * Font の内部には触れない。描画スレッド専用で、インスタンスは1つを使い回す(アロケーションなし)。
 *
 * 頂点の順序は vanilla のグリフ(左上→左下→右下→右上)を前提にする。4頂点で1枚、平行四辺形(斜体を含む)として扱う。
 * 位置は行列を掛けた後の座標で届くため、散らばりの向きは行列の線形部分(m00/m01/m10/m11)を通して変換する。
 */
final class ShatterBuffer implements MultiBufferSource, VertexConsumer {
    static final ShatterBuffer SHARED = new ShatterBuffer();

    private static final float TAU = (float) (Math.PI * 2.0);

    private MultiBufferSource source;
    private VertexConsumer out;
    private float m00, m01, m10, m11;
    private float amount, spread, fade, fall;
    private int grid, seed;

    private final float[] px = new float[4], py = new float[4], pz = new float[4], pu = new float[4], pv = new float[4];
    private final int[] cr = new int[4], cg = new int[4], cb = new int[4], ca = new int[4], l1 = new int[4], l2 = new int[4];
    private int n;

    private ShatterBuffer() {}

    void begin(MultiBufferSource source, Matrix4f pose, GlyphState st) {
        this.source = source;
        this.out = null;
        this.n = 0;
        m00 = pose.m00(); m01 = pose.m01(); m10 = pose.m10(); m11 = pose.m11();
        amount = st.shatter; spread = st.shatterSpread; fade = st.shatterFade; fall = st.shatterFall;
        grid = Math.max(2, Math.min(10, st.shatterGrid)); seed = st.shatterSeed;
    }

    void end() {
        this.source = null;
        this.out = null;
        this.n = 0;
    }

    // ---------------------------------------------------------------- MultiBufferSource
    @Override
    public VertexConsumer getBuffer(RenderType type) {
        this.out = this.source.getBuffer(type);
        this.n = 0;
        return this;
    }

    // ---------------------------------------------------------------- VertexConsumer(1頂点ずつ貯めて、4つで1枚を分割出力)
    @Override public VertexConsumer vertex(double x, double y, double z) { px[n] = (float) x; py[n] = (float) y; pz[n] = (float) z; return this; }
    @Override public VertexConsumer color(int r, int g, int b, int a) { cr[n] = r; cg[n] = g; cb[n] = b; ca[n] = a; return this; }
    @Override public VertexConsumer uv(float u, float v) { pu[n] = u; pv[n] = v; return this; }
    @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
    @Override public VertexConsumer uv2(int u, int v) { l1[n] = u; l2[n] = v; return this; }
    @Override public VertexConsumer normal(float x, float y, float z) { return this; }
    @Override public void defaultColor(int r, int g, int b, int a) {}
    @Override public void unsetDefaultColor() {}

    @Override
    public void endVertex() {
        if (++n >= 4) {
            n = 0;
            emit();
        }
    }

    private static int hash(int a, int b) {
        int h = a * 0x9E3779B1 + b * 0x85EBCA6B;
        h ^= h >>> 15; h *= 0x2C1B3C6D; h ^= h >>> 12; h *= 0x297A2D39; h ^= h >>> 15;
        return h;
    }

    private void emit() {
        VertexConsumer o = out;
        if (o == null) return;
        int g = grid;
        float ax = px[3] - px[0], ay = py[3] - py[0];       // 左上→右上
        float bx = px[1] - px[0], by = py[1] - py[0];       // 左上→左下
        float au = pu[3] - pu[0], av = pv[3] - pv[0];
        float bu = pu[1] - pu[0], bv = pv[1] - pv[0];
        float inv = 1f / g;
        int alpha0 = ca[0];
        for (int j = 0; j < g; j++) {
            for (int i = 0; i < g; i++) {
                int h = hash(seed, j * g + i);
                float ang = (h & 0xFFFF) * (TAU / 65536f);
                float dist = spread * amount * (0.35f + 0.65f * (((h >>> 16) & 0xFF) / 255f));
                float lx = (float) Math.cos(ang) * dist, ly = (float) Math.sin(ang) * dist;
                // 落下: 時間とともに加速して下へ(破片ごとに少し速さを変える)
                if (fall > 0f) ly += fall * amount * amount * (0.7f + 0.6f * (((h >>> 24) & 0xFF) / 255f));
                float ox = m00 * lx + m10 * ly, oy = m01 * lx + m11 * ly;
                int al = fade > 0f ? (int) (alpha0 * (1f - fade * amount)) : alpha0;
                if (al <= 0) continue;

                float s0 = i * inv, s1 = (i + 1) * inv, t0 = j * inv, t1 = (j + 1) * inv;
                put(o, s0, t0, ax, ay, bx, by, au, av, bu, bv, ox, oy, al);
                put(o, s0, t1, ax, ay, bx, by, au, av, bu, bv, ox, oy, al);
                put(o, s1, t1, ax, ay, bx, by, au, av, bu, bv, ox, oy, al);
                put(o, s1, t0, ax, ay, bx, by, au, av, bu, bv, ox, oy, al);
            }
        }
    }

    private void put(VertexConsumer o, float s, float t, float ax, float ay, float bx, float by,
                     float au, float av, float bu, float bv, float ox, float oy, int alpha) {
        o.vertex(px[0] + s * ax + t * bx + ox, py[0] + s * ay + t * by + oy, pz[0])
                .color(cr[0], cg[0], cb[0], alpha)
                .uv(pu[0] + s * au + t * bu, pv[0] + s * av + t * bv)
                .uv2(l1[0], l2[0])
                .endVertex();
    }
}
