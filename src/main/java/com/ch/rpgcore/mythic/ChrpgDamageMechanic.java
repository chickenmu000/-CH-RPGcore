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
 * MythicMobs 메카닉: CH-RPGcore 스탯으로 피해 주기.
 *
 *   - chrpgdamage{ratio=150} @EntitiesInCone{r=4;a=90}
 *
 * 옵션
 *   ratio (r)   이 타의 비율 %          기본 100
 *   mul   (m)   비율에 곱하기            기본 1 (예: ratio=<skill.damage>;mul=1.5)
 *   stat  (s)   공격력 / 마력 / auto     기본 auto = 스킬의 피해 기준 (/스킬설정 기준), "무기" 면 무기 종류
 *   base  (b)   기본피해                 기본 = 스킬창 스킬의 기본피해 (없으면 0)
 *
 * 피해 = (기본피해 + 기준 스탯) × ratio% , 치명타 적용. 시전자가 플레이어일 때만, 플레이어는 안 맞아요.
 */
@MythicMechanic(author = "chickenmu000", name = "chrpgdamage", aliases = {"chdamage", "rpgdamage"},
        description = "CH-RPGcore 스탯(공격력/마력)으로 피해를 줘요")
public class ChrpgDamageMechanic extends SkillMechanic implements ITargetedEntitySkill {

    private final io.lumine.mythic.api.skills.placeholders.PlaceholderDouble ratio;
    private final double mul;
    private final String statOption;
    private final double baseOption;
    /** 어느 스킬의 피해인지 (직업 스킬 id). 강화 단계·기준 스탯을 그 스킬에서 가져와요 */
    private final io.lumine.mythic.api.skills.placeholders.PlaceholderString skillOption;

    /** MythicMobs 5.13 이상은 이 생성자로 만들어요 */
    public ChrpgDamageMechanic(io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent event) {
        this(event.getContainer().getManager(), event.getContainer().getFile(),
                event.getConfig().getLine(), event.getConfig());
    }

    public ChrpgDamageMechanic(SkillExecutor manager, File file, String line, MythicLineConfig mlc) {
        super(manager, file, line, mlc);
        // 스킬 파라미터도 돼요: ratio=<skill.damage>, sk=<skill.sk>
        this.ratio = mlc.getPlaceholderDouble(new String[]{"ratio", "r", "percent"}, 100);
        this.mul = mlc.getDouble(new String[]{"mul", "m"}, 1);
        this.statOption = mlc.getString(new String[]{"stat", "s"}, "auto");
        this.baseOption = mlc.getDouble(new String[]{"base", "b"}, -1);
        this.skillOption = mlc.getPlaceholderString(new String[]{"sk", "skill"}, "");
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        CHRPGCore core = CHRPGCore.get();
        if (core == null) return SkillResult.SUCCESS;
        Entity casterEntity = data.getCaster().getEntity().getBukkitEntity();
        Entity targetEntity = target.getBukkitEntity();
        // 스킬로 소환한 몹(투사체 등)이 쓰면 주인 플레이어의 스탯으로
        if (!(casterEntity instanceof Player)) {
            java.util.UUID owner = core.mythic().owner(casterEntity);
            Player op = owner == null ? null : Bukkit.getPlayer(owner);
            if (op != null) casterEntity = op;
        }
        if (!(casterEntity instanceof Player player)) return SkillResult.SUCCESS;
        if (!(targetEntity instanceof LivingEntity living) || targetEntity instanceof Player) return SkillResult.SUCCESS;

        String skId = skillOption.get(data, target);
        double ratio = this.ratio.get(data, target) * mul;
        Skill last = skId != null && !skId.isBlank() && !skId.startsWith("<") ? core.skills().get(skId) : null;
        if (last == null) last = core.skillEngine().lastCast(player);
        Stat stat = Stat.parse(statOption);
        if (stat != Stat.ATTACK && stat != Stat.MAGIC) {
            stat = core.skillEngine().damageStat(player, last);
        }
        double base = baseOption >= 0 ? baseOption : (last != null ? last.baseDamage() : 0);

        Stat finalStat = stat;
        Skill finalSkill = last;
        Runnable hit = () -> core.skillEngine().dealDamage(player, living, finalStat, base, ratio, finalSkill);
        if (Bukkit.isPrimaryThread()) hit.run();
        else Bukkit.getScheduler().runTask(core, hit);
        return SkillResult.SUCCESS;
    }
}
