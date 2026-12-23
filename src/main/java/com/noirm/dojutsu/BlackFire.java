package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.data.BodyMaps;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.network.NoirmNetwork;
import com.noirm.vfx.Vfx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Amaterasu's black flames, wherever they burn: on a body ({@link #ignite}) and on the ground ({@link BlackFlameBlock}).
 * Water never puts them out. The eye that lit them can, and Kagutsuchi and a sealing can ({@link #putOut}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BlackFire {
    /** Black flames burn on a body at least this long once lit. */
    public static final int MIN_TICKS = 60;
    /** How far (blocks) an eye reaches when it puts its flames out. */
    public static final int PUT_OUT_RANGE = 24;
    /** A cast's flames on the ground: about this many life steps of 1.3 seconds, and how far they may creep. */
    public static final int GROUND_LIFE = 6, CREEP_LIFE = 7, CREEP_REACH = 5;
    /** Damage per second of flames whose fire has lost its owner (a restarted server). */
    private static final float STRAY_DPS = 3f;

    public static final Vfx.Palette PALETTE = new Vfx.Palette(0x40204A, 0x14001C, 0x000000, 0x5A0A6A);

    private record Burn(Entity owner, float dps, long until) {}

    private static final Map<LivingEntity, Burn> BURNING = BodyMaps.weak();

    private BlackFire() {}

    /** Do they spread over blocks here? (config {@code eyes.amaterasuSpreads}) */
    public static boolean spreads(ServerLevel level) {
        return switch (NoirmConfig.AMATERASU_SPREADS.get()) {
            case "always" -> true;
            case "never" -> false;
            default -> !level.getServer().isDedicatedServer();
        };
    }

    // ---------------------------------------------------------------- on a body

    /** Sets {@code target} ablaze (water doesn't put it out). */
    public static void ignite(LivingEntity target, Entity owner, float dps, int ticks) {
        long until = target.level().getGameTime() + Math.max(MIN_TICKS, ticks);
        Burn old = BURNING.get(target);
        if (old == null || old.until() < until || old.dps() < dps) {
            Burn burn = new Burn(owner, Math.max(dps, old == null ? 0 : old.dps()), Math.max(until, old == null ? 0 : old.until()));
            BURNING.put(target, burn);
            NoirmNetwork.sendToTrackingAndSelf(target, new EyeArtPackets.Flames(target.getId(), (int) (burn.until() - target.level().getGameTime())));
        }
    }

    public static boolean isBurning(LivingEntity entity) {
        Burn burn = BURNING.get(entity);
        return burn != null && burn.until() > entity.level().getGameTime();
    }

    /** Puts out what burns on {@code entity}. */
    public static void douse(LivingEntity entity) {
        if (BURNING.remove(entity) != null && entity.level() instanceof ServerLevel) {
            NoirmNetwork.sendToTrackingAndSelf(entity, new EyeArtPackets.Flames(entity.getId(), 0));
        }
    }

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || BURNING.isEmpty()) {
            return;
        }
        Burn burn = BURNING.get(entity);
        if (burn == null) {
            return;
        }
        long now = entity.level().getGameTime();
        if (now > burn.until() || !entity.isAlive()) {
            douse(entity);
            return;
        }
        if (entity.level() instanceof ServerLevel level) {
            if (entity.tickCount % 3 == 0) {
                Vfx.burst(level, Vfx.smoke(0x030005, 0.55f, 18), entity.position().add(0, entity.getBbHeight() * 0.6, 0), 2, entity.getBbWidth() * 0.4, 0.04);
            }
            if ((now - burn.until()) % 20 == 0) {
                Entity owner = burn.owner();
                DamageSource source = owner != null ? level.damageSources().indirectMagic(owner, owner) : level.damageSources().magic();
                entity.invulnerableTime = 0;
                entity.hurt(source, burn.dps());
                if (entity.tickCount % 40 == 0) {
                    level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.FIRE_AMBIENT, SoundSource.HOSTILE, 1f, 0.5f);
                }
            }
        }
    }

    // ---------------------------------------------------------------- on the ground

    /** Lights the ground round {@code at}. Returns how many blocks caught. */
    public static int light(ServerLevel level, Vec3 at, float radius, LivingEntity owner) {
        boolean creeps = spreads(level);
        BlockState flame = BlackFlameBlock.lit(creeps ? CREEP_LIFE : GROUND_LIFE, creeps ? CREEP_REACH : 0);
        int r = (int) Math.ceil(radius), lit = 0;
        BlockPos middle = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-r, -1, -r), middle.offset(r, 2, r))) {
            double dx = pos.getX() + 0.5 - at.x, dz = pos.getZ() + 0.5 - at.z;
            if (dx * dx + dz * dz <= radius * radius + 0.3 && put(level, pos.immutable(), flame, owner == null ? null : owner.getUUID())) {
                lit++;
            }
        }
        return lit;
    }

    private static boolean put(ServerLevel level, BlockPos pos, BlockState flame, UUID owner) {
        BlockState there = level.getBlockState(pos);
        if (!(there.isAir() || there.canBeReplaced() && there.getFluidState().isEmpty()) || there.is(flame.getBlock())) {
            return false;
        }
        BlockState clinging = BlackFlameBlock.clinging(level, pos, flame);
        if (clinging == null) {
            return false;
        }
        level.setBlock(pos, clinging, Block.UPDATE_ALL);
        if (owner != null) {
            BlackFlameBlock.LIT_BY.put(pos, owner);
        }
        return true;
    }

    /** One flame looks for more: it eats what burns beside it, and creeps on with one step less to go. */
    static void creep(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
        UUID owner = BlackFlameBlock.LIT_BY.get(pos);
        BlockState next = state.setValue(BlackFlameBlock.REACH, state.getValue(BlackFlameBlock.REACH) - 1).setValue(BlackFlameBlock.LIFE, CREEP_LIFE);
        for (Direction side : Direction.values()) {
            BlockPos at = pos.relative(side);
            BlockState beside = level.getBlockState(at);
            if (BlackFlameBlock.burns(beside) && beside.getDestroySpeed(level, at) >= 0 && level.getBlockEntity(at) == null && random.nextInt(4) == 0) {
                level.removeBlock(at, false);
                put(level, at, next, owner);
                return;
            }
        }
        // over bare ground it hardly moves; toward anything that burns it does
        BlockPos to = pos.offset(random.nextInt(3) - 1, random.nextInt(3) - 1, random.nextInt(3) - 1);
        boolean food = false;
        for (Direction side : Direction.values()) {
            food |= BlackFlameBlock.burns(level.getBlockState(to.relative(side)));
        }
        if (food || random.nextInt(6) == 0) {
            put(level, to, next, owner);
        }
    }

    static void touch(ServerLevel level, BlockPos pos, LivingEntity entity) {
        UUID by = BlackFlameBlock.LIT_BY.get(pos);
        Entity owner = by == null ? null : level.getEntity(by);
        if (by != null && (by.equals(entity.getUUID()) || owner != null && JutsuEffects.isFriendly(owner, entity))) {
            return;
        }
        ignite(entity, owner, STRAY_DPS * (owner instanceof LivingEntity living ? Mangekyo.powerScale(living) : 1f), MIN_TICKS);
    }

    // ---------------------------------------------------------------- putting it out

    /**
     * Puts out the black flames within {@code range} of {@code at}: all of them, or only {@code owner}'s own when given.
     * Returns how many went out (bodies and blocks).
     */
    public static int putOut(ServerLevel level, Vec3 at, int range, LivingEntity owner) {
        int out = 0;
        Block block = com.noirm.registry.NoirmBlocks.BLACK_FLAMES.get();
        BlockPos middle = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-range, -Math.min(range, 10), -range), middle.offset(range, Math.min(range, 10), range))) {
            if (level.getBlockState(pos).is(block) && (owner == null || owner.getUUID().equals(BlackFlameBlock.LIT_BY.get(pos)))) {
                level.removeBlock(pos.immutable(), false);
                if (out++ % 3 == 0) {
                    Vfx.burst(level, Vfx.smoke(0x12041A, 0.6f, 24), Vec3.atCenterOf(pos), 2, 0.3, 0.02);
                }
            }
        }
        for (LivingEntity burning : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(range),
                BlackFire::isBurning)) {
            if (owner == null || BURNING.get(burning).owner() == owner) {
                douse(burning);
                out++;
            }
        }
        if (out > 0) {
            level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1f, 0.5f);
        }
        return out;
    }

    /** Every body burning now (tests, and the client's flames when someone comes into sight). */
    static List<LivingEntity> burning() {
        return List.copyOf(BURNING.keySet());
    }

    @SubscribeEvent
    public static void startTracking(net.minecraftforge.event.entity.player.PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof LivingEntity living && event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player && isBurning(living)) {
            NoirmNetwork.sendToPlayer(player, new EyeArtPackets.Flames(living.getId(), (int) (BURNING.get(living).until() - living.level().getGameTime())));
        }
    }
}
