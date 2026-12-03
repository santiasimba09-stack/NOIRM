package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.registry.NoirmEntities;
import com.noirm.world.lands.BorderKind;
import com.noirm.world.lands.ElderSeatStructure;
import com.noirm.world.lands.LandBiome;
import com.noirm.world.lands.LandBiomeSource;
import com.noirm.world.lands.LandDensity;
import com.noirm.world.lands.LandKind;
import com.noirm.world.lands.LandMap;
import com.noirm.world.lands.LandPlan;
import com.noirm.world.lands.LandPlanner;
import com.noirm.world.lands.LandsChunkGenerator;
import com.noirm.world.lands.MyobokuToad;
import com.noirm.world.lands.PlannedPlacement;
import com.noirm.world.lands.Road;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;
import com.noirm.world.village.NinjaVillageStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The NOIRM world type (world wave 1, {@code docs/WAVE_WORLDGEN.md}). The test server's own world is a
 * plain one, so each test builds the NOIRM world's generator from the {@code noirm:noirm} preset for a
 * fixed seed and asks it directly: the land map, the plans, the biomes, the structure placements and
 * the terrain heights, all without generating a second world.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LandWorldgenGameTests {
    static final long SEED = 20261202L;

    private LandWorldgenGameTests() {}

    /** A NOIRM world's generator, terrain noise, structure state and land map for a seed. */
    record Lands(ChunkGenerator generator, RandomState random, ChunkGeneratorStructureState state, LandMap map, long seed) {}

    static Lands lands(ServerLevel level, long seed) {
        var access = level.registryAccess();
        WorldPreset preset = access.registryOrThrow(Registries.WORLD_PRESET).get(Noirm.id("noirm"));
        ChunkGenerator generator = preset.createWorldDimensions().dimensions().get(LevelStem.OVERWORLD).generator();
        RandomState random = RandomState.create(((NoiseBasedChunkGenerator) generator).generatorSettings().value(),
                access.lookupOrThrow(Registries.NOISE), seed);
        ChunkGeneratorStructureState state = generator.createState(access.lookupOrThrow(Registries.STRUCTURE_SET), random, seed);
        return new Lands(generator, random, state, LandDensity.mapOf(random), seed);
    }

    static Lands vanillaWorld(ServerLevel level, long seed) {
        var access = level.registryAccess();
        ChunkGenerator generator = access.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).createWorldDimensions()
                .dimensions().get(LevelStem.OVERWORLD).generator();
        RandomState random = RandomState.create(((NoiseBasedChunkGenerator) generator).generatorSettings().value(),
                access.lookupOrThrow(Registries.NOISE), seed);
        ChunkGeneratorStructureState state = generator.createState(access.lookupOrThrow(Registries.STRUCTURE_SET), random, seed);
        return new Lands(generator, random, state, null, seed);
    }

    static Structure.GenerationContext context(ServerLevel level, Lands lands, ChunkPos chunk, Structure structure) {
        return new Structure.GenerationContext(level.registryAccess(), lands.generator(), lands.generator().getBiomeSource(), lands.random(),
                level.getStructureManager(), lands.seed(), chunk, level, structure.biomes()::contains);
    }

    static StructureSet set(ServerLevel level, String ns, String path) {
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(new net.minecraft.resources.ResourceLocation(ns, path));
    }

    // ================================================================ the world type

    @GameTest(template = "empty", batch = "noirm_land_preset")
    public static void theNoirmWorldTypeIsTheDefault(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var presets = level.registryAccess().registryOrThrow(Registries.WORLD_PRESET);
        var holder = presets.getHolder(ResourceKey.create(Registries.WORLD_PRESET, Noirm.id("noirm")));
        helper.assertTrue(holder.isPresent(), "the noirm:noirm world preset exists");
        helper.assertTrue(holder.get().is(TagKey.create(Registries.WORLD_PRESET, new net.minecraft.resources.ResourceLocation("normal"))),
                "it's listed on the Create World screen (the minecraft:normal tag)");
        helper.assertTrue(presets.getHolder(WorldPresets.NORMAL).isPresent() && presets.getHolder(WorldPresets.AMPLIFIED).isPresent(),
                "the vanilla types are still there");
        helper.assertTrue(NoirmConfig.NOIRM_WORLD_DEFAULT.get(), "Create World starts on it by default (world.noirmWorldDefault)");
        Lands lands = lands(level, SEED);
        helper.assertTrue(lands.generator() instanceof LandsChunkGenerator && lands.generator().getBiomeSource() instanceof LandBiomeSource,
                "its overworld uses the land generator and biomes");
        helper.assertTrue(lands.map() != null, "and its terrain noise carries a land map");
        helper.assertTrue(LandDensity.mapOf(level.getChunkSource().randomState()) == null, "a plain world has no land map");
        helper.succeed();
    }

    // ================================================================ the land map

    @GameTest(template = "empty", batch = "noirm_land_map", timeoutTicks = 400)
    public static void theLandMapIsTheSameForTheSameSeed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LandMap a = lands(level, SEED).map(), b = lands(level, SEED).map(), other = lands(level, SEED + 1).map();
        helper.assertTrue(a.seed() == b.seed(), "the same world seed gives the same land seed");
        helper.assertTrue(a.seed() != other.seed(), "another world seed gives other lands");
        LandMap fresh = new LandMap(a.seed());
        for (int i = 0; i < 300; i++) {
            int x = (i * 7919) % 30000 - 15000, z = (i * 104729) % 30000 - 15000;
            LandMap.Column c1 = a.column(x, z), c2 = fresh.column(x, z);
            helper.assertTrue(c1.land == c2.land && c1.kind == c2.kind && Math.abs(c1.height - c2.height) < 1e-9,
                    "column " + x + ", " + z + " is the same in a second map from the same seed");
        }
        for (int gx = -2; gx <= 2; gx++) {
            Settlement s1 = a.planner().capital(LandMap.greatId(gx, 1)), s2 = fresh.planner().capital(LandMap.greatId(gx, 1));
            helper.assertTrue(s1.equals(s2), "the same hidden village: " + s1 + " vs " + s2);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_land_map", timeoutTicks = 400)
    public static void everyGreatLandHasAKindAndBorders(GameTestHelper helper) {
        LandMap map = lands(helper.getLevel(), SEED).map();
        Set<LandKind> kinds = EnumSet.noneOf(LandKind.class);
        for (int gx = -3; gx <= 3; gx++) {
            for (int gz = -3; gz <= 3; gz++) {
                LandKind k = map.kindOf(gx, gz);
                helper.assertTrue(k.great(), "land " + gx + ", " + gz + " has a great kind");
                kinds.add(k);
                for (int i = -1; i <= 1; i++) {
                    for (int j = -1; j <= 1; j++) {
                        if ((i != 0 || j != 0) && map.kindOf(gx + i, gz + j) == k) {
                            helper.fail("lands " + gx + ", " + gz + " and their neighbour share the kind " + k);
                        }
                    }
                }
            }
        }
        helper.assertTrue(kinds.size() == 5, "all five kinds appear: " + kinds);
        // Walk across the map: borders of each kind, neutral lands, and the border features in the ground.
        Set<BorderKind> borders = EnumSet.noneOf(BorderKind.class);
        int ridges = 0, rivers = 0, seas = 0, neutral = 0;
        for (int x = -16000; x <= 16000; x += 64) {
            for (int z = -16000; z <= 16000; z += 256) {
                LandMap.Column c = map.column(x, z);
                if (c.neutral()) {
                    neutral++;
                    continue;
                }
                if (c.edge < 20) {
                    borders.add(c.border);
                }
                ridges += c.has(LandMap.RIDGE) ? 1 : 0;
                rivers += c.has(LandMap.RIVER) && c.edge < 30 ? 1 : 0;
                seas += c.has(LandMap.SEA) ? 1 : 0;
            }
        }
        helper.assertTrue(borders.size() == 3, "mountain, river and sea borders all appear: " + borders);
        helper.assertTrue(ridges > 20 && rivers > 3 && seas > 20, "and they shape the ground: ridges " + ridges + ", border rivers " + rivers
                + ", seas " + seas);
        helper.assertTrue(neutral > 100, "neutral lands lie between the great ones: " + neutral);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_land_map", timeoutTicks = 400)
    public static void ourBiomesDominateWithSomeVanilla(GameTestHelper helper) {
        Lands lands = lands(helper.getLevel(), SEED);
        LandBiomeSource source = (LandBiomeSource) lands.generator().getBiomeSource();
        int ours = 0, total = 0;
        Set<String> seen = new HashSet<>();
        for (int x = -12000; x <= 12000; x += 96) {
            for (int z = -12000; z <= 12000; z += 384) {
                Holder<Biome> b = source.getNoiseBiome(x >> 2, 80 >> 2, z >> 2, lands.random().sampler());
                String id = b.unwrapKey().orElseThrow().location().toString();
                seen.add(id);
                total++;
                ours += id.startsWith("noirm:") ? 1 : 0;
            }
        }
        helper.assertTrue(ours > total * 0.6, "our biomes cover most of the world: " + ours + " of " + total);
        helper.assertTrue(ours < total, "some vanilla biomes are blended in");
        for (LandBiome b : LandBiome.values()) {
            if (b.ours() && b != LandBiome.MYOBOKU) {
                helper.assertTrue(seen.contains(b.id), "biome " + b.id + " appears");
            }
        }
        helper.succeed();
    }

    // ================================================================ settlements

    @GameTest(template = "empty", batch = "noirm_land_villages", timeoutTicks = 600)
    public static void eachGreatLandHasOneHiddenVillageAtAGoodSite(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Lands lands = lands(level, SEED);
        LandMap map = lands.map();
        for (int gx = -2; gx <= 1; gx++) {
            for (int gz = -2; gz <= 1; gz++) {
                long land = LandMap.greatId(gx, gz);
                LandPlan plan = map.planner().plan(land);
                Settlement capital = plan.capital;
                helper.assertTrue(plan.count(SettlementRole.CAPITAL) == 1, "land " + gx + ", " + gz + " has exactly one hidden village");
                LandMap.Column base = map.base(capital.x(), capital.z());
                helper.assertTrue(base.land == land && base.edge >= 650, "its hidden village is in the land, far from its borders: edge " + base.edge);
                helper.assertTrue(capital.y() >= 66 && capital.y() <= 150, "on dry ground: y " + capital.y());
                helper.assertTrue(capital.kind() == map.kindOf(gx, gz), "in its land's look");
                // The ground under it is levelled to its height, out to its edge.
                for (int k = 0; k < 8; k++) {
                    double a = k * Math.PI / 4;
                    int x = capital.x() + (int) (250 * Math.cos(a)), z = capital.z() + (int) (250 * Math.sin(a));
                    helper.assertTrue(Math.abs(map.column(x, z).height - capital.y()) < 0.01, "the site is level 250 blocks out");
                }
                int ground = lands.generator().getBaseHeight(capital.x() + 40, capital.z() - 30, Heightmap.Types.WORLD_SURFACE_WG, level,
                        lands.random());
                helper.assertTrue(Math.abs(ground - capital.y()) <= 4, "and the real terrain follows: ground " + ground + " for a site at " + capital.y());
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_land_villages", timeoutTicks = 600)
    public static void plannedPlacementsBuildWhereThePlanSays(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Lands lands = lands(level, SEED);
        Settlement capital = lands.map().planner().capital(LandMap.greatId(0, 0));
        StructurePlacement capitals = set(level, "noirm", "land_capitals").placement();
        helper.assertTrue(capitals instanceof PlannedPlacement, "the hidden villages use the planned placement");
        helper.assertTrue(capitals.isStructureChunk(lands.state(), capital.chunkX(), capital.chunkZ()), "a hidden village is placed at its planned chunk");
        helper.assertFalse(capitals.isStructureChunk(lands.state(), capital.chunkX() + 1, capital.chunkZ()), "and not next to it");
        ChunkPos located = ((RandomSpreadStructurePlacement) capitals).getPotentialStructureChunk(lands.seed(), capital.chunkX(), capital.chunkZ());
        helper.assertTrue(located.x == capital.chunkX() && located.z == capital.chunkZ(), "/locate finds it in its square: " + located);
        // The structure builds the planned village: the plan's height, the land's look.
        Structure structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(Noirm.id("land_capital"));
        NinjaVillageStructure village = (NinjaVillageStructure) structure;
        var site = village.site(context(level, lands, new ChunkPos(capital.chunkX(), capital.chunkZ()), structure)).orElseThrow();
        helper.assertTrue(site.origin().equals(new BlockPos(capital.x(), capital.y(), capital.z())), "built at the planned spot: " + site.origin());
        helper.assertTrue(site.palette() == capital.kind().palette(), "in the land's look: " + site.palette());
        // Wards: the hidden village's edge chunks are placed through the planned anchors.
        StructurePlacement wards = set(level, "noirm", "land_capital_wards").placement();
        helper.assertTrue(wards.isStructureChunk(lands.state(), capital.chunkX() + 10, capital.chunkZ()), "its wards cover the village");
        // A plain world never places a planned settlement.
        ChunkGeneratorStructureState plain = vanillaWorld(level, SEED + 7).state();
        helper.assertFalse(capitals.isStructureChunk(plain, capital.chunkX(), capital.chunkZ()), "a plain world has no plan");
        helper.succeed();
    }

    /**
     * Towns and outposts are much more frequent than in a plain world: over the same 6,000-block square,
     * the NOIRM plan's towns and outposts against the old scattered ones whose sites pass the survey.
     */
    @GameTest(template = "empty", batch = "noirm_land_frequency", timeoutTicks = 2400)
    public static void townsAndOutpostsAreMuchMoreFrequent(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int half = 3000;
        Lands lands = lands(level, SEED);
        Set<Settlement> planned = new HashSet<>();
        for (int x = -half; x <= half; x += 500) {
            for (int z = -half; z <= half; z += 500) {
                for (LandPlan p : lands.map().plansAround(x, z)) {
                    for (Settlement s : p.settlements) {
                        if (Math.abs(s.x()) <= half && Math.abs(s.z()) <= half
                                && (s.role() == SettlementRole.TOWN || s.role() == SettlementRole.OUTPOST || s.role() == SettlementRole.CHECKPOINT)) {
                            planned.add(s);
                        }
                    }
                }
            }
        }
        Lands old = vanillaWorld(level, SEED);
        int before = 0;
        for (String setName : List.of("ninja_towns", "ninja_settlements")) {
            StructureSet set = set(level, "noirm", setName);
            RandomSpreadStructurePlacement spread = (RandomSpreadStructurePlacement) set.placement();
            Structure structure = set.structures().get(0).structure().value();
            int cells = (half >> 4) / spread.spacing() + 1;
            for (int i = -cells; i <= cells; i++) {
                for (int j = -cells; j <= cells; j++) {
                    ChunkPos c = spread.getPotentialStructureChunk(old.seed(), i * spread.spacing(), j * spread.spacing());
                    if (Math.abs(c.getMiddleBlockX()) > half || Math.abs(c.getMiddleBlockZ()) > half
                            || !spread.isStructureChunk(old.state(), c.x, c.z)) {
                        continue;
                    }
                    if (structure.findValidGenerationPoint(context(level, old, c, structure)).isPresent()) {
                        before++;
                    }
                }
            }
        }
        Noirm.LOGGER.info("Towns and outposts in a 6,000-block square: {} planned (NOIRM world) vs {} (plain world)", planned.size(), before);
        helper.assertTrue(planned.size() >= 2 * Math.max(1, before), "at least twice as many: " + planned.size() + " vs " + before);
        helper.succeed();
    }

    // ================================================================ roads

    @GameTest(template = "empty", batch = "noirm_land_roads", timeoutTicks = 600)
    public static void roadsConnectTheSettlements(GameTestHelper helper) {
        LandMap map = lands(helper.getLevel(), SEED).map();
        for (int gx = -2; gx <= 1; gx++) {
            for (int gz = -2; gz <= 1; gz++) {
                LandPlan plan = map.planner().plan(LandMap.greatId(gx, gz));
                Set<Settlement> reached = new HashSet<>();
                ArrayDeque<Settlement> todo = new ArrayDeque<>(List.of(plan.capital));
                while (!todo.isEmpty()) {
                    Settlement s = todo.poll();
                    if (!reached.add(s)) {
                        continue;
                    }
                    for (Road r : plan.roads) {
                        if (r.from == s && plan.settlements.contains(r.to)) {
                            todo.add(r.to);
                        } else if (r.to == s && plan.settlements.contains(r.from)) {
                            todo.add(r.from);
                        }
                    }
                }
                helper.assertTrue(reached.containsAll(plan.settlements), "every place in land " + gx + ", " + gz + " is on the road network: "
                        + reached.size() + " of " + plan.settlements.size());
                for (Road r : plan.roads) {
                    helper.assertTrue(r.xs[0] == r.from.x() && r.zs[0] == r.from.z() && r.xs[r.xs.length - 1] == r.to.x()
                            && r.zs[r.zs.length - 1] == r.to.z(), "a road runs from one place to the other");
                }
            }
        }
        // Lands are joined at their borders: two checkpoints and the road between them.
        int crossings = 0;
        for (int gx = -2; gx <= 1; gx++) {
            long a = LandMap.greatId(gx, 0), b = LandMap.greatId(gx + 1, 0);
            LandPlanner.Crossing c = map.planner().crossing(a, b);
            if (c == null) {
                continue;
            }
            crossings++;
            LandPlan owner = map.planner().plan(Math.min(a, b));
            boolean joined = owner.roads.stream().anyMatch(r -> r.from.role() == SettlementRole.CHECKPOINT && r.to.role() == SettlementRole.CHECKPOINT
                    && r.distance(c.x(), c.z()) < 40);
            helper.assertTrue(joined, "a road crosses the border between " + gx + " and " + (gx + 1) + " between two checkpoints");
        }
        helper.assertTrue(crossings > 0, "neighbouring lands have border crossings");
        helper.succeed();
    }

    // ================================================================ Mount Myoboku

    @GameTest(template = "empty", batch = "noirm_land_myoboku", timeoutTicks = 600)
    public static void mountMyobokuGeneratesWithItsFeatures(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Lands lands = lands(level, SEED);
        LandMap map = lands.map();
        LandPlan found = null;
        int regions = 0;
        for (int gx = -4; gx <= 3; gx++) {
            for (int gz = -4; gz <= 3; gz++) {
                LandPlan p = map.planner().plan(LandMap.greatId(gx, gz));
                if (p.myoboku != null) {
                    regions++;
                    found = found == null ? p : found;
                }
            }
        }
        helper.assertTrue(regions >= 3 && regions <= 40, "rare but several Myoboku regions in 64 lands: " + regions);
        LandPlan.Myoboku m = found.myoboku;
        Settlement elders = found.settlements.stream().filter(s -> s.role() == SettlementRole.ELDERS).findFirst().orElseThrow();
        helper.assertTrue(elders.x() == m.x() && elders.z() == m.z(), "the elders' seat is in its middle");
        LandBiomeSource source = (LandBiomeSource) lands.generator().getBiomeSource();
        Holder<Biome> myoboku = source.biome(LandBiome.MYOBOKU);
        int inside = 0, lakes = 0, samples = 0;
        for (int dx = -m.radius() + 40; dx < m.radius() - 40; dx += 24) {
            for (int dz = -m.radius() + 40; dz < m.radius() - 40; dz += 24) {
                if (dx * dx + dz * dz > (m.radius() - 120) * (m.radius() - 120)) {
                    continue;
                }
                samples++;
                LandMap.Column c = map.column(m.x() + dx, m.z() + dz);
                inside += source.getNoiseBiome((m.x() + dx) >> 2, 18, (m.z() + dz) >> 2, lands.random().sampler()) == myoboku ? 1 : 0;
                lakes += c.has(LandMap.LAKE) ? 1 : 0;
            }
        }
        helper.assertTrue(inside > samples * 0.95, "the region is the Myoboku biome: " + inside + " of " + samples);
        helper.assertTrue(lakes > samples * 0.05, "with big lakes: " + lakes + " of " + samples);
        // Its features and its toads.
        var features = myoboku.value().getGenerationSettings().features().stream().flatMap(set -> set.stream())
                .map(h -> h.unwrapKey().map(k -> k.location().toString()).orElse("")).toList();
        for (String f : List.of("noirm:horn_pillar", "noirm:giant_leaf_plant", "noirm:giant_mushroom")) {
            helper.assertTrue(features.contains(f), "Myoboku grows " + f);
        }
        var toads = myoboku.value().getMobSettings().getMobs(net.minecraft.world.entity.MobCategory.CREATURE).unwrap();
        helper.assertTrue(toads.size() == 1 && toads.get(0).type == NoirmEntities.MYOBOKU_TOAD.get(), "its only creatures are the toads");
        helper.assertTrue(myoboku.value().getMobSettings().getCreatureProbability() < 0.05f, "and they're very rare");
        // The elders' seat structure is placed there.
        Structure seat = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(Noirm.id("myoboku_elders"));
        helper.assertTrue(seat instanceof ElderSeatStructure, "the elders' seat structure exists");
        ChunkPos chunk = new ChunkPos(elders.chunkX(), elders.chunkZ());
        helper.assertTrue(seat.findValidGenerationPoint(context(level, lands, chunk, seat)).isPresent(), "and stands at the elders' spot");
        helper.assertTrue(set(level, "noirm", "myoboku_elders").placement().isStructureChunk(lands.state(), chunk.x, chunk.z),
                "placed by the plan");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_land_toad", timeoutTicks = 200)
    public static void aMyobokuToadHopsAbout(GameTestHelper helper) {
        MyobokuToad toad = helper.spawn(NoirmEntities.MYOBOKU_TOAD.get(), 1, 2, 1);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(toad.isAlive() && toad.getMaxHealth() >= 20, "the toad lives and is sturdy");
            toad.discard();
            helper.succeed();
        });
    }

    // ================================================================ vanilla structures

    @GameTest(template = "empty", batch = "noirm_land_vanilla", timeoutTicks = 1200)
    public static void strongholdsStayAndVanillaVillagesGo(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Lands lands = lands(level, SEED);
        Set<String> sets = new HashSet<>();
        for (Holder<StructureSet> h : lands.state().possibleStructureSets()) {
            sets.add(h.unwrapKey().orElseThrow().location().toString());
        }
        for (String keep : List.of("minecraft:strongholds", "minecraft:mineshafts", "noirm:land_capitals", "noirm:land_towns", "noirm:land_outposts",
                "noirm:land_checkpoints", "noirm:myoboku_elders", "noirm:land_capital_wards")) {
            helper.assertTrue(sets.contains(keep), "the NOIRM world keeps " + keep);
        }
        for (String gone : List.of("minecraft:villages", "noirm:hidden_villages", "noirm:ninja_towns", "noirm:ninja_settlements")) {
            helper.assertFalse(sets.contains(gone), "the NOIRM world leaves out " + gone);
        }
        StructureSet strongholds = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(new net.minecraft.resources.ResourceLocation("strongholds"));
        lands.state().ensureStructuresGenerated();
        List<ChunkPos> rings = lands.state().getRingPositionsFor((ConcentricRingsStructurePlacement) strongholds.placement());
        helper.assertTrue(rings != null && rings.size() >= 100, "strongholds are laid out: " + (rings == null ? 0 : rings.size()));
        Structure stronghold = strongholds.structures().get(0).structure().value();
        ChunkPos first = rings.get(0);
        helper.assertTrue(stronghold.biomes().contains(lands.generator().getBiomeSource().getNoiseBiome(first.getMiddleBlockX() >> 2, 0,
                first.getMiddleBlockZ() >> 2, lands.random().sampler())), "and can generate where they're laid out");
        helper.succeed();
    }

    // ================================================================ speed

    /** Logs how long the terrain takes per column in the NOIRM world and a plain one (the noise only). */
    @GameTest(template = "empty", batch = "noirm_land_speed", timeoutTicks = 1200)
    public static void landTerrainIsQuick(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Lands ours = lands(level, SEED + 99), plain = vanillaWorld(level, SEED + 99);
        ours.map().planner().plan(LandMap.greatId(3, 3)); // warm up the classes
        long[] times = new long[2];
        Lands[] both = {plain, ours};
        for (int k = 0; k < 2; k++) {
            long start = System.nanoTime();
            for (int i = 0; i < 400; i++) {
                int x = 12000 + (i % 20) * 53, z = 12000 + (i / 20) * 53;
                both[k].generator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, both[k].random());
            }
            times[k] = System.nanoTime() - start;
        }
        Noirm.LOGGER.info("Terrain columns: plain world {} us each, NOIRM world {} us each (first visit, plans included)",
                times[0] / 400 / 1000, times[1] / 400 / 1000);
        helper.assertTrue(times[1] < times[0] * 4, "the NOIRM terrain is no more than a few times the plain one's cost");
        helper.succeed();
    }
}
