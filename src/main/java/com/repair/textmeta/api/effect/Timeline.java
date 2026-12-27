package com.repair.textmeta.api.effect;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 演出スケジュール。fx 文字列の書式:
 *   ステップ  := 名前 | 名前(key=value,key=value)
 *   順次      := 空白 または >  で区切る        例: fade(to=blue) bob(time=1) spin(turns=2)
 *   同時      := +  で区切る(同じ開始時刻)     例: bob(time=2)+rainbow(time=2)
 * 1周期の長さ + cooldown(乱数範囲可: 10~20) ごとに繰り返す。repeat=N で回数制限。
 * 再生状態(アンカー)を持つので描画スレッドでのみ evaluate すること。
 * 1.5秒以上描画されなかった場合は次に表示された時点で最初から再生し直す。
 */
public final class Timeline {
    private static final int MAX_STEPS = 16;
    private static final double REANCHOR_GAP = 1.5;

    private record Step(TextEffect effect, double start, double duration) {}

    private final Step[] steps;
    private final double total;
    private final float cdMin, cdMax, stagger, delay;
    private final int repeat, seed;

    private double anchor = Double.NaN, lastSeen = -1e9;
    private int cycle;
    private double cycleStart;

    private Timeline(Step[] steps, double total, float cdMin, float cdMax, float stagger, float delay, int repeat, int seed) {
        this.steps = steps; this.total = total; this.cdMin = cdMin; this.cdMax = cdMax;
        this.stagger = stagger; this.delay = delay; this.repeat = repeat; this.seed = seed;
    }

    @Nullable
    public static Timeline compile(String spec, Map<String, String> globals, float cdMin, float cdMax,
                                   float stagger, float delay, int repeat) {
        List<Step> steps = new ArrayList<>();
        List<String> groups = splitTop(spec, true);
        double cursor = 0;
        boolean infinite = false;
        for (int g = 0; g < groups.size() && steps.size() < MAX_STEPS; g++) {
            boolean last = g == groups.size() - 1;
            double groupLen = 0;
            boolean groupInfinite = false;
            for (String token : splitTop(groups.get(g), false)) {
                if (steps.size() >= MAX_STEPS) break;
                Object[] built = build(token, globals, null);
                if (built == null) continue;
                TextEffect effect = (TextEffect) built[0];
                double d = (Double) built[1];
                if (Double.isInfinite(d)) {
                    if (last) groupInfinite = true; else d = 1.0;   // 途中の無限ステップは1秒に丸める
                }
                steps.add(new Step(effect, cursor, d));
                groupLen = Math.max(groupLen, d);
            }
            if (groupInfinite) { infinite = true; break; }
            cursor += groupLen;
        }
        if (steps.isEmpty()) return null;
        double total = infinite ? Double.POSITIVE_INFINITY : Math.max(cursor, 0.05);
        return new Timeline(steps.toArray(new Step[0]), total, cdMin, cdMax, stagger, delay, repeat, spec.hashCode());
    }

