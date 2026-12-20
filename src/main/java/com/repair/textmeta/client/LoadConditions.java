package com.repair.textmeta.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraftforge.fml.ModList;

import java.util.ArrayList;
import java.util.List;

/**
 * 定義ファイル(JSON)の読み込み条件。ファイル直下に次のキーを書くと、その条件を満たすときだけファイル全体が読み込まれる。
 *   "_requires":     ["create", "farmersdelight"]   すべての mod が導入されているとき
 *   "_requires_any": ["a", "b"]                      どれか1つでも導入されているとき
 *   "_excludes":     ["somemod"]                     どれも導入されていないとき
 * 値は文字列1つでもよい。"_" で始まるキーは条件・メモ用で、定義としては扱われない。
 */
final class LoadConditions {
    private LoadConditions() {}

    static boolean passes(JsonObject root) {
        ModList mods = ModList.get();
        if (mods == null) return true;       // 通常は起こらない(mod の読み込み前)
        List<String> req = ids(root.get("_requires"));
        for (String id : req) if (!mods.isLoaded(id)) return false;
        List<String> any = ids(root.get("_requires_any"));
        if (!any.isEmpty()) {
            boolean ok = false;
            for (String id : any) if (mods.isLoaded(id)) { ok = true; break; }
            if (!ok) return false;
        }
        for (String id : ids(root.get("_excludes"))) if (mods.isLoaded(id)) return false;
        return true;
    }

    /** "_group": グループ名(設定の disabledGroups でオフにできる)。無ければ null。 */
    @javax.annotation.Nullable
    static String group(JsonObject root) {
        JsonElement g = root.get("_group");
        return g != null && g.isJsonPrimitive() && !g.getAsString().isBlank() ? g.getAsString().trim() : null;
    }

    /** "_intensity": ファイル単位の演出の強さ(0〜1)。無ければ 1。 */
    static double intensity(JsonObject root) {
        JsonElement i = root.get("_intensity");
        if (i == null || !i.isJsonPrimitive()) return 1.0;
        try { return Math.max(0.0, Math.min(1.0, i.getAsDouble())); } catch (Exception e) { return 1.0; }
    }

    private static List<String> ids(JsonElement e) {
        List<String> out = new ArrayList<>();
        if (e == null) return out;
        if (e.isJsonPrimitive()) out.add(e.getAsString());
        else if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (JsonElement x : a) if (x.isJsonPrimitive()) out.add(x.getAsString());
        }
        return out;
    }
}
