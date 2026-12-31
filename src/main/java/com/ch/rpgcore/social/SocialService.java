package com.ch.rpgcore.social;

import com.ch.rpgcore.CHRPGCore;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * 채팅 · 별명 · 칭호 · 디스코드 로그
 *  채팅: "칭호 별명(마크닉) : 내용"
 *  /별명 <한글>  · /별명관리 <닉> <별명|->
 *  /칭호 (목록 창에서 클릭해서 달기) · /칭호관리 ...
 *  칭호 목록: titles.yml · 플레이어: social.yml
 */
public final class SocialService implements Listener, TabExecutor {

    public static final class Title {
        public final String id;
        public String display;
        public String desc = "";
        /** 모두가 처음부터 가진 칭호 */
        public boolean everyone;
        /** 없는 사람한테는 목록에 안 보여요 */
        public boolean hidden;
        public Material icon = Material.NAME_TAG;

        Title(String id, String display) {
            this.id = id;
            this.display = display;
        }

        /** 보여줄 때: 앞뒤 &f (그림 칭호 · 색 번짐 막기) */
        public String shown() {
            return display == null || display.isEmpty() ? "" : "&f" + display + "&f";
        }
    }

    public static final class Data {
        public volatile String nick = "";
        public volatile String title = "";
        public volatile long nickChanged;
        public final Set<String> owned = ConcurrentHashMap.newKeySet();
        public volatile String name = "";
    }

    private static final LegacyComponentSerializer AMP = LegacyComponentSerializer.builder()
            .character('&').hexColors().useUnusualXRepeatedCharacterHexFormat().build();
    private static final Pattern HANGUL = Pattern.compile("^[가-힣]+$");

