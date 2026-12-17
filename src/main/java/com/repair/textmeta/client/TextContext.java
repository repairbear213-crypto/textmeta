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
            SCOREBOARD = 7, SCREEN = 8, COUNT = 9;
    /** 設定ファイルのキー名(ClientConfig の [effectLocations])。 */
    public static final String[] NAMES = {"world", "chat", "tooltip", "bossBar", "title", "actionBar", "itemName", "scoreboard", "screen"};

    private static int overlay = -1;
    private static boolean screen;
    private static int tooltipDepth;

    private TextContext() {}

    public static void reset() { overlay = -1; screen = false; tooltipDepth = 0; }

    static void setOverlay(int ctx) { overlay = ctx; }
    static void clearOverlay() { overlay = -1; }
    static void setScreen(boolean on) { screen = on; }
    public static void enterTooltip() { tooltipDepth++; }
    public static void exitTooltip() { if (tooltipDepth > 0) tooltipDepth--; }

    public static int current() {
        if (tooltipDepth > 0) return TOOLTIP;
        if (overlay >= 0) return overlay;
        return screen ? SCREEN : WORLD;
    }

    /** この場所で演出(アニメーション)を再生してよいか(設定の [effectLocations])。 */
    public static boolean effectsEnabled() { return ClientConfig.effectLocations[current()]; }

    /** Forge の HUD オーバーレイ ID → 表示場所。割り当てのない HUD は SCREEN(その他の GUI)扱い。 */
    static int ofOverlay(ResourceLocation id) {
        return switch (id.getPath()) {
            case "chat_panel" -> CHAT;
            case "boss_event_progress" -> BOSSBAR;
            case "title_text" -> TITLE;
            case "record_overlay" -> ACTIONBAR;
            case "item_name" -> ITEM_NAME;
            case "scoreboard" -> SCOREBOARD;
            default -> SCREEN;
        };
    }
}
