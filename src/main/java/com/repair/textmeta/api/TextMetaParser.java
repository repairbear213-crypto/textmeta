package com.repair.textmeta.api;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * マークアップ  {{対象}key=value,key=value,flag}  の解釈。対象の中に別のグループを入れ子にできる:
 *   {{ {{ダイア}fx=wave}{{モンド}fx=spin}の剣 }ruby=最も使い慣れた剣}
 *  - 結果は「連続した文字列(Span)」の列。各 Span には、それに掛かるグループ(外側→内側)が layers に入る。
 *  - <指定>文字</> の書き方も同じ結果になる。"[1-3].fx=wave" で、対象の一部の文字だけに指定できる。
 *  - 値に , } 空白を含める場合は "..." で囲む。 \ は次の1文字をエスケープ。
 *  - 不正な記述(閉じ括弧なし等)は例外にせず通常文字として扱う。
 *  - 上限: 入力32767文字 / 1グループ1024文字 / 入れ子6段 / 1024スパン / 走査回数の総予算(悪意ある入力でも O(n) に近い)。
 */
public final class TextMetaParser {
    /** layers は解析結果として内部で構築される(外側→内側)。呼び出し側は変更しないこと。 */
    public record Span(String text, List<TextMeta> layers) {}

    private static final int MAX_INPUT = 32_767, MAX_GROUP = 2048, MAX_SPANS = 1024, MAX_DEPTH = 6, BUDGET = 200_000;
    private static final int MAX_TAGS = 128, MAX_OPEN = 32, MAX_RANGES = 16;
    private static final Pattern RANGE = Pattern.compile("\\[(-?[0-9]{1,4})(?:-(-?[0-9]{1,4}))?](?:\\.(.+))?");

    private static final class Ctx {
        final String src;
        int budget = BUDGET;
        boolean resolve = true;      // metadata_key を解決するか(定義自身の解釈では false)
        Ctx(String src) { this.src = src; }
    }

    private record Group(List<Span> leaves, int end) {}

    private TextMetaParser() {}

    public static List<Span> parse(String src) { return parse(src, true); }

    private static List<Span> parse(String src, boolean resolve) {
        List<Span> out = new ArrayList<>();
        int n = src.length();
        if (n > MAX_INPUT) { out.add(new Span(src, new ArrayList<>())); return out; }
        if (src.contains("</")) {
            List<Pair> pairs = matchTags(src);
            if (!pairs.isEmpty()) return parseTags(src, pairs, resolve);
        }
        parseSegment(src, resolve, out);
        return out;
    }

    /** {{ }} の書き方の解釈(<> を含まない部分)。 */
    private static void parseSegment(String src, boolean resolve, List<Span> out) {
        int n = src.length();
        Ctx ctx = new Ctx(src);
        ctx.resolve = resolve;
        StringBuilder plain = new StringBuilder();
        int i = 0;
        while (i < n) {
            char c = src.charAt(i);
            if (c == '\\' && i + 1 < n) { plain.append(src.charAt(i + 1)); i += 2; continue; }
            if (c == '{' && i + 1 < n && src.charAt(i + 1) == '{' && out.size() < MAX_SPANS && ctx.budget > 0) {
                Group g = readGroup(ctx, i + 2, Math.min(n, i + 2 + MAX_GROUP), 0);
                if (g != null) {
                    if (plain.length() > 0) { out.add(new Span(plain.toString(), new ArrayList<>())); plain.setLength(0); }
                    out.addAll(g.leaves());
                    i = g.end();
                    continue;
                }
            }
            plain.append(c);
            i++;
        }
        if (plain.length() > 0) out.add(new Span(plain.toString(), new ArrayList<>()));
    }

    /**
     * 先頭から「閉じたマークアップとして完結している」部分の長さ。閉じていない {{ が見つかった位置で止まる
     * (入力途中とみなして、それ以降は無視するため)。看板の入力幅の判定などに使う。
     */
    public static int completeLength(String src) {
        int n = src.length();
        if (n > MAX_INPUT) return n;
        Ctx ctx = new Ctx(src);
        int i = 0;
        while (i < n) {
            char c = src.charAt(i);
            if (c == '\\' && i + 1 < n) { i += 2; continue; }
            if (c == '{' && i + 1 < n && src.charAt(i + 1) == '{') {
                if (ctx.budget <= 0) return i;
                Group g = readGroup(ctx, i + 2, Math.min(n, i + 2 + MAX_GROUP), 0);
                if (g == null) return i;
                i = g.end();
                continue;
            }
            i++;
        }
        return n;
    }

