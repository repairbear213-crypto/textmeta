package com.repair.textmeta.mixin;

import com.repair.textmeta.client.TextContext;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Jade(HUD は RenderGuiEvent.Post、画面は ScreenEvent.Render.Post の中)のオーバーレイの描画の前後に印を付け、
 * 演出を表示場所「jade」ごとに切り替えられるようにする。Jade が導入されていなければ何もしない(@Pseudo)。
 * 文字そのものの描画は Jade が GuiGraphics.drawString で行うので、演出・ルビ・縁取りなどは Jade の中でもそのまま働く。
 */
@Pseudo
@Mixin(targets = "snownee.jade.util.ClientProxy", remap = false)
public abstract class JadeContextMixin {
    @Inject(method = "onRenderTick(Lnet/minecraft/client/gui/GuiGraphics;F)V", at = @At("HEAD"), remap = false, require = 0)
    private static void textmeta$jadeStart(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
        TextContext.enterJade();
    }

    @Inject(method = "onRenderTick(Lnet/minecraft/client/gui/GuiGraphics;F)V", at = @At("RETURN"), remap = false, require = 0)
    private static void textmeta$jadeEnd(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
        TextContext.exitJade();
    }
}
