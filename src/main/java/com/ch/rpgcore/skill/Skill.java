package com.ch.rpgcore.skill;

import com.ch.rpgcore.equip.WeaponType;
import com.ch.rpgcore.stat.Stat;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/**
 * 스킬 하나. 모양·타수·이펙트는 전부 MythicMobs 스킬이 맡아요.
 *
 * MythicMobs 스킬 안의 chrpgdamage{ratio=150} 한 번마다
 *   피해 = (기본피해 + 기준 스탯) × ratio%   (치명타 별도)
 */
public final class Skill {

    private String name;
    private double baseDamage = 5;
    private double cooldown = 5;
    private Material icon = Material.NETHER_STAR;
    /** 스킬 만들 때 손에 들고 있던 아이템 (커스텀 모델 그대로). 없으면 icon 재질만. */
    private ItemStack iconItem = null;
    private List<String> description = new ArrayList<>();
    /** MythicMobs 스킬 이름 (필수). 모양·타수·이펙트는 MythicMobs 가 맡아요. */
    private String mythicSkill = null;
    private SkillKind kind = SkillKind.NORMAL;
    // MythicMobs "몹" 을 연결했을 때: 몹을 소환해서 앞으로 날려요
    private double speed = 15;      // 초당 블록 (0 = 날리지 않고 앞에 소환만)
    private double distance = 20;   // 최대 거리 (블록)
    private double hitRatio = 100;  // 맞은 몬스터에게 주는 비율 % (0 = 피해 없음, 몹 스킬의 chrpgdamage 만)
    private boolean pierce = false; // 관통
    /** 피해 기준 스탯. null = 무기에 따라 (피스톨·단검·대검 공격력, 스태프·하프 마력) */
    private Stat scaling = null;
    /** 쓸 수 있는 직업(무기 종류). 비어 있으면 모든 직업. */
    private EnumSet<WeaponType> jobs = EnumSet.noneOf(WeaponType.class);

    public Skill(String name) {
        this.name = name;
    }

    // ── 값 ────────────────────────────────────────────────────────────
    public String name() { return name; }
    public void name(String v) { name = v; }
    public double baseDamage() { return baseDamage; }
    public void baseDamage(double v) { baseDamage = v; }
    public double cooldown() { return cooldown; }
    public void cooldown(double v) { cooldown = v; }
    public long cooldownMillis() { return Math.round(cooldown * 1000); }
    public Material icon() { return iconItem != null ? iconItem.getType() : icon; }
    public void icon(Material v) { icon = v; iconItem = null; }
    /** 손에 든 아이템을 아이콘으로 (1개로 복사) */
    public void iconItem(ItemStack v) {
        if (v == null || v.getType().isAir()) return;
        iconItem = v.clone();
        iconItem.setAmount(1);
        icon = iconItem.getType();
    }
    public boolean hasIconItem() { return iconItem != null; }
    /** 아이콘 아이템 복사본 (스킬창·스킬북 바탕) */
    public ItemStack iconStack() {
        return iconItem != null ? iconItem.clone() : new ItemStack(icon);
    }

