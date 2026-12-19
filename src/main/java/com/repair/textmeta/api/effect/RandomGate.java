package com.repair.textmeta.api.effect;

/**
 * どの演出にも付けられる「ランダムな文字だけ・ランダムなタイミングだけ」の指定。
 * 演出のパラメータに random=確率 を足すと有効になる(every=判定の間隔(秒)、lasts=1回の長さ(秒))。
 *   例: spin(turns=1,random=0.15,every=1.2,lasts=0.6)  … 1.2秒ごとに、各文字が15%の確率で0.6秒だけ1回転する
 * continuous=1(keep=1)を付けると、判定を実時間で行い、繰り返し(クールタイム)のたびに巻き戻らない。
 *   色の変化などと組み合わせて繰り返すとき、毎回同じ文字が選ばれ続けるのを避けられる。
 * 各文字・各区間ごとに「やるかどうか」と「区間内のどこで始めるか」を決め、始まったら内側の演出へ
 * 0〜lasts の時間を渡す(終了後は何も残さず元に戻る)。乱数は文字の位置と区間番号から決まるので、フレームが変わってもちらつかない。
 */
final class RandomGate implements TextEffect {
    private final TextEffect inner;
    private final double chance, every, lasts;
    private final boolean continuous;

    RandomGate(TextEffect inner, EffectParams p) {
        this.inner = inner;
        chance = Math.max(0f, Math.min(1f, p.num("random", 0.15f)));
        every = Math.max(0.1f, p.num("every", 1.5f));
        lasts = Math.max(0.05, Math.min(every, p.num("lasts", 0.5f)));
        continuous = p.flag("continuous", p.flag("keep", false));
    }

    @Override public double defaultDuration() { return Double.POSITIVE_INFINITY; }

    @Override
    public void apply(GlyphState o, int g, double t, double d) {
        double local = window(g, continuous ? o.clock : t, every, chance, lasts);
        if (local >= 0) inner.apply(o, g, local, lasts);
    }

    /** 64bit の攪拌(splitmix64)。 */
    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /**
     * 文字 g が時刻 t にランダム発動の窓の中にいれば、窓の先頭からの経過秒を返す。いなければ -1。
     * @param every 判定の間隔  @param chance 各区間で発動する確率  @param lasts 発動の長さ(every 以下)
     */
    static double window(int g, double t, double every, double chance, double lasts) {
        if (t < 0) return -1;
        long bucket = (long) Math.floor(t / every);
        long h = mix(bucket * 1031L + g * 7919L + 17L);
        if ((h & 0xFFFF) / 65536.0 >= chance) return -1;
        double start = ((h >>> 16) & 0xFFFF) / 65536.0 * (every - lasts);
        double local = t - bucket * every - start;
        return local >= 0 && local <= lasts ? local : -1;
    }
}
