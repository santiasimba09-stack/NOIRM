package com.noirm.workout;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.workout.Exercise.Kind;
import com.noirm.workout.Exercise.Part;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Training as it happens (the server's side): somebody takes a position ({@link #begin}), every repetition arrives with how well it was timed ({@link #rep}), and it
 * costs breath, tires the parts it uses and teaches. The screen decides when a repetition is well timed; the server how often there can be one, what it weighs and
 * what it is worth. Nothing goes on by itself.
 */
public final class Workouts {
    /** A perfect repetition teaches this much more than an okay one; easy mode teaches this share. */
    public static final float PERFECT = 2f, EASY = 0.25f;
    /** Repetitions in a row, all perfect, that make a perfect set. */
    public static final int PERFECT_SET = 5;
    /** Ticks without a repetition after which the set is over and the strength for the next one comes back, and how long that takes. */
    public static final int REST_AFTER = 50, REST = 200;
    /** At strength and lungs of 10, so many hard repetitions tire a part out. */
    public static final float CAPACITY = 70f;
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1f, 0.82f, 0.32f), 0.9f);

    /** One person at one exercise. */
    public static final class Session {
        public final Exercise exercise;
        /** What they lift ("" nothing), its kilos, and the thing in the world it came from. */
        public final String lift;
        public final float kilos;
        public final int thing;
        /** 0 fresh to 1 nothing left for this set. */
        public float effort;
        public int reps, set, perfect, best;
        public long lastRep, began;
        public Vec3 at;
        /** The most they move once, and all that moves. */
        public float most, total;
        /** Where the body faces meanwhile. */
        public float facing;
        /** One more than they have: a partner helped. */
        public boolean helped;
        /** The post they stand before, or null; and when it last hit them. */
        public com.noirm.entity.TrainingDummy post;
        long hurtAt;
        /** Dodging: 1 one log, 2 five of them, 3 five with the eyes bound. */
        public int logs = 1;
        /** How far they swam in it. */
        float metres;

        Session(Exercise exercise, String lift, float kilos, int thing) {
            this.exercise = exercise;
            this.lift = lift;
            this.kilos = kilos;
            this.thing = thing;
        }

        public int possible() {
            return Load.reps(most, total);
        }

        /** How near this is to the most they can do, 0 to 1. */
        public float heavy() {
            return total <= 0f || most <= 0f ? 0.1f : Mth.clamp(total / most, 0.02f, 1f);
        }
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

    private Workouts() {}

    public static Session of(Player player) {
        return SESSIONS.get(player.getUUID());
    }

    /** Why somebody can't start this now, or null. */
    public static Component refuses(Player player, Exercise e) {
        Body body = Body.of(player);
        if (body == null || player.isSpectator() || player.isPassenger() || player.isSleeping() || Montage.on(player) || com.noirm.downed.Downed.isDowned(player)) {
            return Component.translatable("message.noirm.gym.not_now");
        }
        for (var need : e.need().entrySet()) {
            if (body.level(need.getKey()) < need.getValue()) {
                return Component.translatable("message.noirm.gym.needs", need.getKey().label(), need.getValue(), Math.round(body.level(need.getKey())));
            }
        }
        if (e.inWater() != player.isInWater() && !(WildPlaces.underFall(player) && !e.inWater())) { // under a waterfall they stand
            return Component.translatable(e.inWater() ? "message.noirm.gym.water" : "message.noirm.gym.dry");
        }
        if (e.group().equals("climb") && Float.isNaN(wall(player))) {
            return Component.translatable("message.noirm.gym.wall");
        }
        if (e.id().equals("iron_body") && Partner.of(player) == null) {
            return Component.translatable("message.noirm.gym.partner");
        }
        if (e.group().equals("bar") && bar(player) == null) {
            return Component.translatable("message.noirm.gym.bar");
        }
        if (!e.inWater() && !player.onGround() && !e.group().equals("bar") && !e.group().equals("climb")) {
            return Component.translatable("message.noirm.gym.not_now");
        }
        return null;
    }

    /** The way to a wall they could climb (two solid blocks high right before them), or NaN. */
    public static float wall(Player player) {
        net.minecraft.core.Direction d = player.getDirection();
        net.minecraft.core.BlockPos at = player.blockPosition().relative(d);
        for (int up = 0; up < 2; up++) {
            net.minecraft.core.BlockPos p = at.above(up);
            if (!player.level().getBlockState(p).isFaceSturdy(player.level(), p, d.getOpposite())) {
                return Float.NaN;
            }
        }
        return d.toYRot();
    }

    /** Something to hang from above them: where the hands go, or null. */
    public static Vec3 bar(Player player) {
        net.minecraft.core.BlockPos feet = player.blockPosition();
        for (int up = 2; up <= 3; up++) {
            net.minecraft.core.BlockPos p = feet.above(up);
            var state = player.level().getBlockState(p);
            if (!state.isAir() && !state.getCollisionShape(player.level(), p).isEmpty() && (up == 2 || player.level().getBlockState(p.below()).getCollisionShape(player.level(), p.below()).isEmpty())) {
                return new Vec3(player.getX(), p.getY() + state.getCollisionShape(player.level(), p).min(net.minecraft.core.Direction.Axis.Y), player.getZ());
            }
        }
        return null;
    }

    /** They take the position. {@code thing}: the entity they lift, or null. */
    public static boolean begin(ServerPlayer player, Exercise e, LiftEntity thing) {
        return begin(player, e, thing, null);
    }

    /** The same before a {@code post}. */
    static boolean begin(ServerPlayer player, Exercise e, LiftEntity thing, com.noirm.entity.TrainingDummy post) {
        Component no = refuses(player, e);
        if (no != null) {
            player.displayClientMessage(no, true);
            return false;
        }
        end(player, false);
        boolean weights = thing != null && e.load() != Exercise.Load.NONE;
        Session s = new Session(e, weights ? thing.lift().id() : "", weights ? thing.kilos() : 0f, weights ? thing.getId() : -1);
        s.post = post;
        measure(player, s);
        if (weights && s.possible() == 0) {
            tooHeavy(player, thing);
            return false;
        }
        s.began = s.lastRep = player.level().getGameTime();
        Vec3 fall = e.inWater() || e.group().equals("run") ? null : WildPlaces.fall(player);
        if (fall != null) {
            player.teleportTo(fall.x, fall.y, fall.z);
        }
        s.at = player.position();
        SESSIONS.put(player.getUUID(), s);
        if (weights) {
            thing.takenBy(player);
        }
        s.facing = e.inWater() ? Float.NaN : e.group().equals("climb") ? wall(player) : player.getYRot();
        String what = s.lift;
        if (e.id().equals("dodge")) {
            s.logs = Posts.logs(player);
            what = Integer.toString(s.logs);
        }
        if (e.id().equals("kata")) { // the blows of their own style
            what = String.join(",", com.noirm.combat.StyleSkill.kata(com.noirm.combat.CombatSystem.styleFor(player)).stream().map(Object::toString).toList());
        }
        GymPackets.showNear(player, new GymPackets.Show(player.getId(), e.id(), what, s.kilos, s.facing));
        state(player, s);
        com.noirm.progress.BeginningsTrigger.training(player); // "Path of the Shinobi": first training
        return true;
    }

    private static void measure(Player player, Session s) {
        s.most = Load.most(player, s.exercise);
        s.total = Load.total(s.exercise, s.kilos, Weights.worn(player));
    }

    /** It doesn't move, and everybody sees it. */
    static void tooHeavy(ServerPlayer player, LiftEntity thing) {
        player.displayClientMessage(Component.translatable("message.noirm.gym.too_heavy", LiftEntity.kilos(thing.kilos())), true);
        player.level().playSound(null, thing.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.35f, 0.5f);
        ((ServerLevel) player.level()).sendParticles(ParticleTypes.POOF, thing.getX(), thing.getY() + 0.05, thing.getZ(), 4, 0.3, 0.02, 0.3, 0.01);
        com.noirm.combat.CombatEffects.play(player, Noirm.id("gym_strain"), 24);
    }

    /** A repetition was finished; {@code quality} 0 (bad) to 1 (perfect). Returns whether it counted. */
    public static boolean rep(ServerPlayer player, float quality) {
        Session s = of(player);
        if (s == null || !Float.isFinite(quality)) {
            return false;
        }
        long now = player.level().getGameTime();
        if (quality < 0f) { // off the beat: the row is over
            s.set = 0;
            s.perfect = 0;
            Posts.missed(player, s);
            if (s.exercise.id().equals("iron_body")) {
                Partner.strikes(player, 0f);
            }
            return false;
        }
        if (now - s.lastRep < Math.max(3, Math.round(s.exercise.pace() * (s.exercise.kind() == Kind.BEAT || s.exercise.kind() == Kind.STROKE ? 0.35f : 0.55f)))) {
            return false; // faster than a body can
        }
        Body body = Body.of(player);
        measure(player, s);
        quality = Mth.clamp(quality, 0f, 1f);
        int possible = s.possible();
        s.helped &= s.set > 0;
        float cost = 1f / Math.max(1, possible) * (1.12f - 0.24f * quality);
        if (possible == 0 || s.effort + cost * 0.5f > 1f && !Partner.oneMore(player, s)) {
            fail(player, s, body);
            return false;
        }
        if (!breath(player, s, quality)) {
            player.displayClientMessage(Component.translatable("message.noirm.gym.breath"), true);
            return false;
        }
        s.effort = Math.min(1f, s.effort + cost);
        s.lastRep = now;
        s.at = player.position();
        s.reps++;
        s.set++;
        s.best = Math.max(s.best, s.set);
        boolean perfect = quality >= 0.95f;
        s.perfect = perfect ? s.perfect + 1 : 0;
        teach(player, s, body, quality);
        if (s.exercise.id().equals("kata")) {
            com.noirm.combat.StyleSkill.practise(player, com.noirm.combat.CombatSystem.styleFor(player), 0.35f + 0.75f * quality * quality);
        }
        after(player, s, body, now);
        if (s.exercise.id().equals("iron_body")) {
            Partner.strikes(player, quality);
        }
        if (s.post != null) {
            Posts.beat(player, s.post, quality);
            if (s.exercise.id().equals("dodge")) {
                Posts.dodged(player, s, body, quality);
            }
        }
        GymPackets.showNear(player, new GymPackets.Done(player.getId(), s.set, quality, s.effort));
        state(player, s);
        return true;
    }

    /** Breath for one repetition (combat stamina): well timed ones cost less, trained lungs too. */
    private static boolean breath(ServerPlayer player, Session s, float quality) {
        if (player.getAbilities().instabuild) {
            return true;
        }
        Body body = Body.of(player);
        float cost = s.exercise.stamina() * (0.6f + 0.8f * s.heavy()) * (1.2f - 0.35f * quality) / (1f + (body.level(Part.LUNGS) - 10f) * 0.006f);
        return ShinobiCapability.get(player).map(d -> d.tryConsumeStamina(cost)).orElse(false);
    }

    private static void teach(ServerPlayer player, Session s, Body body, float quality) {
        Exercise e = s.exercise;
        float heavy = s.heavy();
        float timing = body.easy ? EASY : 0.5f + (PERFECT - 0.5f) * quality;
        float last = s.effort > 0.7f ? 1.5f : 1f; // the last hard ones teach the most
        float worth = 2.4f * timing * last * Multipliers.of(player, body, e) * (s.logs == 3 ? 2.2f : s.logs == 2 ? 1.5f : 1f);
        boolean steady = e.kind() == Kind.HOLD || e.kind() == Kind.BEAT || e.kind() == Kind.STROKE;
        for (var train : e.train().entrySet()) {
            float share = train.getValue();
            float how = switch (train.getKey()) {
                case "strength" -> steady ? 0.45f + 0.5f * heavy : 0.25f + 1.6f * (float) Math.pow(heavy, 1.4); // few with a lot
                case "stamina" -> steady ? 1f : 0.35f + 1.1f * (1f - heavy); // many with a little
                default -> 0.8f;
            };
            Gains.work(player, train.getKey(), worth * share * how);
        }
        for (var part : e.parts().entrySet()) {
            Gains.work(player, part.getKey().key(), worth * part.getValue() * (0.45f + 0.95f * heavy));
        }
    }

    private static void after(ServerPlayer player, Session s, Body body, long now) {
        float enduring = 1f + (body.level(Part.LUNGS) - 10f) * 0.012f;
        for (var part : s.exercise.parts().entrySet()) {
            float less = body.soaked(now) ? 0.8f : 1f;
            float more = part.getValue() * (0.35f + 0.95f * s.heavy()) / (CAPACITY * (1f + (body.level(part.getKey()) - 10f) * 0.02f) * enduring) * less;
            if (NoirmConfig.TRAINING_TIREDNESS.get()) {
                body.setTired(part.getKey(), body.tired(part.getKey()) + more);
            }
        }
        body.warmUntil = Math.max(body.warmUntil, now + 1200);
        body.sweatUntil = now + 900;
        if (s.set >= 6) {
            body.pumpedUntil = now + 12000;
        }
        Journal.trained(player, body, s.exercise, s.kilos, s.total);
        player.causeFoodExhaustion(0.10f + 0.16f * s.heavy());
        if (s.reps == 1 && s.thing >= 0 && player.level().getEntity(s.thing) instanceof LiftEntity stone) {
            WildPlaces.lifted(player, stone);
        }
        if (s.set == 1 && s.kilos > 0f && Load.reps(s.most, s.total) <= 2) {
            Walls.feat(player, Walls.Of.STRENGTH);
        }
        if (s.exercise.id().equals("wooden_man") && s.set >= 20 && s.set % 10 == 0) {
            Records.offer(player, "wooden_man", s.set);
            if (s.set == 60) {
                Walls.feat(player, Walls.Of.SPEED);
            }
        }
        if (player.level() instanceof ServerLevel level) {
            if (s.effort > 0.35f || player.level().random.nextInt(4) == 0) {
                level.sendParticles(ParticleTypes.FALLING_WATER, player.getX(), player.getY() + 0.9, player.getZ(), s.effort > 0.7f ? 3 : 1, 0.25, 0.3, 0.25, 0);
            }
            if (s.perfect > 0 && s.perfect % PERFECT_SET == 0) {
                golden(level, player, 26);
                level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.2f + 0.05f * Math.min(8, s.perfect / PERFECT_SET));
                body.add("perfect_sets", 1);
            }
        }
    }

    /** The golden twinkle. */
    public static void golden(ServerLevel level, LivingEntity at, int n) {
        level.sendParticles(GOLD, at.getX(), at.getY() + 1.0, at.getZ(), n, 0.55, 0.7, 0.55, 0.02);
        level.sendParticles(ParticleTypes.WAX_ON, at.getX(), at.getY() + 1.1, at.getZ(), n / 3, 0.5, 0.6, 0.5, 0.4);
    }

    /** Nothing left: the weight goes down, the set is over. It only hurts somebody who was worn out already. */
    private static void fail(ServerPlayer player, Session s, Body body) {
        long now = player.level().getGameTime();
        GymPackets.showNear(player, new GymPackets.Done(player.getId(), -1, 0f, 1f));
        for (var part : s.exercise.parts().entrySet()) {
            float worn = body.tired(part.getKey());
            if (worn > 0.85f && part.getValue() > 0.25f && NoirmConfig.TRAINING_TIREDNESS.get()
                    && player.getRandom().nextFloat() < (worn - 0.75f) * (body.warm(now) ? 0.5f : 1f)) {
                strain(player, body, part.getKey());
                break;
            }
        }
        s.lastRep = now;
        end(player, true);
    }

    /** That part is hurt for a day: weaker and slower with it. */
    public static void strain(Player player, Body body, Part part) {
        long now = player.level().getGameTime();
        body.strainUntil[part.ordinal()] = Math.max(body.strainUntil[part.ordinal()], now + Body.DAY);
        body.touch();
        player.displayClientMessage(Component.translatable("message.noirm.gym.strain", part.label()).withStyle(ChatFormatting.RED), false);
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 0.7f, 0.8f);
    }

    /** They get up. {@code dropped}: the weight falls out of their hands. */
    public static void end(ServerPlayer player, boolean dropped) {
        Session s = SESSIONS.remove(player.getUUID());
        if (s == null) {
            return;
        }
        if (player.level().getEntity(s.thing) instanceof LiftEntity thing) {
            thing.letGo(player, dropped);
        }
        GymPackets.showNear(player, new GymPackets.Show(player.getId(), "", "", 0f));
        Body body = Body.of(player);
        if (body != null && s.reps > 0) {
            Journal.finished(player, body, s);
        }
    }

    /** Every tick of somebody in a session. */
    static void tick(ServerPlayer player) {
        Session s = of(player);
        if (s == null) {
            return;
        }
        long now = player.level().getGameTime();
        boolean water = s.exercise.inWater();
        if (s.post != null && !s.post.isAlive() || !player.isAlive() || player.isPassenger() || water && now - s.lastRep > 20 && !player.isInWater() || !roams(s.exercise) && player.position().distanceToSqr(s.at) > 2.25
                || s.thing >= 0 && !(player.level().getEntity(s.thing) instanceof LiftEntity)) {
            end(player, false);
            return;
        }
        if (now - s.lastRep > REST_AFTER && s.effort > 0f) {
            float was = s.effort;
            s.effort = Math.max(0f, s.effort - 1f / REST);
            if (s.set > 0) {
                s.set = 0;
                s.perfect = 0;
            }
            if ((int) (was * 10f) != (int) (s.effort * 10f)) {
                state(player, s);
            }
        }
        if (now - s.lastRep > 20 * 90) {
            end(player, false); // away from the keyboard
        }
    }

    /** Exercises that go somewhere. */
    static boolean roams(Exercise e) {
        return e.inWater() || e.group().equals("climb");
    }

    private static void state(ServerPlayer player, Session s) {
        Body b = Body.of(player);
        float[] tired = new float[Part.values().length];
        for (Part p : Part.values()) {
            tired[p.ordinal()] = b == null ? 0f : b.tired(p);
        }
        NoirmNetwork.sendToPlayer(player, new GymPackets.Mine(s.exercise.id(), s.kilos, s.heavy(), s.possible(), s.effort, tired));
    }

    /** Hit while training: up at once, and warm. */
    public static void attacked(ServerPlayer player) {
        if (of(player) != null) {
            end(player, false);
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 200, 0, false, false));
            player.displayClientMessage(Component.translatable("message.noirm.gym.up").withStyle(ChatFormatting.GOLD), true);
        }
    }

    static void forget(Player player) {
        SESSIONS.remove(player.getUUID());
    }

    /** The entity's own copy for the drawing of ninjas ("" when they do nothing). */
    public static String code(Exercise e, String lift, float kilos, float speed) {
        return e == null ? "" : e.id() + "|" + lift + "|" + kilos + "|" + speed;
    }
}
