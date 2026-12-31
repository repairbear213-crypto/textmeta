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
    private static final ForgeConfigSpec.BooleanValue KEEP_ICONS_PLAIN;
    private static final ForgeConfigSpec.BooleanValue BOOK_PREVIEW;
    private static final ForgeConfigSpec.BooleanValue LIGHTWEIGHT;
    private static final ForgeConfigSpec.BooleanValue DEBUG_LOG;
    private static final ForgeConfigSpec.DoubleValue RUBY_SCALE;
    private static final ForgeConfigSpec.DoubleValue EFFECT_INTENSITY;
    private static final ForgeConfigSpec.BooleanValue[] LOCATIONS = new ForgeConfigSpec.BooleanValue[TextContext.COUNT];
    private static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> DISABLED_GROUPS;

    public static volatile boolean animations = true;
    public static volatile boolean markupChat = true;
    public static volatile boolean markupTooltip = true;
    public static volatile boolean markupRender = true;
    public static volatile boolean tooltipRubySpacer = true;
    public static volatile boolean signInput = true;
    /** 私用領域の文字(リソースパックのアイコンなど)を、色・縁取り・文字の差し替えの対象から外すか。 */
    public static volatile boolean keepIconsPlain = true;
    public static volatile float rubyScale = 0.7f;
    public static volatile boolean bookPreview = true;
    public static volatile boolean lightweight = false;
    public static volatile boolean debugLog = false;
    /** 演出の動きの強さ(0〜1)。1 で指定どおり、小さいほど控えめ。 */
    public static volatile float effectIntensity = 1f;
    /** 表示場所(TextContext の定数)ごとに演出を再生するか。 */
    public static final boolean[] effectLocations = new boolean[TextContext.COUNT];
    /** オフにするグループ名(定義ファイルの "_group")。反映には F3+T(リソースの再読み込み)か、設定画面での切り替えが必要。 */
    public static volatile java.util.Set<String> disabledGroups = java.util.Set.of();

    static {
        java.util.Arrays.fill(effectLocations, true);      // 設定を読み込むまでの既定値
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        ANIMATIONS = b.comment("Enable animated text effects. Disable for accessibility/performance (size/ruby still apply).")
                .translation("textmeta.config.animations")
                .define("animations", true);
        RUBY_SCALE = b.comment("Default ruby (furigana) size relative to the base text. Per text: ruby_size=0.8")
                .translation("textmeta.config.rubyScale")
                .defineInRange("rubyScale", 0.7D, 0.25D, 1.0D);
        EFFECT_INTENSITY = b.comment("How strongly effects move: 1.0 = as written, 0.5 = subtle, 0 = no movement (colours and text changes still play).",
                        "Scales position, rotation, size, flip, fade and shatter. Use 'animations = false' to turn every effect off.")
                .translation("textmeta.config.effectIntensity")
                .defineInRange("effectIntensity", 1.0D, 0.0D, 1.0D);
        b.comment("Where effects are played. Turn a place off to show its text without animation (colours, size and ruby still apply).",
                "world = signs and name tags, screen = other menus and HUD parts, itemName = the name above the hotbar")
                .translation("textmeta.config.effectLocations").push("effectLocations");
        for (int i = 0; i < TextContext.COUNT; i++) {
            LOCATIONS[i] = b.translation("textmeta.config.effectLocations." + TextContext.NAMES[i])
                    .define(TextContext.NAMES[i], true);
        }
        b.pop();
        DISABLED_GROUPS = b.comment("Definition files that declare \"_group\": \"name\" can be switched off by listing the name here, e.g. [\"my_addon\"].",
                        "Applied on the next resource reload (F3+T) or from the settings tab of /textmetademo.")
                .translation("textmeta.config.disabledGroups")
                .defineListAllowEmpty("disabledGroups", java.util.List.of(), o -> o instanceof String);
        KEEP_ICONS_PLAIN = b.comment("Keep icon glyphs (private use characters, such as the hunger icons of icon resource packs) free of colour, outline and character-swap effects.",
                        "Movement, size and fade still apply to them.")
                .translation("textmeta.config.keepIconsPlain")
                .define("keepIconsPlain", true);
        BOOK_PREVIEW = b.comment("Show a styled preview next to the book while editing a page that contains markup.")
                .translation("textmeta.config.bookPreview")
                .define("bookPreview", true);
        LIGHTWEIGHT = b.comment("Draw outlines and ink bleed with fewer passes (4 directions). Corners look slightly cut and thin text may show gaps.")
                .translation("textmeta.config.lightweight").define("lightweight", false);
        DEBUG_LOG = b.comment("Write extra information to the log: loaded files, which style a key uses, unknown keys.")
                .translation("textmeta.config.debugLog").define("debugLog", false);
        b.translation("textmeta.config.markup").push("markup");
        MARKUP_CHAT = b.comment("Parse {{text}key=value} markup in received chat messages.")
                .translation("textmeta.config.chat")
                .define("chat", true);
        MARKUP_TOOLTIP = b.comment("Parse markup in item tooltip lines.")
                .translation("textmeta.config.tooltip")
                .define("tooltip", true);
        MARKUP_RENDER = b.comment("Parse markup (and translation templates / key_styles.json) at render time: hotbar item name, boss bar, title, action bar, signs, etc.")
                .translation("textmeta.config.render")
                .define("render", true);
        RUBY_SPACER = b.comment("Insert a blank line above tooltip lines that contain ruby so the ruby does not overlap the previous line.")
                .translation("textmeta.config.tooltipRubySpacer")
                .define("tooltipRubySpacer", true);
        SIGN_INPUT = b.comment("Sign editing: judge the 90px line limit by the visible text instead of the raw markup, so markup can be typed/pasted.")
                .translation("textmeta.config.signInput")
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
        keepIconsPlain = KEEP_ICONS_PLAIN.get();
        bookPreview = BOOK_PREVIEW.get();
        lightweight = LIGHTWEIGHT.get();
        debugLog = DEBUG_LOG.get();
        com.repair.textmeta.api.TextMetaApi.debugLog = debugLog;
        effectIntensity = EFFECT_INTENSITY.get().floatValue();
        for (int i = 0; i < TextContext.COUNT; i++) effectLocations[i] = LOCATIONS[i].get();
        disabledGroups = java.util.Set.copyOf(DISABLED_GROUPS.get());
    }

    // ---- 設定画面(/textmetademo の Settings タブ)からの変更。値を設定して保存し、焼き込みを更新する
    public static void setAnimations(boolean v) { ANIMATIONS.set(v); saveAndBake(); }
    public static void setBookPreview(boolean v) { BOOK_PREVIEW.set(v); saveAndBake(); }
    public static void setKeepIconsPlain(boolean v) { KEEP_ICONS_PLAIN.set(v); saveAndBake(); }
    public static void setEffectIntensity(double v) { EFFECT_INTENSITY.set(Math.max(0.0, Math.min(1.0, v))); saveAndBake(); }
    public static void setEffectLocation(int i, boolean v) { if (i >= 0 && i < TextContext.COUNT) { LOCATIONS[i].set(v); saveAndBake(); } }
    public static void setGroupDisabled(String group, boolean disabled) {
        java.util.List<String> list = new java.util.ArrayList<>(DISABLED_GROUPS.get());
        list.remove(group);
        if (disabled) list.add(group);
        DISABLED_GROUPS.set(list);
        saveAndBake();
    }

    private static void saveAndBake() {
        try { SPEC.save(); } catch (RuntimeException ignored) { /* 保存に失敗しても、このセッションの設定としては反映する */ }
        bake();
    }
}
