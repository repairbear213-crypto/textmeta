package com.repair.textmeta.api.effect;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** 標準演出。すべて生成時にパラメータを解釈し、評価時は計算のみ(マップ参照・文字列処理なし)。 */
final class BuiltinEffects {
    private static final double TAU = Math.PI * 2.0;

    private BuiltinEffects() {}

    private static ResourceLocation id(String path) { return new ResourceLocation("textmeta", path); }

    private static void reg(String name, TextEffectFactory f, String summary, String params, String sample) {
        TextEffects.register(id(name), f, new EffectInfo(summary, params, sample));
    }

    static void register() {
        reg("wave", p -> new Bob(p, 0.6f, 1.5f), "Up/down wave, phase shifted per glyph / 文字ごとに位相がずれる上下の波",
                "speed(Hz)=1 amp(px)=1.5 phase=0.6 soft=0.15 time", "wave");
        reg("bob", p -> new Bob(p, 0f, 2f), "Up/down motion, all glyphs in sync / 全文字が同時に上下する",
                "speed(Hz)=1 amp(px)=2 phase=0 soft=0.15 time", "bob");
        reg("shake", Shake::new, "Random jitter / ランダムな震え",
                "speed=20 amp(px)=0.7 soft=0.1 time", "shake");
        reg("spin", Spin::new, "Rotation (per glyph) / 文字ごとの回転",
                "speed(turns/s)=1 turns dir=cw|ccw ease=smooth|linear time", "spin(turns=1)");
        reg("rotate", Spin::new, "Alias of spin / spin の別名",
                "same as spin", "rotate(turns=1)");
        reg("tilt", Tilt::new, "Lean and return (smooth) / 傾いて戻る",
                "dir=left|right|up|down deg=20 in=0.3 hold=0 back=same|fast out", "tilt(dir=right,deg=25,in=0.4,back=fast)");
        reg("fade", Fade::new, "Colour change (the end colour stays) / 色の変化(終了後は to の色が残る)",
                "from=none|color to=none|color time=1", "fade(from=none,to=gold,time=1.5)");
        reg("tint", Fade::new, "Alias of fade / fade の別名",
                "same as fade", "tint(to=aqua,time=1.5)");
        reg("rainbow", Rainbow::new, "Rainbow colour (pastel by default) / 虹色(既定は淡め)",
                "speed(cycles/s)=0.3 sat=0.35 bri=1 spread=0.07", "rainbow");
    }

