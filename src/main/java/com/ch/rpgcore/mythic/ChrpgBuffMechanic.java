package com.ch.rpgcore.mythic;

import com.ch.rpgcore.CHRPGCore;
import com.ch.rpgcore.skill.Skill;
import com.ch.rpgcore.stat.Stat;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.core.skills.SkillExecutor;
import io.lumine.mythic.core.skills.SkillMechanic;
import io.lumine.mythic.core.utils.annotations.MythicMechanic;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.io.File;

/**
 * MythicMobs 메카닉: 아군 버프 (공격력·마력 n% 증가 n초).
 *
 *   - chrpgbuff{stat=공격력,마력;pct=15;t=10;name=랩소디;icon=harp_rhapsody} @PlayersInRadius{r=8}
 *
 * 같은 능력치 버프가 이미 걸려 있으면 무시돼요 (중첩 · 연장 없음). 플레이어에게만 걸려요.
 */
@MythicMechanic(author = "chickenmu000", name = "chrpgbuff", aliases = {"chbuff", "rpgbuff"},
        description = "CH-RPGcore 스탯 버프 (n% 증가 n초)")
public class ChrpgBuffMechanic extends SkillMechanic implements ITargetedEntitySkill {

    private final java.util.List<Stat> stats = new java.util.ArrayList<>();
    private final double pct, seconds;
    private final String name, icon;

    public ChrpgBuffMechanic(io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent event) {
        this(event.getContainer().getManager(), event.getContainer().getFile(),
                event.getConfig().getLine(), event.getConfig());
    }

    public ChrpgBuffMechanic(SkillExecutor manager, File file, String line, MythicLineConfig mlc) {
        super(manager, file, line, mlc);
        for (String s : mlc.getString(new String[]{"stat", "s"}, "공격력").split(",")) {
            Stat st = Stat.parse(s.trim());
            if (st != null) stats.add(st);
        }
        this.pct = mlc.getDouble(new String[]{"pct", "p", "percent"}, 10);
        this.seconds = mlc.getDouble(new String[]{"t", "time", "duration"}, 10);
        this.name = mlc.getString(new String[]{"name", "n"}, "버프");
        this.icon = mlc.getString(new String[]{"icon", "i"}, "");
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        CHRPGCore core = CHRPGCore.get();
        if (core == null || core.buffs() == null) return SkillResult.SUCCESS;
        if (!(target.getBukkitEntity() instanceof Player p) || p.isDead()) return SkillResult.SUCCESS;
        Runnable r = () -> {
            for (Stat st : stats) core.buffs().add(p, st, pct, Math.round(seconds * 1000), name, icon);
        };
        if (Bukkit.isPrimaryThread()) r.run();
        else Bukkit.getScheduler().runTask(core, r);
        return SkillResult.SUCCESS;
    }
}
