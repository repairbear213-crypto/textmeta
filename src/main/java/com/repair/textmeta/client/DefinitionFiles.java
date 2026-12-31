package com.repair.textmeta.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.repair.textmeta.config.ClientConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * リソースパックの定義ファイル(JSON)の探索と読み込みの共通処理。
 *
 * 適用の順番(後のものが優先):
 *   1. パックの優先度の低いほうから高いほうへ(リソースパック画面で下にあるパックが先)
 *   2. 同じパックの中では、単独のファイル(key_styles.json など)→ フォルダ内のファイル(パス順)
 * したがって、優先度の高いパックの単独ファイルは、優先度の低いパックのフォルダ内のファイルよりも優先される。
 *
 * ファイル直下の特別なキー("_" で始まる。定義としては扱われない):
 *   "_requires" / "_requires_any" / "_excludes" : mod の導入による読み込み条件(LoadConditions)
 *   "_group" : グループ名。設定(disabledGroups)でグループごとに丸ごとオフにできる
 *   "_intensity" : このファイルの定義の演出の強さ(0〜1)。定義側の intensity と掛け合わされる
 */
final class DefinitionFiles {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<String> GROUPS = ConcurrentHashMap.newKeySet();

    /** グループごとの _intensity(ファイルで違う場合の最小と最大)。設定画面の表示用。 */
    private static final Map<String, double[]> STRENGTH = new ConcurrentHashMap<>();

    record Source(ResourceLocation file, Resource resource, boolean folder) {}
    record Options(@Nullable String group, double intensity) {}
    record Loaded(JsonObject root, Options options, Source source) {}

    private DefinitionFiles() {}

    /** 再読み込みの最初に呼ぶ(見つかったグループ名の一覧を作り直すため)。 */
    static void beginReload() { GROUPS.clear(); STRENGTH.clear(); }

    /** 見つかったグループ名(オフのものも含む)。設定画面の一覧に使う。 */
    static Set<String> knownGroups() { return new TreeSet<>(GROUPS); }

    /** そのグループの強さ("50%" や "30-100%")。すべて 100% なら空文字。 */
    static String strength(String group) {
        double[] r = STRENGTH.get(group);
        if (r == null || r[0] >= 0.999) return "";
        long lo = Math.round(r[0] * 100), hi = Math.round(r[1] * 100);
        return lo == hi ? lo + "%" : lo + "-" + hi + "%";
    }

    /** パックの優先度(低→高)の順番。 */
    static Map<String, Integer> packOrder(ResourceManager rm) {
        Map<String, Integer> order = new HashMap<>();
        int[] i = {0};
        rm.listPacks().forEach((PackResources p) -> order.put(p.packId(), i[0]++));
        return order;
    }

    /** dir フォルダ(全パック・全階層)の .json を名前空間ごとにまとめる。 */
    static Map<String, List<ResourceLocation>> listFolders(ResourceManager rm, String dir) {
        Map<String, List<ResourceLocation>> out = new HashMap<>();
        for (ResourceLocation rl : rm.listResources(dir, l -> l.getPath().endsWith(".json")).keySet()) {
            out.computeIfAbsent(rl.getNamespace(), k -> new ArrayList<>()).add(rl);
        }
        return out;
    }

    /** single(あれば)と folder のファイルを、上の「適用の順番」に並べる。 */
    static List<Source> sources(ResourceManager rm, Map<String, Integer> order, @Nullable ResourceLocation single,
                                @Nullable List<ResourceLocation> folder) {
        List<Source> out = new ArrayList<>();
        if (single != null) for (Resource r : rm.getResourceStack(single)) out.add(new Source(single, r, false));
        if (folder != null) for (ResourceLocation f : folder) for (Resource r : rm.getResourceStack(f)) out.add(new Source(f, r, true));
        out.sort(Comparator.<Source>comparingInt(s -> order.getOrDefault(s.resource().sourcePackId(), 0))
                .thenComparing(s -> s.folder())
                .thenComparing(s -> s.file().getPath()));
        return out;
    }

    /** ファイルを読み、読み込み条件・グループの設定を満たすときだけ返す。 */
    @Nullable
    static Loaded load(Source src) {
        try (Reader reader = src.resource().openAsReader()) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) return null;
            JsonObject obj = root.getAsJsonObject();
            if (!LoadConditions.passes(obj)) return null;
            String group = LoadConditions.group(obj);
            if (group != null) {
                if (com.repair.textmeta.config.ClientConfig.debugLog) LOGGER.info("[textmeta] reading {}", src.file());
                GROUPS.add(group);
                double v = LoadConditions.intensity(obj);
                STRENGTH.merge(group, new double[]{v, v},
                        (x, y) -> new double[]{Math.min(x[0], y[0]), Math.max(x[1], y[1])});
                if (ClientConfig.disabledGroups.contains(group)) return null;
            }
            return new Loaded(obj, new Options(group, LoadConditions.intensity(obj)), src);
        } catch (Exception ex) {
            LOGGER.warn("[textmeta] failed to read {} from {}: {}", src.file(), src.resource().sourcePackId(), ex.toString());
            return null;
        }
    }
}
