package com.repair.textmeta.client;

import com.repair.textmeta.api.StyleRegistry;
import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.api.TextMetaCodec;
import com.repair.textmeta.api.effect.EffectInfo;
import com.repair.textmeta.api.effect.TextEffects;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * /textmetademo
 *  - Editor : 任意のマークアップを入力してリアルタイムに確認
 *  - Effects: 使用できる演出キー(fx=)の一覧とプレビュー。他Modが TextEffects.register で追加した演出も自動で載る
 *  - Styles : リソースパックで定義された metadata_key / 翻訳キー定義の一覧とプレビュー
 */
public final class DemoScreen extends Screen {
    private enum Tab { EDITOR, EFFECTS, STYLES }

    private record Entry(String title, String line2, String line3, Component preview, boolean header) {
        int height() { return header ? 18 : 38; }
    }

    private static final String COMBO = "{{{{{{ダイア}fx=wave}{{モンド}fx=\"spin(turns=2) tilt(dir=right,deg=25)\",cooldown=1~2}}color=aqua}{{の}size=0.5}{{剣}fx=\"rainbow+wave\"}}ruby=最も使い慣れた剣}";
    private static final String SEQ = "{{あいうえお}fx=\"fade(from=none,to=blue,time=1) bob(time=1,speed=2,amp=2) spin(turns=2) tilt(dir=right,deg=25) fade(from=blue,to=none,time=1)\",cooldown=2~4,stagger=0.08}";

    private static final String[][] PRESETS = {
            {"Combo", COMBO},
            {"Ruby", "これは{{漢字}ruby=かんじ,color=gold}と{{ルビ}ruby=\"Ru,by\",size=1.5,color=#55FFFF}です"},
            {"LongRuby", "前{{東京}ruby=とうきょうスカイツリー,ruby_size=0.8,color=aqua}後ろ"},
            {"Wave", "{{Wavy text!}fx=wave,speed=1.5,amp=2,color=red,italic}"},
            {"Rainbow", "{{Pastel rainbow text}fx=rainbow,bold}"},
            {"Spin", "{{SPIN}fx=\"spin(turns=2,speed=1)\",cooldown=2~4,stagger=0.1}"},
            {"Tilt", "{{TILT TEXT}fx=\"tilt(dir=right,deg=30,in=0.4,back=fast)\",cooldown=1}"},
            {"Sequence", SEQ},
    };

    private static Tab lastTab = Tab.EDITOR;
    private static String lastText = COMBO;

    private final Tab tab;
    private EditBox input;
    private Component preview = Component.empty();
    private final List<Component> samples = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private float scroll;

    public DemoScreen() { this(lastTab); }

    private DemoScreen(Tab tab) {
        super(Component.literal("TextMeta Demo"));
        this.tab = tab;
        lastTab = tab;
    }

    // ------------------------------------------------------------ 構築
    @Override
    protected void init() {
        int x = 20;
        for (Tab t : Tab.values()) {
            String label = switch (t) { case EDITOR -> "Editor"; case EFFECTS -> "Effects"; case STYLES -> "Styles"; };
            Button b = Button.builder(Component.literal(label), btn -> minecraft.setScreen(new DemoScreen(t)))
                    .bounds(x, 6, 80, 20).build();
            b.active = t != tab;
            addRenderableWidget(b);
            x += 84;
        }
        switch (tab) {
            case EDITOR -> initEditor();
            case EFFECTS -> buildEffects();
            case STYLES -> buildStyles();
        }
    }

    private void initEditor() {
        input = new EditBox(font, 20, 36, width - 40, 20, Component.literal("markup"));
        input.setMaxLength(1000);
        input.setValue(lastText);
        input.setResponder(this::update);
        addRenderableWidget(input);
        setInitialFocus(input);

        int x = 20, y = 62;
        for (String[] p : PRESETS) {
            int w = font.width(p[0]) + 12;
            if (x + w > width - 20) { x = 20; y += 22; }
            addRenderableWidget(Button.builder(Component.literal(p[0]), b -> input.setValue(p[1]))
                    .bounds(x, y, w, 20).build());
            x += w + 4;
        }
        int w = font.width("Restart") + 12;
        if (x + w > width - 20) { x = 20; y += 22; }
        addRenderableWidget(Button.builder(Component.literal("Restart"), b -> restart()).bounds(x, y, w, 20).build());
        update(input.getValue());
    }

    private void update(String text) {
        lastText = text;
        preview = TextMetaApi.parse(text);
        samples.clear();
        for (String[] p : PRESETS) samples.add(TextMetaApi.parse(p[1]));
    }

    private void restart() {
        TextMetaCodec.clearCache(); // 演出の再生位置を初期化(新しいインスタンスで先頭から再生)
        update(input.getValue());
    }

