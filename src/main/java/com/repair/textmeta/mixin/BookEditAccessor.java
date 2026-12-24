package com.repair.textmeta.mixin;

import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** 本の編集画面の、今のページを読むためのアクセサ(読み取りのみ)。 */
@Mixin(BookEditScreen.class)
public interface BookEditAccessor {
    @Accessor("pages") List<String> textmeta$pages();
    @Accessor("currentPage") int textmeta$currentPage();
    @Accessor("isSigning") boolean textmeta$isSigning();
}
