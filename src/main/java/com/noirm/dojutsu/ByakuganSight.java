package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.data.BodyMaps;
import com.noirm.network.CombatClientPackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Map;

/**
 * How well a Byakugan sees, and what looking costs (docs/WAVE_BOTH_EYES.md "Byakugan sight"). The open eye is free up to
 * {@link #FREE_RANGE} blocks; holding the focus to look farther drains a little chakra. The eye <b>trains</b> as it is used
 * ({@link WhiteEye#level}): it sees farther, and at level {@link #LEAVES_BODY_AT} it can <b>leave the body</b>: close the
 * eyes, open them in the focused state, and the view travels through walls while the body stays where it is.
 */
public final class ByakuganSight {
    /** The open eye sees this far for nothing. */
    public static final double FREE_RANGE = 100;
    /** Chakra a tick for looking farther than that, and for a view that has left the body. */
    public static final float FAR_DRAIN = 0.12f, TRAVEL_DRAIN = 0.3f;
    /** The level of the eye from which the view can leave the body, and how far it goes, per level. */
    public static final int LEAVES_BODY_AT = 3;
    public static final double TRAVEL_RANGE = 120, TRAVEL_PER_LEVEL = 60;
    /** Every level lets the eye see this much farther and guides the palm this much better. */
    public static final double RANGE_PER_LEVEL = 0.1;
    /** Training: a palm that lands, a gate shut, a second of looking far, and what a teacher's lesson multiplies it by. */
    public static final int XP_PALM = 1, XP_GATE = 8, XP_LOOK = 1;
    public static final int GUIDED = 3;
    /** What a client says about how it looks counts for this long. */
    private static final int STALE = 30;

    /** How the body stands while the view is elsewhere, played again every so many ticks. */
    private static final ResourceLocation AWAY_ANIMATION = Noirm.id("gentle_fist_far_view");
    private static final int AWAY_POSE = 20;

    private static final Map<LivingEntity, long[]> LOOKS = BodyMaps.weak();

    private ByakuganSight() {}

    /** The eye's training level, 0-5 (an NPC's by its class). */
    public static int level(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> d.eyes().white().level()).orElse(0);
        }
        return Math.min(5, (int) (com.noirm.bounty.NinjaClass.power(entity) / 16f));
    }

    /** How far {@code data}'s eye sees at its best. */
    public static double range(float control, int level, int sun) {
        return Math.min(Byakugan.MAX_SIGHT * 2, Byakugan.sightRange(control) * (1 + RANGE_PER_LEVEL * level) * SunsEye.range(sun));
    }

    /** How far a view that has left the body can go. */
    public static double travel(int level, int sun) {
        return (TRAVEL_RANGE + TRAVEL_PER_LEVEL * Math.max(0, level - LEAVES_BODY_AT)) * SunsEye.range(sun);
    }

    /** Can this eye leave its body? */
    public static boolean leavesBody(int level, int sun) {
        return level >= LEAVES_BODY_AT || sun >= 3;
    }

    // ---------------------------------------------------------------- training

    /** The eye learns from {@code amount} worth of use; more under a teacher. */
    public static void train(LivingEntity entity, int amount) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> {
            if (!data.eyes().hasByakugan()) {
                return;
            }
            WhiteEye eye = data.eyes().white();
            int before = eye.level();
            boolean guided = player.level().getGameTime() < eye.guidedUntil();
            eye.setXp(eye.xp() + amount * (guided ? GUIDED : 1));
            if (eye.level() > before) {
                player.displayClientMessage(Component.translatable("message.noirm.byakugan.level." + eye.level()).withStyle(ChatFormatting.AQUA), false);
                com.noirm.clanlife.HouseLessons.eyeGrew(player, eye.level());
                data.markPowersDirty();
            }
        });
    }

    /** A teacher's guidance: the eye learns {@value #GUIDED} times as fast for {@code ticks}. */
    public static void guide(ServerPlayer player, int ticks) {
        ShinobiCapability.get(player).ifPresent(d -> d.eyes().white()
                .setGuidedUntil(Math.max(d.eyes().white().guidedUntil(), player.level().getGameTime()) + ticks));
    }

    // ---------------------------------------------------------------- what looking costs

    /** The client says how it looks ({@link HyugaPackets.FarSight}). */
    static void looking(ServerPlayer player, int look) {
        if (look <= 0) {
            LOOKS.remove(player);
        } else {
            LOOKS.put(player, new long[]{look, player.level().getGameTime()});
        }
    }

    /** 0 as usual, 1 focused, 2 the view has left the body, 3 focused past the free range. */
    public static int look(LivingEntity entity) {
        long[] look = LOOKS.get(entity);
        return look == null || entity.level().getGameTime() - look[1] > STALE ? 0 : (int) look[0];
    }

    /** Every server tick for a player whose eye is open. */
    static void tick(ServerPlayer player, ShinobiData data) {
        int look = look(player);
        if (look == 0) {
            return;
        }
        if (look == 2 && player.tickCount % AWAY_POSE == 0) { // the body waits, a hand raised before closed eyes
            NoirmNetwork.sendToTrackingAndSelf(player, new CombatClientPackets.PlayAnimation(player.getId(), AWAY_ANIMATION, AWAY_POSE + 4));
        }
        if (player.tickCount % 20 == 0) {
            train(player, XP_LOOK);
        }
        float drain = look == 2 ? TRAVEL_DRAIN : look == 3 ? FAR_DRAIN : 0f;
        if (drain > 0f && data.eyes().white().sun() < 2 && !player.getAbilities().instabuild && !data.tryConsumeChakra(drain)) {
            LOOKS.remove(player);
            Sharingan.setActive(player, data, false);
            player.displayClientMessage(Component.translatable("message.noirm.byakugan.exhausted"), true);
        }
    }
}