    /** 上下。bob=全文字同位相、wave=文字ごとに位相がずれる。speed=Hz, amp=px。 */
    private static final class Bob implements TextEffect {
        private final double hz; private final float amp, phase, soft;
        Bob(EffectParams p, float defPhase, float defAmp) {
            hz = p.num("speed", 1f); amp = p.num("amp", defAmp); phase = p.num("phase", defPhase); soft = p.num("soft", 0.15f);
        }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            o.dy += (float) (Math.sin(TAU * hz * t + g * phase) * amp * Easing.envelope(t, d, soft));
        }
    }

    private static final class Shake implements TextEffect {
        private final float speed, amp, soft;
        Shake(EffectParams p) { speed = p.num("speed", 20f); amp = p.num("amp", 0.7f); soft = p.num("soft", 0.1f); }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            int bucket = (int) (t * speed);
            int h = g * 73856093 ^ bucket * 19349663;
            h ^= h >>> 13; h *= 0x5bd1e995; h ^= h >>> 15;
            float k = (float) (amp * Easing.envelope(t, d, soft));
            o.dx += ((h & 0xFF) / 127.5f - 1f) * k;
            o.dy += (((h >>> 8) & 0xFF) / 127.5f - 1f) * k;
        }
    }

    /** 回転。speed=回転/秒、turns=回転数(指定時は有限、長さ=turns/speed)。dir=cw|ccw、ease=smooth|linear。 */
    private static final class Spin implements TextEffect {
        private final float turns, speed, sign; private final boolean smooth;
        Spin(EffectParams p) {
            float sp = p.num("speed", 1f);
            turns = p.has("turns") ? Math.max(0f, p.num("turns", 0f)) : 0f;
            speed = Math.max(1e-3f, Math.abs(sp));
            sign = ("ccw".equals(p.str("dir", "cw")) ? -1f : 1f) * (sp < 0f ? -1f : 1f);
            smooth = !"linear".equals(p.str("ease", turns > 0f ? "smooth" : "linear"));
        }
        @Override public double defaultDuration() { return turns > 0f ? turns / speed : Double.POSITIVE_INFINITY; }
        private double angle(double t, double d) {
            if (turns > 0f) {
                double pr = d > 0 ? Math.min(t / d, 1.0) : 1.0;
                return sign * TAU * turns * (smooth ? Easing.smooth((float) pr) : pr);
            }
            return sign * TAU * speed * t;
        }
        @Override public void apply(GlyphState o, int g, double t, double d) { o.rot += (float) angle(t, d); }
        @Override public void applyEnd(GlyphState o, int g, double d) { o.rot += (float) (angle(d, d) % TAU); }
    }

    /**
     * 傾いて戻る。dir=left|right|up|down、deg=角度、in=傾く時間(秒)、hold=保持、
     * back=same(同じ速度で戻る)|fast(素早く戻る。ただし滑らか)、out=戻る時間を直接指定。
     */
    private static final class Tilt implements TextEffect {
        private final float sx, sy, in, hold, out;
        Tilt(EffectParams p) {
            float k = (float) Math.tan(Math.toRadians(Mth.clamp(p.num("deg", 20f), -80f, 80f)));
            String dir = p.str("dir", "right");
            float x = 0f, y = 0f;
            switch (dir == null ? "right" : dir) {
                case "left" -> x = k;
                case "up" -> y = -k;
                case "down" -> y = k;
                default -> x = -k; // right: 上側が右へ
            }
            sx = x; sy = y;
            in = Math.max(0.01f, p.num("in", 0.3f));
            hold = Math.max(0f, p.num("hold", 0f));
            boolean fast = "fast".equals(p.str("back", "same"));
            out = p.has("out") ? Math.max(0.01f, p.num("out", in)) : (fast ? 0.1f : in);
        }
        @Override public double defaultDuration() { return in + hold + out; }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            float pr;
            if (t < in) pr = Easing.smooth((float) (t / in));
            else if (t < in + hold) pr = 1f;
            else if (t < in + hold + out) pr = 1f - Easing.smooth((float) ((t - in - hold) / out));
            else pr = 0f;
            o.shearX += sx * pr;
            o.shearY += sy * pr;
        }
    }

    /** 色変化。from/to は色名・#RRGGBB・none(元の色)。time で長さ(既定1秒)。終了後は to が残る。 */
    private static final class Fade implements TextEffect {
        private final int from, to;
        Fade(EffectParams p) { from = p.color("from", -1); to = p.color("to", -1); }
        @Override public double defaultDuration() { return 1.0; }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            float pr = Easing.smooth((float) (d > 0 ? t / d : 1.0));
            int a = from < 0 ? o.baseColor : from;
            int b = to < 0 ? o.baseColor : to;
            o.color = lerp(a, b, pr);
        }
        @Override public void applyEnd(GlyphState o, int g, double d) { o.color = to; }
        private static int lerp(int a, int b, float t) {
            int r = ch(a, b, 16, t), gr = ch(a, b, 8, t), bl = ch(a, b, 0, t);
            return (r << 16) | (gr << 8) | bl;
        }
        private static int ch(int a, int b, int sh, float t) {
            int x = (a >> sh) & 255, y = (b >> sh) & 255;
            return Mth.clamp((int) (x + (y - x) * t + 0.5f), 0, 255);
        }
    }

    /** 虹色。既定は淡め(sat=0.35)。speed=周期/秒、spread=文字ごとの色相差、bri=明度。 */
    private static final class Rainbow implements TextEffect {
        private final float speed, sat, bri, spread;
        Rainbow(EffectParams p) {
            speed = p.num("speed", 0.3f); sat = Mth.clamp(p.num("sat", 0.35f), 0f, 1f);
            bri = Mth.clamp(p.num("bri", 1f), 0f, 1f); spread = p.num("spread", 0.07f);
        }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            float hue = (float) ((t * speed - g * spread) % 1.0);
            if (hue < 0f) hue += 1f;
            o.color = Mth.hsvToRgb(hue, sat, bri);
        }
    }
}