    private final CHRPGCore plugin;
    private final Map<String, Title> titles = new LinkedHashMap<>();
    private final Map<UUID, Data> data = new ConcurrentHashMap<>();
    private final ExecutorService discord = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CH-RPGcore-Discord");
        t.setDaemon(true);
        return t;
    });
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public SocialService(CHRPGCore plugin) {
        this.plugin = plugin;
    }

    private ConfigurationSection cfg(String path) {
        ConfigurationSection c = plugin.getConfig().getConfigurationSection(path);
        return c != null ? c : new YamlConfiguration();
    }

    public Data data(UUID id) {
        return data.computeIfAbsent(id, k -> new Data());
    }

    public Map<String, Title> titles() { return titles; }

    // ------------------------------------------------------------------ 이름 · 칭호

    public String nick(UUID id) {
        Data d = data.get(id);
        return d == null ? "" : d.nick;
    }

    /** 별명(마크닉), 별명이 없으면 마크닉 */
    public String displayName(Player p) {
        String n = nick(p.getUniqueId());
        return n.isEmpty() ? p.getName() : n + "(" + p.getName() + ")";
    }

    /** 별명, 없으면 마크닉 */
    public String shortName(Player p) {
        String n = nick(p.getUniqueId());
        return n.isEmpty() ? p.getName() : n;
    }

    public boolean owns(Player p, Title t) {
        return t.everyone || data(p.getUniqueId()).owned.contains(t.id) || p.hasPermission("chrpg.title." + t.id);
    }

    /** 단 칭호 (없거나 잃었으면 null) */
    public Title title(Player p) {
        Data d = data.get(p.getUniqueId());
        if (d == null || d.title.isEmpty()) return null;
        Title t = titles.get(d.title);
        return t == null || !owns(p, t) ? null : t;
    }

    /** 오프라인도: 단 칭호 표시 (권한 칭호는 확인 못 해요) */
    public String titleOf(UUID id) {
        Data d = data.get(id);
        if (d == null || d.title.isEmpty()) return "";
        Title t = titles.get(d.title);
        if (t == null) return "";
        Player on = Bukkit.getPlayer(id);
        if (on != null) return owns(on, t) ? t.shown() : "";
        return t.everyone || d.owned.contains(t.id) ? t.shown() : "";
    }

    /** 별명 → UUID (없으면 null) */
    public UUID byNick(String nick) {
        for (Map.Entry<UUID, Data> en : data.entrySet()) if (nick.equals(en.getValue().nick)) return en.getKey();
        return null;
    }

    /** 저장된 마크닉 → UUID (없으면 null) */
    public UUID byName(String name) {
        for (Map.Entry<UUID, Data> en : data.entrySet()) if (name.equalsIgnoreCase(en.getValue().name)) return en.getKey();
        return null;
    }

    public String titleText(Player p) {
        Title t = title(p);
        return t == null ? "" : t.shown();
    }

    /** 다른 플러그인(업적 등)에서 칭호 주기. 칭호가 없으면 만들어요. 새로 얻었으면 true */
    public boolean grant(UUID id, String titleId, String display, String desc) {
        Title t = titles.get(titleId);
        if (t == null) {
            t = new Title(titleId, display == null || display.isEmpty() ? "&7[" + titleId + "]" : display);
            t.desc = desc == null ? "" : desc;
            titles.put(titleId, t);
            saveTitles();
        }
        Data d = data(id);
        boolean fresh = d.owned.add(titleId);
        save();
        Player p = Bukkit.getPlayer(id);
        if (fresh && p != null) {
            msg(p, "&a새 칭호를 얻었어요: " + t.shown() + " &7(/칭호 에서 달 수 있어요)");
            sendDiscord("🏆 " + md(displayName(p)) + " 칭호 획득: " + md(strip(t.display)), "title");
        }
        return fresh;
    }

    /** 다른 플러그인(인기도 구간 등)에서 칭호 빼기. 달고 있었으면 떼요. 가지고 있었으면 true */
    public boolean revoke(UUID id, String titleId) {
        Data d = data.get(id);
        if (d == null || !d.owned.remove(titleId)) return false;
        if (titleId.equals(d.title)) {
            d.title = "";
            Player p = Bukkit.getPlayer(id);
            if (p != null) applyListName(p);
        }
        save();
        return true;
    }

    // ------------------------------------------------------------------ 채팅

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (!cfg("chat").getBoolean("enabled", true)) return;
        Player p = e.getPlayer();
        Title t = title(p);
        String nick = nick(p.getUniqueId());
        String nameColor = cfg("chat").getString("name-color", "&f");
        String sep = cfg("chat").getString("separator", " &7: &f");

        Component name = AMP.deserialize(nameColor + (nick.isEmpty() ? p.getName() : nick))
                .append(nick.isEmpty() ? Component.empty() : AMP.deserialize("&7(" + p.getName() + ")"));
        List<String> hover = new ArrayList<>();
        hover.add("&f" + (nick.isEmpty() ? p.getName() : nick + " &7(" + p.getName() + ")"));
        if (t != null) hover.add("&7칭호: " + t.shown() + (t.desc.isEmpty() ? "" : " &8- " + t.desc));
        Component hv = Component.empty();
        for (int i = 0; i < hover.size(); i++) hv = hv.append(AMP.deserialize((i > 0 ? "\n" : "") + hover.get(i)));
        name = name.hoverEvent(HoverEvent.showText(hv));

        Component prefix = t == null ? Component.empty() : AMP.deserialize(t.shown()).append(Component.text(" "));
        Component line = prefix.append(name).append(AMP.deserialize(sep));
        e.renderer((source, displayName, message, viewer) -> line.append(message.colorIfAbsent(NamedTextColor.WHITE)));

        String plain = PlainTextComponentSerializer.plainText().serialize(e.message());
        String tPlain = t == null ? "" : strip(t.display) + " ";
        String who = nick.isEmpty() ? p.getName() : nick + "(" + p.getName() + ")";
        sendDiscord(cfg("discord").getString("chat-format", "{title}**{name}** : {message}")
                .replace("{title}", tPlain).replace("{name}", md(who)).replace("{message}", md(plain)), "chat");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Data d = data(p.getUniqueId());
        if (!p.getName().equals(d.name)) {
            d.name = p.getName();
            save();
        }
        applyListName(p);
        if (cfg("discord").getBoolean("log-join-quit", true))
            sendDiscord("📥 **" + md(displayName(p)) + "** 님이 들어왔어요.", "join");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        if (cfg("discord").getBoolean("log-join-quit", true))
            sendDiscord("📤 **" + md(displayName(e.getPlayer())) + "** 님이 나갔어요.", "quit");
    }

    /** 탭 목록 이름: 칭호 + 별명 */
    public void applyListName(Player p) {
        if (!cfg("chat").getBoolean("tab-list", true)) return;
        Title t = title(p);
        String nick = nick(p.getUniqueId());
        p.playerListName(AMP.deserialize((t == null ? "" : t.shown() + " ") + "&f" + (nick.isEmpty() ? p.getName() : nick + "&7(" + p.getName() + ")")));
    }

    // ------------------------------------------------------------------ 디스코드

    private static String strip(String s) {
        return s == null ? "" : PlainTextComponentSerializer.plainText().serialize(AMP.deserialize(s));
    }

    /** 디스코드 마크다운 · 멘션 막기 */
    private static String md(String s) {
        return s.replace("\\", "\\\\").replace("*", "\\*").replace("_", "\\_").replace("~", "\\~")
                .replace("`", "\\`").replace("|", "\\|").replace(">", "\\>").replace("@", "@​");
    }

    private static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> { }
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.append('"').toString();
    }

    /** kind: chat · join · quit · nick · title · admin */
    public void sendDiscord(String content, String kind) {
        ConfigurationSection d = cfg("discord");
        String url = d.getString("webhook", "");
        if (url == null || url.isBlank() || !url.startsWith("https://")) return;
        if (!kind.equals("chat") && !d.getBoolean("log-" + switch (kind) {
            case "join", "quit" -> "join-quit";
            case "nick" -> "nickname";
            case "title" -> "title";
            default -> "admin";
        }, true)) return;
        String body = "{\"username\":" + json(d.getString("bot-name", "치킨월드 채팅")) + ",\"content\":" + json(content.length() > 1900 ? content.substring(0, 1900) + "…" : content)
                + ",\"allowed_mentions\":{\"parse\":[]}}";
        discord.submit(() -> {
            for (int attempt = 0; attempt < 3; attempt++) {
                try {
                    HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
                            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
                    HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
                    if (res.statusCode() == 429) {
                        double wait = 1;
                        var m = java.util.regex.Pattern.compile("\"retry_after\"\\s*:\\s*([0-9.]+)").matcher(res.body());
                        if (m.find()) wait = Double.parseDouble(m.group(1));
                        Thread.sleep((long) Math.min(10_000, wait * 1000 + 100));
                        continue;
                    }
                    if (res.statusCode() >= 400) plugin.getLogger().warning("디스코드 웹훅 오류 " + res.statusCode());
                    return;
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Exception ex) {
                    plugin.getLogger().warning("디스코드 웹훅 전송 실패: " + ex.getMessage());
                    return;
                }
            }
        });
    }

    // ------------------------------------------------------------------ 명령어

    private void msg(CommandSender s, String t) {
        plugin.msg(s, t);
    }

    /** 별명 검사. 문제 없으면 null */
    /** 외부(CH-Discord 입장 등록)용: 별명 규칙 검사. 문제 없으면 null, 있으면 &색 메시지 */
    public String validateNick(String n, UUID self) {
        return checkNick(n == null ? "" : n.trim(), self);
    }

    /** 외부(CH-Discord 입장 등록)용: 별명 넣기 (서버 스레드). 성공하면 null, 아니면 메시지 */
    public String setNick(UUID id, String name, String nick) {
        String err = checkNick(nick == null ? "" : nick.trim(), id);
        if (err != null) return err;
        Data d = data(id);
        String old = d.nick;
        d.nick = nick.trim();
        if (name != null && !name.isEmpty()) d.name = name;
        save();
        Player p = Bukkit.getPlayer(id);
        if (p != null) applyListName(p);
        if (!old.equals(d.nick))
            sendDiscord("📝 " + md(name == null ? id.toString() : name) + " 입장 등록 별명: " + (old.isEmpty() ? "(없음)" : md(old)) + " → **" + md(d.nick) + "**", "nick");
        return null;
    }

    private String checkNick(String n, UUID self) {
        int min = cfg("nickname").getInt("min", 2), max = cfg("nickname").getInt("max", 8);
        if (!HANGUL.matcher(n).matches()) return "&c별명은 한글만 쓸 수 있어요. &7(띄어쓰기 · 숫자 · 영어 · 특수문자 X, 완성된 글자만)";
        if (n.length() < min || n.length() > max) return "&c별명은 " + min + "~" + max + "글자예요.";
        for (String bad : cfg("nickname").getStringList("banned")) {
            if (!bad.isEmpty() && n.contains(bad)) return "&c쓸 수 없는 단어가 들어 있어요.";
        }
        for (Map.Entry<UUID, Data> en : data.entrySet()) {
            if (!en.getKey().equals(self) && n.equals(en.getValue().nick)) return "&c이미 누가 쓰고 있는 별명이에요.";
        }
        return null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName()) {
            case "별명" -> {
                if (!(sender instanceof Player p)) return true;
                Data d = data(p.getUniqueId());
                if (args.length == 0) {
                    msg(p, "&f내 별명: " + (d.nick.isEmpty() ? "&7없음" : "&e" + d.nick) + " &8· &7/별명 <한글 별명>");
                    return true;
                }
                if (args.length > 1) {
                    msg(p, "&c별명에는 띄어쓰기를 쓸 수 없어요.");
                    return true;
                }
                String n = args[0].trim();
                String err = checkNick(n, p.getUniqueId());
                if (err != null) {
                    msg(p, err);
                    return true;
                }
                long cd = cfg("nickname").getLong("cooldown-hours", 0) * 3_600_000L;
                long left = d.nickChanged + cd - System.currentTimeMillis();
                if (cd > 0 && left > 0 && !p.hasPermission("chrpg.admin")) {
                    msg(p, "&c별명은 " + (left / 3_600_000L + 1) + "시간 뒤에 다시 바꿀 수 있어요.");
                    return true;
                }
                String old = d.nick;
                d.nick = n;
                d.nickChanged = System.currentTimeMillis();
                d.name = p.getName();
                save();
                applyListName(p);
                msg(p, "&a별명을 &e" + n + " &a(으)로 바꿨어요!");
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.6f);
                sendDiscord("✏️ " + md(p.getName()) + " 별명 변경: " + (old.isEmpty() ? "(없음)" : md(old)) + " → **" + md(n) + "**", "nick");
            }
            case "별명관리" -> {
                if (!sender.hasPermission("chrpg.admin")) return true;
                if (args.length < 2) {
                    msg(sender, "&7/별명관리 <닉> <별명|-> &8(- = 지우기)");
                    return true;
                }
                OfflinePlayer op = Bukkit.getOfflinePlayer(args[0]);
                Data d = data(op.getUniqueId());
                if (args[1].equals("-")) d.nick = "";
                else {
                    String err = checkNick(args[1], op.getUniqueId());
                    if (err != null) {
                        msg(sender, err);
                        return true;
                    }
                    d.nick = args[1];
                }
                if (op.getName() != null) d.name = op.getName();
                save();
                if (op.getPlayer() != null) applyListName(op.getPlayer());
                msg(sender, "&a" + args[0] + " 별명: " + (d.nick.isEmpty() ? "없음" : d.nick));
                sendDiscord("🛠️ 관리자 " + md(sender.getName()) + " → " + md(args[0]) + " 별명 " + (d.nick.isEmpty() ? "삭제" : "**" + md(d.nick) + "**"), "admin");
            }
            case "칭호" -> {
                if (sender instanceof Player p) new Gui(p, 0).open();
            }
            case "칭호관리" -> admin(sender, args);
            default -> { }
        }
        return true;
    }

    private void admin(CommandSender s, String[] a) {
        if (!s.hasPermission("chrpg.admin")) return;
        String sub = a.length == 0 ? "" : a[0];
        switch (sub) {
            case "추가" -> {
                if (a.length < 3) {
                    msg(s, "&7/칭호관리 추가 <ID> <표시> &8(예: /칭호관리 추가 hero &6[영웅])");
                    return;
                }
                Title t = titles.computeIfAbsent(a[1], k -> new Title(k, ""));
                t.display = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
                saveTitles();
                msg(s, "&a칭호 " + a[1] + " = " + t.shown());
            }
            case "설명" -> {
                Title t = a.length >= 3 ? titles.get(a[1]) : null;
                if (t == null) {
                    msg(s, "&7/칭호관리 설명 <ID> <설명>");
                    return;
                }
                t.desc = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
                saveTitles();
                msg(s, "&a설명을 바꿨어요.");
            }
            case "삭제" -> {
                if (a.length < 2 || titles.remove(a[1]) == null) {
                    msg(s, "&c그런 칭호가 없어요.");
                    return;
                }
                saveTitles();
                msg(s, "&a칭호 " + a[1] + " 를 지웠어요.");
            }
            case "지급", "회수" -> {
                Title t = a.length >= 3 ? titles.get(a[2]) : null;
                if (t == null) {
                    msg(s, "&7/칭호관리 " + sub + " <닉> <칭호ID>");
                    return;
                }
                OfflinePlayer op = Bukkit.getOfflinePlayer(a[1]);
                Data d = data(op.getUniqueId());
                if (op.getName() != null && d.name.isEmpty()) d.name = op.getName();
                if (sub.equals("지급")) d.owned.add(t.id);
                else {
                    d.owned.remove(t.id);
                    if (d.title.equals(t.id)) d.title = "";
                }
                save();
                Player on = op.getPlayer();
                if (on != null) {
                    applyListName(on);
                    if (sub.equals("지급")) {
                        msg(on, "&a새 칭호를 얻었어요: " + t.shown() + " &7(/칭호)");
                        on.playSound(on.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
                    }
                }
                msg(s, "&a" + a[1] + " 에게 " + t.shown() + " &a" + sub);
                sendDiscord("🏷️ " + md(a[1]) + " 칭호 " + sub + ": " + md(strip(t.display)), "title");
            }
            case "모두" -> {
                Title t = a.length >= 2 ? titles.get(a[1]) : null;
                if (t == null) {
                    msg(s, "&7/칭호관리 모두 <칭호ID> &8(모두가 가진 기본 칭호로 켜고 끄기)");
                    return;
                }
                t.everyone = !t.everyone;
                saveTitles();
                msg(s, t.shown() + " &7모두에게: " + (t.everyone ? "&a켜짐" : "&c꺼짐"));
            }
            case "목록" -> {
                for (Title t : titles.values()) msg(s, "&7" + t.id + " &f" + t.shown() + (t.everyone ? " &8(모두)" : "") + (t.hidden ? " &8(숨김)" : ""));
            }
            case "리로드" -> {
                load();
                for (Player p : Bukkit.getOnlinePlayers()) applyListName(p);
                msg(s, "&a칭호 · 별명을 다시 불러왔어요. (칭호 " + titles.size() + "개)");
            }
            default -> msg(s, "&7/칭호관리 [추가|설명|삭제|지급|회수|모두|목록|리로드] &8(권한 chrpg.title.<ID> 로도 줄 수 있어요)");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String n = command.getName();
        if (n.equals("칭호관리")) {
            if (args.length == 1) out.addAll(List.of("추가", "설명", "삭제", "지급", "회수", "모두", "목록", "리로드"));
            else if (args.length == 2 && (args[0].equals("지급") || args[0].equals("회수"))) Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
            else if (args.length == 2) out.addAll(titles.keySet());
            else if (args.length == 3 && (args[0].equals("지급") || args[0].equals("회수"))) out.addAll(titles.keySet());
        } else if (n.equals("별명관리") && args.length == 1) Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        String last = args.length == 0 ? "" : args[args.length - 1];
        out.removeIf(s -> !s.startsWith(last));
        return out;
    }

    // ------------------------------------------------------------------ 칭호 창

    private final class Gui implements InventoryHolder {
        private final Player viewer;
        private final int page;
        private final Inventory inv;
        private final Map<Integer, Runnable> actions = new HashMap<>();

        Gui(Player viewer, int page) {
            this.viewer = viewer;
            this.page = page;
            this.inv = Bukkit.createInventory(this, 54, AMP.deserialize("&8칭호"));
        }

        @Override
        public Inventory getInventory() { return inv; }

        void open() {
            render();
            viewer.openInventory(inv);
        }

        private ItemStack item(Material m, String name, List<String> lore, boolean glow) {
            ItemStack it = new ItemStack(m);
            ItemMeta meta = it.getItemMeta();
            meta.displayName(AMP.deserialize(name).decoration(TextDecoration.ITALIC, false));
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(AMP.deserialize(s).decoration(TextDecoration.ITALIC, false));
            meta.lore(l);
            meta.addItemFlags(ItemFlag.values());
            if (glow) meta.setEnchantmentGlintOverride(true);
            it.setItemMeta(meta);
            return it;
        }

        void render() {
            inv.clear();
            actions.clear();
            Data d = data(viewer.getUniqueId());
            List<Title> list = new ArrayList<>();
            for (Title t : titles.values()) if (owns(viewer, t) || !t.hidden) list.add(t);
            list.sort(Comparator.comparing(t -> owns(viewer, t) ? 0 : 1));
            int per = 45;
            int pages = Math.max(1, (list.size() + per - 1) / per);
            for (int i = 0; i < per; i++) {
                int idx = page * per + i;
                if (idx >= list.size()) break;
                Title t = list.get(idx);
                boolean has = owns(viewer, t), on = t.id.equals(d.title) && has;
                List<String> lore = new ArrayList<>();
                if (!t.desc.isEmpty()) lore.add("&7" + t.desc);
                lore.add("");
                lore.add(on ? "&a달고 있어요 &7(클릭: 떼기)" : has ? "&e클릭: 달기" : "&8아직 없는 칭호예요");
                inv.setItem(i, item(has ? t.icon : Material.GRAY_DYE, has ? t.shown() : "&8" + strip(t.display), lore, on));
                if (has) actions.put(i, () -> {
                    d.title = on ? "" : t.id;
                    save();
                    applyListName(viewer);
                    if (plugin.nametags() != null) plugin.nametags().refresh(viewer);
                    msg(viewer, on ? "&7칭호를 뗐어요." : "&a칭호 " + t.shown() + " &a을(를) 달았어요!");
                    viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.3f);
                    sendDiscord("🏷️ " + md(displayName(viewer)) + " 칭호 " + (on ? "뗌" : "→ " + md(strip(t.display))), "title");
                });
            }
            ItemStack line = item(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
            for (int i = 45; i < 54; i++) inv.setItem(i, line);
            Title cur = title(viewer);
            String nick = nick(viewer.getUniqueId());
            inv.setItem(49, item(Material.NAME_TAG, "&f지금: " + (cur == null ? "&7칭호 없음" : cur.shown()), List.of(
                    "&7채팅에 이렇게 보여요:",
                    (cur == null ? "" : cur.shown() + " ") + "&f" + (nick.isEmpty() ? viewer.getName() : nick + "&7(" + viewer.getName() + ")") + " &7: &f안녕하세요!",
                    "", "&7별명은 &f/별명 <한글>&7 로 바꿔요"), false));
            if (page > 0) {
                inv.setItem(45, item(Material.ARROW, "&e◀ 이전", List.of(), false));
                actions.put(45, () -> new Gui(viewer, page - 1).open());
            }
            if (page + 1 < pages) {
                inv.setItem(53, item(Material.ARROW, "&e다음 ▶", List.of(), false));
                actions.put(53, () -> new Gui(viewer, page + 1).open());
            }
        }

        void click(int slot) {
            Runnable r = actions.get(slot);
            if (r == null) return;
            r.run();
            if (viewer.getOpenInventory().getTopInventory().getHolder() == this) render();
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Gui g)) return;
        e.setCancelled(true);
        if (e.getRawSlot() >= 0 && e.getRawSlot() < 54) g.click(e.getRawSlot());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Gui) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ 저장

    public void load() {
        titles.clear();
        File tf = new File(plugin.getDataFolder(), "titles.yml");
        if (!tf.exists()) {
            defaults();
            saveTitles();
        } else {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(tf);
            ConfigurationSection root = y.getConfigurationSection("titles");
            if (root != null) for (String id : root.getKeys(false)) {
                ConfigurationSection s = root.getConfigurationSection(id);
                if (s == null) continue;
                Title t = new Title(id, s.getString("display", "&7[" + id + "]"));
                t.desc = s.getString("desc", "");
                t.everyone = s.getBoolean("everyone", false);
                t.hidden = s.getBoolean("hidden", false);
                Material m = Material.matchMaterial(s.getString("icon", "NAME_TAG"));
                t.icon = m == null ? Material.NAME_TAG : m;
                titles.put(id, t);
            }
        }
        data.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "social.yml"));
        ConfigurationSection ps = y.getConfigurationSection("players");
        if (ps != null) for (String k : ps.getKeys(false)) {
            ConfigurationSection s = ps.getConfigurationSection(k);
            if (s == null) continue;
            try {
                Data d = new Data();
                d.nick = s.getString("nick", "");
                d.title = s.getString("title", "");
                d.nickChanged = s.getLong("nick-changed", 0);
                d.name = s.getString("name", "");
                d.owned.addAll(s.getStringList("owned"));
                data.put(UUID.fromString(k), d);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Data> en : data.entrySet()) {
            Data d = en.getValue();
            if (d.nick.isEmpty() && d.title.isEmpty() && d.owned.isEmpty()) continue;
            String b = "players." + en.getKey() + ".";
            y.set(b + "name", d.name);
            y.set(b + "nick", d.nick);
            y.set(b + "title", d.title);
            if (d.nickChanged > 0) y.set(b + "nick-changed", d.nickChanged);
            y.set(b + "owned", new ArrayList<>(d.owned));
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(new File(plugin.getDataFolder(), "social.yml"));
        } catch (IOException e) {
            plugin.getLogger().warning("social.yml 저장 실패: " + e.getMessage());
        }
    }

    public void saveTitles() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("칭호 목록. display 는 색 코드(&a, &#ff88aa) 가능",
                "everyone: true = 모두가 가진 칭호 · hidden: true = 없는 사람에겐 목록에 안 보여요",
                "주기: /칭호관리 지급 <닉> <ID> 또는 권한 chrpg.title.<ID>"));
        for (Title t : titles.values()) {
            String b = "titles." + t.id + ".";
            y.set(b + "display", t.display);
            y.set(b + "desc", t.desc);
            y.set(b + "icon", t.icon.name());
            if (t.everyone) y.set(b + "everyone", true);
            if (t.hidden) y.set(b + "hidden", true);
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(new File(plugin.getDataFolder(), "titles.yml"));
        } catch (IOException e) {
            plugin.getLogger().warning("titles.yml 저장 실패: " + e.getMessage());
        }
    }

    private void def(String id, String display, String desc, Material icon, boolean everyone, boolean hidden) {
        Title t = new Title(id, display);
        t.desc = desc;
        t.icon = icon;
        t.everyone = everyone;
        t.hidden = hidden;
        titles.put(id, t);
    }

    private void defaults() {
        def("newbie", "&a[새싹]", "치킨월드에 처음 온 모험가", Material.OAK_SAPLING, true, false);
        def("villager", "&e[주민]", "마을에 사는 사람", Material.BELL, true, false);
        def("pioneer", "&b[개척자]", "개척 레벨 10 달성", Material.COMPASS, false, false);
        def("pal_master", "&d[펠 마스터]", "펠 도감을 많이 채운 사람", Material.ENDER_EYE, false, false);
        def("angler", "&3[낚시왕]", "물고기를 많이 낚은 사람", Material.FISHING_ROD, false, false);
        def("chef", "&6[요리사]", "맛있는 요리를 만드는 사람", Material.SMOKER, false, false);
        def("sweetheart", "&c[사랑꾼]", "커플이 된 사람", Material.POPPY, false, false);
        def("supporter", "&#FFB347[후원자]", "서버를 도와준 고마운 분", Material.GOLD_INGOT, false, true);
        def("staff", "&c&l[관리자]", "서버 관리자", Material.NETHER_STAR, false, true);
    }

    public void shutdown() {
        save();
        discord.shutdown();
        try {
            discord.awaitTermination(3, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
