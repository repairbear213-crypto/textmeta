package com.repair.textmeta.api.effect;

public final class Easing {
    private Easing() {}

    /** smoothstep (なめらかな 0→1) */
    public static float smooth(float t) {
        t = t < 0f ? 0f : (t > 1f ? 1f : t);
        return t * t * (3f - 2f * t);
    }

    /** 有限ステップの開始/終了で振幅を滑らかに 0 に絞る包絡(ポップ防止)。 */
    public static double envelope(double t, double d, float soft) {
        if (Double.isInfinite(d) || soft <= 0f) return 1.0;
        double f = Math.min(soft, d * 0.5);
        if (f <= 0) return 1.0;
        return Math.min(smooth((float) (t / f)), smooth((float) ((d - t) / f)));
    }
}
