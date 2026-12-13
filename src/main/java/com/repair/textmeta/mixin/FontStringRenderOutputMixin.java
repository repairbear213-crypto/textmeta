package com.repair.textmeta.mixin;

import com.repair.textmeta.api.TextMeta;
import com.repair.textmeta.api.TextMetaCodec;
import com.repair.textmeta.api.effect.GlyphState;
import com.repair.textmeta.api.effect.Timeline;
import com.repair.textmeta.client.GlyphHooks;
import com.repair.textmeta.client.LayeredTextRenderer;
import com.repair.textmeta.client.LayerRun;
import com.repair.textmeta.config.ClientConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSink;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Font の「1文字描画」(StringRenderOutput#accept)だけに割り込む唯一の描画フック。
 *  - 通常の文字は insertion が null かつ稼働中レイヤが無いので、フィールド参照だけで即 return(オーバーヘッド実質ゼロ)
 *  - 独自レイヤ付きの文字だけ、pose 行列を一時的に変形して vanilla の描画をそのまま呼ぶ(描画ロジックは置換しない)
 *  - 入れ子のレイヤ(外側→内側)は、同一インスタンスが続く間を「区間」として追跡し、ルビ・演出の位相の基準にする
 */
@Mixin(targets = "net.minecraft.client.gui.Font$StringRenderOutput")
public abstract class FontStringRenderOutputMixin {
    @Shadow float x;
    @Shadow float y;
    @Shadow @Final private Matrix4f pose;
    @Shadow @Final private float r;
    @Shadow @Final private float g;
    @Shadow @Final private float b;
    @Shadow @Final private float a;
    @Shadow @Final private float dimFactor;
    @Shadow @Final private boolean dropShadow;
    @Shadow @Final MultiBufferSource bufferSource;
    @Shadow @Final private Font.DisplayMode mode;
    @Shadow @Final private int packedLightCoords;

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

        // レイヤごとの演出を同じ GlyphState に累積し、size は積を取る
        float size = 1f;
        GlyphState st = null;
        for (TextMeta m : stack) {
            size *= m.size();
            Timeline tl = m.timeline();
            if (tl != null && ClientConfig.animations) {
                if (st == null) st = GlyphHooks.state(GlyphHooks.baseColor(style, this.r, this.g, this.b, this.dimFactor));
                int k = GlyphHooks.indexOf(this.textmeta$runs, this.textmeta$runN, m);
                GlyphHooks.evaluate(tl, st, k < 0 ? idx : idx - this.textmeta$runs[k].start);
            }
        }
        if (this.textmeta$runN > 0) GlyphHooks.updateRuns(this.textmeta$runs, this.textmeta$runN, stack, size);

        boolean moved = size != 1f || (st != null && st.isTransforming());
        boolean recolor = st != null && st.color >= 0;
        if (!moved && !recolor) return;                              // ルビのみ等: vanilla に任せる

        float s = size * (st == null ? 1f : st.scale);
        Style drawStyle = recolor ? style.withColor(TextColor.fromRgb(st.color)) : style;
        float x0 = this.x;
        if (moved) GlyphHooks.begin(this.pose, st, s, x0, this.y, GlyphHooks.advance(cp, style));

        boolean ok;
        this.textmeta$busy = true;
        try {
            ok = ((FormattedCharSink) (Object) this).accept(pos, drawStyle, cp);
        } finally {
            this.textmeta$busy = false;
            if (moved) GlyphHooks.end(this.pose);
        }
        if (moved && s != 1f) this.x = x0 + (this.x - x0) * s;       // 拡大した分だけ送り幅を広げる
        cir.setReturnValue(ok);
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
