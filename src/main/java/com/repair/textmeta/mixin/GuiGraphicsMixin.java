package com.repair.textmeta.mixin;

import com.repair.textmeta.client.TextContext;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ツールチップの描画の前後に印を付け、演出を表示場所(ツールチップ)ごとに切り替えられるようにする。
 * 対象のメソッドが見つからない環境でも、Mixin の設定(defaultRequire=0)により起動はそのまま続き、ツールチップは「画面」扱いになるだけ。
 */
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsMixin {
    @Inject(method = "renderTooltipInternal", at = @At("HEAD"))
    private void textmeta$tooltipStart(CallbackInfo ci) {
        TextContext.enterTooltip();
    }

    @Inject(method = "renderTooltipInternal", at = @At("RETURN"))
    private void textmeta$tooltipEnd(CallbackInfo ci) {
        TextContext.exitTooltip();
    }
}
