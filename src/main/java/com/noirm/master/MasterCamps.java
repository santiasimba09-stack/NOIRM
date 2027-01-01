package com.noirm.master;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.MasterNinja;
import com.noirm.world.village.BuiltVillages;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Homes for the masters who had none (docs/WAVE_MASTERS_PEOPLE.md): Silver Fang's open dojo in the hills, Suiryu's awning by the water, Garou's fire among broken trunks in
 * a dark wood, Shibi's green shelter between his hives, Tsunade's dice tent on the plains. One of each in a world, pitched out of sight of somebody who wanders in the right
 * kind of land ({@link MistCamp} looks for the spot), with a fire whose smoke stands high enough to be seen. Nothing of it is part of how land is made.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MasterCamps {
    /** Not within this of a village. */
    public static final int FROM_VILLAGE = 150;

    /** What land somebody likes, and how their place is built. */
    public record Camp(List<TagKey<Biome>> tags, List<String> words, Builder build) {
        public boolean likes(Holder<Biome> biome) {
            String path = biome.unwrapKey().map(k -> k.location().getPath()).orElse("");
            return tags.stream().anyMatch(biome::is) || words.stream().anyMatch(path::contains);
        }
    }

    private interface Builder {
        void build(Site s);
    }

    /** Counts from the fire: {@code ahead} toward the open side, {@code side} to its right, {@code up}. */
    private record Site(ServerLevel level, BlockPos fire, Direction open) {
        void set(int ahead, int side, int up, BlockState state) {
            level.setBlockAndUpdate(fire.relative(open, ahead).relative(open.getClockWise(), side).above(up), state);
        }

        void set(int ahead, int side, int up, Block block) {
            set(ahead, side, up, block.defaultBlockState());
        }

        BlockState log(Block block, boolean across) {
            return block.defaultBlockState().setValue(RotatedPillarBlock.AXIS, across ? open.getClockWise().getAxis() : open.getAxis());
        }

        void post(int ahead, int side, int high, Block block) {
            for (int i = 0; i < high; i++) {
                set(ahead, side, i, block);
            }
        }
    }

    public static final Map<ResourceLocation, Camp> CAMPS = new LinkedHashMap<>();

    static {
        CAMPS.put(Noirm.id("silver_fang"), new Camp(List.of(BiomeTags.IS_MOUNTAIN, BiomeTags.IS_HILL), List.of("peaks", "pine", "stone_forest", "cloud_meadows", "tea_hills", "meadow", "rock_wastes"),
                MasterCamps::dojo));
        CAMPS.put(Noirm.id("suiryu"), new Camp(List.of(BiomeTags.IS_BEACH, BiomeTags.IS_SAVANNA), List.of("coast", "cascades", "steam_springs", "savanna", "river_meadows"), MasterCamps::awning));
        CAMPS.put(Noirm.id("garou"), new Camp(List.of(BiomeTags.IS_BADLANDS), List.of("dark_forest", "elder_forest", "giant_grove", "maple_hills", "badlands", "old_growth", "far_ash"),
                MasterCamps::lair));
        CAMPS.put(Noirm.id("shibi"), new Camp(List.of(BiomeTags.IS_FOREST, BiomeTags.IS_JUNGLE), List.of("leaf_forest", "fire_forest", "river_woods", "forest", "jungle"), MasterCamps::hives));
        CAMPS.put(Noirm.id("tsunade"), new Camp(List.of(), List.of("plains", "grass", "fire_river", "river_meadows", "steppe"), MasterCamps::dice));
    }

    private MasterCamps() {}

    @SubscribeEvent
    public static void masterCampTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || MasterRoaming.paused || !NoirmConfig.MASTER_ROAMING.get()) {
            return;
        }
        ServerLevel level = event.getServer().overworld();
        if (level.getGameTime() % MasterRoaming.CHECK_TICKS != 40) {
            return;
        }
        MasterWorld world = MasterWorld.of(level.getServer());
        for (ResourceLocation id : CAMPS.keySet()) {
            MasterNinja master = MasterRoaming.body(level, id);
            if (master != null && !master.isSparring() && world.campOf(id) != null && level.getNearestPlayer(master, MasterRoaming.LEAVE_RANGE) == null) {
                MasterRoaming.leave(master);
            }
        }
        for (ServerPlayer player : level.players()) {
            BlockPos at = player.blockPosition();
            if (player.isSpectator() || world.nearestCamp(at, MistCamp.APART) != null || level.getRandom().nextFloat() >= NoirmConfig.f(NoirmConfig.MASTER_SPAWN_CHANCE)) {
                continue;
            }
            List<ResourceLocation> here = homeless(level, at);
            if (here.isEmpty() || BuiltVillages.of(level).nearest(at, FROM_VILLAGE) != null) {
                continue;
            }
            BlockPos spot = MistCamp.spot(level, at);
            if (spot != null) {
                pitch(level, spot, Direction.Plane.HORIZONTAL.getRandomDirection(level.getRandom()), here.get(level.getRandom().nextInt(here.size())));
            }
        }
    }

    /** Who would live here and has no place yet. */
    public static List<ResourceLocation> homeless(ServerLevel level, BlockPos at) {
        MasterWorld world = MasterWorld.of(level.getServer());
        Holder<Biome> biome = level.getBiome(at);
        List<ResourceLocation> out = new ArrayList<>();
        CAMPS.forEach((id, camp) -> {
            if (MasterData.get(id) != null && world.campOf(id) == null && camp.likes(biome)) {
                out.add(id);
            }
        });
        return out;
    }

    /** Builds somebody's place with its fire at {@code fire}, open toward {@code open}, and remembers it. */
    public static void pitch(ServerLevel level, BlockPos fire, Direction open, ResourceLocation master) {
        Site s = new Site(level, fire, open);
        level.setBlockAndUpdate(fire.below(), Blocks.HAY_BLOCK.defaultBlockState()); // its smoke stands high
        level.setBlockAndUpdate(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, open).setValue(CampfireBlock.SIGNAL_FIRE, true));
        CAMPS.get(master).build.build(s);
        MasterWorld.of(level.getServer()).addCamp(fire, master);
    }

    private static BlockState top(Block slab) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
    }

    private static BlockState hung(Block lantern) {
        return lantern.defaultBlockState().setValue(LanternBlock.HANGING, true);
    }

    /** A roof on four posts over a floor of boards, two posts worn smooth by fists, a bell and a kettle. */
    private static void dojo(Site s) {
        for (int a = -3; a <= -1; a++) {
            for (int b = -2; b <= 2; b++) {
                s.set(a, b, -1, Blocks.SPRUCE_PLANKS);
                s.set(a, b, 3, top(Blocks.DARK_OAK_SLAB));
            }
        }
        for (int b = -1; b <= 1; b++) {
            s.set(-2, b, 4, Blocks.DARK_OAK_SLAB);
        }
        for (int a : new int[] {-3, -1}) {
            s.post(a, -2, 3, Blocks.DARK_OAK_FENCE);
            s.post(a, 2, 3, Blocks.DARK_OAK_FENCE);
        }
        s.set(-3, 0, 2, hung(Blocks.LANTERN));
        s.set(-3, -1, 0, Blocks.BARREL);
        s.set(-3, 1, 0, Blocks.CAULDRON);
        s.post(2, 3, 2, Blocks.STRIPPED_SPRUCE_LOG);
        s.post(0, 3, 2, Blocks.STRIPPED_SPRUCE_LOG);
        s.set(2, -3, 0, Blocks.CHISELED_STONE_BRICKS);
        s.set(2, -3, 1, Blocks.STONE_BRICK_SLAB);
    }

    /** Shade, cushions, something cold: training is for people who haven't got talent. */
    private static void awning(Site s) {
        for (int b = -2; b <= 2; b++) {
            s.set(-1, b, 2, top(Blocks.BAMBOO_MOSAIC_SLAB));
            s.set(-2, b, 2, top(Blocks.BAMBOO_MOSAIC_SLAB));
            s.set(-3, b, 2, top(Blocks.BAMBOO_MOSAIC_SLAB));
        }
        for (int a : new int[] {-3, -1}) {
            s.post(a, -2, 2, Blocks.BAMBOO_FENCE);
            s.post(a, 2, 2, Blocks.BAMBOO_FENCE);
        }
        s.set(-2, -1, 0, Blocks.CYAN_CARPET);
        s.set(-2, 0, 0, Blocks.WHITE_CARPET);
        s.set(-2, 1, 0, Blocks.CYAN_CARPET);
        s.set(-3, 1, 0, Blocks.BARREL);
        s.set(-3, 1, 1, Blocks.FLOWER_POT);
        s.set(1, 3, 0, Blocks.HAY_BLOCK);
        s.set(1, 3, 1, Blocks.HAY_BLOCK);
        s.set(-1, 0, 1, hung(Blocks.LANTERN));
    }

    /** No roof. Trunks snapped in half, a stone cracked down the middle, one log to sit on. */
    private static void lair(Site s) {
        for (int a = -1; a <= 1; a++) {
            s.set(a, 2, 0, s.log(Blocks.STRIPPED_DARK_OAK_LOG, false));
        }
        s.post(-3, -2, 3, Blocks.DARK_OAK_LOG);
        s.post(-3, 1, 1, Blocks.DARK_OAK_LOG);
        s.set(-2, 1, 0, s.log(Blocks.DARK_OAK_LOG, false));
        s.post(2, -3, 2, Blocks.STRIPPED_DARK_OAK_LOG);
        s.set(-2, -2, 0, Blocks.CRACKED_STONE_BRICKS);
        s.set(-2, -3, 0, Blocks.COBBLESTONE);
        s.set(-3, -3, 0, Blocks.COBBLESTONE_SLAB);
        s.set(3, 2, 0, Blocks.COBWEB);
        s.set(-3, 3, 0, Blocks.SKELETON_SKULL);
    }

    /** Leaves for a roof, hives for neighbours. */
    private static void hives(Site s) {
        BlockState leaves = Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int b = -2; b <= 2; b++) {
            s.set(-3, b, 2, leaves);
            s.set(-2, b, 2, leaves);
            if (b != 0) {
                s.set(-3, b, 1, leaves);
            }
        }
        s.post(-2, -2, 2, Blocks.DARK_OAK_FENCE);
        s.post(-2, 2, 2, Blocks.DARK_OAK_FENCE);
        for (int b = -1; b <= 1; b++) {
            s.set(-3, b, 0, Blocks.MOSS_CARPET);
            s.set(-2, b, 0, Blocks.MOSS_CARPET);
        }
        s.set(-1, 3, 0, Blocks.DARK_OAK_LOG);
        s.set(-1, 3, 1, Blocks.BEE_NEST);
        s.set(1, -3, 0, Blocks.DARK_OAK_LOG);
        s.set(1, -3, 1, Blocks.BEEHIVE);
        s.set(2, 3, 0, Blocks.AZURE_BLUET);
        s.set(3, -2, 0, Blocks.CORNFLOWER);
        s.set(3, 1, 0, Blocks.OXEYE_DAISY);
    }

    /** Green cloth with a red field, a table, far too many bottles. */
    private static void dice(Site s) {
        for (int b = -2; b <= 2; b++) {
            Block cloth = b == 0 ? Blocks.RED_WOOL : Blocks.GREEN_WOOL;
            s.set(-3, b, 0, cloth);
            s.set(-3, b, 1, cloth);
            s.set(-3, b, 2, cloth);
            s.set(-2, b, 2, cloth);
            s.set(-1, b, 2, cloth);
        }
        s.post(-1, -2, 2, Blocks.DARK_OAK_FENCE);
        s.post(-1, 2, 2, Blocks.DARK_OAK_FENCE);
        for (int b = -1; b <= 1; b++) {
            s.set(-2, b, 0, Blocks.RED_CARPET);
        }
        s.set(-2, 2, 0, Blocks.BARREL);
        s.set(-2, 2, 1, Blocks.DECORATED_POT);
        s.set(-2, -2, 0, Blocks.DECORATED_POT);
        s.set(1, 3, 0, Blocks.CRAFTING_TABLE);
        s.set(1, 3, 1, Blocks.CANDLE);
        s.set(-2, 0, 1, hung(Blocks.LANTERN));
    }

    /** What people say of one of them: the kind of land, or how far and which way. */
    public static Component rumour(ServerPlayer player) {
        List<ResourceLocation> all = new ArrayList<>(CAMPS.keySet());
        all.removeIf(id -> MasterData.get(id) == null);
        if (all.isEmpty()) {
            return null;
        }
        ResourceLocation id = all.get(player.getRandom().nextInt(all.size()));
        BlockPos camp = MasterWorld.of(player.getServer()).campOf(id);
        return camp == null ? Component.translatable("talk.noirm.rumour." + id.getPath()) : Component.translatable("talk.noirm.rumour.near." + id.getPath(),
                (int) Math.sqrt(camp.distSqr(player.blockPosition())), MasterRoaming.compass(player.blockPosition(), camp));
    }
}
