package com.noirm.workout;

import com.noirm.network.NoirmNetwork;
import com.noirm.workout.Exercise.Part;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A run started on purpose: you choose the pace with the wheel, your heart follows, and the closer you keep it to the good zone the more every second teaches.
 * Hills, sand, snow and shallow water beat you up and teach more. Fast teaches Speed, far teaches Stamina. Along a path of flags it is timed.
 */
public final class Running {
    /** Paces 1 to 5: how fast against a sprint, and how hard on the heart. */
    public static final float[] PACE = {0.72f, 0.88f, 1f, 1.14f, 1.32f}, HARD = {0.30f, 0.44f, 0.58f, 0.76f, 1.05f};
    /** The good zone of the heart. */
    public static final float ZONE_FROM = 0.55f, ZONE_TO = 0.78f;
    /** Reaching this it has to stop for breath. */
    public static final float BLOWN = 1f;
    private static final UUID PACE_ID = UUID.fromString("d1c4e8f2-0b57-4c1c-9a7e-61f0a5b7c301");

    /** One run. */
    public static final class Run {
        public int pace = 2, seconds, inZone, blown;
        public float heart = 0.2f, metres;
        Vec3 last;
        /** Along flags: which one is next, laps done, and when this lap began. */
        public BlockPos course;
        public int next, laps;
        public long lapBegan;
        boolean hands;
    }

    private static final Map<Player, Run> RUNS = com.noirm.data.BodyMaps.weak();

    private Running() {}

    public static Run of(Player player) {
        return RUNS.get(player);
    }

    /** They set out, on their feet or (strong arms) on their hands. */
    public static boolean begin(ServerPlayer player, boolean hands) {
        Body body = Body.of(player);
        if (body == null || player.isInWater() || player.isPassenger() || body.strained(Part.LEGS, player.level().getGameTime()) && !hands) {
            player.displayClientMessage(Component.translatable("message.noirm.gym.not_now"), true);
            return false;
        }
        if (hands && body.level(Part.ARMS) < 40) {
            player.displayClientMessage(Component.translatable("message.noirm.gym.needs", Part.ARMS.label(), 40, Math.round(body.level(Part.ARMS))), true);
            return false;
        }
        Workouts.end(player, false);
        Run run = new Run();
        run.last = player.position();
        run.hands = hands;
        run.course = Courses.startNear(player);
        RUNS.put(player, run);
        if (hands) {
            GymPackets.showNear(player, new GymPackets.Show(player.getId(), "handwalk", "", 0f));
        }
        pace(player, 0);
        send(player, run, true);
        if (run.course != null) {
            player.displayClientMessage(Component.translatable("message.noirm.run.course"), true);
        }
        return true;
    }

    public static void end(ServerPlayer player) {
        Run run = RUNS.remove(player);
        if (run == null) {
            return;
        }
        put(player, 0f);
        send(player, run, false);
        if (run.hands) {
            GymPackets.showNear(player, new GymPackets.Show(player.getId(), "", "", 0f));
        }
        Body body = Body.of(player);
        if (body == null || run.metres < 30) {
            return;
        }
        float share = run.seconds == 0 ? 0f : run.inZone / (float) run.seconds;
        player.displayClientMessage(Component.translatable("message.noirm.run.over", Math.round(run.metres), clock(run.seconds), Math.round(share * 100)), false);
        String key = run.hands ? "run_hands" : "run_far";
        if (body.best(key, run.metres) && run.metres > 200) {
            Journal.record(player, key, Math.round(run.metres));
        }
        if (share > 0.6f && run.metres >= 1000) {
            Walls.feat(player, Walls.Of.STAMINA);
        }
        if (share > 0.85f && run.seconds >= 60) {
            Workouts.golden(player.serverLevel(), player, 26);
        }
    }

    public static String clock(int seconds) {
        return seconds / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", seconds % 60);
    }

    /** One pace up or down. */
    public static void pace(ServerPlayer player, int by) {
        Run run = RUNS.get(player);
        if (run != null) {
            run.pace = Mth.clamp(run.pace + by, 0, PACE.length - 1);
            put(player, (run.blown > 0 ? 0.6f : PACE[run.pace]) * (run.hands ? 0.5f : 1f) - 1f);
            send(player, run, true);
        }
    }

