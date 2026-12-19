package com.repair.textmeta.api;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 実績(Advancement)のタイトル・説明の翻訳キーと、実績の種類(task / goal / challenge)の対応表。
 * 実績の表示情報が作られるたびに登録される(クライアント側の Mixin)。翻訳キーそのものには種類が含まれないため、
 * key_styles で "@advancement:challenge" のように種類ごとにまとめて指定するときに使う。
 */
public final class AdvancementTypes {
    private static final int MAX = 20_000;
    private static final Map<String, String> TITLES = new ConcurrentHashMap<>();
    private static final Map<String, String> DESCRIPTIONS = new ConcurrentHashMap<>();

    private AdvancementTypes() {}

    /** 実績の表示情報(タイトル・説明・種類の名前)を登録する。翻訳キー以外(直接の文字列)は対象外。 */
    public static void register(Component title, Component description, String frameName) {
        put(TITLES, title, frameName);
        put(DESCRIPTIONS, description, frameName);
    }

    private static void put(Map<String, String> map, @Nullable Component c, String frame) {
        if (c == null || map.size() >= MAX) return;
        if (c.getContents() instanceof TranslatableContents tc) map.put(tc.getKey(), frame);
    }

    /** このタイトルの翻訳キーの実績の種類("task" / "goal" / "challenge")。実績のタイトルでなければ null。 */
    @Nullable public static String titleType(String key) { return TITLES.get(key); }

    @Nullable public static String descriptionType(String key) { return DESCRIPTIONS.get(key); }

    public static boolean isEmpty() { return TITLES.isEmpty() && DESCRIPTIONS.isEmpty(); }
}
