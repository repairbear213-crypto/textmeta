package com.repair.textmeta.client;

import com.repair.textmeta.api.TextMetaParser;
import com.repair.textmeta.config.ClientConfig;

import java.util.function.Predicate;

/**
 * 看板の編集画面の入力判定。バニラは「入力中の生の文字列の幅 ≤ 1行の上限」を満たさない入力/貼り付けを丸ごと拒否するため、
 * マークアップ記号(色名や fx=… など)の分だけ幅を食って、演出付きの文字が入力できない。
 * ここでは元の判定に加えて、「マークアップを解釈したあとに見える文字」が元の判定を満たす場合も許可する。
 *  - 元の判定を呼ぶので、上限の値(通常の看板/吊り看板の違い)や幅の計算(Modern UI を含む)はそのまま使われる
 *  - 閉じていない記述(入力途中)は末尾を無視する → 1文字ずつ打ち込めるし、貼り付けもできる
 *  - サーバー(ServerboundSignUpdatePacket)の1行 384 文字の上限は守る
 */
public final class SignInputHooks {
    private static final int MAX_LINE_LENGTH = 384;

    private SignInputHooks() {}

    public static Predicate<String> wrap(Predicate<String> original) {
        return s -> original.test(s) || fitsWithMarkup(original, s);
    }

    private static boolean fitsWithMarkup(Predicate<String> original, String s) {
        if (!ClientConfig.signInput) return false;
        if (s.length() > MAX_LINE_LENGTH || (s.indexOf("{{") < 0 && s.indexOf('<') < 0)) return false;
        return original.test(TextMetaParser.typingText(s));
    }
}
