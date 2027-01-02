package com.noirm.talk;

import com.noirm.bounty.NinjaClass;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.ShadowClone;
import com.noirm.entity.SparringNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterDefinition;
import com.noirm.player.ShinobiData;
import com.noirm.weapon.WeaponMoves;
import com.noirm.workout.Weights;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * What somebody can notice when a player stands before them: the hour and the weather, blood and tired legs, eyes, weapons and weights, the name of a clan, who else has taught
 * them, what they answered last time. Lines ask for these words ({@code if}).
 */
public final class TalkFacts {
    private TalkFacts() {}

    /** Masters are remembered by who they are, everybody else by themselves. */
    public static String memoryOf(LivingEntity who, People.Person person) {
        return who instanceof MasterNinja || who.getPersistentData().contains(PUPIL) ? idOf(who, person) : "u:" + who.getUUID();
    }

    /** A pupil's tag: {@code <master>/<number>}. */
    public static final String PUPIL = "NoirmPupil";

    private static String idOf(LivingEntity who, People.Person person) {
        return who.getPersistentData().contains(PUPIL) ? "p:" + who.getPersistentData().getString(PUPIL) : person.id();
    }

    public static Set<String> of(Player player, LivingEntity who, People.Person person, ShinobiData data) {
        Set<String> f = new HashSet<>();
        Level level = player.level();
        TalkData talk = data.talk();
        long today = Apprentices.day(level);
        // the hour, the sky
        long t = level.getDayTime() % 24000;
        f.add(t < 1500 || t >= 23000 ? "dawn" : t < 5000 ? "morning" : t < 8000 ? "noon" : t < 12000 ? "afternoon" : t < 14000 ? "evening" : "night");
        if (t >= 13500 && t < 23000) {
            f.add("dark");
        }
        if (level.isRainingAt(player.blockPosition()) || level.isRaining() && level.canSeeSky(player.blockPosition())) {
            f.add(level.getBiome(player.blockPosition()).value().coldEnoughToSnow(player.blockPosition()) ? "snow" : "rain");
        }
        // you and them
        TalkData.Memory m = talk.ifKnown(memoryOf(who, person));
        if (m == null || m.talks < 1) {
            f.add("first");
        } else {
            f.add(m.last == today ? "again" : "newday");
            if (today - m.last >= 7) {
                f.add("long");
            }
            if (m.talks > 12) {
                f.add("old");
            }
            if (m.liking >= 10) {
                f.add("likes");
            }
            m.flags.forEach((k, v) -> f.add(k + "=" + v));
        }
        if (who instanceof MasterNinja master && master.masterId() != null) {
            ApprenticeRecord rec = data.masters().apprenticeIfAny(master.masterId().toString());
            if (data.masters().passed(master.masterId().toString())) {
                f.add("passed");
            }
            int tier = Bond.tier(data, master.masterId());
            for (int i = 1; i <= tier; i++) {
                f.add("bond" + i);
            }
            if (rec != null && rec.graduated) {
                f.add("graduate");
            }
            if (!master.life().doing().isEmpty()) {
                f.add(master.life().asleep() ? "asleep" : "doing:" + master.life().doing());
            }
            if (master.cameLate()) {
                f.add("late");
            }
            MasterDefinition def = master.definition();
            if (def != null && def.style().isPresent() && def.style().get().toString().equals(data.getCombatStyle())) {
                f.add("mystyle");
            }
        }
        for (String other : data.masters().passedTests()) {
            f.add("knows:" + other.substring(other.indexOf(':') + 1));
        }
        if (who instanceof com.noirm.entity.VillageMerchant && Neighbours.oneNear(who)) {
            f.add("hidden:near");
        }
        // the body
        float health = player.getHealth() / player.getMaxHealth();
        if (health < 0.5f) {
            f.add("hurt");
        }
        if (health < 0.2f) {
            f.add("dying");
        }
        if (com.noirm.gore.Gore.mark(player, com.noirm.gore.Gore.Mark.BLOOD) > 0.15f) {
            f.add("blood");
        }
        if (player.getFoodData().getFoodLevel() <= 7) {
            f.add("hungry");
        }
        float tired = data.body().tired();
        if (tired > 60) {
            f.add("tired");
        }
        if (Weights.worn(player) > 0) {
            f.add("weights");
        }
        if (player.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY)) {
            f.add("hidden");
        }
        // eyes, blood, arms
        var eyes = data.eyes();
        if (eyes.isRinneOpen()) {
            f.add("rinnegan");
        } else if (eyes.hasMangekyo() && eyes.isActive()) {
            f.add("mangekyo");
        } else if (eyes.sharinganStage() > 0 && eyes.isActive()) {
            f.add("sharingan");
        } else if (eyes.hasByakugan()) {
            f.add("byakugan");
        }
        if (eyes.isGone(com.noirm.dojutsu.EyeSide.LEFT) || eyes.isGone(com.noirm.dojutsu.EyeSide.RIGHT)) {
            f.add("oneeye");
        }
        if (data.identity().isAssigned()) {
            f.add("clan:" + data.identity().clanName().toLowerCase(Locale.ROOT));
            if (!data.identity().secondClanName().isEmpty()) {
                f.add("clan:" + data.identity().secondClanName().toLowerCase(Locale.ROOT));
            }
        }
        if (data.biju().isJinchuriki()) {
            f.add("beast");
        }
        var arms = WeaponMoves.movesetOf(player);
        if (arms != null) {
            f.add("armed");
            f.add("arm:" + arms.name().toLowerCase(Locale.ROOT));
        }
        if (player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) {
            f.add("bare");
        }
        f.add("rank:" + data.career().rank().name().toLowerCase(Locale.ROOT));
        if (data.crew().size() > 0) {
            f.add("crew");
        }
        if (!level.getEntitiesOfClass(ShadowClone.class, player.getBoundingBox().inflate(10), c -> c.isOwnedBy(player)).isEmpty()) {
            f.add("clones");
        }
        // how strong, against them
        float mine = NinjaClass.power(player), theirs = who instanceof SparringNinja ? NinjaClass.power(who) : 0;
        f.add("class:" + NinjaClass.of(player).name().toLowerCase(Locale.ROOT));
        if (theirs > 0) {
            f.add(mine > theirs * 1.15f ? "stronger" : mine < theirs * 0.4f ? "weak" : "near");
        }
        // the last fights
        int last = talk.fights.last();
        if (last != 0) {
            f.add(last > 0 ? "won" : "lost");
        }
        if (talk.plan.on()) {
            f.add(talk.plan.by.equals(person.id()) ? "plan" : "otherplan");
            if (talk.plan.ready && talk.plan.by.equals(person.id())) {
                f.add("plandone");
            }
        }
        if (talk.wordsUntil > level.getGameTime() && talk.wordsBy.equals(person.id())) {
            f.add("words");
        }
        return f;
    }
}
