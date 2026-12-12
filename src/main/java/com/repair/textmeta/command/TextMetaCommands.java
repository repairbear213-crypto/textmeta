package com.repair.textmeta.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.repair.textmeta.TextMetaMod;
import com.repair.textmeta.api.TextMetaApi;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = TextMetaMod.MODID)
public final class TextMetaCommands {
    private TextMetaCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("textmeta")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("preview")
                        .then(Commands.argument("markup", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    Component c = TextMetaApi.parse(StringArgumentType.getString(ctx, "markup"));
                                    ctx.getSource().sendSuccess(() -> c, false);
                                    return 1;
                                })))
                .then(Commands.literal("say")
                        .then(Commands.argument("markup", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    Component c = TextMetaApi.parse(StringArgumentType.getString(ctx, "markup"));
                                    ctx.getSource().getServer().getPlayerList().broadcastSystemMessage(c, false);
                                    return 1;
                                }))));
    }
}
