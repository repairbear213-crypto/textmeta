package com.repair.textmeta.api;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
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
    public record Rule(Pattern regex, int group, String style, boolean hasRange, double min, double max,
                       @Nullable Predicate<String> keys) {
        /** 翻訳キーの条件を持たないルール(翻訳キーを使わない文字が対象)。 */
        public Rule(Pattern regex, int group, String style, boolean hasRange, double min, double max) {
            this(regex, group, style, hasRange, min, max, null);
        }
    }

    private static final int MAX_TEXT = 512, MAX_SEGMENTS = 64;
    private static volatile List<Rule> rules = List.of();        // 条件なし
    private static volatile List<Rule> keyRules = List.of();     // 翻訳キーの条件あり
    private static final Map<String, List<Rule>> BY_KEY =
            CacheBuilder.newBuilder().maximumSize(8192).<String, List<Rule>>build().asMap();
    private static final Cache<String, Object> KEY_TEXT_CACHE = CacheBuilder.newBuilder().maximumSize(4096).build();
    private static final Cache<String, Object> CACHE = CacheBuilder.newBuilder().maximumSize(4096).build();
    private static final Object NONE = new Object();

    private TextRules() {}

    public static void set(List<Rule> list) {
        rules = list.stream().filter(r -> r.keys() == null).toList();
        keyRules = list.stream().filter(r -> r.keys() != null).toList();
        CACHE.invalidateAll();
        invalidateKeys();
    }

    /** タグの更新などで、翻訳キーの判定をやり直す。 */
    public static void invalidateKeys() {
        BY_KEY.clear();
        KEY_TEXT_CACHE.invalidateAll();
        TextMetaApi.invalidateResults();
    }

    /** この翻訳キーを条件にしたルールがあるか。 */
    static boolean hasKeyRules(String key) { return !keyRules.isEmpty() && !rulesFor(key).isEmpty(); }

    private static List<Rule> rulesFor(String key) {
        List<Rule> found = BY_KEY.get(key);
        if (found == null) {
            found = keyRules.stream().filter(r -> r.keys().test(key)).toList();
            BY_KEY.put(key, found);
        }
        return found;
    }

    /** 翻訳キー key の文の一部に、そのキーを条件にしたルールを適用する。当てはまらなければ null。 */
    @Nullable
    static String toMarkup(String text, String key) {
        if (text.isEmpty() || text.length() > MAX_TEXT) return null;
        List<Rule> rs = rulesFor(key);
        if (rs.isEmpty()) return null;
        String cacheKey = key + '\0' + text;
        Object c = KEY_TEXT_CACHE.getIfPresent(cacheKey);
        if (c != null) return c == NONE ? null : (String) c;
        String out = compute(text, rs);
        KEY_TEXT_CACHE.put(cacheKey, out == null ? NONE : out);
        return out;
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
