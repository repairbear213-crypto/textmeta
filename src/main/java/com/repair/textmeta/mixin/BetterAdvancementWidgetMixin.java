package com.repair.textmeta.mixin;

import com.repair.textmeta.api.TextMetaApi;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Better Advancements はタイトルをただの文字列にしてから描くため、演出が失われる。
 * タイトルの描画だけを、vanilla の実績画面と同じ「幅で切り詰めた装飾つきの文字」に置き換える。
 * 進捗の数字などほかの文字はそのまま。Better Advancements が無ければ何もしない(@Pseudo)。
 */
@Pseudo
@Mixin(targets = "betteradvancements.common.gui.BetterAdvancementWidget", remap = false)
public abstract class BetterAdvancementWidgetMixin {
    @Shadow(remap = false) @Final private DisplayInfo displayInfo;
    @Shadow(remap = false) @Final private String title;

    @Unique private FormattedCharSequence textmeta$title;
    @Unique private Language textmeta$language;
    @Unique private int textmeta$generation;

    @Redirect(method = "drawHover", remap = false, require = 0,
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)I"))
    private int textmeta$drawTitle(GuiGraphics graphics, Font font, String text, int x, int y, int color) {
        if (text != this.title) return graphics.drawString(font, text, x, y, color);
        Language language = Language.getInstance();
        int generation = TextMetaApi.styleGeneration();
        if (textmeta$title == null || textmeta$language != language || textmeta$generation != generation) {
            textmeta$title = language.getVisualOrder(font.substrByWidth(displayInfo.getTitle(), 163));
            textmeta$language = language;
            textmeta$generation = generation;
        }
        return graphics.drawString(font, textmeta$title, x, y, color);
    }
}
