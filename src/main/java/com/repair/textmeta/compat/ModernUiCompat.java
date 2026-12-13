package com.repair.textmeta.compat;

import com.google.common.collect.MapMaker;
import com.mojang.logging.LogUtils;
import com.repair.textmeta.api.TextMeta;
import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.api.TextMetaCodec;
import com.repair.textmeta.api.effect.GlyphState;
import com.repair.textmeta.api.effect.Timeline;
import com.repair.textmeta.client.GlyphHooks;
import com.repair.textmeta.client.LayerRun;
import com.repair.textmeta.config.ClientConfig;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import org.joml.Matrix4f;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentMap;

/**
 * Modern UI(文字エンジン有効時)向けの描画経路。クライアント専用・描画スレッド専用。
 *
 * 方針:
 *  - Modern UI の内部クラスには依存しない(コンパイル時の依存なし)。リフレクションで「文字エンジンが有効か」と
 *    「FormattedTextWrapper か」を確認するだけで、失敗しても無効化されるだけ。
 *  - 独自レイヤを含む文字列だけを引き受け、描画そのものは公開API(Font#drawInBatch)経由で Modern UI に任せる。
 *    静的な区間は1回でまとめて描画し、変形が必要な文字だけを個別に描画する。
 *  - 色の演出は Style ではなく drawInBatch の色引数で渡す(Style を毎フレーム変えると Modern UI のレイアウトキャッシュが肥大するため)。
 *  - 独自レイヤを含まない文字列は検出だけして即座に元の描画へ戻す(検出結果は弱参照でキャッシュ)。
 */
public final class ModernUiCompat {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String WRAPPER_CLASS = "icyllis.modernui.mc.text.FormattedTextWrapper";
    private static final String FONT_FIELD = "modernUI_MC$textRenderer";   // Modern UI の Font Mixin が追加するフィールド
    /** 背景だけを描かせるための極小アルファ(4/255)。0〜3 は「未指定」として不透明扱いになるため 4 が下限。 */
    private static final int INVISIBLE_TEXT = 0x04FFFFFF;

    private static final ConcurrentMap<FormattedCharSequence, Boolean> WRAPPED = new MapMaker().weakKeys().makeMap();
    private static final Matrix4f SCRATCH = new Matrix4f();

    private static volatile int state;           // 0=未判定 1=有効 -1=無効
    private static Class<?> wrapperClass;
    private static boolean busy;                 // 自分が呼んだ drawInBatch への再入防止

    private ModernUiCompat() {}

    /** Modern UI の文字エンジンが Font を置き換えているか(初回のみ判定)。 */
    public static boolean active() {
        int s = state;
        if (s == 0) { s = detect(); state = s; }
        return s > 0;
    }

    private static int detect() {
        try {
            Font.class.getDeclaredField(FONT_FIELD);
        } catch (Throwable t) {
            return -1;
        }
        try {
            wrapperClass = Class.forName(WRAPPER_CLASS);
        } catch (Throwable t) {
            wrapperClass = null;      // 判別できなくても動く(キャッシュなしで毎回走査)
        }
        LOGGER.info("[textmeta] Modern UI text engine detected; using compatibility renderer for ruby/effects");
        return 1;
    }

    // ------------------------------------------------------------ 入口の判定
    public static boolean shouldHandle(FormattedCharSequence seq) {
        if (busy || !active()) return false;
        return hasLayers(seq);
    }

    /** Component 版: 独自レイヤを含む場合のみ描画用シーケンスを返す。そうでなければ null。 */
    @Nullable
    public static FormattedCharSequence resolve(Component text) {
        if (busy || !active()) return null;
        Component c = ClientConfig.markupRender ? TextMetaApi.transform(text) : text;
        FormattedCharSequence seq = c.getVisualOrderText();
        return hasLayers(seq) ? seq : null;
    }

    private static boolean hasLayers(FormattedCharSequence seq) {
        Class<?> wc = wrapperClass;
        if (wc != null && seq.getClass() == wc) {
            Boolean b = WRAPPED.get(seq);
            if (b == null) {
                b = scan(seq);
                WRAPPED.put(seq, b);
            }
            return b;
        }
        return scan(seq);
    }

    private static boolean scan(FormattedCharSequence seq) {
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

    // ------------------------------------------------------------ 描画
    /** @return 描画後の幅(Font#drawInBatch の戻り値と同じ意味)。失敗時は null(この場合は元の描画に戻り、互換経路は無効化)。 */
    @Nullable
    public static Integer draw(Font font, FormattedCharSequence seq, float x, float y, int color, boolean shadow,
                               Matrix4f base, MultiBufferSource buf, Font.DisplayMode mode, int bg, int light) {
        Renderer r = new Renderer(font, x, y, adjust(color), shadow, base, buf, mode, light, -1);
        busy = true;
        try {
            if (bg != 0) {
                // 背景だけを Modern UI に描かせる: 文字は極小アルファで実質不可視、背景は bg の色で描かれる
                font.drawInBatch(seq, x, y, INVISIBLE_TEXT, false, base, buf, mode, bg, light);
            }
            seq.accept(r);
            r.finish();
        } catch (RuntimeException e) {
            fail(e);
            return null;
        } finally {
            busy = false;
        }
        return (int) r.x + (shadow ? 1 : 0);
    }

    /** 光るインクの縁取り(8方向にずらした縁取り色 + 中央の通常描画)。vanilla と同じ構成。 */
    public static boolean drawOutline(Font font, FormattedCharSequence seq, float x, float y, int color, int outlineColor,
                                      Matrix4f base, MultiBufferSource buf, int light) {
        int oc = adjust(outlineColor), c = adjust(color);
        busy = true;
        try {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dy == 0) continue;
                    Renderer r = new Renderer(font, x + dx, y + dy, oc, false, base, buf, Font.DisplayMode.NORMAL, light, oc & 0xFFFFFF);
                    seq.accept(r);
                    r.finish();
                }
            }
            Renderer center = new Renderer(font, x, y, c, false, base, buf, Font.DisplayMode.POLYGON_OFFSET, light, -1);
            seq.accept(center);
            center.finish();
        } catch (RuntimeException e) {
            fail(e);
            return false;
        } finally {
            busy = false;
        }
        return true;
    }

    private static void fail(RuntimeException e) {
        LOGGER.warn("[textmeta] Modern UI compatibility renderer failed; disabling it", e);
        state = -1;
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
        float x;
        LayerRun[] runs;
        int runN, index;
        IntArrayList pendCp;
        List<Style> pendStyle;

        Renderer(Font font, float x, float y, int color, boolean shadow, Matrix4f base,
                 MultiBufferSource buf, Font.DisplayMode mode, int light, int force) {
            this.font = font; this.x = x; this.y = y; this.color = color; this.shadow = shadow;
            this.base = base; this.buf = buf; this.mode = mode; this.light = light; this.force = force;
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
            Matrix4f m = base;
            if (moved) {
                SCRATCH.set(base);
                GlyphHooks.applyTransform(SCRATCH, st, s, x, y, adv);
                m = SCRATCH;
            }
            font.drawInBatch(g, x, y, colorParam, shadow, m, buf, mode, 0, light);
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
            font.drawInBatch(seq, x, y, color, shadow, base, buf, mode, 0, light);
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
                GlyphHooks.drawRubyCompat(font, run, x - run.x, y, color, shadow, base, buf, mode, light, force);
                x += run.pad;
            }
            System.arraycopy(runs, i + 1, runs, i, runN - i - 1);
            runs[--runN] = null;
        }
    }
}
