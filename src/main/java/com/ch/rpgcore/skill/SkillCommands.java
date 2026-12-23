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
 */
public final class SkillCommands implements TabExecutor {

    private static final List<String> FIELDS = List.of(
            "미식스킬", "종류", "직업", "기준", "계수", "강화계수", "강화쿨감", "기본피해", "쿨타임", "아이콘", "설명추가", "설명초기화");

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
                if (sender instanceof Player hp && !hp.getInventory().getItemInMainHand().getType().isAir()) {
                    sm.get(rest).iconItem(hp.getInventory().getItemInMainHand());
                    sm.saveSkills();
                    plugin.msg(sender, "&7손에 든 아이템을 스킬 아이콘·스킬북 모양으로 썼어요.");
                }
                plugin.msg(sender, "&7이제 &f/스킬설정 미식스킬 <MythicMobs 스킬 이름> &7으로 연결하세요.");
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
                    sender.sendMessage(RpgItems.color(" &f" + s.name() + " &8- [" + s.kind().korean() + "] "
                            + (s.usesMythic() ? "&d" + s.mythicSkill() : "&c미식스킬 없음") + "&8, "
                            + s.scalingText() + ", 쿨 " + Skill.fmt(s.cooldown()) + "초, " + s.jobsText()));
                }
            }
            case "스킬삭제" -> {
                Skill s = find(sender, rest);
                if (s == null) return true;
                sm.delete(s);
                for (Player p : Bukkit.getOnlinePlayers()) plugin.skillEngine().sendSlots(p);
                plugin.msg(sender, "&e" + s.name() + " 스킬을 지웠어요. (배운 사람 목록에서는 자동으로 무시돼요)");
            }
            case "스킬기본설치" -> {
                boolean force = rest.equals("덮어쓰기");
                int n = sm.installJobSkills(force);
                plugin.msg(sender, "&a직업 스킬 " + n + "개를 넣었어요." + (force ? " &7(기존 값을 덮어썼어요)" : " &7(이미 있는 스킬은 그대로)"));
                for (Player o : Bukkit.getOnlinePlayers()) plugin.skillEngine().sendSlots(o);
            }
            case "어빌리티스톤" -> {
                Player target = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : (sender instanceof Player p ? p : null);
                if (target == null) return usage(sender, "/어빌리티스톤 <플레이어> [개수]");
                int amount = 1;
                if (args.length >= 2) {
                    try {
                        amount = Math.max(1, Math.min(2304, Integer.parseInt(args[1])));
                    } catch (NumberFormatException ignored) {
                    }
                }
                plugin.jobSkills().giveStones(target, amount);
                plugin.msg(sender, "&a" + target.getName() + " 님에게 어빌리티 스톤 " + amount + "개를 줬어요.");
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
                case "종류" -> {
                    SkillKind k = SkillKind.parse(value);
                    if (k == null) {
                        plugin.msg(sender, "&c종류는 일반, 궁극기, 기본공격 중 하나예요.");
                        return;
                    }
                    s.kind(k);
                    // 이미 장착한 칸이 새 종류와 안 맞으면 빼요
                    int removed = plugin.skills().unequipMismatched(s);
                    if (removed > 0) plugin.msg(sender, "&7안 맞는 칸에 장착돼 있던 " + removed + "곳에서 뺐어요.");
                }
                case "직업" -> {
                    if (args.length < 2) {
                        usage(sender, "/스킬설정 직업 <무기 종류...|전체>   예) /스킬설정 직업 검 활");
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
                case "기준" -> {
                    if (value.equals("무기") || value.equals("자동") || value.equalsIgnoreCase("auto")) {
                        s.scaling(null);
                    } else {
                        Stat st = Stat.parse(value);
                        if (st != Stat.ATTACK && st != Stat.MAGIC) {
                            plugin.msg(sender, "&c기준은 공격력, 마력, 무기 중 하나예요.");
                            return;
                        }
                        s.scaling(st);
                    }
                }
                case "기본피해" -> s.baseDamage(Math.max(0, Double.parseDouble(value)));
                case "계수" -> s.coefficient(Double.parseDouble(value.replace("%", "")));
                case "강화계수" -> s.upDamage(Double.parseDouble(value.replace("%", "").replace("p", "")));
                case "강화쿨감" -> s.upCooldown(Double.parseDouble(value.replace("%", "")));
                case "쿨타임" -> s.cooldown(Math.max(0, Double.parseDouble(value.replace("초", ""))));
                case "미식스킬" -> {
                    s.mythicSkill(value);
                    if (s.usesMythic() && !plugin.mythic().available()) {
                        plugin.msg(sender, "&e주의: 서버에 MythicMobs 가 없어서 지금은 쓸 수 없어요.");
                    } else if (s.usesMythic() && plugin.mythic().isSkill(value)) {
                        plugin.msg(sender, "&7MythicMobs &f스킬&7로 연결했어요.");
                    } else if (s.usesMythic() && plugin.mythic().isMob(value)) {
                        plugin.msg(sender, "&7MythicMobs &f몹&7으로 연결했어요. 쓰면 플레이어 앞에 보는 방향으로 소환돼요."
                                + " &8(움직임·피해는 몹 파일에서, 피해는 chrpgdamage)");
                    } else if (s.usesMythic()) {
                        plugin.msg(sender, "&e주의: '" + value + "' 이라는 MythicMobs 스킬·몹을 찾지 못했어요. (/mm reload 했나요?)");
                    }
                }
                case "아이콘" -> {
                    if (value.isEmpty() || value.equals("손")) {
                        if (!(sender instanceof Player hp) || hp.getInventory().getItemInMainHand().getType().isAir()) {
                            plugin.msg(sender, "&c아이콘으로 쓸 아이템을 손에 들고 해 주세요.");
                            return;
                        }
                        s.iconItem(hp.getInventory().getItemInMainHand());
                        break;
                    }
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
        boolean mob = s.usesMythic() && plugin.mythic().isMob(s.mythicSkill()) && !plugin.mythic().isSkill(s.mythicSkill());
        to.sendMessage(RpgItems.color(" &dMythicMobs " + (mob ? "몹" : "스킬") + ": " + (s.usesMythic() ? "&f" + s.mythicSkill()
                : "&c없음 &7(/스킬설정 미식스킬 <이름>)")));
        to.sendMessage(RpgItems.color(" &7피해 기준: &f" + s.scalingText()
                + "  &7기본피해: &f" + Skill.fmt(s.baseDamage()) + "  &7쿨타임: &f" + Skill.fmt(s.cooldown()) + "초"));
        to.sendMessage(RpgItems.color(" &7계수: &f" + Skill.fmt(s.coefficient()) + "%  &7강화 단계마다 &f+" + Skill.fmt(s.upDamage())
                + "%p  &7쿨감 &f" + Skill.fmt(s.upCooldown()) + "%"));
        to.sendMessage(RpgItems.color(" &8피해 = (기준 스탯 × 계수% + 기본피해) × chrpgdamage{ratio=..}% (한 스킬의 ratio 합 = 100)"));
        to.sendMessage(RpgItems.color(" &7아이콘: &f" + s.icon().name() + (s.hasIconItem() ? " &8(손에 든 아이템 그대로)" : "")));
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
            case "스킬선택", "스킬정보", "스킬삭제" -> {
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
            case "스킬설정" -> {
                if (args.length == 1) out.addAll(FIELDS);
                else if (args.length == 2 && args[0].equals("기준")) out.addAll(List.of("공격력", "마력", "무기"));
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
