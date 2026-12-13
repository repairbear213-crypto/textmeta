package com.repair.textmeta.mixin;

import com.repair.textmeta.client.LayeredTextRenderer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 光るインクの看板の縁取り(drawInBatch8xOutline)。vanilla は1つの描画器を8回使い回して各文字の位置を外から指定するため、
 * 1文字描画フックでは演出の位相・拡大後の送り幅・縁取り色が崩れる。独自レイヤを含む場合だけ、共通レンダラで描き直す。
 * 独自レイヤを含まない文字列(ほぼすべて)は、検出だけして vanilla / Modern UI の描画に任せる。
 */
@Mixin(Font.class)
public abstract class FontOutlineMixin {
    @Inject(method = "drawInBatch8xOutline(Lnet/minecraft/util/FormattedCharSequence;FFIILorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void textmeta$drawOutline(FormattedCharSequence seq, float x, float y, int color, int outlineColor,
                                      Matrix4f pose, MultiBufferSource buf, int light, CallbackInfo ci) {
        if (LayeredTextRenderer.isBusy() || !LayeredTextRenderer.hasLayers(seq)) return;
        if (LayeredTextRenderer.drawOutline((Font) (Object) this, seq, x, y, color, outlineColor, pose, buf, light)) ci.cancel();
    }
}
