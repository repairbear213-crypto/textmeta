package com.repair.textmeta.client;

import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.api.TextMetaCodec;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** /textmetademo : 任意のマークアップを入力してリアルタイムに確認できる画面。 */
public final class DemoScreen extends Screen {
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


    private static String lastText = COMBO;

    private EditBox input;
    private Component preview = Component.empty();
    private final List<Component> samples = new ArrayList<>();

    public DemoScreen() { super(Component.literal("TextMeta Demo")); }

    @Override
    protected void init() {
        input = new EditBox(font, 20, 20, width - 40, 20, Component.literal("markup"));
        input.setMaxLength(1000);
        input.setValue(lastText);
        input.setResponder(this::update);
        addRenderableWidget(input);
        setInitialFocus(input);

        int x = 20;
        for (String[] p : PRESETS) {
            int w = font.width(p[0]) + 12;
            addRenderableWidget(Button.builder(Component.literal(p[0]), b -> input.setValue(p[1]))
                    .bounds(x, 46, w, 20).build());
            x += w + 4;
        }
        addRenderableWidget(Button.builder(Component.literal("Restart"), b -> restart())
                .bounds(x, 46, font.width("Restart") + 12, 20).build());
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

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawString(font, "{{text}key=value,...}  fx=\"fade(to=blue) bob(time=1)+rainbow\"  cooldown=10~20", 20, 8, 0x888888);

        g.pose().pushPose();
        g.pose().translate(20f, 96f, 0f);
        g.pose().scale(2f, 2f, 1f);
        g.drawString(font, preview, 0, 0, 0xFFFFFF);
        g.pose().popPose();

        g.drawString(font, preview, 20, 140, 0xFFFFFF);

        int y = 170;
        for (Component c : samples) {
            g.drawString(font, c, 20, y, 0xFFFFFF);
            y += 20;
        }
        super.render(g, mouseX, mouseY, partialTick);
    }
}
