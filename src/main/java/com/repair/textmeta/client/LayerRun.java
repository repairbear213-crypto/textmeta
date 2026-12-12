package com.repair.textmeta.client;

import com.repair.textmeta.api.TextMeta;
import net.minecraft.network.chat.Style;

/** 1回の文字列描画の中で「同じレイヤが続いている区間」の状態。 */
public final class LayerRun {
    public final TextMeta meta;
    public final int start;          // 区間の最初のグリフ番号(演出の位相・stagger の基準)
    public final Style style;        // 区間の最初の文字のスタイル(ルビの色・フォント用)
    public final float groupScale;   // このレイヤまでの size の積(ルビの大きさの基準)
    public float x;                  // 区間開始 x(ルビ余白の後)
    public float pad;                // ルビが長い場合の前後の余白
    public float maxSize;            // 区間内で最大の size の積(ルビの高さの基準)
    public int level;                // 内側にあるルビの段数(外側のルビほど高い位置)

    LayerRun(TextMeta meta, int start, Style style, float groupScale) {
        this.meta = meta; this.start = start; this.style = style;
        this.groupScale = groupScale; this.maxSize = groupScale;
    }
}
