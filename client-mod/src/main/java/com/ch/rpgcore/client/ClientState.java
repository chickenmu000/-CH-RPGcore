package com.ch.rpgcore.client;

import java.util.ArrayList;
import java.util.List;

/** 서버에서 받은 장비창 관련 상태. */
public final class ClientState {

    public record StatLine(String name, String value, int rgb) {}

    /** 다음에 열리는 6줄 상자를 장비창으로 그릴지 (서버가 열기 직전에 알려줘요). */
    private static long pendingEquipmentUntil = 0;
    public static boolean pendingReadOnly = false;
    public static String pendingOwner = "";

    public static volatile List<StatLine> stats = List.of();

    private ClientState() {}

    public static void handle(String msg) {
        String[] p = msg.split("\\|", -1);
        if (p.length == 0) return;
        try {
            switch (p[0]) {
                case "open_gui" -> {
                    if (p.length >= 2 && p[1].equals("equipment")) {
                        pendingEquipmentUntil = System.currentTimeMillis() + 3000;
                        pendingReadOnly = p.length >= 3 && p[2].equals("1");
                        pendingOwner = p.length >= 4 ? p[3] : "";
                    }
                }
                case "stats" -> {
                    List<StatLine> list = new ArrayList<>();
                    for (int i = 1; i < p.length; i++) {
                        String[] f = p[i].split("~", -1);
                        if (f.length < 3) continue;
                        list.add(new StatLine(f[0], f[1], Integer.parseInt(f[2], 16)));
                    }
                    stats = List.copyOf(list);
                }
                default -> { }
            }
        } catch (RuntimeException ignored) {
            // 잘못된 메시지는 무시
        }
    }

    /** 장비창 표시가 대기 중이면 true 를 돌려주고 비워요. */
    public static boolean consumePendingEquipment() {
        boolean ok = System.currentTimeMillis() < pendingEquipmentUntil;
        pendingEquipmentUntil = 0;
        return ok;
    }

    public static void reset() {
        pendingEquipmentUntil = 0;
        stats = List.of();
    }
}
