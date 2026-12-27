package com.repair.textmeta.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.repair.textmeta.api.CategoryStyles;
import com.repair.textmeta.api.TextMeta;
import com.repair.textmeta.api.TextMetaParser;
import com.repair.textmeta.api.TextRules;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * 文字の内容や数値で演出を決めるルールを読み込む(TextRules)。
 *   assets/textmeta/text_rules/任意のフォルダ/任意の名前.json
 * {
 *   "_requires": ["somemod"], "_group": "mymod", "_intensity": 0.6,
 *   "rules": [
 *     { "match": "\\d+ ?/ ?\\d+", "style": "fx=wave,color=gold" },                         // 一致した部分に演出
 *     { "match": "Damage: (\\d+)", "group": 1, "min": 10, "style": "fx=shake,color=red" },   // 数値が 10 以上のときだけ(グループ1の部分に)
 *     { "match": "Hello", "style": "wood,#C8A165" }                                           // 名前付きスタイル + 色
 *   ]
 * }
 * 先に書いたルールが優先され、同じ場所に重なるルールは無視される。"key" の無いルールは、翻訳キーを使わない文字(リテラル)にだけ働く。
 * "key" を書いたルールは、そのキー(* ? や @item:#タグ などの分類指定も可)の翻訳文だけに働く。
 */
public final class TextRulesLoader implements ResourceManagerReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String DIR = "text_rules";

    @Override
    public void onResourceManagerReload(ResourceManager rm) {
        List<TextRules.Rule> rules = new ArrayList<>();
        Map<String, Integer> order = DefinitionFiles.packOrder(rm);
        List<ResourceLocation> folder = DefinitionFiles.listFolders(rm, DIR).get("textmeta");
        for (DefinitionFiles.Source src : DefinitionFiles.sources(rm, order, null, folder)) {
            DefinitionFiles.Loaded f = DefinitionFiles.load(src);
            if (f == null) continue;
            JsonElement arr = f.root().get("rules");
            if (arr == null || !arr.isJsonArray()) continue;
            JsonArray a = arr.getAsJsonArray();
            for (JsonElement el : a) {
                if (!el.isJsonObject()) continue;
                TextRules.Rule r = parseRule(el.getAsJsonObject(), f.options().intensity(), src);
                if (r != null) rules.add(r);
            }
        }
        TextRules.set(rules);
        if (!rules.isEmpty()) LOGGER.info("[textmeta] loaded {} text rule(s)", rules.size());
    }

    private static TextRules.Rule parseRule(JsonObject o, double intensity, DefinitionFiles.Source src) {
        try {
            String match = str(o, "match"), style = str(o, "style");
            if (match == null || style == null || match.isEmpty()) return null;
            Pattern regex = Pattern.compile(match);
            int group = o.has("group") ? o.get("group").getAsInt() : 0;
            boolean range = o.has("min") || o.has("max");
            double min = o.has("min") ? o.get("min").getAsDouble() : Double.NEGATIVE_INFINITY;
            double max = o.has("max") ? o.get("max").getAsDouble() : Double.POSITIVE_INFINITY;
            TextMeta check = TextMetaParser.parseMeta(style, true);
            if (check == null) { LOGGER.warn("[textmeta] text rule '{}' in {} has an empty or unknown style \"{}\"", match, src.file(), style); return null; }
            if (intensity < 1.0 && !style.contains("intensity=")) style = style + ",intensity=" + (float) (check.intensity() * intensity);
            if (style.indexOf('}') >= 0 || style.indexOf('{') >= 0) { LOGGER.warn("[textmeta] text rule style must not contain braces: {}", style); return null; }
            Predicate<String> keys = null;
            if (o.has("key")) {
                String key = str(o, "key");
                keys = key == null || key.isEmpty() ? null : keyTest(key);
                if (keys == null) { LOGGER.warn("[textmeta] text rule '{}' in {} has an unknown key \"{}\"", match, src.file(), o.get("key")); return null; }
            }
            return new TextRules.Rule(regex, Math.max(0, group), style, range, min, max, keys);
        } catch (RuntimeException e) {          // PatternSyntaxException(正規表現の誤り)や数値の読み取りの失敗を含む
            LOGGER.warn("[textmeta] invalid text rule in {}: {}", src.file(), e.toString());
            return null;
        }
    }

    /** "key": 翻訳キー(* と ? が使える)か、分類指定。 */
    private static Predicate<String> keyTest(String key) {
        if (key.startsWith("@")) return CategoryStyles.predicate(key);
        StringBuilder re = new StringBuilder();
        for (String part : key.split("(?<=[*?])|(?=[*?])")) {
            re.append(part.equals("*") ? ".*" : part.equals("?") ? "." : Pattern.quote(part));
        }
        return Pattern.compile(re.toString()).asMatchPredicate();
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }
}
