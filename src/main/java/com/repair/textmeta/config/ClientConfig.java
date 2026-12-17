package com.repair.textmeta.config;

import com.repair.textmeta.client.TextContext;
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
    private static final ForgeConfigSpec.DoubleValue EFFECT_INTENSITY;
    private static final ForgeConfigSpec.BooleanValue[] LOCATIONS = new ForgeConfigSpec.BooleanValue[TextContext.COUNT];

    public static volatile boolean animations = true;
    public static volatile boolean markupChat = true;
    public static volatile boolean markupTooltip = true;
    public static volatile boolean markupRender = true;
    public static volatile boolean tooltipRubySpacer = true;
    public static volatile boolean signInput = true;
    public static volatile float rubyScale = 0.7f;
    /** 演出の動きの強さ(0〜1)。1 で指定どおり、小さいほど控えめ。 */
    public static volatile float effectIntensity = 1f;
    /** 表示場所(TextContext の定数)ごとに演出を再生するか。 */
    public static final boolean[] effectLocations = new boolean[TextContext.COUNT];

    static {
        java.util.Arrays.fill(effectLocations, true);      // 設定を読み込むまでの既定値
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        ANIMATIONS = b.comment("Enable animated text effects. Disable for accessibility/performance (size/ruby still apply).")
                .define("animations", true);
        RUBY_SCALE = b.comment("Default ruby (furigana) size relative to the base text. Per text: ruby_size=0.8")
                .defineInRange("rubyScale", 0.7D, 0.25D, 1.0D);
        EFFECT_INTENSITY = b.comment("How strongly effects move: 1.0 = as written, 0.5 = subtle, 0 = no movement (colours and text changes still play).",
                        "Scales position, rotation, size, flip, fade and shatter. Use 'animations = false' to turn every effect off.")
                .defineInRange("effectIntensity", 1.0D, 0.0D, 1.0D);
        b.comment("Where effects are played. Turn a place off to show its text without animation (colours, size and ruby still apply).",
                "world = signs and name tags, screen = other menus and HUD parts, itemName = the name above the hotbar")
                .push("effectLocations");
        for (int i = 0; i < TextContext.COUNT; i++) {
            LOCATIONS[i] = b.define(TextContext.NAMES[i], true);
        }
        b.pop();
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
        effectIntensity = EFFECT_INTENSITY.get().floatValue();
        for (int i = 0; i < TextContext.COUNT; i++) effectLocations[i] = LOCATIONS[i].get();
    }
}
