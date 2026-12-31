package com.noirm.workout;

import com.noirm.ally.Crew;
import com.noirm.entity.SparringNinja;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * Sitting in a hot spring (told by jiraiya/HotSprings, once a second or so, while they are in one): muscles stop aching faster, strains heal twice as fast, and for half a day
 * training tires less. Whoever stands still sits down; the crew comes in too, and talks.
 */
public final class Soak {
    /** Seconds in the water until it counts, and how long it lasts (ticks). */
    public static final int SECONDS = 20, LASTS = 12000;

    private Soak() {}

    public static void tick(ServerPlayer player, Body body) {
        long now = player.level().getGameTime();
        boolean still = player.getDeltaMovement().horizontalDistanceSqr() < 0.0004 && player.xxa == 0f && player.zza == 0f && Workouts.of(player) == null;
        int sat = still ? body.sits + 1 : 0;
        if (still && sat >= 2) {
            GymPackets.showNear(player, new GymPackets.Show(player.getId(), "soak", "", 0f, player.getYRot(), 0.0125f));
        } else if (body.sits >= 2) {
            GymPackets.showNear(player, new GymPackets.Show(player.getId(), "", "", 0f));
        }
        body.sits = sat;
        if (++body.soaking >= SECONDS) {
            body.soaking = 0;
            boolean fresh = !body.soaked(now);
            body.soakedUntil = now + LASTS;
            body.eased(0.12f);
            body.dirty = true;
            if (fresh) {
                player.displayClientMessage(Component.translatable("message.noirm.gym.soaked"), true);
            }
        }
        if (sat > 5 && sat % 8 == 0) {
            crew(player);
        }
    }

    /** They come in and say something. */
    private static void crew(ServerPlayer player) {
        var near = player.level().getEntitiesOfClass(SparringNinja.class, new AABB(player.blockPosition()).inflate(10, 4, 10), n -> n.isAlive() && Crew.sameSide(n, player) && n.getTarget() == null);
        if (near.isEmpty()) {
            return;
        }
        int i = player.getRandom().nextInt(near.size());
        for (int k = 0; k < near.size(); k++) {
            SparringNinja n = near.get(k);
            if (n.isInWater()) {
                n.getNavigation().stop();
                n.setYRot(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-(player.getX() - n.getX()), player.getZ() - n.getZ()))));
                GymPackets.showNear(n, new GymPackets.Show(n.getId(), "soak", "", 0f, n.getYRot(), 0.0125f));
            }
            if (k == i) {
                player.sendSystemMessage(Component.translatable("villager.noirm.says", n.getDisplayName(), Component.translatable("villager.noirm.spring." + player.getRandom().nextInt(10))));
            }
        }
    }
}
