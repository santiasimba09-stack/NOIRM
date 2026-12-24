package com.noirm.rinnegan;

import com.noirm.entity.SparringNinja;
import com.noirm.heart.Standing;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.AbstractVillager;

import java.util.Comparator;
import java.util.List;

/**
 * "Guilty?" - what the bell asks before it rings over somebody who has a name. It hangs still, it says what it has heard in them, and
 * whoever called it says the word. Said to somebody who has earned it, it falls far heavier; said to somebody who hasn't, it falls all
 * the same, and everybody near has seen that too. Nobody is asked twice.
 */
public final class RinneVerdict {
    /** What it can hear in somebody, the first {@link #WICKED} of them bad ones; how long it waits for the word; how much heavier it falls when it is a true one. */
    public static final int DEEDS = 12, WICKED = 7, WAITS = 130;
    static final float HEAVIER = 1.6f;
    private static final String JUDGED = "noirm_judged";
    private static final double SEEN = 26;

    private RinneVerdict() {}

    /** Somebody with a name of their own, that this bell doesn't know yet. */
    static boolean asks(LivingEntity caller, LivingEntity body) {
        return caller instanceof ServerPlayer && body != null && body.isAlive() && !RinneSix.is(body)
                && (body instanceof SparringNinja && body.hasCustomName() || body instanceof AbstractVillager && !body.isBaby()) && !body.getPersistentData().getBoolean(JUDGED);
    }

    /** What it hears in {@code body}: always the same. Those who hunt people for a living have seldom a good conscience. */
    public static int hears(LivingEntity body) {
        RandomSource same = RandomSource.create(body.getUUID().getMostSignificantBits() ^ 0x9E3779B97F4A7C15L);
        boolean bad = body instanceof SparringNinja ninja && !ninja.isResident() ? same.nextFloat() < 0.75f : same.nextFloat() < 0.35f;
        return bad ? same.nextInt(WICKED) : WICKED + same.nextInt(DEEDS - WICKED);
    }

    static boolean wicked(int hears) {
        return hears < WICKED;
    }

    /** It hangs over them and waits: what they say to that. */
    static void pleads(LivingEntity body, int hears) {
        Voices.say(body, wicked(hears) ? "bell.noirm.plea.bad" : "bell.noirm.plea.good", 5, 70);
    }

    /** The bell's own word, when nobody says one. */
    static boolean silence(LivingEntity body, int hears, LivingEntity caller) {
        return wicked(hears) || body instanceof Mob mob && mob.getTarget() == caller;
    }

    /** The word was said over {@code body}: whoever saw it says something, and doesn't forget it. */
    static void said(ServerPlayer by, LivingEntity body, int hears, boolean guilty) {
        ServerLevel level = by.serverLevel();
        body.getPersistentData().putBoolean(JUDGED, true);
        boolean true_ = guilty == wicked(hears);
        if (guilty) {
            RinneDeed.did(by, RinneDeed.GUILTY, 1);
        } else if (body instanceof Mob mob) { // let go: they have had enough of fighting for today
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
            RinneClock.later(level, 34, () -> Voices.say(body, "bell.noirm.free", 5, 80, by.getDisplayName()));
        }
        String seen = guilty ? true_ ? "bell.noirm.seen.guilty" : "bell.noirm.seen.wrong" : true_ ? "bell.noirm.seen.free" : "bell.noirm.seen.let";
        List<LivingEntity> round = level.getEntitiesOfClass(LivingEntity.class, by.getBoundingBox().minmax(body.getBoundingBox()).inflate(SEEN, 10, SEEN),
                e -> e != body && e != by && RinneSecrets.person(e) && e.isAlive() && !RinneSix.is(e)).stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(body))).limit(4).toList();
        for (int i = 0; i < round.size(); i++) {
            LivingEntity one = round.get(i);
            RinneClock.later(level, (guilty ? 60 : 40) + i * 34, () -> Voices.say(one, seen, 4, 80, body.getName()));
        }
        if (!round.isEmpty()) {
            Standing.of(level).add(by, body.blockPosition(), guilty ? true_ ? 2 : -9 : true_ ? 5 : -1, null);
        }
    }

    /** What the bell heard, for the page in front of whoever asks. */
    public static Component heard(int hears) {
        return Component.translatable("bell.noirm.hears." + Math.floorMod(hears, DEEDS));
    }
}