    @Nullable
    private static Object[] build(String token, Map<String, String> globals, @Nullable List<String> unknown) {
        String name = token;
        Map<String, String> merged = new HashMap<>(globals);
        List<String> written = new ArrayList<>();             // かっこ内に書かれた引数
        int p = token.indexOf('(');
        if (p >= 0) {
            if (!token.endsWith(")")) return null;
            name = token.substring(0, p);
            for (String part : token.substring(p + 1, token.length() - 1).split(",")) {
                int eq = part.indexOf('=');
                if (eq > 0 && merged.size() < 24) {
                    String key = part.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                    merged.put(key, part.substring(eq + 1).trim());
                    written.add(key);
                }
            }
        }
        name = name.trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty()) return null;
        // "bob.dir=up" のような指定は、かっこ内の値より優先する(引き継いだ演出の一部だけを変える)
        String prefix = name + ".";
        for (Map.Entry<String, String> e : globals.entrySet()) {
            if (e.getKey().startsWith(prefix)) merged.put(e.getKey().substring(prefix.length()), e.getValue());
        }
        ResourceLocation id = ResourceLocation.tryParse(name.indexOf(':') < 0 ? "textmeta:" + name : name);
        if (id == null) return null;
        TextEffectFactory factory = TextEffects.factory(id);
        if (factory == null) return null;
        EffectParams params = new EffectParams(merged);
        TextEffect effect = factory.create(params);
        if (params.has("random")) effect = new RandomGate(effect, params);   // どの演出も「ランダムな文字だけ」にできる
        double d = params.has("time") ? Math.max(0.05, params.num("time", 1f)) : effect.defaultDuration();
        if (!Double.isInfinite(d)) d = Math.max(0.05, d);
        // 他の mod の演出は、引数を後から読むことがあるので調べない
        if (unknown != null && id.getNamespace().equals("textmeta")) {
            for (String key : written) if (!params.wasRead(key)) unknown.add(name + "(" + key + "=)");
        }
        return new Object[]{effect, d};
    }

    /** 組み込みの演出に指定された、使われない引数(誤記の可能性)。読み込み時の警告用。 */
    public static List<String> unknownParams(String spec) {
        List<String> unknown = new ArrayList<>();
        for (String group : splitTop(spec, true)) {
            for (String token : splitTop(group, false)) build(token, Map.of(), unknown);
        }
        return unknown;
    }

    private static List<String> splitTop(String s, boolean sequential) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int depth = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') depth++;
            else if (c == ')') depth = Math.max(0, depth - 1);
            boolean sep = depth == 0 && (sequential ? (c == ' ' || c == '>' || c == '\t') : c == '+');
            if (sep) {
                if (cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); }
            } else {
                cur.append(c);
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    /** 次の表示で最初から再生し直す。 */
    public void restart() { anchor = Double.NaN; }

    private double cooldown(int k) {
        if (cdMax <= cdMin) return cdMin;
        int h = seed * 0x9E3779B1 ^ k * 0x85EBCA6B;
        h ^= h >>> 15; h *= 0x2C1B3C6D; h ^= h >>> 12;
        return cdMin + (cdMax - cdMin) * ((h >>> 8) / (float) (1 << 24));
    }

    private double cycleLen(int k) { return total + cooldown(k); }

    /** @param now 秒(単調増加) */
    public void evaluate(GlyphState out, int glyph, double now) {
        out.clock = now;
        if (Double.isNaN(anchor) || now - lastSeen > REANCHOR_GAP) {
            anchor = now; cycle = 0; cycleStart = 0;
        }
        lastSeen = now;
        double t = now - anchor - delay - glyph * (double) stagger;
        if (t < 0) return;

        double local;
        if (Double.isInfinite(total)) {
            local = t;
        } else {
            if (t < cycleStart) {
                while (cycle > 0 && t < cycleStart) { cycle--; cycleStart -= cycleLen(cycle); }
                if (t < cycleStart) { cycle = 0; cycleStart = 0; }
            }
            double len = cycleLen(cycle);
            int guard = 0;
            while (t >= cycleStart + len && guard++ < 100_000) {
                cycleStart += len; cycle++; len = cycleLen(cycle);
            }
            if (repeat > 0 && cycle >= repeat) { applyAllEnds(out, glyph); return; }
            local = t - cycleStart;
            if (local >= total) { applyAllEnds(out, glyph); return; }   // クールタイム中は最終状態を保持
        }
        for (Step s : steps) {
            double end = s.start() + s.duration();
            if (local >= end) s.effect().applyEnd(out, glyph, s.duration());
            else if (local >= s.start()) s.effect().apply(out, glyph, local - s.start(), s.duration());
        }
    }

    private void applyAllEnds(GlyphState out, int glyph) {
        for (Step s : steps) s.effect().applyEnd(out, glyph, s.duration());
    }
}
