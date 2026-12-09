package com.ch.rpgcore.skill;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.item.RpgItems;
import com.ch.rpgcore.stat.Stat;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 플레이어
 *   /스킬                       스킬창 열기 (Y키)
 *   /스킬사용 <1~8>             모드 없이 스킬 쓰기 (5=R, 6=F, 7=좌클릭, 8=우클릭)
 *
 * 관리자 (chrpg.admin)
 *   /스킬생성 <이름>            이름에 띄어쓰기 가능. 만들면 자동으로 선택돼요
 *   /스킬선택 <이름>
 *   /스킬설정 <항목> <값>       선택한 스킬 수정
 *   /스킬정보 [이름]
 *   /스킬목록
 *   /스킬삭제 <이름>
 *   /스킬지급 <플레이어> <이름>
 *   /스킬회수 <플레이어> <이름>
 *   /스킬북 <이름> [수량]       스킬북 아이템 만들기 (우클릭하면 배움)
 */
public final class SkillCommands implements TabExecutor {

    private static final List<String> FIELDS = List.of(
            "종류", "직업", "타수", "기준", "기본피해", "쿨타임", "간격", "사거리", "각도", "최대대상",
            "미식스킬", "파티클", "소리", "아이콘", "설명추가", "설명초기화");

    private final CHRPGCore plugin;
    /** 관리자별로 고른 스킬 이름 */
    private final Map<String, String> selected = new HashMap<>();

