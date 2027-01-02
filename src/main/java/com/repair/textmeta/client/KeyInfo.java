package com.repair.textmeta.client;

import com.repair.textmeta.api.StyleRegistry;
import com.repair.textmeta.api.TextMetaApi;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** /textmetakeyinfo: 手に持ったアイテム(無ければ見ている対象)の翻訳キーと、当たっている定義を表示する。 */
final class KeyInfo {
    private static final int MAX_KEYS = 15, MAX_DEPTH = 8;

    private KeyInfo() {}

    private static boolean overlay;
    private static final int OVERLAY_KEYS = 8;

    private static final int MAX_TREE_LINES = 30;

    /** /textmetakeyinfo tree: 名前がどのコンポーネントで組み立てられているか(付け足しの有無)を表示する。 */
    static int showTree() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return 0;
        ItemStack stack = mc.player.getMainHandItem();
        Component name = null;
        if (!stack.isEmpty()) name = stack.getHoverName();
        else if (mc.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK) {
            name = mc.level.getBlockState(block.getBlockPos()).getBlock().getName();
        } else if (mc.hitResult instanceof EntityHitResult entity) name = entity.getEntity().getDisplayName();
        if (name == null) {
            send(mc, Component.translatable("textmeta.keyinfo.none"));
            return 0;
        }
        List<String> out = new ArrayList<>();
        tree(name, "", 0, out);
        // そのまま表示すると解釈されるので、{{ と § は置き換える
        for (String line : out) send(mc, Component.literal(line.replace("{{", "{ {").replace("</", "< /").replace('\u00a7', '&')).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static void tree(Component c, String role, int depth, List<String> out) {
        if (depth > MAX_DEPTH || out.size() >= MAX_TREE_LINES) return;
        String body;
        if (c.getContents() instanceof TranslatableContents tc) body = "translate " + tc.getKey();
        else if (c.getContents() instanceof PlainTextContents.LiteralContents lit) body = "text \"" + lit.text() + "\"";
        else if (c.getContents() == net.minecraft.network.chat.contents.PlainTextContents.EMPTY) body = "empty";
        else body = c.getContents().toString();
        if (c.getStyle().getColor() != null) body += " color=" + c.getStyle().getColor().serialize();
        out.add("  ".repeat(depth) + role + body);
        if (c.getContents() instanceof TranslatableContents tc) {
            for (Object a : tc.getArgs()) {
                if (a instanceof Component ac) tree(ac, "arg: ", depth + 1, out);
                else if (out.size() < MAX_TREE_LINES) out.add("  ".repeat(depth + 1) + "arg: " + a);
            }
        }
        for (Component sib : c.getSiblings()) tree(sib, "+ added: ", depth + 1, out);
    }

    static int toggleOverlay() {
        overlay = !overlay;
        Minecraft mc = Minecraft.getInstance();
        send(mc, Component.translatable(overlay ? "textmeta.keyinfo.overlay.on" : "textmeta.keyinfo.overlay.off"));
        return 1;
    }

    /** オンの間、アイテムのツールチップの末尾にキーと当たっている定義を足す。 */
    static void appendTo(ItemStack stack, List<Component> lines) {
        if (!overlay || stack.isEmpty()) return;
        Set<String> keys = new LinkedHashSet<>();
        keys.add(stack.getDescriptionId());
        for (Component line : lines) collect(line, keys, 0);
        keys.stream().limit(OVERLAY_KEYS).forEach(key -> {
            String def = TextMetaApi.matchedDefinition(key);
            lines.add(Component.literal(key + (def == null ? " -" : " <- " + def)).withStyle(ChatFormatting.DARK_GRAY));
        });
    }

    static int show() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return 0;
        Set<String> keys = new LinkedHashSet<>();
        ItemStack stack = mc.player.getMainHandItem();
        if (!stack.isEmpty()) {
            keys.add(stack.getDescriptionId());
            for (Component line : stack.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.Default.NORMAL)) collect(line, keys, 0);
        } else if (mc.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK) {
            collect(mc.level.getBlockState(block.getBlockPos()).getBlock().getName(), keys, 0);
        } else if (mc.hitResult instanceof EntityHitResult entity) {
            collect(entity.getEntity().getName(), keys, 0);
            collect(entity.getEntity().getType().getDescription(), keys, 0);
        }
        if (keys.isEmpty()) {
            send(mc, Component.translatable("textmeta.keyinfo.none"));
            return 0;
        }
        keys.stream().limit(MAX_KEYS).forEach(key -> {
            MutableComponent line = Component.literal(key).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, key)));
            String def = TextMetaApi.matchedDefinition(key);
            if (def == null) {
                line.append(Component.literal(" -").withStyle(ChatFormatting.GRAY));
            } else {
                String body = StyleRegistry.keyBodies().getOrDefault(def, "");
                line.append(Component.literal(" <- " + def + " : " + body).withStyle(ChatFormatting.GRAY));
            }
            send(mc, line);
        });
        return 1;
    }

    private static void collect(Component c, Set<String> keys, int depth) {
        if (depth > MAX_DEPTH) return;
        if (c.getContents() instanceof TranslatableContents tc) {
            keys.add(tc.getKey());
            for (Object a : tc.getArgs()) if (a instanceof Component ac) collect(ac, keys, depth + 1);
        }
        for (Component sib : c.getSiblings()) collect(sib, keys, depth + 1);
    }

    private static void send(Minecraft mc, Component c) {
        if (mc.player != null) mc.player.displayClientMessage(c, false);
    }
}
