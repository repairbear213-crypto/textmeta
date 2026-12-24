package com.repair.textmeta.client;

import com.mojang.logging.LogUtils;
import com.repair.textmeta.api.TextMeta;
import com.repair.textmeta.api.TextMetaCodec;
import com.repair.textmeta.api.effect.GlyphState;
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
 * 「文字ストリームを自前で配置し、描画は Font の公開API(drawInBatch / drawInBatch8xOutline)に任せる」共通レンダラ。
 * クライアント専用・描画スレッド専用。
 *  - Modern UI(Font の描画を置き換えている場合)の通常描画
 *  - 光るインクの看板の縁取り(vanilla / Modern UI 共通)
 * vanilla の通常描画は、1文字描画へのフック(FontStringRenderOutputMixin)が担当し、ここは通らない。
 *
 * 縁取りについて: 縁取りの方式(ずらし量・黒い文字の扱い・省略条件など)は vanilla と Modern UI で異なる。
 * 自前で再現せず、配置した断片(静的な区間・動く文字・ルビ)ごとに Font#drawInBatch8xOutline を呼ぶ。
 * これにより、断片の縁取りは常にその環境の本来の描画と一致し、拡大・縮小した断片の縁取りは行列の拡大率に連動する。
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
        Renderer r = new Renderer(font, x, y, adjust(color), shadow, base, buf, mode, light, false, 0);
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

    /** 光るインクの縁取り描画。配置は自前、各断片の縁取りは Font#drawInBatch8xOutline(= その環境の本来の縁取り)。 */
    public static boolean drawOutline(Font font, FormattedCharSequence seq, float x, float y, int color, int outlineColor,
                                      Matrix4f base, MultiBufferSource buf, int light) {
        if (outlineFailed) return false;
        Renderer r = new Renderer(font, x, y, adjust(color), false, base, buf, Font.DisplayMode.POLYGON_OFFSET, light, true, outlineColor);
        busy = true;
        try {
            seq.accept(r);
            r.finish();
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
        final boolean outline;           // true: 各断片を Font#drawInBatch8xOutline で描く
        final int outlineColor;
        float x;
        LayerRun[] runs;
        int runN, index;
        IntArrayList pendCp;
        List<Style> pendStyle;
        /** 縁取り・にじみのある文字の本体。縁取りを全部描いたあとに、最後にまとめて描く(後ろの文字の縁取りが前の文字を欠かないように)。 */
        List<Runnable> deferred;

        Renderer(Font font, float x, float y, int color, boolean shadow, Matrix4f base,
                 MultiBufferSource buf, Font.DisplayMode mode, int light, boolean outline, int outlineColor) {
            this.font = font; this.x = x; this.y = y; this.color = color; this.shadow = shadow;
            this.base = base; this.buf = buf; this.mode = mode; this.light = light;
            this.outline = outline; this.outlineColor = outlineColor;
        }

        /** 断片を1つ描く。縁取りモードでは縁取りの描画に任せる。 */
        private void drawPiece(FormattedCharSequence seq, float px, float py, int col, Matrix4f m) {
            drawPiece(seq, px, py, col, m, outlineColor);
        }

        /** outlineCol は縁取りモードのときの縁取りの色(縁取りの色の演出・指定がある文字用)。 */
        private void drawPiece(FormattedCharSequence seq, float px, float py, int col, Matrix4f m, int outlineCol) {
            drawPiece(seq, px, py, col, m, outlineCol, shadow);
        }

        private void drawPiece(FormattedCharSequence seq, float px, float py, int col, Matrix4f m, int outlineCol, boolean withShadow) {
            if (outline) font.drawInBatch8xOutline(seq, px, py, col, outlineCol, m, buf, light);
            else font.drawInBatch(seq, px, py, col, withShadow, m, buf, mode, 0, light);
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

            GlyphState st = GlyphHooks.eval(stack, runs, runN, idx, cp, baseRgb(style));
            GlyphHooks.keepIconPlain(st, stack, style, cp);              // アイコンの文字は、色・縁取り・差し替えを受けない
            float size = st.layerSize;
            if (runN > 0) GlyphHooks.updateRuns(runs, runN, stack, size);

            // リンク: 画面の描画中なら、クリック判定用に位置を覚える
            if (st.link && LinkHits.active()) {
                LinkHits.add(base, x, y, font.getSplitter().stringWidth(FormattedCharSequence.codepoint(cp, style)) * size * st.scale, 9f, style);
            }

            boolean moved = size != 1f || st.isTransforming();
            boolean recolor = st.color >= 0;
            boolean special = st.isSpecial(false);      // 下線/取り消し線の種類は、標準の線(Style)で代用して描く
            if (!moved && !recolor && !special) { plain(cp, style); return true; }   // ルビのみ等: 区間でまとめて描く

            flush();
            float s = size * st.scale;
            Style ds = style.withInsertion(null);
            if (st.obfuscated) ds = ds.withObfuscated(true);
            int colorParam = color;
            int rgb = baseRgb(style);
            if (recolor) {
                // 色は Style に載せず描画引数で渡す(Style が毎フレーム変わると Modern UI のキャッシュが肥大する)
                ds = ds.withColor((TextColor) null);
                colorParam = (color & 0xFF000000) | (st.color & 0xFFFFFF);
                rgb = st.color & 0xFFFFFF;
            }
            // 分裂(shatter)は破片に分けて描く。使えない場合(縁取りモード、または破片の描画に失敗した場合)は、薄くなって戻る表現で代用する
            boolean tiles = st.shatter > 0f && !outline && GlyphHooks.shatterUsable();
            float baseA = ((color >>> 24) & 255) / 255f * st.alpha;
            if (st.shatter > 0f && !tiles) baseA *= 1f - st.shatter;
            float alpha = baseA * st.blend;                              // 本体(新しい文字)の不透明度
            float alpha2 = st.cp2 >= 0 ? baseA * (1f - st.blend) : 0f;   // 切り替え前の文字(薄れていく)の不透明度
            boolean faded = st.alpha != 1f || st.blend != 1f || (st.shatter > 0f && !tiles);
            boolean drawMain = !(faded && alpha < GlyphHooks.MIN_ALPHA);
            boolean drawOld = alpha2 >= GlyphHooks.MIN_ALPHA;

            int dcp = st.cp >= 0 ? st.cp : cp;           // 別の文字に差し替える演出(scramble / shuffle / swap)
            boolean subst = dcp != cp;
            FormattedCharSequence g = FormattedCharSequence.codepoint(dcp, ds);
            float adv = font.getSplitter().stringWidth(g);
            float slot = subst ? font.getSplitter().stringWidth(FormattedCharSequence.codepoint(cp, ds)) : adv;   // 行の送りは元の文字の幅
            if (!drawMain && !drawOld) { x += slot * s; return true; }   // 見えない文字は描かず、送りだけ進める
            if (faded) colorParam = (GlyphHooks.alphaByte(alpha) << 24) | (colorParam & 0xFFFFFF);
            if (subst) { st.dx += (slot - adv) * s * 0.5f; moved = true; }

            Matrix4f m = base;
            if (moved) {
                SCRATCH.set(base);
                GlyphHooks.applyTransform(SCRATCH, st, s, x, y, adv);
                m = SCRATCH;
            }
            if (drawOld) {
                int cp2 = st.cp2;
                FormattedCharSequence g2 = FormattedCharSequence.codepoint(cp2, ds);
                float adv2 = font.getSplitter().stringWidth(g2);
                drawPiece(g2, x + (adv - adv2) * 0.5f, y, (GlyphHooks.alphaByte(alpha2) << 24) | (colorParam & 0xFFFFFF), m);
            }
            if (drawMain) {
                int oc = outlineColor;
                if (st.outline >= 0) {
                    if (outline) { if (st.outlineAlpha >= GlyphHooks.MIN_ALPHA) oc = (GlyphHooks.alphaByte(st.outlineAlpha) << 24) | (st.outline & 0xFFFFFF); }
                    else GlyphHooks.drawHalo(font, FormattedCharSequence.codepoint(dcp, GlyphHooks.haloStyle(ds)), x, y, m, buf, mode, light, rgb, alpha, st, 0f, GlyphHooks.thinStrokes(dcp));
                } else if (st.blur > 0f && !outline) {
                    GlyphHooks.drawHalo(font, FormattedCharSequence.codepoint(dcp, GlyphHooks.haloStyle(ds)), x, y, m, buf, mode, light, rgb, alpha, st, 0f, GlyphHooks.thinStrokes(dcp));
                }
                // 破片への分割は、文字の描画側(Modern UI)が通常の頂点の渡し方をしている場合だけ動く。失敗したら以後は薄くなる表現になる
                boolean shattered = tiles && GlyphHooks.drawShatter(font, g, x, y, colorParam, m, buf, mode, light, st);
                if (!shattered) {
                    if (tiles) {   // 分割に失敗した直後の1文字: 薄くなる表現で代用
                        colorParam = (GlyphHooks.alphaByte(Math.max(alpha * (1f - st.shatter), GlyphHooks.MIN_ALPHA)) << 24) | (colorParam & 0xFFFFFF);
                    }
                    // 縁取り・にじみのある文字は、影を付けず(影が縁取りの上に重なってずれて見えるため)、縁取りをすべて描いたあとに本体を描く
                    boolean halo = !outline && (st.outline >= 0 || st.blur > 0f);
                    final FormattedCharSequence fg = g;
                    final float fx = x, fy = y, fslot = slot;
                    final int fc = colorParam, foc = oc, fem = st.emphasis;
                    final boolean fbelow = st.emphasisBelow, fshadow = shadow && !halo;
                    final Style fds = ds;
                    final Matrix4f fm = halo ? new Matrix4f(m) : m;
                    Runnable fill = () -> {
                        drawPiece(fg, fx, fy, fc, fm, foc, fshadow);
                        if (fem != 0) {
                            FormattedCharSequence dot = GlyphHooks.emphasisGlyph(fem, fds);
                            Matrix4f dm = GlyphHooks.emphasisPose(font, dot, fem, fbelow, fm, fx, fy, fslot);
                            drawPiece(dot, 0f, 0f, fc, dm, foc, fshadow);
                        }
                    };
                    if (halo) {
                        if (deferred == null) deferred = new ArrayList<>();
                        deferred.add(fill);
                    } else {
                        fill.run();
                    }
                } else if (st.emphasis != 0) {
                    FormattedCharSequence dot = GlyphHooks.emphasisGlyph(st.emphasis, ds);
                    Matrix4f dm = GlyphHooks.emphasisPose(font, dot, st.emphasis, st.emphasisBelow, m, x, y, slot);
                    drawPiece(dot, 0f, 0f, colorParam, dm, oc);
                }
            }
            x += slot * s;
            return true;
        }

        void finish() {
            flush();
            if (deferred != null) {
                for (Runnable r : deferred) r.run();
                deferred.clear();
            }
            for (int i = runN - 1; i >= 0; i--) close(i);
        }

        private int baseRgb(Style style) {
            TextColor tc = style.getColor();
            return tc != null ? (tc.getValue() & 0xFFFFFF) : (color & 0xFFFFFF);
        }

        private void plain(int cp, Style style) {
            if (pendCp == null) { pendCp = new IntArrayList(); pendStyle = new ArrayList<>(); }
            pendCp.add(cp);
            pendStyle.add(style);
        }

        /** 溜めた静的な文字を1回で描いて、カーソルを進める。 */
        private void flush() {
            if (pendCp == null || pendCp.isEmpty()) return;
            ArraySeq seq = new ArraySeq(pendCp.toIntArray(), pendStyle.toArray(new Style[0]));
            pendCp.clear();
            pendStyle.clear();
            drawPiece(seq, x, y, color, base);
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
                GlyphHooks.drawRubyCompat(font, run, x - run.x, y, color, shadow, base, buf, mode, light, outline, outlineColor);
                x += run.pad;
            }
            System.arraycopy(runs, i + 1, runs, i, runN - i - 1);
            runs[--runN] = null;
        }
    }
}
