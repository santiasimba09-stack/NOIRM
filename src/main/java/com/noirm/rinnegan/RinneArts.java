package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatEffects;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.EyeSide;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the two keys do on each path. A key can be tapped or held; the longer it is held the more comes of it, and letting go lets
 * it loose.
 */
public final class RinneArts {
    /** Ticks a key is down before it counts as held, and until the great push and the little moon are whole. */
    public static final int TAP = 8, GREAT = 100, MOON = 46;
    /** Chakra: a tap, and a second of holding the seed of the little moon. */
    private static final float TAP_COST = 12f, HOLD_COST = 9f;
    /** The great ones cost nothing but chakra, and a lot of it: these shares of all you can hold (a push grown to a whole village the second one). */
    public static final float GREAT_SHARE = 0.5f, VILLAGE_SHARE = 0.85f, MOON_SHARE = 0.55f;
    /** Ticks between two of the same: five seconds, and a new moon a little longer. */
    private static final int PUSH_REST = 100, PULL_REST = 60, MOON_REST = 300;
    public static final double PULL_RANGE = 26;

    private static final class Held {
        final RinnePath path;
        final int which;
        int ticks;

        Held(RinnePath path, int which) {
            this.path = path;
            this.which = which;
        }
    }

    private static final Map<UUID, Held> HELD = new HashMap<>();

    private RinneArts() {}

    // ---------------------------------------------------------------- the keys

