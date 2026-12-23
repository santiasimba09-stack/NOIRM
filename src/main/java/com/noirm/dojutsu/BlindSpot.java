package com.noirm.dojutsu;

import com.noirm.bounty.NinjaClass;
import com.noirm.data.BodyMaps;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;

/**
 * The best ninjas notice where a Byakugan doesn't look. Someone of class A or above who has fought an open white eye for
 * {@link #NOTICES_AFTER} ticks starts to go round behind it, to the narrow angle at the back of the neck. An eye without a
 * blind spot (enough control, or the Sun's Eye) gives them nothing to find.
 */
public final class BlindSpot {
    /** A minute and a half of fighting the same open eye, up close. */
    public static final int NOTICES_AFTER = 1800;
    public static final float NOTICES_FROM = 45f;
    private static final double CLOSE = 14;

    private static final class Study {
        private LivingEntity whom;
        private int ticks;
        private boolean knows;
    }

    private static final Map<LivingEntity, Study> STUDIES = BodyMaps.weak();

    private BlindSpot() {}

    /** Every tick {@code ninja} fights {@code eyes}. True: it knows where to stand. */
    public static boolean study(LivingEntity ninja, LivingEntity eyes) {
        if (!Byakugan.isActive(eyes) || NinjaClass.power(ninja) < NOTICES_FROM || !has(eyes) || ninja.distanceToSqr(eyes) > CLOSE * CLOSE) {
            return knows(ninja, eyes) && has(eyes) && Byakugan.isActive(eyes);
        }
        Study study = STUDIES.computeIfAbsent(ninja, n -> new Study());
        if (study.whom != eyes) {
            study.whom = eyes;
            study.ticks = 0;
            study.knows = false;
        }
        if (!study.knows && ++study.ticks >= NOTICES_AFTER) {
            study.knows = true;
            if (eyes instanceof ServerPlayer player) {
                player.displayClientMessage(Component.translatable("message.noirm.byakugan.blind_spot_found", ninja.getDisplayName()).withStyle(ChatFormatting.RED), true);
            }
        }
        return study.knows;
    }

    public static boolean knows(LivingEntity ninja, LivingEntity eyes) {
        Study study = STUDIES.get(ninja);
        return study != null && study.knows && study.whom == eyes;
    }

    /** Is there one at all? */
    public static boolean has(LivingEntity eyes) {
        return SunsEye.stage(eyes) < 2 && Byakugan.blindSpotDegrees(Byakugan.controlOf(eyes)) > 0f;
    }

    /** Which way round leads behind {@code eyes} soonest: 1 to {@code ninja}'s left, -1 to its right, 0: it's there. */
    public static float wayRound(LivingEntity ninja, LivingEntity eyes) {
        float at = (float) Math.toDegrees(Math.atan2(-(ninja.getX() - eyes.getX()), ninja.getZ() - eyes.getZ()));
        float off = Mth.wrapDegrees(eyes.getYHeadRot() + 180f - at);
        return Math.abs(off) < 6f ? 0f : Math.signum(off);
    }
}
