package com.repair.textmeta.client;

import com.repair.textmeta.config.ClientConfig;
import net.minecraft.resources.ResourceLocation;

/**
 * 「いま描いている文字は、どこに表示されるものか」。演出を表示場所ごとに切り替えるために使う(描画スレッド専用)。
 * HUD は Forge の RenderGuiOverlayEvent、画面は ScreenEvent.Render、ツールチップは GuiGraphics の Mixin で印を付ける。
 * どれにも当てはまらない文字(看板・ネームタグなどのワールド内の文字)は WORLD。
 * 例外などで終了処理が呼ばれなかった場合に備え、フレームの先頭ですべて初期化する。
 */
public final class TextContext {
    public static final int WORLD = 0, CHAT = 1, TOOLTIP = 2, BOSSBAR = 3, TITLE = 4, ACTIONBAR = 5, ITEM_NAME = 6,
            SCOREBOARD = 7, SCREEN = 8, JADE = 9, BOOK = 10, COUNT = 11;
    /** 設定ファイルのキー名(ClientConfig の [effectLocations])。 */
    public static final String[] NAMES = {"world", "chat", "tooltip", "bossBar", "title", "actionBar", "itemName", "scoreboard", "screen", "jade", "book"};

    private static int overlay = -1;
    private static int screenCtx = -1;      // 画面の描画中なら SCREEN か BOOK、そうでなければ -1
    private static int tooltipDepth;
    private static int jadeDepth;

    private TextContext() {}

    public static void reset() { overlay = -1; screenCtx = -1; tooltipDepth = 0; jadeDepth = 0; }

    static void setOverlay(int ctx) { overlay = ctx; }
    static void clearOverlay() { overlay = -1; }
    /** 画面の描画の開始(kind は SCREEN か BOOK)と終了(-1)。 */
    static void setScreen(int kind) { screenCtx = kind; }
    /** Jade のオーバーレイの描画の前後(Mixin から)。Jade は HUD でも画面でも、自前のタイミングで描くため。 */
    public static void enterJade() { jadeDepth++; }
    public static void exitJade() { if (jadeDepth > 0) jadeDepth--; }
    public static void enterTooltip() { tooltipDepth++; }
    public static void exitTooltip() { if (tooltipDepth > 0) tooltipDepth--; }

    public static int current() {
        if (tooltipDepth > 0) return TOOLTIP;
        if (jadeDepth > 0) return JADE;
        if (overlay >= 0) return overlay;
        return screenCtx >= 0 ? screenCtx : WORLD;
    }

    /** この場所で演出(アニメーション)を再生してよいか(設定の [effectLocations])。 */
    public static boolean effectsEnabled() { return ClientConfig.effectLocations[current()]; }

    /** Forge の HUD オーバーレイ ID → 表示場所。割り当てのない HUD は SCREEN(その他の GUI)扱い。 */
    static int ofOverlay(ResourceLocation id) {
        return switch (id.getPath()) {
            case "chat" -> CHAT;
            case "boss_overlay" -> BOSSBAR;
            case "title" -> TITLE;
            case "overlay_message" -> ACTIONBAR;
            case "selected_item_name" -> ITEM_NAME;
            case "scoreboard_sidebar" -> SCOREBOARD;
            default -> SCREEN;
        };
    }
}
