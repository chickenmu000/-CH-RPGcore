package com.ch.rpgcore.skill;

import com.ch.rpgcore.equip.WeaponType;
import com.ch.rpgcore.stat.Stat;
import org.bukkit.Material;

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
    private List<String> description = new ArrayList<>();
    /** MythicMobs 스킬 이름 (필수). 모양·타수·이펙트는 MythicMobs 가 맡아요. */
    private String mythicSkill = null;
    private SkillKind kind = SkillKind.NORMAL;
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
    public Material icon() { return icon; }
    public void icon(Material v) { icon = v; }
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
        m.put("icon", icon.name());
        m.put("description", new ArrayList<>(description));
        m.put("mythic-skill", mythicSkill == null ? "-" : mythicSkill);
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
