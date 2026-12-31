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
    /** 대기 중인 화면 종류: equipment / upgrade */
    public static String pendingKind = "";

    // ── 강화 화면 (CH-upgrade) ───────────────────────────────────────
    public record UpgMat(int slot, int have, int need) {}
    public record UpgStat(String name, String before, String after) {}

    public static final class Upgrade {
        public int selected = -1;
        public int cur, max;
        public boolean isMax;
        public String chance = "0";
        public int fails, pity;
        public long gold, balance;
        public boolean goldOk, hasEconomy, canUpgrade;
        /** +최대 강화 무기를 다음 등급으로 승급하는 화면 (CH-upgrade 1.4.0+) */
        public boolean promote;
        public int levelBefore, levelAfter;
        public List<UpgMat> mats = List.of();
        public List<UpgStat> stats = List.of();
    }

    public static volatile Upgrade upgrade = new Upgrade();

    // ── 감정 화면 (CH-upgrade 1.7.0+) ────────────────────────────────
    public record AprLine(String name, String value, boolean locked, int rgb) {}
    public record AprKind(String name, String min, String max, int rgb) {}

    public static final class Appraise {
        public int selected = -1;
        public String tier = "";
        public int minLines, maxLines, locks, maxLocks;
        public long gold, balance;
        public boolean goldOk, hasEconomy, can;
        public int shardHave, shardNeed;
        public String note = "";
        public List<AprLine> lines = List.of();
        public List<AprKind> pool = List.of();
    }

    public static volatile Appraise appraise = new Appraise();
    public static long appraiseResultAt = 0;
    public static boolean appraiseSuccess = false;
    /** 강화 결과 연출: 시각, 성공 여부 */
    public static long upgradeResultAt = 0;
    public static boolean upgradeSuccess = false;
    public static boolean upgradePromoted = false;

    public static volatile List<StatLine> stats = List.of();
    public static volatile long power = -1;
    /** 오버밸런스 감소 % (0 = 없음) · 안내 */
    public static volatile int over = 0;
    public static volatile String overNeed = "";

    // ── 스킬 칸 4개 ───────────────────────────────────────────────────
    /** 0~3 = 1~4키, 4 = R, 5 = F(궁극기), 6 = 좌클릭(기본공격), 7 = 우클릭 */
    public static final int SKILL_SLOTS = 8;
    public static final String[] SLOT_LABELS = {"1", "2", "3", "4", "R", "F", "좌", "우"};

    /** RPG 체력 배율 (표시 체력 = 실제 체력 × 배율). 1024 넘는 체력용. */
    public static double hpScale = 1.0;

    /** 서버가 보낸 실제 체력 (hpv). 클라는 최대 체력을 1024 에서 잘라서, 이 값이 있으면 이걸로 그려요. */
    public static boolean hasServerHp = false;
    public static double serverHp = 0;
    public static double serverMaxHp = 20;
    public static double serverAbsorb = 0;

    public static final class SkillSlot {
        public String name;
        public net.minecraft.world.item.ItemStack icon = net.minecraft.world.item.ItemStack.EMPTY;
        /** 아이콘 spec (그림 아이콘이면 SkillIcons 로 그려요) */
        public String spec = "";
        public long cooldownEnd;
        public long cooldownTotal;
        public long flashEnd;
        /** 지금 무기(직업)로 쓸 수 있는지 */
        public boolean usable = true;

        public boolean empty() { return name == null; }
    }

    public static final SkillSlot[] skills = new SkillSlot[SKILL_SLOTS];
    static {
        for (int i = 0; i < SKILL_SLOTS; i++) skills[i] = new SkillSlot();
    }

    /** 서버가 스킬 정보를 보냈는지 (= CH-RPGcore 1.2 이상 서버) */
    public static boolean skillsReady = false;
    /** 스킬 모드: 켜져 있으면 1~4, R, F, 좌클릭, 우클릭이 스킬 사용 */
    public static boolean skillMode = false;
    /** 전투 모드가 바뀐 시각 (핫바 ↔ 스킬 바 애니메이션용) */
    public static long modeChangedAt = 0;

    private ClientState() {}

    public static void handle(String msg) {
        String[] p = msg.split("\\|", -1);
        if (p.length == 0) return;
        try {
            switch (p[0]) {
                case "open_gui" -> {
                    if (p.length >= 2 && (p[1].equals("equipment") || p[1].equals("upgrade") || p[1].equals("appraise") || p[1].equals("forge"))) {
                        pendingKind = p[1];
                        pendingEquipmentUntil = System.currentTimeMillis() + 3000;
                        pendingReadOnly = p.length >= 3 && p[2].equals("1");
                        pendingOwner = p.length >= 4 ? p[3] : "";
                    }
                }
                case "over" -> {
                    try { over = Integer.parseInt(p[1]); } catch (RuntimeException ignored) { over = 0; }
                    overNeed = p.length > 2 ? p[2] : "";
                }
                case "power" -> {
                    try { power = Long.parseLong(p[1]); } catch (RuntimeException ignored) { power = -1; }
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
                case "skills" -> {
                    skillsReady = true;
                    for (int i = 0; i < SKILL_SLOTS; i++) {
                        SkillSlot old = skills[i];
                        SkillSlot n = new SkillSlot();
                        if (i + 1 < p.length && !p[i + 1].equals("-")) {
                            String[] f = p[i + 1].split("~", -1);
                            n.name = f[0];
                            n.spec = f.length > 1 ? f[1] : "";
                            n.icon = itemOf(n.spec);
                            n.usable = f.length <= 2 || !f[2].equals("0");
                            if (n.name.equals(old.name)) {
                                n.cooldownEnd = old.cooldownEnd;
                                n.cooldownTotal = old.cooldownTotal;
                            }
                        }
                        skills[i] = n;
                    }
                }
                case "cd" -> {
                    int i = Integer.parseInt(p[1]);
                    if (i < 0 || i >= SKILL_SLOTS) return;
                    skills[i].cooldownEnd = System.currentTimeMillis() + Long.parseLong(p[2]);
                    skills[i].cooldownTotal = Math.max(1, Long.parseLong(p[3]));
                }
                case "mode" -> {
                    boolean on = p[1].equals("1");
                    if (on != skillMode) modeChangedAt = System.currentTimeMillis();
                    skillMode = on;
                }
                case "upg" -> upgrade = parseUpgrade(p);
                case "apr" -> appraise = parseAppraise(p);
                case "apr_result" -> {
                    appraiseSuccess = p.length > 1 && p[1].equals("1");
                    appraiseResultAt = System.currentTimeMillis();
                }
                case "skui" -> SkillScreen.show(p);
                case "skup" -> SkillScreen.result(p);
                case "skmsg" -> SkillScreen.message(p);
                case "buffs" -> BuffHud.handle(p);
                case "fxo", "party" -> EffectSettings.handle(p);
                case "fx_open" -> SettingsScreen.open();
                case "mob", "mobx", "mobp" -> MobPlates.handle(p);
                case "dlg" -> DialogueScreen.show(p);
                case "dlg_close" -> DialogueScreen.closeFromServer();
                case "qt" -> QuestTracker.handle(p);
                case "gd", "wp" -> GuideHud.handle(p);
                case "money" -> InfoHud.handle(p);
                case "palw", "cap_chance" -> PalCapture.handle(p);
                case "palbox" -> PalBoxScreen.show(p);
                case "st" -> StationScreen.show(p);
                case "stpick" -> StationScreen.pick(p);
                case "strec" -> StationScreen.recipes(p);
                case "st_gone" -> StationScreen.gone();
                case "shop" -> ShopScreen.show(p);
                case "cb", "cb_list", "cb_roll", "cb_msg", "cb_gone", "cb_pickmode" -> CosBoxScreen.handle(p);
                case "mail", "mail_detail", "mail_msg" -> MailScreen.handle(p);
                case "fs", "fs_items", "fs_gold", "fs_msg" -> FurnitureScreen.handle(p);
                case "idb", "idb_items", "idb_msg" -> ItemDbScreen.handle(p);
                case "ah", "ah_list", "ah_mine", "ah_msg" -> AuctionScreen.handle(p);
                case "br", "br_msg" -> BreedScreen.handle(p);
                case "vg", "vg_msg", "vg_close" -> VillageScreen.handle(p);
                case "ts", "ts_msg" -> ToolSkinScreen.handle(p);
                case "shop_gone" -> ShopScreen.gone();
                case "ench" -> EnchantScreen.show(p);
                case "portal" -> PortalScreen.show(p);
                case "raid_open" -> RaidEntryScreen.show(p);
                case "raid_cut", "raid_shake" -> RaidCutscene.handle(p);
                case "anim" -> AttackMotions.handle(p);
                case "zone" -> ZoneBanner.handle(p);
                case "raid_msg" -> RaidEntryScreen.message(p);
                case "raid_result" -> RaidResultScreen.show(p);
                case "lottery_spin" -> LotteryScreen.show(p);
                case "raid_close" -> RaidEntryScreen.closeNow();
                case "raid_hud", "raid_end" -> RaidHud.handle(p);
                case "party_hud" -> RaidHud.handleParty(p);
                case "pm" -> PlayerMenuScreen.show(p);
                case "pm_msg" -> PlayerMenuScreen.message(p);
                case "pm_pop" -> PlayerMenuScreen.popUpdate(p);
                case "bk", "bk_off", "bk_msg" -> BuskingHud.handle(p);
                case "chm" -> ChatModeHud.handle(p);
                case "portal_msg" -> PortalScreen.message(p);
                case "portal_close" -> PortalScreen.closeNow();
                case "mytag" -> SelfTag.id = Integer.parseInt(p[1]);
                case "res" -> ResearchScreen.show(p);
                case "res_msg" -> ResearchScreen.message(p);
                case "plv" -> ResearchScreen.level(p);
                case "upg_result" -> {
                    upgradeSuccess = p.length > 1 && p[1].equals("1");
                    upgradePromoted = p.length > 2 && p[2].equals("promote");
                    upgradeResultAt = System.currentTimeMillis();
                }
                case "hp" -> hpScale = Math.max(1.0, Double.parseDouble(p[1]));
                case "hpv" -> {
                    serverHp = Double.parseDouble(p[1]);
                    serverMaxHp = Math.max(1, Double.parseDouble(p[2]));
                    serverAbsorb = p.length > 3 ? Double.parseDouble(p[3]) : 0;
                    hasServerHp = true;
                }
                case "fail" -> {
                    int i = Integer.parseInt(p[1]);
                    if (i < 0 || i >= SKILL_SLOTS) return;
                    skills[i].flashEnd = System.currentTimeMillis() + 350;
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

    private static Appraise parseAppraise(String[] p) {
        Appraise a = new Appraise();
        a.selected = Integer.parseInt(p[1]);
        a.tier = p[2];
        a.minLines = Integer.parseInt(p[3]);
        a.maxLines = Integer.parseInt(p[4]);
        a.locks = Integer.parseInt(p[5]);
        a.maxLocks = Integer.parseInt(p[6]);
        a.gold = Long.parseLong(p[7]);
        a.balance = Long.parseLong(p[8]);
        a.goldOk = p[9].equals("1");
        a.hasEconomy = p[10].equals("1");
        a.shardHave = Integer.parseInt(p[11]);
        a.shardNeed = Integer.parseInt(p[12]);
        a.can = p[13].equals("1");
        a.note = p.length > 14 ? p[14].replace('&', '§') : "";
        List<AprLine> lines = new ArrayList<>();
        if (p.length > 15 && !p[15].isEmpty()) {
            for (String row : p[15].split(";")) {
                String[] f = row.split(",");
                if (f.length < 4) continue;
                lines.add(new AprLine(f[0], f[1], f[2].equals("1"), Integer.parseInt(f[3], 16)));
            }
        }
        a.lines = lines;
        List<AprKind> pool = new ArrayList<>();
        if (p.length > 16 && !p[16].isEmpty()) {
            for (String row : p[16].split(";")) {
                String[] f = row.split(",");
                if (f.length < 4) continue;
                pool.add(new AprKind(f[0], f[1], f[2], Integer.parseInt(f[3], 16)));
            }
        }
        a.pool = pool;
        return a;
    }

    private static Upgrade parseUpgrade(String[] p) {
        Upgrade u = new Upgrade();
        u.selected = Integer.parseInt(p[1]);
        u.cur = Integer.parseInt(p[2]);
        u.max = Integer.parseInt(p[3]);
        u.isMax = p[4].equals("1");
        u.chance = p[5];
        u.fails = Integer.parseInt(p[6]);
        u.pity = Integer.parseInt(p[7]);
        u.gold = Long.parseLong(p[8]);
        u.balance = Long.parseLong(p[9]);
        u.goldOk = p[10].equals("1");
        u.hasEconomy = p[11].equals("1");
        u.levelBefore = Integer.parseInt(p[12]);
        u.levelAfter = Integer.parseInt(p[13]);
        List<UpgMat> mats = new ArrayList<>();
        if (p.length > 14 && !p[14].isEmpty()) {
            for (String e : p[14].split(";")) {
                String[] f = e.split(",");
                if (f.length == 3) mats.add(new UpgMat(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2])));
            }
        }
        u.mats = mats;
        List<UpgStat> stats = new ArrayList<>();
        if (p.length > 15 && !p[15].isEmpty()) {
            for (String e : p[15].split(";")) {
                String[] f = e.split(",");
                if (f.length == 3) stats.add(new UpgStat(f[0], f[1], f[2]));
            }
        }
        u.stats = stats;
        u.canUpgrade = p.length > 16 && p[16].equals("1");
        u.promote = p.length > 17 && p[17].equals("1");
        return u;
    }

    public static void reset() {
        pendingEquipmentUntil = 0;
        stats = List.of();
        skillsReady = false;
        skillMode = false;
        hpScale = 1.0;
        hasServerHp = false;
        MobPlates.mobs.clear();
        MobPlates.clearLag();
        QuestTracker.quests = java.util.List.of();
        InfoHud.money = Double.NaN;
        PalCapture.clear();
        for (int i = 0; i < SKILL_SLOTS; i++) skills[i] = new SkillSlot();
    }

    /** 아이템ID#아이템모델#커스텀모델데이터숫자,..#문자열,.. (뒤쪽은 없어도 돼요) */
    public static net.minecraft.world.item.ItemStack itemOf(String spec) {
        String[] f = spec.split("#", -1);
        net.minecraft.resources.Identifier rl = net.minecraft.resources.Identifier.tryParse(f[0]);
        net.minecraft.world.item.Item item = rl == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(rl);
        if (item == null || item == net.minecraft.world.item.Items.AIR) item = net.minecraft.world.item.Items.NETHER_STAR;
        net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(item);
        try {
            if (f.length > 1 && !f[1].isEmpty()) {
                net.minecraft.resources.Identifier model = net.minecraft.resources.Identifier.tryParse(f[1]);
                if (model != null) stack.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, model);
            }
            List<Float> floats = new ArrayList<>();
            List<String> strings = new ArrayList<>();
            if (f.length > 2 && !f[2].isEmpty()) for (String x : f[2].split(",")) floats.add(Float.parseFloat(x));
            if (f.length > 3 && !f[3].isEmpty()) for (String x : f[3].split(",")) strings.add(x);
            if (!floats.isEmpty() || !strings.isEmpty()) {
                stack.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
                        new net.minecraft.world.item.component.CustomModelData(floats, List.of(), strings, List.of()));
            }
        } catch (RuntimeException ignored) {
        }
        return stack;
    }
}
