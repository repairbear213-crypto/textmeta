package com.repair.textmeta.client;

import com.repair.textmeta.api.TextMetaApi;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * ボスバーの名前を、バーの色の条件や API の指定に合わせて差し替える(表示だけで、ボスバー本体は変えない)。
 * 組み立てた名前はバーごとに覚えておき、名前・色・定義・言語が変わったときだけ作り直す(描画スレッド専用)。
 */
public final class BossBarNames {
    private record Built(Component source, String color, int health, int generation, Language language, Component result) {}

    private static final Map<LerpingBossEvent, Built> CACHE = new WeakHashMap<>();
    @Nullable
    private static LerpingBossEvent current;

    private BossBarNames() {}

    /** これから描くボスバー。 */
    static void begin(LerpingBossEvent event) { current = event; }

    public static Component apply(Component name) {
        LerpingBossEvent e = current;
        if (e == null || e.getName() != name) return name;
        String color = e.getColor().name().toLowerCase(Locale.ROOT);
        int health = (int) Math.floor(e.getProgress() * 100f);    // 1% 変わるごとに条件を見直す
        int generation = TextMetaApi.styleGeneration();
        Language language = Language.getInstance();
        Built b = CACHE.get(e);
        if (b == null || b.source() != name || !b.color().equals(color) || b.health() != health || b.generation() != generation || b.language() != language) {
            b = new Built(name, color, health, generation, language,
                    TextMetaApi.bossBarName(name, e.getId(), color, health));
            CACHE.put(e, b);
        }
        return b.result();
    }
}
