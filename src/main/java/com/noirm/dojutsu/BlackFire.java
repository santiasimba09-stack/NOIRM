package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.bounty.NinjaClass;
import com.noirm.config.NoirmConfig;
import com.noirm.data.BodyMaps;
import com.noirm.entity.SparringNinja;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import com.noirm.player.ShinobiCapability;
import com.noirm.world.Land;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Amaterasu's black flames, wherever they burn: on a body ({@link #ignite}) and on the ground ({@link BlackFlameBlock}).
 * Water never puts them out, and a player's never burn down ({@link FlameLedger}): only the eye that lit them ends them
 * ({@link #putOutOwn}), or a sealing ({@link #putOut}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BlackFire {
    /** Black flames burn on a body at least this long once lit. */
    public static final int MIN_TICKS = 60;
    /** How far (blocks) an eye reaches when it puts its flames out. */
    public static final int PUT_OUT_RANGE = 24;
    /** A cast's flames on the ground: about this many life steps of 1.3 seconds, and how far they may creep. */
    public static final int GROUND_LIFE = 6, CREEP_LIFE = 7, CREEP_REACH = 5;
    /** One player's flames stop creeping at this many blocks (they still burn). */
    public static final int MOST_FLAMES = 1500;
    /** On a body, a player's flames burn on until it dies or they are called back. */
    public static final int FOR_GOOD = 20 * 60 * 60 * 24;
    /** A strong ninja (class A and up) tears off what burns after this long, and stands open while it does; then not again for a while. */
    public static final int TEAR_OFF = 160, TEAR_STUN = 22, TEAR_REST = 1200;
    private static final String TORE = "NoirmToreFlamesOff";
    /** Damage per second of flames whose fire has lost its owner (a restarted server). */
    private static final float STRAY_DPS = 3f;

    public static final Vfx.Palette PALETTE = new Vfx.Palette(0x40204A, 0x14001C, 0x000000, 0x5A0A6A);

    private record Burn(Entity owner, UUID by, float dps, long since, long until) {}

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
        ignite(target, owner, owner == null ? null : owner.getUUID(), dps, ticks);
    }

    private static void ignite(LivingEntity target, Entity owner, UUID by, float dps, int ticks) {
        long now = target.level().getGameTime();
        long until = now + (owner instanceof Player ? FOR_GOOD : Math.max(MIN_TICKS, ticks));
        Burn old = BURNING.get(target);
        if (old == null || old.until() < until || old.dps() < dps) {
            Burn burn = new Burn(owner, by, Math.max(dps, old == null ? 0 : old.dps()), old == null ? now : old.since(), Math.max(until, old == null ? 0 : old.until()));
            BURNING.put(target, burn);
            NoirmNetwork.sendToTrackingAndSelf(target, new EyeArtPackets.Flames(target.getId(), (int) (burn.until() - target.level().getGameTime())));
        }
    }

    public static boolean isBurning(LivingEntity entity) {
        Burn burn = BURNING.get(entity);
        return burn != null && burn.until() > entity.level().getGameTime();
    }

    /** Burning teaches the fire's shapes ({@link FlameShape}); says so when a new one is understood. */
    static void learn(LivingEntity caster, int by) {
        if (caster instanceof ServerPlayer player) {
            ShinobiCapability.get(player).ifPresent(data -> {
                EyeArts arts = data.eyes().arts();
                int before = arts.fire();
                arts.setFire(before + by);
                for (FlameShape shape : FlameShape.values()) {
                    if (before < shape.needs() && arts.fire() >= shape.needs()) {
                        player.sendSystemMessage(Component.translatable("message.noirm.mangekyo.shape." + shape.name().toLowerCase(java.util.Locale.ROOT))
                                .withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
                    }
                }
            });
        }
    }

    @SubscribeEvent
    public static void fellBurning(LivingDeathEvent event) {
        Burn burn = BURNING.get(event.getEntity());
        if (burn != null && burn.owner() instanceof ServerPlayer player && !event.getEntity().level().isClientSide()) {
            learn(player, FlameShape.PER_FALL);
        }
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
        if (entity instanceof SparringNinja ninja && now - burn.since() > TEAR_OFF && tearsOff(ninja, now)) {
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

    /** The strongest rip the burning cloth away rather than die in it. */
    private static boolean tearsOff(SparringNinja ninja, long now) {
        if (NinjaClass.of(ninja).ordinal() < NinjaClass.A.ordinal() || ninja.getPersistentData().getLong(TORE) > now || !CombatSystem.canAct(ninja)) {
            return false;
        }
        ninja.getPersistentData().putLong(TORE, now + TEAR_REST);
        douse(ninja);
        CombatSystem.stun(ninja, TEAR_STUN);
        if (ninja.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.smoke(0x030005, 0.8f, 26), ninja.position().add(0, 1.1, 0), 14, 0.5, 0.12);
            level.playSound(null, ninja.getX(), ninja.getY(), ninja.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.HOSTILE, 1.2f, 0.6f);
        }
        return true;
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
            if (dx * dx + dz * dz <= radius * radius + 0.3 && put(level, pos.immutable(), flame, owner == null ? null : owner.getUUID(), owner instanceof Player)) {
                lit++;
            }
        }
        return lit;
    }

    private static boolean put(ServerLevel level, BlockPos pos, BlockState flame, UUID owner, boolean lasts) {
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
            FlameLedger.get(level).lit(pos, owner, lasts);
            if (lasts) {
                com.noirm.heart.Standing.burned(level, owner, pos);
            }
        }
        return true;
    }

    /** One flame looks for more: it eats what burns beside it, and creeps on with one step less to go. */
    static void creep(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
        FlameLedger ledger = FlameLedger.get(level);
        UUID owner = ledger.owner(pos);
        boolean lasts = ledger.lasts(pos);
        if (lasts && ledger.count(owner) >= MOST_FLAMES) {
            return;
        }
        BlockState next = state.setValue(BlackFlameBlock.REACH, state.getValue(BlackFlameBlock.REACH) - 1).setValue(BlackFlameBlock.LIFE, CREEP_LIFE);
        for (Direction side : Direction.values()) {
            BlockPos at = pos.relative(side);
            BlockState beside = level.getBlockState(at);
            if (BlackFlameBlock.burns(beside) && beside.getDestroySpeed(level, at) >= 0 && level.getBlockEntity(at) == null && random.nextInt(4) == 0) {
                level.removeBlock(at, false);
                // what never dies never runs out of reach either, as long as it finds something to eat
                put(level, at, lasts ? state.setValue(BlackFlameBlock.LIFE, CREEP_LIFE) : next, owner, lasts);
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
            put(level, to, next, owner, lasts);
        }
    }

    /** Is there anything to burn beside {@code pos}? */
    static boolean feeds(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            if (BlackFlameBlock.burns(level.getBlockState(pos.relative(side)))) {
                return true;
            }
        }
        return false;
    }

    static void touch(ServerLevel level, BlockPos pos, LivingEntity entity) {
        UUID by = FlameLedger.get(level).owner(pos);
        Entity owner = by == null ? null : level.getEntity(by);
        if (by != null && (by.equals(entity.getUUID()) || owner != null && JutsuEffects.isFriendly(owner, entity))) {
            return;
        }
        ignite(entity, owner, by, STRAY_DPS * (owner instanceof LivingEntity living ? Mangekyo.powerScale(living) : 1f), MIN_TICKS);
    }

    // ---------------------------------------------------------------- putting it out

    /** Every flame {@code owner} lit goes out, wherever it burns. Returns how many (bodies and blocks). */
    public static int putOutOwn(ServerLevel level, LivingEntity owner) {
        FlameLedger ledger = FlameLedger.get(level);
        int out = 0;
        for (long each : ledger.of(owner.getUUID())) {
            BlockPos pos = BlockPos.of(each);
            ledger.forget(pos); // (far away, where nothing is loaded, it goes out when its chunk next wakes)
            if (Land.ready(level, pos) && level.getBlockState(pos).getBlock() instanceof BlackFlameBlock) {
                level.removeBlock(pos, false);
                if (out % 4 == 0 && pos.closerToCenterThan(owner.position(), 48)) {
                    Vfx.burst(level, Vfx.smoke(0x12041A, 0.6f, 24), Vec3.atCenterOf(pos), 2, 0.3, 0.02);
                }
            }
            out++;
        }
        for (LivingEntity burning : burning()) {
            if (owner.getUUID().equals(BURNING.get(burning).by())) {
                douse(burning);
                out++;
            }
        }
        if (out > 0) {
            level.playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1f, 0.5f);
        }
        return out;
    }

    /** Puts out all the black flames within {@code range} of {@code at}, whoever lit them. Returns how many (bodies and blocks). */
    public static int putOut(ServerLevel level, Vec3 at, int range) {
        int out = 0;
        Block block = com.noirm.registry.NoirmBlocks.BLACK_FLAMES.get();
        BlockPos middle = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-range, -Math.min(range, 10), -range), middle.offset(range, Math.min(range, 10), range))) {
            if (level.getBlockState(pos).is(block)) {
                level.removeBlock(pos.immutable(), false);
                if (out++ % 3 == 0) {
                    Vfx.burst(level, Vfx.smoke(0x12041A, 0.6f, 24), Vec3.atCenterOf(pos), 2, 0.3, 0.02);
                }
            }
        }
        for (LivingEntity burning : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(range),
                BlackFire::isBurning)) {
            douse(burning);
            out++;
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
