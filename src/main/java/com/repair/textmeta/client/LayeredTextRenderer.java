package com.repair.textmeta.client;

import com.mojang.logging.LogUtils;
import com.repair.textmeta.api.TextMeta;
import com.repair.textmeta.api.TextMetaCodec;
import com.repair.textmeta.api.effect.GlyphState;
import com.repair.textmeta.api.effect.Timeline;
import com.repair.textmeta.config.ClientConfig;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import org.joml.Matrix4f;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 「文字ストリームを自前で配置し、描画は Font#drawInBatch(公開API)に任せる」共通レンダラ。クライアント専用・描画スレッド専用。
 *  - Modern UI(Font の描画を置き換えている場合)の通常描画
 *  - 光るインクの看板の縁取り(vanilla / Modern UI 共通)
 * vanilla の通常描画は、1文字描画へのフック(FontStringRenderOutputMixin)が担当し、ここは通らない。
 *
 * 縁取りは vanilla が「同じ描画器を8回使い回し、各文字の位置を外から指定する」方式のため、1文字描画フックでは
 * 文字番号(演出の位相)や拡大後の送り幅が狂う。そこで毎パスごとに新しい状態で、独自に配置して描く。
 */
public final class LayeredTextRenderer {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** 背景だけを描かせるための極小アルファ(4/255)。0〜3 は「未指定」として不透明扱いになるため 4 が下限。 */
    private static final int INVISIBLE_TEXT = 0x04FFFFFF;
    private static final Matrix4f SCRATCH = new Matrix4f();

    private static boolean busy;                 // 自分が呼んだ drawInBatch への再入防止(1文字描画フックも見る)
    private static boolean outlineFailed;

    private LayeredTextRenderer() {}

    public static boolean isBusy() { return busy; }

    /** 独自レイヤ(insertion が TextMeta 形式)を含む文字があるか。 */
    public static boolean hasLayers(FormattedCharSequence seq) {
        Detector d = new Detector();
        seq.accept(d);
        return d.found;
    }

    private static final class Detector implements FormattedCharSink {
        boolean found;
        @Override public boolean accept(int pos, Style style, int cp) {
            String ins = style.getInsertion();
            if (ins != null && ins.startsWith(TextMetaCodec.PREFIX)) { found = true; return false; }
            return true;
        }
    }

    private static int adjust(int c) { return (c & 0xFC000000) == 0 ? (c | 0xFF000000) : c; }

    /** @return 描画後の幅(Font#drawInBatch の戻り値と同じ意味)。失敗時は null(呼び出し側は元の描画に戻す)。 */
    @Nullable
    public static Integer draw(Font font, FormattedCharSequence seq, float x, float y, int color, boolean shadow,
                               Matrix4f base, MultiBufferSource buf, Font.DisplayMode mode, int bg, int light) {
        Renderer r = new Renderer(font, x, y, adjust(color), shadow, base, buf, mode, light, -1, 0f, 0f);
        busy = true;
        try {
            if (bg != 0) {
                // 背景だけを描かせる: 文字は極小アルファで実質不可視、背景は bg の色で描かれる
                font.drawInBatch(seq, x, y, INVISIBLE_TEXT, false, base, buf, mode, bg, light);
            }
            seq.accept(r);
            r.finish();
        } catch (RuntimeException e) {
            LOGGER.warn("[textmeta] layered text renderer failed", e);
            return null;
        } finally {
            busy = false;
        }
        return (int) r.x + (shadow ? 1 : 0);
    }

