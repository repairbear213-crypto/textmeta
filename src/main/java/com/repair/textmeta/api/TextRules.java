package com.repair.textmeta.api;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 「文字の内容や数値」で演出を決めるルール(リソースパックの text_rules で定義)。翻訳キーを使わない文字(他の mod が組み立てた文字列、
 * 数値、書名など)に、正規表現に一致した部分へ演出を付ける。一致した部分は {{一致した部分}スタイル} と同じに扱われる。
 *
 * ルールは「リテラルの文字」にだけ働き、{{ を含む文字(マークアップ)には働かない。結果は文字列ごとに記憶するので、
 * 毎フレーム同じ文字を描くときの負荷は小さい。ルールが無ければ何もしない。
 */
public final class TextRules {
    /** @param group 演出を付ける正規表現のグループ(0 で一致全体)  @param min/max 一致した部分を数値として読んだときの範囲(hasRange のときだけ) */
    public record Rule(Pattern regex, int group, String style, boolean hasRange, double min, double max) {}

    private static final int MAX_TEXT = 512, MAX_SEGMENTS = 64;
    private static volatile List<Rule> rules = List.of();
    private static final Cache<String, Object> CACHE = CacheBuilder.newBuilder().maximumSize(4096).build();
    private static final Object NONE = new Object();

    private TextRules() {}

    public static void set(List<Rule> list) {
        rules = List.copyOf(list);
        CACHE.invalidateAll();
    }

    public static boolean isEmpty() { return rules.isEmpty(); }

    /** この文字にルールが1つでも当てはまるか。 */
    public static boolean matches(String text) { return toMarkup(text) != null; }

    /**
     * ルールを適用した結果を、マークアップの文字列にして返す(当てはまらなければ null)。
     * 元の文字の中の \ { } は、マークアップとして誤解されないようエスケープする。
     */
    @Nullable
    public static String toMarkup(String text) {
        List<Rule> rs = rules;
        if (rs.isEmpty() || text.isEmpty() || text.length() > MAX_TEXT) return null;
        Object c = CACHE.getIfPresent(text);
        if (c != null) return c == NONE ? null : (String) c;
        String out = compute(text, rs);
        CACHE.put(text, out == null ? NONE : out);
        return out;
    }

    private static String compute(String text, List<Rule> rs) {
        List<int[]> segs = new ArrayList<>();       // {start, end, ruleIndex}
        for (int ri = 0; ri < rs.size() && segs.size() < MAX_SEGMENTS; ri++) {
            Rule r = rs.get(ri);
            Matcher m = r.regex().matcher(text);
            while (m.find() && segs.size() < MAX_SEGMENTS) {
                if (r.group() > m.groupCount()) break;
                int s = m.start(r.group()), e = m.end(r.group());
                if (s < 0 || e <= s) continue;
                if (r.hasRange()) {
                    Double v = number(text.substring(s, e));
                    if (v == null || v < r.min() || v > r.max()) continue;
                }
                boolean overlap = false;
                for (int[] o : segs) if (s < o[1] && e > o[0]) { overlap = true; break; }   // 先に書いたルールが優先
                if (!overlap) segs.add(new int[]{s, e, ri});
            }
        }
        if (segs.isEmpty()) return null;
        segs.sort((a, b) -> Integer.compare(a[0], b[0]));
        StringBuilder sb = new StringBuilder(text.length() + 16 * segs.size());
        int pos = 0;
        for (int[] s : segs) {
            escape(sb, text, pos, s[0]);
            sb.append("{{");
            escape(sb, text, s[0], s[1]);
            sb.append('}').append(rs.get(s[2]).style()).append('}');
            pos = s[1];
        }
        escape(sb, text, pos, text.length());
        return sb.toString();
    }

    private static void escape(StringBuilder sb, String s, int from, int to) {
        for (int i = from; i < to; i++) {
            char c = s.charAt(i);
            if (c == '\\' || c == '{' || c == '}') sb.append('\\');
            sb.append(c);
        }
    }

    /** "1,234" "12.5" " 40 " などを数値として読む。読めなければ null。 */
    @Nullable
    static Double number(String s) {
        String t = s.trim().replace(",", "").replace("_", "");
        if (t.isEmpty() || t.length() > 18) return null;
        try { return Double.parseDouble(t); } catch (NumberFormatException e) { return null; }
    }
}
