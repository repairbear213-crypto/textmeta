package com.repair.textmeta;

import com.repair.textmeta.config.ClientConfig;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

@Mod(TextMetaMod.MODID)
public final class TextMetaMod {
    public static final String MODID = "textmeta";

    public TextMetaMod() {
        ModLoadingContext ctx = ModLoadingContext.get();
        // サーバーのみ/クライアントのみの導入でも接続可能にする
        ctx.registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> IExtensionPoint.DisplayTest.IGNORESERVERONLY, (remote, isServer) -> true));
        ctx.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
    }
}
