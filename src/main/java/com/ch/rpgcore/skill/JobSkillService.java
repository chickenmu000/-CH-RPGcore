package com.ch.rpgcore.skill;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.equip.WeaponType;
import com.ch.rpgcore.item.RpgItems;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 직업 스킬: 패시브 발동, 프리셋, 스킬 강화(어빌리티 스톤 + 골드), 클라 모드 스킬창.
 *
 * 강화 확률: 0→1강 first-chance% 에서 시작해 29→30강 last-chance% 까지 곡선으로 내려가요.
 *   확률(n) = first × (last/first)^((n/(max-1))^curve)
 * 비용: 스톤 = stone-base + n² / stone-div,  골드 = gold-base × (n+1)²
 * 실패하면 재료만 사라지고 단계는 그대로예요.
 */
public final class JobSkillService implements Listener {

    private final CHRPGCore plugin;
    private final NamespacedKey stoneKey;
    private long tick;

    public JobSkillService(CHRPGCore plugin) {
        this.plugin = plugin;
        this.stoneKey = new NamespacedKey(plugin, "ability_stone");
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickPassives, 20L, 1L);
    }

    // ── 직업 이름 ─────────────────────────────────────────────────────

    public String jobName(WeaponType w) {
        if (w == null) return "무직";
        String def = switch (w) {
            case PISTOL -> "보우마스터";
            case SWORD -> "소드마스터";
            case STAFF -> "메지션";
            case HARP -> "바드";
        };
        return plugin.getConfig().getString("job-names." + w.name(), def);
    }

    // ── 패시브 ────────────────────────────────────────────────────────

    private void tickPassives() {
        tick++;
        if (!plugin.mythic().available()) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead() || !plugin.combat().isActive(p)) continue;
            WeaponType w = plugin.job(p);
            if (w == null) continue;
            for (Skill s : plugin.skills().jobSkills(w)) {
                if (s.kind() != SkillKind.PASSIVE || !s.trigger().startsWith("timer:") || !s.usesMythic()) continue;
                int every;
                try {
                    every = Math.max(1, Integer.parseInt(s.trigger().substring(6).trim()));
                } catch (NumberFormatException e) {
                    continue;
                }
                if (tick % every == 0) {
                    plugin.mythic().cast(p, s.mythicSkill());
                    plugin.skillEngine().announceCast(p);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !plugin.combat().isActive(p) || !plugin.mythic().available()) return;
        WeaponType w = plugin.job(p);
        if (w == null) return;
        for (Skill s : plugin.skills().jobSkills(w)) {
            if (s.kind() == SkillKind.PASSIVE && s.trigger().equals("damaged") && s.usesMythic()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (p.isOnline() && !p.isDead()) {
                        plugin.mythic().cast(p, s.mythicSkill());
                        plugin.skillEngine().announceCast(p);
                    }
                });
            }
        }
    }

    // ── 강화 값 ───────────────────────────────────────────────────────

    private ConfigurationSection up() {
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("skill-upgrade");
        return c != null ? c : plugin.getConfig().createSection("skill-upgrade");
    }

    public int maxLevel() {
        return Math.max(1, up().getInt("max-level", 30));
    }

    /** 지금 n강 → n+1강 성공 확률 (%) */
    public double chance(int n) {
        List<Double> list = up().getDoubleList("chances");
        if (n < list.size()) return Math.max(0, Math.min(100, list.get(n)));
        int max = maxLevel();
        if (n >= max) return 0;
        double first = up().getDouble("first-chance", 90), last = up().getDouble("last-chance", 0.01);
        double curve = up().getDouble("curve", 2.0);
        double x = max <= 1 ? 0 : (double) n / (max - 1);
        return first * Math.pow(last / first, Math.pow(x, curve));
    }

    public int stoneCost(int n) {
        return (int) (up().getInt("stone-base", 1) + Math.floor(n * (double) n / Math.max(1, up().getDouble("stone-div", 30))));
    }

    public long goldCost(int n) {
        return Math.round(up().getDouble("gold-base", 1000) * (n + 1) * (n + 1));
    }

    // ── 어빌리티 스톤 ─────────────────────────────────────────────────

    public ItemStack stone(int amount) {
        ConfigurationSection c = up().getConfigurationSection("stone-item");
        Material mat = Material.matchMaterial(c == null ? "AMETHYST_SHARD" : c.getString("material", "AMETHYST_SHARD"));
        ItemStack it = new ItemStack(mat == null || !mat.isItem() ? Material.AMETHYST_SHARD : mat, Math.max(1, Math.min(64, amount)));
        ItemMeta m = it.getItemMeta();
        m.displayName(RpgItems.color(c == null ? "&d어빌리티 스톤" : c.getString("name", "&d어빌리티 스톤")));
        List<Component> lore = new ArrayList<>();
        for (String l : c == null ? List.of("&7스킬창에서 스킬 강화에 써요.") : c.getStringList("lore")) lore.add(RpgItems.color(l));
        m.lore(lore);
        String model = c == null ? "" : c.getString("item-model", "");
        if (model == null || model.isBlank()) model = "chplay:ability_stone"; // CH-Play 재료 리소스팩
        if (model != null && !model.isBlank()) {
            NamespacedKey k = NamespacedKey.fromString(model.trim());
            if (k != null) m.setItemModel(k);
        }
        m.getPersistentDataContainer().set(stoneKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        return it;
    }

    public boolean isStone(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(stoneKey, PersistentDataType.BYTE);
    }

    public void giveStones(Player p, int amount) {
        while (amount > 0) {
            int n = Math.min(64, amount);
            p.getInventory().addItem(stone(n)).values().forEach(l -> p.getWorld().dropItemNaturally(p.getLocation(), l));
            amount -= n;
        }
    }

    public int stones(Player p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) if (isStone(it)) n += it.getAmount();
        return n;
    }

    private void takeStones(Player p, int amount) {
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length && amount > 0; i++) {
            if (!isStone(c[i])) continue;
            int take = Math.min(amount, c[i].getAmount());
            c[i].setAmount(c[i].getAmount() - take);
            amount -= take;
            if (c[i].getAmount() <= 0) p.getInventory().setItem(i, null);
        }
    }

    // ── 골드 (Vault) ──────────────────────────────────────────────────

    private net.milkbowl.vault.economy.Economy eco() {
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault")) return null;
        var rsp = Bukkit.getServicesManager().getRegistration(net.milkbowl.vault.economy.Economy.class);
        return rsp == null ? null : rsp.getProvider();
    }

    private double gold(Player p) {
        var e = eco();
        return e == null ? 0 : e.getBalance(p);
    }

    // ── 강화 ──────────────────────────────────────────────────────────

    /** @return ok / fail / max / stone / gold / noeco / nojob */
    public String upgrade(Player p, Skill s) {
        WeaponType w = plugin.job(p);
        if (s == null || w == null || !s.usableBy(w) || s.jobs().isEmpty()) return "nojob";
        SkillManager.Data d = plugin.skills().data(p);
        int lv = d.level(s);
        if (lv >= maxLevel()) return "max";
        int st = stoneCost(lv);
        long g = goldCost(lv);
        if (stones(p) < st) return "stone";
        var e = eco();
        if (g > 0 && e == null) return "noeco";
        if (g > 0 && e.getBalance(p) < g) return "gold";
        takeStones(p, st);
        if (g > 0) e.withdrawPlayer(p, g);
        boolean ok = ThreadLocalRandom.current().nextDouble() * 100 < chance(lv);
        if (ok) {
            d.levels.put(s.key(), lv + 1);
            plugin.skills().saveData(p.getUniqueId());
            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.6f, 1.4f);
            if (lv + 1 >= 20) {
                String msg = "&6" + p.getName() + "&e님의 &f" + s.name() + " &e스킬이 &6+" + (lv + 1) + " &e강화에 성공했어요!";
                for (Player o : Bukkit.getOnlinePlayers()) plugin.msg(o, msg);
            }
        } else {
            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_DESTROY, 0.5f, 1.2f);
        }
        return ok ? "ok" : "fail";
    }

    // ── 스킬창 (클라 모드) ────────────────────────────────────────────

    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("[|~;¦]", " ");
    }

    /**
     * skui|열기(1/0)|직업키|직업이름|프리셋|스톤|골드|최대단계|칸8개(~)|스킬들(;)
     * 스킬: 이름~종류(B/N/U/P)~단계~지금쿨~기본쿨~아이콘~설명(/줄)~단계당계수%p~단계당쿨%~다음확률~다음스톤~다음골드~기준~지금계수%
     */
    public void sendUi(Player p, boolean open) {
        if (!plugin.clientChannel().isModded(p)) return;
        SkillManager sm = plugin.skills();
        SkillManager.Data d = sm.data(p);
        WeaponType w = plugin.job(p);
        StringBuilder slots = new StringBuilder();
        for (int i = 0; i < SkillManager.SLOTS; i++) {
            Skill s = sm.slotSkill(d, i);
            slots.append(i == 0 ? "" : "~").append(s == null ? "-" : clean(s.name()));
        }
        StringJoiner list = new StringJoiner(";");
        for (Skill s : sm.jobSkills(w)) {
            int lv = d.level(s);
            boolean max = lv >= maxLevel();
            String kind = switch (s.kind()) {
                case BASIC -> "B";
                case ULTIMATE -> "U";
                case PASSIVE -> "P";
                default -> "N";
            };
            String desc = String.join("/", s.description().stream().map(x -> clean(x.replace("/", " "))).toList());
            list.add(String.join("~",
                    clean(s.name()), kind, String.valueOf(lv),
                    fmt(plugin.skillEngine().cooldownOf(p, s) / 1000.0), fmt(s.cooldown()),
                    clean(s.iconSpec()), desc, fmt(s.upDamage()), fmt(s.upCooldown()),
                    max ? "0" : fmt(chance(lv)), max ? "0" : String.valueOf(stoneCost(lv)),
                    max ? "0" : String.valueOf(goldCost(lv)),
                    clean(s.scaling() == null ? (w == null ? "공격력" : w.damageStat().display()) : s.scaling().display()),
                    fmt(plugin.skillEngine().coefficientOf(p, s))));
        }
        plugin.clientChannel().send(p, String.join("|", "skui", open ? "1" : "0",
                w == null ? "NONE" : w.name(), jobName(w), String.valueOf(d.activeOf(d.job)),
                String.valueOf(stones(p)), String.valueOf(Math.round(gold(p))), String.valueOf(maxLevel()),
                slots.toString(), list.toString()));
    }

    private static String fmt(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9) return String.valueOf((long) Math.rint(v));
        String s = String.format(Locale.ROOT, v < 1 ? "%.2f" : "%.1f", v);
        return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
    }

    /** 클라 모드에서 온 sk_ 메시지 (메인 스레드) */
    public void handle(Player p, String text) {
        String[] a = text.split("\\|", -1);
        SkillManager sm = plugin.skills();
        SkillManager.Data d = sm.data(p);
        WeaponType w = plugin.job(p);
        try {
            switch (a[0]) {
                case "sk_open" -> sendUi(p, true);
                case "sk_preset" -> {
                    d.use(d.job, Integer.parseInt(a[1]));
                    changed(p);
                }
                case "sk_set" -> {
                    int slot = Integer.parseInt(a[1]);
                    Skill s = sm.get(a[2]);
                    if (slot < 0 || slot >= SkillManager.SLOTS || s == null || w == null || !s.usableBy(w)) return;
                    if (!s.kind().allows(slot)) {
                        plugin.clientChannel().send(p, "skmsg|" + s.kind().korean() + " 스킬은 그 칸에 넣을 수 없어요");
                        return;
                    }
                    for (int i = 0; i < SkillManager.SLOTS; i++) if (sm.get(d.slots[i]) == s) d.slots[i] = null;
                    d.slots[slot] = s.name();
                    changed(p);
                }
                case "sk_clear" -> {
                    int slot = Integer.parseInt(a[1]);
                    if (slot >= 0 && slot < SkillManager.SLOTS) d.slots[slot] = null;
                    changed(p);
                }
                case "sk_swap" -> {
                    int x = Integer.parseInt(a[1]), y = Integer.parseInt(a[2]);
                    if (x < 0 || y < 0 || x >= SkillManager.SLOTS || y >= SkillManager.SLOTS) return;
                    Skill sx = sm.get(d.slots[x]), sy = sm.get(d.slots[y]);
                    if ((sx != null && !sx.kind().allows(y)) || (sy != null && !sy.kind().allows(x))) {
                        plugin.clientChannel().send(p, "skmsg|그 칸끼리는 바꿀 수 없어요");
                        return;
                    }
                    String t = d.slots[x];
                    d.slots[x] = d.slots[y];
                    d.slots[y] = t;
                    changed(p);
                }
                case "sk_up" -> {
                    Skill s = sm.get(a[1]);
                    String r = upgrade(p, s);
                    plugin.clientChannel().send(p, "skup|" + (s == null ? "" : clean(s.name())) + "|" + r + "|" + d.level(s));
                    sendUi(p, false);
                    plugin.skillEngine().sendSlots(p);
                }
                default -> { }
            }
        } catch (RuntimeException ignored) {
            // 잘못된 메시지는 무시
        }
    }

    private void changed(Player p) {
        plugin.skills().saveData(p.getUniqueId());
        plugin.skillEngine().sendSlots(p);
        sendUi(p, false);
    }
}
