package com.repair.textmeta.client;

import com.repair.textmeta.TextMetaMod;
import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = TextMetaMod.MODID, value = Dist.CLIENT)
public final class ClientForgeEvents {
    private ClientForgeEvents() {}

    @SubscribeEvent
    public static void onClientCommands(RegisterClientCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("textmetademo").executes(ctx -> {
            Minecraft mc = Minecraft.getInstance();
            mc.tell(() -> mc.setScreen(new DemoScreen())); // チャット画面が閉じた後に開く
            return 1;
        }));
        e.getDispatcher().register(Commands.literal("textmetakeyinfo").executes(ctx -> KeyInfo.show())
                .then(Commands.literal("overlay").executes(ctx -> KeyInfo.toggleOverlay()))
                .then(Commands.literal("tree").executes(ctx -> KeyInfo.showTree())));
    }

    /** 受信チャット: 折り返し計算の前に解釈する(クライアント側のみ。バニラサーバーでも動く)。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onChat(ClientChatReceivedEvent e) {
        if (!ClientConfig.markupChat) return;
        Component m = e.getMessage();
        Component t = TextMetaApi.transform(m);
        if (t != m) e.setMessage(t);
    }

    /** 画面の描画中に描かれた link= の文字の位置を、クリック判定のために覚える(描画のたびに作り直す)。 */
    @SubscribeEvent
    public static void onScreenRenderPre(ScreenEvent.Render.Pre e) {
        LinkHits.begin();
        net.minecraft.client.gui.screens.Screen s = e.getScreen();
        boolean book = s instanceof net.minecraft.client.gui.screens.inventory.BookViewScreen
                || s instanceof net.minecraft.client.gui.screens.inventory.BookEditScreen;
        TextContext.setScreen(book ? TextContext.BOOK : TextContext.SCREEN);
        BookPreview.beforeRender(s);
    }

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post e) {
        LinkHits.end();
        BookPreview.afterRender(e.getScreen(), e.getGuiGraphics());
        TextContext.setScreen(-1);
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post e) { BookPreview.invalidate(); }

    /** 演出を表示場所ごとに切り替えるための印(HUD の各パーツ)。 */
    @SubscribeEvent
    public static void onOverlayPre(RenderGuiOverlayEvent.Pre e) { TextContext.setOverlay(TextContext.ofOverlay(e.getOverlay().id())); }

    @SubscribeEvent
    public static void onOverlayPost(RenderGuiOverlayEvent.Post e) { TextContext.clearOverlay(); }

    /** 例外などで終了処理が呼ばれなかった場合に備え、フレームの先頭で表示場所の印を初期化する。 */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase == TickEvent.Phase.START) {
            TextContext.reset();
            BookPreview.rawEditor = false;
        }
    }

    /**
     * 画面上の link= の文字を左クリックしたら、vanilla のチャットのリンクと同じ手順(確認画面つき。「チャットのリンク」の設定にも従う)で開く。
     * チャット欄の文字は HUD として描かれるので対象外で、vanilla がそのまま処理する(二重に開くことはない)。
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onScreenClick(ScreenEvent.MouseButtonPressed.Pre e) {
        if (e.getButton() != 0) return;
        Style s = LinkHits.find(e.getMouseX(), e.getMouseY());
        if (s != null && e.getScreen().handleComponentClicked(s)) e.setCanceled(true);
    }

    /** リソースパックで定義された追加行(tooltip_lines)を、アイテム名の次に挿入する。このあとの onTooltip で翻訳キー定義やマークアップが掛かる。 */
    @SubscribeEvent
    public static void onTooltipLines(ItemTooltipEvent e) {
        List<String> keys = TooltipLinesLoader.keysFor(e.getItemStack());
        if (keys == null) return;
        List<Component> tip = e.getToolTip();
        int at = Math.min(1, tip.size());
        for (String k : keys) tip.add(at++, Component.translatable(k));
    }

    /** タグが届いたら、タグを使う分類指定を判定し直す。 */
    @SubscribeEvent
    public static void onTagsUpdated(net.minecraftforge.event.TagsUpdatedEvent e) {
        com.repair.textmeta.api.CategoryStyles.invalidate();
        com.repair.textmeta.api.TextRules.invalidateKeys();
        TextMetaApi.invalidateKeyCache();
    }

    /** ボスバー名の差し替え用に、これから描くバーを覚える。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBossBar(net.minecraftforge.client.event.CustomizeGuiOverlayEvent.BossEventProgress e) {
        BossBarNames.begin(e.getBossEvent());
    }

    @SubscribeEvent
    public static void onLoggingOut(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) {
        com.repair.textmeta.api.TextMetaApi.clearBossBarStyles();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTooltipKeyInfo(ItemTooltipEvent e) { KeyInfo.appendTo(e.getItemStack(), e.getToolTip()); }

    /** ツールチップ: マークアップを解釈し、ルビ付きの行の前に空行を入れて前の行との重なりを防ぐ。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onTooltip(ItemTooltipEvent e) {
        List<Component> lines = e.getToolTip();
        boolean markup = ClientConfig.markupTooltip, spacer = ClientConfig.tooltipRubySpacer;
        if (!markup && !spacer) return;
        for (int i = 0; i < lines.size(); i++) {
            Component c = lines.get(i);
            if (markup) {
                Component t = TextMetaApi.transform(c);
                if (t != c) { lines.set(i, t); c = t; }
            }
            if (spacer && i > 0 && TextMetaApi.hasRuby(c) && !lines.get(i - 1).getString().isEmpty()) {
                lines.add(i, Component.empty());
                i++;
            }
        }
    }
}
