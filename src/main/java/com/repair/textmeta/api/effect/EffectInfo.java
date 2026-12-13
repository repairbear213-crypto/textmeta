package com.repair.textmeta.api.effect;

import javax.annotation.Nullable;

/**
 * 演出の説明(デモ画面の一覧に表示される)。登録時に任意で渡す。
 * @param summary 1行の説明
 * @param params  引数の書式(例: "speed(Hz)=1 amp(px)=2")
 * @param sample  プレビュー用の fx 指定(省略時はキー名のみ)。例: "fade(to=gold,time=1.5)"
 */
public record EffectInfo(String summary, String params, @Nullable String sample) {}
