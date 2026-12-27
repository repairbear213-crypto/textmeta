package com.repair.textmeta.api;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * key_styles の "@copy:翻訳キー,追加の指定" を解決する。
 * 引き継ぎ先に * があれば、定義側のキーの * に一致した文字列を順に入れる。
 * 例: "item.minecraft.*_spawn_egg": "@copy:entity.minecraft.*"
 */
public final class KeyCopies {
    public static final String PREFIX = "@copy:";
    /** 引き継ぎをたどる回数の上限(循環した指定はここで打ち切る)。 */
    private static final int MAX_DEPTH = 8;

    /** 定義の元の記述と、ファイル単位の強さ(_intensity)。 */
    public record Def(String body, double intensity) {}

    private record Wild(String source, Pattern regex, Def def, int literal) {}

    private final Map<String, Def> defs;
    private final List<Wild> wilds = new ArrayList<>();
    private final List<String[]> exclusions;

    /** @param defs 定義順を保った Map。@param exclusions {除外パターン, 対象のワイルドカード(空なら全部)} */
    public KeyCopies(Map<String, Def> defs, List<String[]> exclusions) {
        this.defs = defs;
        this.exclusions = exclusions;
        defs.forEach((key, def) -> {
            if (!isWildcard(key)) return;
            int literal = 0;
            for (int i = 0; i < key.length(); i++) if (key.charAt(i) != '*' && key.charAt(i) != '?') literal++;
            wilds.add(new Wild(key, compile(key), def, literal));
        });
        wilds.sort((a, b) -> Integer.compare(a.literal(), b.literal()));   // 実行時と同じ優先順位(後ろほど優先)
    }

    public static boolean isCopy(String body) { return body.trim().startsWith(PREFIX); }

    public static boolean isWildcard(String key) { return key.indexOf('*') >= 0 || key.indexOf('?') >= 0; }

    /** 引き継ぎ先に * があり、一致したキーごとに解決する必要があるか。 */
    public static boolean needsCapture(String key, String body) {
        return isCopy(body) && isWildcard(key) && target(body).indexOf('*') >= 0;
    }

    private static String target(String body) {
        String s = body.trim().substring(PREFIX.length());
        int comma = s.indexOf(',');
        return (comma < 0 ? s : s.substring(0, comma)).trim();
    }

    private static String extra(String body) {
        int comma = body.indexOf(',');
        return comma < 0 ? "" : body.substring(comma + 1);
    }

    /**
     * 定義 defKey を、実際のキー actualKey に適用するときの記述。引き継ぎ先が無ければ null。
     * @return "@copy:" を展開した記述と、掛け合わせた強さ
     */
    @Nullable
    public Def resolve(String defKey, String actualKey) {
        Def d = defs.get(defKey);
        return d == null ? null : resolve(defKey, d, actualKey, 0);
    }

    @Nullable
    private Def resolve(String defKey, Def d, String actualKey, int depth) {
        if (!isCopy(d.body())) return d;
        if (depth >= MAX_DEPTH) return null;
        String target = target(d.body());
        if (target.indexOf('*') >= 0) {
            Matcher m = compile(defKey).matcher(actualKey);
            if (!m.matches()) return null;
            StringBuilder filled = new StringBuilder();
            int group = 1;
            for (int i = 0; i < target.length(); i++) {
                char ch = target.charAt(i);
                if (ch != '*') filled.append(ch);
                else if (group <= m.groupCount()) filled.append(m.group(group++));
                else return null;
            }
            target = filled.toString();
        }
        Def found = find(target, depth + 1);
        // * で引き継ぐ先にキーの指定が無ければ、分類の指定に従う(卵がモブの分類に従うなど)。実行時にだけ通る
        if (found == null && target(d.body()).indexOf('*') >= 0) found = findGroup(target, depth + 1);
        if (found == null) return null;
        String extra = extra(d.body());
        return new Def(extra.isBlank() ? found.body() : found.body() + "," + extra, d.intensity() * found.intensity());
    }

    @Nullable
    private Def find(String key, int depth) {
        Def exact = defs.get(key);
        if (exact != null) return resolve(key, exact, key, depth);
        for (int i = wilds.size() - 1; i >= 0; i--) {
            Wild w = wilds.get(i);
            if (!w.regex().matcher(key).matches() || excluded(w.source(), key)) continue;
            Def r = resolve(w.source(), w.def(), key, depth);
            if (r != null) return r;
        }
        return null;
    }

    @Nullable
    private Def findGroup(String key, int depth) {
        String selector = CategoryStyles.match(key);
        if (selector == null || excluded("", key)) return null;
        Def d = defs.get(selector);
        return d == null ? null : resolve(selector, d, key, depth);
    }

    private boolean excluded(String source, String key) {
        for (String[] e : exclusions) {
            String only = e.length > 1 && e[1] != null ? e[1].trim() : "";
            if ((only.isEmpty() || only.equals(source)) && compile(e[0]).matcher(key).matches()) return true;
        }
        return false;
    }

    /** * と ? を、それぞれ1つのグループにした正規表現。 */
    private static Pattern compile(String key) {
        StringBuilder re = new StringBuilder();
        int from = 0;
        for (int i = 0; i < key.length(); i++) {
            char ch = key.charAt(i);
            if (ch != '*' && ch != '?') continue;
            if (i > from) re.append(Pattern.quote(key.substring(from, i)));
            re.append(ch == '*' ? "(.*)" : "(.)");
            from = i + 1;
        }
        if (from < key.length()) re.append(Pattern.quote(key.substring(from)));
        return Pattern.compile(re.toString());
    }
}
