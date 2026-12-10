package com.ch.rpgcore.hook;

import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.skills.CustomComponentRegistry;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** MythicMobs 클래스를 직접 쓰는 부분. MythicMobs 가 있을 때만 불려요. */
final class MythicBridge {

    private MythicBridge() {}

    static void register(JavaPlugin plugin) {
        // com.ch.rpgcore.mythic 안의 @MythicMechanic (chrpgdamage) 등록
        new CustomComponentRegistry(plugin, "com.ch.rpgcore.mythic");
    }

    static boolean cast(Player player, String skill) {
        return MythicBukkit.inst().getAPIHelper().castSkill(player, skill);
    }

    static boolean isSkill(String name) {
        return MythicBukkit.inst().getSkillManager().getSkill(name).isPresent();
    }

    static boolean isMob(String name) {
        return MythicBukkit.inst().getMobManager().getMythicMob(name).isPresent();
    }

    /** MythicMobs 몹 소환, 주인 = 플레이어 (몹 스킬 안의 chrpgdamage 가 주인 스탯으로) */
    static org.bukkit.entity.Entity spawn(Player owner, String name, org.bukkit.Location at) {
        var mm = MythicBukkit.inst().getMobManager().getMythicMob(name).orElse(null);
        if (mm == null) return null;
        io.lumine.mythic.core.mobs.ActiveMob am = mm.spawn(io.lumine.mythic.bukkit.BukkitAdapter.adapt(at), 1);
        if (am == null) return null;
        setOwner(am, owner);
        return am.getEntity().getBukkitEntity();
    }

    /** 몹의 주인 플레이어 UUID (없으면 null) */
    static java.util.UUID owner(org.bukkit.entity.Entity e) {
        var am = MythicBukkit.inst().getMobManager().getActiveMob(e.getUniqueId()).orElse(null);
        if (am == null) return null;
        Object o = am.getOwner().orElse(null);
        if (o instanceof io.lumine.mythic.api.adapters.AbstractEntity ae) return ae.getUniqueId();
        if (o instanceof java.util.UUID u) return u;
        return null;
    }

    /** MythicMobs 버전마다 이름이 달라서 있는 걸로 */
    private static void setOwner(io.lumine.mythic.core.mobs.ActiveMob am, Player owner) {
        Object adapted = io.lumine.mythic.bukkit.BukkitAdapter.adapt(owner);
        for (java.lang.reflect.Method m : am.getClass().getMethods()) {
            if (m.getParameterCount() != 1) continue;
            String n = m.getName();
            if (!n.equals("setOwner") && !n.equals("setOwnerUUID")) continue;
            Class<?> t = m.getParameterTypes()[0];
            try {
                if (t == java.util.UUID.class) m.invoke(am, owner.getUniqueId());
                else if (t.isInstance(adapted)) m.invoke(am, adapted);
                else continue;
                return;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
    }
}
