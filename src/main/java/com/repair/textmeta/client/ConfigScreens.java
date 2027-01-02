package com.repair.textmeta.client;

import com.repair.textmeta.TextMetaMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** mod 一覧の「設定」ボタンから、NeoForge 標準の設定画面を開けるようにする。 */
@Mod(value = TextMetaMod.MODID, dist = Dist.CLIENT)
public final class ConfigScreens {
    public ConfigScreens(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
