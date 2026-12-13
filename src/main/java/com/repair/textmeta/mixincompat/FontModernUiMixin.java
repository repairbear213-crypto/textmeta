package com.repair.textmeta.mixincompat;

import com.repair.textmeta.compat.ModernUiCompat;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Modern UI の文字エンジンは Font の描画メソッドを丸ごと置き換えるため、1文字描画のフックが働かない。
 * そこで、独自レイヤ(ルビ/演出/サイズ)を含む文字列だけをここで受け取り、TextMeta 側で配置して描画する。
 * それ以外の文字列は何もせず(HEADで即return)、Modern UI の描画にそのまま任せる。
 * この Mixin は Modern UI が導入されている場合にのみ適用される(CompatMixinPlugin)。
 *
 * 対象: 通常描画(FormattedCharSequence / Component、背景色付きを含む) と 光るインクの縁取り描画(8x outline)。
 */
@Mixin(Font.class)
public abstract class FontModernUiMixin {
    @Inject(method = "drawInBatch(Lnet/minecraft/util/FormattedCharSequence;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I",
            at = @At("HEAD"), cancellable = true)
    private void textmeta$drawSequence(FormattedCharSequence seq, float x, float y, int color, boolean shadow,
                                       Matrix4f pose, MultiBufferSource buf, Font.DisplayMode mode,
                                       int bg, int light, CallbackInfoReturnable<Integer> cir) {
        if (!ModernUiCompat.shouldHandle(seq)) return;
        Integer w = ModernUiCompat.draw((Font) (Object) this, seq, x, y, color, shadow, pose, buf, mode, bg, light);
        if (w != null) cir.setReturnValue(w);
    }

    @Inject(method = "drawInBatch(Lnet/minecraft/network/chat/Component;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I",
            at = @At("HEAD"), cancellable = true)
    private void textmeta$drawComponent(Component text, float x, float y, int color, boolean shadow,
                                        Matrix4f pose, MultiBufferSource buf, Font.DisplayMode mode,
                                        int bg, int light, CallbackInfoReturnable<Integer> cir) {
        FormattedCharSequence seq = ModernUiCompat.resolve(text);
        if (seq == null) return;
        Integer w = ModernUiCompat.draw((Font) (Object) this, seq, x, y, color, shadow, pose, buf, mode, bg, light);
        if (w != null) cir.setReturnValue(w);
    }

    @Inject(method = "drawInBatch8xOutline(Lnet/minecraft/util/FormattedCharSequence;FFIILorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void textmeta$drawOutline(FormattedCharSequence seq, float x, float y, int color, int outlineColor,
                                      Matrix4f pose, MultiBufferSource buf, int light, CallbackInfo ci) {
        if (!ModernUiCompat.shouldHandle(seq)) return;
        if (ModernUiCompat.drawOutline((Font) (Object) this, seq, x, y, color, outlineColor, pose, buf, light)) ci.cancel();
    }
}
