package com.repair.textmeta.mixin;

import com.repair.textmeta.api.TextMeta;
import com.repair.textmeta.api.TextMetaCodec;
import com.repair.textmeta.api.effect.GlyphState;
import com.repair.textmeta.client.GlyphHooks;
import com.repair.textmeta.client.HaloPen;
import com.repair.textmeta.client.LayeredTextRenderer;
import com.repair.textmeta.client.LayerRun;
import com.repair.textmeta.client.LinkHits;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Font の「1文字描画」(StringRenderOutput#accept)だけに割り込む唯一の描画フック。
 *  - 通常の文字は insertion が null かつ稼働中レイヤが無いので、フィールド参照だけで即 return(オーバーヘッド実質ゼロ)
 *  - 独自レイヤ付きの文字だけ、pose 行列を一時的に変形して vanilla の描画をそのまま呼ぶ(描画ロジックは置換しない)
 *  - 入れ子のレイヤ(外側→内側)は、同一インスタンスが続く間を「区間」として追跡し、ルビ・演出の位相の基準にする
 */
@Mixin(targets = "net.minecraft.client.gui.Font$StringRenderOutput")
public abstract class FontStringRenderOutputMixin implements HaloPen {
    @Shadow float x;
    @Shadow @Mutable float y;
    @Shadow @Final private Matrix4f pose;
    @Shadow @Final @Mutable private float r;
    @Shadow @Final @Mutable private float g;
    @Shadow @Final @Mutable private float b;
    @Shadow @Final @Mutable private float a;       // 不透明度の演出のため、文字ごとに一時的に書き換える(描画後に必ず戻す)
    @Shadow @Final private float dimFactor;
    @Shadow @Final private boolean dropShadow;
    @Shadow @Final MultiBufferSource bufferSource;
    @Shadow @Final private Font.DisplayMode mode;
    @Shadow @Final private int packedLightCoords;
    @Shadow protected abstract void addEffect(BakedGlyph.Effect effect);

    /**
     * この描画を行っている Font。Jade の JadeFont のように、Font を継承して文字の幅や描かれる文字を変えているものがあるため、
     * 縁取り・傍点・分割などで文字を描き直すときも、同じ Font を使う(別の Font で描くと、幅や省かれる文字が食い違う)。
     * Jade の Mixin と同じ、コンストラクタ(外側の Font が先頭の引数)への注入で取得する。取得できなければ標準の Font を使う。
     */
    @Unique private Font textmeta$font;

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void textmeta$captureFont(Font outer, MultiBufferSource buffer, float x, float y, int color, boolean shadow,
                                      Matrix4f pose, Font.DisplayMode mode, int light, CallbackInfo ci) {
        this.textmeta$font = outer;
    }

    @Unique
    private Font textmeta$font() {
        Font f = this.textmeta$font;
        return f != null ? f : Minecraft.getInstance().font;
    }

    @Unique private LayerRun[] textmeta$runs;     // 最初のカスタム文字まで null(通常文字には割り当てなし)
    @Unique private int textmeta$runN;
    @Unique private int textmeta$index;
    @Unique private boolean textmeta$busy;

    @Inject(method = "accept(ILnet/minecraft/network/chat/Style;I)Z", at = @At("HEAD"), cancellable = true)
    private void textmeta$onAccept(int pos, Style style, int cp, CallbackInfoReturnable<Boolean> cir) {
        if (this.textmeta$busy) return;                              // 自分が呼んだ再入
        String ins = style.getInsertion();
        if (ins == null && this.textmeta$runN == 0) return;          // 高速パス
        if (LayeredTextRenderer.isBusy()) return;                    // 共通レンダラが自前で配置して描画中(二重処理を避ける)

        TextMeta[] stack = ins == null ? null : TextMetaCodec.decodeStack(ins);
        if (stack == null && this.textmeta$runN == 0) return;

        int idx = this.textmeta$index;
        this.textmeta$sync(stack, style, idx);
        if (stack == null) return;
        this.textmeta$index = idx + 1;

        // レイヤごとの静的な指定と演出を同じ GlyphState に累積し、size は積を取る
        GlyphState st = GlyphHooks.eval(stack, this.textmeta$runs, this.textmeta$runN, idx, cp,
                GlyphHooks.baseColor(style, this.r, this.g, this.b, this.dimFactor));
        GlyphHooks.keepIconPlain(st, stack, style, cp);              // アイコンの文字は、色・縁取り・差し替えを受けない
        float size = st.layerSize;
        if (this.textmeta$runN > 0) GlyphHooks.updateRuns(this.textmeta$runs, this.textmeta$runN, stack, size);

        // リンク: 画面の描画中なら、クリック判定用に位置を覚える(影の描画では重複するので除く)
        if (st.link && !this.dropShadow && LinkHits.active()) {
            LinkHits.add(this.pose, this.x, this.y, GlyphHooks.advance(this.textmeta$font(), cp, style) * size * st.scale, 9f, style);
        }

        boolean moved = size != 1f || st.isTransforming();
        boolean recolor = st.color >= 0;
        boolean special = st.isSpecial(true);
        if (!moved && !recolor && !special) return;                  // ルビのみ等: vanilla に任せる

        float s = size * st.scale;
        int dcp = st.cp >= 0 ? st.cp : cp;                           // 別の文字に差し替える演出(scramble / shuffle / swap)
        boolean subst = dcp != cp;
        Font actualFont = this.textmeta$font();
        float slot = GlyphHooks.advance(actualFont, cp, style);      // 元の文字が占める幅(差し替えても行の送りは変えない)
        float adv = subst ? GlyphHooks.advance(actualFont, dcp, style) : slot;
        if (subst) { st.dx += (slot - adv) * s * 0.5f; moved = true; }   // 元の幅の中央に置く

        float x0 = this.x;
        float a0 = this.a;
        boolean shadowPass = this.dropShadow;
        float baseA = a0 * st.alpha;
        float alpha = baseA * st.blend;                              // 本体(新しい文字)の不透明度
        float alpha2 = st.cp2 >= 0 ? baseA * (1f - st.blend) : 0f;   // 切り替え前の文字(薄れていく)の不透明度
        boolean faded = st.alpha != 1f || st.blend != 1f;
        boolean drawMain = !(faded && alpha < GlyphHooks.MIN_ALPHA); // 薄すぎる(見えない)文字は描かない
        boolean drawOld = alpha2 >= GlyphHooks.MIN_ALPHA;
        if ((!drawMain && !drawOld) || (st.shatter > 0f && shadowPass)) {
            this.x = x0 + slot * s;                                  // 描かずに送りだけ進める
            cir.setReturnValue(true);
            return;
        }

        Style ds = style;
        if (recolor) ds = ds.withColor(TextColor.fromRgb(st.color));
        if (st.obfuscated) ds = ds.withObfuscated(true);
        if (st.underline != 0) ds = ds.withUnderlined(false);       // 標準の線は、種類の違う線で置き換える
        if (st.strike != 0) ds = ds.withStrikethrough(false);

        boolean ok = true;
        boolean advanced = subst || !drawMain;                       // 本体を vanilla に描かせない場合は、送りを自分で進める
        if (moved) GlyphHooks.begin(this.pose, st, s, x0, this.y, adv);
        if (faded) this.a = alpha;
        this.textmeta$busy = true;
        try {
            boolean extras = !shadowPass && (st.outline >= 0 || st.blur > 0f || st.emphasis != 0 || st.shatter > 0f || drawOld);
            Font font = extras ? actualFont : null;
            int rgb = extras ? GlyphHooks.baseColor(ds, this.r, this.g, this.b, this.dimFactor) : 0;
            Style plain = extras ? ds.withInsertion(null) : null;
            // 切り替え前の文字(クロスフェード)。新しい文字の下に、中央をそろえて描く
            if (extras && drawOld) {
                int cp2 = st.cp2;
                float adv2 = GlyphHooks.advance(actualFont, cp2, style);
                font.drawInBatch(FormattedCharSequence.codepoint(cp2, plain), x0 + (adv - adv2) * 0.5f, this.y,
                        (GlyphHooks.alphaByte(alpha2) << 24) | (rgb & 0xFFFFFF), false, this.pose,
                        this.bufferSource, this.mode, 0, this.packedLightCoords);
            }
            if (drawMain) {
                FormattedCharSequence one = null;
                if (extras && (st.outline >= 0 || st.blur > 0f || st.shatter > 0f)) {
                    one = FormattedCharSequence.codepoint(dcp, plain);
                    if (st.outline >= 0 || st.blur > 0f) {
                        this.textmeta$halo(pos, GlyphHooks.haloStyle(ds), dcp, x0, rgb, alpha, st);
                    }
                }
                boolean shattered = false;
                if (st.shatter > 0f) {
                    int argb = (GlyphHooks.alphaByte(alpha) << 24) | (rgb & 0xFFFFFF);
                    shattered = GlyphHooks.drawShatter(font, one, x0, this.y, argb, this.pose, this.bufferSource, this.mode,
                            this.packedLightCoords, st);
                    advanced |= shattered;
                }
                if (!shattered) ok = ((FormattedCharSink) (Object) this).accept(pos, ds, dcp);
                if (extras && st.emphasis != 0) {
                    FormattedCharSequence dot = GlyphHooks.emphasisGlyph(st.emphasis, ds);
                    Matrix4f dm = GlyphHooks.emphasisPose(font, dot, st.emphasis, st.emphasisBelow, this.pose, x0, this.y, slot);
                    font.drawInBatch(dot, 0f, 0f, (GlyphHooks.alphaByte(alpha) << 24) | (rgb & 0xFFFFFF), false, dm,
                            this.bufferSource, this.mode, 0, this.packedLightCoords);
                }
                if (st.underline != 0 || st.strike != 0) this.textmeta$lines(ds, st, x0, slot * s, s);
            }
        } finally {
            this.textmeta$busy = false;
            this.a = a0;
            if (moved) GlyphHooks.end(this.pose);
        }
        if (advanced) this.x = x0 + slot * s;
        else if (moved && s != 1f) this.x = x0 + (this.x - x0) * s;  // 拡大した分だけ送り幅を広げる
        cir.setReturnValue(ok);
    }

    @Unique private int textmeta$haloPos, textmeta$haloCp;
    @Unique private Style textmeta$haloStyle;
    @Unique private float textmeta$haloX, textmeta$haloY;

    /**
     * 縁取り・にじみを、今の描画(StringRenderOutput)をそのまま使って描く。
     * Font#drawInBatch を毎回呼ばないので、描画の準備(オブジェクトの生成)が掛からない。書き換えた値は必ず戻す。
     */
    @Unique
    private void textmeta$halo(int pos, Style style, int cp, float x0, int mainRgb, float alpha, GlyphState st) {
        float x = this.x, y = this.y, r0 = this.r, g0 = this.g, b0 = this.b, a0 = this.a;
        this.textmeta$haloPos = pos;
        this.textmeta$haloCp = cp;
        this.textmeta$haloStyle = style;
        this.textmeta$haloX = x0;
        this.textmeta$haloY = y;
        GlyphHooks.pushHaloDepth(this.pose);
        try {
            GlyphHooks.halo(this, this.pose, mainRgb, alpha, st, GlyphHooks.thinStrokes(cp));
        } finally {
            GlyphHooks.popHaloDepth(this.pose);
            this.x = x;
            this.y = y;
            this.r = r0;
            this.g = g0;
            this.b = b0;
            this.a = a0;
        }
    }

    @Override
    public void textmeta$stamp(float dx, float dy, int argb) {
        this.x = this.textmeta$haloX + dx;
        this.y = this.textmeta$haloY + dy;
        this.r = ((argb >> 16) & 255) / 255f;
        this.g = ((argb >> 8) & 255) / 255f;
        this.b = (argb & 255) / 255f;
        this.a = (argb >>> 24) / 255f;
        ((FormattedCharSink) (Object) this).accept(this.textmeta$haloPos, this.textmeta$haloStyle, this.textmeta$haloCp);
    }

    /** 下線/取り消し線の種類(二重線・破線・点線)。vanilla の線と同じ仕組み(addEffect)で、文字の位置のずれには追従する(回転・拡大には追従しない)。 */
    @Unique
    private void textmeta$lines(Style ds, GlyphState st, float x0, float width, float s) {
        float f7 = this.dropShadow ? 1f : 0f;
        float cr = this.r, cg = this.g, cb = this.b;
        TextColor tc = ds.getColor();
        if (tc != null) {
            int c = tc.getValue();
            cr = ((c >> 16) & 255) / 255f * this.dimFactor;
            cg = ((c >> 8) & 255) / 255f * this.dimFactor;
            cb = (c & 255) / 255f * this.dimFactor;
        }
        // 模様は影をずらす前の座標で作り、あとから f7 だけずらす(影の点が本体の点の真下に重なる。ずらした後で作ると、点線の影が隙間に入り込んで見える)
        float xs = x0 + st.dx - 1f, xe = x0 + st.dx + width;
        float yb = this.y + st.dy + f7;
        if (st.underline != 0) this.textmeta$pattern(st.underline, xs, xe, f7, yb + 8f, s, cr, cg, cb);
        if (st.strike != 0) this.textmeta$pattern(st.strike, xs, xe, f7, yb + (st.strike == TextMeta.LINE_DOUBLE ? 2.5f : 3.5f), s, cr, cg, cb);
    }

    @Unique
    private void textmeta$pattern(int kind, float xs, float xe, float sh, float top, float th, float cr, float cg, float cb) {
        if (kind == TextMeta.LINE_DOUBLE) {
            this.textmeta$rect(xs + sh, xe + sh, top, th, cr, cg, cb);
            this.textmeta$rect(xs + sh, xe + sh, top + 2f * th, th, cr, cg, cb);
            return;
        }
        float period = kind == TextMeta.LINE_DASHED ? 4f : 2f;
        float on = kind == TextMeta.LINE_DASHED ? 3f : 1f;
        int guard = 0;
        for (float c = (float) Math.floor(xs / period) * period; c < xe && guard++ < 64; c += period) {
            float a = Math.max(c, xs), b = Math.min(c + on, xe);
            if (b > a) this.textmeta$rect(a + sh, b + sh, top, th, cr, cg, cb);
        }
    }

    @Unique
    private void textmeta$rect(float x0, float x1, float top, float th, float cr, float cg, float cb) {
        this.addEffect(new BakedGlyph.Effect(x0, top + th, x1, top, 0.01f, cr, cg, cb, this.a));
    }

    @Inject(method = "finish(IF)F", at = @At("HEAD"))
    private void textmeta$onFinish(int bg, float endX, CallbackInfoReturnable<Float> cir) {
        for (int i = this.textmeta$runN - 1; i >= 0; i--) this.textmeta$close(i);
    }

    /** 稼働中レイヤを今回の文字のスタックに合わせる: 外れたものを内側から閉じ、新しく現れたものを外側から開く。 */
    @Unique
    private void textmeta$sync(TextMeta[] stack, Style style, int idx) {
        for (int i = this.textmeta$runN - 1; i >= 0; i--) {
            if (stack == null || !GlyphHooks.contains(stack, this.textmeta$runs[i].meta)) this.textmeta$close(i);
        }
        if (stack == null) return;
        float scale = 1f;
        for (TextMeta m : stack) {
            scale *= m.size();
            if (GlyphHooks.indexOf(this.textmeta$runs, this.textmeta$runN, m) < 0) this.textmeta$open(m, style, idx, scale);
        }
    }

    @Unique
    private void textmeta$open(TextMeta m, Style style, int idx, float groupScale) {
        if (this.textmeta$runs == null) this.textmeta$runs = new LayerRun[8];
        if (this.textmeta$runN >= this.textmeta$runs.length) return;
        float pad = 0f;
        if (m.ruby() != null) {                                      // ルビが長い場合は前に余白を空ける
            pad = GlyphHooks.rubyPad(m, style, groupScale);
            this.x += pad;
        }
        LayerRun run = GlyphHooks.newRun(m, idx, style, groupScale, this.x, pad);
        this.textmeta$runs[this.textmeta$runN++] = run;
    }

    @Unique
    private void textmeta$close(int i) {
        LayerRun run = this.textmeta$runs[i];
        if (run.meta.ruby() != null) {
            GlyphHooks.drawRuby(run, this.x - run.x, this.y, this.pose, this.bufferSource, this.mode,
                    this.packedLightCoords, this.r, this.g, this.b, this.a, this.dimFactor, this.dropShadow);
            this.x += run.pad;                                       // 後ろ側の余白
        }
        int n = this.textmeta$runN;
        System.arraycopy(this.textmeta$runs, i + 1, this.textmeta$runs, i, n - i - 1);
        this.textmeta$runs[n - 1] = null;
        this.textmeta$runN = n - 1;
    }
}
