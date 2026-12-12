package com.repair.textmeta.client;

import com.repair.textmeta.TextMetaMod;
import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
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
    }

    /** 受信チャット: 折り返し計算の前に解釈する(クライアント側のみ。バニラサーバーでも動く)。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onChat(ClientChatReceivedEvent e) {
        if (!ClientConfig.markupChat) return;
        Component m = e.getMessage();
        Component t = TextMetaApi.transform(m);
        if (t != m) e.setMessage(t);
    }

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
