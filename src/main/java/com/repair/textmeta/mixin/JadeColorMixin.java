package com.repair.textmeta.mixin;

import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.config.ClientConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Jade は名前を表示する前に stripColor で文字を組み直すため、翻訳キーが失われて定義が当たらなくなる。
 * 組み直しの前に演出を適用する。演出の対象でない名前は Jade の処理のまま。Jade が無ければ何もしない(@Pseudo)。
 */
@Pseudo
@Mixin(targets = "snownee.jade.overlay.DisplayHelper", remap = false)
public abstract class JadeColorMixin {
    @Inject(method = "stripColor(Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/MutableComponent;",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void textmeta$keepStyles(Component component, CallbackInfoReturnable<MutableComponent> cir) {
        if (!ClientConfig.markupRender) return;
        MutableComponent styled = TextMetaApi.recolorless(component);
        if (styled != null) cir.setReturnValue(styled);
    }
}
