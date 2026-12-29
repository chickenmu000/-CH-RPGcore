package com.ch.rpgcore.command;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.equip.ItemType;
import com.ch.rpgcore.item.Grade;
import com.ch.rpgcore.item.RpgItems;
import com.ch.rpgcore.stat.Stat;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.stream.Collectors;

/**
 * /장비
 * /스탯 [플레이어]
 * /rpg 리로드
 * /rpg 지급 <플레이어> <아이템ID> [수량]
 * /rpg 아이템목록
 * /rpg 장비화 <부위>            손에 든 아이템을 장비로 지정
 * /rpg 스탯부여 <스탯> <값>      손에 든 장비에 스탯 설정 (0 이면 제거)
 * /rpg 스탯제거 <스탯>
 * /rpg 장비보기 <플레이어>       다른 사람 장비창 보기 (읽기 전용)
 */
public final class Commands implements TabExecutor {

    private static final List<String> ADMIN_SUBS =
            List.of("리로드", "지급", "아이템목록", "장비화", "무기종류", "등급", "레벨제한", "강화", "거래불가", "스탯부여", "스탯제거", "장비보기", "모드확인");
    private static final String GRADES = "커먼, 언커먼, 레어, 에픽, 레전더리, 미식";

    private final CHRPGCore plugin;

