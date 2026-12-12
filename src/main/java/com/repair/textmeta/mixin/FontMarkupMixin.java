package com.repair.textmeta.mixin;

import com.repair.textmeta.client.GlyphHooks;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 幅計算(ホットバー名・ボスバー・タイトル・アクションバーの中央寄せ)と折り返し(看板)で、
 * 生のマークアップ文字列ではなく解釈後の Component を使わせる。マークアップが無ければ何も変えない。
 */
@Mixin(Font.class)
public abstract class FontMarkupMixin {
    @ModifyVariable(method = "split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;",
            at = @At("HEAD"), argsOnly = true)
    private FormattedText textmeta$split(FormattedText text) {
        return GlyphHooks.markup(text);
    }

    @ModifyVariable(method = "width(Lnet/minecraft/network/chat/FormattedText;)I",
            at = @At("HEAD"), argsOnly = true)
    private FormattedText textmeta$width(FormattedText text) {
        return GlyphHooks.markup(text);
    }
}
