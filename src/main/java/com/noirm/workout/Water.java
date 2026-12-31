package com.noirm.workout;

import com.noirm.player.ShinobiCapability;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import com.noirm.workout.Exercise.Part;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;

/** What water does to a body and a body in water: air by the lungs, sinking under weights, cold, rivers, waterfalls, and learning to swim at all. */
public final class Water {
    /** Seconds under water with untrained lungs, and with the best (about 140). */
    public static final float AIR = 15f, AIR_MOST = 300f, AIR_LUNGS = 140f;
    /** Blocks swum in shallow water that cure somebody who can't swim. */
    public static final int LESSONS = 250;
    private static final UUID SWIM_ID = UUID.fromString("2f3b7c11-98d4-4d0a-a3b6-5e1e9ab0c402");

    private Water() {}

    /** Seconds of air at this level of lungs. */
    public static float air(float lungs) {
        return Mth.clamp(AIR + (lungs - 10f) / (AIR_LUNGS - 10f) * (AIR_MOST - AIR), AIR * 0.8f, AIR_MOST);
    }

    /** How much of a bubble this tick costs, 0 or 1. */
    static int breath(Player player, Body body, int amount) {
        if (amount <= 0) {
            return amount;
        }
        float each = AIR / air(body.level(Part.LUNGS)) * amount;
        int whole = (int) each;
        return whole + (player.getRandom().nextFloat() < each - whole ? 1 : 0);
    }

    /** The water falls on them here: how many blocks of it are above. */
    public static int falls(Player player) {
        int n = 0;
        for (int y = 0; y < 12; y++) {
            FluidState f = player.level().getFluidState(player.blockPosition().above(y));
            if (!f.is(FluidTags.WATER) || f.isSource() || !f.getValue(FlowingFluid.FALLING)) {
                break;
            }
            n++;
        }
        return n;
    }

    /** What a stroke here is worth: a current against them, a waterfall up, cold, weights. */
    static float hard(ServerPlayer player, Body body) {
        BlockPos at = player.blockPosition();
        FluidState f = player.level().getFluidState(at);
        float hard = 1f + 0.8f * Weights.ratio(player);
        Vec3 flow = f.getFlow(player.level(), at), go = player.getDeltaMovement().add(player.getLookAngle().scale(0.05));
        if (falls(player) >= 3) {
            hard += 1.6f;
        } else if (flow.horizontalDistanceSqr() > 0.01 && flow.normalize().dot(go.normalize()) < -0.3) {
            hard += 0.6f;
        }
        return cold(player) ? hard + 0.15f : hard;
    }

    public static boolean cold(Player player) {
        return player.level().getBiome(player.blockPosition()).value().coldEnoughToSnow(player.blockPosition());
    }

    /** Twice a second for whoever is in the water. */
    static void tick(ServerPlayer player, Body body) {
        AttributeInstance swim = player.getAttribute(ForgeMod.SWIM_SPEED.get());
        float by = Mth.clamp((body.level(Part.LUNGS) + body.level(Part.ARMS) + body.level(Part.LEGS) - 30f) / 3f * 0.006f, -0.05f, 1.2f);
        if (swim != null) {
            AttributeModifier old = swim.getModifier(SWIM_ID);
            if (old == null || Math.abs(old.getAmount() - by) > 0.01) {
                swim.removeModifier(SWIM_ID);
                swim.addTransientModifier(new AttributeModifier(SWIM_ID, "noirm_swims", by, AttributeModifier.Operation.MULTIPLY_BASE));
            }
        }
        if (!player.isInWater()) {
            body.swumFrom = null;
            return;
        }
        Vec3 now = player.position();
        double way = body.swumFrom == null ? 0 : now.distanceTo(body.swumFrom);
        body.swumFrom = now;
        boolean deep = !player.onGround() && player.level().getFluidState(player.blockPosition()).is(FluidTags.WATER);
        if (deep && way > 0.5 && way < 12 && !player.isPassenger()) {
            boolean stroke = Workouts.of(player) != null && Workouts.of(player).exercise.inWater();
            if (stroke) {
                Workouts.of(player).metres += (float) way;
            } else { // paddling along: a little
                Gains.work(player, "stamina", 0.35f);
                Gains.work(player, "lungs", 0.5f);
                Gains.work(player, "arms", 0.3f);
                Gains.work(player, "legs", 0.25f);
            }
            int before = body.count("swum");
            body.add("swum", (int) Math.round(way));
            if (before / 100 != body.count("swum") / 100) {
                Journal.came(player, body);
            }
            lessons(player, (int) Math.round(way));
        }
        if (player.isUnderWater() && player.tickCount % 20 < 10) {
            Gains.work(player, "lungs", 0.35f + 0.9f * (1f - Mth.clamp(player.getAirSupply() / (float) player.getMaxAirSupply(), 0f, 1f)));
        }
        if (cold(player) && player.tickCount % 100 < 10) {
            Gains.work(player, "durability", 1.2f);
            Gains.work(player, "willpower", 1.0f);
            player.setTicksFrozen(Math.min(player.getTicksRequiredToFreeze() - 20, player.getTicksFrozen() + 60));
        }
        int falling = falls(player);
        if (falling >= 4 && Workouts.of(player) == null && way < 0.35 && player.onGround()) { // standing under a waterfall
            float heavy = Math.min(1.8f, 0.6f + falling * 0.1f);
            Gains.work(player, "willpower", 0.9f * heavy);
            Gains.work(player, "durability", 0.7f * heavy);
            Gains.work(player, "core", 0.5f * heavy);
            if (body.add("falls_seconds", 1) % 40 == 1) {
                player.displayClientMessage(Component.translatable("message.noirm.water.falls"), true);
            }
        }
    }

    /** Somebody who can't swim learns it where they can stand. */
    private static void lessons(ServerPlayer player, int metres) {
        ShinobiCapability.get(player).ifPresent(data -> {
            if (Perks.get(data, Perk.CANT_SWIM) <= 0f || !shallow(player)) {
                return;
            }
            Body body = data.body();
            int done = body.add("swim_lessons", metres);
            if (done < LESSONS) {
                if (done / 50 != (done - metres) / 50) {
                    player.displayClientMessage(Component.translatable("message.noirm.water.lesson", done, LESSONS), true);
                }
                return;
            }
            for (String id : java.util.List.copyOf(data.talents().talents())) {
                var talent = com.noirm.traits.Talents.get(id);
                if (talent != null && talent.modifiers().getOrDefault(Perk.CANT_SWIM.key(), 0f) > 0f) {
                    data.talents().remove(id);
                    data.markPowersDirty();
                    com.noirm.gifts.GiftGrowth.overcome(player, data, id);
                    player.displayClientMessage(Component.translatable("message.noirm.water.learned").withStyle(net.minecraft.ChatFormatting.GOLD), false);
                }
            }
        });
    }

    private static boolean shallow(Player player) {
        BlockPos p = player.blockPosition();
        return !player.level().getFluidState(p.below(2)).is(FluidTags.WATER);
    }
}
