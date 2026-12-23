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
 * MythicMobs 메카닉: CH-RPGcore 스킬 쿨타임 걸기 (콤보 마지막 단계 등).
 *
 *   - chrpgcooldown{sk=sword_cutthroat;t=5} @self
 *
 * t 초에 쿨타임 감소 스탯 · 스킬 강화 쿨감이 똑같이 적용돼요. 이미 더 긴 쿨타임이면 그대로.
 */
@MythicMechanic(author = "chickenmu000", name = "chrpgcooldown", aliases = {"chcooldown", "rpgcooldown"},
        description = "CH-RPGcore 스킬 쿨타임을 걸어요")
public class ChrpgCooldownMechanic extends SkillMechanic implements ITargetedEntitySkill {

    private final String skillOption;
    private final double seconds;

    public ChrpgCooldownMechanic(io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent event) {
        this(event.getContainer().getManager(), event.getContainer().getFile(),
                event.getConfig().getLine(), event.getConfig());
    }

    public ChrpgCooldownMechanic(SkillExecutor manager, File file, String line, MythicLineConfig mlc) {
        super(manager, file, line, mlc);
        this.skillOption = mlc.getString(new String[]{"sk", "skill"}, null);
        this.seconds = mlc.getDouble(new String[]{"t", "time", "seconds"}, 1);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        CHRPGCore core = CHRPGCore.get();
        if (core == null || skillOption == null) return SkillResult.SUCCESS;
        Entity e = data.getCaster().getEntity().getBukkitEntity();
        if (!(e instanceof Player p)) return SkillResult.SUCCESS;
        Skill sk = core.skills().get(skillOption);
        if (sk == null) return SkillResult.SUCCESS;
        Runnable r = () -> core.skillEngine().forceCooldown(p, sk, Math.round(seconds * 1000));
        if (Bukkit.isPrimaryThread()) r.run();
        else Bukkit.getScheduler().runTask(core, r);
        return SkillResult.SUCCESS;
    }
}
