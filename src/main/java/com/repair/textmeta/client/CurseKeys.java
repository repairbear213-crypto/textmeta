package com.repair.textmeta.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;

/** 接続中のワールドの、呪いのエンチャントの翻訳キー。タグが届くたびに作り直す。 */
final class CurseKeys {
    @Nullable
    private static volatile Set<String> keys;

    private CurseKeys() {}

    static void invalidate() { keys = null; }

    static boolean contains(String key) {
        Set<String> k = keys;
        if (k == null) {
            ClientPacketListener connection = Minecraft.getInstance().getConnection();
            if (connection == null) return false;
            Set<String> found = new HashSet<>();
            connection.registryAccess().registry(Registries.ENCHANTMENT).ifPresent(registry ->
                    registry.holders().forEach(holder -> {
                        if (holder.is(EnchantmentTags.CURSE)) {
                            found.add(Util.makeDescriptionId("enchantment", holder.key().location()));
                        }
                    }));
            keys = k = found;
        }
        return k.contains(key);
    }
}
