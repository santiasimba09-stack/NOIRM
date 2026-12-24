package com.noirm.rinnegan;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** The flat ring that runs over the ground, for whoever isn't a pair of ringed eyes and strikes it all the same. */
public final class RinneShocks {
    private RinneShocks() {}

    public static void ring(ServerLevel level, Vec3 at, float wide, int color) {
        Rinnegan.ripple(level, at, 0.4f, wide, 12 + Math.round(wide), 0.9f, 0.7f, color, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
    }
}
