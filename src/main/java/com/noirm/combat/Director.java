package com.noirm.combat;

import com.noirm.impact.Impact;
import com.noirm.network.DuelPackets.Fx;
import com.noirm.network.DuelPackets.Sync;
import com.noirm.network.NoirmNetwork;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The anime director, server side (Y2): says what a fight's big moments look and sound like. Sounds and dust are sent
 * as ever; the drawn effects (glints, afterimages, slide marks, the clash's ring) go out as {@link Fx} and each player's
 * own director setting ({@code /noirm feel director}) decides how much of them they see.
 */
public final class Director {
    /** How far the drawn effects are seen. */
    static final double RADIUS = 48;

    private Director() {}

    private static void fx(LivingEntity entity, Fx.Kind kind, Vec3 from, Vec3 to, int colour, String object) {
        if (entity.level() instanceof ServerLevel level) {
            NoirmNetwork.sendNear(level, from, RADIUS, new Fx(kind, entity.getId(), from, to, colour, object));
        }
    }

    private static void sound(LivingEntity at, SoundEvent sound, float volume, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    private static Vec3 chest(LivingEntity entity) {
        return entity.position().add(0, entity.getBbHeight() * 0.6, 0);
    }

    /** Coloured ghosts of {@code entity} trailing its move (a mirror strike's red ones). */
    public static void afterimages(LivingEntity entity, int colour) {
        fx(entity, Fx.Kind.AFTERIMAGES, entity.position(), entity.position(), colour, "");
    }

    /** A picture of {@code entity} left standing at {@code at} while it slips away (Red trail, Already gone). */
    public static void decoy(LivingEntity entity, Vec3 at, int colour) {
        fx(entity, Fx.Kind.AFTERIMAGES, at, at, colour, "");
    }

    /** K18: a flare on the striking hand just before a break or a finisher lands, and afterimages behind it (K15). */
    static void glint(LivingEntity entity, boolean finisher) {
        int colour = DuelStyle.of(entity).colour();
        Vec3 facing = Vec3.directionFromRotation(0, entity.getYHeadRot());
        Vec3 hand = entity.position().add(facing.scale(0.55)).add(-facing.z * 0.3, entity.getBbHeight() * 0.72, facing.x * 0.3);
        fx(entity, Fx.Kind.GLINT, hand, hand, colour, finisher ? "finisher" : "break");
        fx(entity, Fx.Kind.AFTERIMAGES, entity.position(), entity.position(), colour, "");
    }

    static void slide(LivingEntity entity) {
        fx(entity, Fx.Kind.SLIDE, entity.position(), entity.position(), 0, "");
        if (entity.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.CLOUD, entity.getX(), entity.getY() + 0.1, entity.getZ(), 5, 0.25, 0.03, 0.25, 0.03);
        }
    }

    /** Gone, leaving the style's own thing in the way of the blow (E7). */
    static void vanish(LivingEntity entity, Vec3 from, Vec3 to) {
        DuelStyle style = DuelStyle.of(entity);
        fx(entity, Fx.Kind.VANISH, from, to, style.colour(), style.vanish());
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 mid = from.add(0, entity.getBbHeight() * 0.5, 0);
        SoundEvent sound = NoirmSounds.FLICKER.get();
        switch (style.vanish()) {
            case "leaves" -> {
                for (int i = 0; i < 18; i++) {
                    double a = i * Math.PI * 2 / 9;
                    Vfx.one(level, Vfx.shard(i % 2 == 0 ? 0x4FA040 : 0x2F7030, 0.17f, 24), mid.add(Math.cos(a) * 0.4, (i % 6) * 0.25 - 0.6, Math.sin(a) * 0.4),
                            new Vec3(-Math.sin(a) * 0.14, 0.05, Math.cos(a) * 0.14));
                }
                sound = NoirmSounds.WIND_GUST.get();
            }
            case "water" -> {
                // you were only water: the shape holds a moment, then falls in a splash
                level.sendParticles(ParticleTypes.SPLASH, mid.x, mid.y, mid.z, 60, 0.25, 0.6, 0.25, 0.1);
                level.sendParticles(ParticleTypes.FALLING_WATER, mid.x, mid.y + 0.3, mid.z, 24, 0.25, 0.5, 0.25, 0);
                Vfx.burst(level, Vfx.ring(style.colour(), 1.8f, 12), from.add(0, 0.06, 0), 1, 0, 0);
                sound = NoirmSounds.WATER_SPLASH.get();
            }
            case "fangs" -> {
                // a torn red shadow: three claw marks hang where he stood
                for (int i = -1; i <= 1; i++) {
                    Vfx.line(level, mid.add(i * 0.22 - 0.3, 0.7, 0), mid.add(i * 0.22 + 0.3, -0.7, 0), Vfx.HIT, 0.12f);
                }
                Vfx.burst(level, Vfx.smoke(0x5A0A10, 0.4f, 12), mid, 4, 0.3, 0.03);
                sound = NoirmSounds.SWING_HEAVY.get();
            }
            case "dust" -> {
                // the ground kicks up in a coil, like a dragon turning over
                for (int i = 0; i < 20; i++) {
                    double a = i * 0.7;
                    Vfx.one(level, Vfx.smoke(style.colour(), 0.4f, 18), from.add(Math.cos(a) * 0.5, i * 0.1, Math.sin(a) * 0.5),
                            new Vec3(-Math.sin(a) * 0.08, 0.05, Math.cos(a) * 0.08));
                }
                sound = NoirmSounds.WIND_GUST.get();
            }
            case "clone" -> {
                // the Water Clone: it walks on a second in your place (each client draws it), then it is only water
                Vfx.burst(level, Vfx.smoke(0xC8D0DC, 0.6f, 16), from.add(0, 0.2, 0), 5, 0.4, 0.02);
                sound = NoirmSounds.WATER_SPLASH.get();
            }
            case "mist" -> Vfx.burst(level, Vfx.smoke(0xC8D0DC, 0.9f, 28), mid, 14, 0.4, 0.02);
            default -> {
                level.sendParticles(ParticleTypes.POOF, mid.x, mid.y, mid.z, 16, 0.3, 0.5, 0.3, 0.02);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LOG.defaultBlockState()),
                        mid.x, mid.y, mid.z, 12, 0.25, 0.4, 0.25, 0.08);
                sound = NoirmSounds.WOOD_BURST.get();
            }
        }
        level.playSound(null, from.x, from.y, from.z, sound, SoundSource.PLAYERS, 0.8f, 1.1f);
        level.playSound(null, to.x, to.y, to.z, NoirmSounds.FLICKER.get(), SoundSource.PLAYERS, 0.8f, 1.25f);
    }

    /** A step nobody sees (Needle Step, an ambush out of the mist): a blur from one place to the other. */
    static void step(LivingEntity entity, Vec3 from, Vec3 to) {
        fx(entity, Fx.Kind.CHASE, from, to, DuelStyle.of(entity).colour(), "");
        if (entity.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.smoke(0xC8D0DC, 0.5f, 14), from.add(0, 0.8, 0), 4, 0.3, 0.02);
            level.playSound(null, to.x, to.y, to.z, NoirmSounds.FLICKER.get(), SoundSource.PLAYERS, 0.5f, 1.5f);
        }
    }

    static void chase(LivingEntity entity, Vec3 from, Vec3 to) {
        fx(entity, Fx.Kind.CHASE, from, to, DuelStyle.of(entity).colour(), "");
        if (entity.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.CLOUD, from.x, from.y + 0.1, from.z, 8, 0.3, 0.05, 0.3, 0.05);
            level.playSound(null, from.x, from.y, from.z, NoirmSounds.FLICKER.get(), SoundSource.PLAYERS, 1f, 0.85f);
        }
    }

    /** C6: a burst of chakra at the feet and a blur forward. */
    static void extension(LivingEntity entity) {
        fx(entity, Fx.Kind.EXTENSION, entity.position(), entity.position(), 0x58B0FF, "");
        if (entity.level() instanceof ServerLevel level) {
            Vec3 feet = entity.position().add(0, 0.08, 0);
            Vfx.burst(level, Vfx.ring(0x58B0FF, 1.6f, 9), feet, 1, 0, 0);
            Vfx.radial(level, Vfx.spark(0x9AD4FF, 0.16f, 9), feet.add(0, 0.2, 0), 12, 0.3);
        }
        sound(entity, NoirmSounds.CHAKRA_RELEASE.get(), 0.6f, 1.5f);
    }

    /** Two strikes met: sparks, a ring of air, the frame, and a ringing only a clash makes. */
    static void clash(LivingEntity a, LivingEntity b, boolean steel) {
        Vec3 mid = chest(a).add(chest(b)).scale(0.5);
        fx(a, Fx.Kind.CLASH, mid, chest(b), DuelStyle.of(b).colour(), "");
        if (a.level() instanceof ServerLevel level) {
            Vfx.radial(level, Vfx.spark(0xFFF0C0, 0.2f, 12), mid, 18, 0.55);
            Vfx.radial(level, Vfx.spark(DuelStyle.of(a).colour(), 0.2f, 14), mid, 10, 0.4);
            Vfx.radial(level, Vfx.spark(DuelStyle.of(b).colour(), 0.2f, 14), mid, 10, 0.4);
            Vfx.quake(level, mid, 0.5f, 16);
        }
        Impact.frameAt(a, b, mid);
        sound(a, NoirmSounds.BIG_IMPACT.get(), 0.9f, 1.35f);
        sound(b, steel ? NoirmSounds.BLADE_CLASH.get() : NoirmSounds.HIT_HEAVY.get(), 1.2f, 0.8f);
        sound(b, net.minecraft.sounds.SoundEvents.BELL_RESONATE, 0.5f, 1.9f);
    }

    /** E10: what they struck was where you had been. */
    static void decoy(LivingEntity entity) {
        fx(entity, Fx.Kind.DECOY, entity.position(), entity.position(), DuelStyle.of(entity).colour(), "");
    }

    /** A posture broke (T10): a crack, a ring in the ears, and the frame. */
    static void broken(LivingEntity attacker, LivingEntity target) {
        sound(target, NoirmSounds.EARTH_CRACK.get(), 0.9f, 1.7f);
        sound(target, net.minecraft.sounds.SoundEvents.BELL_RESONATE, 0.35f, 2f);
        Impact.frameAt(attacker, target, chest(target));
    }

    /** A perfect parry's ring (E16). */
    static void ring(LivingEntity entity) {
        sound(entity, net.minecraft.sounds.SoundEvents.BELL_RESONATE, 0.45f, 2f);
        if (entity.level() instanceof ServerLevel level) {
            Vec3 front = chest(entity).add(Vec3.directionFromRotation(0, entity.getYHeadRot()).scale(0.6));
            Vfx.radial(level, Vfx.spark(0xFFE8A0, 0.24f, 12), front, 16, 0.45);
        }
    }

    /** A strike pressed on the beat lands sharper. */
    static void onBeat(LivingEntity attacker, LivingEntity target) {
        sound(target, NoirmSounds.JUST_FRAME.get(), 0.3f, 1.9f);
    }

    /** Full heat: the ultimate is ready. */
    static void ready(LivingEntity entity) {
        sound(entity, NoirmSounds.CHAKRA_CHARGE.get(), 0.7f, 1.4f);
        if (entity.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.ring(DuelStyle.of(entity).colour(), 2.4f, 14), entity.position().add(0, 0.08, 0), 1, 0, 0);
        }
        prompt(entity, "message.noirm.duel.ultimate_ready");
    }

    static void prompt(LivingEntity entity, String key, Object... args) {
        if (entity instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable(key, args).withStyle(ChatFormatting.GOLD), true);
        }
    }

    /** The HUD's share, when something changed. */
    static void sync(ServerPlayer player, CombatState state, long now) {
        Duel duel = state.duel;
        boolean ultimate = StyleHeat.ready(duel) && Scenes.hasUltimate(player);
        boolean finish = duel.broken != null && now <= duel.finisherUntil;
        int hash = java.util.Objects.hash(duel.pips, Math.round(duel.heat * 10), ultimate, duel.initiative, finish, duel.beat, Math.round(duel.beatFrom),
                state.combatMode);
        if (hash == duel.syncHash) {
            return;
        }
        duel.syncHash = hash;
        NoirmNetwork.sendToPlayer(player, new Sync(duel.pips, duel.heat, ultimate, duel.initiative,
                finish ? (int) (duel.finisherUntil - now) : 0, duel.beat, duel.beatFrom));
    }
}
