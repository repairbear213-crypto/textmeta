package com.repair.textmeta.client;

import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.api.TextMetaParser;
import com.repair.textmeta.config.ClientConfig;
import com.repair.textmeta.mixin.BookEditAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.util.FormattedCharSequence;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 本の編集画面の横に、今のページの装飾プレビューを出す(描画のみ。入力には触れない)。
 * プレビューを出すページでは、編集欄を記述のまま表示してカーソル位置がずれないようにする。
 */
public final class BookPreview {
    private static final int WIDTH = 122, MAX_LINES = 14;
    /** 編集欄の描画中で、マークアップを解釈しないか(描画スレッド専用)。 */
    static boolean rawEditor;
    private static String lastPage;
    private static List<FormattedCharSequence> lines = List.of();

    private BookPreview() {}

    @Nullable
    private static String page(Screen screen) {
        if (!ClientConfig.bookPreview || !(screen instanceof BookEditScreen)) return null;
        if (!(screen instanceof BookEditAccessor book) || book.textmeta$isSigning()) return null;
        List<String> pages = book.textmeta$pages();
        int i = book.textmeta$currentPage();
        if (i < 0 || i >= pages.size()) return null;
        String p = pages.get(i);
        return TextMetaParser.hasMarkup(p) ? p : null;
    }

    static void beforeRender(Screen screen) { rawEditor = page(screen) != null; }

    static void afterRender(Screen screen, GuiGraphics graphics) {
        rawEditor = false;
        String page = page(screen);
        if (page == null) return;
        int x = (screen.width - 192) / 2 + 170;                 // 本の紙の右端のすぐ外側
        float scale = Math.min(1f, (screen.width - x - 4) / (float) WIDTH);
        if (scale < 0.5f) return;
        Font font = Minecraft.getInstance().font;
        if (!page.equals(lastPage)) {
            lines = font.split(TextMetaApi.parse(page), WIDTH - 8);
            lastPage = page;
        }
        int count = Math.min(lines.size(), MAX_LINES);
        graphics.pose().pushPose();
        graphics.pose().translate(x, 16f, 0f);
        graphics.pose().scale(scale, scale, 1f);
        graphics.fill(0, 0, WIDTH, count * font.lineHeight + 14, 0xFFFDF8E8);
        for (int i = 0; i < count; i++) {
            graphics.drawString(font, lines.get(i), 4, 9 + i * font.lineHeight, 0x000000, false);
        }
        graphics.pose().popPose();
    }

    /** 画面を開き直したときは作り直す(リソースの再読み込み後に古い内容を残さない)。 */
    static void invalidate() { lastPage = null; lines = List.of(); }
}
