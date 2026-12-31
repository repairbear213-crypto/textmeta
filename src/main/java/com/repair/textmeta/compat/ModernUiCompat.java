package com.repair.textmeta.compat;

import com.google.common.collect.MapMaker;
import com.mojang.logging.LogUtils;
import com.repair.textmeta.api.TextMetaApi;
import com.repair.textmeta.client.LayeredTextRenderer;
import com.repair.textmeta.config.ClientConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.concurrent.ConcurrentMap;

/**
 * Modern UI(文字エンジン有効時)向けの入口。クライアント専用・描画スレッド専用。
 *  - Modern UI の内部クラスには依存しない(コンパイル時の依存なし)。リフレクションで「文字エンジンが有効か」と
 *    「FormattedTextWrapper か」を確認するだけで、失敗しても無効化されるだけ。
 *  - 独自レイヤを含む文字列だけを LayeredTextRenderer に渡し、それ以外は検出だけして即座に元の描画へ戻す
 *    (検出結果は弱参照でキャッシュ)。
 */
public final class ModernUiCompat {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String WRAPPER_CLASS = "icyllis.modernui.mc.text.FormattedTextWrapper";
    private static final String FONT_FIELD = "modernUI_MC$textRenderer";   // Modern UI の Font Mixin が追加するフィールド

    private static final ConcurrentMap<FormattedCharSequence, Boolean> WRAPPED = new MapMaker().weakKeys().makeMap();

    private static volatile int state;           // 0=未判定 1=有効 -1=無効
    private static Class<?> wrapperClass;

    private ModernUiCompat() {}

    /** Modern UI の文字エンジンが Font を置き換えているか(初回のみ判定)。 */
    public static boolean active() {
        int s = state;
        if (s == 0) { s = detect(); state = s; }
        return s > 0;
    }

    private static int detect() {
        try {
            Font.class.getDeclaredField(FONT_FIELD);
        } catch (Throwable t) {
            return -1;
        }
        try {
            wrapperClass = Class.forName(WRAPPER_CLASS);
        } catch (Throwable t) {
            wrapperClass = null;      // 判別できなくても動く(キャッシュなしで毎回走査)
        }
        LOGGER.info("[textmeta] Modern UI text engine detected; using compatibility renderer for ruby/effects");
        return 1;
    }

    public static boolean shouldHandle(FormattedCharSequence seq) {
        if (LayeredTextRenderer.isBusy() || !active()) return false;
        return hasLayers(seq);
    }

    /** Component 版: 独自レイヤを含む場合のみ描画用シーケンスを返す。そうでなければ null。 */
    @Nullable
    public static FormattedCharSequence resolve(Component text) {
        if (LayeredTextRenderer.isBusy() || !active()) return null;
        Component c = ClientConfig.markupRender ? TextMetaApi.transformForRender(text) : text;
        FormattedCharSequence seq = c.getVisualOrderText();
        return hasLayers(seq) ? seq : null;
    }

    private static boolean hasLayers(FormattedCharSequence seq) {
        Class<?> wc = wrapperClass;
        if (wc != null && seq.getClass() == wc) {
            Boolean b = WRAPPED.get(seq);
            if (b == null) {
                b = LayeredTextRenderer.hasLayers(seq);
                WRAPPED.put(seq, b);
            }
            return b;
        }
        return LayeredTextRenderer.hasLayers(seq);
    }

    /** @return 描画後の幅。失敗時は null(元の描画に戻り、互換経路は無効化)。 */
    @Nullable
    public static Integer draw(Font font, FormattedCharSequence seq, float x, float y, int color, boolean shadow,
                               Matrix4f base, MultiBufferSource buf, Font.DisplayMode mode, int bg, int light) {
        Integer w = LayeredTextRenderer.draw(font, seq, x, y, color, shadow, base, buf, mode, bg, light);
        if (w == null) state = -1;
        return w;
    }
}
