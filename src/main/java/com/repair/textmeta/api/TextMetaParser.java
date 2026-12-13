package com.repair.textmeta.api;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * マークアップ  {{対象}key=value,key=value,flag}  の解釈。対象の中に別のグループを入れ子にできる:
 *   {{ {{ダイア}fx=wave}{{モンド}fx=spin}の剣 }ruby=最も使い慣れた剣}
 *  - 結果は「連続した文字列(Span)」の列。各 Span には、それに掛かるグループ(外側→内側)が layers に入る。
 *  - 値に , } 空白を含める場合は "..." で囲む。 \ は次の1文字をエスケープ。
 *  - 不正な記述(閉じ括弧なし等)は例外にせず通常文字として扱う。
 *  - 上限: 入力32767文字 / 1グループ1024文字 / 入れ子6段 / 1024スパン / 走査回数の総予算(悪意ある入力でも O(n) に近い)。
 */
public final class TextMetaParser {
    /** layers は解析結果として内部で構築される(外側→内側)。呼び出し側は変更しないこと。 */
    public record Span(String text, List<TextMeta> layers) {}

    private static final int MAX_INPUT = 32_767, MAX_GROUP = 1024, MAX_SPANS = 1024, MAX_DEPTH = 6, BUDGET = 200_000;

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
        return out;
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
        while (true) {                                           // メタデータ部分
            if (--c.budget < 0) return null;
            while (i < limit && src.charAt(i) == ' ') i++;
            if (i >= limit) return null;
            char ch = src.charAt(i);
            if (ch == '}') { i++; break; }
            if (ch == ',') { i++; continue; }

            int ks = i;
            while (i < limit) { char k = src.charAt(i); if (k == '=' || k == ',' || k == '}') break; i++; }
            if (i >= limit) return null;
            String key = src.substring(ks, i).trim();
            String value = null;
            if (src.charAt(i) == '=') {
                i++;
                while (i < limit && src.charAt(i) == ' ') i++;
                if (i >= limit) return null;
                if (src.charAt(i) == '"') {
                    i++;
                    StringBuilder v = new StringBuilder();
                    while (true) {
                        if (i >= limit || --c.budget < 0) return null;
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
                        else if (v == '}' || (v == ',' && paren == 0)) break;
                        i++;
                    }
                    if (i >= limit) return null;
                    value = src.substring(vs, i).trim();
                }
            }
            if (!key.isEmpty()) b.set(key, value);
        }

        StringBuilder base = new StringBuilder();                 // ルビを振る範囲全体の文字列(入れ子の中身を含む)
        for (Span s : leaves) base.append(s.text());
        b.base(base.toString());
        TextMeta m = b.build();
        if (c.resolve) m = StyleRegistry.resolve(m);
        if (!m.isEmpty()) {
            for (Span s : leaves) s.layers().add(0, m);           // 外側のグループほど先頭
        }
        return new Group(leaves, i);
    }
}
