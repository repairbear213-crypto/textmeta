package com.repair.textmeta.client;

import com.repair.textmeta.TextMetaMod;
import com.repair.textmeta.config.ClientConfig;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;

@EventBusSubscriber(modid = TextMetaMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientModEvents {
    private ClientModEvents() {}

    @SubscribeEvent
    public static void onConfigLoad(ModConfigEvent.Loading e) {
        if (TextMetaMod.MODID.equals(e.getConfig().getModId())) ClientConfig.bake();
    }

    @SubscribeEvent
    public static void onConfigReload(ModConfigEvent.Reloading e) {
        if (TextMetaMod.MODID.equals(e.getConfig().getModId())) ClientConfig.bake();
    }

    @SubscribeEvent
    public static void onReloadListeners(RegisterClientReloadListenersEvent e) {
        com.repair.textmeta.api.CategoryStyles.curse = CurseKeys::contains;
        e.registerReloadListener(new ResourceStyleLoader());
        e.registerReloadListener(new TooltipLinesLoader());
        e.registerReloadListener(new TextRulesLoader());
    }
}
