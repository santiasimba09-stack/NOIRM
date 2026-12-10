package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.biju.BijuSystem;
import com.noirm.clan.Clan;
import com.noirm.clan.WorldClans;
import com.noirm.creator.CharacterCreator;
import com.noirm.creator.CreatorData;
import com.noirm.dna.Births;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.living.history.HistoryRoll;
import com.noirm.living.history.WorldHistory;
import com.noirm.player.ShinobiData;
import com.noirm.run.RunCard;
import com.noirm.run.RunCards;
import com.noirm.run.RunCatalog;
import com.noirm.run.RunData;
import com.noirm.run.RunEvents;
import com.noirm.run.RunOdds;
import com.noirm.run.RunPreset;
import com.noirm.run.RunRules;
import com.noirm.run.RunSettings;
import com.noirm.run.RunSettings.Category;
import com.noirm.run.RunSettings.Part;
import com.noirm.run.RunSettings.Rule;
import com.noirm.run.RunSettings.Tier;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;

import static com.noirm.gametest.TestKit.floor;

/**
 * The world table (docs/WAVE_UNIQUE_RUNS.md, wave 1): run settings, presets, odds tiers, rerolls and the shared pool,
 * pity, world rules, the surprise quirk, share codes and the run card. Each test sets the world's settings, checks,
 * and puts the classic numbers back before it returns (the test server always runs on those).
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RunGameTests {
    private RunGameTests() {}

    /** Runs {@code body} with {@code s} as the world's settings, then puts the classic numbers back. */
    private static void with(GameTestHelper helper, RunSettings s, Runnable body) {
        MinecraftServer server = helper.getLevel().getServer();
        RunEvents.changed(server, s);
        try {
            body.run();
        } finally {
            RunEvents.changed(server, RunSettings.classic());
        }
    }

    private static FakePlayer newcomer(GameTestHelper helper, String name) {
        floor(helper);
        FakePlayer p = FakePlayerFactory.get(helper.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), name));
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0f, 0f);
        return p;
    }

    private static ShinobiData data(ServerPlayer p) {
        return com.noirm.player.ShinobiCapability.get(p).orElseThrow(IllegalStateException::new);
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 1e-4f;
    }

    // ---------------------------------------------------------------- settings

    @GameTest(template = "empty", batch = "noirm_run")
    public static void theTestServerRunsTheClassicNumbers(GameTestHelper helper) {
        RunSettings s = RunSettings.current();
        helper.assertTrue(s.equals(RunSettings.classic()), "the test server runs the classic numbers");
        helper.assertTrue(s.rolls(Part.CLAN) == 4 && s.rolls(Part.GIFTS) == 5 && s.rolls(Part.ORIGIN) == 3 && s.rolls(Part.BIRTH) == 3
                && s.shared() == 0, "4/5/3/3 rerolls, nothing shared");
        helper.assertTrue(s.rules().isEmpty() && s.quirk() == null && !s.pity(), "no rules, no quirk, no pity");
        helper.assertTrue(new RunSettings().preset() == RunPreset.CANON_STORY, "a new world defaults to Canon story");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_run")
    public static void presetsHoldTheirNumbers(GameTestHelper helper) {
        RunSettings canon = RunSettings.preset(RunPreset.CANON_STORY);
        helper.assertTrue(canon.rolls(Part.CLAN) == 6 && canon.rolls(Part.GIFTS) == 6 && canon.rolls(Part.ORIGIN) == 4
                && canon.rolls(Part.BIRTH) == 4 && canon.shared() == 3, "Canon story: 6/6/4/4 +3");
        helper.assertTrue(canon.era() == RunSettings.Era.PRESENT && canon.canon() == RunSettings.CanonLevel.MIXED
                && canon.storyteller() == RunSettings.Storyteller.PATIENT_SAGE, "the present, mostly canon, the Patient Sage");
        helper.assertTrue(near(canon.jinchuriki(), RunSettings.DEFAULT_JINCHURIKI) && near(canon.tier(Category.CLANS, Tier.SAGE), 1f),
                "canon odds and 3 % born jinchūriki");
        helper.assertTrue(canon.totalRolls() > RunSettings.classic().totalRolls(), "more rerolls than before");
        RunSettings chaos = RunSettings.preset(RunPreset.CHAOS);
        helper.assertTrue(near(chaos.tier(Category.GIFTS, Tier.SAGE), 10f) && near(chaos.quirkChance(), 1f)
                && chaos.canon() == RunSettings.CanonLevel.ORIGINAL, "Chaos: Sage ×10, always a quirk, all-new people");
        RunSettings hard = RunSettings.preset(RunPreset.HARD_LIFE);
        helper.assertTrue(hard.totalRolls() == 4 && hard.tier(Category.BIRTHS, Tier.SAGE) < 1f
                && hard.storyteller() == RunSettings.Storyteller.WAR_GOD, "Hard life: 1/1/1/1, rare things rarer, the War God");
        RunSettings legend = RunSettings.preset(RunPreset.LEGEND_RUN);
        helper.assertTrue(legend.rolls(Part.CLAN) == 10 && legend.shared() == 10 && legend.tier(Category.CLANS, Tier.KAGE) > 1f,
                "Legend run: 10 clan rerolls, 10 shared, rare tiers up");
        for (RunPreset p : RunPreset.values()) {
            helper.assertFalse(RunSettings.preset(p).pity(), "pity is off in " + p.key());
        }
        canon.setRolls(Part.CLAN, 7);
        helper.assertTrue(canon.preset() == RunPreset.CUSTOM, "any change makes it Custom");
        RunSettings capped = RunSettings.classic();
        capped.setRolls(Part.BIRTH, 99);
        capped.setTier(Category.CLANS, Tier.SAGE, 500f);
        helper.assertTrue(capped.rolls(Part.BIRTH) == RunSettings.MAX_ROLLS && near(capped.tier(Category.CLANS, Tier.SAGE), RunSettings.MAX_MULT),
                "rolls and multipliers are capped");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_run")
    public static void settingsSurviveSavesPacketsAndCodes(GameTestHelper helper) {
        RunSettings custom = RunSettings.preset(RunPreset.LEGEND_RUN);
        custom.setItem(Category.CLANS, "uchiha", 0f);
        custom.setItem(Category.GIFTS, "prodigy", 3.5f);
        custom.setTier(Category.ORIGINS, Tier.KAGE, 2.5f);
        custom.setRule(Rule.LONG_DAYS, true);
        custom.setRule(Rule.SCARCE_CHAKRA, true);
        custom.setCanonShare(0.4f);
        custom.setPity(true);
        custom.setEra(RunSettings.Era.BORUTO);
        RunEvents.rollQuirk(custom, 3L);
        java.util.List<RunSettings> all = new java.util.ArrayList<>(List.of(RunSettings.classic(), custom));
        for (RunPreset p : RunPreset.values()) {
            all.add(RunSettings.preset(p));
        }
        for (RunSettings s : all) {
            RunSettings saved = new RunSettings();
            saved.load(s.save(new net.minecraft.nbt.CompoundTag()));
            helper.assertTrue(saved.equals(s), "saves keep every setting (" + s.preset().key() + ")");
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            s.write(buf);
            helper.assertTrue(RunSettings.read(buf).equals(s), "packets keep every setting (" + s.preset().key() + ")");
            for (String seed : List.of("", "12345", "naruto")) {
                String code = s.toCode(seed);
                helper.assertTrue(code.startsWith(RunSettings.CODE_PREFIX), "codes start with " + RunSettings.CODE_PREFIX);
                RunSettings.Decoded back = RunSettings.fromCode(code);
                helper.assertTrue(back != null && back.settings().equals(s) && back.seed().equals(seed),
                        "a code holds every setting and the seed: " + code);
            }
        }
        helper.assertTrue(custom.item(Category.CLANS, "uchiha") == 0f && custom.has(Rule.LONG_DAYS), "the custom one kept its own numbers");
        helper.assertTrue(RunSettings.fromCode("hello") == null && RunSettings.fromCode("NR1-!!!") == null && RunSettings.fromCode(null) == null,
                "anything else isn't a code");
        helper.succeed();
    }

    // ---------------------------------------------------------------- odds

    @GameTest(template = "empty", batch = "noirm_run")
    public static void tiersFollowBaseShares(GameTestHelper helper) {
        helper.assertTrue(RunOdds.tier(0.2f) == Tier.CIVILIAN && RunOdds.tier(0.05f) == Tier.GENIN && RunOdds.tier(0.02f) == Tier.CHUNIN
                && RunOdds.tier(0.01f) == Tier.JONIN && RunOdds.tier(0.002f) == Tier.KAGE && RunOdds.tier(0.0005f) == Tier.SAGE,
                "six tiers by base share");
        helper.assertTrue(near(RunOdds.thresholds()[0], 0.10f), "the thresholds load from data/noirm/run/tiers.json");
        helper.assertTrue(!Tier.CHUNIN.rare() && Tier.JONIN.rare() && Tier.SAGE.rare(), "Jōnin and above are rare");
        for (Category c : Category.values()) {
            List<RunOdds.Row> rows = RunOdds.table(RunSettings.classic(), c, RunCatalog.serverItems(c), 1f, 1f);
            helper.assertTrue(!rows.isEmpty(), c.key() + " has items");
            float sum = 0f;
            for (RunOdds.Row row : rows) {
                sum += row.share();
            }
            helper.assertTrue(Math.abs(sum - 1f) < 0.01f, c.key() + " odds add up to 100 %: " + sum);
        }
        helper.assertTrue(RunOdds.oneIn(0.5f).equals("2") && RunOdds.oneIn(0f).equals("-"), "1 in N");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_run")
    public static void aZeroMultiplierMeansNever(GameTestHelper helper) {
        RunSettings s = RunSettings.classic();
        s.setItem(Category.BIRTHS, Births.VILLAGE, 0f);
        String rareBirth = RunCatalog.serverItems(Category.BIRTHS).stream().map(RunOdds.Item::id)
                .filter(id -> !id.equals(Births.VILLAGE)).findFirst().orElseThrow();
        float before = RunCatalog.chanceNow(Category.BIRTHS, rareBirth);
        with(helper, s, () -> {
            helper.assertTrue(RunCatalog.chanceNow(Category.BIRTHS, Births.VILLAGE) == 0f, "a ×0 birth has no chance");
            helper.assertTrue(RunCatalog.chanceNow(Category.BIRTHS, rareBirth) > before, "the others share its odds");
            RandomSource r = RandomSource.create(7L);
            for (int i = 0; i < 300; i++) {
                helper.assertFalse(Births.roll(r).equals(Births.VILLAGE), "a ×0 birth never comes up");
            }
        });
        // a tier at ×0: none of its items, everywhere
        RunSettings t = RunSettings.classic();
        t.setTier(Category.GIFTS, Tier.CIVILIAN, 0f);
        with(helper, t, () -> {
            for (RunOdds.Item item : RunCatalog.serverItems(Category.GIFTS)) {
                if (RunCatalog.tierNow(Category.GIFTS, item.id()) == Tier.CIVILIAN) {
                    helper.assertTrue(RunCatalog.chanceNow(Category.GIFTS, item.id()) == 0f, item.id() + " (Civilian) can't come up");
                }
            }
        });
        // a rarer tier up: its items turn up more
        Tier tier = RunCatalog.tierNow(Category.BIRTHS, rareBirth);
        RunSettings up = RunSettings.classic();
        up.setTier(Category.BIRTHS, tier, 4f);
        with(helper, up, () -> helper.assertTrue(RunCatalog.chanceNow(Category.BIRTHS, rareBirth) > before * 2f,
                "a ×4 tier makes " + rareBirth + " much likelier"));
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_run")
    public static void clanOddsReachEveryNewcomer(GameTestHelper helper) {
        WorldClans clans = WorldClans.get(helper.getLevel().getServer());
        RandomSource r = RandomSource.create(11L);
        RunSettings noUchiha = RunSettings.classic();
        noUchiha.setCanonShare(1f);
        noUchiha.setItem(Category.CLANS, "uchiha", 0f);
        with(helper, noUchiha, () -> {
            for (int i = 0; i < 300; i++) {
                Clan c = clans.rollForNewcomer(r);
                helper.assertTrue(c.canon(), "canon share 100 %: every clan is canon (" + c.id() + ")");
                helper.assertFalse(c.id().equals("uchiha"), "a ×0 clan is never born, for NPCs either");
            }
        });
        RunSettings kekkei = RunSettings.classic();
        kekkei.setRule(Rule.KEKKEI_WORLD, true);
        with(helper, kekkei, () -> {
            helper.assertTrue(near(RunOdds.canonShare(RunSettings.current(), 0.5f), 1f), "everyone-KG worlds roll canon clans");
            for (int i = 0; i < 300; i++) {
                Clan c = clans.rollForNewcomer(r);
                helper.assertTrue(c.kekkeiGenkai().isPresent(), "everyone has a kekkei genkai: " + c.id());
            }
        });
        RunSettings noEyes = RunSettings.classic();
        noEyes.setCanonShare(1f);
        noEyes.setEyes(0f);
        with(helper, noEyes, () -> {
            for (int i = 0; i < 300; i++) {
                Clan c = clans.rollForNewcomer(r);
                helper.assertFalse(c.kekkeiGenkai().map(RunOdds.EYES::contains).orElse(false), "eyes ×0: no dōjutsu clan (" + c.id() + ")");
            }
        });
        helper.succeed();
    }

    // ---------------------------------------------------------------- rerolls and pity

    @GameTest(template = "empty", batch = "noirm_run")
    public static void rerollsSpendTheirOwnPoolThenTheShared(GameTestHelper helper) {
        RunSettings s = RunSettings.classic();
        s.setRolls(Part.CLAN, 1);
        s.setRolls(Part.GIFTS, 0);
        s.setShared(2);
        with(helper, s, () -> {
            FakePlayer p = newcomer(helper, "noirm_runner");
            ShinobiData d = data(p);
            CharacterCreator.beginFirstJoin(p, d);
            CreatorData c = d.creator();
            helper.assertTrue(c.own(Part.CLAN) == 1 && c.sharedLeft() == 2 && c.rerollsLeft() == 1, "one own clan reroll, two shared");
            helper.assertTrue(c.canReroll(Part.GIFTS), "a part with no own rerolls can use the shared pool");
            for (int i = 0; i < 3; i++) {
                helper.assertTrue(CharacterCreator.reroll(p, d), "reroll " + (i + 1));
            }
            helper.assertFalse(CharacterCreator.reroll(p, d), "then none are left");
            helper.assertTrue(c.sharedLeft() == 0 && c.sharedUsed() == 2 && c.totalUsed() == 3, "own first, then shared");
            helper.assertFalse(CharacterCreator.rerollTalents(p, d), "the shared pool is spent for every part");
            helper.assertTrue(c.rolls().size() == 4, "every roll seen stays pickable: " + c.rolls().size());
            CreatorData back = new CreatorData();
            back.load(c.save());
            helper.assertTrue(back.sharedUsed() == 2 && back.totalUsed() == 3, "the shared pool is saved");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_run")
    public static void pityRaisesRareOddsAfterMisses(GameTestHelper helper) {
        RunSettings s = RunSettings.classic();
        RunOdds.Item item = RunOdds.Item.of("anything", 1f);
        helper.assertTrue(near(RunOdds.withPity(Category.GIFTS, 4, () -> RunOdds.factor(s, Category.GIFTS, item, Tier.KAGE)), 1f),
                "pity off: misses change nothing");
        s.setPity(true);
        helper.assertTrue(near(RunOdds.withPity(Category.GIFTS, 4, () -> RunOdds.factor(s, Category.GIFTS, item, Tier.KAGE)), 2f),
                "four misses: rare odds ×2");
        helper.assertTrue(near(RunOdds.withPity(Category.GIFTS, 4, () -> RunOdds.factor(s, Category.GIFTS, item, Tier.CHUNIN)), 1f),
                "common tiers don't move");
        helper.assertTrue(near(RunOdds.withPity(Category.CLANS, 4, () -> RunOdds.factor(s, Category.GIFTS, item, Tier.KAGE)), 1f),
                "only the part that missed");
        // the creator counts misses: with rare clans at ×0, every clan reroll is a miss
        RunSettings misses = RunSettings.classic();
        misses.setPity(true);
        misses.setCanonShare(1f);
        for (Tier t : Tier.values()) {
            if (t.rare()) {
                misses.setTier(Category.CLANS, t, 0f);
            }
        }
        with(helper, misses, () -> {
            FakePlayer p = newcomer(helper, "noirm_unlucky");
            ShinobiData d = data(p);
            CharacterCreator.beginFirstJoin(p, d);
            for (int i = 0; i < 3; i++) {
                helper.assertTrue(CharacterCreator.reroll(p, d), "reroll " + (i + 1));
            }
            helper.assertTrue(d.creator().misses(Part.CLAN) == 3, "three misses counted: " + d.creator().misses(Part.CLAN));
            helper.assertTrue(d.creator().misses(Part.GIFTS) == 0, "per part");
        });
        helper.succeed();
    }

    // ---------------------------------------------------------------- world rules

    @GameTest(template = "empty", batch = "noirm_run")
    public static void scarceChakraMakesTougherBodies(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData d = ProgressGameTests.data(player);
        double base = player.getAttributeValue(Attributes.MAX_HEALTH);
        float regen = d.chakraRegenMultiplier();
        RunSettings s = RunSettings.classic();
        s.setRule(Rule.SCARCE_CHAKRA, true);
        with(helper, s, () -> {
            helper.assertTrue(near(RunRules.chakraScale(), 0.5f) && near(RunRules.regenScale(), 0.5f), "half the chakra and regen");
            helper.assertTrue(Math.abs(d.chakraRegenMultiplier() - regen * 0.5f) < 1e-3f, "the player's regen halves");
            RunRules.body(player);
            helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MAX_HEALTH) - base * (1 + RunRules.SCARCE_HEALTH)) < 1e-3,
                    "bodies are tougher: " + player.getAttributeValue(Attributes.MAX_HEALTH));
            RunRules.body(player);
            helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MAX_HEALTH) - base * (1 + RunRules.SCARCE_HEALTH)) < 1e-3,
                    "once, not stacked");
        });
        RunRules.body(player);
        helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MAX_HEALTH) - base) < 1e-3, "back to normal when the rule goes");
        helper.assertTrue(near(RunRules.chakraScale(), 1f), "and full chakra");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_run")
    public static void noHandSealsStopsWeaving(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData d = ProgressGameTests.data(player);
        d.talents().set(List.of());
        ResourceLocation fireball = Noirm.id("katon/great_fireball");
        helper.assertTrue(JutsuCaster.sealPhaseTicks(fireball, JutsuData.get(fireball)) > 0, "the fireball has hand seals");
        ResourceLocation sealless = JutsuData.all().entrySet().stream()
                .filter(e -> JutsuCaster.sealPhaseTicks(e.getKey(), e.getValue()) == 0).map(java.util.Map.Entry::getKey)
                .findFirst().orElseThrow();
        helper.assertFalse(JutsuCaster.checkRequirements(player, fireball, JutsuData.get(fireball)) == JutsuCaster.Result.NO_SEALS,
                "seals work in a normal world");
        RunSettings s = RunSettings.classic();
        s.setRule(Rule.NO_SEALS, true);
        with(helper, s, () -> {
            helper.assertTrue(JutsuCaster.checkRequirements(player, fireball, JutsuData.get(fireball)) == JutsuCaster.Result.NO_SEALS,
                    "no hand seals: the fireball can't be woven");
            helper.assertFalse(JutsuCaster.checkRequirements(player, sealless, JutsuData.get(sealless)) == JutsuCaster.Result.NO_SEALS,
                    "a jutsu without seals still works: " + sealless);
            d.talents().set(List.of("sealless"));
            helper.assertTrue(RunRules.sealless(player), "the Sealless gift");
            helper.assertFalse(JutsuCaster.checkRequirements(player, fireball, JutsuData.get(fireball)) == JutsuCaster.Result.NO_SEALS,
                    "lets its owner weave anyway");
        });
        d.talents().set(List.of());
        helper.assertFalse(Rule.NO_SEALS.quirkable(), "a world never springs No hand seals on you as a quirk");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_run", timeoutTicks = 200)
    public static void freeBeastsRoamAndNobodyIsBornAJinchuriki(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData d = ProgressGameTests.data(player);
        ServerLevel level = helper.getLevel();
        RunSettings sure = RunSettings.classic();
        sure.setJinchuriki(1f);
        with(helper, sure, () -> helper.assertTrue(near(RunRules.bornJinchurikiChance(), 1f), "born jinchūriki 100 %"));
        RunSettings never = RunSettings.classic();
        never.setJinchuriki(0f);
        with(helper, never, () -> helper.assertTrue(BijuSystem.maybeBornJinchuriki(player, d, 0f, RandomSource.create(1L)) == 0,
                "0 %: never, even on the luckiest roll"));
        RunSettings free = RunSettings.classic();
        free.setJinchuriki(1f);
        free.setRule(Rule.FREE_BEASTS, true);
        with(helper, free, () -> {
            helper.assertTrue(RunRules.bornJinchurikiChance() == 0f, "free beasts: nobody is born a jinchūriki");
            helper.assertTrue(BijuSystem.maybeBornJinchuriki(player, d, 0f, RandomSource.create(1L)) == 0, "not even at 100 %");
            try {
                WorldHistory h = HistoryRoll.roll(level, 7L);
                for (int t = 1; t <= 9; t++) {
                    helper.assertTrue(h.beasts[t] == WorldHistory.BeastState.FREE, "the " + t + "-tails roams free: " + h.beasts[t]);
                }
            } finally {
                HistoryRoll.clear(level);
            }
        });
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_run")
    public static void aWorldMayRollAQuirk(GameTestHelper helper) {
        RunSettings always = RunSettings.classic();
        always.setQuirkChance(1f);
        RunSettings.Rule quirk = RunEvents.rollQuirk(always, 5L);
        helper.assertTrue(quirk != null && always.quirk() == quirk && always.has(quirk), "quirk chance 100 %: a rule turns on");
        helper.assertTrue(quirk != Rule.NO_SEALS, "never No hand seals");
        RunSettings again = RunSettings.classic();
        again.setQuirkChance(1f);
        helper.assertTrue(RunEvents.rollQuirk(again, 5L) == quirk, "the same seed, the same quirk");
        for (long seed = 0; seed < 30; seed++) {
            RunSettings none = RunSettings.classic();
            helper.assertTrue(RunEvents.rollQuirk(none, seed) == null, "quirk chance 0: none");
        }
        RunSettings full = RunSettings.classic();
        full.setQuirkChance(1f);
        for (Rule r : Rule.values()) {
            full.setRule(r, r.quirkable());
        }
        helper.assertTrue(RunEvents.rollQuirk(full, 5L) == null, "nothing left to spring: no quirk");
        RunSettings dropped = RunSettings.classic();
        dropped.setQuirkChance(1f);
        Rule q = RunEvents.rollQuirk(dropped, 9L);
        dropped.setRule(q, false);
        helper.assertTrue(dropped.quirk() == null && !dropped.has(q), "a cheat can switch the quirk off");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_run_days", timeoutTicks = 120)
    public static void longDaysHalveTheSun(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        GameRules.BooleanValue daylight = level.getGameRules().getRule(GameRules.RULE_DAYLIGHT);
        boolean wasOn = daylight.get();
        RunSettings s = RunSettings.classic();
        s.setRule(Rule.LONG_DAYS, true);
        RunEvents.changed(server, s);
        daylight.set(true, server);
        long day0 = level.getDayTime();
        helper.runAfterDelay(60, () -> {
            long passed = level.getDayTime() - day0;
            daylight.set(wasOn, server);
            RunEvents.changed(server, RunSettings.classic());
            helper.assertTrue(passed >= 26 && passed <= 34, "60 ticks of a long day move the sun about 30: " + passed);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- the run card, the title screen and commands

    @GameTest(template = "empty", batch = "noirm_run")
    public static void theRunCardNamesAChildOfFate(GameTestHelper helper) {
        FakePlayer p = newcomer(helper, "noirm_fated");
        ShinobiData d = data(p);
        CharacterCreator.beginFirstJoin(p, d);
        CreatorData c = d.creator();
        RunData runs = RunData.get(helper.getLevel().getServer());
        try {
            RunCard card = RunCards.record(p, d, c, 0);
            helper.assertTrue(card.childOfFate() && card.rerollsUsed() == 0, "no rerolls used: a Child of Fate");
            helper.assertTrue(card.rerollsGiven() == RunSettings.current().totalRolls(), "the rerolls the world gave");
            helper.assertTrue(card.picks().stream().anyMatch(pick -> pick.category().equals("clan")), "the card shows the clan");
            helper.assertTrue(card.picks().stream().anyMatch(pick -> pick.category().equals("births")), "and the birth");
            helper.assertTrue(runs.card(p.getUUID()) != null, "the world keeps it");
            helper.assertTrue(card.rarest() != null, "and names the rarest pull");
            CharacterCreator.reroll(p, d);
            RunCard spent = RunCards.record(p, d, c, 3);
            helper.assertTrue(!spent.childOfFate() && spent.rerollsUsed() == 1, "one reroll: no title");
            helper.assertTrue(spent.picks().stream().anyMatch(pick -> pick.category().equals("jinchuriki") && pick.label().equals("biju.noirm.3")),
                    "a born jinchūriki shows the beast");
            helper.assertTrue(RunCard.load(spent.save()).equals(spent), "cards are saved whole");
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            spent.write(buf);
            helper.assertTrue(RunCard.read(buf).equals(spent), "and sent whole");
        } finally {
            runs.removeCard(p.getUUID());
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_run")
    public static void theTitleScreenReadsTheSameData(GameTestHelper helper) {
        RunCatalog jar = RunCatalog.fromJar();
        RunCatalog server = RunCatalog.server();
        for (Category c : Category.values()) {
            Set<String> a = jar.items(c).stream().map(RunOdds.Item::id).collect(java.util.stream.Collectors.toSet());
            Set<String> b = server.items(c).stream().map(RunOdds.Item::id).collect(java.util.stream.Collectors.toSet());
            helper.assertTrue(!a.isEmpty() && a.equals(b), "the world table sees the same " + c.key() + " as the server: " + a.size() + " vs " + b.size());
        }
        helper.assertTrue(near(jar.canonShare(), server.canonShare()), "and the same canon share");
        String uchiha = "uchiha";
        helper.assertTrue(jar.tierOf(Category.CLANS, uchiha) == RunCatalog.tierNow(Category.CLANS, uchiha), "the same tiers");
        helper.assertTrue(near(jar.chance(RunSettings.classic(), Category.BIRTHS, Births.VILLAGE),
                RunCatalog.chanceNow(Category.BIRTHS, Births.VILLAGE)), "and the same odds");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_run")
    public static void runCommandsChangeTheWorld(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        net.minecraft.commands.CommandSourceStack source = server.createCommandSourceStack().withSuppressedOutput().withPermission(4);
        com.noirm.science.TechAge age = com.noirm.science.TechAge.of(server);
        try {
            server.getCommands().performPrefixedCommand(source, "noirm run preset chaos");
            helper.assertTrue(RunSettings.current().preset() == RunPreset.CHAOS, "/noirm run preset chaos");
            server.getCommands().performPrefixedCommand(source, "noirm run rolls clan 8");
            helper.assertTrue(RunSettings.current().rolls(Part.CLAN) == 8 && RunSettings.current().preset() == RunPreset.CUSTOM, "rolls");
            server.getCommands().performPrefixedCommand(source, "noirm run rule long_days true");
            helper.assertTrue(RunSettings.current().has(Rule.LONG_DAYS), "rule");
            server.getCommands().performPrefixedCommand(source, "noirm run item clans uchiha 0");
            helper.assertTrue(RunSettings.current().item(Category.CLANS, "uchiha") == 0f, "item");
            server.getCommands().performPrefixedCommand(source, "noirm run canonshare 60");
            helper.assertTrue(near(RunSettings.current().canonShareSetting(), 0.6f), "canon share");
            server.getCommands().performPrefixedCommand(source, "noirm run era boruto");
            helper.assertTrue(RunSettings.current().era() == RunSettings.Era.BORUTO, "era");
            RunSettings hard = RunSettings.preset(RunPreset.HARD_LIFE);
            server.getCommands().performPrefixedCommand(source, "noirm run load " + hard.toCode(""));
            helper.assertTrue(RunSettings.current().equals(hard), "a code loads every setting");
            helper.assertTrue(server.getCommands().performPrefixedCommand(source, "noirm run odds clans") > 0, "odds lists");
            helper.assertTrue(server.getCommands().performPrefixedCommand(source, "noirm run") > 0, "the summary shows");
        } finally {
            RunEvents.changed(server, RunSettings.classic());
            com.noirm.science.TechAge.set(server, age);
        }
        helper.succeed();
    }
}