    public static void press(ServerPlayer player, ShinobiData data, int which, boolean down) {
        RinneData rinne = data.eyes().rinne();
        if (!down) {
            if (which > 1) {
                own(player, data, which, false);
            } else {
                release(player, data, which);
            }
            return;
        }
        if (!rinne.has() || data.eyes().isBlind(EyeSide.LEFT) && data.eyes().isBlind(EyeSide.RIGHT) || HELD.containsKey(player.getUUID()) || CombatSystem.isStaggered(player)) {
            return;
        }
        if (!data.eyes().isRinneOpen()) { // reaching for a power opens the eyes
            Rinnegan.turn(player, data, rinne.path());
        }
        if (which > 1) {
            own(player, data, which, true);
            return;
        }
        RinnePath path = rinne.path();
        if (path != RinnePath.DEVA && path != RinnePath.PRETA) {
            Rinnegan.tell(player, "message.noirm.rinnegan.not_yet");
            return;
        }
        if (path == RinnePath.DEVA && which == 1) { // a moon that hangs there already comes down, however long the next one rests
            LittleMoon moon = LittleMoon.of(player);
            if (moon != null && moon.phase() == LittleMoon.Phase.WHOLE) {
                pose(player, "fall", 44);
                moon.bringDown(aim(player, 90));
                return;
            }
        }
        int rest = rinne.rest(path, which, player.level().getGameTime());
        if (rest > 0 && !player.getAbilities().instabuild) {
            Rinnegan.tell(player, "message.noirm.rinnegan.rests", Mth.ceil(rest / 20f));
            return;
        }
        if (path == RinnePath.PRETA) {
            if (!RinneHunger.press(player, data, which)) {
                return;
            }
        } else if (!data.tryConsumeChakra(TAP_COST)) {
            Rinnegan.tell(player, "message.noirm.no_chakra");
            return;
        }
        HELD.put(player.getUUID(), new Held(path, which));
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.HOLD, path.ordinal() * 2 + which, ""));
    }

    /** What the eyes themselves can do, whatever path they are turned to: crouched, the same two keys. */
    private static void own(ServerPlayer player, ShinobiData data, int which, boolean down) {
        if (data.eyes().rinne().eyes() == RinneData.Eyes.ONE && which == 2) {
            RinneTrade.press(player, data, down);
        } else if (data.eyes().rinne().eyes() == RinneData.Eyes.ONE) {
            if (down) { // the ring of places is the client's; a bare press opens the last door again
                RinneDoors.ask(player, data, -1);
            }
        } else if (down) {
            Rinnegan.tell(player, data.eyes().rinne().eyes() == RinneData.Eyes.BORROWED ? "message.noirm.rinnegan.no_own" : "message.noirm.rinnegan.not_yet");
        }
    }

    /** Whatever is being held is dropped, unspent. */
    static void letGo(ServerPlayer player) {
        Held held = HELD.remove(player.getUUID());
        if (held != null) {
            if (held.path == RinnePath.PRETA) {
                RinneHunger.open(player, false);
            }
            player.removeEffect(MobEffects.LEVITATION);
            NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.LET, 0, ""));
            pose(player, "rest", 8);
        }
    }

    private static void release(ServerPlayer player, ShinobiData data, int which) {
        Held held = HELD.get(player.getUUID());
        if (held == null || held.which != which) {
            return;
        }
        letGo(player);
        RinneData rinne = data.eyes().rinne();
        long now = player.level().getGameTime();
        float power = Rinnegan.power(player), rests = Rinnegan.restScale(rinne);
        if (held.path == RinnePath.PRETA) {
            rinne.rest(held.path, which, now, Math.round(RinneHunger.release(player, data, which) * rests));
            rinne.use(held.path, 1);
        } else if (which == 0) {
            float great = Mth.clamp((held.ticks - TAP) / (float) (GREAT - TAP), 0f, 1f);
            push(player, great, power, Rinnegan.grown(rinne, held.path));
            rinne.rest(held.path, 0, now, Math.round(PUSH_REST * rests));
            rinne.use(held.path, great > 0.5f ? 4 : 1);
        } else if (held.ticks >= MOON && LittleMoon.hasSky(player.serverLevel(), aim(player, 70)) && data.tryConsumeChakra(data.getMaxChakra() * MOON_SHARE)) {
            pose(player, "moon", 64);
            LittleMoon.call(player, aim(player, 70), power);
            rinne.rest(held.path, 1, now, Math.round(MOON_REST * rests));
            rinne.use(held.path, 6);
        } else {
            if (held.ticks >= MOON) {
                Rinnegan.tell(player, !LittleMoon.hasSky(player.serverLevel(), aim(player, 70)) ? "message.noirm.rinnegan.no_sky" : "message.noirm.no_chakra");
            }
            pull(player, power);
            rinne.rest(held.path, 1, now, Math.round(PULL_REST * rests));
            rinne.use(held.path, 1);
        }
        Rinnegan.changed(player, data);
    }

    static void tick(ServerPlayer player, ShinobiData data) {
        Held held = HELD.get(player.getUUID());
        if (held == null) {
            return;
        }
        held.ticks++;
        if (CombatSystem.isStaggered(player) || !data.eyes().isRinneOpen()) {
            letGo(player);
            return;
        }
        if (held.path == RinnePath.PRETA) {
            if (!RinneHunger.hold(player, data, held.which, held.ticks)) {
                release(player, data, held.which);
            }
            return;
        }
        ServerLevel level = player.serverLevel();
        if (held.ticks == TAP + 1) {
            pose(player, held.which == 0 ? "hold" : "seed", held.which == 0 ? 200 : 160);
        }
        if (held.ticks > TAP && held.ticks % 5 == 0 && held.ticks <= GREAT && !data.tryConsumeChakra(held.which == 0 ? pushCost(data, 5) : HOLD_COST / 4f)) {
            release(player, data, held.which);
            return;
        }
        if (held.which == 0) {
            if (held.ticks > TAP) { // off the ground, slowly
                player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 6, 0, false, false, false));
                player.fallDistance = 0;
            }
            if (held.ticks == 18 || held.ticks == 50 || held.ticks == 78) { // the air draws in
                Rinnegan.ripple(level, player.position().add(0, 1.2, 0), 18f, 0.6f, 26, 0.55f, 1.8f, RinnePath.DEVA.color(), 0);
            }
            if (held.ticks == GREAT) {
                sound(level, player.position(), NoirmSounds.RINNE_TURN.get(), 1.2f, 0.5f);
            }
            if (held.ticks >= GREAT + 100) {
                release(player, data, 0);
            }
        } else if (held.ticks == MOON) {
            sound(level, player.position(), NoirmSounds.RINNE_TURN.get(), 1.2f, 0.62f);
            Rinnegan.ripple(level, player.getEyePosition(), 6f, 0.3f, 14, 0.7f, 0.9f, RinnePath.DEVA.color(), 0);
        }
    }

    // ---------------------------------------------------------------- the gods: push

    /** The chakra {@code ticks} of holding the push take: it is all paid while it gathers, so whoever runs dry lets go of what there is. */
    public static float pushCost(ShinobiData data, int ticks) {
        return data.getMaxChakra() * Mth.lerp(Rinnegan.grown(data.eyes().rinne(), RinnePath.DEVA), GREAT_SHARE, VILLAGE_SHARE) * ticks / (GREAT - TAP);
    }

    /** Everything goes away from {@code caster}: a shove when tapped ({@code great} 0), the ground itself when held (1). */
    public static void push(LivingEntity caster, float great, float power) {
        push(caster, great, power, 0f);
    }

    /** {@code grown} (0-1): how far practice has taken the great push, from sixty blocks of crater to a whole village. */
    public static void push(LivingEntity caster, float great, float power, float grown) {
        if (!(caster.level() instanceof ServerLevel level)) {
            return;
        }
        pose(caster, great > 0.15f ? "great" : "push", great > 0.15f ? 40 : 16);
        Vec3 feet = caster.position();
        double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(feet.x), Mth.floor(feet.z));
        // over a roof or in a cave the push starts where they stand
        Vec3 at = new Vec3(feet.x, feet.y - ground > 0 && feet.y - ground < 9 ? ground : feet.y, feet.z);
        GroundWave.push(level, caster, at, great, power, grown);
        Vec3 heart = caster.position().add(0, 1.1, 0);
        float reach = GroundWave.reach(great, power, grown);
        int color = RinnePath.DEVA.color();
        if (great > 0.15f) {
            Rinnegan.ripple(level, heart, 0.5f, reach * 1.6f, 30 + Math.round(16 * great), 1.5f, 2.2f + 2.2f * great, color, 0);
            Rinnegan.ripple(level, at, 1f, reach * 1.2f, 40 + Math.round(16 * great), 1.1f, 1.6f + great, color, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
            Rinnegan.ripple(level, heart, 0.2f, reach * 2.6f, 70, 0.7f, 6f, 0xE8E0FF, 0);
            sound(level, at, NoirmSounds.RINNE_GREAT_PUSH.get(), 4f + 4f * great, 1f);
            Vfx.quake(level, at, 0.6f + 1.2f * great, reach * 2);
        } else {
            Rinnegan.ripple(level, heart, 0.4f, reach * 1.25f, 13, 1.1f, 1.3f, color, 0);
            Rinnegan.ripple(level, at, 0.5f, reach, 16, 0.8f, 0.8f, color, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
            sound(level, at, NoirmSounds.RINNE_PUSH.get(), 1.8f, 0.95f + level.random.nextFloat() * 0.1f);
            Vfx.quake(level, at, 0.35f, 14);
        }
    }

    /** The rings have opened in the middle of a fight: off the ground, the arms fly apart, and nobody stands near any more. */
    static void wake(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double free = level.clip(new ClipContext(player.position().add(0, player.getBbHeight(), 0), player.position().add(0, player.getBbHeight() + 2.9, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation().y - player.getY() - player.getBbHeight() - 0.3;
        Vec3 ground = player.position(), heart = ground.add(0, Math.max(0, free) + 1.1, 0);
        if (free > 0.3) {
            player.teleportTo(ground.x, ground.y + Math.min(2.6, free), ground.z);
        }
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, false, false, false));
        player.fallDistance = 0;
        pose(player, "great", 40);
        GroundWave.wake(level, player, ground);
        int color = RinnePath.DEVA.color();
        Rinnegan.ripple(level, heart, 0.5f, 44f, 26, 1.5f, 3f, color, 0);
        Rinnegan.ripple(level, ground, 1f, 34f, 30, 1.1f, 1.8f, color, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        sound(level, ground, NoirmSounds.RINNE_GREAT_PUSH.get(), 5f, 1.1f);
        Vfx.quake(level, ground, 1f, 60);
    }

    // ---------------------------------------------------------------- the gods: pull

    /** Whoever {@code caster} looks at comes to their hand. Returns them, or null. */
    public static LivingEntity pull(LivingEntity caster, float power) {
        if (!(caster.level() instanceof ServerLevel level)) {
            return null;
        }
        pose(caster, "pull", 18);
        Vec3 eye = caster.getEyePosition(), look = caster.getLookAngle();
        LivingEntity victim = looked(caster, PULL_RANGE * Math.min(1.3, power));
        Vec3 end = victim == null ? eye.add(look.scale(12)) : victim.getBoundingBox().getCenter();
        Rinnegan.ripple(level, end, 3.5f, 0.3f, 9, 1f, 0.9f, RinnePath.DEVA.color(), 0);
        Rinnegan.ripple(level, eye.add(look.scale(0.8)), 2.2f, 0.2f, 12, 0.8f, 0.6f, RinnePath.DEVA.color(), 0);
        sound(level, caster.position(), NoirmSounds.RINNE_PULL.get(), 1.6f, 0.95f + level.random.nextFloat() * 0.1f);
        Vfx.line(level, end, eye.add(look.scale(0.9)).add(0, -0.4, 0), new Vfx.Palette(0xFFFFFF, RinnePath.DEVA.color(), 0x2A2140), 0.10f);
        for (Entity loose : level.getEntities(caster, new AABB(eye, eye.add(look.scale(14))).inflate(2.5), e -> e instanceof net.minecraft.world.entity.item.ItemEntity)) {
            loose.setDeltaMovement(caster.position().subtract(loose.position()).scale(0.16).add(0, 0.14, 0));
        }
        if (victim == null) {
            return null;
        }
        Vec3 hand = caster.position().add(caster.getLookAngle().multiply(1, 0, 1).normalize().scale(1.5));
        Vec3 way = hand.subtract(victim.position());
        double far = way.length();
        float heavy = Mth.clamp(1.6f / Math.max(0.6f, victim.getBbWidth() * victim.getBbHeight() * 0.55f), 0.12f, 1f);
        // what it takes to cross that far against the drag of the air
        victim.setDeltaMovement(way.scale(0.2 * heavy).add(0, 0.10 + 0.022 * far * heavy, 0));
        victim.hurtMarked = true;
        victim.hasImpulse = true;
        CombatSystem.stun(victim, 16);
        if (heavy < 0.35f) { // a mountain doesn't come: you do
            caster.setDeltaMovement(way.scale(-0.16).add(0, 0.25, 0));
            caster.hurtMarked = true;
        }
        return victim;
    }

    // ---------------------------------------------------------------- what they share

    /** The one {@code caster} looks at. */
    public static LivingEntity looked(LivingEntity caster, double range) {
        Vec3 eye = caster.getEyePosition(), end = aim(caster, range);
        Vec3 look = caster.getLookAngle();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(caster.level(), caster, eye, eye.add(look.scale(eye.distanceTo(end) + 0.5)),
                caster.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5), e -> e instanceof LivingEntity && JutsuEffects.isTarget(caster, e), 0.6f);
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    /** The block {@code caster} looks at, or the point that far away. */
    public static Vec3 aim(LivingEntity caster, double range) {
        Vec3 eye = caster.getEyePosition(), end = eye.add(caster.getLookAngle().scale(range));
        HitResult hit = caster.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
    }

    static List<LivingEntity> foes(ServerLevel level, LivingEntity caster, Vec3 at, double far) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(far), e -> e != caster && e.isAlive() && e.distanceToSqr(at) < far * far
                && (caster == null || JutsuEffects.isTarget(caster, e)));
    }

    /** The body moves with it (tools/animgen, "the Rinnegan"). */
    static void pose(LivingEntity body, String what, int ticks) {
        CombatEffects.play(body, new ResourceLocation(Noirm.MOD_ID, "rinne_" + what), ticks);
    }

    static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** What a body owes for having been lifted out of its own time: nothing (used when somebody leaves). */
    public static void forget(ServerPlayer player) {
        HELD.remove(player.getUUID());
        RinneTrade.forget(player);
    }

    static boolean holding(ServerPlayer player) {
        return HELD.containsKey(player.getUUID()) && ShinobiCapability.get(player).isPresent();
    }
}
