package com.ch.rpgcore.client;

/** 내 이름표 (서버 TextDisplay 엔티티 ID). 3인칭일 때만 보이고, 내 몸에 딱 붙어 다녀요. */
public final class SelfTag {
    private SelfTag() {}

    public static volatile int id = -1;
}
