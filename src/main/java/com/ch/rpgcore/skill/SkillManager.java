package com.ch.rpgcore.skill;

import com.ch.rpgcore.CHRPGCore;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

/**
 * 스킬 목록(skills.yml)과 플레이어별 스킬 데이터(skill-data/<uuid>.yml).
 */
public final class SkillManager {

    /** 0~3 = 1~4키, 4 = R, 5 = F, 6 = 좌클릭, 7 = 우클릭 */
    public static final int SLOTS = 8;

    public static final int PRESETS = 3;

    /** 플레이어 한 명의 스킬 데이터. */
    public static final class Data {
        /** (예전 스킬북 데이터, 이제 안 써요) */
        public final Set<String> learned = new LinkedHashSet<>();
        /** 지금 직업 · 지금 프리셋의 칸 (presets 안의 배열을 그대로 가리켜요) */
        public String[] slots = new String[SLOTS];
        /** 직업 키("SWORD" 등, 무기 없으면 "NONE") -> 프리셋 3개 × 8칸 */
        public final Map<String, String[][]> presets = new HashMap<>();
        /** 직업 키 -> 고른 프리셋 번호 */
        public final Map<String, Integer> active = new HashMap<>();
        /** 스킬 키 -> 강화 단계 */
        public final Map<String, Integer> levels = new HashMap<>();
        public String job = "NONE";
        /** 스킬 이름 -> 쿨타임 끝나는 시각 (저장 안 함) */
        public final Map<String, Long> cooldownEnds = new HashMap<>();
        /** 스킬창에서 고른 칸 (-1 = 없음) */
        public int selectedSlot = -1;

        public long remaining(String skill, long now) {
            Long end = cooldownEnds.get(skill);
            return end == null ? 0 : Math.max(0, end - now);
        }

        public String[][] presetsOf(String job) {
            return presets.computeIfAbsent(job, k -> new String[PRESETS][SLOTS]);
        }

        public int activeOf(String job) {
            return Math.max(0, Math.min(PRESETS - 1, active.getOrDefault(job, 0)));
        }

        /** 직업을 바꾸면 그 직업의 고른 프리셋으로 칸이 바뀌어요 */
        public void use(String job, int preset) {
            this.job = job;
            preset = Math.max(0, Math.min(PRESETS - 1, preset));
            active.put(job, preset);
            slots = presetsOf(job)[preset];
        }

        public int level(Skill s) {
            return s == null ? 0 : levels.getOrDefault(s.key(), 0);
        }
    }

    private final CHRPGCore plugin;
    private final Map<String, Skill> skills = new LinkedHashMap<>(); // 소문자 이름 -> 스킬
    private final Map<UUID, Data> data = new HashMap<>();

    public SkillManager(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    // ── 스킬 목록 ─────────────────────────────────────────────────────

    private File skillFile() {
        return new File(plugin.getDataFolder(), "skills.yml");
    }

    public void loadSkills() {
        skills.clear();
        File f = skillFile();
        if (!f.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(f);
        for (Map<?, ?> m : yml.getMapList("skills")) {
            Skill s = Skill.fromMap(m);
            if (s != null) skills.put(key(s.name()), s);
        }
    }

    public void saveSkills() {
        YamlConfiguration yml = new YamlConfiguration();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Skill s : skills.values()) list.add(s.toMap());
        yml.set("skills", list);
        yml.options().setHeader(List.of(
                "CH-RPGcore 스킬 목록",
                "게임 안에서 /스킬생성, /스킬설정 으로 바꾸는 걸 추천해요.",
                "직접 고쳤다면 /rpg 리로드"));
        try {
            yml.save(skillFile());
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "skills.yml 저장 실패", e);
        }
    }