    public Commands(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName()) {
            case "장비" -> {
                if (sender instanceof Player p) plugin.openEquipment(p);
                else sender.sendMessage("플레이어만 쓸 수 있어요.");
            }
            case "스탯" -> stats(sender, args);
            case "장비생성" -> createEquipment(sender, args);
            case "rpg" -> admin(sender, args);
            default -> { }
        }
        return true;
    }

    private void stats(CommandSender sender, String[] args) {
        Player target;
        if (args.length >= 1) {
            if (!sender.hasPermission("chrpg.stats.others")) {
                plugin.msg(sender, "&c다른 사람의 스탯은 볼 수 없어요.");
                return;
            }
            target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                plugin.msg(sender, "&c접속 중인 플레이어가 아니에요.");
                return;
            }
        } else if (sender instanceof Player p) {
            target = p;
        } else {
            sender.sendMessage("사용법: /스탯 <플레이어>");
            return;
        }
        EnumMap<Stat, Double> t = plugin.stats().all(target);
        sender.sendMessage(RpgItems.color("&6&l── " + target.getName() + " 님의 스탯 ──"));
        sender.sendMessage(RpgItems.color(" &6전투력&7: &e" + String.format("%,d", plugin.stats().power(target)) + " &8(레이드 기준)"));
        String ob = com.ch.rpgcore.stat.Overbalance.line(target);
        if (ob != null) sender.sendMessage(RpgItems.color(" " + ob));
        for (Stat s : Stat.shown()) {
            sender.sendMessage(RpgItems.color(" " + s.color() + s.display() + "&7: &f" + s.format(t.getOrDefault(s, 0.0))));
        }
        double k = plugin.stats().hpScale(target);
        sender.sendMessage(RpgItems.color(" &c현재 체력&7: &f" + Stat.number(Math.round(target.getHealth() * k))
                + " &7/ &f" + Stat.number(Math.round(plugin.stats().rpgMaxHealth(target)))));
    }

    private void admin(CommandSender sender, String[] args) {
        if (args.length == 0) {
            usage(sender);
            return;
        }
        switch (args[0]) {
            case "리로드", "reload" -> {
                plugin.reloadEverything();
                plugin.msg(sender, "&a설정과 items.yml 을 다시 불러왔어요. (아이템 " + plugin.templates().ids().size() + "개)");
            }
            case "지급", "give" -> {
                if (args.length < 3) {
                    plugin.msg(sender, "&7사용법: /rpg 지급 <플레이어> <아이템ID> [수량]");
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    plugin.msg(sender, "&c접속 중인 플레이어가 아니에요.");
                    return;
                }
                int amount = 1;
                if (args.length >= 4) {
                    try {
                        amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
                    } catch (NumberFormatException ex) {
                        plugin.msg(sender, "&c수량은 숫자로 적어 주세요.");
                        return;
                    }
                }
                ItemStack item = plugin.templates().create(args[2], amount);
                if (item == null) {
                    plugin.msg(sender, "&c없는 아이템ID 예요. &7/rpg 아이템목록 &c으로 확인하세요.");
                    return;
                }
                target.getInventory().addItem(item).values()
                        .forEach(left -> target.getWorld().dropItemNaturally(target.getLocation(), left));
                plugin.msg(sender, "&a" + target.getName() + " 님에게 " + args[2] + " x" + amount + " 을(를) 지급했어요.");
            }
            case "아이템목록", "list" -> {
                Set<String> ids = plugin.templates().ids();
                plugin.msg(sender, "&6아이템 " + ids.size() + "개: &f" + String.join(", ", ids));
            }
            case "장비화" -> {
                Player p = player(sender);
                if (p == null) return;
                if (args.length < 2) {
                    plugin.msg(sender, "&7사용법: /rpg 장비화 <모자|상의|하의|신발|반지|목걸이|무기>");
                    return;
                }
                ItemType type = ItemType.parse(args[1]);
                if (type == null) {
                    plugin.msg(sender, "&c부위는 모자, 상의, 하의, 신발, 반지, 목걸이, 무기 중 하나예요.");
                    return;
                }
                ItemStack hand = hand(p);
                if (hand == null) return;
                RpgItems.setType(hand, type);
                p.getInventory().setItemInMainHand(hand);
                plugin.msg(sender, "&a손에 든 아이템을 &f" + type.korean() + " &a장비로 지정했어요.");
            }
            case "레벨제한", "강화" -> {
                Player p = player(sender);
                if (p == null) return;
                boolean level = args[0].equals("레벨제한");
                int value;
                try {
                    value = Integer.parseInt(args.length >= 2 ? args[1].replace("+", "").replace("Lv.", "").replace("Lv", "") : "x");
                } catch (NumberFormatException ex) {
                    plugin.msg(sender, level ? "&7사용법: /rpg 레벨제한 <레벨> (0 = 없음)" : "&7사용법: /rpg 강화 <수치> (0 = 없음)");
                    return;
                }
                ItemStack hand = hand(p);
                if (hand == null) return;
                if (!RpgItems.isEquipment(hand)) {
                    plugin.msg(sender, "&c장비 아이템이 아니에요. 먼저 /장비생성 으로 만들어 주세요.");
                    return;
                }
                if (level) RpgItems.setLevelReq(hand, value);
                else RpgItems.setEnhance(hand, value);
                p.getInventory().setItemInMainHand(hand);
                plugin.msg(sender, level
                        ? (value > 0 ? "&a착용 레벨을 Lv." + value + " (으)로 정했어요." : "&e레벨 제한을 없앴어요.")
                        : (value > 0 ? "&a강화 수치를 +" + value + " (으)로 정했어요." : "&e강화 수치를 없앴어요."));
            }
            case "무기종류" -> {
                Player p = player(sender);
                if (p == null) return;
                com.ch.rpgcore.equip.WeaponType wt = args.length >= 2 ? com.ch.rpgcore.equip.WeaponType.parse(args[1]) : null;
                if (wt == null) {
                    plugin.msg(sender, "&7사용법: /rpg 무기종류 <" + com.ch.rpgcore.equip.WeaponType.allKorean() + ">");
                    return;
                }
                ItemStack hand = hand(p);
                if (hand == null) return;
                if (RpgItems.getType(hand) != ItemType.WEAPON) {
                    plugin.msg(sender, "&c무기 장비가 아니에요. 먼저 /장비생성 무기 <종류> 로 만들어 주세요.");
                    return;
                }
                RpgItems.setWeaponType(hand, wt);
                p.getInventory().setItemInMainHand(hand);
                plugin.msg(sender, "&a무기 종류를 " + wt.korean() + " (으)로 바꿨어요.");
            }
            case "등급" -> {
                Player p = player(sender);
                if (p == null) return;
                if (args.length < 2) {
                    plugin.msg(sender, "&7사용법: /rpg 등급 <" + GRADES + ">");
                    return;
                }
                Grade g = Grade.parse(args[1]);
                if (g == null) {
                    plugin.msg(sender, "&c등급은 " + GRADES + " 중 하나예요.");
                    return;
                }
                ItemStack hand = hand(p);
                if (hand == null) return;
                RpgItems.setGrade(hand, g);
                p.getInventory().setItemInMainHand(hand);
                plugin.msg(sender, "&a등급을 " + g.korean() + " (으)로 바꿨어요.");
            }
            case "거래불가" -> {
                Player p = player(sender);
                if (p == null) return;
                ItemStack hand = hand(p);
                if (hand == null) return;
                boolean value = args.length >= 2
                        ? !(args[1].equals("끄기") || args[1].equalsIgnoreCase("off") || args[1].equals("해제"))
                        : !RpgItems.isUntradeable(hand);
                RpgItems.setUntradeable(hand, value);
                p.getInventory().setItemInMainHand(hand);
                plugin.msg(sender, value ? "&c거래 불가로 설정했어요." : "&a거래 불가를 해제했어요.");
            }
            case "스탯부여", "스탯제거" -> {
                Player p = player(sender);
                if (p == null) return;
                boolean remove = args[0].equals("스탯제거");
                if (args.length < (remove ? 2 : 3)) {
                    plugin.msg(sender, remove ? "&7사용법: /rpg 스탯제거 <스탯>"
                            : "&7사용법: /rpg 스탯부여 <스탯> <값>");
                    return;
                }
                Stat stat = Stat.parse(args[1]);
                if (stat == null) {
                    plugin.msg(sender, "&c스탯은 " + Arrays.stream(Stat.shown()).map(Stat::korean)
                            .collect(Collectors.joining(", ")) + " 중 하나예요.");
                    return;
                }
                double value = 0;
                if (!remove) {
                    try {
                        value = Double.parseDouble(args[2]);
                    } catch (NumberFormatException ex) {
                        plugin.msg(sender, "&c값은 숫자로 적어 주세요.");
                        return;
                    }
                }
                // 손이 비어 있으면 장비창에 낀 무기에 넣어요 (스탯은 장비창에 낀 장비만 계산돼요)
                ItemStack hand = p.getInventory().getItemInMainHand();
                boolean equipped = false;
                if (hand.getType().isAir()) {
                    hand = plugin.equipment().get(p.getUniqueId(), com.ch.rpgcore.equip.EquipSlot.WEAPON);
                    if (hand == null || hand.getType().isAir()) {
                        plugin.msg(sender, "&c손에 장비를 들거나, 장비창에 무기를 껴 주세요.");
                        return;
                    }
                    hand = hand.clone();
                    equipped = true;
                }
                if (!RpgItems.isEquipment(hand)) {
                    plugin.msg(sender, "&c먼저 &f/rpg 장비화 <부위> &c로 장비로 지정해 주세요.");
                    return;
                }
                RpgItems.setStat(hand, stat, value);
                if (equipped) {
                    plugin.equipment().set(p.getUniqueId(), com.ch.rpgcore.equip.EquipSlot.WEAPON, hand);
                    plugin.stats().recalc(p);
                    plugin.sendStats(p, p);
                    plugin.msg(sender, "&7(장비창에 낀 무기에 넣었어요)");
                } else {
                    p.getInventory().setItemInMainHand(hand);
                    plugin.msg(sender, "&7손에 든 장비에 넣었어요. &f장비창에 껴야&7 스탯이 적용돼요. (손을 비우고 쓰면 낀 무기에 바로 넣어요)");
                }
                plugin.msg(sender, remove || value == 0
                        ? "&e" + stat.display() + " 스탯을 지웠어요."
                        : "&a" + stat.display() + " 을(를) " + stat.format(value) + " (으)로 설정했어요.");
            }
            case "장비보기" -> {
                Player p = player(sender);
                if (p == null) return;
                if (args.length < 2) {
                    plugin.msg(sender, "&7사용법: /rpg 장비보기 <플레이어>");
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    plugin.msg(sender, "&c접속 중인 플레이어가 아니에요.");
                    return;
                }
                plugin.openEquipment(p, target, true);
            }
            case "모드확인" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1])
                        : (sender instanceof Player p ? p : null);
                if (target == null) {
                    plugin.msg(sender, "&7사용법: /rpg 모드확인 <플레이어>");
                    return;
                }
                boolean modded = plugin.clientChannel().isModded(target);
                plugin.msg(sender, "&f" + target.getName() + ": " + (modded
                        ? "&a클라 모드 사용 중 (커스텀 장비창)"
                        : "&c클라 모드 인식 안 됨 (기본 상자 화면)"));
                plugin.msg(sender, "&8등록 채널: " + target.getListeningPluginChannels());
            }
            default -> usage(sender);
        }
    }

    private void usage(CommandSender s) {
        plugin.msg(s, "&6/rpg &7리로드 | 지급 | 아이템목록 | 장비화 | 무기종류 | 등급 | 레벨제한 | 강화 | 거래불가 | 스탯부여 | 스탯제거 | 장비보기 | 모드확인");
    }

    /** /장비생성 <부위> [등급] [거래불가] — 손에 든 아이템을 장비로. */
    private void createEquipment(CommandSender sender, String[] args) {
        Player p = player(sender);
        if (p == null) return;
        if (args.length < 1) {
            plugin.msg(sender, "&7사용법: /장비생성 <모자|상의|하의|신발|반지|목걸이|무기> [무기종류] [등급] [거래불가]");
            plugin.msg(sender, "&7무기종류(무기일 때 필수): " + com.ch.rpgcore.equip.WeaponType.allKorean());
            plugin.msg(sender, "&7등급: " + GRADES + " &8(없으면 커먼)");
            return;
        }
        ItemType type = ItemType.parse(args[0]);
        if (type == null) {
            plugin.msg(sender, "&c부위는 모자, 상의, 하의, 신발, 반지, 목걸이, 무기 중 하나예요.");
            return;
        }
        Grade grade = Grade.COMMON;
        boolean untradeable = false;
        com.ch.rpgcore.equip.WeaponType weapon = null;
        for (int i = 1; i < args.length; i++) {
            if (args[i].equals("거래불가") || args[i].equalsIgnoreCase("untradeable")) {
                untradeable = true;
                continue;
            }
            com.ch.rpgcore.equip.WeaponType wt = com.ch.rpgcore.equip.WeaponType.parse(args[i]);
            if (wt != null && type == ItemType.WEAPON) {
                weapon = wt;
                continue;
            }
            Grade g = Grade.parse(args[i]);
            if (g == null) {
                plugin.msg(sender, "&c'" + args[i] + "' 은(는) 등급이 아니에요. 등급: " + GRADES);
                return;
            }
            grade = g;
        }
        if (type == ItemType.WEAPON && weapon == null) {
            plugin.msg(sender, "&c무기는 종류를 꼭 정해야 해요: &f" + com.ch.rpgcore.equip.WeaponType.allKorean());
            plugin.msg(sender, "&7예) /장비생성 무기 검 레전더리 거래불가");
            return;
        }
        ItemStack hand = hand(p);
        if (hand == null) return;
        if (hand.getAmount() > 1) {
            plugin.msg(sender, "&c장비는 1개씩만 만들 수 있어요. 1개만 들어 주세요.");
            return;
        }
        RpgItems.setType(hand, type);
        RpgItems.setGrade(hand, grade);
        if (untradeable) RpgItems.setUntradeable(hand, true);
        if (weapon != null) RpgItems.setWeaponType(hand, weapon);
        p.getInventory().setItemInMainHand(hand);
        plugin.msg(sender, "&a" + grade.korean() + " " + type.korean() + (weapon != null ? "(" + weapon.korean() + ")" : "")
                + " 장비로 만들었어요"
                + (untradeable ? " &c(거래 불가)" : "") + "&a.");
        plugin.msg(sender, "&7스탯 넣기: &f/rpg 스탯부여 공격력 12.5");
    }

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        s.sendMessage("플레이어만 쓸 수 있어요.");
        return null;
    }

    private ItemStack hand(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            plugin.msg(p, "&c손에 아이템을 들어 주세요.");
            return null;
        }
        return hand;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String name = command.getName();
        if (name.equals("스탯")) {
            if (args.length == 1 && sender.hasPermission("chrpg.stats.others")) {
                Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
            }
        } else if (name.equals("장비생성")) {
            if (args.length == 1) Arrays.stream(ItemType.values()).forEach(t -> out.add(t.korean()));
            else if (args.length == 2 && ItemType.parse(args[0]) == ItemType.WEAPON) {
                Arrays.stream(com.ch.rpgcore.equip.WeaponType.values()).forEach(w -> out.add(w.korean()));
            } else {
                Arrays.stream(Grade.values()).forEach(g -> out.add(g.korean()));
                out.add("거래불가");
            }
        } else if (name.equals("rpg")) {
            if (args.length == 1) {
                out.addAll(ADMIN_SUBS);
            } else if (args.length == 2) {
                switch (args[0]) {
                    case "지급", "장비보기", "모드확인" -> Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                    case "장비화" -> Arrays.stream(ItemType.values()).forEach(t -> out.add(t.korean()));
                    case "등급" -> Arrays.stream(Grade.values()).forEach(g -> out.add(g.korean()));
                    case "무기종류" -> Arrays.stream(com.ch.rpgcore.equip.WeaponType.values()).forEach(w -> out.add(w.korean()));
                    case "거래불가" -> out.addAll(List.of("켜기", "끄기"));
                    case "스탯부여", "스탯제거" -> Arrays.stream(Stat.shown()).forEach(s -> out.add(s.korean()));
                    default -> { }
                }
            } else if (args.length == 3 && args[0].equals("지급")) {
                out.addAll(plugin.templates().ids());
            }
        }
        String last = args.length == 0 ? "" : args[args.length - 1];
        return out.stream().filter(s -> s.startsWith(last)).collect(Collectors.toList());
    }
}
