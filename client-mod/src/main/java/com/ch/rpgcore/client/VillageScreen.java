package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 마을 관리 (CH-Play)
 *  서버: vg|열기|이름|이장|인원|최대|크기|공개|주간♥|누적♥|내 직책|내 관리권한|방문자 권한|주민 행|직책 행 · vg_msg|글 · vg_close
 *  클라: vg_role|uuid|직책|일수 · vg_kick|uuid · vg_transfer|uuid · vg_open · vg_visitor|권한 · vg_rp|직책|권한 · vg_rd|직책|관리권한
 *        vg_rname|직책|이름 · vg_rdefault|직책 · vg_spawn · vg_go · vg_invite|닉 · vg_rename|이름 · vg_leave · vg_close
 *        vg_up|SIZE/MEMBERS · vg_deco|color/message/effect/time|값
 *  발전 탭 (15~): 땅단계|땅최대|지금|다음|돈|재료 · 인원단계|인원최대|지금|다음|돈|재료 · 내돈|단계합|해금|이름색|입장글|효과|시간|색목록|효과목록|시간목록
 */
public final class VillageScreen extends Screen {

    private static final int BG = 0xF0141A24;
    private static final int PANEL = 0xFF1A212C;
    private static final int CELL = 0xFF1C2431;
    private static final int CELL_HI = 0xFF263246;
    private static final int CELL_SEL = 0xFF23382C;
    private static final int LINE = 0xFF34404F;
    private static final int HEAD = 0xFF222C3B;
    private static final int TEXT = 0xFFE8ECF2;
    private static final int GRAY = 0xFF8A94A3;
    private static final int ACCENT = 0xFF7BC88A;
    private static final int GOLD = 0xFFF2C14E;
    private static final int RED = 0xFFFF7A6B;
    private static final int PINK = 0xFFFF8FB8;
    private static final String L = "¦", F = "¤";
    private static final int W = 470, H = 272;
    private static final String[] TABS = {"주민", "직책", "설정", "발전"};
    private static final String[] PERMS = {"BUILD", "CONTAINER", "DOOR", "STATION", "FOODBOX"};
    private static final String[] PERM_KO = {"건축", "상자", "문 · 버튼", "작업장 · 펠", "음식통"};
    private static final String[] DUTIES = {"INVITE", "KICK", "ROLES", "SETTINGS"};
    private static final String[] DUTY_KO = {"초대", "추방", "직책 주기", "마을 설정"};
    private static final String[] ROLE_ORDER = {"CHIEF", "VICE", "HONOR", "MEMBER", "PARTTIME", "SERF"};

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    record Member(String id, String name, String role, String roleName, int color, boolean online, long partLeft) {}

    record Role(String id, String name, String base, int count, int perms, int duties, ItemStack icon, int color) {}

    record Cost(ItemStack icon, String name, int need, int have) {}

    record Up(int lv, int max, int cur, int next, long money, List<Cost> items) {}

    private final Up[] ups = new Up[2];
    private long myMoney = -1;
    private int total;
    private int[] unlock = {2, 4, 6, 8};
    private String nameColor = "", enterMsg = "", enterFx = "", timeLock = "";
    private final List<String[]> colorList = new ArrayList<>(), fxList = new ArrayList<>(), timeList = new ArrayList<>();
    private long upFlash;
    private EditBox msgBox;

    private String vname = "", chief = "", size = "", myRole = "MEMBER";
    private int people, max, weekLikes, likes, myDuties, visitor;
    private boolean isOpen;
    private final List<Member> members = new ArrayList<>();
    private final List<Role> roles = new ArrayList<>();
    private int tab;
    private String selMember, selRole = "VICE";
    private int scroll;
    private String toast = "";
    private long toastAt;
    private EditBox daysBox, roleNameBox, nameBox, inviteBox;

    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> tips = new ArrayList<>();

    private VillageScreen() {
        super(Component.literal("마을"));
    }

    private static String get(String[] p, int i) { return i < p.length ? p[i] : ""; }

