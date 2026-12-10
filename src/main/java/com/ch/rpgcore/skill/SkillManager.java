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

    /** 플레이어 한 명의 스킬 데이터. */
    public static final class Data {
        public final Set<String> learned = new LinkedHashSet<>();
        public final String[] slots = new String[SLOTS];
        /** 스킬 이름 -> 쿨타임 끝나는 시각 (저장 안 함) */
        public final Map<String, Long> cooldownEnds = new HashMap<>();
        /** 스킬창에서 고른 칸 (-1 = 없음) */
        public int selectedSlot = -1;

        public long remaining(String skill, long now) {
            Long end = cooldownEnds.get(skill);
            return end == null ? 0 : Math.max(0, end - now);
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
        return name == null ? null : skills.get(key(name));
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

    public Data data(Player p) {
        return data(p.getUniqueId());
    }

    private Data loadData(UUID uuid) {
        Data d = new Data();
        File f = dataFile(uuid);
        if (!f.exists()) return d;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(f);
        d.learned.addAll(yml.getStringList("learned"));
        List<String> slots = yml.getStringList("slots");
        for (int i = 0; i < SLOTS && i < slots.size(); i++) {
            String s = slots.get(i);
            d.slots[i] = (s == null || s.isEmpty() || s.equals("-")) ? null : s;
        }
        return d;
    }

    public void saveData(UUID uuid) {
        Data d = data.get(uuid);
        if (d == null) return;
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("learned", new ArrayList<>(d.learned));
        List<String> slots = new ArrayList<>();
        for (String s : d.slots) slots.add(s == null ? "-" : s);
        yml.set("slots", slots);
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

    /** 배운 스킬인지 (대소문자 무시) — 이름이 바뀌거나 지워진 스킬은 false. */
    public boolean knows(Data d, Skill s) {
        for (String n : d.learned) if (key(n).equals(key(s.name()))) return true;
        return false;
    }

    /** 칸에 있는 스킬 (지워진 스킬이면 null). */
    public Skill slotSkill(Data d, int slot) {
        return get(d.slots[slot]);
    }

    public void learn(UUID uuid, Skill s) {
        Data d = data(uuid);
        if (!knows(d, s)) d.learned.add(s.name());
        saveData(uuid);
    }

    public void forget(UUID uuid, Skill s) {
        Data d = data(uuid);
        d.learned.removeIf(n -> key(n).equals(key(s.name())));
        for (int i = 0; i < SLOTS; i++) {
            if (d.slots[i] != null && key(d.slots[i]).equals(key(s.name()))) d.slots[i] = null;
        }
        saveData(uuid);
    }

    /** 종류가 바뀐 스킬을 안 맞는 칸에서 빼기 (접속 중인 플레이어). 뺀 칸 수. */
    public int unequipMismatched(Skill s) {
        int n = 0;
        for (Map.Entry<UUID, Data> e : data.entrySet()) {
            Data d = e.getValue();
            boolean changed = false;
            for (int i = 0; i < SLOTS; i++) {
                if (d.slots[i] != null && key(d.slots[i]).equals(key(s.name())) && !s.kind().allows(i)) {
                    d.slots[i] = null;
                    changed = true;
                    n++;
                }
            }
            if (changed) saveData(e.getKey());
        }
        return n;
    }
}