    public static String key(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    public Skill get(String name) {
        if (name == null) return null;
        Skill s = skills.get(key(name));
        if (s != null) return s;
        for (Skill x : skills.values()) if (x.id() != null && x.id().equalsIgnoreCase(name.trim())) return x;
        return null;
    }

    /** 이 직업으로 쓰는 스킬 (전용 + 전체 직업) */
    public List<Skill> jobSkills(com.ch.rpgcore.equip.WeaponType job) {
        List<Skill> out = new ArrayList<>();
        if (job == null) return out;
        for (Skill s : skills.values()) if (!s.jobs().isEmpty() && s.usableBy(job)) out.add(s);
        return out;
    }

    /**
     * 기본 직업 스킬(jar 안 job-skills.yml)을 처음 한 번 넣어요.
     * 이미 같은 id 나 이름이 있으면 건드리지 않아요 (직접 고친 값 유지).
     */
    public int installJobSkills(boolean force) {
        int n = 0;
        try (var in = plugin.getResource("job-skills.yml")) {
            if (in == null) return 0;
            YamlConfiguration y = YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            for (Map<?, ?> m : y.getMapList("skills")) {
                Skill s = Skill.fromMap(m);
                if (s == null) continue;
                Skill old = get(s.id() != null ? s.id() : s.name());
                if (old == null) old = get(s.name());
                if (old != null && !force) {
                    // 계수가 없던 예전 직업 스킬이면 계수·강화값만 새로 넣어요
                    if (!old.hasCoefficient() && s.hasCoefficient()) {
                        old.coefficient(s.coefficient());
                        old.upDamage(s.upDamage());
                        n++;
                    }
                    // 기본값이 고쳐진 스킬 (밸런스 조정 등): 쿨타임 · 계수 · 설명 · 종류 · MythicMobs 연결을 새로
                    if (s.rev() > old.rev()) {
                        old.cooldown(s.cooldown());
                        if (s.hasCoefficient()) old.coefficient(s.coefficient());
                        old.upDamage(s.upDamage());
                        old.kind(s.kind());
                        old.trigger(s.trigger());
                        old.iconTex(s.iconTex());
                        old.upCooldown(s.upCooldown());
                        old.description(s.description());
                        old.mythicSkill(s.mythicSkill());
                        old.rev(s.rev());
                        n++;
                    }
                    continue;
                }
                if (old != null) skills.remove(key(old.name()));
                skills.put(key(s.name()), s);
                n++;
            }
            // 없앤 기본 직업 스킬: 서버에 남아 있으면 지워요 (슬롯에 끼워 둔 건 빈 칸으로 보여요)
            for (String gone : y.getStringList("removed")) {
                Skill old = get(gone);
                if (old == null) continue;
                skills.remove(key(old.name()));
                n++;
            }
        } catch (IOException e) {
            plugin.getLogger().warning("job-skills.yml 읽기 실패: " + e);
        }
        if (n > 0) saveSkills();
        return n;
    }

    public Collection<Skill> all() {
        return skills.values();
    }

    public boolean create(String name) {
        if (skills.containsKey(key(name))) return false;
        skills.put(key(name), new Skill(name.trim()));
        saveSkills();
        return true;
    }

    public void delete(Skill s) {
        skills.remove(key(s.name()));
        saveSkills();
    }

    // ── 플레이어 데이터 ───────────────────────────────────────────────

    private File dataFile(UUID uuid) {
        return new File(plugin.getDataFolder(), "skill-data/" + uuid + ".yml");
    }

    public Data data(UUID uuid) {
        return data.computeIfAbsent(uuid, this::loadData);
    }

    /** 플레이어 데이터 (지금 낀 무기 직업의 프리셋으로 맞춰서) */
    public Data data(Player p) {
        Data d = data(p.getUniqueId());
        com.ch.rpgcore.equip.WeaponType w = plugin.job(p);
        String job = w == null ? "NONE" : w.name();
        if (!job.equals(d.job) || d.slots != d.presetsOf(job)[d.activeOf(job)]) d.use(job, d.activeOf(job));
        // 종류가 바뀐 스킬(일반 → 궁극기 등)은 맞지 않는 칸에서 빼요
        for (int i = 0; i < SLOTS; i++) {
            Skill s = get(d.slots[i]);
            if (s != null && !s.kind().allows(i)) d.slots[i] = null;
        }
        return d;
    }

    private Data loadData(UUID uuid) {
        Data d = new Data();
        File f = dataFile(uuid);
        if (f.exists()) {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(f);
            var ps = yml.getConfigurationSection("presets");
            if (ps != null) for (String job : ps.getKeys(false)) {
                String[][] arr = d.presetsOf(job);
                for (int i = 0; i < PRESETS; i++) {
                    List<String> l = ps.getStringList(job + "." + i);
                    for (int j = 0; j < SLOTS && j < l.size(); j++) {
                        String v = l.get(j);
                        arr[i][j] = (v == null || v.isEmpty() || v.equals("-")) ? null : v;
                    }
                }
            }
            var ac = yml.getConfigurationSection("active");
            if (ac != null) for (String job : ac.getKeys(false)) d.active.put(job, ac.getInt(job));
            var lv = yml.getConfigurationSection("levels");
            if (lv != null) for (String k : lv.getKeys(false)) d.levels.put(k, lv.getInt(k));
        }
        d.use("NONE", d.activeOf("NONE"));
        return d;
    }

    public void saveData(UUID uuid) {
        Data d = data.get(uuid);
        if (d == null) return;
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<String, String[][]> e : d.presets.entrySet()) {
            for (int i = 0; i < PRESETS; i++) {
                List<String> l = new ArrayList<>();
                for (String v : e.getValue()[i]) l.add(v == null ? "-" : v);
                yml.set("presets." + e.getKey() + "." + i, l);
            }
        }
        for (Map.Entry<String, Integer> e : d.active.entrySet()) yml.set("active." + e.getKey(), e.getValue());
        for (Map.Entry<String, Integer> e : d.levels.entrySet()) yml.set("levels." + e.getKey(), e.getValue());
        File f = dataFile(uuid);
        f.getParentFile().mkdirs();
        try {
            yml.save(f);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "스킬 데이터 저장 실패: " + uuid, e);
        }
    }

    public void unload(UUID uuid) {
        saveData(uuid);
        data.remove(uuid);
    }

    public void saveAll() {
        for (UUID uuid : data.keySet()) saveData(uuid);
    }

    /** 스킬북이 없어져서 직업 스킬은 전부 쓸 수 있어요 (직업 확인은 따로) */
    public boolean knows(Data d, Skill s) {
        return s != null;
    }

    /** 칸에 있는 스킬 (지워진 스킬이면 null). */
    public Skill slotSkill(Data d, int slot) {
        return get(d.slots[slot]);
    }

    public void learn(UUID uuid, Skill s) {
        saveData(uuid);
    }

    public void forget(UUID uuid, Skill s) {
        Data d = data(uuid);
        for (String[][] job : d.presets.values()) for (String[] slots : job) for (int i = 0; i < SLOTS; i++) {
            if (slots[i] != null && get(slots[i]) == s) slots[i] = null;
        }
        saveData(uuid);
    }

    /** 종류가 바뀐 스킬을 안 맞는 칸에서 빼기 (접속 중인 플레이어). 뺀 칸 수. */
    public int unequipMismatched(Skill s) {
        int n = 0;
        for (Map.Entry<UUID, Data> e : data.entrySet()) {
            Data d = e.getValue();
            boolean changed = false;
            for (String[][] job : d.presets.values()) for (String[] slots : job) for (int i = 0; i < SLOTS; i++) {
                if (slots[i] != null && get(slots[i]) == s && !s.kind().allows(i)) {
                    slots[i] = null;
                    changed = true;
                    n++;
                }
            }
            if (changed) saveData(e.getKey());
        }
        return n;
    }
}