    private static long num(String s) {
        try { return Long.parseLong(s.trim()); } catch (RuntimeException e) { return 0; }
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]|§.", "");
    }

    private static int colorOf(String code) {
        if (code == null || code.isEmpty()) return TEXT;
        ChatFormatting f = ChatFormatting.getByCode(code.charAt(0));
        return f != null && f.getColor() != null ? 0xFF000000 | f.getColor() : TEXT;
    }

    private static VillageScreen current() {
        return Minecraft.getInstance().screen instanceof VillageScreen s ? s : null;
    }

    public static void handle(String[] p) {
        Minecraft mc = Minecraft.getInstance();
        switch (p[0]) {
            case "vg_close" -> {
                if (current() != null) mc.setScreen(null);
            }
            case "vg_msg" -> {
                VillageScreen s = current();
                if (s != null) {
                    s.toast = strip(get(p, 1));
                    s.toastAt = System.currentTimeMillis();
                }
            }
            case "vg" -> {
                VillageScreen s = current();
                if (s == null && !get(p, 1).equals("1")) return;
                if (s == null) s = new VillageScreen();
                s.vname = get(p, 2);
                s.chief = get(p, 3);
                s.people = (int) num(get(p, 4));
                s.max = (int) num(get(p, 5));
                s.size = get(p, 6);
                s.isOpen = get(p, 7).equals("1");
                s.weekLikes = (int) num(get(p, 8));
                s.likes = (int) num(get(p, 9));
                s.myRole = get(p, 10);
                s.myDuties = (int) num(get(p, 11));
                s.visitor = (int) num(get(p, 12));
                s.members.clear();
                if (!get(p, 13).isEmpty()) for (String r : get(p, 13).split(L, -1)) {
                    String[] f = r.split(F, -1);
                    if (f.length < 7) continue;
                    s.members.add(new Member(f[0], f[1], f[2], f[3], colorOf(f[4]), f[5].equals("1"), num(f[6])));
                }
                s.roles.clear();
                if (!get(p, 14).isEmpty()) for (String r : get(p, 14).split(L, -1)) {
                    String[] f = r.split(F, -1);
                    if (f.length < 7) continue;
                    int color = f.length > 7 ? colorOf(f[7]) : TEXT;
                    s.roles.add(new Role(f[0], f[1], f[2], (int) num(f[3]), (int) num(f[4]), (int) num(f[5]), ClientState.itemOf(f[6]).copy(), color));
                }
                for (int k = 0; k < 2; k++) {
                    int b = 15 + k * 6;
                    List<Cost> cs = new ArrayList<>();
                    if (!get(p, b + 5).isEmpty()) for (String r : get(p, b + 5).split(L, -1)) {
                        String[] f = r.split(F, -1);
                        if (f.length < 4) continue;
                        cs.add(new Cost(ClientState.itemOf(f[0]).copy(), f[1], (int) num(f[2]), (int) num(f[3])));
                    }
                    Up old = s.ups[k];
                    Up nu = new Up((int) num(get(p, b)), (int) num(get(p, b + 1)), (int) num(get(p, b + 2)), (int) num(get(p, b + 3)), num(get(p, b + 4)), cs);
                    if (old != null && nu.lv() > old.lv()) s.upFlash = System.currentTimeMillis();
                    s.ups[k] = nu;
                }
                s.myMoney = get(p, 27).isEmpty() ? -1 : num(get(p, 27));
                s.total = (int) num(get(p, 28));
                String[] ul = get(p, 29).split(",");
                for (int k = 0; k < 4 && k < ul.length; k++) s.unlock[k] = (int) num(ul[k]);
                s.nameColor = get(p, 30);
                s.enterMsg = get(p, 31);
                s.enterFx = get(p, 32);
                s.timeLock = get(p, 33);
                List<List<String[]>> lists = List.of(s.colorList, s.fxList, s.timeList);
                for (int k = 0; k < 3; k++) {
                    lists.get(k).clear();
                    if (!get(p, 34 + k).isEmpty()) for (String r : get(p, 34 + k).split(L, -1)) {
                        String[] f = r.split(F, -1);
                        if (f.length >= 2) lists.get(k).add(f);
                    }
                }
                boolean found = false;
                for (Member m : s.members) if (m.id().equals(s.selMember)) found = true;
                if (!found) s.selMember = null;
                if (mc.screen != s) mc.setScreen(s);
            }
            default -> { }
        }
    }

    private static void send(String msg) {
        if (ClientPlayNetworking.canSend(RpgPayload.TYPE)) ClientPlayNetworking.send(new RpgPayload(msg));
    }

    private boolean duty(int i) { return (myDuties & (1 << i)) != 0; }

    private int rank(String role) {
        for (int i = 0; i < ROLE_ORDER.length; i++) if (ROLE_ORDER[i].equals(role)) return i;
        return 9;
    }

    private Role role(String id) {
        for (Role r : roles) if (r.id().equals(id)) return r;
        return null;
    }

    private Member member(String id) {
        if (id == null) return null;
        for (Member m : members) if (m.id().equals(id)) return m;
        return null;
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        daysBox = box(daysBox, x + W - 60, y + 200, 40, "일", 2);
        daysBox.setFilter(s -> s.chars().allMatch(Character::isDigit));
        if (daysBox.getValue().isEmpty()) daysBox.setValue("3");
        roleNameBox = box(roleNameBox, x + 200, y + 50, 120, "새 이름 (비우면 기본)", 8);
        nameBox = box(nameBox, x + 20, y + 200, 140, "새 마을 이름", 16);
        inviteBox = box(inviteBox, x + 20, y + 236, 140, "초대할 닉네임", 16);
        msgBox = box(msgBox, x + 260, y + 140, 120, "입장 글 (30자)", 30);
        applyTab();
    }

    private EditBox box(EditBox old, int x, int y, int w, String hint, int max) {
        EditBox b = new EditBox(font, x, y, w, 14, Component.literal(hint));
        b.setMaxLength(max);
        if (old != null) b.setValue(old.getValue());
        b.setHint(Component.literal(hint).withColor(0x6A7380));
        addRenderableWidget(b);
        return b;
    }

    private void applyTab() {
        if (daysBox == null) return;
        daysBox.visible = false;
        roleNameBox.visible = tab == 1 && myRole.equals("CHIEF") && !"CHIEF".equals(selRole);
        nameBox.visible = tab == 2 && duty(3);
        inviteBox.visible = tab == 2 && duty(0);
        msgBox.visible = tab == 3 && duty(3) && total >= unlock[1];
    }

    @Override
    public void onClose() {
        send("vg_close");
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        tips.clear();
        applyTab();
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0x88000000);
        g.fill(x, y, x + W, y + H, BG);
        border(g, x, y, W, H, LINE);
        g.fill(x + 6, y + 6, x + W - 6, y + 22, HEAD);
        border(g, x + 6, y + 6, W - 12, 16, LINE);
        leaf(g, x + 11, y + 9);
        g.drawString(font, vname, x + 24, y + 10, nameColor.isEmpty() ? TEXT : colorOf(nameColor), true);
        String info = "인원 " + people + "/" + max + "  ·  " + size + "  ·  ";
        String hearts = "♥ " + weekLikes + " (누적 " + likes + ")";
        int iw = font.width(info) + font.width(hearts);
        g.drawString(font, info, x + W - 12 - iw, y + 10, GRAY, false);
        g.drawString(font, hearts, x + W - 12 - font.width(hearts), y + 10, PINK, false);

        int tx = x + 8;
        for (int i = 0; i < TABS.length; i++) {
            int tw = font.width(TABS[i]) + 18;
            boolean on = tab == i;
            boolean hover = mx >= tx && mx < tx + tw && my >= y + 26 && my < y + 41;
            g.fill(tx, y + 26, tx + tw, y + 41, on ? CELL_SEL : hover ? CELL_HI : CELL);
            if (on) g.fill(tx, y + 39, tx + tw, y + 41, ACCENT);
            g.drawString(font, TABS[i], tx + 9, y + 30, on ? TEXT : 0xFFB8C0CC, false);
            int ti = i;
            hits.add(new Hit(tx, y + 26, tw, 15, () -> {
                tab = ti;
                scroll = 0;
                applyTab();
            }));
            tx += tw + 4;
        }
        Role mine = role(myRole);
        String me = "내 직책: " + (mine == null ? myRole : mine.name());
        g.drawString(font, me, x + W - 10 - font.width(me), y + 30, mine == null ? GRAY : mine.color(), false);

        switch (tab) {
            case 0 -> renderMembers(g, x, y, mx, my);
            case 1 -> renderRoles(g, x, y, mx, my, pt);
            case 2 -> renderSettings(g, x, y, mx, my, pt);
            default -> renderUpgrade(g, x, y, mx, my, pt);
        }
        if (!toast.isEmpty() && System.currentTimeMillis() - toastAt < 2800) {
            int tw2 = font.width(toast) + 16;
            int tx2 = x + (W - tw2) / 2, ty2 = y + H - 24;
            g.fill(tx2, ty2, tx2 + tw2, ty2 + 16, 0xF0201820);
            border(g, tx2, ty2, tw2, 16, ACCENT);
            g.drawString(font, toast, tx2 + 8, ty2 + 4, TEXT, true);
        }
        for (Runnable r : tips) r.run();
    }

    // ---------------- 주민

    private void renderMembers(GuiGraphics g, int x, int y, int mx, int my) {
        int lx = x + 8, ly = y + 46, lw = 200, rowH = 20, rows = 10;
        g.fill(lx, ly, lx + lw, ly + rows * rowH + 4, PANEL);
        border(g, lx, ly, lw, rows * rowH + 4, LINE);
        int maxScroll = Math.max(0, members.size() - rows);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        for (int i = 0; i < rows; i++) {
            int idx = scroll + i;
            if (idx >= members.size()) break;
            Member m = members.get(idx);
            int ry = ly + 2 + i * rowH;
            boolean sel = m.id().equals(selMember);
            boolean hover = mx >= lx + 2 && mx < lx + lw - 2 && my >= ry && my < ry + rowH - 2;
            g.fill(lx + 2, ry, lx + lw - 2, ry + rowH - 2, sel ? CELL_SEL : hover ? CELL_HI : CELL);
            if (sel) g.fill(lx + 2, ry, lx + 4, ry + rowH - 2, ACCENT);
            Role r = role(m.role());
            if (r != null) g.renderItem(r.icon(), lx + 6, ry + 1);
            g.fill(lx + 26, ry + 7, lx + 30, ry + 11, m.online() ? 0xFF6BE07B : 0xFF4A505C);
            String rn = "[" + m.roleName() + "]";
            g.drawString(font, rn, lx + 34, ry + 5, m.color(), false);
            g.drawString(font, clip(m.name(), lw - 44 - font.width(rn)), lx + 38 + font.width(rn), ry + 5, TEXT, false);
            if (m.partLeft() >= 0) {
                String pl = left(m.partLeft());
                small(g, pl, lx + lw - 6 - (int) (font.width(pl) * 0.5f), ry + 12, 0xFF6EC6FF);
            }
            hits.add(new Hit(lx + 2, ry, lw - 4, rowH - 2, () -> selMember = m.id()));
        }
        // 오른쪽
        int rx = lx + lw + 10, ry = ly, rw = x + W - 8 - rx, rh = H - 54;
        g.fill(rx, ry, rx + rw, ry + rh, PANEL);
        border(g, rx, ry, rw, rh, LINE);
        Member m = member(selMember);
        if (m == null) {
            centered(g, "주민을 골라요", rx + rw / 2, ry + rh / 2 - 4, GRAY);
            return;
        }
        Role cur = role(m.role());
        if (cur != null) {
            g.pose().pushMatrix();
            g.pose().translate(rx + 10, ry + 8);
            g.pose().scale(2f, 2f);
            g.renderItem(cur.icon(), 0, 0);
            g.pose().popMatrix();
        }
        g.drawString(font, m.name(), rx + 48, ry + 10, TEXT, true);
        g.drawString(font, m.roleName() + (m.online() ? "  · 접속 중" : "  · 오프라인"), rx + 48, ry + 22, m.color(), false);
        if (m.partLeft() >= 0) small(g, "알바 " + left(m.partLeft()), rx + 48, ry + 33, 0xFF6EC6FF);

        boolean isChief = m.role().equals("CHIEF");
        boolean lower = rank(myRole) < rank(m.role());
        int by = ry + 46;
        if (!isChief && lower && duty(2)) {
            g.drawString(font, "직책 바꾸기", rx + 8, by, GRAY, false);
            by += 12;
            int bx = rx + 8, bw = (rw - 20) / 2;
            int n = 0;
            for (Role r : roles) {
                if (r.id().equals("CHIEF") || rank(r.id()) <= rank(myRole)) continue;
                int cx = bx + (n % 2) * (bw + 4), cy = by + (n / 2) * 18;
                boolean now = r.id().equals(m.role());
                String id = m.id(), rid = r.id();
                button(g, cx, cy, bw, 16, (now ? "✔ " : "") + r.name(), now ? ACCENT : r.color(), mx, my,
                        now ? null : () -> send("vg_role|" + id + "|" + rid + "|" + (daysBox.getValue().isEmpty() ? "3" : daysBox.getValue())));
                n++;
            }
            by += ((n + 1) / 2) * 18 + 2;
            small(g, "알바 기간(일)", rx + 8, by + 4, GRAY);
            daysBox.visible = true;
            daysBox.setX(rx + 64);
            daysBox.setY(by);
            daysBox.setWidth(30);
            daysBox.render(g, mx, my, 0);
            by += 20;
        } else if (!isChief && !lower) {
            small(g, "나보다 높거나 같은 직책이에요", rx + 8, by, GRAY);
            by += 12;
        }
        String id = m.id();
        int bw2 = rw - 16;
        int bottom = ry + rh - 22;
        if (!isChief && lower && duty(1)) {
            button(g, rx + 8, bottom, bw2, 16, "추방 (두 번 눌러요)", RED, mx, my, () -> send("vg_kick|" + id));
            bottom -= 20;
        }
        if (!isChief && myRole.equals("CHIEF")) {
            button(g, rx + 8, bottom, bw2, 16, "이장 넘기기 (두 번 눌러요)", GOLD, mx, my, () -> send("vg_transfer|" + id));
        }
    }

    // ---------------- 직책

    private void renderRoles(GuiGraphics g, int x, int y, int mx, int my, float pt) {
        int lx = x + 8, ly = y + 46, lw = 170, rowH = 30;
        g.fill(lx, ly, lx + lw, ly + roles.size() * rowH + 4, PANEL);
        border(g, lx, ly, lw, roles.size() * rowH + 4, LINE);
        for (int i = 0; i < roles.size(); i++) {
            Role r = roles.get(i);
            int ry = ly + 2 + i * rowH;
            boolean sel = r.id().equals(selRole);
            boolean hover = mx >= lx + 2 && mx < lx + lw - 2 && my >= ry && my < ry + rowH - 2;
            g.fill(lx + 2, ry, lx + lw - 2, ry + rowH - 2, sel ? CELL_SEL : hover ? CELL_HI : CELL);
            if (sel) g.fill(lx + 2, ry, lx + 4, ry + rowH - 2, ACCENT);
            g.renderItem(r.icon(), lx + 7, ry + 6);
            g.drawString(font, r.name(), lx + 28, ry + 5, r.color(), false);
            small(g, r.count() + "명" + (r.name().equals(r.base()) ? "" : " · 기본: " + r.base()), lx + 28, ry + 17, GRAY);
            hits.add(new Hit(lx + 2, ry, lw - 4, rowH - 2, () -> {
                selRole = r.id();
                roleNameBox.setValue("");
                applyTab();
            }));
        }
        int rx = lx + lw + 10, ry = ly, rw = x + W - 8 - rx, rh = H - 54;
        g.fill(rx, ry, rx + rw, ry + rh, PANEL);
        border(g, rx, ry, rw, rh, LINE);
        Role r = role(selRole);
        if (r == null) return;
        boolean edit = myRole.equals("CHIEF") && !r.id().equals("CHIEF");
        g.drawString(font, r.name(), rx + 8, ry + 8, r.color(), true);
        small(g, edit ? "클릭해서 켜고 꺼요 (이장만)" : r.id().equals("CHIEF") ? "이장은 모든 권한이 있어요" : "권한은 이장만 바꿀 수 있어요", rx + 8, ry + 20, GRAY);
        if (edit) {
            roleNameBox.setX(rx + rw - 150);
            roleNameBox.setY(ry + 6);
            roleNameBox.setWidth(100);
            roleNameBox.render(g, mx, my, pt);
            String rid = r.id();
            button(g, rx + rw - 46, ry + 6, 40, 14, "이름", ACCENT, mx, my, () -> send("vg_rname|" + rid + "|" + roleNameBox.getValue().replace("|", " ")));
        }
        int cy = ry + 32;
        g.drawString(font, "땅 권한", rx + 8, cy, GRAY, false);
        cy += 12;
        for (int i = 0; i < PERMS.length; i++) {
            boolean on = (r.perms() & (1 << i)) != 0;
            int bx = rx + 8 + (i % 3) * ((rw - 16) / 3), bw = (rw - 16) / 3 - 4;
            int by = cy + (i / 3) * 18;
            String pid = PERMS[i], rid = r.id();
            toggle(g, bx, by, bw, PERM_KO[i], on, mx, my, edit ? () -> send("vg_rp|" + rid + "|" + pid) : null);
        }
        cy += 40;
        g.drawString(font, "마을 관리 권한", rx + 8, cy, GRAY, false);
        cy += 12;
        for (int i = 0; i < DUTIES.length; i++) {
            boolean on = (r.duties() & (1 << i)) != 0;
            int bx = rx + 8 + (i % 2) * ((rw - 16) / 2), bw = (rw - 16) / 2 - 4;
            int by = cy + (i / 2) * 18;
            String did = DUTIES[i], rid = r.id();
            toggle(g, bx, by, bw, DUTY_KO[i], on, mx, my, edit ? () -> send("vg_rd|" + rid + "|" + did) : null);
        }
        cy += 40;
        if (r.id().equals("PARTTIME")) small(g, "알바는 정한 날이 지나면 자동으로 마을에서 빠져요", rx + 8, cy, 0xFF6EC6FF);
        if (edit) {
            String rid = r.id();
            button(g, rx + 8, ry + rh - 22, rw - 16, 16, "기본값으로", GRAY, mx, my, () -> send("vg_rdefault|" + rid));
        }
    }

    // ---------------- 설정

    private void renderSettings(GuiGraphics g, int x, int y, int mx, int my, float pt) {
        boolean set = duty(3);
        int lx = x + 8, ly = y + 46, lw = W / 2 - 12, lh = H - 54;
        g.fill(lx, ly, lx + lw, ly + lh, PANEL);
        border(g, lx, ly, lw, lh, LINE);
        g.drawString(font, "방문", lx + 8, ly + 8, GRAY, false);
        button(g, lx + 8, ly + 20, lw - 16, 16, isOpen ? "✔ 누구나 방문할 수 있어요" : "✘ 주민만 들어와요", isOpen ? ACCENT : RED, mx, my,
                set ? () -> send("vg_open") : null);
        g.drawString(font, "방문자 권한", lx + 8, ly + 44, GRAY, false);
        for (int i = 0; i < PERMS.length; i++) {
            boolean on = (visitor & (1 << i)) != 0;
            int bw = (lw - 20) / 2;
            int bx = lx + 8 + (i % 2) * (bw + 4), by = ly + 56 + (i / 2) * 18;
            String pid = PERMS[i];
            toggle(g, bx, by, bw, PERM_KO[i], on, mx, my, set ? () -> send("vg_visitor|" + pid) : null);
        }
        if (!set) small(g, "마을 설정 권한이 있어야 바꿀 수 있어요", lx + 8, ly + lh - 12, GRAY);

        int rx = lx + lw + 8, rw = x + W - 8 - rx;
        g.fill(rx, ly, rx + rw, ly + lh, PANEL);
        border(g, rx, ly, rw, lh, LINE);
        int cy = ly + 8;
        button(g, rx + 8, cy, rw - 16, 16, "마을로 가기", TEXT, mx, my, () -> send("vg_go"));
        cy += 22;
        if (set) {
            button(g, rx + 8, cy, rw - 16, 16, "스폰을 지금 서 있는 곳으로", TEXT, mx, my, () -> send("vg_spawn"));
            cy += 26;
            g.drawString(font, "마을 이름", rx + 8, cy, GRAY, false);
            cy += 11;
            nameBox.setX(rx + 8);
            nameBox.setY(cy);
            nameBox.setWidth(rw - 70);
            nameBox.render(g, mx, my, pt);
            button(g, rx + rw - 58, cy, 50, 14, "바꾸기", ACCENT, mx, my, () -> send("vg_rename|" + nameBox.getValue().replace("|", " ")));
            cy += 22;
        }
        if (duty(0)) {
            g.drawString(font, "주민 초대", rx + 8, cy, GRAY, false);
            cy += 11;
            inviteBox.setX(rx + 8);
            inviteBox.setY(cy);
            inviteBox.setWidth(rw - 70);
            inviteBox.render(g, mx, my, pt);
            button(g, rx + rw - 58, cy, 50, 14, "초대", ACCENT, mx, my, () -> {
                send("vg_invite|" + inviteBox.getValue().replace("|", " "));
                inviteBox.setValue("");
            });
            cy += 22;
        }
        if (!myRole.equals("CHIEF"))
            button(g, rx + 8, ly + lh - 22, rw - 16, 16, "마을 나가기 (두 번 눌러요)", RED, mx, my, () -> send("vg_leave"));
        else small(g, "마을 삭제는 /마을 삭제 (두 번 입력)", rx + 8, ly + lh - 12, GRAY);
    }

    // ---------------- 발전

    private static final String[] UP_ID = {"SIZE", "MEMBERS"};
    private static final String[] UP_KO = {"땅 넓히기", "인원 늘리기"};

    private static String money(long v) {
        return java.text.NumberFormat.getIntegerInstance(java.util.Locale.KOREA).format(v);
    }

    private void renderUpgrade(GuiGraphics g, int x, int y, int mx, int my, float pt) {
        boolean set = duty(3);
        int lx = x + 8, ly = y + 46, lw = 222, ch = (H - 54 - 6) / 2;
        long since = System.currentTimeMillis() - upFlash;
        for (int k = 0; k < 2; k++) {
            Up u = ups[k];
            int cy = ly + k * (ch + 6);
            g.fill(lx, cy, lx + lw, cy + ch, PANEL);
            border(g, lx, cy, lw, ch, since < 1200 ? mix(GOLD, LINE, since / 1200f) : LINE);
            if (u == null) continue;
            // 아이콘
            ItemStack icon = new ItemStack(k == 0 ? net.minecraft.world.item.Items.GRASS_BLOCK : net.minecraft.world.item.Items.PLAYER_HEAD);
            g.pose().pushMatrix();
            g.pose().translate(lx + 8, cy + 8);
            g.pose().scale(1.5f, 1.5f);
            g.renderItem(icon, 0, 0);
            g.pose().popMatrix();
            g.drawString(font, UP_KO[k], lx + 36, cy + 7, TEXT, true);
            // 단계 점
            for (int i = 0; i < u.max(); i++) {
                int px = lx + 36 + i * 9, py = cy + 19;
                g.fill(px, py, px + 7, py + 5, i < u.lv() ? ACCENT : 0xFF2C3442);
            }
            small(g, u.lv() + "/" + u.max() + "단계", lx + 38 + u.max() * 9, cy + 19, GRAY);
            String cur = k == 0 ? u.cur() + "x" + u.cur() : u.cur() + "명";
            String nxt = u.next() <= 0 ? "" : k == 0 ? u.next() + "x" + u.next() : u.next() + "명";
            String line = u.next() <= 0 ? cur + "  (최대)" : cur + "  →  " + nxt;
            g.drawString(font, line, lx + lw - 8 - font.width(line), cy + 7, u.next() <= 0 ? ACCENT : GOLD, false);
            if (u.next() <= 0) {
                centered(g, "✦ 최대 단계예요 ✦", lx + lw / 2, cy + ch / 2 + 4, ACCENT);
                continue;
            }
            // 비용
            int ry = cy + 30;
            boolean ok = true;
            if (u.money() > 0) {
                boolean has = myMoney >= u.money();
                ok &= has;
                g.fill(lx + 6, ry, lx + lw - 6, ry + 13, 0x44000000);
                g.drawString(font, "돈", lx + 10, ry + 3, GRAY, false);
                String m = money(u.money()) + "원" + (myMoney >= 0 ? "  (" + money(myMoney) + ")" : "");
                g.drawString(font, m, lx + lw - 10 - font.width(m), ry + 3, has ? GOLD : RED, false);
                ry += 15;
            }
            for (Cost c : u.items()) {
                boolean has = c.have() >= c.need();
                ok &= has;
                g.fill(lx + 6, ry, lx + lw - 6, ry + 13, 0x44000000);
                g.pose().pushMatrix();
                g.pose().translate(lx + 8, ry - 1);
                g.pose().scale(0.8f, 0.8f);
                g.renderItem(c.icon(), 0, 0);
                g.pose().popMatrix();
                g.drawString(font, clip(c.name(), 110), lx + 24, ry + 3, TEXT, false);
                String hv = c.have() + " / " + c.need();
                g.drawString(font, hv, lx + lw - 10 - font.width(hv), ry + 3, has ? ACCENT : RED, false);
                ry += 15;
            }
            String id = UP_ID[k];
            int by = cy + ch - 20;
            if (!set) small(g, "'마을 설정' 권한이 있어야 해요", lx + 8, by + 6, GRAY);
            else button(g, lx + 6, by, lw - 12, 16, ok ? "업그레이드 (두 번 눌러요)" : "재료가 모자라요", ok ? ACCENT : RED, mx, my,
                    ok ? () -> send("vg_up|" + id) : null);
        }

        // ---- 꾸미기
        int rx = lx + lw + 8, rw = x + W - 8 - rx, rh = H - 54;
        g.fill(rx, ly, rx + rw, ly + rh, PANEL);
        border(g, rx, ly, rw, rh, LINE);
        g.drawString(font, "마을 꾸미기", rx + 8, ly + 7, PINK, true);
        String ts = "단계 합 " + total;
        g.drawString(font, ts, rx + rw - 8 - font.width(ts), ly + 7, GOLD, false);
        // 진행 막대 (0~8)
        int bx = rx + 8, bw = rw - 16, barY = ly + 20, maxT = Math.max(1, unlock[3]);
        g.fill(bx, barY, bx + bw, barY + 4, 0xFF2C3442);
        g.fill(bx, barY, bx + (int) (bw * Math.min(1, total / (double) maxT)), barY + 4, PINK);
        for (int u2 : unlock) {
            int px = bx + (int) (bw * Math.min(1, u2 / (double) maxT)) - 1;
            g.fill(px, barY - 1, px + 2, barY + 5, total >= u2 ? TEXT : 0xFF5A6270);
        }
        int cy = ly + 30;
        // 이름 색
        cy = decoHead(g, rx, cy, rw, "이름 색", 0);
        if (total >= unlock[0]) {
            int sw = Math.min(14, (rw - 16 - 30) / Math.max(1, colorList.size()) - 2);
            int sx = rx + 8;
            for (String[] c : colorList) {
                int col = colorOf(c[0]);
                boolean on = c[0].equals(nameColor);
                boolean hv = set && mx >= sx && mx < sx + sw && my >= cy && my < cy + 14;
                g.fill(sx, cy, sx + sw, cy + 14, col);
                border(g, sx, cy, sw, 14, on ? TEXT : hv ? GRAY : 0xFF0A0D12);
                if (on) border(g, sx + 1, cy + 1, sw - 2, 12, 0xFF000000);
                if (hv) tips.add(() -> g.setTooltipForNextFrame(font, List.of(Component.literal(c[1]).getVisualOrderText()), mx, my));
                String key = c[0];
                if (set) hits.add(new Hit(sx, cy, sw, 14, () -> send("vg_deco|color|" + key)));
                sx += sw + 2;
            }
            button(g, rx + rw - 36, cy, 28, 14, "끄기", GRAY, mx, my, set && !nameColor.isEmpty() ? () -> send("vg_deco|color|") : null);
            cy += 20;
        }
        // 입장 글
        cy = decoHead(g, rx, cy, rw, "입장 글", 1);
        if (total >= unlock[1]) {
            if (set) {
                msgBox.setX(rx + 8);
                msgBox.setY(cy);
                msgBox.setWidth(rw - 70);
                msgBox.render(g, mx, my, pt);
                button(g, rx + rw - 58, cy, 50, 14, "저장", ACCENT, mx, my, () -> send("vg_deco|message|" + msgBox.getValue().replace("|", " ")));
                cy += 16;
            }
            small(g, enterMsg.isEmpty() ? "지금: 없음" : "지금: " + strip(enterMsg), rx + 8, cy + 1, GRAY);
            cy += 10;
        }
        // 입장 효과
        cy = decoHead(g, rx, cy, rw, "입장 효과", 2);
        if (total >= unlock[2]) {
            cy = choiceRow(g, rx, cy, rw, fxList, enterFx, "effect", set, mx, my);
        }
        // 시간 고정
        cy = decoHead(g, rx, cy, rw, "시간 고정", 3);
        if (total >= unlock[3]) {
            choiceRow(g, rx, cy, rw, timeList, timeLock, "time", set, mx, my);
        }
    }

    /** 꾸미기 제목 줄. 잠겼으면 자물쇠 */
    private int decoHead(GuiGraphics g, int rx, int cy, int rw, String title, int i) {
        boolean open = total >= unlock[i];
        g.drawString(font, (open ? "" : "[잠김] ") + title, rx + 8, cy, open ? TEXT : 0xFF6A7380, false);
        if (!open) {
            String need = "단계 합 " + unlock[i] + "에 열려요";
            small(g, need, rx + rw - 8 - (int) (font.width(need) * 0.5f), cy + 2, 0xFF6A7380);
            return cy + 14;
        }
        return cy + 11;
    }

    private int choiceRow(GuiGraphics g, int rx, int cy, int rw, List<String[]> list, String cur, String kind, boolean set, int mx, int my) {
        int n = list.size() + 1;
        int bw = (rw - 16 - (n - 1) * 3) / n;
        int bx = rx + 8;
        for (String[] c : list) {
            boolean on = c[0].equals(cur);
            String key = c[0];
            button(g, bx, cy, bw, 14, (on ? "✔ " : "") + c[1], on ? ACCENT : TEXT, mx, my, set && !on ? () -> send("vg_deco|" + kind + "|" + key) : null);
            bx += bw + 3;
        }
        button(g, bx, cy, bw, 14, cur.isEmpty() ? "✔ 끄기" : "끄기", cur.isEmpty() ? ACCENT : GRAY, mx, my, set && !cur.isEmpty() ? () -> send("vg_deco|" + kind + "|") : null);
        return cy + 20;
    }

    private static int mix(int a, int b, float k) {
        k = Math.max(0, Math.min(1, k));
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * k) << 16) | ((int) (ag + (bg - ag) * k) << 8) | (int) (ab + (bb - ab) * k);
    }

    // ------------------------------------------------------------------ 조각

    private static String left(long minutes) {
        long h = minutes / 60;
        return h >= 24 ? (h / 24) + "일 " + (h % 24) + "시간 남음" : h > 0 ? h + "시간 남음" : minutes + "분 남음";
    }

    private void toggle(GuiGraphics g, int x, int y, int w, String label, boolean on, int mx, int my, Runnable r) {
        boolean hover = r != null && mx >= x && mx < x + w && my >= y && my < y + 16;
        g.fill(x, y, x + w, y + 16, on ? 0xFF1F3527 : 0xFF161D28);
        border(g, x, y, w, 16, hover ? ACCENT : on ? 0xFF3F6B4C : LINE);
        g.fill(x + 4, y + 5, x + 10, y + 11, on ? ACCENT : 0xFF3A4250);
        g.drawString(font, clip(label, w - 16), x + 14, y + 4, on ? TEXT : GRAY, false);
        if (r != null) hits.add(new Hit(x, y, w, 16, r));
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, int mx, int my, Runnable r) {
        boolean hover = r != null && mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? 0xFF2E3B50 : 0xFF161D28);
        border(g, x, y, w, h, hover ? ACCENT : LINE);
        String s = clip(label, w - 4);
        g.drawString(font, s, x + w / 2 - font.width(s) / 2, y + (h - 8) / 2, r == null ? 0xFF6A7380 : color, false);
        if (r != null) hits.add(new Hit(x, y, w, h, r));
    }

    /** 작은 새싹 */
    private static void leaf(GuiGraphics g, int x, int y) {
        g.fill(x + 4, y + 4, x + 5, y + 10, 0xFF5A8F3A);
        g.fill(x, y + 1, x + 4, y + 4, 0xFF7BC88A);
        g.fill(x + 5, y, x + 9, y + 3, 0xFF7BC88A);
    }

    private void centered(GuiGraphics g, String s, int cx, int y, int color) {
        g.drawString(font, s, cx - font.width(s) / 2, y, color, false);
    }

    private void small(GuiGraphics g, String s, int x, int y, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.5f, 0.5f);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private String clip(String s, int w) {
        if (s == null) return "";
        if (font.width(s) <= w) return s;
        while (!s.isEmpty() && font.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static void border(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y, x + 1, y + h, c);
        g.fill(x + w - 1, y, x + w, y + h, c);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        for (Hit h : new ArrayList<>(hits)) {
            if (h.in(mx, my)) {
                h.action().run();
                for (EditBox b : new EditBox[]{daysBox, roleNameBox, nameBox, inviteBox, msgBox}) if (b != null) b.setFocused(false);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (tab == 0) scroll += sy > 0 ? -1 : 1;
        return true;
    }
}
