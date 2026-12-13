package com.repair.textmeta.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** 描画ホットパスで ForgeConfigSpec を直接読まないよう、値は static フィールドへ焼き込む。 */
public final class ClientConfig {
    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.BooleanValue ANIMATIONS;
    private static final ForgeConfigSpec.BooleanValue MARKUP_CHAT;
    private static final ForgeConfigSpec.BooleanValue MARKUP_TOOLTIP;
    private static final ForgeConfigSpec.BooleanValue MARKUP_RENDER;
    private static final ForgeConfigSpec.BooleanValue RUBY_SPACER;
    private static final ForgeConfigSpec.BooleanValue SIGN_INPUT;
    private static final ForgeConfigSpec.DoubleValue RUBY_SCALE;

    public static volatile boolean animations = true;
    public static volatile boolean markupChat = true;
    public static volatile boolean markupTooltip = true;
    public static volatile boolean markupRender = true;
    public static volatile boolean tooltipRubySpacer = true;
    public static volatile boolean signInput = true;
    public static volatile float rubyScale = 0.7f;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        ANIMATIONS = b.comment("Enable animated text effects. Disable for accessibility/performance (size/ruby still apply).")
                .define("animations", true);
        RUBY_SCALE = b.comment("Default ruby (furigana) size relative to the base text. Per text: ruby_size=0.8")
                .defineInRange("rubyScale", 0.7D, 0.25D, 1.0D);
        b.push("markup");
        MARKUP_CHAT = b.comment("Parse {{text}key=value} markup in received chat messages.")
                .define("chat", true);
        MARKUP_TOOLTIP = b.comment("Parse markup in item tooltip lines.")
                .define("tooltip", true);
        MARKUP_RENDER = b.comment("Parse markup (and translation templates / key_styles.json) at render time: hotbar item name, boss bar, title, action bar, signs, etc.")
                .define("render", true);
        RUBY_SPACER = b.comment("Insert a blank line above tooltip lines that contain ruby so the ruby does not overlap the previous line.")
                .define("tooltipRubySpacer", true);
        SIGN_INPUT = b.comment("Sign editing: judge the 90px line limit by the visible text instead of the raw markup, so markup can be typed/pasted.")
                .define("signInput", true);
        b.pop();
        SPEC = b.build();
    }

    private ClientConfig() {}

    public static void bake() {
        animations = ANIMATIONS.get();
        rubyScale = RUBY_SCALE.get().floatValue();
        markupChat = MARKUP_CHAT.get();
        markupTooltip = MARKUP_TOOLTIP.get();
        markupRender = MARKUP_RENDER.get();
        tooltipRubySpacer = RUBY_SPACER.get();
        signInput = SIGN_INPUT.get();
    }
}