    /** マークアップを解釈したあとに画面へ見える文字だけを連結したもの(入力途中の末尾は含めない)。 */
    public static String visibleText(String src) {
        String head = src.substring(0, completeLength(src));
        StringBuilder sb = new StringBuilder(head.length());
        for (Span s : parse(head)) sb.append(s.text());
        return sb.toString();
    }

    /**
     * 入力欄の幅の判定に使う、見える文字の見積もり。{@link #visibleText} に加えて、
     * まだ閉じていない開始タグと、入力途中のタグも数えない。
     */
    public static String typingText(String src) {
        String v = visibleText(src);
        if (v.indexOf('<') < 0) return v;
        StringBuilder out = new StringBuilder(v.length());
        int i = 0;
        while (i < v.length()) {
            if (v.charAt(i) == '<') {
                boolean closing = i + 1 < v.length() && v.charAt(i + 1) == '/';
                int end = v.indexOf('>', i);
                Tag t = closing ? null : readTag(v, i);
                if (t != null) { i = t.end(); continue; }
                if (closing && end >= 0) { i = end + 1; continue; }
                if (end < 0 && (closing || typingTag(v.substring(i + 1)))) break;
            }
            out.append(v.charAt(i++));
        }
        return out.toString();
    }

    /** '<' の後ろが、タグを打っている途中に見えるか。 */
    private static boolean typingTag(String tail) {
        int e = 0;
        while (e < tail.length() && tail.charAt(e) != '=' && tail.charAt(e) != ',') e++;
        String name = tail.substring(0, e).trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty() || name.startsWith("[") || name.startsWith("#")) return true;
        if (e < tail.length()) return tagName(tail) != null;
        for (String key : TAG_KEYS) if (key.startsWith(name)) return true;
        return tagName(name) != null;
    }

    /** "fx=wave,color=gold" のようなメタデータ部分だけを解釈(metadata_key の定義用。参照は解決しない)。 */
    @Nullable
    public static TextMeta parseMeta(String body) { return parseMeta(body, false); }

    /** @param resolve true なら metadata_key を登録済みの定義で解決する(翻訳キー定義が名前付きスタイルを参照する場合など)。 */
    @Nullable
    public static TextMeta parseMeta(String body, boolean resolve) {
        for (Span s : parse("{{x}" + body + "}", resolve)) {
            if (!s.layers().isEmpty()) return s.layers().get(0).withBase(null).withoutStyleKey();
        }
        return null;
    }

    @Nullable
    private static Group readGroup(Ctx c, int start, int limit, int depth) {
        if (depth >= MAX_DEPTH) return null;
        String src = c.src;
        List<Span> leaves = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        int i = start;
        while (true) {                                           // 対象部分(入れ子可)
            if (i >= limit || --c.budget < 0) return null;
            char ch = src.charAt(i);
            if (ch == '\\' && i + 1 < limit) { text.append(src.charAt(i + 1)); i += 2; continue; }
            if (ch == '}') { i++; break; }
            if (ch == '{' && i + 1 < limit && src.charAt(i + 1) == '{') {
                Group g = readGroup(c, i + 2, limit, depth + 1);
                if (g != null) {
                    if (text.length() > 0) { leaves.add(new Span(text.toString(), new ArrayList<>())); text.setLength(0); }
                    leaves.addAll(g.leaves());
                    i = g.end();
                    continue;
                }
            }
            text.append(ch);
            i++;
        }
        if (text.length() > 0) leaves.add(new Span(text.toString(), new ArrayList<>()));
        if (leaves.isEmpty() || leaves.size() > MAX_SPANS) return null;

        TextMeta.Builder b = new TextMeta.Builder();
        List<Range> ranges = new ArrayList<>();
        i = readMeta(c, i, limit, '}', b, ranges);                // メタデータ部分
        if (i < 0) return null;

        StringBuilder base = new StringBuilder();                 // ルビを振る範囲全体の文字列(入れ子の中身を含む)
        for (Span s : leaves) base.append(s.text());
        b.base(base.toString());
        TextMeta m = b.build();
        if (c.resolve) m = StyleRegistry.resolve(m);
        applyRanges(leaves, null, 0, leaves.size(), ranges, c.resolve);    // 範囲の指定はグループの内側
        if (!m.isEmpty()) {
            for (Span s : leaves) s.layers().add(0, m);           // 外側のグループほど先頭
        }
        return new Group(leaves, i);
    }

    private static int readMeta(Ctx c, int i, int limit, char close, TextMeta.Builder b, List<Range> ranges) {
        String src = c.src;
        while (true) {                                           // メタデータ部分
            if (--c.budget < 0) return -1;
            while (i < limit && src.charAt(i) == ' ') i++;
            if (i >= limit) return -1;
            char ch = src.charAt(i);
            if (ch == close) { return i + 1; }
            if (ch == ',') { i++; continue; }

            int ks = i;
            while (i < limit) { char k = src.charAt(i); if (k == '=' || k == ',' || k == close) break; i++; }
            if (i >= limit) return -1;
            String key = src.substring(ks, i).trim();
            String value = null;
            if (src.charAt(i) == '=') {
                i++;
                while (i < limit && src.charAt(i) == ' ') i++;
                if (i >= limit) return -1;
                if (src.charAt(i) == '"') {
                    i++;
                    StringBuilder v = new StringBuilder();
                    while (true) {
                        if (i >= limit || --c.budget < 0) return -1;
                        char q = src.charAt(i);
                        if (q == '\\' && i + 1 < limit) { v.append(src.charAt(i + 1)); i += 2; continue; }
                        if (q == '"') { i++; break; }
                        v.append(q);
                        i++;
                    }
                    value = v.toString();
                } else {
                    int vs = i, paren = 0;
                    // 括弧の中のカンマは区切りにしない: fx=fade(from=none,to=red,time=1) をクォートなしで書ける
                    while (i < limit) {
                        char v = src.charAt(i);
                        if (v == '(') paren++;
                        else if (v == ')') { if (paren > 0) paren--; }
                        else if ((v == close && (close == '}' || paren == 0)) || (v == ',' && paren == 0)) break;
                        i++;
                    }
                    if (i >= limit) return -1;
                    value = src.substring(vs, i).trim();
                }
            }
            Matcher range = key.startsWith("[") ? RANGE.matcher(key) : null;
            if (range != null && range.matches() && range.group(3) != null) {        // "[1-3].fx=wave": 文字の範囲だけの指定
                int from = Integer.parseInt(range.group(1));
                int to = range.group(2) == null ? from : Integer.parseInt(range.group(2));
                Range target = null;
                for (Range r : ranges) if (r.from() == from && r.to() == to) target = r;
                if (target == null) {
                    if (ranges.size() >= MAX_RANGES) continue;
                    ranges.add(target = new Range(from, to, new TextMeta.Builder()));
                }
                target.builder().set(range.group(3), value);
            } else if (!key.isEmpty()) b.set(key, value);
        }
    }

    // ---------------------------------------------------------------- 文字の範囲指定

    private record Range(int from, int to, TextMeta.Builder builder) {}

    /**
     * spans の [start, end) を1つの文章とみなし、範囲(1から数える。負の値は末尾から)の文字に指定を重ねる。
     * 範囲の境目で Span を分ける。後に書いた範囲ほど内側(優先)になる。
     * @return 分けたことで増えた Span の数
     */
    private static int applyRanges(List<Span> spans, @Nullable List<Integer> at, int start, int end,
                                   List<Range> ranges, boolean resolve) {
        int added = 0;
        for (int k = ranges.size() - 1; k >= 0; k--) {
            Range r = ranges.get(k);
            StringBuilder all = new StringBuilder();
            for (int i = start; i < end + added; i++) all.append(spans.get(i).text());
            int total = all.codePointCount(0, all.length());
            int from = r.from() < 0 ? total + r.from() + 1 : r.from();
            int to = r.to() < 0 ? total + r.to() + 1 : r.to();
            from = Math.max(from, 1);
            to = Math.min(to, total);
            if (from > to) continue;
            r.builder().base(all.substring(all.offsetByCodePoints(0, from - 1), all.offsetByCodePoints(0, to)));
            TextMeta m = r.builder().build();
            if (resolve) m = StyleRegistry.resolve(m);
            if (m.isEmpty()) continue;
            int offset = 0;
            for (int i = start; i < end + added && spans.size() < MAX_SPANS; i++) {
                Span span = spans.get(i);
                String text = span.text();
                int length = text.codePointCount(0, text.length());
                int a = Math.max(from - 1 - offset, 0), z = Math.min(to - offset, length);
                offset += length;
                if (a >= z) continue;
                int ca = text.offsetByCodePoints(0, a), cz = text.offsetByCodePoints(0, z);
                if (ca > 0) {
                    if (at != null) at.add(i, at.get(i));                  // 分けた分も元の位置を引き継ぐ
                    spans.add(i++, new Span(text.substring(0, ca), new ArrayList<>(span.layers())));
                    added++;
                }
                List<TextMeta> layers = new ArrayList<>(span.layers());
                layers.add(0, m);
                spans.set(i, new Span(text.substring(ca, cz), layers));
                if (cz < text.length()) {
                    if (at != null) at.add(i, at.get(i));
                    spans.add(++i, new Span(text.substring(cz), new ArrayList<>(span.layers())));
                    added++;
                }
            }
        }
        return added;
    }

    // ---------------------------------------------------------------- <指定>文字</> の書き方

    private record Tag(int start, int end, String name) {}
    private record Pair(Tag open, int closeStart, int closeEnd) {}

    /** タグとして認める指定名。これ以外(と定義済みのスタイル名・#色・範囲指定以外)の <...> は、ただの文字。 */
    private static final Set<String> TAG_KEYS = Set.of("color", "colour", "bold", "italic", "underline", "underlined",
            "strike", "strikethrough", "obfuscated", "format", "font", "font_family", "size", "font_size", "ruby", "rubi",
            "ruby_size", "opacity", "alpha", "outline", "outline_width", "blur", "sup", "sub", "emphasis", "link", "fx",
            "fx_add", "intensity", "force_color", "cooldown", "stagger", "delay", "repeat", "once", "metadata_key",
            "style", "mk");

    /** {{ }} か、対応の取れた <指定>…</> を含むか。 */
    public static boolean hasMarkup(String s) {
        if (s.contains("{{")) return true;
        return s.contains("</") && s.length() <= MAX_INPUT && !matchTags(s).isEmpty();
    }

    /** 対応する閉じ記号があるタグの組(開始位置の順)。{{ }} の中は調べない。 */
    private static List<Pair> matchTags(String src) {
        int n = src.length();
        List<Pair> pairs = new ArrayList<>();
        List<Tag> open = new ArrayList<>();
        Ctx ctx = new Ctx(src);
        ctx.resolve = false;
        int i = 0;
        while (i < n && pairs.size() < MAX_TAGS) {
            char ch = src.charAt(i);
            if (ch == '\\') { i += 2; continue; }
            if (ch == '{' && i + 1 < n && src.charAt(i + 1) == '{' && ctx.budget > 0) {
                Group g = readGroup(ctx, i + 2, Math.min(n, i + 2 + MAX_GROUP), 0);
                if (g != null) { i = g.end(); continue; }
            }
            if (ch == '<' && i + 1 < n && src.charAt(i + 1) == '/') {
                int j = i + 2;
                while (j < n && j - i < 80 && src.charAt(j) != '>' && src.charAt(j) != '<') j++;
                if (j < n && src.charAt(j) == '>') {
                    String name = src.substring(i + 2, j).trim().toLowerCase(Locale.ROOT);
                    for (int k = open.size() - 1; k >= 0; k--) {        // 名前が無ければ直前、あれば同じ名前の直近を閉じる
                        if (name.isEmpty() || open.get(k).name().equals(name)) {
                            pairs.add(new Pair(open.remove(k), i, j + 1));
                            i = j;
                            break;
                        }
                    }
                }
            } else if (ch == '<' && open.size() < MAX_OPEN) {
                Tag t = readTag(src, i);
                if (t != null) { open.add(t); i = t.end(); continue; }
            }
            i++;
        }
        pairs.sort((a, b) -> Integer.compare(a.open().start(), b.open().start()));
        return pairs;
    }

    /** start の '<' から始まる開始タグ。タグでなければ null。 */
    @Nullable
    private static Tag readTag(String src, int start) {
        int n = Math.min(src.length(), start + MAX_GROUP), paren = 0;
        boolean quoted = false;
        for (int i = start + 1; i < n; i++) {
            char ch = src.charAt(i);
            if (ch == '\\') { i++; continue; }
            if (quoted) { quoted = ch != '"'; continue; }
            if (ch == '"') quoted = true;
            else if (ch == '(') paren++;
            else if (ch == ')') paren--;
            else if (ch == '<') return null;
            else if (ch == '>' && paren <= 0) {
                String name = tagName(src.substring(start + 1, i));
                return name == null ? null : new Tag(start, i + 1, name);
            }
        }
        return null;
    }

    /** 中身の先頭の指定名。知らない名前なら null(ただの文字として扱う)。 */
    @Nullable
    private static String tagName(String body) {
        int e = 0;
        while (e < body.length() && body.charAt(e) != '=' && body.charAt(e) != ',') e++;
        String first = body.substring(0, e).trim().toLowerCase(Locale.ROOT);
        if (first.isEmpty()) return null;
        if (first.startsWith("[")) return RANGE.matcher(first).matches() ? first : null;
        if (TAG_KEYS.contains(first)) return first;
        if (e < body.length() && body.charAt(e) == '=') return null;
        if (first.startsWith("#")) return first.matches("#[0-9a-f]{6}") ? first : null;
        String style = StyleRegistry.normalize(first);
        return style != null && StyleRegistry.get(style) != null ? first : null;
    }

    /** タグを解釈する。{{ }} の入れ子と同じく、外側の指定ほど layers の先頭になる。 */
    private static List<Span> parseTags(String src, List<Pair> pairs, boolean resolve) {
        List<int[]> marks = new ArrayList<>();                      // タグそのものの範囲
        for (Pair p : pairs) {
            marks.add(new int[]{p.open().start(), p.open().end()});
            marks.add(new int[]{p.closeStart(), p.closeEnd()});
        }
        marks.sort((a, b) -> Integer.compare(a[0], b[0]));
        List<Span> spans = new ArrayList<>();
        List<Integer> at = new ArrayList<>();                       // 各 Span の元の位置
        int last = 0;
        for (int k = 0; k <= marks.size(); k++) {
            int to = k < marks.size() ? marks.get(k)[0] : src.length();
            if (to > last) {
                parseSegment(src.substring(last, to), resolve, spans);
                while (at.size() < spans.size()) at.add(last);
            }
            if (k < marks.size()) last = marks.get(k)[1];
        }
        Ctx ctx = new Ctx(src);
        for (int k = pairs.size() - 1; k >= 0; k--) {               // 内側から重ねると、外側が先頭になる
            Pair p = pairs.get(k);
            TextMeta.Builder b = new TextMeta.Builder();
            List<Range> ranges = new ArrayList<>();
            if (readMeta(ctx, p.open().start() + 1, p.open().end(), '>', b, ranges) < 0) continue;
            int start = 0;
            while (start < at.size() && at.get(start) < p.open().end()) start++;
            int end = start;
            while (end < at.size() && at.get(end) < p.closeStart()) end++;
            if (start == end) continue;
            end += applyRanges(spans, at, start, end, ranges, resolve);
            StringBuilder base = new StringBuilder();
            for (int a = start; a < end; a++) base.append(spans.get(a).text());
            b.base(base.toString());
            TextMeta m = b.build();
            if (resolve) m = StyleRegistry.resolve(m);
            if (m.isEmpty()) continue;
            for (int a = start; a < end; a++) {
                if (spans.get(a).layers().size() < MAX_DEPTH) spans.get(a).layers().add(0, m);
            }
        }
        return spans;
    }
}
