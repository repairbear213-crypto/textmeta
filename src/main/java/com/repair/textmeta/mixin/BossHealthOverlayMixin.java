package com.repair.textmeta.mixin;

import com.repair.textmeta.client.BossBarNames;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** ボスバーの名前を描く直前に差し替える。他の mod の変更と共存できるよう、ローカル変数の値だけを変える。 */
@Mixin(BossHealthOverlay.class)
public abstract class BossHealthOverlayMixin {
    @ModifyVariable(method = "render", at = @At("STORE"), require = 0)
    private Component textmeta$bossName(Component name) { return BossBarNames.apply(name); }
}
