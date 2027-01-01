package com.noirm.master;

import com.noirm.entity.MasterNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.world.Destruction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Tsunade's fist (docs/WAVE_MASTERS_PEOPLE.md): all the chakra of a blow let go at the very moment it lands. With empty hands every heavy blow that lands clean takes
 * {@link #COST} chakra with it, hits harder, throws further and cracks the ground. Without the chakra it is only a punch.
 */
public final class ChakraStrength {
    public static final String PERK = "chakra_strength";
    public static final float COST = 14f, DAMAGE = 1.4f, THROW = 1.9f;
    /** Not more often than this. */
    public static final int REST = 30;
    private static final java.util.Map<LivingEntity, Long> LAST = com.noirm.data.BodyMaps.weak();

    private ChakraStrength() {}

    /** Does this blow carry it? Takes the chakra when it does. */
    public static boolean loads(LivingEntity who, boolean heavy, boolean guarded) {
        if (!heavy || guarded || !who.getMainHandItem().isEmpty()) {
            return false;
        }
        long now = who.level().getGameTime();
        Long last = LAST.get(who);
        if (last != null && now - last < REST && now >= last) {
            return false;
        }
        if (who instanceof Player p) {
            ShinobiData data = ShinobiCapability.get(p).orElse(null);
            if (!MasterPerks.has(data, PERK) || !data.tryConsumeChakra(COST)) {
                return false;
            }
        } else if (!(who instanceof MasterNinja m) || m.definition() == null || m.definition().lessons().stream().noneMatch(l -> PERK.equals(l.perk()))) {
            return false;
        }
        LAST.put(who, now);
        return true;
    }

    /** What it looks like where it lands. */
    public static void landed(LivingEntity who, LivingEntity target) {
        if (!(who.level() instanceof ServerLevel level)) {
            return;
        }
        level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.7f, 1.5f);
        level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.6), target.getZ(), 18, 0.3, 0.3, 0.3, 0.6);
        if (target.onGround() && Destruction.enabled(level)) {
            Destruction.crater(level, target.position(), 1.6f, 1.2f);
        }
    }
}
