package com.noirm.client.science;

import com.noirm.entity.SparringNinja;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;

/** Somebody remembered is not quite there: ink runs off their shoulders and mist lies round their feet. */
public final class DreamInk {
    private DreamInk() {}

    /** Called as they are drawn; does something once a tick at most. */
    public static void trails(SparringNinja ninja) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || ninja.dreamInk == ninja.tickCount || ninja.level() != mc.level) {
            return;
        }
        ninja.dreamInk = ninja.tickCount;
        RandomSource r = ninja.getRandom();
        if (r.nextInt(3) == 0) {
            mc.level.addParticle(ParticleTypes.SMOKE, ninja.getX() + (r.nextFloat() - 0.5f) * 0.7f, ninja.getY() + 0.6f + r.nextFloat() * 1.1f, ninja.getZ() + (r.nextFloat() - 0.5f) * 0.7f, 0, 0.01, 0);
        }
        if (r.nextInt(5) == 0) {
            mc.level.addParticle(ParticleTypes.CLOUD, ninja.getX() + (r.nextFloat() - 0.5f) * 1.2f, ninja.getY() + 0.05f, ninja.getZ() + (r.nextFloat() - 0.5f) * 1.2f, 0, 0.004, 0);
        }
    }
}
