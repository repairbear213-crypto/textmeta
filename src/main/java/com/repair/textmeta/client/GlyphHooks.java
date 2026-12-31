package com.repair.textmeta.client;

import com.repair.textmeta.api.TextMeta;
import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.api.effect.GlyphState;
import com.repair.textmeta.api.effect.Timeline;
import com.mojang.logging.LogUtils;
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
import org.slf4j.Logger;

/**
 * Mixin から呼ばれる描画補助(Mixinクラスには static メンバを置けないためここに集約)。
 * 描画スレッド専用。スクラッチ用の行列/状態は使い回してアロケーションを避ける。
 */
public final class GlyphHooks {
    private static final Matrix4f SAVED = new Matrix4f();
    private static final Matrix4f SHEAR = new Matrix4f();
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Matrix4f RUBY = new Matrix4f();
    private static final Matrix4f EMPH = new Matrix4f();
    private static final Matrix4f HALO = new Matrix4f();
    /**
     * vanilla の文字の描画で、縁取り・にじみを本体よりわずかに奥へ置く量(影の 0.03 の半分)。
     * vanilla は本体の描画に影のぶん(+0.03)の奥行きを足すので、その手前の基準位置(背景と同じ奥行き)より手前に収まる。
     * Modern UI など、本体を基準の奥行きのまま描く側では 0 にする(負にすると、ツールチップの背景の奥に隠れて縁取りが消える)。
     */
    public static final float HALO_DEPTH = -0.015f;
    private static final GlyphState STATE = new GlyphState();
    /** 縁取り・にじみ用: 周囲8方向。 */
    private static final float[][] RING = {{-1f, 0f}, {1f, 0f}, {0f, -1f}, {0f, 1f}, {-1f, -1f}, {1f, -1f}, {-1f, 1f}, {1f, 1f}};
    /** 軽量設定で使う4方向。 */
    private static final float[][] CROSS = {{-1f, 0f}, {1f, 0f}, {0f, -1f}, {0f, 1f}};
    /** RING の間の8点(半分の長さで指定)。合わせて、正方形の辺上の16方向になる。 */
    private static final float[][] BETWEEN = {{-2f, -1f}, {-2f, 1f}, {2f, -1f}, {2f, 1f}, {-1f, -2f}, {1f, -2f}, {-1f, 2f}, {1f, 2f}};
    /** 上付き/下付き文字の大きさと、基準線からのずらし量(px)。 */
    private static final float SCRIPT_SCALE = 0.65f, SUP_RAISE = 3f, SUB_DROP = 1.5f;
    /** これより薄い不透明度(4/255 未満)は vanilla が「指定なし(不透明)」として扱うので、描かない。 */
    public static final float MIN_ALPHA = 4f / 255f;

    private GlyphHooks() {}

