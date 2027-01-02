package com.repair.textmeta.client;

import com.repair.textmeta.api.StyleRegistry;
import com.repair.textmeta.config.ClientConfig;
import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.api.TextMetaCodec;
import com.repair.textmeta.api.effect.EffectInfo;
import com.repair.textmeta.api.effect.TextEffects;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * /textmetademo  (表示文言はすべて翻訳キー: assets/textmeta/lang/*.json)
 *  - Editor : 任意のマークアップを入力してリアルタイムに確認
 *  - Effects: 使用できる演出キー(fx=)の一覧とプレビュー。他Modが TextEffects.register で追加した演出も自動で載る
 *             名前/説明は  textmeta.effect.<名前空間>.<パス>.name / .desc  (パス中の / は . に置換) で翻訳できる
 *  - Keys   : 演出を使わない静的な記法(色・サイズ・ルビ・不透明度・縁取り・傍点・線の種類・リンクなど)の一覧とプレビュー
 *  - Styles : リソースパックで定義された metadata_key / 翻訳キー定義の一覧とプレビュー
 *
 * 注意: 翻訳の値には「{{」を書かない(Component として描画するとマークアップとして解釈されるため)。
 *       書式の例(中括弧を含む文字列)は、翻訳せずに String として描画する。
 */
public final class DemoScreen extends Screen {
    private enum Tab { EDITOR, EFFECTS, KEYS, STYLES, SETTINGS }

    /** name は title の右に色付きで描く(空なら省略)。header は見出し。 */
    private record Entry(String title, String name, String line2, String line3, Component preview, boolean header) {
        int height() { return header ? 18 : 38; }
    }

    private static final String SYNTAX = "{{text}key=value,...}";
    private static final String COMBO = "{{{{{{ダイア}fx=wave}{{モンド}fx=\"spin(turns=2) tilt(dir=right,deg=25)\",cooldown=1~2}}color=aqua}{{の}size=0.5}{{剣}fx=\"rainbow+wave\"}}ruby=最も使い慣れた剣}";
    private static final String SEQ = "{{あいうえお}fx=\"fade(from=none,to=blue,time=1) bob(time=1,speed=2,amp=2) spin(turns=2) tilt(dir=right,deg=25) fade(from=blue,to=none,time=1)\",cooldown=2~4,stagger=0.08}";

    private static final String[][] PRESETS = {
            {"Combo", COMBO},
            {"Ruby", "これは{{漢字}ruby=かんじ,color=gold}と{{ルビ}ruby=\"Ru,by\",size=1.5,color=#55FFFF}です"},
            {"LongRuby", "前{{東京}ruby=とうきょうスカイツリー,ruby_size=0.8,color=aqua}後ろ"},
            {"Wave", "{{Wavy text!}fx=wave(speed=1.5,amp=2),color=red,italic}"},
            {"Rainbow", "{{Pastel rainbow text}fx=rainbow,bold}"},
            {"Spin", "{{SPIN}fx=spin(turns=2,speed=1),cooldown=2~4,stagger=0.1}"},
            {"Tilt", "{{TILT TEXT}fx=tilt(dir=right,deg=30,in=0.4,back=fast),cooldown=1}"},
            {"Sequence", SEQ},
            {"Flip", "{{FLIP 3D}fx=flip(turns=1),cooldown=1~2,stagger=0.1}"},
            {"Scramble", "{{ランダムな文字です}fx=scramble(reveal=0.15,time=2.5),cooldown=1~2}"},
            {"Shuffle", "{{あいうえおかきくけこ}fx=shuffle(interval=0.8)}"},
            {"Swap", "{{テキスト1}fx=\"wait(time=1.5) swap(to=テキスト2,time=1.5)\",cooldown=1}"},
            {"Fade", "{{FADE IN / OUT}fx=\"fadein(time=1) wait(time=1) fadeout(time=1)\",cooldown=1}"},
            {"Blink", "{{BLINK}fx=blink(speed=2),color=gold}"},
            {"Fly", "{{FLY AWAY}fx=fly(dx=120,dy=-30,fade=1,time=2),cooldown=1,stagger=0.08}"},
            {"Shatter", "{{SHATTER}fx=shatter(time=2.5,spread=50),cooldown=1,stagger=0.05}"},
            {"Glitch", "{{GLITCH ランダムな文字化け}fx=glitch(interval=1.2,chance=0.3,length=0.3)}"},
            {"Pulse", "{{PULSE ふくらむ}fx=pulse(speed=0.8,amp=0.4,phase=0.5)}"},
            {"RandomSpin", "{{Random spin ランダム回転}fx=spin(turns=1,random=0.2,every=1.2,lasts=0.6)}"},
            {"Decor", "{{Outline}outline=red,bold} {{Blur}blur=0.8,color=aqua} H{{2}sub}O x{{2}sup} {{重要}emphasis=dot} {{double}underline=double} {{dashed}underline=dashed} {{dotted}strike=dotted} {{link}link=\"https://example.com\"} {{50%}opacity=0.5}"},
    };

    /** Keys タブの項目: {id(翻訳キー), 書式, 値の補足, プレビューのマークアップ}。名前と説明は textmeta.demo.key.<id>.name / .desc。 */
    private static final String[][] KEYS = {
            {"color", "color=red   color=#FF8800", "", "{{Sample あいう}color=gold}"},
            {"size", "size=1.5", "0.25 - 4 (multiplied when nested)", "{{Sample あいう}size=1.5}"},
            {"font", "font=minecraft:alt", "", "{{Sample あいう}font=minecraft:alt}"},
            {"format", "bold  italic  underline  strike  obfuscated", "format=bold|italic also works", "{{Sample あいう}bold,italic}"},
            {"ruby", "ruby=かんじ   ruby_size=0.8", "", "{{漢字}ruby=かんじ}"},
            {"opacity", "opacity=0.5", "0 - 1", "{{Sample あいう}opacity=0.5}"},
            {"outline", "outline=red", "colour name or #RRGGBB", "{{Sample あいう}outline=red}"},
            {"outline_width", "outline=red  outline_width=1", "0.1 - 2 px (default 1)", "{{Sample あいう}outline=red,outline_width=1}"},
            {"blur", "blur=0.8", "0 - 1", "{{Sample あいう}blur=0.8}"},
            {"script", "sup   sub", "", "x{{2}sup}   H{{2}sub}O"},
            {"emphasis", "emphasis=dot   emphasis=circle", "", "{{重要}emphasis=dot} {{重要}emphasis=circle}"},
            {"underline", "underline=double|dashed|dotted", "underline alone is a solid line", "{{double}underline=double} {{dashed}underline=dashed} {{dotted}underline=dotted}"},
            {"strike", "strike=double|dashed|dotted", "strike alone is a solid line", "{{double}strike=double} {{dashed}strike=dashed} {{dotted}strike=dotted}"},
            {"link", "link=\"https://example.com\"", "http / https only", "{{link}link=\"https://example.com\"}"},
            {"force_color", "color=gold,force_color", "for key styles (key_styles)", "{{Sample あいう}color=gold,force_color}"},
            {"random", "random=0.15  every=1.2  lasts=0.6  continuous=1", "add to any effect, inside the parentheses", "{{Random spin on some characters}fx=spin(turns=1,random=0.2,every=1.2,lasts=0.6)}"},
            {"fx", "fx=wave   fx=\"fade(...) spin(...)\"", "see the Effects tab", "{{Sample あいう}fx=wave}"},
            {"shorthand", "#55FFFF   stylename,#55FFFF", "colour only, or a defined style + colour", "{{Sample あいう}#55FFFF,bold}"},
            {"advancement", "@advancement:challenge", "in key_styles: task / goal / challenge (+ :description)", null},
            {"fx_add", "fx=wave  fx_add=glitch(chance=0.4)", "up to 4; also works with metadata_key", "{{Sample あいう}fx=wave,fx_add=glitch(chance=0.4,length=0.4)}"},
            {"intensity", "intensity=0.5", "0 - 1", "{{Sample あいう}fx=wave(amp=3),intensity=0.5}"},
            {"timing", "cooldown=1~2   stagger=0.1   delay=1   repeat=3", "seconds, used together with fx", "{{Sample あいう}fx=wave,cooldown=1~2,stagger=0.1}"},
            {"metadata_key", "metadata_key=NAME", "see the Styles tab", null},
    };

    private static Tab lastTab = Tab.EDITOR;
    private static String lastText = COMBO;

    private final Tab tab;
    private EditBox input;
    private Component preview = Component.empty();
    private final List<Component> samples = new ArrayList<>();   // 全プリセットの常時プレビュー(PRESETS と同じ順)
    private float editorScroll;
    private final List<Entry> entries = new ArrayList<>();
    private int editorBottom;
    private float scroll;

    public DemoScreen() { this(lastTab); }

    private DemoScreen(Tab tab) {
        super(Component.translatable("textmeta.demo.title"));
        this.tab = tab;
        lastTab = tab;
    }

    // ------------------------------------------------------------ 構築
    @Override
    protected void init() {
        int x = 20;
        for (Tab t : Tab.values()) {
            String key = switch (t) {
                case EDITOR -> "textmeta.demo.tab.editor";
                case EFFECTS -> "textmeta.demo.tab.effects";
                case KEYS -> "textmeta.demo.tab.keys";
                case STYLES -> "textmeta.demo.tab.styles";
                case SETTINGS -> "textmeta.demo.tab.settings";
            };
            int w = Math.max(70, font.width(I18n.get(key)) + 16);
            Button b = Button.builder(Component.translatable(key), btn -> minecraft.setScreen(new DemoScreen(t)))
                    .bounds(x, 6, w, 20).build();
            b.active = t != tab;
            addRenderableWidget(b);
            x += w + 4;
        }
        switch (tab) {
            case EDITOR -> initEditor();
            case EFFECTS -> buildEffects();
            case KEYS -> buildKeys();
            case STYLES -> buildStyles();
            case SETTINGS -> initSettings();
        }
    }

    // ---------------------------------------------------------------- Settings タブ(設定ファイルを開かずに、全体・場所・グループごとのオン/オフと強さを切り替える)
    private final List<Object[]> settingsLabels = new ArrayList<>();   // {文字列, y, 色(省略可)}

    private void refreshSettings() { minecraft.setScreen(new DemoScreen(Tab.SETTINGS)); }

    private void initSettings() {
        settingsLabels.clear();
        int x0 = 20, y = 36, fullW = width - 40;
        String on = I18n.get("textmeta.demo.on"), off = I18n.get("textmeta.demo.off");
        int half = (fullW - 4) / 2;
        addRenderableWidget(Button.builder(Component.literal(I18n.get("textmeta.demo.settings.effects") + ": " + (ClientConfig.animations ? on : off)),
                b -> { ClientConfig.setAnimations(!ClientConfig.animations); refreshSettings(); }).bounds(x0, y, half, 20).build());
        float[] levels = {1f, 0.7f, 0.4f, 0.15f, 0f};
        int cur = 0;
        float best = Float.MAX_VALUE;
        for (int i = 0; i < levels.length; i++) {
            float d = Math.abs(levels[i] - ClientConfig.effectIntensity);
            if (d < best) { best = d; cur = i; }
        }
        final int curLevel = cur;
        addRenderableWidget(Button.builder(Component.literal(I18n.get("textmeta.demo.settings.intensity") + ": " + Math.round(ClientConfig.effectIntensity * 100f) + "%"),
                b -> { ClientConfig.setEffectIntensity(levels[(curLevel + 1) % levels.length]); refreshSettings(); })
                .bounds(x0 + half + 4, y, fullW - half - 4, 20).build());
        y += 22;
        addRenderableWidget(Button.builder(Component.literal(I18n.get("textmeta.demo.settings.bookpreview") + ": " + (ClientConfig.bookPreview ? on : off)),
                b -> { ClientConfig.setBookPreview(!ClientConfig.bookPreview); refreshSettings(); }).bounds(x0, y, half, 20).build());
        addRenderableWidget(Button.builder(Component.literal(I18n.get("textmeta.demo.settings.keepicons") + ": " + (ClientConfig.keepIconsPlain ? on : off)),
                b -> { ClientConfig.setKeepIconsPlain(!ClientConfig.keepIconsPlain); refreshSettings(); })
                .bounds(x0 + half + 4, y, fullW - half - 4, 20).build());
        y += 30;

        settingsLabels.add(new Object[]{I18n.get("textmeta.demo.settings.places"), y});
        y += 12;
        int cols = Mth.clamp(fullW / 120, 1, 4);
        int cellW = (fullW - (cols - 1) * 4) / cols;
        for (int i = 0; i < TextContext.COUNT; i++) {
            final int idx = i;
            String name = I18n.get("textmeta.demo.place." + TextContext.NAMES[i]);
            addRenderableWidget(Button.builder(Component.literal(name + ": " + (ClientConfig.effectLocations[i] ? on : off)),
                    b -> { ClientConfig.setEffectLocation(idx, !ClientConfig.effectLocations[idx]); refreshSettings(); })
                    .bounds(x0 + (i % cols) * (cellW + 4), y + (i / cols) * 22, cellW, 20).build());
        }
        y += ((TextContext.COUNT + cols - 1) / cols) * 22 + 8;

        settingsLabels.add(new Object[]{I18n.get("textmeta.demo.settings.groups"), y});
        y += 12;
        List<String> groups = new ArrayList<>(DefinitionFiles.knownGroups());
        if (groups.isEmpty()) {
            settingsLabels.add(new Object[]{I18n.get("textmeta.demo.settings.nogroups"), y, 0x777777});
        } else {
            for (int i = 0; i < groups.size() && i < 24; i++) {
                final String g = groups.get(i);
                boolean enabled = !ClientConfig.disabledGroups.contains(g);
                String strength = DefinitionFiles.strength(g);
                String state = (enabled ? on : off) + (strength.isEmpty() ? "" : " " + strength);
                addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(g, cellW - 16 - font.width(state)) + ": " + state),
                        b -> {
                            ClientConfig.setGroupDisabled(g, enabled);       // 切り替えたら、定義を読み直して反映する
                            ResourceStyleLoader.reloadNow();
                            TextMetaCodec.clearCache();
                            refreshSettings();
                        }).bounds(x0 + (i % cols) * (cellW + 4), y + (i / cols) * 22, cellW, 20).build());
            }
        }
    }

    private void renderSettings(GuiGraphics g) {
        g.drawString(font, font.plainSubstrByWidth(I18n.get("textmeta.demo.settings.guide"), width - 40), 20, 28 - 0, 0x999999);
        for (Object[] l : settingsLabels) {
            int color = l.length > 2 ? (Integer) l[2] : 0xFFD27F;
            g.drawString(font, font.plainSubstrByWidth((String) l[0], width - 40), 20, (Integer) l[1], color);
        }
    }

    private void initEditor() {
        // 上から: タブ(6〜26) / 書式の案内(32〜41) / 入力欄(46〜66) / プリセット(72〜) / プレビュー
        input = new EditBox(font, 20, 46, width - 40, 20, Component.literal("markup"));
        input.setMaxLength(1000);
        input.setValue(lastText);
        input.setResponder(this::update);
        addRenderableWidget(input);
        setInitialFocus(input);

        int x = 20, y = 72;
        for (String[] p : PRESETS) {
            int w = font.width(p[0]) + 12;
            if (x + w > width - 20) { x = 20; y += 22; }
            addRenderableWidget(Button.builder(Component.literal(p[0]), b -> input.setValue(p[1]))
                    .bounds(x, y, w, 20).build());
            x += w + 4;
        }
        String restart = I18n.get("textmeta.demo.restart");
        int w = font.width(restart) + 12;
        if (x + w > width - 20) { x = 20; y += 22; }
        addRenderableWidget(Button.builder(Component.literal(restart), b -> restart()).bounds(x, y, w, 20).build());
        editorBottom = y + 20 + 14;
        rebuildSamples();
        update(input.getValue());
    }

    private void update(String text) {
        lastText = text;
        preview = TextMetaApi.parse(text);
    }

    /** プリセットすべてのプレビューを作る(入力のたびではなく、開いたときと再スタートのときだけ)。 */
    private void rebuildSamples() {
        samples.clear();
        for (String[] p : PRESETS) samples.add(TextMetaApi.parse(p[1]));
    }

    private void restart() {
        TextMetaCodec.clearCache(); // 演出の再生位置を初期化(新しいインスタンスで先頭から再生)
        rebuildSamples();
        update(input.getValue());
    }

    private static String langKey(ResourceLocation id, String suffix) {
        return "textmeta.effect." + id.getNamespace() + "." + id.getPath().replace('/', '.') + "." + suffix;
    }

    private void buildEffects() {
        entries.clear();
        boolean otherHeader = false;
        entries.add(new Entry(I18n.get("textmeta.demo.effects.builtin"), "", "", "", null, true));
        for (ResourceLocation id : TextEffects.ids()) {
            boolean builtin = id.getNamespace().equals("textmeta");
            if (!builtin && !otherHeader) {
                otherHeader = true;
                entries.add(new Entry(I18n.get("textmeta.demo.effects.others"), "", "", "", null, true));
            }
            EffectInfo info = TextEffects.info(id);
            String key = builtin ? id.getPath() : id.toString();
            String sample = info != null && info.sample() != null ? info.sample() : key;

            String nameKey = langKey(id, "name"), descKey = langKey(id, "desc");
            String name = I18n.exists(nameKey) ? I18n.get(nameKey) : "";
            String desc = I18n.exists(descKey) ? I18n.get(descKey)
                    : info != null ? info.summary() : I18n.get("textmeta.demo.effects.nodesc");
            String params = info != null ? info.params() : "";

            Component pv = TextMetaApi.parse("{{Sample あいう}fx=\"" + sample + "\",cooldown=1~2}");
            entries.add(new Entry("fx=" + key, name, desc, params, pv, false));
        }
    }

    private void buildKeys() {
        entries.clear();
        entries.add(new Entry(I18n.get("textmeta.demo.keys.header"), "", "", "", null, true));
        for (String[] k : KEYS) {
            String nameKey = "textmeta.demo.key." + k[0] + ".name", descKey = "textmeta.demo.key." + k[0] + ".desc";
            String name = I18n.exists(nameKey) ? I18n.get(nameKey) : "";
            String desc = I18n.exists(descKey) ? I18n.get(descKey) : "";
            entries.add(new Entry(k[1], name, desc, k[2], k[3] == null ? null : TextMetaApi.parse(k[3]), false));
        }
    }

    private void buildStyles() {
        entries.clear();
        entries.add(new Entry(I18n.get("textmeta.demo.styles.named"), "", "", "", null, true));
        Map<String, String> bodies = StyleRegistry.bodies();
        if (bodies.isEmpty()) {
            entries.add(new Entry(I18n.get("textmeta.demo.styles.none"), "", I18n.get("textmeta.demo.styles.none.named"),
                    "{ \"intro\": \"fx=wave(speed=2,amp=2),color=gold\" }  ->  " + "{{text}metadata_key=intro}", null, false));
        }
        for (Map.Entry<String, String> e : bodies.entrySet()) {
            String key = e.getKey().startsWith("textmeta:") ? e.getKey().substring(9) : e.getKey();
            Component pv = TextMetaApi.parse("{{Sample あいう}metadata_key=" + e.getKey() + "}");
            entries.add(new Entry("metadata_key=" + key, "", e.getValue(), "", pv, false));
        }
        entries.add(new Entry(I18n.get("textmeta.demo.styles.keys"), "", "", "", null, true));
        Map<String, String> keyBodies = StyleRegistry.keyBodies();
        if (keyBodies.isEmpty()) {
            entries.add(new Entry(I18n.get("textmeta.demo.styles.none"), "", I18n.get("textmeta.demo.styles.none.keys"),
                    "{ \"attribute.name.generic.attack_damage\": \"fx=wave,color=gold\" }", null, false));
        }
        for (Map.Entry<String, String> e : keyBodies.entrySet()) {
            entries.add(new Entry(e.getKey(), "", e.getValue(), "", Component.translatable(e.getKey()), false));
        }
    }

    // ------------------------------------------------------------ 描画
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // super.render が背景 → ボタンの順に呼ぶので、本文は背景の直後に描く
        super.renderBackground(g, mouseX, mouseY, partialTick);
        if (tab == Tab.EDITOR) renderEditor(g); else if (tab == Tab.SETTINGS) renderSettings(g); else renderList(g);
    }

    private void renderEditor(GuiGraphics g) {
        // 書式の例は翻訳せず String のまま描く(「{{」を含むため)。案内文は翻訳して、その右に続ける。
        g.drawString(font, SYNTAX, 20, 32, 0xFFD27F);
        int hx = 20 + font.width(SYNTAX) + 8;
        g.drawString(font, font.plainSubstrByWidth(I18n.get("textmeta.demo.editor.hint"), Math.max(0, width - 20 - hx)), hx, 32, 0x999999);

        int top = editorBottom;
        g.pose().pushPose();
        g.pose().translate(20f, top, 0f);
        g.pose().scale(2f, 2f, 1f);
        g.drawString(font, preview, 0, 0, 0xFFFFFF);
        g.pose().popPose();

        g.drawString(font, preview, 20, top + 34, 0xFFFFFF);

        // 全プリセットの常時プレビュー(多い場合はマウスホイールでスクロール)
        int y0 = top + 62, bottom = height - 6;
        int labelW = 0;
        for (String[] p : PRESETS) labelW = Math.max(labelW, font.width(p[0]));
        labelW += 10;
        editorScroll = Mth.clamp(editorScroll, 0f, editorMaxScroll());
        g.enableScissor(0, y0, width, bottom);
        float y = y0 - editorScroll;
        for (int i = 0; i < samples.size(); i++) {
            if (y + 20 >= y0 && y <= bottom) {
                int iy = (int) y;
                g.drawString(font, PRESETS[i][0], 20, iy, 0x777777);
                g.drawString(font, samples.get(i), 20 + labelW, iy, 0xFFFFFF);
            }
            y += 20;
        }
        g.disableScissor();
        float max = editorMaxScroll();
        if (max > 0f) {
            int trackH = bottom - y0;
            int barH = Math.max(12, (int) (trackH * (trackH / (trackH + max))));
            int barY = y0 + (int) ((trackH - barH) * (editorScroll / max));
            g.fill(width - 8, barY, width - 5, barY + barH, 0x99FFFFFF);
        }
    }

    private float editorMaxScroll() {
        return Math.max(0f, samples.size() * 20f - Math.max(0, height - 6 - (editorBottom + 62)));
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
        String desc = I18n.get(switch (tab) {
            case EFFECTS -> "textmeta.demo.effects.guide";
            case KEYS -> "textmeta.demo.keys.guide";
            default -> "textmeta.demo.styles.guide";
        });
        g.drawString(font, font.plainSubstrByWidth(desc, width - 40), 20, 30, 0x999999);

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
                    String title = font.plainSubstrByWidth(e.title(), leftWidth);
                    g.drawString(font, title, 20, iy + 2, 0xFFFFFF);
                    if (!e.name().isEmpty()) {
                        int nx = 20 + font.width(title) + 8;
                        g.drawString(font, font.plainSubstrByWidth(e.name(), Math.max(0, leftWidth + 20 - nx)), nx, iy + 2, 0x55FFFF);
                    }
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
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double delta) {
        if (tab != Tab.EDITOR) {
            scroll = Mth.clamp(scroll - (float) delta * 20f, 0f, maxScroll());
            return true;
        }
        if (editorMaxScroll() > 0f) {
            editorScroll = Mth.clamp(editorScroll - (float) delta * 20f, 0f, editorMaxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, deltaX, delta);
    }
}
