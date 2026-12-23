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
    /** 피해 기준 스탯. null = 무기에 따라 (활·검 공격력, 스태프·하프 마력) */
    private Stat scaling = null;
    /** 쓸 수 있는 직업(무기 종류). 비어 있으면 모든 직업. */
    private EnumSet<WeaponType> jobs = EnumSet.noneOf(WeaponType.class);
    /** 영문 id (MythicMobs chrpgdamage{sk=id} 로 찾을 때). 없으면 이름으로만. */
    private String id = null;
    /** 공격력(마력) 계수 % — 한 번 쓸 때 전체 타수 합계. 피해 = 스탯 × 계수% (+ 기본피해) */
    private double coefficient = 100;
    private boolean hasCoefficient = false;
    /** 강화 1단계마다 계수 +%p / 쿨타임 -% */
    private double upDamage = 4, upCooldown = 0;
    /** 클라 모드 아이콘 그림 (chrpg:textures/gui/skill/<이름>.png) */
    private String iconTex = null;
    /** 패시브 발동: damaged (맞을 때) / timer:틱 */
    private String trigger = "";
    /** 기본 직업 스킬 수정 번호 (jar 쪽이 더 크면 쿨타임·설명을 새 값으로) */
    private int rev = 0;

    public Skill(String name) {
        this.name = name;
    }

    // ── 값 ────────────────────────────────────────────────────────────
    public String id() { return id; }
    public void id(String v) { id = v == null || v.isBlank() ? null : v.trim(); }
    /** 강화·프리셋 저장에 쓰는 키 */
    public String key() { return id != null ? id : SkillManager.key(name); }
    public double coefficient() { return coefficient; }
    public void coefficient(double v) { coefficient = Math.max(0, v); hasCoefficient = true; }
    /** skills.yml 에 계수가 적혀 있었는지 (예전 스킬 업데이트용) */
    public boolean hasCoefficient() { return hasCoefficient; }
    public double upDamage() { return upDamage; }
    public void upDamage(double v) { upDamage = Math.max(0, v); }
    public double upCooldown() { return upCooldown; }
    public void upCooldown(double v) { upCooldown = Math.max(0, v); }
    public String iconTex() { return iconTex; }
    public void iconTex(String v) { iconTex = v == null || v.isBlank() ? null : v.trim(); }
    public int rev() { return rev; }
    public void rev(int v) { rev = v; }
    public String trigger() { return trigger; }
    public void trigger(String v) { trigger = v == null ? "" : v.trim().toLowerCase(java.util.Locale.ROOT); }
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
        return sb.append('#').append(model).append('#').append(floats).append('#').append(strings)
                .append('#').append(iconTex == null ? "" : iconTex).toString();
    }
    public List<String> description() { return description; }
    public void description(List<String> v) { description = new ArrayList<>(v); }
    public String mythicSkill() { return mythicSkill; }
    public void mythicSkill(String v) { mythicSkill = (v == null || v.isBlank() || v.equals("-")) ? null : v.trim(); }
    public boolean usesMythic() { return mythicSkill != null; }
    public SkillKind kind() { return kind; }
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
        if (id != null) m.put("id", id);
        m.put("coefficient", coefficient);
        m.put("upgrade-damage", upDamage);
        m.put("upgrade-cooldown", upCooldown);
        if (iconTex != null) m.put("icon-tex", iconTex);
        if (!trigger.isEmpty()) m.put("trigger", trigger);
        if (rev > 0) m.put("rev", rev);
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
        if (m.get("id") != null) s.id(String.valueOf(m.get("id")));
        if (m.get("coefficient") != null) s.coefficient(num(m.get("coefficient"), 100));
        s.upDamage = num(m.get("upgrade-damage"), 4);
        s.upCooldown = num(m.get("upgrade-cooldown"), 0);
        if (m.get("icon-tex") != null) s.iconTex(String.valueOf(m.get("icon-tex")));
        if (m.get("trigger") != null) s.trigger(String.valueOf(m.get("trigger")));
        s.rev = (int) num(m.get("rev"), 0);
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
