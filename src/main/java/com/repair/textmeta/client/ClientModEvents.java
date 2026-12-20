package com.repair.textmeta.client;

import com.repair.textmeta.TextMetaMod;
import com.repair.textmeta.config.ClientConfig;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

@Mod.EventBusSubscriber(modid = TextMetaMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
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
        e.registerReloadListener(new ResourceStyleLoader());
        e.registerReloadListener(new TooltipLinesLoader());
        e.registerReloadListener(new TextRulesLoader());
    }
}
