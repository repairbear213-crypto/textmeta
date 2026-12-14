package com.repair.textmeta.client;

import com.repair.textmeta.api.TextMeta;
import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.api.effect.GlyphState;
import com.repair.textmeta.api.effect.Timeline;
import com.repair.textmeta.config.ClientConfig;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

/**
 * Mixin から呼ばれる描画補助(Mixinクラスには static メンバを置けないためここに集約)。
 * 描画スレッド専用。スクラッチ用の行列/状態は使い回してアロケーションを避ける。
 */
public final class GlyphHooks {
    private static final Matrix4f SAVED = new Matrix4f();
    private static final Matrix4f SHEAR = new Matrix4f();
    private static final Matrix4f RUBY = new Matrix4f();
    private static final GlyphState STATE = new GlyphState();

    private GlyphHooks() {}

    /** Component の描画/幅計算/折り返しの入口で呼ばれる。マークアップを含む場合のみ変換後の Component を返す。 */
    public static FormattedText markup(FormattedText t) {
        if (ClientConfig.markupRender && t instanceof Component c) return TextMetaApi.transform(c);
        return t;
    }

    // ---------------------------------------------------------------- レイヤ/区間
    public static LayerRun newRun(TextMeta m, int start, Style style, float groupScale, float x, float pad) {
        LayerRun r = new LayerRun(m, start, style, groupScale);
        r.x = x;
        r.pad = pad;
        return r;
    }

    public static boolean contains(TextMeta[] stack, TextMeta m) {
        for (TextMeta s : stack) if (s == m) return true;
        return false;
    }

    public static int indexOf(LayerRun[] runs, int n, TextMeta m) {
        for (int i = 0; i < n; i++) if (runs[i].meta == m) return i;
        return -1;
    }

    /** このグリフに掛かるルビ区間の最大サイズと、入れ子ルビの段数を更新。 */
    public static void updateRuns(LayerRun[] runs, int n, TextMeta[] stack, float size) {
        int deeper = 0;
        for (int k = stack.length - 1; k >= 0; k--) {
            TextMeta m = stack[k];
            if (m.ruby() == null) continue;
            int i = indexOf(runs, n, m);
            if (i < 0) continue;
            LayerRun r = runs[i];
            if (size > r.maxSize) r.maxSize = size;
            if (deeper > r.level) r.level = deeper;
            deeper++;
        }
    }

    // ---------------------------------------------------------------- 演出
    public static int baseColor(Style style, float r, float g, float b, float dim) {
        TextColor tc = style.getColor();
        if (tc != null) return tc.getValue() & 0xFFFFFF;
        float d = dim <= 0f ? 1f : dim;
        return (to8(r / d) << 16) | (to8(g / d) << 8) | to8(b / d);
    }

    private static int to8(float v) { return Math.max(0, Math.min(255, (int) (v * 255f + 0.5f))); }

    public static GlyphState state(int baseColor) {
        GlyphState st = STATE;
        st.reset();
        st.baseColor = baseColor;
        return st;
    }

    /** 各レイヤの演出を同じ GlyphState に累積する(位置・回転は加算、拡大は乗算、色は内側が優先)。 */
    public static void evaluate(Timeline tl, GlyphState st, int relIndex) {
        tl.evaluate(st, relIndex, Util.getMillis() / 1000.0);
    }

    public static float advance(int cp, Style style) {
        return Minecraft.getInstance().font.getSplitter().stringWidth(FormattedCharSequence.codepoint(cp, style));
    }

    /** 文字(x,y 左上)の中心を基準に 移動→回転→せん断→拡大 を pose に適用。基準線(下端)は維持する。 */
    public static void begin(Matrix4f pose, GlyphState st, float s, float x, float y, float adv) {
        SAVED.set(pose);
        applyTransform(pose, st, s, x, y, adv);
    }

    /** begin の変形部分だけ(保存/復元なし)。互換描画で、複製した行列に適用するために使う。 */
    public static void applyTransform(Matrix4f pose, GlyphState st, float s, float x, float y, float adv) {
        float dx = st == null ? 0f : st.dx, dy = st == null ? 0f : st.dy;
        float cx = x + adv * 0.5f, cy = y + 4f;
        float px = x + adv * s * 0.5f + dx, py = y + 8f - 4f * s + dy;
        pose.translate(px, py, 0f);
        if (st != null) {
            if (st.rot != 0f) pose.rotateZ(st.rot);
            if (st.shearX != 0f || st.shearY != 0f) pose.mul(SHEAR.identity().m10(st.shearX).m01(st.shearY));
        }
        if (s != 1f) pose.scale(s, s, 1f);
        pose.translate(-cx, -cy, 0f);
    }

