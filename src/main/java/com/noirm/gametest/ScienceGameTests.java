package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import com.noirm.economy.Shop;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.pills.Grade;
import com.noirm.pills.PillEffects;
import com.noirm.pills.PillItems;
import com.noirm.pills.PillRegistry;
import com.noirm.player.ShinobiData;
import com.noirm.prosthetic.BodyTech;
import com.noirm.prosthetic.ToolBench;
import com.noirm.registry.NoirmEntities;
import com.noirm.science.ChakraGauge;
import com.noirm.science.DrugNotesItem;
import com.noirm.science.Drugs;
import com.noirm.science.InnerWorlds;
import com.noirm.science.LabRecipes;
import com.noirm.science.Machines;
import com.noirm.science.PotentialScan;
import com.noirm.science.Science;
import com.noirm.science.ScienceData;
import com.noirm.science.ScienceLoot;
import com.noirm.science.ScienceShop;
import com.noirm.science.SimArena;
import com.noirm.science.SimRecords;
import com.noirm.science.Simulator;
import com.noirm.science.TechAge;
import com.noirm.science.TechViews;
import com.noirm.science.TrainingDart;
import com.noirm.science.TrainingGear;
import com.noirm.training.Supplementary;
import com.noirm.training.TrainingSystem;
import com.noirm.training.WeightedTraining;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Science that trains (docs/WAVE_SCIENCE.md, 0.41.0): gauge, scan, simulator, training gear, drugs, machines, views. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ScienceGameTests {
    private static final String BATCH = "noirm_science";
    private static final List<String> DRUGS = List.of("muscle_stimulant", "adrenal_booster", "chakra_expander", "clarity_drops", "nerve_tonic",
            "pain_dampener", "neural_accelerator", "overdrive_serum");

    private ScienceGameTests() {}

    private static ServerPlayer player(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setGameMode(GameType.SURVIVAL);
        ShinobiData data = ProgressGameTests.data(player);
        data.talents().set(List.of());
        return player;
    }

    private static SparringNinja ninja(GameTestHelper helper, float x, float z) {
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.joinClan(TestClans.PLAIN);
        return ninja;
    }

    private static boolean hasKey(PotentialScan.Result r, String key) {
        return r.lines().stream().anyMatch(l -> l.text().getContents() instanceof TranslatableContents tc && tc.getKey().equals(key));
    }

    private static int count(ServerPlayer player, Item item) {
        return BodyTech.count(player, item);
    }

    // ================================================================ tech age and shops

    /** The tech age is rolled from the seed (the same seed, the same age); the command's setter wins; shops follow it. */
    @GameTest(template = "empty", batch = "noirm_science_age")
    public static void theTechAgeRollsFromTheSeedAndShopsFollowIt(GameTestHelper helper) {
        helper.assertTrue(TechAge.roll(42L).equals(TechAge.roll(42L)), "the same seed rolls the same age");
        int modern = 0;
        for (long seed = 0; seed < 400; seed++) {
            modern += TechAge.MODERN.key().equals(TechAge.roll(seed * 7919L)) ? 1 : 0;
        }
        helper.assertTrue(modern > 400 * 0.25 && modern < 400 * 0.55, "about 40% of worlds are modern: " + modern + "/400");
        var server = helper.getLevel().getServer();
        TechAge before = TechAge.of(server);
        try {
            BlockPos home = helper.absolutePos(new BlockPos(1, 1, 1));
            VillageMerchant store = NoirmEntities.VILLAGE_MERCHANT.get().create(helper.getLevel());
            store.setup(VillageMerchant.Role.MERCHANT, VillageMerchant.SHOP_GENERAL, home, home, 4);
            VillageMerchant smith = NoirmEntities.VILLAGE_MERCHANT.get().create(helper.getLevel());
            smith.setup(VillageMerchant.Role.MERCHANT, VillageMerchant.SHOP_WEAPONS, home, home, 4);
            VillageMerchant market = NoirmEntities.VILLAGE_MERCHANT.get().create(helper.getLevel());
            market.setup(VillageMerchant.Role.MERCHANT, VillageMerchant.SHOP_BLACK_MARKET, home, home, 4);

            TechAge.set(server, TechAge.CLASSIC);
            helper.assertTrue(TechAge.of(server) == TechAge.CLASSIC && !TechAge.modern(helper.getLevel()), "set to classic");
            helper.assertTrue(price(store, Science.CHAKRA_GAUGE.get()) < 0, "a classic general store sells no gauge");
            helper.assertTrue(price(smith, Science.WEIGHTED_SUIT.get()) == ScienceShop.SUIT, "but the smith sells the weighted suit");
            helper.assertTrue(price(smith, Science.BLINDFOLD.get()) == ScienceShop.BLINDFOLD, "and the blindfold");
            helper.assertTrue(price(smith, Science.DRAIN_BAND.get()) < 0, "not the drain band (modern tech)");
            helper.assertTrue(price(market, Science.CHAKRA_GAUGE.get()) == Math.round(ScienceShop.GAUGE * ScienceShop.CLASSIC_MARKUP),
                    "the black market has it, marked up: " + price(market, Science.CHAKRA_GAUGE.get()));
            helper.assertTrue(price(market, Science.OVERDRIVE_FORMULA.get()) == ScienceShop.FORMULA, "and Kara's formula");
            helper.assertTrue(price(market, PillItems.OVERDRIVE_SERUM.get()) < 0, "never the serum itself");

            TechAge.set(server, TechAge.MODERN);
            helper.assertTrue(TechAge.modern(helper.getLevel()), "set to modern");
            helper.assertTrue(price(store, Science.CHAKRA_GAUGE.get()) == ScienceShop.GAUGE, "a modern store sells gauges");
            helper.assertTrue(price(store, Science.SIMULATOR_POD_ITEM.get()) == ScienceShop.POD, "and simulator pods");
            helper.assertTrue(price(smith, Science.DRAIN_BAND.get()) == ScienceShop.BAND, "the smith sells the drain band now");
            helper.assertTrue(price(market, Science.CHAKRA_GAUGE.get()) < 0, "the black market doesn't bother with what shops sell");
        } finally {
            TechAge.set(server, before);
        }
        helper.succeed();
    }

    private static int price(VillageMerchant merchant, Item item) {
        List<Shop.Row> rows = new ArrayList<>();
        ScienceShop.addRows(merchant, rows);
        for (Shop.Row row : rows) {
            if (row.stack().is(item)) {
                return row.price();
            }
        }
        return -1;
    }

    // ================================================================ the gauge and the scan

    /** The gauge reads all seven stats with what still teaches each; reading a ninja records them for the simulator. */
    @GameTest(template = "empty", batch = "noirm_science_gauge")
    public static void theGaugeReadsSevenStatsAndRecordsANinja(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        TrainingSystem.setStat(d, TrainingSystem.Stat.TAIJUTSU, 10f);
        TrainingSystem.setStat(d, TrainingSystem.Stat.SPEED, 45f);
        TrainingSystem.setStat(d, TrainingSystem.Stat.VITALITY, 70f);
        ChakraGauge.Reading r = ChakraGauge.read(p, p);
        helper.assertTrue(r.self() && r.rows().size() == ChakraGauge.STATS.length && r.rows().size() == 7, "seven rows: " + r.rows().size());
        helper.assertTrue(cap(r, "Taijutsu") == ChakraGauge.CAP_DRILL, "10: drills still teach");
        helper.assertTrue(cap(r, "Speed") == ChakraGauge.CAP_SIM, "45: the simulator still teaches");
        helper.assertTrue(cap(r, "Vitality") == ChakraGauge.CAP_REAL, "70: only real fights");
        helper.assertTrue(r.maxChakra() > 0 && !ChakraGauge.lines(r).isEmpty(), "chakra numbers and chat lines");

        SparringNinja ninja = ninja(helper, 3.5f, 1.5f);
        ChakraGauge.Reading other = ChakraGauge.read(p, ninja);
        helper.assertTrue(!other.self() && other.rows().size() == 7, "a ninja's reading has seven rows too");
        helper.assertTrue(other.rows().stream().filter(row -> !row.known()).count() == 2, "but CTL and WIL can't be read off a ninja");
        ChakraGauge.use(p, ninja);
        helper.assertTrue(SimRecords.list(p).size() == 1 && "gauge".equals(SimRecords.list(p).get(0).source()), "the reading records them");
        helper.assertTrue("gauge".equals(ScienceData.lastTechWhat(p)), "and counts as tech training");
        ninja.discard();
        helper.succeed();
    }

    private static int cap(ChakraGauge.Reading r, String key) {
        return r.rows().stream().filter(row -> row.key().equals(key)).findFirst().orElseThrow().cap();
    }

    /** The scanner reveals a secret birth (a plain read doesn't) and covers every section. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theScanRevealsASecretBirth(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        com.noirm.clan.ClanSystem.assign(p, d, com.noirm.clan.ClanData.canon("nara").orElseThrow());
        com.noirm.dna.Births.apply(p, d, "perfect_clone", 0.9f, true, RandomSource.create(5));
        helper.assertTrue(d.dna().birthSecret(), "a secret birth");
        PotentialScan.Result quiet = PotentialScan.scan(p, false);
        helper.assertTrue(d.dna().birthSecret() && !hasKey(quiet, "scan.noirm.birth_revealed"), "a quiet read keeps it secret");
        PotentialScan.Result scan = PotentialScan.scan(p, true);
        helper.assertFalse(d.dna().birthSecret(), "the scan reveals it");
        helper.assertTrue(hasKey(scan, "scan.noirm.birth_revealed"), "and says so");
        helper.assertTrue(hasKey(scan, "scan.noirm.grade") && !scan.grade().isEmpty(), "a potential grade: " + scan.grade());
        for (String section : List.of(PotentialScan.BORN, PotentialScan.NATURES, PotentialScan.BLOOD, PotentialScan.BIRTH, PotentialScan.BODY)) {
            helper.assertTrue(scan.lines().stream().anyMatch(l -> l.section().equals(section)), "a " + section + " section");
        }
        helper.assertTrue(scan.growth().length == 7, "seven growth rates");
        helper.succeed();
    }

    // ================================================================ the simulator

    /** Fights are recorded once; a copy carries the original's stats; copies drop nothing and beating them all wins. */
    @GameTest(template = "empty", batch = "noirm_science_sim", timeoutTicks = 100)
    public static void fightsAreRecordedAndCopiesShatterIntoAWin(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        SparringNinja ninja = ninja(helper, 3.5f, 3.5f);
        ninja.setCombatStats(40f, 35f);
        Simulator.onFoe(p, ninja);
        Simulator.onFoe(p, ninja);
        helper.assertTrue(SimRecords.list(p).size() == 1 && "fought".equals(SimRecords.list(p).get(0).source()), "recorded once");
        SparringNinja copy = SimRecords.copy(helper.getLevel(), SimRecords.get(p, 0), 1f);
        helper.assertTrue(copy != null && copy.isSimCopy() && Simulator.isCopy(copy), "a copy");
        helper.assertTrue(Math.abs(copy.combatTaijutsu() - ninja.combatTaijutsu()) < 0.5f
                && Math.abs(copy.combatSpeed() - ninja.combatSpeed()) < 0.5f, "with the original's stats");
        helper.assertFalse(SimRecords.recordable(p, copy), "a copy is never recorded");
        copy.discard();
        ninja.discard();

        Simulator.registerTestPlayer(p);
        try {
            BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 3));
            helper.assertTrue(Simulator.startHere(p, origin, 0, 2, 1) == Simulator.Result.OK, "a session starts");
            helper.assertTrue(Simulator.startHere(p, origin, 0, 2, 1) == Simulator.Result.BUSY, "only one at a time");
            Simulator.spawnCopies(p);
            List<SparringNinja> copies = Simulator.copies(Simulator.session(p));
            helper.assertTrue(copies.size() == 2, "two copies: " + copies.size());
            AABB area = new AABB(origin).inflate(6);
            List<ItemEntity> before = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area); // a neighbour's leftovers aren't theirs
            for (SparringNinja c : copies) {
                c.hurt(helper.getLevel().damageSources().generic(), 10000f);
            }
            Simulator.Session s = Simulator.session(p);
            helper.assertTrue(s != null && s.beaten() == 2 && s.over() && s.won(), "both beaten: the simulation is won");
            helper.assertTrue(copies.stream().noneMatch(SparringNinja::isAlive), "the copies are gone");
            List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area, e -> !before.contains(e));
            helper.assertTrue(dropped.isEmpty(), "and they dropped nothing: " + dropped);
            Simulator.finish(p);
            helper.assertFalse(Simulator.inSession(p), "finished");
            helper.assertTrue(SimRecords.get(p, 0).wins() == 1, "a win on the record");
        } finally {
            Simulator.finish(p);
            Simulator.unregisterTestPlayer(p);
            TestKit.clearStrays(helper);
        }
        helper.succeed();
    }

    /** A blow that would kill you in there only ends the simulation, at full health. */
    @GameTest(template = "empty", batch = "noirm_science_sim2", timeoutTicks = 100)
    public static void aLethalBlowInTheSimulationOnlyEndsIt(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        SparringNinja ninja = ninja(helper, 3.5f, 3.5f);
        SimRecords.record(p, ninja, "command");
        ninja.discard();
        Simulator.registerTestPlayer(p);
        try {
            BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 3));
            helper.assertTrue(Simulator.startHere(p, origin, 0, 1, 0) == Simulator.Result.OK, "a session starts");
            p.setHealth(4f);
            float left = ForgeHooks.onLivingDamage(p, helper.getLevel().damageSources().generic(), 1000f);
            helper.assertTrue(left <= 0f, "the blow is stopped");
            Simulator.Session s = Simulator.session(p);
            helper.assertTrue(s != null && s.over() && !s.won() && "fallen".equals(s.why()), "the simulation ends: fallen");
            helper.assertTrue(p.getHealth() >= p.getMaxHealth() - 0.01f && p.isAlive(), "and you wake at full health");
            Simulator.finish(p);
            helper.assertTrue(SimRecords.get(p, 0).losses() == 1, "a loss on the record");
        } finally {
            Simulator.finish(p);
            Simulator.unregisterTestPlayer(p);
            TestKit.clearStrays(helper);
        }
        helper.succeed();
    }

    /** A sim fight teaches × 0.8 below 60 and nothing above; the neural accelerator raises both. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theSimulatorTeachesToItsCap(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        TrainingSystem.setStat(d, TrainingSystem.Stat.TAIJUTSU, 40f);
        helper.assertTrue(Math.abs(Simulator.factor(p, TrainingSystem.Stat.TAIJUTSU, 1f) - Simulator.SHARE) < 1e-4, "× 0.8 below the cap");
        TrainingSystem.setStat(d, TrainingSystem.Stat.TAIJUTSU, 65f);
        helper.assertTrue(Simulator.factor(p, TrainingSystem.Stat.TAIJUTSU, 1f) == 0f, "nothing above 60");
        helper.assertTrue(PillEffects.take(p, d, Noirm.id("neural_accelerator"), Grade.STANDARD) == PillEffects.Result.TAKEN, "the accelerator");
        helper.assertTrue(Simulator.cap(p) > Simulator.CAP + 1f, "raises the cap: " + Simulator.cap(p));
        helper.assertTrue(Simulator.share(p) > Simulator.SHARE + 0.05f, "and the share: " + Simulator.share(p));
        helper.assertTrue(Simulator.factor(p, TrainingSystem.Stat.TAIJUTSU, 1f) > 0f, "so 65 learns in there again");
        helper.succeed();
    }

    /** The simulation is a dimension of its own, and an arena is built on glowing grid tiles. */
    @GameTest(template = "empty", batch = "noirm_science_dim", timeoutTicks = 200)
    public static void theSimulationIsItsOwnDimension(GameTestHelper helper) {
        ServerLevel sim = InnerWorlds.level(helper.getLevel().getServer(), InnerWorlds.SIMULATION);
        helper.assertTrue(sim != null, "the simulation dimension exists");
        helper.assertTrue(InnerWorlds.inner(sim) && !InnerWorlds.inner(helper.getLevel()), "it's an inner world; the overworld isn't");
        BlockPos origin = new BlockPos(900 * Simulator.SLOT_SPACING, Simulator.ARENA_Y, 0);
        SimArena.build(sim, origin, Simulator.Arena.GRID, RandomSource.create(1));
        try {
            helper.assertTrue(sim.getBlockState(origin.below()).is(Science.SIM_GRID.get()), "a grid floor");
            helper.assertTrue(sim.getBlockState(origin.offset(SimArena.HALF + 1, 1, 0)).is(Science.SIM_WALL.get()), "walls of light");
        } finally {
            SimArena.clear(sim, origin);
        }
        helper.succeed();
    }

    // ================================================================ training gear

    /** The suit: slower, more body XP (Vitality from level 3), the higher of suit and weights; dropping it makes you light. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theWeightedSuitSlowsTeachesAndDrops(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        ItemStack suit = new ItemStack(Science.WEIGHTED_SUIT.get());
        TrainingGear.setLevel(suit, 2);
        p.setItemSlot(EquipmentSlot.CHEST, suit);
        helper.assertTrue(TrainingGear.suitLevel(p) == 2, "level 2");
        helper.assertTrue(TrainingGear.suitMultiplier(p, TrainingSystem.Stat.VITALITY) == 1f, "Vitality only from level 3");
        TrainingGear.setLevel(suit, 5);
        float body = TrainingGear.suitMultiplier(p, TrainingSystem.Stat.TAIJUTSU);
        helper.assertTrue(Math.abs(body - 1.6f) < 1e-4, "level 5: × 1.6, got " + body);
        helper.assertTrue(TrainingGear.suitMultiplier(p, TrainingSystem.Stat.RESERVES) == 1f, "not Reserves");
        helper.assertTrue(Math.abs(WeightedTraining.xpMultiplier(p, TrainingSystem.Stat.SPEED) - 1.6f) < 1e-4, "the training XP uses it");
        double speed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        TrainingGear.tick(p, d);
        helper.assertTrue(p.getAttributeValue(Attributes.MOVEMENT_SPEED) < speed * 0.8, "25% slower");
        p.getPersistentData().putInt("noirm_suit_ticks", TrainingGear.DROP_AFTER_TICKS);
        p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        TrainingGear.tick(p, d);
        helper.assertTrue(TrainingGear.light(p), "took it off after 5 minutes: light as a feather");
        helper.assertTrue(p.getAttributeValue(Attributes.MOVEMENT_SPEED) > speed * 1.2, "and faster than before");
        helper.succeed();
    }

    /** The drain band drains chakra, trains Reserves and CTL × 1.6 and switches off at zero; the blindfold doubles dodges. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theDrainBandDrainsAndTheBlindfoldDoublesDodges(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        ItemStack band = new ItemStack(Science.DRAIN_BAND.get());
        TrainingGear.setActive(band, true);
        p.getInventory().add(band);
        band = p.getInventory().items.stream().filter(s -> s.is(Science.DRAIN_BAND.get())).findFirst().orElseThrow();
        d.setChakra(d.getMaxChakra());
        float full = d.getChakra();
        TrainingGear.tick(p, d);
        helper.assertTrue(d.getChakra() < full && d.training().drainActive(), "it drains");
        helper.assertTrue(Math.abs(TrainingGear.drainMultiplier(d, "Reserves") - TrainingGear.DRAIN_XP) < 1e-4
                && Math.abs(TrainingGear.drainMultiplier(d, "Control") - TrainingGear.DRAIN_XP) < 1e-4, "Reserves and CTL × 1.6");
        helper.assertTrue(TrainingGear.drainMultiplier(d, "Taijutsu") == 1f, "nothing else");
        d.setChakra(0.01f);
        TrainingGear.tick(p, d);
        helper.assertFalse(TrainingGear.active(band), "it switches off at zero");
        helper.assertFalse(d.training().drainActive(), "and stops training");

        helper.assertTrue(TrainingGear.blindMultiplier(p) == 1f, "no blindfold, no bonus");
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Science.BLINDFOLD.get()));
        helper.assertTrue(TrainingGear.blindfolded(p) && TrainingGear.blindMultiplier(p) == TrainingGear.BLIND_XP, "blindfolded: × 2");
        helper.succeed();
    }

    // ================================================================ drugs

    /** The eight drugs load as pills behind drug lore (the overdrive behind Kara's formula), multiply their stat, and the
     *  overdrive's harm depends on the grade. */
    @GameTest(template = "empty", batch = BATCH)
    public static void trainingDrugsMultiplyTheirStatAndTheOverdriveCanHarm(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        for (String id : DRUGS) {
            helper.assertTrue(PillRegistry.pill(Noirm.id(id)) != null, id + " loads");
            helper.assertTrue(Drugs.isDrug(Noirm.id(id)), id + " is a drug");
        }
        helper.assertFalse(Drugs.isDrug(Noirm.id("soldier_pill")), "a soldier pill isn't");
        helper.assertTrue(Drugs.recipesFor(Drugs.DRUG_LORE).size() == 7, "drug lore teaches seven: " + Drugs.recipesFor(Drugs.DRUG_LORE).size());
        helper.assertTrue(Drugs.recipesFor(Drugs.OVERDRIVE_FORMULA).equals(List.of(Drugs.OVERDRIVE)), "the formula teaches the overdrive");
        helper.assertTrue(DrugNotesItem.read(p, d, Drugs.DRUG_LORE) == 7, "notes teach all seven");
        helper.assertTrue(DrugNotesItem.read(p, d, Drugs.DRUG_LORE) == 0, "and nothing the second time");

        helper.assertTrue(PillEffects.take(p, d, Noirm.id("muscle_stimulant"), Grade.STANDARD) == PillEffects.Result.TAKEN, "a stimulant");
        helper.assertTrue(PillEffects.statXpMultiplier(d, "Taijutsu") > 1.3f, "Taijutsu XP up: " + PillEffects.statXpMultiplier(d, "Taijutsu"));
        helper.assertTrue(PillEffects.statXpMultiplier(d, "Control") == 1f, "Control untouched");
        helper.assertTrue("drug".equals(ScienceData.lastTechWhat(p)), "a drug is tech training");

        helper.assertTrue(Drugs.harmChance(Grade.PERFECT) == 0f && Drugs.harmChance(Grade.CRUDE) > Drugs.harmChance(Grade.REFINED),
                "worse brews harm more; a perfect one never");
        for (int seed = 0; seed < 50; seed++) {
            helper.assertTrue(Drugs.rollHarm(p, d, Grade.PERFECT, RandomSource.create(seed)) == null, "a perfect overdrive never harms");
        }
        for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
            TrainingSystem.setStat(d, stat, 20f);
        }
        float before = 0f, after = 0f;
        for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
            before += TrainingSystem.stat(d, stat);
        }
        before += d.getControl() + Supplementary.stat(d, Supplementary.Stat.WILLPOWER);
        String took = Drugs.harm(p, d, RandomSource.create(3));
        for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
            after += TrainingSystem.stat(d, stat);
        }
        after += d.getControl() + Supplementary.stat(d, Supplementary.Stat.WILLPOWER);
        helper.assertTrue(took != null && Math.abs(before - after - Drugs.HARM_POINTS) < 0.01f, "harm takes one point: " + took);
        helper.succeed();
    }

    // ================================================================ machines

    /** A dart dodged in the dodge's frames teaches Speed; one that lands only costs posture. Interval ramps 30 → 8. */
    @GameTest(template = "empty", batch = "noirm_science_reflex")
    public static void theReflexTrainerTeachesDodgesAndBruisesHits(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        helper.assertTrue(Machines.reflexInterval(0) == Machines.REFLEX_START_INTERVAL
                && Machines.reflexInterval(Machines.REFLEX_TICKS) == Machines.REFLEX_END_INTERVAL, "faster and faster");
        Machines.startReflex(p, helper.absolutePos(new BlockPos(1, 1, 6)));
        helper.assertTrue(Machines.reflexRunning(p), "a round starts");
        TrainingDart dart = new TrainingDart(Science.TRAINING_DART.get(), helper.getLevel());
        dart.setup(p, new Vec3(0, 0, -0.9));
        helper.assertTrue(CombatSystem.requestDodge(p, -1f, 0f), "you dodge");
        float xp = d.training().xp(TrainingSystem.Stat.SPEED);
        float speed = TrainingSystem.stat(d, TrainingSystem.Stat.SPEED);
        helper.assertTrue(Machines.dartReached(dart, p), "the dart flies through");
        helper.assertTrue(d.training().xp(TrainingSystem.Stat.SPEED) > xp || TrainingSystem.stat(d, TrainingSystem.Stat.SPEED) > speed,
                "Speed XP for the dodge");

        ServerPlayer still = player(helper);
        Machines.startReflex(still, helper.absolutePos(new BlockPos(1, 1, 6)));
        float posture = CombatStates.get(still).posture();
        helper.assertFalse(Machines.dartReached(dart, still), "standing still, it lands");
        helper.assertTrue(CombatStates.get(still).posture() > posture, "posture, not health: " + CombatStates.get(still).posture());
        helper.assertTrue(still.getHealth() >= still.getMaxHealth() - 0.01f, "no damage");
        Machines.stopReflex(still, "stop");
        Machines.stopReflex(p, "stop");
        helper.assertFalse(Machines.reflexRunning(p), "stopped");
        helper.assertTrue(ScienceData.count(p, "ReflexRounds") == 1 && ScienceData.best(p, "Reflex") >= 2, "the round and its best are kept");
        dart.discard();
        helper.succeed();
    }

    /** A press in the band teaches CTL and shrinks the band; a miss costs chakra. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theChakraPressTeachesControlInTheBand(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        BlockPos pos = p.blockPosition();
        Machines.press(p, pos);
        helper.assertTrue(Machines.pressing(p), "a round starts");
        double[] band = Machines.pressBand(p);
        float xp = d.training().xp(Supplementary.Stat.CONTROL);
        float control = d.getControl();
        helper.assertTrue(Machines.pressAt(p, pos, band[0]), "in the band: a hit");
        helper.assertTrue(d.training().xp(Supplementary.Stat.CONTROL) > xp || d.getControl() > control, "CTL XP");
        double[] after = Machines.pressBand(p);
        helper.assertTrue(after[1] < band[1], "the band shrinks: " + band[1] + " → " + after[1]);
        d.setChakra(d.getMaxChakra());
        float chakra = d.getChakra();
        helper.assertFalse(Machines.pressAt(p, pos, after[0] > 0.5 ? 0.0 : 1.0), "far off: a miss");
        helper.assertTrue(d.getChakra() < chakra - 1f, "a miss costs chakra");
        Machines.stopPress(p, "stop");
        helper.assertFalse(Machines.pressing(p), "stopped");
        helper.assertTrue(ScienceData.best(p, "Press") >= 1, "the best streak is kept");
        helper.succeed();
    }

    // ================================================================ masters and the bench

    /** Within 3 days of tech training, Jiraiya frowns (−2 bond), Amado likes it (+1), once a day; Kakashi shrugs; a classic
     *  master (Might Guy, no bond) who scorns it won't teach you for the rest of the day. */
    @GameTest(template = "empty", batch = BATCH)
    public static void oldSchoolMastersFrownOnTech(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        ResourceLocation guy = Noirm.id("might_guy"), jiraiya = Noirm.id("jiraiya"), amado = Noirm.id("amado"), kakashi = Noirm.id("kakashi");
        helper.assertTrue(TechViews.view("might_guy") == TechViews.View.SCORN && TechViews.view("jiraiya") == TechViews.View.FROWN
                && TechViews.view("amado") == TechViews.View.LIKES && TechViews.view("kakashi") == TechViews.View.SHRUG, "the views load");
        ApprenticeRecord j = Apprentices.record(d, jiraiya);
        j.bond = 10f;
        helper.assertTrue(TechViews.react(p, jiraiya, d, j) == 0f, "no tech, no reaction");
        ScienceData.usedTech(p, "sim");
        helper.assertTrue(TechViews.react(p, jiraiya, d, j) == TechViews.View.FROWN.bond, "Jiraiya frowns");
        helper.assertTrue(Math.abs(j.bond - 8f) < 0.01f, "−2 bond: " + j.bond);
        helper.assertTrue(TechViews.react(p, jiraiya, d, j) == 0f && Math.abs(j.bond - 8f) < 0.01f, "once a day");
        ApprenticeRecord a = Apprentices.record(d, amado);
        a.bond = 10f;
        helper.assertTrue(TechViews.react(p, amado, d, a) == TechViews.View.LIKES.bond && a.bond > 10f, "Amado likes it: " + a.bond);
        ApprenticeRecord k = Apprentices.record(d, kakashi);
        k.bond = 10f;
        helper.assertTrue(TechViews.react(p, kakashi, d, k) == 0f && k.bond == 10f, "Kakashi shrugs");

        com.noirm.master.MasterDefinition def = com.noirm.master.MasterData.get(guy);
        helper.assertTrue(def != null && !Apprentices.isCanon(def), "Guy is a classic master (no bond)");
        long today = Apprentices.day(helper.getLevel());
        var lesson = def.lessons().get(0);
        helper.assertTrue(Apprentices.lessonBlocker(d, guy, def, lesson, today) == null, "he teaches before");
        helper.assertTrue(TechViews.react(p, guy, d, Apprentices.record(d, guy)) == TechViews.View.SCORN.bond, "Guy scorns it");
        helper.assertTrue(Apprentices.lessonBlocker(d, guy, def, lesson, today) != null, "and won't teach you today");
        helper.assertTrue(Apprentices.lessonBlocker(d, guy, def, lesson, today + 1) == null, "tomorrow he will");
        ScienceData.clearTech(p);
        helper.succeed();
    }

    /** The tool bench makes lab science from what you carry, only at a bench. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theBenchMakesLabScience(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        LabRecipes.Recipe gauge = LabRecipes.byKey("chakra_gauge");
        helper.assertTrue(gauge != null && LabRecipes.ALL.size() == 9, "nine recipes");
        helper.assertTrue(LabRecipes.make(p, gauge) == ToolBench.Result.NO_BENCH, "no bench, nothing");
        helper.setBlock(new BlockPos(2, 1, 1), BodyTech.TOOL_BENCH.get());
        helper.assertTrue(LabRecipes.make(p, gauge) == ToolBench.Result.NO_MATERIALS, "no materials, nothing");
        p.getInventory().add(new ItemStack(Items.IRON_INGOT, 2));
        p.getInventory().add(new ItemStack(BodyTech.SCIENTIFIC_PARTS.get(), 1));
        p.getInventory().add(new ItemStack(Items.GLASS, 1));
        p.getInventory().add(new ItemStack(Items.AMETHYST_SHARD, 1));
        helper.assertTrue(LabRecipes.make(p, gauge) == ToolBench.Result.OK, "made");
        helper.assertTrue(count(p, Science.CHAKRA_GAUGE.get()) == 1, "a gauge");
        helper.assertTrue(count(p, Items.IRON_INGOT) == 0 && count(p, BodyTech.SCIENTIFIC_PARTS.get()) == 0, "the materials are used up");
        helper.assertTrue(LabRecipes.make(p, LabRecipes.byKey("lab_reagent")) == ToolBench.Result.NO_MATERIALS, "reagents need their own");
        helper.succeed();
    }

    /** Kara's cell members carry reagents and drugs, now and then notes, and sometimes the formula. */
    @GameTest(template = "empty", batch = BATCH)
    public static void karaCellsCarryLabLoot(GameTestHelper helper) {
        RandomSource r = RandomSource.create(77);
        int reagents = 0, formulas = 0, drugs = 0, serums = 0, n = 600;
        for (int i = 0; i < n; i++) {
            for (ItemStack s : ScienceLoot.karaDrops(r)) {
                reagents += s.is(Science.LAB_REAGENT.get()) ? 1 : 0;
                formulas += s.is(Science.OVERDRIVE_FORMULA.get()) ? 1 : 0;
                drugs += PillRegistry.pill(s.getItem()) != null && Drugs.isDrug(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(s.getItem())) ? 1 : 0;
                serums += s.is(PillItems.OVERDRIVE_SERUM.get()) ? 1 : 0;
            }
        }
        helper.assertTrue(Math.abs(reagents / (float) n - ScienceLoot.REAGENT_CHANCE) < 0.08f, "reagents about 60%: " + reagents);
        helper.assertTrue(Math.abs(drugs / (float) n - ScienceLoot.DRUG_CHANCE) < 0.08f, "drugs about 40%: " + drugs);
        helper.assertTrue(formulas > n * 0.1 && formulas < n * 0.3, "the formula about 20%: " + formulas);
        helper.assertTrue(serums >= 0, "serums may drop: " + serums);
        helper.succeed();
    }
}
