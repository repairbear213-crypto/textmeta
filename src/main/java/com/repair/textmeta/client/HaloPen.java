package com.repair.textmeta.client;

/** 縁取り・にじみの1回分を、文字の位置から (dx, dy) ずらして描く。 */
public interface HaloPen {
    void textmeta$stamp(float dx, float dy, int argb);
}
