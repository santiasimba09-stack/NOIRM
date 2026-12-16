package com.noirm.dojutsu.kamui;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.dojutsu.MangekyoAbility;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.science.InnerWorlds;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Kamui dimension ({@code noirm:kamui}, docs/WAVE_EYES.md): an endless pale-grey haze full of floating stone
 * prisms with no ground below (ch. 467;
 * the anime's earthen boxes, ep. 375), reached only through the eyes (ch. 502, 608). Every Kamui has a region of
 * its own, {@link #REGION_SPACING} blocks apart, and everything it takes arrives on the same raised slab there, with
 * stepping stones leading out from it ({@link #pathPads}).
 * Chakra can't be sensed inside (ch. 395). Things stay until the eye lets them out (ch. 520).
 *
 * <p>Server side. The worldgen (the endless prisms) is data plus {@link KamuiBoxesFeature}; the sky is
 * {@code client/eyes/KamuiSky}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class KamuiSpace {
    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, Noirm.id("kamui"));
    /** Regions sit this far apart along X (far beyond anything one Kamui user explores). */
    public static final int REGION_SPACING = 4096;
    /** The arrival slab's top (blocks stand on it at ARRIVAL_Y + 1). */
    public static final int ARRIVAL_Y = 96;
    /** Half the arrival slab's width. */
    public static final int SLAB_RADIUS = 6;
    /** Below this, a falling creature is caught and put back on the slab (the void has no floor). */
    public static final int VOID_CATCH_Y = ARRIVAL_Y - 56;
    /** Coming out, how far each block walked inside moves you outside (the dimension as a shortcut). */
    public static final double EXIT_SCALE = 8.0;
    /** ... and never further than this from where you went in. */
    public static final double MAX_EXIT_DISTANCE = 256;
    /**
     * Stepping stones out from the slab in eight directions, so the dimension really is a road (Q164): 3x3 pads
     * this far apart centre to centre (a 2-block gap a player jumps, a creature doesn't), out to {@link #PATH_REACH}
     * (beyond the {@link #MAX_EXIT_DISTANCE} / {@link #EXIT_SCALE} = 32 blocks that reach the farthest way out).
     */
    public static final int PATH_PITCH = 5;
    public static final int PATH_REACH = 46;

    private KamuiSpace() {}

    public static boolean inside(Entity entity) {
        return entity.level().dimension() == DIMENSION;
    }

    public static ServerLevel level(MinecraftServer server) {
        return server.getLevel(DIMENSION);
    }

    /** The Kamui an entity's eyes open: a player's eyes (their first owner), else the entity's own id. */
    public static UUID origin(LivingEntity entity) {
        if (entity instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data != null && data.eyes().kamuiOrigin() != null) {
                return data.eyes().kamuiOrigin();
            }
        }
        return entity.getUUID();
    }

    /** Can {@code entity} use Kamui (either eye)? */
    public static boolean hasKamui(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> d.eyes().hasAbility(MangekyoAbility.KAMUI)).orElse(false);
        }
        return false;
    }

    /**
     * Two people whose Kamui opens the same dimension can't warp each other (Obito and Kakashi, ch. 487, 595, 608):
     * the space they'd be sent to is the one they already reach.
     */
    public static boolean sameKamui(LivingEntity a, LivingEntity b) {
        return hasKamui(a) && hasKamui(b) && origin(a).equals(origin(b));
    }

    /** The arrival slab's centre (standing height) of a region. */
    public static Vec3 arrival(int slot) {
        return new Vec3(slot * REGION_SPACING + 0.5, ARRIVAL_Y + 1, 0.5);
    }

    public static Vec3 arrival(MinecraftServer server, UUID origin) {
        return arrival(KamuiData.get(server).slot(origin));
    }

    /** The region a spot in the dimension belongs to. */
    public static int slotAt(double x) {
        return Math.max(0, (int) Math.round(x / REGION_SPACING));
    }

    /** Builds the arrival slab of a region the first time (and clears the prisms around it). */
    public static void ensureBuilt(ServerLevel level, int slot) {
        KamuiData data = KamuiData.get(level.getServer());
        if (data.isBuilt(slot)) {
            return;
        }
        BlockPos centre = KamuiData.arrivalBlock(slot);
        BlockState stone = KamuiRegistry.KAMUI_STONE.get().defaultBlockState();
        BlockState dark = KamuiRegistry.KAMUI_STONE_DARK.get().defaultBlockState();
        int clear = SLAB_RADIUS + 5;
        int reach = PATH_REACH + 2;
        for (int cx = (centre.getX() - reach) >> 4; cx <= (centre.getX() + reach) >> 4; cx++) {
            for (int cz = (centre.getZ() - reach) >> 4; cz <= (centre.getZ() + reach) >> 4; cz++) {
                level.getChunk(cx, cz); // generate first, so the prisms don't land on the slab or the path later
            }
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -clear; dx <= clear; dx++) {
            for (int dz = -clear; dz <= clear; dz++) {
                for (int dy = -6; dy <= 10; dy++) {
                    pos.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
                    boolean slab = Math.abs(dx) <= SLAB_RADIUS && Math.abs(dz) <= SLAB_RADIUS && dy <= 0 && dy >= -4;
                    // A rough-edged block of stone, darker underneath and along its rim.
                    boolean rim = Math.abs(dx) == SLAB_RADIUS || Math.abs(dz) == SLAB_RADIUS || dy < -2;
                    level.setBlock(pos, slab ? (rim ? dark : stone) : Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        // Four low steps on the slab: the box structure everything is dropped onto.
        for (int[] step : new int[][]{{-3, -3, 2, 2}, {2, -4, 2, 1}, {-4, 2, 1, 2}, {3, 3, 1, 1}}) {
            for (int dx = 0; dx < step[2]; dx++) {
                for (int dz = 0; dz < step[3]; dz++) {
                    level.setBlock(centre.offset(step[0] + dx, 1, step[1] + dz), stone, 2);
                }
            }
        }
        for (BlockPos pad : pathPads(slot)) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    level.setBlock(pad.offset(dx, 0, dz), stone, 2);
                    level.setBlock(pad.offset(dx, -1, dz), dark, 2);
                    for (int up = 1; up <= 3; up++) {
                        level.setBlock(pad.offset(dx, up, dz), Blocks.AIR.defaultBlockState(), 2); // a way through any prism
                    }
                }
            }
        }
        data.markBuilt(slot);
    }

    /**
     * The tops of the stepping stones round a region's slab: eight lines of pads (the four sides and the four
     * corners), {@link #PATH_PITCH} apart, rising and falling a block at most from one pad to the next.
     */
    public static List<BlockPos> pathPads(int slot) {
        BlockPos centre = KamuiData.arrivalBlock(slot);
        List<BlockPos> pads = new java.util.ArrayList<>();
        for (int dir = 0; dir < 8; dir++) {
            double angle = dir * Math.PI / 4;
            for (int k = 0; ; k++) {
                // The first pad's near edge sits two blocks past the slab's edge (corners: past its corner).
                double out = (dir % 2 == 0 ? SLAB_RADIUS : SLAB_RADIUS * Math.sqrt(2)) + 4 + k * PATH_PITCH;
                if (out > PATH_REACH) {
                    break;
                }
                int dy = (int) Math.round(Math.sin(k * 0.9 + dir * 1.7)); // -1..1, never two steps between pads
                pads.add(centre.offset((int) Math.round(Math.cos(angle) * out), dy, (int) Math.round(Math.sin(angle) * out)));
            }
        }
        return pads;
    }

    // ---------------------------------------------------------------- moving things in and out

    /** A free spot on the slab for the {@code n}th arrival (spread around the centre, never on a step). */
    static Vec3 spotOnSlab(int slot, int n) {
        Vec3 c = arrival(slot);
        if (n == 0) {
            return c;
        }
        double angle = n * 2.39996; // the golden angle: arrivals spread evenly
        double r = Math.min(SLAB_RADIUS - 1.2, 1.6 + 0.55 * Math.sqrt(n));
        return c.add(Math.cos(angle) * r, 0, Math.sin(angle) * r);
    }

    /**
     * Takes {@code target} into {@code by}'s Kamui and holds it there. Players arrive on the slab and stay until let
     * out (or the safety release, {@link NoirmConfig#KAMUI_PLAYER_RELEASE}); creatures stay for good until let out.
     * Returns the entity as it now is in the dimension (a new object for non-players), or null if it couldn't go.
     */
    public static Entity capture(LivingEntity by, LivingEntity target) {
        MinecraftServer server = by.getServer();
        ServerLevel kamui = server == null ? null : level(server);
        if (kamui == null || target.isRemoved() || inside(target)) {
            return null;
        }
        UUID origin = origin(by);
        KamuiData data = KamuiData.get(server);
        int slot = data.slot(origin);
        ensureBuilt(kamui, slot);
        Vec3 at = spotOnSlab(slot, 1 + data.captivesOf(origin).size());
        data.capture(new KamuiData.Captive(target.getUUID(), origin, target.level().dimension(), target.position(),
                server.overworld().getGameTime(), target instanceof Player, target.getName().getString()));
        holdChunk(kamui, slot, true); // first, so the slab is held loaded when it arrives
        Entity moved = move(target, kamui, at);
        if (moved == null) {
            forget(server, target.getUUID()); // it couldn't go (another mod stopped it): no record, no held chunks
            return null;
        }
        if (moved instanceof Mob mob) {
            mob.setPersistenceRequired(); // held, not despawned
        }
        arrivalFx(kamui, at, moved);
        return moved;
    }

    /**
     * Lets a captive out at {@code at} in {@code level}, thrown along {@code push}. Its record goes only once it is
     * out: a creature not loaded yet (entities load a moment after a restart) stays held for the next try, and a held
     * player who is offline comes out when they log in.
     */
    public static Entity release(ServerLevel kamui, UUID entityId, ServerLevel level, Vec3 at, Vec3 push) {
        KamuiData data = KamuiData.get(kamui.getServer());
        KamuiData.Captive captive = data.captive(entityId);
        Entity entity = kamui.getEntity(entityId);
        if (entity == null) {
            ServerPlayer player = kamui.getServer().getPlayerList().getPlayer(entityId);
            if (player != null && inside(player)) {
                entity = player;
            }
        }
        if (entity == null) {
            return null; // not loaded yet (it stays held), or its player is offline (they come out on login)
        }
        Entity out = move(entity, level, safeOr(level, at));
        if (out == null) {
            return null; // still inside: still held
        }
        forget(kamui.getServer(), entityId);
        out.setDeltaMovement(push);
        out.hurtMarked = true;
        out.fallDistance = 0;
        departFx(level, out.position(), out);
        return out;
    }

    /** A captive back where the Kamui took it (the safety release, or its holder is gone). */
    public static Entity returnHome(ServerLevel kamui, KamuiData.Captive captive) {
        ServerLevel home = kamui.getServer().getLevel(captive.fromDim());
        if (home == null) {
            home = kamui.getServer().overworld();
        }
        return release(kamui, captive.entity(), home, captive.from(), Vec3.ZERO);
    }

    /** A Kamui user warps themselves in: remembers where from, lands on their slab. */
    public static boolean enter(ServerPlayer player) {
        ServerLevel kamui = level(player.server);
        if (kamui == null || inside(player)) {
            return false;
        }
        UUID origin = origin(player);
        KamuiData data = KamuiData.get(player.server);
        int slot = data.slot(origin);
        ensureBuilt(kamui, slot);
        Vec3 at = arrival(slot);
        data.enter(player.getUUID(), new KamuiData.Entry(player.level().dimension(), player.position(), at));
        departFx(player.serverLevel(), player.position(), player);
        InnerWorlds.enter(player, kamui, at, player.getYRot());
        arrivalFx(kamui, at, player);
        player.fallDistance = 0;
        return true;
    }

    /**
     * A Kamui user comes out. Where depends on where they walked inside: each block away from the slab moves them
     * {@link #EXIT_SCALE} blocks from where they went in (so the dimension is also a road). A captive with eyes of
     * its own (a rival Kamui) comes out where it was taken.
     */
    public static boolean leave(ServerPlayer player) {
        if (!inside(player)) {
            return false;
        }
        KamuiData data = KamuiData.get(player.server);
        KamuiData.Entry entry = data.leave(player.getUUID());
        ServerLevel to;
        Vec3 out;
        if (entry != null) {
            to = player.server.getLevel(entry.dim());
            out = exitPoint(entry, player.position());
        } else {
            KamuiData.Captive captive = data.captive(player.getUUID());
            if (captive != null) {
                return returnHome(level(player.server), captive) != null;
            }
            to = player.server.overworld();
            BlockPos spawn = to.getSharedSpawnPos();
            out = Vec3.atBottomCenterOf(spawn);
        }
        if (to == null) {
            to = player.server.overworld();
        }
        Vec3 land = safeSpot(to, out);
        if (land == null) {
            // Nowhere safe near the far end (a sea of lava, a cliff, the Nether's roof): out where they went in.
            land = entry != null ? safeOr(to, entry.at()) : safeOr(to, out);
        }
        InnerWorlds.enter(player, to, land, player.getYRot());
        player.fallDistance = 0;
        departFx(to, player.position(), player);
        return true;
    }

    /** How far up or down from the wanted height {@link #safeSpot} looks for ground. */
    public static final int SAFE_SEARCH = 24;

    /**
     * The nearest place at (x, z) to stand on, from {@code at}'s height: sturdy ground under the feet, room for a body
     * (two blocks with nothing solid, no fluid, no fire), no lava below. Looks down first (the closest drop), then up,
     * {@link #SAFE_SEARCH} blocks each way, never above the dimension's logical height (the Nether's roof). Null if
     * there is none.
     */
    public static Vec3 safeSpot(ServerLevel level, Vec3 at) {
        BlockPos column = BlockPos.containing(at);
        level.getChunk(column); // generate and load it
        int bottom = level.getMinBuildHeight() + 1;
        int top = Math.min(level.getMaxBuildHeight() - 2, level.getMinBuildHeight() + level.getLogicalHeight() - 2);
        int start = Mth.clamp(column.getY(), bottom, top);
        for (int i = 0; i <= SAFE_SEARCH; i++) {
            if (standable(level, column.atY(start - i), bottom, top)) {
                return new Vec3(at.x, start - i, at.z);
            }
        }
        for (int i = 1; i <= SAFE_SEARCH; i++) {
            if (standable(level, column.atY(start + i), bottom, top)) {
                return new Vec3(at.x, start + i, at.z);
            }
        }
        return null;
    }

    /** {@link #safeSpot}, else {@code at} as {@link InnerWorlds#safeY} has it (out of the ground, at least). */
    static Vec3 safeOr(ServerLevel level, Vec3 at) {
        Vec3 spot = safeSpot(level, at);
        return spot != null ? spot : new Vec3(at.x, InnerWorlds.safeY(level, at.x, at.y, at.z), at.z);
    }

    private static boolean standable(ServerLevel level, BlockPos feet, int bottom, int top) {
        if (feet.getY() < bottom || feet.getY() > top) {
            return false;
        }
        BlockPos below = feet.below();
        BlockState ground = level.getBlockState(below);
        if (!ground.isFaceSturdy(level, below, Direction.UP) || !ground.getFluidState().isEmpty() || ground.is(Blocks.MAGMA_BLOCK)) {
            return false;
        }
        for (BlockPos body : new BlockPos[]{feet, feet.above()}) {
            BlockState state = level.getBlockState(body);
            if (state.isSuffocating(level, body) || !state.getFluidState().isEmpty() || state.is(BlockTags.FIRE)
                    || state.is(Blocks.LAVA) || state.is(Blocks.CACTUS) || state.is(Blocks.SWEET_BERRY_BUSH)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Where a user who went in at {@code entry} comes out from {@code inside}: each block walked from the slab is
     * {@link #EXIT_SCALE} blocks from where they went in, at most {@link #MAX_EXIT_DISTANCE} (height is found later).
     */
    public static Vec3 exitPoint(KamuiData.Entry entry, Vec3 inside) {
        Vec3 moved = inside.subtract(entry.arrival());
        Vec3 shift = new Vec3(moved.x, 0, moved.z).scale(EXIT_SCALE);
        if (shift.length() > MAX_EXIT_DISTANCE) {
            shift = shift.normalize().scale(MAX_EXIT_DISTANCE);
        }
        return entry.at().add(shift);
    }

    /** Moves any entity into {@code level} at {@code at} (players by teleport; others change dimension). */
    static Entity move(Entity entity, ServerLevel level, Vec3 at) {
        if (entity instanceof ServerPlayer player) {
            InnerWorlds.enter(player, level, at, player.getYRot());
            return player;
        }
        return InnerWorlds.move(entity, level, at, entity.getYRot());
    }

    /** Keeps a region's slab loaded while it holds captives (they must be there to be let out). */
    static void holdChunk(ServerLevel kamui, int slot, boolean hold) {
        // The slab straddles chunk corners (its centre sits on one), so hold the 3x3 around it: every captive on it
        // keeps ticking, which the void catch needs.
        ChunkPos chunk = new ChunkPos(KamuiData.arrivalBlock(slot));
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                kamui.setChunkForced(chunk.x + dx, chunk.z + dz, hold);
            }
        }
    }

    static void arrivalFx(ServerLevel level, Vec3 at, Entity entity) {
        float h = entity == null ? 1.8f : entity.getBbHeight();
        Vfx.spiral(level, at, Kamui.WARP, 1.4f, h + 0.4f, 3f);
        warpSound(level, at, 0.45f);
        if (entity instanceof LivingEntity living) {
            KamuiVortex.flash(level, living); // the body untwists out of the swirl
        }
    }

    static void departFx(ServerLevel level, Vec3 at, Entity entity) {
        float h = entity == null ? 1.8f : entity.getBbHeight();
        Vfx.spiral(level, at, Kamui.WARP, 1.2f, h + 0.3f, 3f);
        warpSound(level, at, 0.6f);
    }

    /** A low rushing twist: a mirror whoosh under a deep warp (no clean Enderman pop). */
    static void warpSound(ServerLevel level, Vec3 at, float pitch) {
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.9f, pitch);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.35f, pitch * 0.7f);
    }

    // ---------------------------------------------------------------- inside: the void, the drain, the safety

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || entity.level().dimension() != DIMENSION) {
            return;
        }
        if (entity.getY() < VOID_CATCH_Y) {
            // The void has no floor: whoever falls off is caught and put back on the slab.
            Vec3 at = arrival(slotAt(entity.getX()));
            entity.teleportTo(at.x, at.y + 0.5, at.z);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.fallDistance = 0;
            if (entity.level() instanceof ServerLevel level) {
                arrivalFx(level, at, entity);
            }
        } else if (!(entity instanceof Player) && entity.tickCount % 20 == 0 && entity.getServer() != null
                && KamuiData.get(entity.getServer()).captive(entity.getUUID()) != null) {
            // A held creature stays on its slab, where the held chunks keep it loaded (a flyer, or one knocked off
            // along the stepping stones, would otherwise wander out of them and be lost to its holder).
            Vec3 at = arrival(slotAt(entity.getX()));
            if (Math.abs(entity.getX() - at.x) > LEASH || Math.abs(entity.getZ() - at.z) > LEASH) {
                Vec3 back = spotOnSlab(slotAt(entity.getX()), 1);
                entity.teleportTo(back.x, back.y, back.z);
                entity.setDeltaMovement(Vec3.ZERO);
                entity.fallDistance = 0;
                if (entity.level() instanceof ServerLevel level) {
                    arrivalFx(level, back, entity);
                }
            }
        }
    }

    /** How far (each way) a held creature may stray from its slab's centre before it's put back. */
    static final int LEASH = 12;

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || !inside(player)
                || player.tickCount % 20 != 0) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        KamuiData kamui = KamuiData.get(player.server);
        if (kamui.entry(player.getUUID()) != null && !player.getAbilities().instabuild) {
            // Staying costs a little chakra each second; at nothing left, the eye pushes you out.
            if (!data.tryConsumeChakra(NoirmConfig.KAMUI_INSIDE_DRAIN.get().floatValue())) {
                player.displayClientMessage(Component.translatable("message.noirm.kamui.drained").withStyle(ChatFormatting.DARK_RED), true);
                leave(player);
            }
        }
    }

    /** Every second: let held players out once the safety time is up, or when the one holding them is gone. */
    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % 20 != 0) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel kamui = level(server);
        if (kamui == null) {
            return;
        }
        KamuiData data = KamuiData.get(server);
        long now = server.overworld().getGameTime();
        int safety = NoirmConfig.KAMUI_PLAYER_RELEASE.get();
        List<KamuiData.Captive> all = data.allCaptives();
        if (all.isEmpty()) {
            return;
        }
        Set<UUID> holders = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (hasKamui(p)) {
                holders.add(origin(p));
            }
        }
        for (KamuiData.Captive c : all) {
            if (!c.player()) {
                continue; // creatures stay until let out
            }
            ServerPlayer held = server.getPlayerList().getPlayer(c.entity());
            if (held == null) {
                continue; // offline: handled at login
            }
            boolean timeUp = safety > 0 && now - c.takenAt() >= safety * 20L;
            boolean holderGone = !holders.contains(c.origin()) && !c.origin().equals(held.getUUID());
            if (timeUp || holderGone) {
                held.displayClientMessage(Component.translatable("message.noirm.kamui.released_safety").withStyle(ChatFormatting.GRAY), false);
                returnHome(kamui, c);
            }
        }
    }

    /** A held player who logs in after their holder left (or after the server restarted) is let out at once. */
    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !inside(player)) {
            return;
        }
        KamuiData data = KamuiData.get(player.server);
        KamuiData.Captive captive = data.captive(player.getUUID());
        if (captive != null) {
            returnHome(level(player.server), captive);
        } else if (data.entry(player.getUUID()) == null && !hasKamui(player)) {
            // Somehow inside with no way out (eyes lost, data reset): back to the world.
            leave(player);
        }
    }

    /**
     * Death inside: whoever died there is no longer held or walked in (a captive's record goes, and with the last one
     * the slab's chunks stop being held). A player respawns outside as usual.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void died(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide() || dead.level().dimension() != DIMENSION || dead.getServer() == null) {
            return;
        }
        forget(dead.getServer(), dead.getUUID());
    }

    /**
     * A creature removed inside for good (discarded or killed some way that fires no death event) is no longer held,
     * so its slab's chunks stop being held once the last one goes. Unloading or changing dimension isn't this.
     */
    @SubscribeEvent
    public static void removed(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if (!event.getLevel().isClientSide() && event.getLevel() instanceof ServerLevel level && level.dimension() == DIMENSION
                && !(entity instanceof Player) && entity.getRemovalReason() != null && entity.getRemovalReason().shouldDestroy()) {
            forget(level.getServer(), entity.getUUID());
        }
    }

    /** Clears every record of {@code id} being inside (held or walked in). */
    public static void forget(MinecraftServer server, UUID id) {
        KamuiData data = KamuiData.get(server);
        data.leave(id);
        KamuiData.Captive captive = data.free(id);
        ServerLevel kamui = level(server);
        if (captive != null && kamui != null && data.captivesOf(captive.origin()).isEmpty()) {
            holdChunk(kamui, data.slot(captive.origin()), false);
        }
    }

    /** No building in someone else's dimension (Q160): it stays the empty prisms it is, outside creative. */
    @SubscribeEvent
    public static void place(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level level && level.dimension() == DIMENSION
                && !(event.getEntity() instanceof Player player && player.getAbilities().instabuild)) {
            event.setCanceled(true);
        }
    }

    /** Nor pouring or scooping fluids there (a bucket fires this both ways). */
    @SubscribeEvent
    public static void bucket(net.minecraftforge.event.entity.player.FillBucketEvent event) {
        if (event.getLevel().dimension() == DIMENSION && !event.getEntity().getAbilities().instabuild) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void breakBlock(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof Level level && level.dimension() == DIMENSION && !event.getPlayer().getAbilities().instabuild) {
            event.setCanceled(true);
        }
    }

    /** What's dropped in the Kamui stays there for good (Q166): nothing despawns in the dimension. */
    @SubscribeEvent
    public static void itemIn(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getLevel().dimension() == DIMENSION && event.getEntity() instanceof ItemEntity item) {
            item.setUnlimitedLifetime();
        }
    }

    /** How long a held player has left before the safety lets them out (seconds; -1 if not held or no safety). */
    public static int safetyLeft(ServerPlayer player) {
        KamuiData.Captive c = KamuiData.get(player.server).captive(player.getUUID());
        int safety = NoirmConfig.KAMUI_PLAYER_RELEASE.get();
        if (c == null || safety <= 0) {
            return -1;
        }
        return Math.max(0, safety - (int) ((player.server.overworld().getGameTime() - c.takenAt()) / 20));
    }

}
