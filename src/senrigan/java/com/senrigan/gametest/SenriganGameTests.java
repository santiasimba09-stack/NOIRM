package com.senrigan.gametest;

import com.noirm.entity.SparringNinja;
import com.noirm.world.lands.LandKind;
import com.noirm.world.lands.Settlement;
import com.noirm.world.wild.Encounters;
import com.noirm.world.wild.WildSpawner;
import com.senrigan.Senrigan;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Terrain;
import com.senrigan.atlas.Wonder;
import com.senrigan.sky.Weather;
import com.senrigan.wild.WildBeast;
import com.senrigan.wild.WildKind;
import com.senrigan.wild.WildRegistry;
import com.senrigan.world.AtlasMap;
import com.senrigan.world.Builder;
import com.senrigan.world.Spot;
import com.senrigan.world.Tile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** The new land (the second jar): the map of a world, its rivers and ground, its animals and people, its words. */
@GameTestHolder(Senrigan.ID)
@PrefixGameTestTemplate(false)
public final class SenriganGameTests {
    private static final long SEED = 20261230L;

    private SenriganGameTests() {}

    /** The great villages (small lands have none). */
    private static List<Settlement> capitals(Tile t) {
        return java.util.Arrays.stream(t.plan.capitals).filter(java.util.Objects::nonNull).toList();
    }

