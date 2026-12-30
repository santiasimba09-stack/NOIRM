package com.noirm.master;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.MasterNinja;
import com.noirm.world.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Where Silent Killing's masters are found (docs/WAVE_SILENT_KILLING.md): small camps in the Mist isles and in swamps, a
 * fire, two logs and a lean-to, pitched out of sight of a player who wanders there. One in the world is Zabuza's; the
 * others belong to a swordsman of the Mist. They sit at their fire while somebody is near, like the roaming masters.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MistCamp {
    public static final ResourceLocation ZABUZA = Noirm.id("zabuza"), SWORDSMAN = Noirm.id("mist_swordsman");
    private static final ResourceKey<Biome> ISLES = ResourceKey.create(Registries.BIOME, Noirm.id("mist_isles"));
    /** A camp's master comes to it when a player is this near; no second camp this close to another. */
    public static final int NEAR = 64, APART = 500;
    /** How far from the player a new camp is pitched, and how many spots are tried. */
    private static final int CLOSEST = 28, FURTHEST = 52, TRIES = 10;
    /** A new camp is Zabuza's this often, until he has one. */
    public static final float ZABUZA_CHANCE = 0.6f;

    private MistCamp() {}

    @SubscribeEvent
    public static void campTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || MasterRoaming.paused || !NoirmConfig.MASTER_ROAMING.get()) {
            return;
        }
        ServerLevel level = event.getServer().overworld();
        if (level.getGameTime() % MasterRoaming.CHECK_TICKS != 100) {
            return;
        }
        for (ResourceLocation id : List.of(ZABUZA, SWORDSMAN)) {
            MasterNinja master = MasterRoaming.body(level, id);
            if (master != null && !master.isSparring() && level.getNearestPlayer(master, MasterRoaming.LEAVE_RANGE) == null) {
                MasterRoaming.leave(master);
            }
        }
        MasterWorld world = MasterWorld.of(level.getServer());
        for (ServerPlayer player : level.players()) {
            BlockPos camp = world.nearestCamp(player.blockPosition(), NEAR);
            if (camp != null) {
                attend(level, camp);
            } else if (mistLand(level, player.blockPosition()) && world.nearestCamp(player.blockPosition(), APART) == null
                    && level.getRandom().nextFloat() < NoirmConfig.f(NoirmConfig.MASTER_SPAWN_CHANCE)) {
                BlockPos spot = spot(level, player.blockPosition());
                if (spot != null) {
                    boolean zabuza = world.campOf(ZABUZA) == null && level.getRandom().nextFloat() < ZABUZA_CHANCE;
                    pitch(level, spot, Direction.Plane.HORIZONTAL.getRandomDirection(level.getRandom()), zabuza ? ZABUZA : SWORDSMAN);
                }
            }
        }
    }

    private static boolean mistLand(ServerLevel level, BlockPos pos) {
        var biome = level.getBiome(pos);
        return biome.is(ISLES) || biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP);
    }

    /** The camp's master is at the fire (brought there if they aren't around). */
    public static MasterNinja attend(ServerLevel level, BlockPos camp) {
        ResourceLocation id = MasterWorld.of(level.getServer()).campMaster(camp);
        if (id == null || !Land.ready(level, camp)) {
            return null;
        }
        MasterNinja there = MasterRoaming.body(level, id);
        if (there != null && (there.isSparring() || there.blockPosition().distSqr(camp) < NEAR * NEAR)) {
            return there;
        }
        // the fire remembers which way the camp opens; its master sits across it from the lean-to
        BlockState fire = level.getBlockState(camp);
        Direction open = fire.hasProperty(CampfireBlock.FACING) ? fire.getValue(CampfireBlock.FACING) : Direction.SOUTH;
        BlockPos seat = camp.relative(open, 2);
        MasterNinja master = MasterRoaming.bodyOrSpawn(level, id, Vec3.atBottomCenterOf(seat), open.getOpposite().toYRot());
        if (master != null) {
            master.restrictTo(seat, MasterNinja.HOME_RADIUS);
        }
        return master;
    }

    /** A level, natural, dry 7x7 spot near {@code from}, or null. Never on anything somebody built. */
    private static BlockPos spot(ServerLevel level, BlockPos from) {
        var random = level.getRandom();
        for (int i = 0; i < TRIES; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            int far = CLOSEST + random.nextInt(FURTHEST - CLOSEST);
            BlockPos at = from.offset((int) (Math.cos(a) * far), 0, (int) (Math.sin(a) * far));
            if (Land.ready(level, at) && Land.ready(level, at.offset(4, 0, 4)) && Land.ready(level, at.offset(-4, 0, -4))) {
                BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
                if (fits(level, ground)) {
                    return ground;
                }
            }
        }
        return null;
    }

    private static boolean fits(ServerLevel level, BlockPos base) {
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.offset(x, 0, z));
                BlockState ground = level.getBlockState(top.below());
                if (top.getY() != base.getY() || !(ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND) || ground.is(BlockTags.BASE_STONE_OVERWORLD))
                        || !level.getFluidState(top).isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Pitches {@code master}'s camp with its fire at {@code fire}, open toward {@code open}, and remembers it. */
    public static void pitch(ServerLevel level, BlockPos fire, Direction open, ResourceLocation master) {
        level.setBlockAndUpdate(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, open));
        BlockState log = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, open.getAxis());
        BlockState cloth = Blocks.LIGHT_GRAY_WOOL.defaultBlockState(), post = Blocks.DARK_OAK_FENCE.defaultBlockState();
        Direction side = open.getClockWise();
        BlockPos back = fire.relative(open, -3), front = fire.relative(open, -2);
        for (int i = -1; i <= 1; i++) {
            level.setBlockAndUpdate(fire.relative(side, 2).relative(open, i), log);
            // the lean-to: grey cloth from a ridge down to the ground, open to the fire
            level.setBlockAndUpdate(back.relative(side, i), cloth);
            level.setBlockAndUpdate(back.relative(side, i).above(), cloth);
            level.setBlockAndUpdate(front.relative(side, i).above(2), cloth);
        }
        level.setBlockAndUpdate(front.relative(side, 2), post);
        level.setBlockAndUpdate(front.relative(side, 2).above(), post);
        level.setBlockAndUpdate(front.relative(side, 2).above(2), Blocks.SOUL_LANTERN.defaultBlockState());
        level.setBlockAndUpdate(front.relative(side, -2), Blocks.BARREL.defaultBlockState());
        MasterWorld.of(level.getServer()).addCamp(fire, master);
    }
}
