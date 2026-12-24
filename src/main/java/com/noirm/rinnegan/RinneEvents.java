package com.noirm.rinnegan;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.Event;

/** Moments of the Rinnegan the rest of the world may want to hear of. */
public final class RinneEvents {
    private RinneEvents() {}

    /** Everything goes away from {@code caster} ({@code great}: 0 a shove, 1 a whole village). */
    public static final class Pushed extends Event {
        private final LivingEntity caster;
        private final Vec3 at;
        private final float great;

        public Pushed(LivingEntity caster, Vec3 at, float great) {
            this.caster = caster;
            this.at = at;
            this.great = great;
        }

        public LivingEntity caster() {
            return caster;
        }

        public Vec3 at() {
            return at;
        }

        public float great() {
            return great;
        }
    }
}
