package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.gametest.LandWorldgenGameTests.Lands;
import com.noirm.world.lands.LandBiome;
import com.noirm.world.lands.LandBiomeSource;
import com.noirm.world.lands.LandKind;
import com.noirm.world.lands.LandMap;
import com.noirm.world.lands.LandPlan;
import com.noirm.world.lands.Road;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;
import com.noirm.world.lands.feature.ClearOfPlanFilter;
import com.noirm.world.lands.feature.LandmarkPlacement;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The biome beauty pass ({@code docs/WAVE_BIOMES.md}): every NOIRM biome gets its landmarks, with open
 * ground between them. These tests generate real patches of a NOIRM world off to the side
 * ({@link LandSandbox}) and look at what was built. They write a top-down map of each biome's patch to
 * {@code run/biome_maps/} for anyone who wants to see the spacing.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BiomeBeautyGameTests {
    static final long SEED = LandWorldgenGameTests.SEED;
    /** The decorated patch per biome, in chunks a side. */
    static final int PATCH = 8;
    /** Every biome's share of open ground must stay above this... */
    static final double OPEN_MIN = 0.85;
    /** ...and Mount Myoboku's above this (it was 0.825 before this pass, with seed 20261202). */
    static final double MYOBOKU_OPEN_MIN = 0.92;

    private BiomeBeautyGameTests() {}

    static final List<LandBiome> OURS = List.of(LandBiome.FIRE_FOREST, LandBiome.FIRE_GIANT_GROVE, LandBiome.WIND_DUNES, LandBiome.WIND_CANYONS,
            LandBiome.MIST_ISLES, LandBiome.LIGHTNING_PEAKS, LandBiome.EARTH_WASTES, LandBiome.MYOBOKU);

    /** What each biome must be able to build... */
    static final Map<LandBiome, List<String>> LANDMARKS = new EnumMap<>(Map.of(
            LandBiome.FIRE_FOREST, List.of("giant_tree", "fallen_log", "mossy_rock"),
            LandBiome.FIRE_GIANT_GROVE, List.of("giant_tree", "fallen_log"),
            LandBiome.WIND_DUNES, List.of("oasis", "rock_arch_wind", "rock_spire_wind"),
            LandBiome.WIND_CANYONS, List.of("rock_arch_wind", "rock_spire_wind"),
            LandBiome.MIST_ISLES, List.of("stilt_ruin"),
            LandBiome.LIGHTNING_PEAKS, List.of("rock_spire_lightning", "ledge_path_peaks", "fulgurite_vein"),
            LandBiome.EARTH_WASTES, List.of("rock_spire_earth", "rock_spire_earth_huge", "stone_bridge", "ledge_path_earth", "crystal_vein"),
            LandBiome.MYOBOKU, List.of("horn_pillar", "giant_leaf_plant", "giant_mushroom")));
    /** ...and the placed features its decoration lists. */
    static final Map<LandBiome, List<String>> PLACED = new EnumMap<>(Map.of(
            LandBiome.FIRE_FOREST, List.of("giant_tree_sparse", "fallen_log", "fire_trees", "mossy_rock"),
            LandBiome.FIRE_GIANT_GROVE, List.of("giant_tree_dense", "fallen_log_grove", "grove_trees"),
            LandBiome.FIRE_RIVER, List.of("fallen_log", "mossy_rock"),
            LandBiome.WIND_DUNES, List.of("oasis", "rock_arch_dunes", "rock_spire_wind"),
            LandBiome.WIND_CANYONS, List.of("rock_arch_canyons", "rock_spire_canyons"),
            LandBiome.MIST_ISLES, List.of("stilt_ruin", "mist_trees", "mist_mangrove"),
            LandBiome.MIST_SEA, List.of("stilt_ruin", "mist_mangrove"),
            LandBiome.LIGHTNING_PEAKS, List.of("rock_spire_lightning", "ledge_path_peaks", "fulgurite_vein"),
            LandBiome.EARTH_WASTES, List.of("rock_spire_earth", "rock_spire_earth_huge", "stone_bridge", "ledge_path_earth", "crystal_vein"),
            LandBiome.MYOBOKU, List.of("horn_pillar", "giant_leaf_plant", "giant_leaf_plant_scatter", "giant_mushroom")));

    static LandKind kindOf(LandBiome b) {
        return switch (b) {
            case FIRE_FOREST, FIRE_GIANT_GROVE, FIRE_RIVER -> LandKind.FIRE;
            case WIND_DUNES, WIND_CANYONS -> LandKind.WIND;
            case MIST_ISLES, MIST_SEA -> LandKind.WATER;
            case LIGHTNING_PEAKS -> LandKind.LIGHTNING;
            case EARTH_WASTES -> LandKind.EARTH;
            default -> null;
        };
    }

    private static final Map<String, int[]> SPOTS = new HashMap<>();

    /**
     * A chunk (cx, cz) where a whole patch is the biome on dry land (or, with {@code shore}, the biome's
     * coast: some of it under shallow water), found the same way every run; null if none.
     */
    static synchronized int[] spot(Lands lands, LandBiome biome, int patch, boolean shore) {
        String key = biome + "/" + patch + "/" + shore;
        if (SPOTS.containsKey(key)) {
            return SPOTS.get(key);
        }
        LandMap map = lands.map();
        int[] found = null;
        int half = patch * 8;
        search:
        for (int ring = 0; ring <= 3; ring++) {
            for (int gx = -ring; gx <= ring; gx++) {
                for (int gz = -ring; gz <= ring; gz++) {
                    if (Math.max(Math.abs(gx), Math.abs(gz)) != ring) {
                        continue;
                    }
                    if (biome == LandBiome.MYOBOKU) {
                        LandPlan plan = map.planner().plan(LandMap.greatId(gx, gz));
                        if (plan.myoboku != null) {
                            found = scan(map, biome, plan.myoboku.x(), plan.myoboku.z(), plan.myoboku.radius() - 150, half, shore);
                        }
                    } else if (map.kindOf(gx, gz) == kindOf(biome)) {
                        found = scan(map, biome, (int) map.siteX(gx, gz), (int) map.siteZ(gx, gz), 1700, half, shore);
                    }
                    if (found != null) {
                        break search;
                    }
                }
            }
        }
        SPOTS.put(key, found);
        return found;
    }

    private static int[] scan(LandMap map, LandBiome biome, int x0, int z0, int radius, int half, boolean shore) {
        for (int r = 200; r <= radius; r += 96) {
            for (int a = 0; a < 24; a++) {
                double angle = a * Math.PI / 12 + r * 0.01;
                int x = x0 + (int) (Math.cos(angle) * r), z = z0 + (int) (Math.sin(angle) * r);
                boolean ok = true;
                int ours = 0, shallow = 0;
                for (int i = -2; i <= 2 && ok; i++) {
                    for (int j = -2; j <= 2 && ok; j++) {
                        LandMap.Column c = map.column(x + i * half / 2, z + j * half / 2);
                        LandBiome b = LandBiome.surface(map, c);
                        ok = !c.has(LandMap.SITE) && !c.has(LandMap.RIVER) && !c.has(LandMap.LAKE);
                        if (shore) {
                            ours += b == biome ? 1 : 0;
                            shallow += c.height < LandMap.SEA_LEVEL - 1 && c.height > LandMap.SEA_LEVEL - 6 ? 1 : 0;
                        } else {
                            ok &= b == biome;
                        }
                    }
                }
                if (ok && (!shore || ours >= 8 && shallow >= 4)) {
                    return new int[] {(x - half) >> 4, (z - half) >> 4};
                }
            }
        }
        return null;
    }

    static ResourceKey<Biome> key(LandBiome b) {
        return ResourceKey.create(Registries.BIOME, new ResourceLocation(b.id));
    }

    /** The share of the patch's dry columns in the biome that someone can walk on, after decoration (NaN if too few). */
    static double openShare(LandSandbox.Patch p, LandBiome biome) {
        ResourceKey<Biome> key = key(biome);
        int open = 0, dry = 0;
        for (int x = p.minX(); x < p.minX() + p.width(); x++) {
            for (int z = p.minZ(); z < p.minZ() + p.width(); z++) {
                if (p.wet[p.index(x, z)] || !p.biome(x, z).is(key)) {
                    continue;
                }
                dry++;
                open += p.open(x, z) ? 1 : 0;
            }
        }
        return dry < 200 ? Double.NaN : open / (double) dry;
    }

    // ================================================================ landmarks per biome

    /** Each biome lists its features, and each of its landmarks really builds on that biome's own ground. */
    @GameTest(template = "empty", batch = "noirm_biome_features", timeoutTicks = 6000)
    public static void everyBiomeBuildsItsLandmarks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Lands lands = LandWorldgenGameTests.lands(level, SEED);
        LandBiomeSource source = (LandBiomeSource) lands.generator().getBiomeSource();
        for (var e : PLACED.entrySet()) {
            Set<String> listed = new HashSet<>();
            source.biome(e.getKey()).value().getGenerationSettings().features().forEach(step -> step.forEach(
                    h -> h.unwrapKey().ifPresent(k -> listed.add(k.location().toString()))));
            for (String f : e.getValue()) {
                helper.assertTrue(listed.contains("noirm:" + f), e.getKey().id + " lists noirm:" + f);
            }
        }
        var configured = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        StringBuilder log = new StringBuilder();
        for (var e : LANDMARKS.entrySet()) {
            LandBiome biome = e.getKey();
            int[] at = spot(lands, biome, 4, biome == LandBiome.MIST_ISLES);
            helper.assertTrue(at != null, "found a patch of " + biome.id);
            LandSandbox.Patch p = LandSandbox.generate(level, lands, at[0], at[1], 4, false);
            for (String name : e.getValue()) {
                ConfiguredFeature<?, ?> feature = configured.get(Noirm.id(name));
                helper.assertTrue(feature != null, "the feature noirm:" + name + " exists");
                int tries = 0;
                boolean built = false;
                while (!built && tries < 64) {
                    int x = p.minX() + 4 + (int) Math.floorMod(LandMap.mix(tries * 31L + name.hashCode()), p.width() - 8);
                    int z = p.minZ() + 4 + (int) Math.floorMod(LandMap.mix(tries * 17L - name.hashCode()), p.width() - 8);
                    built = LandSandbox.placeAt(level, lands, p, feature, x, z, SEED + tries);
                    tries++;
                }
                helper.assertTrue(built, name + " builds in " + biome.id + " (" + tries + " tries)");
                log.append(' ').append(name).append(':').append(tries);
            }
        }
        Noirm.LOGGER.info("Landmarks built (tries):{}", log);
        helper.succeed();
    }

    /** The landmark rule keeps a group's landmarks apart: never two in one cell, never in neighbouring chunks. */
    @GameTest(template = "empty", batch = "noirm_biome_features")
    public static void landmarksKeepTheirDistance(GameTestHelper helper) {
        LandmarkPlacement[] group = {new LandmarkPlacement(3, 501, 0, 2, 4, 1f), new LandmarkPlacement(3, 501, 2, 1, 4, 1f),
                new LandmarkPlacement(3, 501, 3, 1, 4, 1f)};
        boolean[][] taken = new boolean[150][150];
        int count = 0;
        for (int cx = 0; cx < 150; cx++) {
            for (int cz = 0; cz < 150; cz++) {
                int here = 0;
                for (LandmarkPlacement rule : group) {
                    here += rule.holds(cx, cz) ? 1 : 0;
                }
                helper.assertTrue(here <= 1, "one landmark at most per chunk");
                taken[cx][cz] = here == 1;
                count += here;
            }
        }
        for (int cx = 0; cx < 149; cx++) {
            for (int cz = 0; cz < 149; cz++) {
                if (taken[cx][cz]) {
                    helper.assertFalse(taken[cx + 1][cz] || taken[cx][cz + 1] || taken[cx + 1][cz + 1], "no landmarks in neighbouring chunks");
                }
            }
        }
        int cells = 50 * 50;
        helper.assertTrue(count == cells, "exactly one landmark per cell when the chances are 1: " + count + " of " + cells);
        // With a chance, about that share of cells build.
        LandmarkPlacement half = new LandmarkPlacement(2, 7, 0, 1, 1, 0.5f);
        int built = 0;
        for (int cx = 0; cx < 200; cx++) {
            for (int cz = 0; cz < 200; cz++) {
                built += half.holds(cx, cz) ? 1 : 0;
            }
        }
        helper.assertTrue(built > 100 * 100 * 0.42 && built < 100 * 100 * 0.58, "a chance of 0.5 builds in about half the cells: " + built);
        helper.succeed();
    }

    // ================================================================ walkable

    /** Every biome keeps most of its ground open to walk on, and Myoboku much more than before this pass. */
    @GameTest(template = "empty", batch = "noirm_biome_walk", timeoutTicks = 8000)
    public static void biomesLeaveOpenGround(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Lands lands = LandWorldgenGameTests.lands(level, SEED);
        StringBuilder log = new StringBuilder();
        for (LandBiome b : OURS) {
            int[] at = spot(lands, b, PATCH, false);
            helper.assertTrue(at != null, "found a patch of " + b.id);
            LandSandbox.Patch p = LandSandbox.generate(level, lands, at[0], at[1], PATCH, true);
            p.draw(Path.of("biome_maps", b.id.replace(':', '_') + ".png"));
            double open = openShare(p, b);
            log.append(String.format("\n  %-22s open %.3f  decoration %.1f ms/chunk  at %d,%d", b.id, open, p.decorationMs(), at[0] * 16, at[1] * 16));
            helper.assertTrue(!Double.isNaN(open), b.id + " patch has dry ground");
            helper.assertTrue(open >= (b == LandBiome.MYOBOKU ? MYOBOKU_OPEN_MIN : OPEN_MIN),
                    String.format("%s keeps open ground to walk on: %.3f", b.id, open));
        }
        // The Mist's coast: mangroves root in the shallows and old ruins stand in the water.
        int[] shore = spot(lands, LandBiome.MIST_ISLES, PATCH, true);
        LandSandbox.Patch p = LandSandbox.generate(level, lands, shore[0], shore[1], PATCH, true);
        p.draw(Path.of("biome_maps", "noirm_mist_shore.png"));
        int roots = 0, planks = 0;
        for (int x = p.minX(); x < p.minX() + p.width(); x++) {
            for (int z = p.minZ(); z < p.minZ() + p.width(); z++) {
                int g = p.ground[p.index(x, z)];
                for (int y = g - 2; y < g + 12; y++) {
                    var b = p.block(x, y, z);
                    roots += b.is(net.minecraft.world.level.block.Blocks.MANGROVE_ROOTS) ? 1 : 0;
                    planks += b.is(net.minecraft.world.level.block.Blocks.DARK_OAK_SLAB) || b.is(net.minecraft.world.level.block.Blocks.DARK_OAK_LOG)
                            || b.is(net.minecraft.world.level.block.Blocks.SPRUCE_FENCE) ? 1 : 0;
                }
            }
        }
        log.append(String.format("\n  mist shore: %d mangrove root blocks, %d ruin/dock blocks (posts, roof, rails; road bridges add rails too), at %d,%d", roots, planks, shore[0] * 16, shore[1] * 16));
        Noirm.LOGGER.info("Open ground per biome (seed {}):{}", SEED, log);
        helper.assertTrue(roots > 20, "mangroves root in the Mist's shallows: " + roots);
        helper.succeed();
    }

    /** Sandstorms blow now and then (about one five-minute spell in three), never all the time. */
    @GameTest(template = "empty", batch = "noirm_biome_features")
    public static void sandstormsComeAndGo(GameTestHelper helper) {
        int stormy = 0, spells = 300;
        for (int i = 0; i < spells; i++) {
            long middle = i * (long) com.noirm.world.lands.Sandstorm.SPELL + com.noirm.world.lands.Sandstorm.SPELL / 2;
            float s = com.noirm.world.lands.Sandstorm.strength(middle);
            helper.assertTrue(s == 0f || s == 1f, "a spell is calm or stormy in its middle");
            stormy += s > 0 ? 1 : 0;
            helper.assertTrue(com.noirm.world.lands.Sandstorm.strength(i * (long) com.noirm.world.lands.Sandstorm.SPELL) == 0f,
                    "storms rise from calm");
        }
        helper.assertTrue(stormy > spells * 0.2 && stormy < spells * 0.47, "about one spell in three is a storm: " + stormy);
        helper.succeed();
    }

    // ================================================================ the plan stays clear

    /** Nothing grows on the plan's roads or village grounds: the filter says no there, and a real road stays open. */
    @GameTest(template = "empty", batch = "noirm_biome_plan", timeoutTicks = 4000)
    public static void roadsAndVillagesStayClear(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Lands lands = LandWorldgenGameTests.lands(level, SEED);
        LandMap map = lands.map();
        LandPlan plan = map.planner().plan(LandMap.greatId(0, 0));
        Settlement town = plan.settlements.stream().filter(s -> s.role() == SettlementRole.TOWN).findFirst().orElseThrow();
        helper.assertFalse(ClearOfPlanFilter.clear(map, town.x(), town.z(), 8), "nothing grows in a town");
        helper.assertFalse(ClearOfPlanFilter.clear(map, plan.capital.x() + 100, plan.capital.z(), 8), "nor in the hidden village");
        // Find a stretch of road through wild land with landmarks, away from the settlements.
        Set<LandBiome> wild = Set.of(LandBiome.FIRE_FOREST, LandBiome.FIRE_GIANT_GROVE, LandBiome.EARTH_WASTES, LandBiome.WIND_CANYONS,
                LandBiome.WIND_DUNES, LandBiome.LIGHTNING_PEAKS, LandBiome.MYOBOKU, LandBiome.MIST_ISLES);
        int rx = 0, rz = 0;
        Road road = null;
        search:
        for (int gx = -1; gx <= 1; gx++) {
            for (int gz = -1; gz <= 1; gz++) {
                for (Road r : map.planner().plan(LandMap.greatId(gx, gz)).roads) {
                    for (int i = 0; i + 1 < r.xs.length; i++) {
                        int x = (r.xs[i] + r.xs[i + 1]) / 2, z = (r.zs[i] + r.zs[i + 1]) / 2;
                        LandMap.Column c = map.column(x, z);
                        if (wild.contains(LandBiome.surface(map, c)) && c.height > LandMap.SEA_LEVEL + 3 && clearOfPlaces(map, x, z, 60)) {
                            road = r;
                            rx = x;
                            rz = z;
                            break search;
                        }
                    }
                }
            }
        }
        helper.assertTrue(road != null, "found a road through the wild");
        helper.assertFalse(ClearOfPlanFilter.clear(map, rx, rz, 4), "nothing grows on the road");
        LandSandbox.Patch p = LandSandbox.generate(level, lands, (rx >> 4) - 2, (rz >> 4) - 2, 4, true);
        int onRoad = 0, blocked = 0;
        for (int x = p.minX(); x < p.minX() + p.width(); x++) {
            for (int z = p.minZ(); z < p.minZ() + p.width(); z++) {
                if (p.wet[p.index(x, z)] || road.distance(x + 0.5, z + 0.5) > road.width / 2.0 - 1 || !clearOfPlaces(map, x, z, 4)) {
                    continue;
                }
                onRoad++;
                blocked += p.open(x, z) ? 0 : 1;
            }
        }
        helper.assertTrue(onRoad > 30, "the patch holds a stretch of road: " + onRoad);
        helper.assertTrue(blocked <= onRoad / 50, "the road is open to walk along: " + blocked + " of " + onRoad + " blocked");
        helper.succeed();
    }

    private static boolean clearOfPlaces(LandMap map, int x, int z, int margin) {
        for (LandPlan plan : map.plansAround(x, z)) {
            for (Settlement s : plan.settlements) {
                if (s.distanceTo(x, z) <= s.role().flat + s.role().blend + margin) {
                    return false;
                }
            }
        }
        return true;
    }

    // ================================================================ cheap

    /**
     * The land features stay cheap: decoration costs at most 0.35 of the terrain's time. It was a quarter until
     * 0.61.0 made the terrain itself about 30 % cheaper; decoration costs what it did.
     */
    @GameTest(template = "empty", batch = "noirm_biome_speed", timeoutTicks = 4000)
    public static void landFeaturesStayCheap(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Lands lands = LandWorldgenGameTests.lands(level, SEED);
        LandSandbox.generate(level, lands, 300, 300, 2, true); // warm up
        double terrain = 0, decoration = 0;
        List<LandBiome> biomes = List.of(LandBiome.FIRE_GIANT_GROVE, LandBiome.FIRE_FOREST, LandBiome.EARTH_WASTES, LandBiome.MYOBOKU,
                LandBiome.WIND_DUNES);
        for (LandBiome b : biomes) {
            int[] at = spot(lands, b, 4, false);
            LandSandbox.Patch p = LandSandbox.generate(level, lands, at[0], at[1], 4, true);
            terrain += p.terrainMs();
            decoration += p.decorationMs();
        }
        int n = biomes.size();
        Noirm.LOGGER.info("Chunk generation: terrain {} ms/chunk, decoration {} ms/chunk (ratio {})", String.format("%.1f", terrain / n),
                String.format("%.1f", decoration / n), String.format("%.3f", decoration / terrain));
        helper.assertTrue(decoration < terrain * 0.35, String.format("decoration stays cheap: %.1f vs terrain %.1f", decoration / n, terrain / n));
        helper.succeed();
    }
}