    /** 光るインクの縁取り(8方向にずらした縁取り色 + 中央の通常描画)。vanilla と同じ構成で、パスごとに新しい状態を使う。 */
    public static boolean drawOutline(Font font, FormattedCharSequence seq, float x, float y, int color, int outlineColor,
                                      Matrix4f base, MultiBufferSource buf, int light) {
        if (outlineFailed) return false;
        int oc = adjust(outlineColor), c = adjust(color);
        busy = true;
        try {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dy == 0) continue;
                    Renderer r = new Renderer(font, x, y, oc, false, base, buf, Font.DisplayMode.NORMAL, light, oc & 0xFFFFFF, dx, dy);
                    seq.accept(r);
                    r.finish();
                }
            }
            Renderer center = new Renderer(font, x, y, c, false, base, buf, Font.DisplayMode.POLYGON_OFFSET, light, -1, 0f, 0f);
            seq.accept(center);
            center.finish();
        } catch (RuntimeException e) {
            LOGGER.warn("[textmeta] outline renderer failed; falling back to the default outline", e);
            outlineFailed = true;
            return false;
        } finally {
            busy = false;
        }
        return true;
    }

    private static final class ArraySeq implements FormattedCharSequence {
        final int[] cps;
        final Style[] styles;
        ArraySeq(int[] cps, Style[] styles) { this.cps = cps; this.styles = styles; }
        @Override public boolean accept(FormattedCharSink sink) {
            for (int i = 0; i < cps.length; i++) {
                if (!sink.accept(i, styles[i], cps[i])) return false;
            }
            return true;
        }
    }

    /** 文字ストリームを走査しながら、区間(レイヤ)の追跡・演出の評価・配置を行う。vanilla 用 Mixin と同じ規則。 */
    private static final class Renderer implements FormattedCharSink {
        final Font font;
        final float y;
        final int color;
        final boolean shadow;
        final Matrix4f base;
        final MultiBufferSource buf;
        final Font.DisplayMode mode;
        final int light;
        final int force;                 // >=0: 全文字をこの RGB に固定(縁取りパス用)
        final float ox, oy;              // 縁取りパスのずらし量(1px単位)。文字の拡大率に比例させて隙間を防ぐ
        float x;
        LayerRun[] runs;
        int runN, index;
        IntArrayList pendCp;
        List<Style> pendStyle;

        Renderer(Font font, float x, float y, int color, boolean shadow, Matrix4f base,
                 MultiBufferSource buf, Font.DisplayMode mode, int light, int force, float ox, float oy) {
            this.font = font; this.x = x; this.y = y; this.color = color; this.shadow = shadow;
            this.base = base; this.buf = buf; this.mode = mode; this.light = light; this.force = force;
            this.ox = ox; this.oy = oy;
        }

        @Override
        public boolean accept(int pos, Style style, int cp) {
            String ins = style.getInsertion();
            TextMeta[] stack = ins == null ? null : TextMetaCodec.decodeStack(ins);
            if (stack == null && runN == 0) { plain(cp, style); return true; }

            int idx = index;
            sync(stack, style, idx);
            if (stack == null) { plain(cp, style); return true; }
            index = idx + 1;

            float size = 1f;
            GlyphState st = null;
            for (TextMeta m : stack) {
                size *= m.size();
                Timeline tl = m.timeline();
                if (tl != null && ClientConfig.animations) {
                    if (st == null) st = GlyphHooks.state(baseRgb(style));
                    int k = GlyphHooks.indexOf(runs, runN, m);
                    GlyphHooks.evaluate(tl, st, k < 0 ? idx : idx - runs[k].start);
                }
            }
            if (runN > 0) GlyphHooks.updateRuns(runs, runN, stack, size);

            boolean moved = size != 1f || (st != null && st.isTransforming());
            boolean recolor = st != null && st.color >= 0 && force < 0;
            if (!moved && !recolor) { plain(cp, style); return true; }   // ルビのみ等: 区間でまとめて描く

            flush();
            float s = size * (st == null ? 1f : st.scale);
            Style ds = style.withInsertion(null);
            int colorParam = color;
            if (force >= 0) {
                ds = ds.withColor(TextColor.fromRgb(force));
            } else if (recolor) {
                // 色は Style に載せず描画引数で渡す(Style が毎フレーム変わると Modern UI のキャッシュが肥大する)
                ds = ds.withColor((TextColor) null);
                colorParam = (color & 0xFF000000) | (st.color & 0xFFFFFF);
            }
            FormattedCharSequence g = FormattedCharSequence.codepoint(cp, ds);
            float adv = font.getSplitter().stringWidth(g);
            float gx = x + ox * s, gy = y + oy * s;   // 縁取りのずらし量は文字の拡大率に比例(縮小した文字でぎざぎざにならない)
            Matrix4f m = base;
            if (moved) {
                SCRATCH.set(base);
                GlyphHooks.applyTransform(SCRATCH, st, s, gx, gy, adv);
                m = SCRATCH;
            }
            font.drawInBatch(g, gx, gy, colorParam, shadow, m, buf, mode, 0, light);
            x += adv * s;
            return true;
        }

        void finish() {
            flush();
            for (int i = runN - 1; i >= 0; i--) close(i);
        }

        private int baseRgb(Style style) {
            TextColor tc = style.getColor();
            return tc != null ? (tc.getValue() & 0xFFFFFF) : (color & 0xFFFFFF);
        }

        private void plain(int cp, Style style) {
            if (pendCp == null) { pendCp = new IntArrayList(); pendStyle = new ArrayList<>(); }
            if (force >= 0) style = style.withColor(TextColor.fromRgb(force));
            pendCp.add(cp);
            pendStyle.add(style);
        }

        /** 溜めた静的な文字を1回で描いて、カーソルを進める。 */
        private void flush() {
            if (pendCp == null || pendCp.isEmpty()) return;
            ArraySeq seq = new ArraySeq(pendCp.toIntArray(), pendStyle.toArray(new Style[0]));
            pendCp.clear();
            pendStyle.clear();
            font.drawInBatch(seq, x + ox, y + oy, color, shadow, base, buf, mode, 0, light);
            x += font.getSplitter().stringWidth(seq);
        }

        private void sync(@Nullable TextMeta[] stack, Style style, int idx) {
            for (int i = runN - 1; i >= 0; i--) {
                if (stack == null || !GlyphHooks.contains(stack, runs[i].meta)) close(i);
            }
            if (stack == null) return;
            float scale = 1f;
            for (TextMeta m : stack) {
                scale *= m.size();
                if (GlyphHooks.indexOf(runs, runN, m) < 0) open(m, style, idx, scale);
            }
        }

        private void open(TextMeta m, Style style, int idx, float groupScale) {
            if (runs == null) runs = new LayerRun[8];
            if (runN >= runs.length) return;
            flush();
            float pad = 0f;
            if (m.ruby() != null) {
                pad = GlyphHooks.rubyPad(m, style, groupScale);
                x += pad;
            }
            runs[runN++] = GlyphHooks.newRun(m, idx, style, groupScale, x, pad);
        }

        private void close(int i) {
            flush();
            LayerRun run = runs[i];
            if (run.meta.ruby() != null) {
                GlyphHooks.drawRubyCompat(font, run, x - run.x, y, color, shadow, base, buf, mode, light, force, ox, oy);
                x += run.pad;
            }
            System.arraycopy(runs, i + 1, runs, i, runN - i - 1);
            runs[--runN] = null;
        }
    }
}
