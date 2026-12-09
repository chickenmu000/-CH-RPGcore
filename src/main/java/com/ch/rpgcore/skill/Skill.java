package com.ch.rpgcore.skill;

import com.ch.rpgcore.equip.WeaponType;
import com.ch.rpgcore.stat.Stat;
import org.bukkit.Material;

import java.util.*;

/**
 * 스킬 하나.
 *
 * 타격마다 피해 = (기본피해 + 기준 스탯) × 그 타의 비율%
 *   예) 기준 마력 20, 기본피해 5, 비율 [50, 50, 150]
 *       -> 12.5, 12.5, 37.5 (치명타 별도)
 */
public final class Skill {

    private String name;
    private Stat baseStat = Stat.ATTACK;
    private List<Double> hits = new ArrayList<>(List.of(100.0));
    private double baseDamage = 5;
    private double cooldown = 5;
    private int interval = 4;          // 타격 사이 간격 (틱, 20틱 = 1초)
    private double range = 4;          // 사거리 (블록)
    private double angle = 90;         // 전방 각도 (도)
    private int maxTargets = 5;
    private String particle = "sweep_attack";
    private String sound = "entity.player.attack.sweep";
    private Material icon = Material.NETHER_STAR;
    private List<String> description = new ArrayList<>();
    /** MythicMobs 스킬 이름. 있으면 모양(이동·투사체·범위·이펙트)은 MythicMobs 가 맡아요. */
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
    public Stat baseStat() { return baseStat; }
    public void baseStat(Stat v) { baseStat = v; }
    public List<Double> hits() { return hits; }
    public void hits(List<Double> v) { hits = new ArrayList<>(v); }
    public double baseDamage() { return baseDamage; }
    public void baseDamage(double v) { baseDamage = v; }
    public double cooldown() { return cooldown; }
    public void cooldown(double v) { cooldown = v; }
    public long cooldownMillis() { return Math.round(cooldown * 1000); }
    public int interval() { return interval; }
    public void interval(int v) { interval = v; }
    public double range() { return range; }
    public void range(double v) { range = v; }
    public double angle() { return angle; }
    public void angle(double v) { angle = v; }
    public int maxTargets() { return maxTargets; }
    public void maxTargets(int v) { maxTargets = v; }
    public String particle() { return particle; }
    public void particle(String v) { particle = v; }
    public String sound() { return sound; }
    public void sound(String v) { sound = v; }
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

    public String hitsText() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hits.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(fmt(hits.get(i))).append('%');
        }
        return sb.toString();
    }

    public double totalRatio() {
        double t = 0;
        for (double h : hits) t += h;
        return t;
    }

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
        m.put("stat", baseStat.korean());
        m.put("hits", new ArrayList<>(hits));
        m.put("base-damage", baseDamage);
        m.put("cooldown", cooldown);
        m.put("interval", interval);
        m.put("range", range);
        m.put("angle", angle);
        m.put("max-targets", maxTargets);
        m.put("particle", particle);
        m.put("sound", sound);
        m.put("icon", icon.name());
        m.put("description", new ArrayList<>(description));
        m.put("mythic-skill", mythicSkill == null ? "-" : mythicSkill);
        return m;
    }

    public static Skill fromMap(Map<?, ?> m) {
        Object nameObj = m.get("name");
        if (nameObj == null) return null;
        Skill s = new Skill(String.valueOf(nameObj));
        Stat st = Stat.parse(str(m.get("stat"), "공격력"));
        if (st == Stat.ATTACK || st == Stat.MAGIC) s.baseStat = st;
        Object hitsObj = m.get("hits");
        if (hitsObj instanceof List<?> list && !list.isEmpty()) {
            List<Double> h = new ArrayList<>();
            for (Object o : list) {
                try {
                    h.add(Double.parseDouble(String.valueOf(o)));
                } catch (NumberFormatException ignored) {
                }
            }
            if (!h.isEmpty()) s.hits = h;
        }
        s.baseDamage = num(m.get("base-damage"), 5);
        s.cooldown = num(m.get("cooldown"), 5);
        s.interval = (int) num(m.get("interval"), 4);
        s.range = num(m.get("range"), 4);
        s.angle = num(m.get("angle"), 90);
        s.maxTargets = (int) num(m.get("max-targets"), 5);
        s.particle = str(m.get("particle"), "sweep_attack");
        s.sound = str(m.get("sound"), "entity.player.attack.sweep");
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