    public SkillCommands(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String rest = String.join(" ", args).trim();
        SkillManager sm = plugin.skills();
        switch (command.getName()) {
            case "스킬" -> {
                if (sender instanceof Player p) plugin.openSkills(p);
                else sender.sendMessage("플레이어만 쓸 수 있어요.");
            }
            case "스킬사용" -> {
                if (!(sender instanceof Player p)) return true;
                try {
                    int n = Integer.parseInt(rest);
                    if (n >= 1 && n <= SkillManager.SLOTS) plugin.skillEngine().cast(p, n - 1);
                    else plugin.msg(p, "&c1~8 사이로 적어 주세요. (5=R, 6=F, 7=좌클릭, 8=우클릭)");
                } catch (NumberFormatException e) {
                    plugin.msg(p, "&7사용법: /스킬사용 <1~8> (5=R, 6=F, 7=좌클릭, 8=우클릭)");
                }
            }
            case "스킬생성" -> {
                if (rest.isEmpty()) return usage(sender, "/스킬생성 <이름> (띄어쓰기 가능)");
                if (rest.contains("|") || rest.contains("~")) {
                    plugin.msg(sender, "&c이름에 | 와 ~ 는 쓸 수 없어요.");
                    return true;
                }
                if (!sm.create(rest)) {
                    plugin.msg(sender, "&c이미 있는 스킬이에요: " + rest);
                    return true;
                }
                selected.put(sender.getName(), rest);
                plugin.msg(sender, "&a스킬 &f" + rest + " &a을(를) 만들고 선택했어요.");
                plugin.msg(sender, "&7이제 &f/스킬설정 타수 50 50 150 &7처럼 설정하세요.");
                info(sender, sm.get(rest));
            }
            case "스킬선택" -> {
                Skill s = find(sender, rest);
                if (s == null) return true;
                selected.put(sender.getName(), s.name());
                plugin.msg(sender, "&a" + s.name() + " 스킬을 선택했어요.");
            }
            case "스킬설정" -> edit(sender, args);
            case "스킬정보" -> {
                Skill s = rest.isEmpty() ? sm.get(selected.get(sender.getName())) : find(sender, rest);
                if (s == null) {
                    if (rest.isEmpty()) plugin.msg(sender, "&7선택한 스킬이 없어요. /스킬정보 <이름>");
                    return true;
                }
                info(sender, s);
            }
            case "스킬목록" -> {
                if (sm.all().isEmpty()) {
                    plugin.msg(sender, "&7아직 스킬이 없어요. /스킬생성 <이름>");
                    return true;
                }
                plugin.msg(sender, "&6스킬 " + sm.all().size() + "개");
                for (Skill s : sm.all()) {
                    sender.sendMessage(RpgItems.color(" &f" + s.name() + " &8- " + s.baseStat().display()
                            + ", " + s.hits().size() + "타 (" + s.hitsText() + "), 쿨 " + Skill.fmt(s.cooldown()) + "초"));
                }
            }
            case "스킬삭제" -> {
                Skill s = find(sender, rest);
                if (s == null) return true;
                sm.delete(s);
                for (Player p : Bukkit.getOnlinePlayers()) plugin.skillEngine().sendSlots(p);
                plugin.msg(sender, "&e" + s.name() + " 스킬을 지웠어요. (배운 사람 목록에서는 자동으로 무시돼요)");
            }
            case "스킬북" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage("플레이어만 쓸 수 있어요.");
                    return true;
                }
                if (rest.isEmpty()) return usage(sender, "/스킬북 <스킬 이름> [수량]");
                int amount = 1;
                String nameText = rest;
                if (args.length >= 2) {
                    try {
                        amount = Math.max(1, Math.min(64, Integer.parseInt(args[args.length - 1])));
                        nameText = String.join(" ", Arrays.copyOf(args, args.length - 1));
                    } catch (NumberFormatException ignored) {
                        // 마지막이 숫자가 아니면 전부 이름
                    }
                }
                Skill s = find(sender, nameText);
                if (s == null) return true;
                org.bukkit.inventory.ItemStack book = SkillBook.create(s, amount);
                p.getInventory().addItem(book).values()
                        .forEach(left -> p.getWorld().dropItemNaturally(p.getLocation(), left));
                plugin.msg(sender, "&a" + s.name() + " 스킬북 x" + amount + " 을(를) 만들었어요. &7(우클릭하면 배워요)");
            }
            case "스킬지급", "스킬회수" -> {
                if (args.length < 2) return usage(sender, "/" + command.getName() + " <플레이어> <스킬 이름>");
                String skillName = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                Skill s = find(sender, skillName);
                if (s == null) return true;
                Player online = Bukkit.getPlayerExact(args[0]);
                @SuppressWarnings("deprecation")
                OfflinePlayer target = online != null ? online : Bukkit.getOfflinePlayer(args[0]);
                boolean give = command.getName().equals("스킬지급");
                if (give) sm.learn(target.getUniqueId(), s);
                else sm.forget(target.getUniqueId(), s);
                if (online == null) sm.unload(target.getUniqueId());
                else plugin.skillEngine().sendSlots(online);
                plugin.msg(sender, "&a" + args[0] + " 님이 " + s.name() + " 스킬을 " + (give ? "배웠어요." : "잊었어요."));
                if (online != null && give) plugin.msg(online, "&a새 스킬을 배웠어요: &f" + s.name() + " &7(Y키로 스킬창)");
            }
            default -> { }
        }
        return true;
    }

    private void edit(CommandSender sender, String[] args) {
        Skill s = plugin.skills().get(selected.get(sender.getName()));
        if (s == null) {
            plugin.msg(sender, "&c먼저 &f/스킬선택 <이름> &c또는 &f/스킬생성 <이름>&c 을 해 주세요.");
            return;
        }
        if (args.length < 1) {
            usage(sender, "/스킬설정 <" + String.join("|", FIELDS) + "> <값>");
            return;
        }
        String field = args[0];
        String value = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
        try {
            switch (field) {
                case "타수" -> {
                    if (args.length < 2) {
                        usage(sender, "/스킬설정 타수 <1타 비율%> <2타 비율%> ...   예) /스킬설정 타수 50 50 150");
                        return;
                    }
                    List<Double> hits = new ArrayList<>();
                    for (int i = 1; i < args.length; i++) {
                        double v = Double.parseDouble(args[i].replace("%", "").replace(",", ""));
                        if (v < 0) throw new NumberFormatException();
                        hits.add(v);
                    }
                    if (hits.size() > 50) {
                        plugin.msg(sender, "&c타수는 50타까지 가능해요.");
                        return;
                    }
                    s.hits(hits);
                }
                case "기준" -> {
                    Stat st = Stat.parse(value);
                    if (st != Stat.ATTACK && st != Stat.MAGIC) {
                        plugin.msg(sender, "&c기준은 공격력 또는 마력이에요.");
                        return;
                    }
                    s.baseStat(st);
                }
                case "종류" -> {
                    SkillKind k = SkillKind.parse(value);
                    if (k == null) {
                        plugin.msg(sender, "&c종류는 일반, 궁극기, 기본공격 중 하나예요.");
                        return;
                    }
                    s.kind(k);
                }
                case "직업" -> {
                    if (args.length < 2) {
                        usage(sender, "/스킬설정 직업 <무기 종류...|전체>   예) /스킬설정 직업 대검 단검");
                        return;
                    }
                    if (args[1].equals("전체") || args[1].equalsIgnoreCase("all")) {
                        s.jobs(List.of());
                    } else {
                        List<com.ch.rpgcore.equip.WeaponType> jobs = new ArrayList<>();
                        for (int i = 1; i < args.length; i++) {
                            com.ch.rpgcore.equip.WeaponType w = com.ch.rpgcore.equip.WeaponType.parse(args[i].replace(",", ""));
                            if (w == null) {
                                plugin.msg(sender, "&c'" + args[i] + "' 은(는) 무기 종류가 아니에요. ("
                                        + com.ch.rpgcore.equip.WeaponType.allKorean() + ", 전체)");
                                return;
                            }
                            jobs.add(w);
                        }
                        s.jobs(jobs);
                    }
                }
                case "기본피해" -> s.baseDamage(Math.max(0, Double.parseDouble(value)));
                case "쿨타임" -> s.cooldown(Math.max(0, Double.parseDouble(value.replace("초", ""))));
                case "간격" -> s.interval(Math.max(1, Integer.parseInt(value.replace("틱", ""))));
                case "사거리" -> s.range(Math.max(0.5, Math.min(32, Double.parseDouble(value))));
                case "각도" -> s.angle(Math.max(1, Math.min(360, Double.parseDouble(value.replace("도", "")))));
                case "최대대상" -> s.maxTargets(Math.max(1, Math.min(100, Integer.parseInt(value))));
                case "미식스킬" -> {
                    s.mythicSkill(value);
                    if (s.usesMythic() && !plugin.mythic().available()) {
                        plugin.msg(sender, "&e주의: 서버에 MythicMobs 가 없어서 지금은 쓸 수 없어요.");
                    }
                }
                case "파티클" -> s.particle(value.isEmpty() ? "sweep_attack" : value.toLowerCase(Locale.ROOT));
                case "소리" -> s.sound(value.isEmpty() ? "-" : value.toLowerCase(Locale.ROOT));
                case "아이콘" -> {
                    Material m = Material.matchMaterial(value);
                    if (m == null || !m.isItem() || m.isAir()) {
                        plugin.msg(sender, "&c없는 아이템이에요. 예) BLAZE_POWDER, NETHER_STAR");
                        return;
                    }
                    s.icon(m);
                }
                case "설명추가" -> {
                    List<String> d = new ArrayList<>(s.description());
                    d.add(value.isEmpty() ? "" : "&7" + value);
                    s.description(d);
                }
                case "설명초기화" -> s.description(List.of());
                default -> {
                    plugin.msg(sender, "&c항목: " + String.join(", ", FIELDS));
                    return;
                }
            }
        } catch (NumberFormatException e) {
            plugin.msg(sender, "&c숫자로 적어 주세요.");
            return;
        }
        plugin.skills().saveSkills();
        for (Player p : Bukkit.getOnlinePlayers()) plugin.skillEngine().sendSlots(p);
        plugin.msg(sender, "&a" + s.name() + " - " + field + " 변경 완료");
        info(sender, s);
    }

    private void info(CommandSender to, Skill s) {
        to.sendMessage(RpgItems.color("&6&l── " + s.name() + " ── &7[" + s.kind().korean() + "]  &7직업: &f" + s.jobsText()));
        if (s.usesMythic()) {
            to.sendMessage(RpgItems.color(" &dMythicMobs 스킬: &f" + s.mythicSkill()
                    + " &8(모양·타수·비율은 MythicMobs 의 chrpgdamage{ratio=..} 가 정해요)"));
            to.sendMessage(RpgItems.color(" &7기준 스탯: &f" + s.baseStat().display()
                    + "  &7기본피해: &f" + Skill.fmt(s.baseDamage()) + "  &7쿨타임: &f" + Skill.fmt(s.cooldown()) + "초"));
            to.sendMessage(RpgItems.color(" &7아이콘: &f" + s.icon().name() + "  &8(미식스킬 해제: /스킬설정 미식스킬 -)"));
            return;
        }
        to.sendMessage(RpgItems.color(" &7기본피해: &f" + Skill.fmt(s.baseDamage())
                + "  &8(무기 없을 때 기준: " + s.baseStat().display() + ")"));
        to.sendMessage(RpgItems.color(" &7타수: &f" + s.hits().size() + "타 &8(" + s.hitsText()
                + ", 합계 " + Skill.fmt(s.totalRatio()) + "%)"));
        to.sendMessage(RpgItems.color(" &7타당 피해: &f(기본피해 + 무기 스탯) × 비율% &8(피스톨·단검·대검=공격력, 스태프·하프=마력, 무기 없으면 " + s.baseStat().display() + ")"));
        to.sendMessage(RpgItems.color(" &7쿨타임: &f" + Skill.fmt(s.cooldown()) + "초  &7간격: &f" + s.interval() + "틱"));
        to.sendMessage(RpgItems.color(" &7사거리: &f" + Skill.fmt(s.range()) + "  &7각도: &f" + Skill.fmt(s.angle())
                + "도  &7최대대상: &f" + s.maxTargets()));
        to.sendMessage(RpgItems.color(" &7파티클: &f" + s.particle() + "  &7소리: &f" + s.sound()
                + "  &7아이콘: &f" + s.icon().name()));
    }

    private Skill find(CommandSender sender, String name) {
        if (name.isEmpty()) {
            plugin.msg(sender, "&7스킬 이름을 적어 주세요.");
            return null;
        }
        Skill s = plugin.skills().get(name);
        if (s == null) plugin.msg(sender, "&c없는 스킬이에요: " + name + " &7(/스킬목록)");
        return s;
    }

    private boolean usage(CommandSender s, String text) {
        plugin.msg(s, "&7사용법: " + text);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String name = command.getName();
        List<String> skillNames = plugin.skills().all().stream().map(Skill::name).toList();
        switch (name) {
            case "스킬사용" -> {
                if (args.length == 1) out.addAll(List.of("1", "2", "3", "4", "5", "6", "7", "8"));
            }
            case "스킬선택", "스킬정보", "스킬삭제", "스킬북" -> {
                String typed = String.join(" ", args);
                for (String n : skillNames) {
                    if (n.startsWith(typed)) {
                        // 이미 친 단어 수만큼 잘라서 다음 단어 제안
                        String[] parts = n.split(" ");
                        if (parts.length >= args.length) out.add(parts[args.length - 1]);
                    }
                }
                return out.stream().distinct().collect(Collectors.toList());
            }
            case "스킬지급", "스킬회수" -> {
                if (args.length == 1) Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                else {
                    String typed = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                    for (String n : skillNames) {
                        if (n.startsWith(typed)) {
                            String[] parts = n.split(" ");
                            if (parts.length >= args.length - 1) out.add(parts[args.length - 2]);
                        }
                    }
                    return out.stream().distinct().collect(Collectors.toList());
                }
            }
            case "스킬설정" -> {
                if (args.length == 1) out.addAll(FIELDS);
                else if (args.length == 2 && args[0].equals("기준")) out.addAll(List.of("공격력", "마력"));
                else if (args.length == 2 && args[0].equals("종류")) out.addAll(List.of("일반", "궁극기", "기본공격"));
                else if (args.length >= 2 && args[0].equals("직업")) {
                    if (args.length == 2) out.add("전체");
                    for (com.ch.rpgcore.equip.WeaponType w : com.ch.rpgcore.equip.WeaponType.values()) out.add(w.korean());
                }
            }
            default -> { }
        }
        String last = args.length == 0 ? "" : args[args.length - 1];
        return out.stream().filter(s -> s.startsWith(last)).collect(Collectors.toList());
    }
}