    private static void put(Player player, float by) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(PACE_ID);
            if (Math.abs(by) > 0.001f) {
                speed.addTransientModifier(new AttributeModifier(PACE_ID, "noirm_run", by, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
        }
    }

    private static void send(ServerPlayer player, Run run, boolean on) {
        NoirmNetwork.sendToPlayer(player, new GymPackets.RunState(on, run.pace, run.heart, run.metres, run.seconds, run.blown > 0, run.laps, run.course == null ? -1 : run.next, run.hands));
    }

    /** What the ground asks for: 1 a road, more for sand, snow, water. */
    public static float ground(Player player) {
        BlockState under = player.level().getBlockState(player.getOnPos()), in = player.getFeetBlockState();
        float g = 1f;
        if (under.is(net.minecraft.tags.BlockTags.SAND) || under.is(Blocks.SOUL_SAND) || under.is(Blocks.MUD) || under.is(Blocks.CLAY)) {
            g = 1.3f;
        } else if (under.is(Blocks.SNOW_BLOCK) || under.is(Blocks.POWDER_SNOW) || in.is(Blocks.SNOW)) {
            g = 1.25f;
        } else if (under.is(net.minecraft.tags.BlockTags.ICE)) {
            g = 1.15f;
        }
        return player.isInWater() ? 1.45f : g;
    }

    /** Every tick on the server. */
    static void tick(ServerPlayer player, Body body) {
        Run run = RUNS.get(player);
        if (run == null) {
            return;
        }
        if (!player.isAlive() || player.isPassenger() || player.isSleeping() || Workouts.of(player) != null || player.isUnderWater()) {
            end(player);
            return;
        }
        if (run.course != null) {
            Courses.pass(player, run, body);
        }
        if (player.tickCount % 10 != 0) {
            return;
        }
        Vec3 now = player.position();
        double way = now.subtract(run.last).horizontalDistance(), up = Math.max(0, now.y - run.last.y);
        run.last = now;
        if (way > 14) {
            way = 0; // carried by something else
        }
        boolean moving = way > 0.8;
        float ground = ground(player), hill = Mth.clamp((float) (up / Math.max(0.5, way)), 0f, 1f);
        float lungs = body.level(Part.LUNGS), legs = body.level(run.hands ? Part.ARMS : Part.LEGS);
        // trained hearts bear more: the same pace asks less of them
        float ease = 1f / (1f + (lungs * 0.6f + legs * 0.4f - 10f) * 0.004f);
        float asks = moving ? HARD[run.pace] * (0.8f + 0.2f * ground + 0.5f * hill) * Mth.lerp(ease, 0.75f, 1f) * (1f + 0.4f * Weights.ratio(player)) * (run.hands ? 1.15f : 1f) : 0.12f;
        asks *= 1f + 0.12f * Math.min(1f, body.tired(Part.LUNGS)) + Math.min(0.12f, run.seconds / 3000f);
        run.heart += (asks - run.heart) * (asks > run.heart ? 0.055f : 0.09f);
        if (run.blown > 0) {
            if (--run.blown == 0) {
                pace(player, 0);
            }
        } else if (run.heart >= BLOWN) {
            run.blown = 10;
            run.pace = 0;
            pace(player, 0);
            player.displayClientMessage(Component.translatable("message.noirm.run.blown"), true);
        }
        run.metres += (float) way;
        if (player.tickCount % 20 == 0) {
            if (moving) {
                run.seconds++;
                boolean good = run.heart >= ZONE_FROM && run.heart <= ZONE_TO && run.blown == 0;
                run.inZone += good ? 1 : 0;
                float quality = good ? 1f : run.heart < ZONE_FROM ? 0.35f + 0.5f * run.heart / ZONE_FROM : 0.6f;
                teach(player, body, run, quality, ground, hill);
            }
            send(player, run, true);
        }
    }

    private static void teach(ServerPlayer player, Body body, Run run, float quality, float ground, float hill) {
        Exercise e = Exercise.get(run.hands ? "handwalk" : "run");
        float hard = (0.6f + 0.6f * HARD[run.pace]) * ground * (1f + hill), m = Multipliers.of(player, body, e);
        float worth = 1.25f * quality * hard * m * (body.easy() ? 0.5f : 1f);
        float fast = Mth.clamp((run.pace - 1) / 3f, 0f, 1f);
        Gains.work(player, "speed", worth * (0.35f + 0.75f * fast));
        Gains.work(player, "stamina", worth * (1.05f - 0.55f * fast) * (1f + Math.min(0.5f, run.metres / 4000f)));
        for (var part : e.parts().entrySet()) {
            Gains.work(player, part.getKey().key(), worth * 1.1f * part.getValue());
            if (Multipliers.tiredness()) {
                float cap = (260f + body.level(Part.LUNGS) * 4f) * (1f + (body.level(part.getKey()) - 10f) * 0.01f);
                body.setTired(part.getKey(), body.tired(part.getKey()) + part.getValue() * hard / cap);
            }
        }
        player.causeFoodExhaustion(0.05f * hard);
        body.warmUntil = Math.max(body.warmUntil, player.level().getGameTime() + 1200);
        body.sweatUntil = player.level().getGameTime() + 900;
        Journal.came(player, body);
        int metres = Math.round((float) (4.3 * PACE[run.pace]));
        Journal.daily(player, body, 3, metres);
        Programme.did(player, body, run.hands ? "handwalk" : "run", metres);
        if (Multipliers.tiredness() && body.tired(Part.LEGS) > 0.97f && player.getRandom().nextInt(60) == 0) {
            Workouts.strain(player, body, Part.LEGS);
            end(player);
        }
    }

    /** Crossing the land, without meaning it as training: a little. */
    static void travel(ServerPlayer player) {
        if (player.isSprinting() && player.onGround() && !player.isInWater() && RUNS.get(player) == null && player.tickCount % 40 == 0) {
            Gains.work(player, "speed", 0.7f);
            Gains.work(player, "stamina", 0.6f);
            Gains.work(player, "legs", 0.8f);
            Gains.work(player, "lungs", 0.6f);
        }
    }
}
