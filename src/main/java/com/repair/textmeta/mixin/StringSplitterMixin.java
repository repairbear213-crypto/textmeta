package com.repair.textmeta.mixin;

import com.repair.textmeta.client.GlyphHooks;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 幅で切り詰める(実績画面のタイトルなど)・幅で折り返す(説明文など)処理は、文字を解釈(翻訳キー定義・マークアップ)する前の
 * Component に対して行われ、切り詰めた結果は単なる文字列になって演出が失われていた。
 * 切り詰め・折り返しの前に解釈を済ませることで、演出・ルビ・色がそのまま保たれる。解釈は二重に行われても結果は変わらない。
 */
@Mixin(StringSplitter.class)
public abstract class StringSplitterMixin {
    @ModifyVariable(method = "headByWidth(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;)Lnet/minecraft/network/chat/FormattedText;",
            at = @At("HEAD"), argsOnly = true)
    private FormattedText textmeta$head(FormattedText text) {
        return GlyphHooks.markup(text);
    }

    @ModifyVariable(method = "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;)Ljava/util/List;",
            at = @At("HEAD"), argsOnly = true)
    private FormattedText textmeta$lines(FormattedText text) {
        return GlyphHooks.markup(text);
    }
}
