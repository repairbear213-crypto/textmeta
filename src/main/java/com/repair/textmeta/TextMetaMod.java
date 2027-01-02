package com.repair.textmeta;

import com.repair.textmeta.config.ClientConfig;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(TextMetaMod.MODID)
public final class TextMetaMod {
    public static final String MODID = "textmeta";

    public TextMetaMod(ModContainer container) {
        // 独自の通信は無いので、client_side だけ / server_side だけの導入でも接続できる
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
    }
}