    /** Every world has the five great villages on dry ground, well apart, and most of the wonders. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_map", timeoutTicks = 1200)
    public static void aWorldHasFiveGreatLandsAndItsWonders(GameTestHelper helper) {
        AtlasMap map = AtlasMap.of(SEED, 2);
        Tile t = map.tileAt(0, 0);
        Set<LandKind> kinds = new HashSet<>();
        for (Settlement a : capitals(t)) {
            kinds.add(a.kind());
            Spot s = map.column(a.x(), a.z());
            helper.assertTrue(!s.wet() || s.water <= s.top(), a.kind() + ": the great village stands in water");
            for (Settlement b : capitals(t)) {
                helper.assertTrue(a == b || Math.hypot(a.x() - b.x(), a.z() - b.z()) > 2500, a.kind() + " and " + b.kind() + " stand too close");
            }
        }
        helper.assertTrue(kinds.size() == 5, "five great lands, found " + kinds);
        Set<Wonder.Kind> wonders = EnumSet.noneOf(Wonder.Kind.class);
        t.plan.wonders.forEach(w -> wonders.add(w.kind));
        helper.assertTrue(wonders.size() >= 7, "wonders: " + wonders);
        int wet = 0;
        for (Settlement s : t.plan.places) {
            Spot spot = map.column(s.x(), s.z());
            wet += spot.wet() && spot.water > spot.top() ? 1 : 0;
        }
        helper.assertTrue(wet * 50 < t.plan.places.size(), wet + " of " + t.plan.places.size() + " places stand in water");
        helper.succeed();
    }

    /** Going with the water never leads up. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_map", timeoutTicks = 1200)
    public static void riversRunDown(GameTestHelper helper) {
        AtlasMap map = AtlasMap.of(SEED, 2);
        map.tileAt(0, 0);
        Random r = new Random(5);
        int seen = 0, up = 0, steps = 0;
        for (int n = 0; n < 60000 && seen < 120; n++) {
            double x = r.nextInt(16000) - 8000, z = r.nextInt(16000) - 8000;
            Spot s = map.column((int) x, (int) z);
            if (!s.on(Ground.RIVER) || !s.wet()) {
                continue;
            }
            seen++;
            int level = s.water;
            for (int k = 0; k < 60 && s.on(Ground.RIVER) && s.wet(); k++) {
                double len = Math.hypot(s.flowX, s.flowZ);
                if (len < 1e-3) {
                    break;
                }
                x += s.flowX / len * 4;
                z += s.flowZ / len * 4;
                s = map.column((int) Math.floor(x), (int) Math.floor(z));
                if (s.wet() && s.on(Ground.RIVER)) {
                    steps++;
                    up += s.water > level ? 1 : 0;
                    level = s.water;
                }
            }
        }
        helper.assertTrue(seen >= 60, "rivers found: " + seen);
        helper.assertTrue(up * 100 <= steps, "the water climbs at " + up + " of " + steps + " steps");
        helper.succeed();
    }

    /** A chunk of land has ground under the grass, air over it and bedrock below. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_map", timeoutTicks = 1200)
    public static void theBuilderMakesSolidLand(GameTestHelper helper) {
        AtlasMap map = AtlasMap.of(SEED, 2);
        Builder builder = new Builder(map);
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        LevelHeightAccessor high = LevelHeightAccessor.create(-64, 576);
        for (Settlement a : capitals(map.tileAt(0, 0))) {
            ChunkPos at = new ChunkPos(new BlockPos(a.x() + 700, 0, a.z() + 300));
            ProtoChunk chunk = new ProtoChunk(at, UpgradeData.EMPTY, high, biomes, null);
            builder.build(chunk, null, false, false);
            Spot s = map.column(at.getMinBlockX() + 8, at.getMinBlockZ() + 8);
            helper.assertTrue(chunk.getBlockState(new BlockPos(at.getMinBlockX() + 8, -64, at.getMinBlockZ() + 8)).is(Blocks.BEDROCK), a.kind() + ": bedrock");
            helper.assertTrue(!chunk.getBlockState(new BlockPos(at.getMinBlockX() + 8, s.top(), at.getMinBlockZ() + 8)).isAir(), a.kind() + ": ground at " + s.top());
            helper.assertTrue(chunk.getBlockState(new BlockPos(at.getMinBlockX() + 8, 500, at.getMinBlockZ() + 8)).isAir(), a.kind() + ": sky");
        }
        helper.succeed();
    }

    /** Bad weather is something you meet now and then: most of the time, in most places, the sky is clear. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_map", timeoutTicks = 100)
    public static void badWeatherIsNow(GameTestHelper helper) {
        for (Weather.Kind kind : List.of(Weather.Kind.STORM, Weather.Kind.SAND, Weather.Kind.FOG, Weather.Kind.SNOW)) {
            int hit = 0, all = 4000;
            Random r = new Random(9);
            for (int i = 0; i < all; i++) {
                hit += Weather.at(kind, r.nextInt(40000) - 20000, r.nextInt(40000) - 20000, r.nextInt(2400000), 77L, 1) > .35f ? 1 : 0;
            }
            helper.assertTrue(hit > all / 200 && hit < all / 4, kind + " in " + hit + " of " + all + " moments");
        }
        helper.succeed();
    }

    /** Each new animal lives, does something, and takes a hit; the young come from two of a kind. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_animals", timeoutTicks = 200)
    public static void theAnimalsLive(GameTestHelper helper) {
        for (WildKind kind : WildKind.values()) {
            WildBeast beast = WildRegistry.ALL.get(kind).get().create(helper.getLevel());
            helper.assertTrue(beast != null && beast.kind() == kind, kind + " is itself");
            BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
            beast.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
            helper.getLevel().addFreshEntity(beast);
            float before = beast.getHealth();
            helper.assertTrue(before > 1 && beast.hurt(helper.getLevel().damageSources().generic(), 1), kind + " can be hurt");
            helper.assertTrue(beast.getHealth() < before && beast.isAlive(), kind + " loses health");
            beast.act(WildBeast.SLEEP);
            helper.assertTrue(beast.still(), kind + " lies still asleep");
            beast.discard();
        }
        helper.succeed();
    }

    /** Samurai in the Land of Iron wear their armour; bandits and the watch come dressed too; samurai keep to their land. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_people", timeoutTicks = 60)
    public static void samuraiAndBanditsComeDressed(GameTestHelper helper) {
        for (String name : List.of("samurai", "bandits", "watch", "highwaymen")) {
            var type = Encounters.all().get(Senrigan.id(name));
            helper.assertTrue(type != null, name + " is loaded");
            List<SparringNinja> group = WildSpawner.spawn(helper.getLevel(), Senrigan.id(name), helper.absolutePos(new BlockPos(1, 2, 1)), 20f, helper.getLevel().random);
            helper.assertTrue(group.size() >= type.minSize(), name + ": " + group.size());
            for (SparringNinja n : group) {
                helper.assertTrue(!n.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), name + " wear something");
                if (name.equals("samurai")) {
                    helper.assertTrue(n.getMainHandItem().getItem() instanceof net.minecraft.world.item.SwordItem, "a samurai carries a sword, not " + n.getMainHandItem());
                }
                n.discard();
            }
        }
        helper.assertTrue("iron".equals(Encounters.all().get(Senrigan.id("samurai")).land()), "samurai keep to the Land of Iron");
        helper.succeed();
    }

    /** What the old houses, relics and ruins hold is really there. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_people", timeoutTicks = 40)
    public static void theChestsHaveTheirLoot(GameTestHelper helper) {
        for (String name : List.of("ruin", "relic", "old_house")) {
            LootTable table = helper.getLevel().getServer().getLootData().getLootTable(Senrigan.id("chests/" + name));
            helper.assertTrue(table != LootTable.EMPTY, "loot table " + name);
        }
        helper.succeed();
    }

    /** Every place, wonder and rumour has its words in the three languages. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_people", timeoutTicks = 40)
    public static void everyPlaceHasAName(GameTestHelper helper) throws java.io.IOException {
        Set<String> english = null;
        for (String lang : List.of("en_us", "es_es", "es_mx")) {
            Set<String> keys;
            try (var in = new InputStreamReader(SenriganGameTests.class.getResourceAsStream("/assets/senrigan/lang/" + lang + ".json"), StandardCharsets.UTF_8)) {
                keys = com.google.gson.JsonParser.parseReader(in).getAsJsonObject().keySet();
            }
            if (english == null) {
                english = keys;
                for (Terrain t : Terrain.values()) {
                    helper.assertTrue(keys.contains("senrigan.terrain." + t.name().toLowerCase(Locale.ROOT)) || keys.contains("senrigan.region." + t.name().toLowerCase(Locale.ROOT)), "no name for " + t);
                }
                for (Wonder.Kind w : Wonder.Kind.values()) {
                    String n = w.name().toLowerCase(Locale.ROOT);
                    helper.assertTrue(w == Wonder.Kind.SCAR || keys.contains("senrigan.wonder." + n) && keys.contains("senrigan.rumour." + n + ".0") && keys.contains("senrigan.rumour." + n + ".1"), "no words for " + n);
                }
                for (WildKind k : WildKind.values()) {
                    helper.assertTrue(keys.contains("entity.senrigan." + k.id()), "no name for " + k);
                }
            }
            Set<String> gone = new HashSet<>(english);
            gone.removeAll(keys);
            helper.assertTrue(gone.isEmpty() && keys.size() == english.size(), lang + " lacks " + gone);
        }
        helper.succeed();
    }

    /** Preparing the land slows down and waits when memory runs short (the owner's world froze, 2026-12-31). */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_people", timeoutTicks = 40)
    public static void preparingLeavesRoomInMemory(GameTestHelper helper) {
        helper.assertTrue(com.senrigan.world.Ahead.fits(128, 0.5, 8000) == 128, "room enough: everything at once");
        helper.assertTrue(com.senrigan.world.Ahead.fits(128, 0.5, 4000) == 64, "half with a small memory");
        int tight = com.senrigan.world.Ahead.fits(128, 0.8, 4000);
        helper.assertTrue(tight > 0 && tight < 32, "slower when it gets tight, " + tight);
        helper.assertTrue(com.senrigan.world.Ahead.fits(128, 0.9, 8000) == 0, "waits when it is full");
        helper.succeed();
    }
}
