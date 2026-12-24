package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.bounty.Legendary;
import com.noirm.bounty.NinjaClass;
import com.noirm.combat.CombatSystem;
import com.noirm.config.NoirmConfig;
import com.noirm.data.BodyMaps;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.regent.Regent;
import com.noirm.rinnegan.Rinnegan;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.ref.WeakReference;
import java.util.EnumSet;
import java.util.Map;

/**
 * What eyes the whole world tells stories about do to a ninja who sees them open (the owner: "when ninjas see the rinnegan they should
 * be stunned, completely stunned for a sec, if theyre weak theyll run mostly, if theyre a bit stronger theyll fight just after being
 * stunned for a sec, and the super late game big threats just comment on it and fight"). Lesser eyes do a little of the same. Each of
 * them is only surprised once a minute by the same eyes.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class EyeFear {
    /** Three tomoe, a Mangekyō, the rings; how far off they are recognised (blocks). */
    public enum Dread {
        NONE(0), TOMOE(12), MANGEKYO(18), RINGS(30);

        final double seen;

        Dread(double seen) {
            this.seen = seen;
        }
    }

    public enum Answer { NONE, SPEAKS, FREEZES, RUNS }

    /** Ticks somebody runs, stands stunned before the rings (and startled before lesser eyes), and remembers what they saw. */
    public static final int RUNS = 200, STUNNED = 20, STARTLED = 10, REMEMBERS = 1200;
    /** One weak ninja in so many finds the courage to fight all the same. */
    private static final int BRAVE = 5;
    /** Ticks between two lines one player hears, so that a whole squad doesn't talk at once. */
    private static final int LINES = 50, SAID = 3;

    private record Seen(WeakReference<ServerPlayer> whose, Dread dread, long at, long runsUntil) {}

    private static final Map<LivingEntity, Seen> SEEN = BodyMaps.weak();
    private static final Map<LivingEntity, Long> SPOKEN = BodyMaps.weak();

    private EyeFear() {}

    /** What is open in {@code body}'s face right now. */
    public static Dread of(LivingEntity body) {
        if (Rinnegan.isOpen(body)) {
            return Dread.RINGS;
        }
        if (!(body instanceof Player player)) {
            return Dread.NONE;
        }
        return ShinobiCapability.get(player).map(data -> data.eyes().isMangekyoActive() ? Dread.MANGEKYO : data.eyes().activeStage() >= 3 ? Dread.TOMOE : Dread.NONE)
                .orElse(Dread.NONE);
    }

    /** What a ninja of {@code rank} does when they see them. */
    public static Answer answer(NinjaClass rank, boolean legend, Dread dread) {
        int nerve = legend ? 5 : rank.ordinal();
        return switch (dread) {
            case RINGS -> nerve <= 1 ? Answer.RUNS : nerve <= 3 ? Answer.FREEZES : Answer.SPEAKS;
            case MANGEKYO -> nerve == 0 ? Answer.RUNS : nerve == 1 ? Answer.FREEZES : nerve <= 3 ? Answer.SPEAKS : Answer.NONE;
            case TOMOE -> nerve == 0 ? Answer.FREEZES : nerve == 1 ? Answer.SPEAKS : Answer.NONE;
            default -> Answer.NONE;
        };
    }

    private static Answer answer(SparringNinja ninja, Dread dread) {
        Answer answer = answer(NinjaClass.of(ninja), Legendary.isLegendary(ninja) || Regent.isHe(ninja), dread);
        return answer == Answer.RUNS && dread == Dread.RINGS && brave(ninja) ? Answer.FREEZES : answer;
    }

    /** Weak, and stands their ground all the same ("they'll run mostly"). */
    public static boolean brave(SparringNinja ninja) {
        return Math.floorMod(ninja.getUUID().hashCode(), BRAVE) == 0;
    }

    /** Too frightened to pick a fight with {@code target} at all ({@code SparringNinja.wouldChallenge}). */
    public static boolean daunted(SparringNinja ninja, LivingEntity target) {
        return NoirmConfig.EYE_FEAR.get() && answer(ninja, of(target)) == Answer.RUNS;
    }

    /** Whom {@code ninja} is running from, or null. */
    public static LivingEntity runsFrom(SparringNinja ninja) {
        Seen seen = SEEN.get(ninja);
        if (seen == null || ninja.level().getGameTime() >= seen.runsUntil()) {
            return null;
        }
        return seen.whose().get();
    }

    @SubscribeEvent
    public static void fearTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && player.isAlive() && player.tickCount % 10 == 0) {
            look(player);
        }
    }

    /** Everybody who can see {@code player}'s eyes, and hasn't lately. */
    public static void look(ServerPlayer player) {
        Dread dread = NoirmConfig.EYE_FEAR.get() ? of(player) : Dread.NONE;
        if (dread == Dread.NONE) {
            return;
        }
        for (SparringNinja ninja : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(dread.seen), n -> cares(n, player))) {
            if (sees(ninja, player)) {
                meet(ninja, player, dread);
            }
        }
    }

    /** Somebody who might fight them: not their crew, no clone, nobody who is down already, and not the people of a village going about their day. */
    private static boolean cares(SparringNinja ninja, ServerPlayer player) {
        return !com.noirm.rinnegan.RinneReturn.broughtBack(ninja, player) && !com.noirm.rinnegan.RinneNpcs.ownWords(ninja) && ninja.isAlive() && !ninja.isYielded() && !ninja.isSimCopy() && ninja.leaderId() == null && !ninja.isAlliedTo(player)
                && (ninja.getTarget() == player || ninja.getTarget() == null && (!ninja.isResident() || of(player) == Dread.RINGS));
    }

    private static boolean sees(SparringNinja ninja, ServerPlayer player) {
        Vec3 to = player.getEyePosition().subtract(ninja.getEyePosition()).normalize();
        return (ninja.getTarget() == player || to.dot(ninja.getViewVector(1f)) > 0.1) && ninja.hasLineOfSight(player);
    }

    /** {@code ninja} looks into {@code player}'s eyes. */
    public static Answer meet(SparringNinja ninja, ServerPlayer player, Dread dread) {
        long now = ninja.level().getGameTime();
        Seen before = SEEN.get(ninja);
        if (before != null && before.whose().get() == player && before.dread().ordinal() >= dread.ordinal() && now - before.at() < REMEMBERS) {
            return Answer.NONE;
        }
        Answer answer = ninja.isResident() && ninja.getTarget() != player && answer(ninja, dread) != Answer.SPEAKS ? Answer.FREEZES : answer(ninja, dread); // at home they only stare
        SEEN.put(ninja, new Seen(new WeakReference<>(player), dread, now, answer == Answer.RUNS ? now + RUNS : 0));
        if (answer == Answer.NONE) {
            return answer;
        }
        ninja.getLookControl().setLookAt(player, 60f, 60f);
        if (dread == Dread.RINGS && answer != Answer.SPEAKS || answer == Answer.FREEZES) { // for a second there is nothing else in the world
            CombatSystem.stun(ninja, dread == Dread.RINGS ? STUNNED : STARTLED);
            ninja.getNavigation().stop();
            if (ninja.onGround()) {
                ninja.setDeltaMovement(Vec3.ZERO);
            }
        }
        if (answer == Answer.RUNS) {
            ninja.setTarget(null);
        }
        speak(ninja, player, dread, answer, now);
        return answer;
    }

    private static void speak(SparringNinja ninja, ServerPlayer player, Dread dread, Answer answer, long now) {
        Long last = SPOKEN.get(player);
        if (last != null && now - last < LINES && now >= last) {
            return;
        }
        SPOKEN.put(player, now);
        String key = "fear.noirm." + dread.name().toLowerCase(java.util.Locale.ROOT) + "." + answer.name().toLowerCase(java.util.Locale.ROOT) + "."
                + ninja.getRandom().nextInt(SAID);
        com.noirm.rinnegan.Voices.say(ninja, Component.translatable(key), 60);
    }

    /** Who runs doesn't turn round to fight, whatever is done to them. */
    @SubscribeEvent
    public static void noFight(LivingChangeTargetEvent event) {
        if (event.getNewTarget() != null && event.getEntity() instanceof SparringNinja ninja && runsFrom(ninja) == event.getNewTarget()) {
            event.setCanceled(true);
        }
    }

    /** Away from the eyes, as fast as they can. */
    public static final class Run extends Goal {
        private final SparringNinja ninja;

        public Run(SparringNinja ninja) {
            this.ninja = ninja;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return (runsFrom(ninja) != null || com.noirm.rinnegan.RinneDread.from(ninja) != null) && !ninja.isYielded() && !ninja.isPassenger();
        }

        @Override
        public void tick() {
            LivingEntity from = runsFrom(ninja);
            Vec3 away = from != null ? from.position() : com.noirm.rinnegan.RinneDread.from(ninja);
            if (away == null || CombatSystem.isStaggered(ninja) || !ninja.getNavigation().isDone()) {
                return;
            }
            Vec3 to = DefaultRandomPos.getPosAway(ninja, 20, 8, away);
            if (to != null) {
                ninja.getNavigation().moveTo(to.x, to.y, to.z, Mth.lerp(ninja.getRandom().nextFloat(), 1.35f, 1.55f));
            }
        }

        @Override
        public void stop() {
            ninja.getNavigation().stop();
        }
    }
}
