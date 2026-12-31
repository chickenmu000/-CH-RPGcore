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
 * MythicMobs 메카닉: CH-RPGcore 스탯으로 아군(플레이어) 회복.
 *
 *   - chrpgheal{sk=harp_sound_wave;ratio=60} @PlayersNearOrigin{r=3}
 *
 * 회복량(RPG 체력) = (기본피해 + 기준 스탯) × ratio% × 스킬 강화 배율
 * 시전자 본인은 회복하지 않아요 (self=true 면 본인도).
 */
@MythicMechanic(author = "chickenmu000", name = "chrpgheal", aliases = {"chheal", "rpgheal"},
        description = "CH-RPGcore 스탯(마력 등)으로 플레이어를 회복해요")
public class ChrpgHealMechanic extends SkillMechanic implements ITargetedEntitySkill {

    private final io.lumine.mythic.api.skills.placeholders.PlaceholderDouble ratio;
    private final String statOption;
    private final io.lumine.mythic.api.skills.placeholders.PlaceholderString skillOption;
    private final boolean self;

    public ChrpgHealMechanic(io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent event) {
        this(event.getContainer().getManager(), event.getContainer().getFile(),
                event.getConfig().getLine(), event.getConfig());
    }

    public ChrpgHealMechanic(SkillExecutor manager, File file, String line, MythicLineConfig mlc) {
        super(manager, file, line, mlc);
        // 스킬 파라미터도 돼요: ratio=<skill.damage>, sk=<skill.sk>
        this.ratio = mlc.getPlaceholderDouble(new String[]{"ratio", "r", "percent"}, 100);
        this.statOption = mlc.getString(new String[]{"stat", "s"}, "auto");
        this.skillOption = mlc.getPlaceholderString(new String[]{"sk", "skill"}, "");
        this.self = mlc.getBoolean(new String[]{"self"}, false);
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        CHRPGCore core = CHRPGCore.get();
        if (core == null) return SkillResult.SUCCESS;
        Entity casterEntity = data.getCaster().getEntity().getBukkitEntity();
        if (!(casterEntity instanceof Player)) {
            java.util.UUID owner = core.mythic().owner(casterEntity);
            Player op = owner == null ? null : Bukkit.getPlayer(owner);
            if (op != null) casterEntity = op;
        }
        if (!(casterEntity instanceof Player caster)) return SkillResult.SUCCESS;
        if (!(target.getBukkitEntity() instanceof Player t) || t.isDead()) return SkillResult.SUCCESS;
        if (t.equals(caster) && !self) return SkillResult.SUCCESS;

        String skId = skillOption.get(data, target);
        double ratio = this.ratio.get(data, target);
        Skill sk = skId != null && !skId.isBlank() && !skId.startsWith("<") ? core.skills().get(skId) : null;
        if (sk == null) sk = core.skillEngine().lastCast(caster);
        Stat stat = Stat.parse(statOption);
        if (stat != Stat.ATTACK && stat != Stat.MAGIC) stat = core.skillEngine().damageStat(caster, sk);
        double base = sk != null ? sk.baseDamage() : 0;
        double amount = (base + core.stats().get(caster, stat)) * ratio / 100.0 * core.skillEngine().upgradeMul(caster, sk)
                * com.ch.rpgcore.api.HealHook.of(caster, t); // 레이드 권장 장비 미달 등
        Runnable heal = () -> {
            if (!t.isOnline() || t.isDead()) return;
            org.bukkit.attribute.AttributeInstance a = t.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            double max = a == null ? 20 : a.getValue();
            double real = amount / Math.max(1e-6, core.stats().hpScale(t)); // RPG 체력 → 실제 체력
            double before = t.getHealth();
            t.setHealth(Math.min(max, t.getHealth() + Math.max(0, real)));
            com.ch.rpgcore.api.HealHook.healed(caster, t, (t.getHealth() - before) * core.stats().hpScale(t));
            t.getWorld().spawnParticle(org.bukkit.Particle.HEART, t.getLocation().add(0, t.getHeight() + 0.3, 0), 2, 0.3, 0.1, 0.3, 0);
        };
        if (Bukkit.isPrimaryThread()) heal.run();
        else Bukkit.getScheduler().runTask(core, heal);
        return SkillResult.SUCCESS;
    }
}
