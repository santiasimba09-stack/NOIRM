package com.noirm.jutsu;

import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Jutsu that linger: a mist or swamp that hurts whoever stands in it (<b>cloud</b>), strikes
 * falling over an area (<b>rain</b>), or an aura following someone (a bind's prison, an armor).
 * Ticked on the server; each one ends on its own.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class JutsuAreas {
    /** What happens every {@code interval} ticks inside an area. */
    /** BLAZE: burning oil on the ground (Flame Bomb): it burns and sets alight whoever stands in it. */
    /** SHACKLE: lightning arcs binding whoever it follows (Thunder Snare). */
    public enum Mode { CLOUD, RAIN, AURA, BLAZE, SHACKLE }

    /**
     * @param follow  if set, the area moves with this entity (auras)
     * @param stun    ticks of stun per hit (rain strikes)
     */
    public record Area(ServerLevel level, Vec3 center, Entity follow, Entity owner, Mode mode, float radius, long until,
                       int interval, float damage, String effect, int effectTicks, int stun, ParticleOptions particle) {
        Vec3 where() {
            return follow != null ? follow.position() : center;
        }
    }

    private static final List<Area> AREAS = new ArrayList<>();

    private JutsuAreas() {}

    public static void add(Area area) {
        AREAS.add(area);
    }

    public static int count() {
        return AREAS.size();
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || AREAS.isEmpty()) {
            return;
        }
        Iterator<Area> it = AREAS.iterator();
        while (it.hasNext()) {
            Area area = it.next();
            long now = area.level().getGameTime();
            if (now > area.until() || (area.follow() != null && !area.follow().isAlive())) {
                it.remove();
                continue;
            }
            tick(area, now);
        }
    }

    private static void tick(Area area, long now) {
        ServerLevel level = area.level();
        Vec3 at = area.where();
        float r = area.radius();
        switch (area.mode()) {
            case AURA, CLOUD, RAIN -> { } // drawn once, by whoever made them
            case SHACKLE -> {
                if (now % 3 == 0 && area.follow() != null) {
                    com.noirm.vfx.LightningVfx.shackle(level, area.follow(), (int) now);
                }
            }
            case BLAZE -> {
                if (now % 2 == 0) {
                    com.noirm.vfx.FireVfx.burningGround(level, at, r);
                }
                if (now % 30 == 0) { // the burning oil crackles
                    level.playSound(null, at.x, at.y, at.z, com.noirm.sound.NoirmSounds.FIRE_CRACKLE.get(), SoundSource.PLAYERS, 0.7f, 0.9f + level.random.nextFloat() * 0.2f);
                }
            }
        }
        if (area.interval() <= 0 || now % area.interval() != 0) {
            return;
        }
        if (area.mode() == Mode.RAIN) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double dist = Math.sqrt(level.random.nextDouble()) * r;
            Vec3 strike = at.add(Math.cos(angle) * dist, 0, Math.sin(angle) * dist);
            Arts.show(InkKind.BOLT, InkLook.STORM, at.add(Math.cos(angle) * dist * 0.5, ElementalBehaviors.CLOUD_HANGS, Math.sin(angle) * dist * 0.5)).to(strike).size(0.34).wide(1.5).power(1).life(9).send(level);
            Arts.show(InkKind.FORKS, InkLook.STORM, strike).size(2.6).wide(6).life(10).send(level);
            Arts.show(InkKind.FLASH, InkLook.STORM, strike.add(0, 0.4, 0)).size(1.5).life(6).send(level);
            com.noirm.vfx.Vfx.quake(level, strike, 0.35f, 14);
            level.playSound(null, strike.x, strike.y, strike.z, com.noirm.sound.NoirmSounds.LIGHTNING_SNAP.get(), SoundSource.PLAYERS, 0.5f, 1.26f);
            hitAround(area, strike, 1.6);
        } else if (area.damage() > 0 || !area.effect().isEmpty()) {
            hitAround(area, at, r);
        }
    }

    private static void hitAround(Area area, Vec3 at, double radius) {
        AABB box = new AABB(at, at).inflate(radius, 2, radius);
        for (LivingEntity victim : area.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && e != area.owner() && e != area.follow() && !(area.owner() != null && JutsuEffects.isFriendly(area.owner(), e))
                        && e.position().distanceTo(at) <= radius + 0.5)) {
            if (area.damage() > 0) {
                JutsuEffects.hit(area.owner() != null ? area.owner() : victim, victim, area.damage(), 0, 0, 0, Vec3.ZERO);
            }
            JutsuEffects.applyEffects(victim, area.effect(), area.effectTicks());
            if (area.stun() > 0) {
                CombatSystem.stun(victim, area.stun());
            }
            if (area.mode() == Mode.BLAZE) {
                victim.setSecondsOnFire(3);
            }
        }
    }
}
