package com.repair.textmeta.mixin;

import com.repair.textmeta.api.AdvancementTypes;
import net.minecraft.advancements.DisplayInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 実績の表示情報が作られるたびに、タイトル・説明の翻訳キーと実績の種類(通常 / 目標 / 挑戦)を覚える。
 * key_styles の "@advancement:task" などの、種類ごとの一括指定に使う。サーバーから届いた実績も、この生成を通る。
 */
@Mixin(DisplayInfo.class)
public abstract class DisplayInfoMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void textmeta$register(CallbackInfo ci) {
        DisplayInfo self = (DisplayInfo) (Object) this;
        AdvancementTypes.register(self.getTitle(), self.getDescription(), self.getType().getSerializedName());
    }
}