    /**
     * 클라 모드 스킬 바용 아이콘: 아이템ID#아이템모델#커스텀모델데이터숫자,..#문자열,..
     * (예: minecraft:paper#myserver:fire_slash##)
     */
    public String iconSpec() {
        StringBuilder sb = new StringBuilder(icon().getKey().toString());
        String model = "", floats = "", strings = "";
        if (iconItem != null && iconItem.hasItemMeta()) {
            org.bukkit.inventory.meta.ItemMeta meta = iconItem.getItemMeta();
            try {
                if (meta.hasItemModel() && meta.getItemModel() != null) model = meta.getItemModel().toString();
            } catch (Throwable ignored) {
            }
            try {
                if (meta.hasCustomModelData()) {
                    var cmd = meta.getCustomModelDataComponent();
                    StringBuilder f = new StringBuilder();
                    for (Float x : cmd.getFloats()) f.append(f.length() > 0 ? "," : "").append(x);
                    floats = f.toString();
                    StringBuilder st = new StringBuilder();
                    for (String x : cmd.getStrings()) st.append(st.length() > 0 ? "," : "").append(x.replaceAll("[#,|~]", ""));
                    strings = st.toString();
                }
            } catch (Throwable ignored) {
            }
        }
        return sb.append('#').append(model).append('#').append(floats).append('#').append(strings).toString();
    }
    public List<String> description() { return description; }
    public void description(List<String> v) { description = new ArrayList<>(v); }
    public String mythicSkill() { return mythicSkill; }
    public void mythicSkill(String v) { mythicSkill = (v == null || v.isBlank() || v.equals("-")) ? null : v.trim(); }
    public boolean usesMythic() { return mythicSkill != null; }
    public SkillKind kind() { return kind; }
    public double speed() { return speed; }
    public void speed(double v) { speed = v; }
    public double distance() { return distance; }
    public void distance(double v) { distance = v; }
    public double hitRatio() { return hitRatio; }
    public void hitRatio(double v) { hitRatio = v; }
    public boolean pierce() { return pierce; }
    public void pierce(boolean v) { pierce = v; }
    public Stat scaling() { return scaling; }
    public void scaling(Stat v) { scaling = (v == Stat.ATTACK || v == Stat.MAGIC) ? v : null; }
    /** "공격력 비례" / "마력 비례" / "무기에 따라" */
    public String scalingText() {
        return scaling == null ? "무기에 따라" : scaling.display() + " 비례";
    }
    public Set<WeaponType> jobs() { return Collections.unmodifiableSet(jobs); }
    public void jobs(Collection<WeaponType> v) {
        jobs = v == null || v.isEmpty() ? EnumSet.noneOf(WeaponType.class) : EnumSet.copyOf(v);
    }
    /** 이 직업(무기)으로 쓸 수 있는지. 무기가 없으면 "전체 직업" 스킬만. */
    public boolean usableBy(WeaponType job) {
        return jobs.isEmpty() || (job != null && jobs.contains(job));
    }
    public String jobsText() { return WeaponType.join(jobs); }
    public void kind(SkillKind v) { kind = v == null ? SkillKind.NORMAL : v; }

    public static String fmt(double v) {
        return com.ch.rpgcore.stat.Stat.number(v);
    }

    // ── 저장 ──────────────────────────────────────────────────────────

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("kind", kind.korean());
        m.put("scaling", scaling == null ? "무기" : scaling.korean());
        List<String> jobNames = new ArrayList<>();
        for (WeaponType w : jobs) jobNames.add(w.korean());
        m.put("jobs", jobNames);
        m.put("base-damage", baseDamage);
        m.put("cooldown", cooldown);
        m.put("icon", icon().name());
        if (iconItem != null) m.put("icon-item", iconItem);
        m.put("description", new ArrayList<>(description));
        m.put("mythic-skill", mythicSkill == null ? "-" : mythicSkill);
        m.put("mob-speed", speed);
        m.put("mob-distance", distance);
        m.put("mob-ratio", hitRatio);
        m.put("mob-pierce", pierce);
        return m;
    }

    public static Skill fromMap(Map<?, ?> m) {
        Object nameObj = m.get("name");
        if (nameObj == null) return null;
        Skill s = new Skill(String.valueOf(nameObj));
        s.baseDamage = num(m.get("base-damage"), 5);
        s.cooldown = num(m.get("cooldown"), 5);
        Material mat = Material.matchMaterial(str(m.get("icon"), "NETHER_STAR"));
        if (mat != null && mat.isItem() && !mat.isAir()) s.icon = mat;
        if (m.get("icon-item") instanceof ItemStack it) s.iconItem(it);
        s.mythicSkill(str(m.get("mythic-skill"), "-"));
        s.speed = num(m.get("mob-speed"), 15);
        s.distance = num(m.get("mob-distance"), 20);
        s.hitRatio = num(m.get("mob-ratio"), 100);
        s.pierce = Boolean.parseBoolean(str(m.get("mob-pierce"), "false"));
        s.scaling(Stat.parse(str(m.get("scaling"), "무기"))); // 예전 스킬은 "무기에 따라"
        SkillKind k = SkillKind.parse(str(m.get("kind"), "일반"));
        if (k != null) s.kind = k;
        Object jobsObj = m.get("jobs");
        if (jobsObj instanceof List<?> jl) {
            for (Object o : jl) {
                WeaponType w = WeaponType.parse(String.valueOf(o));
                if (w != null) s.jobs.add(w);
            }
        }
        Object d = m.get("description");
        if (d instanceof List<?> dl) {
            for (Object o : dl) s.description.add(String.valueOf(o));
        }
        return s;
    }

    private static String str(Object o, String def) {
        return o == null ? def : String.valueOf(o);
    }

    private static double num(Object o, double def) {
        if (o == null) return def;
        try {
            return Double.parseDouble(String.valueOf(o));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