    /** Component の描画/幅計算/折り返しの入口で呼ばれる。マークアップを含む場合のみ変換後の Component を返す。 */
    public static FormattedText markup(FormattedText t) {
        if (ClientConfig.markupRender && !BookPreview.rawEditor && t instanceof Component c) return TextMetaApi.transformForRender(c);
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

    /**
     * この文字に掛かる全レイヤ(外側→内側)の静的な指定と演出を、共有の GlyphState に累積して返す(描画スレッド専用)。
     * 位置・回転は加算、拡大は乗算、色は内側が優先。size の積は layerSize に入る。
     */
    public static GlyphState eval(TextMeta[] stack, LayerRun[] runs, int runN, int idx, int cp, int baseColor) {
        GlyphState st = STATE;
        st.reset();
        st.baseColor = baseColor;
        st.origCp = cp;
        boolean anim = ClientConfig.animations;
        int placeOk = -1;                       // この表示場所で演出を再生してよいか(-1 未確認 / 0 不可 / 1 可)。演出がある文字だけ調べる
        float globalIntensity = ClientConfig.effectIntensity;
        boolean ruby = false;
        float size = 1f;
        double now = 0;
        boolean clock = false;
        for (TextMeta m : stack) {
            size *= m.size();
            if (m.ruby() != null) ruby = true;
            if (m.hasStatic()) applyStatic(m, st, size);
            Timeline tl = m.timeline();
            if (tl != null && anim) {
                if (placeOk < 0) placeOk = TextContext.effectsEnabled() ? 1 : 0;
                if (placeOk == 1) {
                    if (!clock) { now = Util.getMillis() / 1000.0; clock = true; }
                    int k = indexOf(runs, runN, m);
                    st.layerBase = m.base();
                    float intensity = globalIntensity * m.intensity();       // 設定の強さ × このレイヤの強さ(intensity=)
                    if (intensity < 1f) snapshot(st);
                    tl.evaluate(st, k < 0 ? idx : idx - runs[k].start, now);
                    if (intensity < 1f) damp(st, intensity);
                }
            }
        }
        st.layerBase = null;
        st.layerSize = size;
        st.emphasisBelow = ruby;
        return st;
    }

    /** 私用領域の文字は、リソースパックのアイコン(満腹度など)として使われる。 */
    public static boolean isIcon(int cp) { return Character.getType(cp) == Character.PRIVATE_USE; }

    /**
     * アイコンの文字は、色・縁取り・にじみ・文字の差し替えの対象から外す(動き・大きさ・不透明度は変えない)。
     * 翻訳キーの color= は、文字の Style の色として載るため、§r でその Style に戻ったアイコンにも色が付く。
     * キー定義の色がそのまま Style に載っている場合だけ、白(元の色)で描く。§f などで明示された色は変えない。
     */
    public static void keepIconPlain(GlyphState st, TextMeta[] stack, Style style, int cp) {
        if (!ClientConfig.keepIconsPlain || !isIcon(cp)) return;
        for (int i = stack.length - 1; i >= 0; i--) {             // 指定ごとの keep_icons=false(内側を優先)
            String keep = stack[i].extras().get("keep_icons");
            if (keep == null) continue;
            if (keep.equals("false")) return;
            break;
        }
        st.outline = -1; st.blur = 0f; st.obfuscated = false; st.emphasis = 0;
        st.cp = -1; st.cp2 = -1; st.blend = 1f;
        st.color = -1;
        TextColor tc = style.getColor();
        if (tc == null) return;
        int shown = tc.getValue() & 0xFFFFFF;
        for (int i = stack.length - 1; i >= 0; i--) {
            int c = stack[i].color();
            if (c >= 0) {
                if (shown == (c & 0xFFFFFF)) st.color = 0xFFFFFF;
                break;
            }
        }
    }

    private static final float[] SNAP = new float[10];

    private static void snapshot(GlyphState s) {
        SNAP[0] = s.dx; SNAP[1] = s.dy; SNAP[2] = s.rot; SNAP[3] = s.shearX; SNAP[4] = s.shearY;
        SNAP[5] = s.scale; SNAP[6] = s.flipX; SNAP[7] = s.flipY; SNAP[8] = s.alpha; SNAP[9] = s.shatter;
    }

    /** 設定の「演出の強さ」: 直前の snapshot からこのレイヤの演出が加えた変化だけを k 倍に弱める(静的な指定や他のレイヤは変えない)。 */
    private static void damp(GlyphState s, float k) {
        s.dx = SNAP[0] + (s.dx - SNAP[0]) * k;
        s.dy = SNAP[1] + (s.dy - SNAP[1]) * k;
        s.rot = SNAP[2] + (s.rot - SNAP[2]) * k;
        s.shearX = SNAP[3] + (s.shearX - SNAP[3]) * k;
        s.shearY = SNAP[4] + (s.shearY - SNAP[4]) * k;
        s.scale = ratio(SNAP[5], s.scale, k);
        s.flipX = ratio(SNAP[6], s.flipX, k);
        s.flipY = ratio(SNAP[7], s.flipY, k);
        s.alpha = ratio(SNAP[8], s.alpha, k);
        s.shatter = SNAP[9] + (s.shatter - SNAP[9]) * k;
    }

    /** 乗算で積み上げる値(拡大率・不透明度など)の、変化の割合を k 倍に弱める。 */
    private static float ratio(float before, float after, float k) {
        if (before <= 1e-4f || before == after) return after;
        return before * (1f + (after / before - 1f) * k);
    }

    /** 演出を使わない静的な指定(不透明度・縁取り・にじみ・上付き下付き・傍点・線の種類)を反映する。 */
    private static void applyStatic(TextMeta m, GlyphState st, float size) {
        if (m.opacity() != 1f) st.alpha *= m.opacity();
        if (m.outline() >= 0) { st.outline = m.outline(); st.outlineWidth = m.outlineWidth(); }
        if (m.blur() > 0f) st.blur = Math.max(st.blur, m.blur());
        int sc = m.script();
        if (sc != 0) {
            st.scale *= SCRIPT_SCALE;
            st.dy += (sc == TextMeta.SUPERSCRIPT ? -SUP_RAISE : SUB_DROP) * size;
        }
        if (m.emphasis() != 0) st.emphasis = m.emphasis();
        if (m.underlineStyle() != 0) st.underline = m.underlineStyle();
        if (m.strikeStyle() != 0) st.strike = m.strikeStyle();
        if (m.link() != null) st.link = true;
    }

    public static float advance(int cp, Style style) { return advance(Minecraft.getInstance().font, cp, style); }

    /** 実際に描画している Font(Jade の JadeFont のように、幅の測り方を変えたものを含む)で測った文字の幅。 */
    public static float advance(Font font, int cp, Style style) {
        return font.getSplitter().stringWidth(FormattedCharSequence.codepoint(cp, style));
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
        float sx = s, sy = s;
        if (st != null) { sx *= st.flipX; sy *= st.flipY; }
        if (sx != 1f || sy != 1f) pose.scale(sx, sy, 1f);
        pose.translate(-cx, -cy, 0f);
    }

    public static void end(Matrix4f pose) { pose.set(SAVED); }

    private static final Matrix4f HALO_SAVED = new Matrix4f();
    /** 縁取り・にじみを描く間だけ pose を奥へずらす(必ず popHaloDepth で戻す)。 */
    public static void pushHaloDepth(Matrix4f pose) { HALO_SAVED.set(pose); pose.translate(0f, 0f, HALO_DEPTH); }
    public static void popHaloDepth(Matrix4f pose) { pose.set(HALO_SAVED); }

    // ---------------------------------------------------------------- 縁取り・にじみ・傍点・分裂
    public static int alphaByte(float a) { return Math.max(0, Math.min(255, (int) (a * 255f + 0.5f))); }

    /**
     * 文字の周囲8方向に同じ文字を重ねて、縁取り(色の指定)とにじみ(元の色の薄い重ね)を描く。本体はこの後に呼び出し側が描く。
     * Font の公開API(drawInBatch)だけを使うので、vanilla / Modern UI のどちらでも動く。影は付けない。
     * @param glyph    1文字(insertion なし)の文字列
     * @param mainRgb  本体の色(0xRRGGBB)。にじみの色に使う
     * @param a        本体の不透明度(0〜1)
     */
    public static void drawHalo(Font font, FormattedCharSequence glyph, float x, float y, Matrix4f basePose,
                                MultiBufferSource buf, Font.DisplayMode mode, int light, int mainRgb, float a, GlyphState st, float depth, boolean thin) {
        // 縁取りは1文字ずつ描くので、後ろの文字の縁取りが前の文字の本体を欠かないよう、(vanilla では)深度でも本体より奥に置く
        Matrix4f pose = depth != 0f ? HALO.set(basePose).translate(0f, 0f, depth) : basePose;
        halo((dx, dy, argb) -> font.drawInBatch(glyph, x + dx, y + dy, argb, false, pose, buf, mode, 0, light),
                basePose, mainRgb, a, st, thin);
    }

    private static final boolean MODERN_UI = net.minecraftforge.fml.ModList.get().isLoaded("modernui");

    /**
     * 線が細い字形か。縁取りのずらし量より線が細いと、8方向の写しの間に隙間が出てギザギザになる。
     * 非ラテン文字(Unicode フォント)、Modern UI のフォント、Unicode フォントの強制が対象。
     */
    public static boolean thinStrokes(int codePoint) {
        return codePoint > 0xFF || MODERN_UI || Minecraft.getInstance().isEnforceUnicode();
    }

    /** にじみと縁取りの、ずらし量・色・不透明度を決めて pen に描かせる。 */
    public static void halo(HaloPen pen, Matrix4f pose, int mainRgb, float a, GlyphState st, boolean thin) {
        if (st.blur > 0f) {
            float b = Math.min(st.blur, 1f);
            float r = 0.5f + 0.75f * b;
            float pa = a * (0.10f + 0.16f * b);
            if (pa >= MIN_ALPHA) {
                int argb = (alphaByte(pa) << 24) | (mainRgb & 0xFFFFFF);
                for (float[] o : ClientConfig.lightweight ? CROSS : RING) pen.textmeta$stamp(o[0] * r, o[1] * r, argb);
            }
        }
        if (st.outline >= 0) {
            float oa = a * st.outlineAlpha;
            if (oa >= MIN_ALPHA) {
                int argb = (alphaByte(oa) << 24) | (st.outline & 0xFFFFFF);
                float w = snapToDevicePixels(st.outlineWidth, pose);
                for (float[] o : ClientConfig.lightweight ? CROSS : RING) pen.textmeta$stamp(o[0] * w, o[1] * w, argb);
                // 細い線では中間の位置も描いて、写しの隙間を埋める(太さが 0.5 以下なら隙間は目立たないので省く)
                if (thin && w > 0.5f && !ClientConfig.lightweight) {
                    float h = w * 0.5f;
                    for (float[] o : BETWEEN) pen.textmeta$stamp(o[0] * h, o[1] * h, argb);
                }
            }
        }
    }

    /**
     * 画面(GUI)の中では、縁取りの太さを画面のピクセルの整数倍にそろえる(最低1ピクセル)。
     * 小数のピクセルだけずらすと、文字ごと・位置ごとにピクセルの割り当てがばらついて、縁取りがギザギザに見えるため。
     * ワールド内(看板など)は遠近で大きさが変わるので、そのまま。
     */
    static float snapToDevicePixels(float width, Matrix4f pose) {
        if (TextContext.current() == TextContext.WORLD) return width;
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        float k = (float) (guiScale * Math.hypot(pose.m00(), pose.m01()));     // 描画先の座標 1 が、画面の何ピクセルか
        if (!(k > 1e-4f) || !Float.isFinite(k)) return width;
        return Math.max(1f, Math.round(width * k)) / k;
    }

    /**
     * 縁取り・にじみ用の文字の Style。文字の色・下線・取り消し線・文字化けを外す。
     * 文字に色(Style の色)が付いていると、描画に渡す色(縁取りの色・にじみの色)よりそちらが優先されて、
     * 縁取りが本体と同じ色で描かれて文字が太く潰れて見えるため。
     */
    public static Style haloStyle(Style style) {
        return style.withColor((TextColor) null).withUnderlined(false).withStrikethrough(false)
                .withObfuscated(false).withInsertion(null);
    }

    /** 傍点の文字(点=・、丸=○)。本文の装飾(下線・取り消し線・文字化け)は引き継がない。 */
    public static FormattedCharSequence emphasisGlyph(int kind, Style style) {
        Style s = style.withUnderlined(false).withStrikethrough(false).withObfuscated(false).withInsertion(null);
        return FormattedCharSequence.codepoint(kind == TextMeta.EMPHASIS_CIRCLE ? 0x25CB : 0x30FB, s);
    }

    /** 傍点を描くための行列(共有のスクラッチ)。位置は文字の上、below なら下。描画は呼び出し側が x=0,y=0 で行う。 */
    public static Matrix4f emphasisPose(Font font, FormattedCharSequence dot, int kind, boolean below,
                                        Matrix4f pose, float x, float y, float adv) {
        float sc = kind == TextMeta.EMPHASIS_CIRCLE ? 0.5f : 0.6f;
        float dw = font.getSplitter().stringWidth(dot);
        float px = x + adv * 0.5f - dw * sc * 0.5f;
        float py = below ? y + 9f : y - 5f;
        return EMPH.set(pose).translate(px, py, 0f).scale(sc, sc, 1f);
    }

    private static boolean shatterDisabled;

    /** 破片への分割描画が使えるか(一度でも失敗したら、以後は使わない)。 */
    public static boolean shatterUsable() { return !shatterDisabled; }

    /**
     * 文字を細かい破片に分けて、散らして描く。amount と散らばり方は st に従う。
     * 文字の描画側が想定外の頂点の渡し方をする場合(他の mod の文字描画など)に備え、例外が出たら以後は無効にして false を返す。
     * @return 描けたら true。false のときは何も描かれていないので、呼び出し側が通常の描画で代用する
     */
    public static boolean drawShatter(Font font, FormattedCharSequence glyph, float x, float y, int argb, Matrix4f pose,
                                      MultiBufferSource buf, Font.DisplayMode mode, int light, GlyphState st) {
        if (shatterDisabled) return false;
        ShatterBuffer sb = ShatterBuffer.SHARED;
        sb.begin(buf, pose, st);
        try {
            font.drawInBatch(glyph, x, y, argb, false, pose, sb, mode, 0, light);
            return true;
        } catch (RuntimeException e) {
            shatterDisabled = true;
            LOGGER.warn("TextMeta: shatter is not supported by the current text renderer; falling back to a plain fade", e);
            return false;
        } finally {
            sb.end();
        }
    }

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