    public static void end(Matrix4f pose) { pose.set(SAVED); }

    // ---------------------------------------------------------------- ルビ
    public static float rubyScale(TextMeta m) { return m.rubySize() > 0f ? m.rubySize() : ClientConfig.rubyScale; }

    /** ルビが本文より長い場合に、前後へ均等に空ける幅(隣の文字とぶつからないように)。 */
    public static float rubyPad(TextMeta meta, Style style, float groupScale) {
        String base = meta.base(), ruby = meta.ruby();
        if (base == null || ruby == null) return 0f;
        Font font = Minecraft.getInstance().font;
        float rw = font.getSplitter().stringWidth(ruby) * rubyScale(meta) * groupScale;
        float bw = font.getSplitter().stringWidth(FormattedCharSequence.forward(base, style.withInsertion(null))) * groupScale;
        return rw > bw ? (rw - bw) / 2f : 0f;
    }

    /** ルビを区間の中央上に描く。内側により多くのルビがある場合はその分だけ高い位置に。 */
    public static void drawRuby(LayerRun run, float runW, float y,
                                Matrix4f pose, MultiBufferSource buf, Font.DisplayMode mode, int light,
                                float r, float g, float b, float a, float dim, boolean shadow) {
        String ruby = run.meta.ruby();
        if (ruby == null || runW <= 0f) return;
        Font font = Minecraft.getInstance().font;
        float rs = rubyScale(run.meta) * run.groupScale;
        float rw = font.getSplitter().stringWidth(ruby) * rs;
        float rx = run.x + (runW - rw) / 2f;
        float ry = y + 8f - 8f * run.maxSize - 8f * rs * (run.level + 1);
        float off = shadow ? rs : 0f;

        TextColor tc = run.style.getColor();
        if (tc != null) {
            int c = tc.getValue();
            r = ((c >> 16) & 255) / 255f * dim; g = ((c >> 8) & 255) / 255f * dim; b = (c & 255) / 255f * dim;
        }
        int argb = (to8(a) << 24) | (to8(r) << 16) | (to8(g) << 8) | to8(b);

        RUBY.set(pose).translate(rx + off, ry + off, 0f).scale(rs, rs, 1f);
        FormattedCharSequence seq = FormattedCharSequence.forward(ruby, Style.EMPTY.withFont(run.style.getFont()));
        font.drawInBatch(seq, 0f, 0f, argb, false, RUBY, buf, mode, 0, light);
    }

    /**
     * drawRuby の互換描画版: 色は drawInBatch の引数(ARGB)から決め、影は drawInBatch に任せる。
     * outline=true の場合は Font#drawInBatch8xOutline に渡す(縁取りの方式・太さ・省略条件は vanilla / Modern UI にそのまま従う。
     * 縁取りのずらし量は行列の拡大率に連動するので、縮小したルビでも隙間ができない)。
     */
    public static void drawRubyCompat(Font font, LayerRun run, float runW, float y, int color, boolean shadow,
                                      Matrix4f base, MultiBufferSource buf, Font.DisplayMode mode, int light,
                                      boolean outline, int outlineColor) {
        String ruby = run.meta.ruby();
        if (ruby == null || runW <= 0f) return;
        float rs = rubyScale(run.meta) * run.groupScale;
        float rw = font.getSplitter().stringWidth(ruby) * rs;
        float rx = run.x + (runW - rw) / 2f;
        float ry = y + 8f - 8f * run.maxSize - 8f * rs * (run.level + 1);
        TextColor tc = run.style.getColor();
        int argb = tc != null ? ((color & 0xFF000000) | (tc.getValue() & 0xFFFFFF)) : color;
        RUBY.set(base).translate(rx, ry, 0f).scale(rs, rs, 1f);
        FormattedCharSequence seq = FormattedCharSequence.forward(ruby, Style.EMPTY.withFont(run.style.getFont()));
        if (outline) font.drawInBatch8xOutline(seq, 0f, 0f, argb, outlineColor, RUBY, buf, light);
        else font.drawInBatch(seq, 0f, 0f, argb, shadow, RUBY, buf, mode, 0, light);
    }
}
