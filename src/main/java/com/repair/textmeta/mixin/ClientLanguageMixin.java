package com.repair.textmeta.mixin;

import com.repair.textmeta.client.GlyphHooks;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Component → 描画用文字列の変換口。ホットバーのアイテム名・ボスバー・タイトル・アクションバー・看板など、
 * 画面ごとの個別対応なしにすべての Component 描画へマークアップ/翻訳キー定義を適用する。
 * (MutableComponent は変換結果をキャッシュするため、実際の変換は1 Component につき基本1回。)
 */
@Mixin(ClientLanguage.class)
public abstract class ClientLanguageMixin {
    @ModifyVariable(method = "getVisualOrder(Lnet/minecraft/network/chat/FormattedText;)Lnet/minecraft/util/FormattedCharSequence;",
            at = @At("HEAD"), argsOnly = true)
    private FormattedText textmeta$visualOrder(FormattedText text) {
        return GlyphHooks.markup(text);
    }
}
