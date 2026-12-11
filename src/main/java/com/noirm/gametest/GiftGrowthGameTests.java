package com.noirm.gametest;

import com.mojang.authlib.GameProfile;
import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.entity.SparringNinja;
import com.noirm.gifts.GiftGrowth;
import com.noirm.gifts.GiftRules;
import com.noirm.gifts.Gifts;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.master.MasterPerks;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.traits.NpcTalents;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import com.noirm.traits.Talent;
import com.noirm.traits.Talents;
import com.noirm.training.Supplementary;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Trait growth (docs/WAVE_UNIQUE_RUNS.md, wave 5): tiers scale only a gift's good side, training grows gifts up to IV,
 * masters raise them (V needs a master), combinations awaken, flaws overcome flip into strengths, a death rarely
 * costs a tier, crew mates grow too, the sheet's synergies, rods and memory at higher tiers, and the commands.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GiftGrowthGameTests {
    private GiftGrowthGameTests() {}

    private static FakePlayer player(GameTestHelper helper, String name) {
        TestKit.floor(helper);
        FakePlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0f, 90f);
        return p;
    }

    private static ShinobiData data(FakePlayer p) {
        return ShinobiCapability.get(p).orElseThrow();
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.0005f;
    }

    @GameTest(template = "empty", batch = "noirm_growth")
    public static void tiersMultiplyOnlyAGiftsGoodSide(GameTestHelper helper) {
        // Long Limbs: parry_window +0.15, melee_damage +0.05, xp_speed -0.1 (the cost)
        EnumMap<Perk, Float> one = Perks.resolve(Map.of(), List.of("long_limbs"));
        EnumMap<Perk, Float> three = Perks.resolve(Map.of(), List.of("long_limbs#3"));
        helper.assertTrue(near(one.get(Perk.PARRY_WINDOW), 0.15f) && near(three.get(Perk.PARRY_WINDOW), 0.15f * GiftGrowth.scale(3)),
                "tier III scales the good side: " + three);
        helper.assertTrue(near(three.get(Perk.XP_SPEED), -0.1f), "the cost stays: " + three.get(Perk.XP_SPEED));
        EnumMap<Perk, Float> flaw = Perks.resolve(Map.of(), List.of("bad_knees#5"));
        helper.assertTrue(near(flaw.get(Perk.XP_SPEED), -0.25f), "flaws have no tiers: " + flaw);
        helper.assertTrue(GiftGrowth.scale(1) == 1f && GiftGrowth.scale(5) > GiftGrowth.scale(4), "five rising scales");
        helper.assertTrue(Talents.bare("?keen_eyes#4").equals("keen_eyes") && Talents.tier("keen_eyes#4") == 4 && Talents.tier("keen_eyes") == 1,
                "the tier mark reads and strips");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_growth")
    public static void trainingGrowsGiftsUpToFourButNotFive(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_growth_train");
        ShinobiData data = data(p);
        data.talents().set(List.of("thick_skin", "keen_eyes")); // Body (taijutsu linked), Mind (not)
        GiftGrowth.trained(p, data, "taijutsu", GiftGrowth.threshold(2) / 2);
        helper.assertTrue(data.talents().tier("thick_skin") == 2, "a linked stat: tier II for Thick Skin (" + data.talents().growth("thick_skin") + ")");
        helper.assertTrue(data.talents().tier("keen_eyes") == 1 && data.talents().growth("keen_eyes") == GiftGrowth.threshold(2) / 2,
                "every other gift grows at half the rate: " + data.talents().growth("keen_eyes"));
        GiftGrowth.trained(p, data, "taijutsu", 2000);
        helper.assertTrue(data.talents().tier("thick_skin") == 4, "growth alone stops at IV: " + data.talents().tier("thick_skin"));
        helper.assertTrue(Perks.totals(data).get(Perk.DAMAGE_TAKEN) < -0.05f * GiftGrowth.scale(4) + 0.001f, "the totals follow the tier");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_growth")
    public static void aMasterRaisesAGiftAsALesson(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_growth_master");
        ShinobiData data = data(p);
        data.talents().set(List.of("thick_skin", "keen_eyes"));
        data.talents().setTier("thick_skin", 4);
        data.talents().setGrowth("thick_skin", GiftGrowth.threshold(5) - 1);
        helper.assertTrue(GiftGrowth.masterPick(data, "might_guy") == null, "V needs all the growth first");
        data.talents().setGrowth("thick_skin", GiftGrowth.threshold(5));
        helper.assertTrue("thick_skin".equals(GiftGrowth.masterPick(data, "might_guy")), "Guy raises Body gifts");
        helper.assertTrue(GiftGrowth.masterPick(data, "kakashi") == null, "Kakashi doesn't (Mind and Craft), and Keen Eyes isn't halfway");
        data.talents().setGrowth("keen_eyes", GiftGrowth.threshold(2) / 2);
        helper.assertTrue("keen_eyes".equals(GiftGrowth.masterPick(data, "kakashi")), "halfway to II: Kakashi can raise Keen Eyes");
        ResourceLocation guy = Noirm.id("might_guy");
        MasterDefinition def = MasterData.get(guy);
        helper.assertTrue(def != null, "Guy's file loads");
        MasterDefinition.Lesson lesson = def.lesson("raise_gift").orElse(null);
        helper.assertTrue(lesson != null && lesson.ryo() > 0 && MasterPerks.known(lesson), "every master teaches Raise a gift, for a price");
        helper.assertTrue(MasterPerks.serviceBlocker(p, data, guy, lesson) == null, "nothing blocks it");
        helper.assertTrue(MasterPerks.perform(p, data, guy, def, lesson) && data.talents().tier("thick_skin") == 5, "the lesson: Thick Skin V");
        helper.assertTrue(MasterPerks.serviceBlocker(p, data, guy, lesson) != null, "nothing left for Guy to raise");
        for (String m : GiftGrowth.rules().masters().keySet()) {
            MasterDefinition d = MasterData.get(Noirm.id(m));
            helper.assertTrue(d != null && d.lesson("raise_gift").isPresent(), m + " teaches Raise a gift");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_growth")
    public static void combinationsAwakenWhenEveryPartIsThere(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_growth_combo");
        ShinobiData data = data(p);
        data.talents().set(List.of("keen_eyes", "?cold_reader"));
        data.talents().setTier("keen_eyes", 3);
        helper.assertTrue(GiftGrowth.checkCombos(p, data).isEmpty(), "Cold Reader is still tier I");
        data.talents().setTier("cold_reader", 2);
        helper.assertTrue(GiftGrowth.checkCombos(p, data).contains("true_sight") && data.talents().isEarned("true_sight"),
                "Keen Eyes III + Cold Reader II = True Sight, earned not born");
        helper.assertFalse(data.talents().isHidden("cold_reader"), "a combination shows you its parts");
        data.talents().set(List.of("lightning_rod", "storm_born"));
        data.talents().setTier("lightning_rod", 3);
        data.talents().setTier("storm_born", 2);
        helper.assertTrue(GiftGrowth.checkCombos(p, data).isEmpty(), "Storm Heart also needs lightning");
        data.identity().addNature(Nature.LIGHTNING, 1f);
        helper.assertTrue(GiftGrowth.checkCombos(p, data).contains("storm_heart"), "with lightning it awakens");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_growth")
    public static void everyRecipeAndFlipNamesRealGifts(GameTestHelper helper) {
        Map<String, Talent> combos = Talents.combos();
        helper.assertTrue(combos.size() >= 50, "about fifty combinations: " + combos.size());
        combos.forEach((id, c) -> {
            helper.assertTrue(c.weight() == 0 && c.recipe().size() >= 2, id + ": never rolled, two parts or more");
            c.recipe().forEach((part, tier) -> {
                Talent t = Talents.get(part);
                helper.assertTrue(t != null && t.kind() != Talent.Kind.NEGATIVE && t.weight() > 0 && tier >= 1 && tier <= 5,
                        id + ": a real born gift " + part);
            });
        });
        long flaws = Talents.all().values().stream().filter(t -> t.kind() == Talent.Kind.NEGATIVE).count();
        Map<String, String> flips = GiftGrowth.rules().flips();
        helper.assertTrue(flips.size() == flaws, "every flaw can flip: " + flips.size() + " of " + flaws);
        flips.forEach((flaw, to) -> {
            Talent f = Talents.get(flaw), t = Talents.get(to);
            helper.assertTrue(f != null && f.kind() == Talent.Kind.NEGATIVE && t != null && t.kind() == Talent.Kind.POSITIVE && t.weight() == 0,
                    flaw + " flips into a gift nobody is born with: " + to);
        });
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_growth")
    public static void aFlawOvercomeFlipsIntoItsStrength(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_growth_flip");
        ShinobiData data = data(p);
        data.talents().set(List.of("bad_knees", "fleet_footed"));
        List<String> cured = Gifts.trained(p, data, "speed", 10);
        helper.assertTrue(cured.contains("bad_knees") && !data.talents().has("bad_knees"), "speed training wore Bad Knees away");
        helper.assertTrue(data.talents().has("spring_legs") && data.talents().isEarned("spring_legs"), "it flipped into Spring Legs");
        helper.assertTrue(data.talents().growth("fleet_footed") > 0, "the same training grew Fleet-Footed");
        helper.succeed();
    }

    /** The fix: Control and Willpower training never counted toward cures (only the five body stats did). */
    @GameTest(template = "empty", batch = "noirm_growth")
    public static void controlTrainingWearsFlawsAwayToo(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_growth_control");
        ShinobiData data = data(p);
        data.talents().set(List.of("shaky_control"));
        Supplementary.grant(p, data, Supplementary.Stat.CONTROL, 200000f);
        helper.assertFalse(data.talents().has("shaky_control"), "Control training cured Shaky Control (CTL " + data.getControl() + ")");
        helper.assertTrue(data.talents().has("hard_earned_control"), "and it flipped");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_growth")
    public static void aDeathRarelyCostsATier(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_growth_death");
        ShinobiData data = data(p);
        data.talents().set(List.of("thick_skin"));
        data.talents().setTier("thick_skin", 3);
        try {
            GiftGrowth.forceLoseRoll = 0.5f;
            helper.assertTrue(GiftGrowth.death(p, data, p.getRandom()) == null && data.talents().tier("thick_skin") == 3, "most deaths cost nothing");
            GiftGrowth.forceLoseRoll = 0f;
            helper.assertTrue("thick_skin".equals(GiftGrowth.death(p, data, p.getRandom())) && data.talents().tier("thick_skin") == 2,
                    "a rare one knocks a gift down a tier");
            helper.assertTrue(data.talents().has("thick_skin"), "the gift itself stays");
            helper.assertTrue(GiftGrowth.rules().loseChance() > 0f && GiftGrowth.rules().loseChance() <= 0.05f, "rarely");
        } finally {
            GiftGrowth.forceLoseRoll = -1f;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_growth_crew")
    public static void crewMatesGiftsGrowWithTheirStats(GameTestHelper helper) {
        TestKit.floor(helper);
        SparringNinja n = helper.spawn(NoirmEntities.SPARRING_NINJA.get(), new Vec3(1.5, 1, 1.5));
        n.setNoAi(true);
        NpcTalents.set(n, List.of("thick_skin", "bad_knees"));
        float before = Perks.totals(n).getOrDefault(Perk.DAMAGE_TAKEN, 0f);
        GiftGrowth.allyTrained(n, "vitality", GiftGrowth.threshold(2) / 2);
        helper.assertTrue(NpcTalents.of(n).contains("thick_skin#2") && NpcTalents.of(n).contains("bad_knees"),
                "Thick Skin II on the ninja; a flaw doesn't grow: " + NpcTalents.of(n));
        GiftGrowth.allyTrained(n, "vitality", 5000);
        helper.assertTrue(NpcTalents.of(n).contains("thick_skin#" + GiftGrowth.ALLY_MAX_TIER), "crew mates stop at IV: " + NpcTalents.of(n));
        Perks.forget(n);
        helper.assertTrue(Perks.totals(n).getOrDefault(Perk.DAMAGE_TAKEN, 0f) < before - 0.01f, "their totals follow: " + before + " -> " + Perks.totals(n));
        n.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_growth")
    public static void theSheetPointsOutSynergies(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_growth_sheet");
        ShinobiData data = data(p);
        data.talents().set(List.of("thick_skin", "high_pain_threshold"));
        List<Component> lines = GiftGrowth.synergies(data);
        helper.assertTrue(lines.stream().anyMatch(l -> l.getString().contains("✔") || l.getString().contains("(I)")),
                "Living Wall stirs (both parts, tiers short): " + lines.stream().map(Component::getString).toList());
        helper.assertTrue(lines.size() >= 2, "and the two share damage taken: " + lines.size());
        data.talents().set(List.of("?thick_skin", "high_pain_threshold"));
        helper.assertTrue(GiftGrowth.synergies(data).stream().noneMatch(l -> l.getString().contains("(I)")), "a hidden part keeps the recipe secret");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_growth")
    public static void rodsAndMemoryGetBetterWithTiers(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_growth_rule");
        ShinobiData data = data(p);
        data.talents().set(List.of("fire_rod", "photographic_memory"));
        helper.assertTrue(near(GiftRules.rodCatch(p, Nature.FIRE), GiftRules.ROD_CATCH), "tier I: the old 35 %");
        helper.assertTrue(GiftRules.watchesToLearn(p) == GiftRules.WATCHES_TO_LEARN, "tier I: three watches");
        data.talents().setTier("fire_rod", 5);
        data.talents().setTier("photographic_memory", 3);
        helper.assertTrue(near(GiftRules.rodCatch(p, Nature.FIRE), GiftRules.ROD_CATCH_MAX), "tier V catches more, capped: " + GiftRules.rodCatch(p, Nature.FIRE));
        helper.assertTrue(GiftRules.watchesToLearn(p) == 2, "tier III: two watches");
        data.talents().setTier("photographic_memory", 5);
        helper.assertTrue(GiftRules.watchesToLearn(p) == 1, "tier V: one");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_growth_command", timeoutTicks = 60)
    public static void growthCommandsDoWhatTheySay(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_growth_cmd");
        ShinobiData data = data(p);
        data.talents().set(List.of("keen_eyes", "bad_knees"));
        CommandSourceStack source = p.createCommandSourceStack().withPermission(4).withSuppressedOutput();
        var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        try {
            dispatcher.execute("noirm gift tier keen_eyes 3", source);
            helper.assertTrue(data.talents().tier("keen_eyes") == 3, "tier");
            dispatcher.execute("noirm gift grow keen_eyes 1000", source);
            helper.assertTrue(data.talents().tier("keen_eyes") == 4, "grow (to IV, not V)");
            dispatcher.execute("noirm gift combo true_sight", source);
            helper.assertTrue(data.talents().has("true_sight"), "combo");
            dispatcher.execute("noirm gift flip bad_knees", source);
            helper.assertTrue(!data.talents().has("bad_knees") && data.talents().has("spring_legs"), "flip");
            dispatcher.execute("noirm gift lesson kakashi", source);
            helper.assertTrue(data.talents().tier("keen_eyes") == 5, "lesson: Keen Eyes V");
            dispatcher.execute("noirm gift lose", source);
            dispatcher.execute("noirm gift synergy", source);
            dispatcher.execute("noirm gift combos all", source);
            dispatcher.execute("noirm gift", source);
        } catch (Exception e) {
            throw new IllegalStateException("a /noirm gift command failed: " + e.getMessage(), e);
        }
        helper.succeed();
    }
}
