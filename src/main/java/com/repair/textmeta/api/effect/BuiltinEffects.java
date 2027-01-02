package com.repair.textmeta.api.effect;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** 標準演出。すべて生成時にパラメータを解釈し、評価時は計算のみ(マップ参照・文字列処理なし)。 */
final class BuiltinEffects {
    private static final double TAU = Math.PI * 2.0;

    private BuiltinEffects() {}

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("textmeta", path); }

    private static void reg(String name, TextEffectFactory f, String summary, String params, String sample) {
        TextEffects.register(id(name), f, new EffectInfo(summary, params, sample));
    }

    static void register() {
        reg("wave", p -> new Bob(p, 0.6f, 1.5f), "Up/down wave, phase shifted per glyph / 文字ごとに位相がずれる上下の波",
                "speed(Hz)=1 amp(px)=1.5 phase=0.6 soft=0.15 dir=up|down time", "wave");
        reg("bob", p -> new Bob(p, 0f, 2f), "Up/down motion, all glyphs in sync / 全文字が同時に上下する",
                "speed(Hz)=1 amp(px)=2 phase=0 soft=0.15 dir=up|down time", "bob");
        reg("shake", Shake::new, "Random jitter / ランダムな震え",
                "speed=20 amp(px)=0.7 soft=0.1 time", "shake");
        reg("spin", Spin::new, "Rotation (per glyph) / 文字ごとの回転",
                "speed(turns/s)=1 turns dir=cw|ccw ease=smooth|linear time", "spin(turns=1)");
        reg("rotate", Spin::new, "Alias of spin / spin の別名",
                "same as spin", "rotate(turns=1)");
        reg("tilt", Tilt::new, "Lean and return (smooth) / 傾いて戻る",
                "dir=left|right|up|down deg=20 in=0.3 hold=0 back=same|fast out", "tilt(dir=right,deg=25,in=0.4,back=fast)");
        reg("fade", Fade::new, "Colour change (the end colour stays) / 色の変化(終了後は to の色が残る)",
                "from=none|color|lighter|darker to=none|color|lighter|darker time=1", "fade(from=none,to=gold,time=1.5)");
        reg("tint", Fade::new, "Alias of fade / fade の別名",
                "same as fade", "tint(to=aqua,time=1.5)");
        reg("rainbow", Rainbow::new, "Rainbow colour (pastel by default) / 虹色(既定は淡め)",
                "speed(cycles/s)=0.3 sat=0.35 bri=1 spread=0.07", "rainbow");

        reg("flip", Flip::new, "3D-style turn toward/away from you / 手前・奥へ立体的に回る",
                "axis=y|x speed(turns/s)=1 turns dir=cw|ccw ease=smooth|linear time", "flip(turns=1)");
        reg("obfuscate", p -> new Obfuscate(), "Obfuscated look (random glyphs), only while it plays / 文字が崩れて見える(再生中だけ)",
                "time", "obfuscate(time=1)");
        reg("scramble", Scramble::new, "Characters change one after another / 文字が次々にランダムな文字へ変わる",
                "speed(changes/s)=12 pool=auto|latin|digit|kana|kanji reveal(sec per glyph) time", "scramble(reveal=0.15,time=2)");
        reg("shuffle", Shuffle::new, "Characters swap places at intervals / 文字の並びが一定間隔でシャッフルされる",
                "interval(sec)=1 smooth(sec)=0 time", "shuffle(interval=1,smooth=0.4)");
        reg("swap", Swap::new, "Change the displayed text (keep the length) / 表示する文字を入れ替える(文字数は同じ程度に)",
                "to=text (no , ( ) =) smooth(sec)=0 time", "swap(to=World,smooth=0.5,time=1.5)");
        reg("fadein", p -> new Alpha(p, 0f, 1f), "Fade in (opacity) / だんだん現れる(不透明度)",
                "from=0 to=1 time=1", "fadein(time=1)");
        reg("fadeout", p -> new Alpha(p, 1f, 0f), "Fade out (opacity, stays hidden) / だんだん消える(終了後は消えたまま)",
                "from=1 to=0 time=1", "fadeout(time=1)");
        reg("blink", Blink::new, "Blink / 点滅",
                "speed(Hz)=2 duty=0.5 min=0 phase=0 smooth=0|1 time", "blink");
        reg("fly", Fly::new, "Move away from the text, even off the screen / 文字の枠を飛び出して動く",
                "dx(px)=80 dy(px)=0 fade=0..1 ease=smooth|in|out|linear time=1.5", "fly(dx=60,dy=-20,fade=1,time=1.5)");
        reg("shatter", Shatter::new, "Break into pieces, scatter, then come back / 細かく分裂して散らばり、元に戻る",
                "spread(px)=60 grid=6 fade=0..1 fall(px)=0 hold=0.2 back=1|0 time=2", "shatter(time=2.5)");
        reg("outline", OutlineFx::new, "Outline colour change / 縁取りの色の変化",
                "from=none|color to=none|color width(px)=0.5 time=1", "outline(from=none,to=red,time=1)");
        reg("wait", p -> new Wait(), "Do nothing for a while (use between steps) / 何もしない(演出の間に挟む)",
                "time=1", "wait");
        reg("pulse", Pulse::new, "Characters swell (and shrink) / 文字が膨らんで戻る(拡大縮小)",
                "speed(Hz)=0.8 amp=0.3 phase(per glyph)=0.4 shrink=0|1 time", "pulse(speed=0.8,amp=0.3)");
        reg("glitch", Glitch::new, "Garbled characters at random moments / ランダムな文字がランダムな瞬間に文字化けする",
                "interval(sec)=1.6 chance=0.2 length(sec)=0.25 speed(changes/s)=20 pool=auto|latin|digit|kana|kanji continuous=0|1", "glitch(interval=1.6,chance=0.2)");
    }

    // ------------------------------------------------------------------ 新しい演出
    private static final String LATIN = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final String DIGIT = "0123456789";
    private static final String KANA = "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをん"
            + "アイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワヲン";
    private static final String KANJI = "日月火水木金土山川田人大小中上下左右天地空海花風雨雪星光影夢心愛";
    private static final String AUTO_WIDE = KANA + KANJI + DIGIT;

    private static int hash(int a, int b) {
        int h = a * 73856093 ^ b * 19349663;
        h ^= h >>> 13; h *= 0x5bd1e995; h ^= h >>> 15;
        return h;
    }

    /**
     * 立体回転。axis=y なら縦の軸まわり(左右が縮む)、axis=x なら横の軸まわり(上下が縮む)。裏返しにはならない。
     * 終了後は必ず元の幅に戻る(途中の角度で止まって、文字が縮んだままにならない)。
     * turns を使わず time だけで止める場合は、終わりがちょうど半回転の整数倍になるよう、回る速さを少しだけ調整する(終わりで急に戻らないため)。
     */
    private static final class Flip implements TextEffect {
        private final float turns, speed, sign; private final boolean smooth, vertical;
        Flip(EffectParams p) {
            float sp = p.num("speed", 1f);
            turns = p.has("turns") ? Math.max(0f, p.num("turns", 0f)) : 0f;
            speed = Math.max(1e-3f, Math.abs(sp));
            sign = ("ccw".equals(p.str("dir", "cw")) ? -1f : 1f) * (sp < 0f ? -1f : 1f);
            smooth = !"linear".equals(p.str("ease", turns > 0f ? "smooth" : "linear"));
            vertical = "x".equals(p.str("axis", "y"));
        }
        @Override public double defaultDuration() { return turns > 0f ? turns / speed : Double.POSITIVE_INFINITY; }
        private double angle(double t, double d) {
            if (turns > 0f) {
                double pr = d > 0 ? Math.min(t / d, 1.0) : 1.0;
                return sign * TAU * turns * (smooth ? Easing.smooth((float) pr) : pr);
            }
            if (!Double.isInfinite(d) && d > 0) {              // time で止める: 終わりが半回転の整数倍になるようにそろえる
                double halves = Math.max(1.0, Math.rint(2.0 * speed * d));
                return sign * Math.PI * halves * Math.min(t / d, 1.0);
            }
            return sign * TAU * speed * t;
        }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            float k = Math.max(0.02f, (float) Math.abs(Math.cos(angle(t, d))));
            if (k > 0.998f) return;                             // ほぼ正面: 縮めない(わずかな潰れを残さない)
            if (vertical) o.flipY *= k; else o.flipX *= k;
        }
        // applyEnd は何もしない = 終了後は元の幅に戻る
    }

    /** §k のように、再生している間だけ文字をランダムな文字に崩す。 */
    private static final class Obfuscate implements TextEffect {
        @Override public void apply(GlyphState o, int g, double t, double d) { o.obfuscated = true; }
    }

    /** 文字を次々にランダムな文字へ変える。reveal を指定すると、1文字ずつ元の文字に確定していく。 */
    private static final class Scramble implements TextEffect {
        private final float speed, reveal; private final String pool;
        Scramble(EffectParams p) {
            speed = Math.max(0.5f, p.num("speed", 12f));
            reveal = Math.max(0f, p.num("reveal", 0f));
            pool = p.str("pool", "auto");
        }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            int orig = o.origCp;
            if (orig <= 32 || Character.isWhitespace(orig)) return;
            if (reveal > 0f && t >= (g + 1) * (double) reveal) return;      // 確定済み(元の文字)
            int bucket = (int) (t * speed + g * 0.37);
            int h = hash(g, bucket) & 0x7FFFFFFF;
            String set = switch (pool == null ? "auto" : pool) {
                case "latin" -> LATIN;
                case "digit", "digits" -> DIGIT;
                case "kana" -> KANA;
                case "kanji" -> KANJI;
                default -> orig < 128 ? LATIN : AUTO_WIDE;
            };
            o.cp = set.charAt(h % set.length());
        }
    }

    /**
     * 一定間隔で、文字の並びを入れ替える。位置が変わるのではなく、各位置に表示する文字が入れ替わる。
     * smooth(秒)を指定すると、入れ替わる瞬間に、前の文字が薄れて新しい文字が現れる(クロスフェード)。
     */
    private static final class Shuffle implements TextEffect {
        private final double interval; private final float smooth;
        Shuffle(EffectParams p) {
            interval = Math.max(0.1, p.num("interval", 1f));
            smooth = Mth.clamp(p.num("smooth", 0f), 0f, (float) interval);
        }
        private static int gcd(int a, int b) { while (b != 0) { int r = a % b; a = b; b = r; } return a; }

        /** bucket 回目の並びで g 番目に表示する文字。0 回目(以前)は元の並び。 */
        private static int at(String base, int n, int g, long bucket, int own) {
            if (bucket <= 0) return own;
            int h = hash((int) bucket, n) & 0x7FFFFFFF;
            int a = 1;
            for (int k = 0; k < 8; k++) {
                int c = 1 + ((h >>> (k * 3)) & 0x7FFF) % (n - 1);
                if (gcd(c, n) == 1) { a = c; break; }
            }
            int b = (h >>> 11) % n;
            if (a == 1 && b == 0) b = 1 + (h % (n - 1));
            int src = (int) (((long) a * g + b) % n);
            return base.codePointAt(base.offsetByCodePoints(0, src));
        }

        @Override public void apply(GlyphState o, int g, double t, double d) {
            String base = o.layerBase;
            if (base == null) return;
            int n = base.codePointCount(0, base.length());
            if (n < 2 || g < 0 || g >= n) return;
            long bucket = (long) (t / interval);
            if (bucket <= 0) return;                                          // 最初の間隔は元の並び
            int own = o.origCp;
            // 行の途中で折り返された等で本文とずれている場合は触らない
            if (base.codePointAt(base.offsetByCodePoints(0, g)) != own) return;
            int cur = at(base, n, g, bucket, own);
            if (smooth > 0f) {
                double into = t - bucket * interval;
                if (into < smooth) {
                    int prev = at(base, n, g, bucket - 1, own);
                    if (prev != cur) {
                        o.cp = cur; o.cp2 = prev; o.blend = Easing.smooth((float) (into / smooth));
                        return;
                    }
                }
            }
            if (cur != own) o.cp = cur;
        }
    }

    /**
     * 表示する文字を入れ替える(終了後も入れ替わったまま)。n 番目の文字に to の n 番目の文字を表示する。足りない分は空白。
     * smooth(秒)を指定すると、入れ替わる瞬間に、前の文字が薄れて新しい文字が現れる(クロスフェード)。
     */
    private static final class Swap implements TextEffect {
        private final int[] to; private final float smooth;
        Swap(EffectParams p) {
            String s = p.raw("to", null);
            to = s == null ? null : s.codePoints().limit(64).toArray();
            smooth = Mth.clamp(p.num("smooth", 0f), 0f, 10f);
        }
        @Override public double defaultDuration() { return 1.0; }
        private int next(int g) { return g < to.length ? to[g] : 32; }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            if (to == null || g < 0) return;
            int nw = next(g);
            int old = o.cp >= 0 ? o.cp : o.origCp;      // 直前の swap で入れ替わっていれば、その文字から切り替える
            if (smooth > 0f && t < smooth && nw != old) {
                o.cp = nw; o.cp2 = old; o.blend = Easing.smooth((float) (t / smooth));
            } else {
                o.cp = nw;
            }
        }
        @Override public void applyEnd(GlyphState o, int g, double d) {
            if (to != null && g >= 0) o.cp = next(g);
        }
    }

    /** 不透明度の変化。fadein は 0→1、fadeout は 1→0(終了後は to のまま)。 */
    private static final class Alpha implements TextEffect {
        private final float from, to;
        Alpha(EffectParams p, float defFrom, float defTo) {
            from = Mth.clamp(p.num("from", defFrom), 0f, 1f);
            to = Mth.clamp(p.num("to", defTo), 0f, 1f);
        }
        @Override public double defaultDuration() { return 1.0; }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            float pr = Easing.smooth((float) (d > 0 ? t / d : 1.0));
            o.alpha *= from + (to - from) * pr;
        }
        @Override public void applyEnd(GlyphState o, int g, double d) { o.alpha *= to; }
    }

    /** 点滅。speed=回/秒、duty=見えている割合、min=消えている間の不透明度、smooth=1 でなめらかに明滅。 */
    private static final class Blink implements TextEffect {
        private final double speed; private final float duty, min, phase; private final boolean smooth;
        Blink(EffectParams p) {
            speed = Math.max(0.05f, p.num("speed", 2f));
            duty = Mth.clamp(p.num("duty", 0.5f), 0f, 1f);
            min = Mth.clamp(p.num("min", 0f), 0f, 1f);
            phase = p.num("phase", 0f);
            smooth = p.flag("smooth", false);
        }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            double ph = t * speed + g * phase;
            ph -= Math.floor(ph);
            float k = smooth ? (float) (0.5 - 0.5 * Math.cos(TAU * ph)) : (ph < duty ? 1f : 0f);
            o.alpha *= min + (1f - min) * k;
        }
    }

    /** 文字の枠を飛び出して動く(終了後もその位置に残る)。fade で動きながら消える。 */
    private static final class Fly implements TextEffect {
        private final float dx, dy, fade; private final int ease;
        Fly(EffectParams p) {
            dx = p.num("dx", 80f); dy = p.num("dy", 0f);
            fade = Mth.clamp(p.num("fade", 0f), 0f, 1f);
            String e = p.str("ease", "smooth");
            ease = "in".equals(e) ? 1 : "out".equals(e) ? 2 : "linear".equals(e) ? 3 : 0;
        }
        @Override public double defaultDuration() { return 1.5; }
        private float prog(double t, double d) {
            float x = (float) (d > 0 ? Math.min(1.0, t / d) : 1.0);
            return switch (ease) {
                case 1 -> x * x;
                case 2 -> 1f - (1f - x) * (1f - x);
                case 3 -> x;
                default -> Easing.smooth(x);
            };
        }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            float pr = prog(t, d);
            o.dx += dx * pr; o.dy += dy * pr;
            if (fade > 0f) o.alpha *= 1f - fade * pr;
        }
        @Override public void applyEnd(GlyphState o, int g, double d) {
            o.dx += dx; o.dy += dy;
            if (fade > 0f) o.alpha *= 1f - fade;
        }
    }

    /**
     * 文字が細かい破片に分かれて散らばり、元に戻る。hold=散らばりきった状態で止まる割合。back=0 なら戻らない。
     * fall(px)を指定すると、破片が下へ落ちていく(fade=1, back=0 と組み合わせると、落ちながら消える)。
     */
    private static final class Shatter implements TextEffect {
        private final float spread, fade, fall, hold; private final int grid; private final boolean back;
        Shatter(EffectParams p) {
            spread = Mth.clamp(p.num("spread", 60f), 0f, 1000f);
            fall = Mth.clamp(p.num("fall", 0f), 0f, 5000f);
            fade = Mth.clamp(p.num("fade", 0f), 0f, 1f);
            hold = Mth.clamp(p.num("hold", 0.2f), 0f, 0.8f);
            grid = Mth.clamp((int) p.num("grid", 6f), 2, 10);
            back = p.flag("back", true);
        }
        @Override public double defaultDuration() { return 2.0; }
        private void put(GlyphState o, int g, float amount) {
            if (amount <= 0f) return;
            o.shatter = Math.max(o.shatter, amount);
            o.shatterSpread = spread; o.shatterFade = fade; o.shatterFall = fall; o.shatterGrid = grid; o.shatterSeed = g * 31 + 7;
        }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            float x = (float) (d > 0 ? Math.min(1.0, t / d) : 1.0);
            float amt;
            if (!back) {
                amt = Easing.smooth(x);
            } else {
                float leg = (1f - hold) * 0.5f;
                if (leg <= 0f) amt = 1f;
                else if (x < leg) amt = Easing.smooth(x / leg);
                else if (x < leg + hold) amt = 1f;
                else amt = Easing.smooth((1f - x) / leg);
            }
            put(o, g, amt);
        }
        @Override public void applyEnd(GlyphState o, int g, double d) { if (!back) put(o, g, 1f); }
    }

    /** 縁取りの色の変化。from が none なら、縁取りがだんだん現れる(to が none なら消える)。終了後は to が残る。 */
    private static final class OutlineFx implements TextEffect {
        private final int from, to; private final float width;
        OutlineFx(EffectParams p) {
            from = Fade.code(p, "from"); to = Fade.code(p, "to");
            width = p.has("width") ? Mth.clamp(p.num("width", GlyphState.DEFAULT_OUTLINE_WIDTH), 0.1f, 2f) : -1f;
        }
        @Override public double defaultDuration() { return 1.0; }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            float pr = Easing.smooth((float) (d > 0 ? t / d : 1.0));
            if (width > 0f) o.outlineWidth = width;
            if (from != -1 && to != -1) {
                o.outline = Fade.lerp(Fade.resolve(from, o.baseColor), Fade.resolve(to, o.baseColor), pr);
            } else if (to != -1) {
                o.outline = Fade.resolve(to, o.baseColor); o.outlineAlpha *= pr;
            } else if (from != -1) {
                o.outline = Fade.resolve(from, o.baseColor); o.outlineAlpha *= 1f - pr;
            }
        }
        @Override public void applyEnd(GlyphState o, int g, double d) {
            if (to != -1) o.outline = Fade.resolve(to, o.baseColor);
            else if (from != -1) o.outline = -1;
        }
    }

    private static final String GLITCH_NARROW = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789#$%&?";
    private static final String GLITCH_WIDE = "\u30a2\u30a4\u30a6\u30a8\u30aa\u30ab\u30ad\u30af\u30b1\u30b3\u30b5\u30b7\u30b9\u30bb\u30bd\u30bf\u30c1\u30c4\u30c6\u30c8\u30ca\u30cb\u30cc\u30cd\u30ce"
            + "\u65e5\u6708\u706b\u6c34\u6728\u91d1\u571f\u5f71\u5922\u5fc3\u6df1\u95c7";

    /** 文字が膨らんで戻る。amp=膨らみ量、speed=1秒あたりの回数、phase=文字ごとの時間差。shrink=1 なら縮む側にも振れる。 */
    private static final class Pulse implements TextEffect {
        private final double speed, amp, phase; private final boolean shrink;
        Pulse(EffectParams p) {
            speed = p.num("speed", 0.8f); amp = p.num("amp", 0.3f); phase = p.num("phase", 0.4f);
            shrink = p.flag("shrink", false);
        }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            double k = Math.sin(t * speed * TAU - g * phase);
            if (!shrink) k = Math.max(0.0, k);
            o.scale *= (float) (1.0 + amp * k);
        }
    }

    /**
     * ランダムな文字が、ランダムな瞬間だけ文字化けする。interval 秒ごとに各文字が chance の確率で、length 秒だけ、
     * speed 回/秒で別の文字に変わり続ける。
     */
    private static final class Glitch implements TextEffect {
        private final double interval, length, chance, speed; private final String pool; private final boolean continuous;
        Glitch(EffectParams p) {
            continuous = p.flag("continuous", p.flag("keep", false));
            interval = Math.max(0.1, p.num("interval", 1.6f));
            length = Math.max(0.05, Math.min(interval, p.num("length", 0.25f)));
            chance = Math.max(0.0, Math.min(1.0, p.num("chance", 0.2f)));
            speed = Math.max(1.0, p.num("speed", 20f));
            pool = p.str("pool", "auto");
        }
        @Override public double defaultDuration() { return Double.POSITIVE_INFINITY; }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            int orig = o.origCp;
            if (orig <= 32 || Character.isWhitespace(orig)) return;
            double local = RandomGate.window(g, continuous ? o.clock : t, interval, chance, length);
            if (local < 0) return;
            long h = RandomGate.mix((long) (local * speed) * 1031L + g * 31L + 5L);
            String set = switch (pool == null ? "auto" : pool) {
                case "latin" -> LATIN;
                case "digit", "digits" -> DIGIT;
                case "kana" -> KANA;
                case "kanji" -> KANJI;
                default -> orig < 128 ? GLITCH_NARROW : GLITCH_WIDE;
            };
            o.cp = set.charAt((int) Math.floorMod(h, (long) set.length()));
        }
    }

    /** 何もしない(順次再生の間に待ち時間を入れる)。 */
    private static final class Wait implements TextEffect {
        @Override public double defaultDuration() { return 1.0; }
        @Override public void apply(GlyphState o, int g, double t, double d) {}
    }

    /** 上下。bob=全文字同位相、wave=文字ごとに位相がずれる。speed=Hz, amp=px。 */
    private static final class Bob implements TextEffect {
        private final double hz; private final float amp, phase, soft; private final int dir;
        Bob(EffectParams p, float defPhase, float defAmp) {
            hz = p.num("speed", 1f); amp = p.num("amp", defAmp); phase = p.num("phase", defPhase); soft = p.num("soft", 0.15f);
            String d = p.str("dir", "both");
            dir = "up".equals(d) ? -1 : "down".equals(d) ? 1 : 0;
        }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            double a = TAU * hz * t + g * phase;
            // dir=up / down は、元の位置と片側(amp まで)の間を往復する
            double move = dir == 0 ? Math.sin(a) : dir * (0.5 - 0.5 * Math.cos(a));
            o.dy += (float) (move * amp * Easing.envelope(t, d, soft));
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
        private static final int LIGHTER = -2, DARKER = -3;     // 元の色を基準にする指定
        Fade(EffectParams p) { from = code(p, "from"); to = code(p, "to"); }
        private static int code(EffectParams p, String key) {
            String v = p.str(key, null);
            if ("lighter".equals(v)) return LIGHTER;
            if ("darker".equals(v)) return DARKER;
            return p.color(key, -1);
        }
        private static int resolve(int color, int base) {
            if (color == LIGHTER) return lerp(base, 0xFFFFFF, 0.5f);
            if (color == DARKER) return lerp(base, 0x000000, 0.5f);
            return color < 0 ? base : color;
        }
        @Override public double defaultDuration() { return 1.0; }
        @Override public void apply(GlyphState o, int g, double t, double d) {
            float pr = Easing.smooth((float) (d > 0 ? t / d : 1.0));
            o.color = lerp(resolve(from, o.baseColor), resolve(to, o.baseColor), pr);
        }
        @Override public void applyEnd(GlyphState o, int g, double d) { o.color = to == -1 ? -1 : resolve(to, o.baseColor); }
        static int lerp(int a, int b, float t) {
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
