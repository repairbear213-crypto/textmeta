package com.repair.textmeta.mixin;

import com.repair.textmeta.client.SignInputHooks;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Predicate;

/**
 * 看板編集画面の TextFieldHelper に渡される「入力してよい文字列か」の判定だけを包む。
 * 画面の他の処理(描画・カーソル・保存)には触れない。(Modern UI は renderSignText のみに手を入れており競合しない。)
 */
@Mixin(AbstractSignEditScreen.class)
public abstract class SignEditScreenMixin {
    @ModifyArg(method = "init()V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/font/TextFieldHelper;<init>(Ljava/util/function/Supplier;Ljava/util/function/Consumer;Ljava/util/function/Supplier;Ljava/util/function/Consumer;Ljava/util/function/Predicate;)V"),
            index = 4)
    private Predicate<String> textmeta$signValidator(Predicate<String> original) {
        return SignInputHooks.wrap(original);
    }
}