    private void buildEffects() {
        entries.clear();
        boolean otherHeader = false;
        entries.add(new Entry("Built-in effects (textmeta)", "", "", null, true));
        for (ResourceLocation id : TextEffects.ids()) {
            boolean builtin = id.getNamespace().equals("textmeta");
            if (!builtin && !otherHeader) {
                otherHeader = true;
                entries.add(new Entry("Effects added by other mods", "", "", null, true));
            }
            EffectInfo info = TextEffects.info(id);
            String key = builtin ? id.getPath() : id.toString();
            String sample = info != null && info.sample() != null ? info.sample() : key;
            String summary = info != null ? info.summary() : "(no description / 説明なし)";
            String params = info != null ? info.params() : "";
            Component pv = TextMetaApi.parse("{{Sample あいう}fx=\"" + sample + "\",cooldown=1~2}");
            entries.add(new Entry("fx=" + key, summary, params, pv, false));
        }
    }

    private void buildStyles() {
        entries.clear();
        entries.add(new Entry("Named styles: {{text}metadata_key=NAME}  (assets/<namespace>/textmeta_styles.json)", "", "", null, true));
        Map<String, String> bodies = StyleRegistry.bodies();
        if (bodies.isEmpty()) {
            entries.add(new Entry("(none loaded / 未定義)", "Add to a resource pack: assets/textmeta/textmeta_styles.json",
                    "{ \"intro\": \"fx=wave,color=gold\" }  ->  {{text}metadata_key=intro}", null, false));
        }
        for (Map.Entry<String, String> e : bodies.entrySet()) {
            String key = e.getKey().startsWith("textmeta:") ? e.getKey().substring(9) : e.getKey();
            Component pv = TextMetaApi.parse("{{Sample あいう}metadata_key=" + e.getKey() + "}");
            entries.add(new Entry("metadata_key=" + key, e.getValue(), "", pv, false));
        }
        entries.add(new Entry("Translation key styles  (assets/textmeta/key_styles.json)", "", "", null, true));
        Map<String, String> keyBodies = StyleRegistry.keyBodies();
        if (keyBodies.isEmpty()) {
            entries.add(new Entry("(none loaded / 未定義)", "{ \"attribute.name.generic.attack_damage\": \"fx=wave,color=gold\" }", "", null, false));
        }
        for (Map.Entry<String, String> e : keyBodies.entrySet()) {
            entries.add(new Entry(e.getKey(), e.getValue(), "", Component.translatable(e.getKey()), false));
        }
    }

    // ------------------------------------------------------------ 描画
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        if (tab == Tab.EDITOR) renderEditor(g); else renderList(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderEditor(GuiGraphics g) {
        g.drawString(font, "{{text}key=value,...}   fx=\"fade(to=blue) bob(time=1)+rainbow\"   cooldown=10~20   metadata_key=NAME", 20, 28, 0x888888);

        int top = 120;
        g.pose().pushPose();
        g.pose().translate(20f, top, 0f);
        g.pose().scale(2f, 2f, 1f);
        g.drawString(font, preview, 0, 0, 0xFFFFFF);
        g.pose().popPose();

        g.drawString(font, preview, 20, top + 44, 0xFFFFFF);

        int y = top + 74;
        for (Component c : samples) {
            if (y > height - 14) break;
            g.drawString(font, c, 20, y, 0xFFFFFF);
            y += 20;
        }
    }

    private int listTop() { return 44; }
    private int listBottom() { return height - 8; }

    private float totalHeight() {
        float h = 0;
        for (Entry e : entries) h += e.height();
        return h;
    }

    private float maxScroll() { return Math.max(0f, totalHeight() - (listBottom() - listTop())); }

    private void renderList(GuiGraphics g) {
        String desc = tab == Tab.EFFECTS
                ? "Keys usable as fx=... (join with space = sequence, + = parallel). Mods can add more via TextEffects.register()."
                : "Definitions loaded from resource packs (reload with F3+T).";
        g.drawString(font, font.plainSubstrByWidth(desc, width - 40), 20, 30, 0x888888);

        int top = listTop(), bottom = listBottom();
        int leftWidth = Math.max(200, (int) (width * 0.55f));
        scroll = Mth.clamp(scroll, 0f, maxScroll());
        g.enableScissor(0, top, width, bottom);
        float y = top - scroll;
        for (Entry e : entries) {
            int h = e.height();
            if (y + h >= top && y <= bottom) {
                int iy = (int) y;
                if (e.header()) {
                    g.drawString(font, font.plainSubstrByWidth(e.title(), width - 40), 20, iy + 5, 0xFFD27F);
                } else {
                    g.drawString(font, font.plainSubstrByWidth(e.title(), leftWidth), 20, iy + 2, 0xFFFFFF);
                    g.drawString(font, font.plainSubstrByWidth(e.line2(), leftWidth), 20, iy + 13, 0xAAAAAA);
                    g.drawString(font, font.plainSubstrByWidth(e.line3(), leftWidth), 20, iy + 24, 0x777777);
                    if (e.preview() != null) g.drawString(font, e.preview(), leftWidth + 30, iy + 14, 0xFFFFFF);
                }
            }
            y += h;
        }
        g.disableScissor();

        float max = maxScroll();
        if (max > 0f) {
            int trackH = bottom - top;
            int barH = Math.max(12, (int) (trackH * (trackH / (trackH + max))));
            int barY = top + (int) ((trackH - barH) * (scroll / max));
            g.fill(width - 8, barY, width - 5, barY + barH, 0x99FFFFFF);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (tab != Tab.EDITOR) {
            scroll = Mth.clamp(scroll - (float) delta * 20f, 0f, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }
}
