package com.repair.textmeta.client;

import com.mojang.logging.LogUtils;
import com.repair.textmeta.config.ClientConfig;
import net.minecraft.locale.Language;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 導入されている mod の翻訳キーなのに、言語データに無いもの(指定の誤記)を知らせる。
 * 未導入の mod のキー、ワイルドカード、分類指定は対象外。
 */
final class UnknownKeys {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int SHOWN = 5;
    private static final Pattern KEY = Pattern.compile("(?:item|block|entity|enchantment|effect|biome)\\.([a-z0-9_-]+)\\..+");

    private UnknownKeys() {}

    static void check(Set<String> keys) {
        Language language = Language.getInstance();
        List<String> unknown = new ArrayList<>();
        for (String written : keys) {
            int condition = written.indexOf('[');
            String key = condition < 0 ? written : written.substring(0, condition);
            if (key.indexOf('*') >= 0 || key.indexOf('?') >= 0) continue;
            Matcher m = KEY.matcher(key);
            if (m.matches() && ModList.get().isLoaded(m.group(1)) && !language.has(key)) unknown.add(written);
        }
        if (unknown.isEmpty()) return;
        unknown.sort(null);
        LOGGER.warn("[textmeta] {} key(s) in key styles do not exist (check the spelling): {}{}", unknown.size(),
                unknown.subList(0, Math.min(SHOWN, unknown.size())), unknown.size() > SHOWN ? " ..." : "");
        if (ClientConfig.debugLog) unknown.forEach(k -> LOGGER.info("[textmeta] unknown key: {}", k));
    }
}
