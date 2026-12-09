package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.Bloodline;
import com.noirm.clan.BloodlineRules;
import com.noirm.clan.Bloodlines;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.clan.ClanIdentity;
import com.noirm.clan.ClanOdds;
import com.noirm.clan.ClanSystem;
import com.noirm.clan.Lineage;
import com.noirm.clan.Nature;
import com.noirm.creator.GeneticRoll;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Bloodlines (docs/WAVE_UNIQUE.md Part A): one or two clans, per-perk genetics, what sleeps in the blood. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BloodlineGameTests {
    private static final String BATCH = "noirm_bloodline";
    private static final int ROLLS = 3000;

    private BloodlineGameTests() {}

    private static Clan canon(GameTestHelper helper, String id) {
        Clan clan = ClanData.canon(id).orElse(null);
        if (clan == null) {
            throw new IllegalStateException("missing canon clan " + id);
        }
        return clan;
    }

    /** Draws canon clans by the real clan odds (no generated clans: nothing is added to the world). */
    private static Supplier<Clan> canonPicker(RandomSource random) {
        List<Clan> canon = ClanData.canonClans();
        ClanOdds odds = ClanOdds.get();
        int total = canon.stream().mapToInt(odds::weight).sum();
        return () -> {
            int r = random.nextInt(total);
            for (Clan c : canon) {
                r -= odds.weight(c);
                if (r < 0) {
                    return c;
                }
            }
            return canon.get(0);
        };
    }

    private static ShinobiData data(Player player) {
        return ShinobiCapability.get(player).orElseThrow();
    }

    // ---------------------------------------------------------------- pure vs mixed

    @GameTest(template = "empty", batch = BATCH)
    public static void rollsArePureOrTwoClans(GameTestHelper helper) {
        RandomSource random = RandomSource.create(42);
        Supplier<Clan> picker = canonPicker(random);
        int pure = 0;
        for (int i = 0; i < ROLLS; i++) {
            Bloodline b = Bloodlines.roll(picker, random);
            if (b.isPure()) {
                pure++;
                Clan clan = canon(helper, b.dominant());
                helper.assertTrue(b.perks().equals(new java.util.TreeMap<>(clan.perks())), "a pure " + clan.id() + " has every perk of the clan");
                helper.assertTrue(b.traits().containsAll(clan.traits()), "a pure character keeps every trait");
                helper.assertTrue(b.dormantKekkei().isEmpty(), "nothing sleeps in pure blood");
            } else {
                helper.assertTrue(!b.second().equals(b.dominant()), "a mixed character has two different clans");
                helper.assertTrue(b.father().equals(b.dominant()) != b.mother().equals(b.dominant()), "one parent is dominant");
            }
            helper.assertTrue(b.chakraColor() != 0, "everyone rolls a chakra colour");
        }
        float share = pure / (float) ROLLS;
        float expected = BloodlineRules.get().pureChance();
        helper.assertTrue(share > expected - 0.05f && share < expected + 0.08f, "pure share " + share + " near " + expected);
        helper.assertTrue(share < 0.5f, "most characters roll two clans");
        helper.succeed();
    }

    // ---------------------------------------------------------------- per-perk inheritance

    @GameTest(template = "empty", batch = BATCH)
    public static void eachPerkComesFromOneParent(GameTestHelper helper) {
        Clan uzumaki = canon(helper, "uzumaki");
        Clan hozuki = canon(helper, "hozuki");
        Set<Map<String, Float>> seen = new HashSet<>();
        int fromDominant = 0;
        int picks = 0;
        for (int seed = 0; seed < 400; seed++) {
            Bloodline b = Bloodlines.mix(uzumaki, hozuki, true, RandomSource.create(seed));
            Map<String, Float> perks = b.perks();
            seen.add(perks);
            Set<String> keys = new HashSet<>(uzumaki.perks().keySet());
            keys.addAll(hozuki.perks().keySet());
            for (String key : keys) {
                long kept = b.picks().stream().filter(p -> p.key().equals(key) && p.kept() && p.source() != Bloodline.SPECIAL).count();
                helper.assertTrue(kept <= 1, key + " is inherited from one parent at most");
                Float u = uzumaki.perks().get(key);
                Float h = hozuki.perks().get(key);
                b.picks().stream().filter(p -> p.key().equals(key) && p.kept() && p.source() != Bloodline.SPECIAL).forEach(p ->
                        helper.assertTrue(Float.valueOf(p.value()).equals(p.source() == Bloodline.DOMINANT ? u : h),
                                key + " = the parent's own value, never more"));
                if (u != null && h != null) { // both parents have it: always inherited, from one of them
                    helper.assertTrue(kept == 1, key + " both parents carry is always inherited");
                }
            }
            for (Bloodline.PerkPick p : b.picks()) { // perks both parents carry: who passed it on
                if (p.kept() && p.source() != Bloodline.SPECIAL && uzumaki.perks().containsKey(p.key()) && hozuki.perks().containsKey(p.key())) {
                    picks++;
                    fromDominant += p.source() == Bloodline.DOMINANT ? 1 : 0;
                }
            }
            // the Hōzuki's hydrification perk sleeps with the kekkei genkai
            helper.assertTrue(b.picks().stream().noneMatch(p -> p.key().equals("water_dodge") && p.source() == Bloodline.SECOND),
                    "the second clan's kekkei genkai perk waits for it to awaken");
            helper.assertTrue("hydrification".equals(b.dormantKekkei()), "Hōzuki's kekkei genkai sleeps in a Uzumaki-dominant child");
            helper.assertTrue("tide_seal".equals(b.special()), "Hōzuki + Uzumaki is a half-blood special");
        }
        helper.assertTrue(seen.size() > 100, "children of the same pair differ (" + seen.size() + " distinct perk sets)");
        float share = fromDominant / (float) picks;
        helper.assertTrue(share > 0.5f && share < 0.75f, "the dominant parent passes most perks: " + share);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void specialsAndRarePairs(GameTestHelper helper) {
        Bloodline first = Bloodlines.mix(canon(helper, "senju"), canon(helper, "uzumaki"), true, RandomSource.create(7));
        helper.assertTrue("blood_of_the_first".equals(first.special()), "Senju + Uzumaki: Blood of the First");
        helper.assertTrue(first.picks().stream().anyMatch(p -> p.source() == Bloodline.SPECIAL && p.key().equals("medical_power")),
                "the special adds its perks");
        helper.assertTrue(first.rarePair(), "Senju + Uzumaki is a rare pair");
        Bloodline truce = Bloodlines.mix(canon(helper, "uchiha"), canon(helper, "senju"), false, RandomSource.create(8));
        helper.assertTrue("brothers_truce".equals(truce.special()) && truce.rarePair(), "Uchiha + Senju: rare, with its special");
        Bloodline plain = Bloodlines.mix(canon(helper, "nara"), canon(helper, "inuzuka"), true, RandomSource.create(9));
        helper.assertTrue(plain.special().isEmpty() && !plain.rarePair(), "an ordinary pair has neither");
        helper.succeed();
    }

    // ---------------------------------------------------------------- rare pairs are rare

    @GameTest(template = "empty", batch = BATCH)
    public static void rarePairsAreVeryRare(GameTestHelper helper) {
        // Parents drawn only from Senju and Uchiha: without the rule half the mixed rolls would be the pair.
        RandomSource random = RandomSource.create(11);
        Clan senju = canon(helper, "senju");
        Clan uchiha = canon(helper, "uchiha");
        Supplier<Clan> rivals = () -> random.nextBoolean() ? senju : uchiha;
        int pairs = 0;
        for (int i = 0; i < ROLLS; i++) {
            Bloodline b = Bloodlines.roll(rivals, random);
            if (!b.isPure()) {
                pairs++;
                helper.assertTrue(b.rarePair(), "a Senju-Uchiha child is marked a rare pair");
            }
        }
        float keep = BloodlineRules.get().rarePair("senju", "uchiha").orElseThrow().keep();
        // P(kept within 8 tries) ≈ 1 − (1 − keep/2)^8 of the mixed rolls (~15 % at keep 0.04)
        float share = pairs / (float) ROLLS;
        helper.assertTrue(share < 0.25f, "even forced together, rival clans rarely have a child: " + share);
        helper.assertTrue(pairs > 0, "but it is possible");
        // with the real odds the pair is a tiny fraction of all rolls
        RandomSource r2 = RandomSource.create(12);
        Supplier<Clan> picker = canonPicker(r2);
        int real = 0;
        for (int i = 0; i < ROLLS * 3; i++) {
            Bloodline b = Bloodlines.roll(picker, r2);
            if (b.hasRare("senju", "uchiha")) {
                real++;
            }
        }
        float unfiltered = 2f * ClanOdds.get().chance(senju, ClanData.canonClans()) * ClanOdds.get().chance(uchiha, ClanData.canonClans())
                * (1f - BloodlineRules.get().pureChance());
        helper.assertTrue(real / (ROLLS * 3f) < unfiltered * keep * 4f + 0.001f,
                "Senju-Uchiha children: " + real + " of " + ROLLS * 3 + " (unfiltered would be ~" + unfiltered + ")");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the dormant kekkei genkai

    @GameTest(template = "empty", batch = "noirm_bloodline_dormant")
    public static void dormantKekkeiGenkaiAwakensInACrisis(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = data(player);
        Clan hyuga = canon(helper, "hyuga");
        Clan uchiha = canon(helper, "uchiha");
        Bloodline blood = Bloodlines.mix(hyuga, uchiha, true, RandomSource.create(3));
        ClanSystem.assign(player, data, hyuga, blood, uchiha);
        ClanIdentity id = data.identity();
        helper.assertTrue(id.hasByakugan() && data.eyes().hasByakugan(), "the dominant Hyūga's Byakugan works from the start");
        helper.assertTrue(!id.hasSharingan() && id.hasDormant(), "the Uchiha's Sharingan sleeps");
        helper.assertTrue("uchiha".equals(id.secondClanId()) && id.hasBlood("uchiha") && id.hasBlood("hyuga"), "both bloods");
        String miss = Bloodlines.onCrisis(player, data, 0.999f);
        helper.assertTrue(miss == null && id.dormantCrises() == 1 && id.hasDormant(), "a crisis that misses makes the next likelier");
        float before = BloodlineRules.get().dormant().after(0, false);
        helper.assertTrue(BloodlineRules.get().dormant().after(1, false) > before, "the odds grow with each crisis");
        String hit = Bloodlines.onCrisis(player, data, 0.0f);
        helper.assertTrue("title.noirm.awakening.bloodline".equals(hit), "a crisis wakes the blood");
        helper.assertTrue(id.hasSharingan() && !id.hasDormant() && data.eyes().sharinganStage() > 0, "the Sharingan awakens");
        helper.assertTrue(Lineage.of(player).orElseThrow().awakenedKekkei().equals("sharingan"), "the Lineage API sees it awake");
        helper.succeed();
    }

    // ---------------------------------------------------------------- natures

    @GameTest(template = "empty", batch = BATCH)
    public static void naturesAreBiasedByClan(GameTestHelper helper) {
        Clan uchiha = canon(helper, "uchiha");
        Clan hozuki = canon(helper, "hozuki");
        RandomSource random = RandomSource.create(5);
        int fire = 0;
        int water = 0;
        int[] counts = new int[4];
        for (int i = 0; i < ROLLS; i++) {
            Map<Nature, Float> u = Bloodlines.rollNatures(uchiha, null, random);
            if (u.getOrDefault(Nature.FIRE, 0f) > 0f) {
                fire++;
            }
            long elemental = u.keySet().stream().filter(n -> n.isBasic() && n.isElemental()).count();
            counts[(int) Math.min(3, elemental)]++;
            if (Bloodlines.rollNatures(hozuki, null, random).getOrDefault(Nature.WATER, 0f) > 0f) {
                water++;
            }
        }
        helper.assertTrue(fire / (float) ROLLS > 0.75f, "an Uchiha very likely gets Fire: " + fire);
        helper.assertTrue(water / (float) ROLLS > 0.85f, "a Hōzuki very likely gets Water: " + water);
        helper.assertTrue(counts[1] / (float) ROLLS > 0.84f, "most roll one affinity: " + counts[1]);
        float two = counts[2] / (float) ROLLS;
        helper.assertTrue(two > 0.06f && two < 0.14f, "about 10% roll two: " + two);
        float three = counts[3] / (float) ROLLS;
        helper.assertTrue(three > 0f && three < 0.03f, "about 1% roll three: " + three);
        Map<Nature, Float> uchihaFire = Bloodlines.bias(uchiha);
        helper.assertTrue(uchihaFire.get(Nature.FIRE) > 0.7f, "the Uchiha bias leans to Fire");
        // a mixed child leans to both
        Map<Nature, Float> mixed = Bloodlines.bias(uchiha, hozuki);
        helper.assertTrue(mixed.get(Nature.FIRE) > 0.35f && mixed.get(Nature.WATER) > 0.35f, "an Uchiha-Hōzuki leans to Fire and Water");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_bloodline_release")
    public static void twoBornNaturesCanFuseInACrisis(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = data(player);
        Clan plain = TestClans.PLAIN;
        Map<Nature, Float> natures = new EnumMap<>(Nature.class);
        natures.put(Nature.FIRE, 1.5f);
        natures.put(Nature.EARTH, 1.0f);
        Bloodline mei = new Bloodline(plain.id(), "", true, List.of(), List.of(), natures, "", "", false, 0x88CCFF, -1, -1, -1);
        ClanSystem.assign(player, data, plain, mei, null);
        helper.assertTrue(Bloodlines.releaseCandidates(data.identity()).contains(Nature.LAVA), "born Fire and Earth could become Lava");
        helper.assertTrue(Bloodlines.onCrisis(player, data, 0.999f) == null && data.identity().releaseCrises() == 1, "very rare: usually nothing");
        helper.assertTrue("title.noirm.awakening.release".equals(Bloodlines.onCrisis(player, data, 0.0f)), "but a crisis can fuse them");
        helper.assertTrue(data.identity().affinity(Nature.LAVA) >= 1.0f && "lava".equals(data.identity().awakenedRelease()), "Lava Release awakened");
        helper.assertTrue(Bloodlines.onCrisis(player, data, 0.0f) == null, "only one release is awakened this way");
        // one born nature: nothing to fuse; a trained one doesn't count
        Player other = helper.makeMockPlayer();
        ShinobiData od = data(other);
        Bloodline single = new Bloodline(plain.id(), "", true, List.of(), List.of(), Map.of(Nature.WATER, 1.5f), "", "", false, 0, -1, -1, -1);
        ClanSystem.assign(other, od, plain, single, null);
        od.identity().addNature(Nature.LIGHTNING, 0.5f);
        helper.assertTrue(Bloodlines.releaseCandidates(od.identity()).isEmpty(), "trained natures don't fuse in a crisis");
        helper.succeed();
    }

    // ---------------------------------------------------------------- NPCs

    @GameTest(template = "empty", batch = "noirm_bloodline_npc", timeoutTicks = 200)
    public static void npcsCarryTwoClans(GameTestHelper helper) {
        SparringNinja ninja = helper.spawn(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 1.5f);
        Clan uzumaki = canon(helper, "uzumaki");
        Clan hozuki = canon(helper, "hozuki");
        Bloodline blood = Bloodlines.mix(uzumaki, hozuki, false, RandomSource.create(21));
        ninja.joinLineage(blood);
        helper.assertTrue("uzumaki".equals(ninja.clanId()) && "hozuki".equals(ninja.secondClanId()), "the ninja has both clans");
        helper.assertTrue(ninja.getName().getString().contains("Hōzuki"), "its name shows both clans: " + ninja.getName().getString());
        Map<Perk, Float> totals = Perks.totals(ninja);
        boolean pool = blood.perks().containsKey("chakra_pool");
        helper.assertTrue(pool == totals.containsKey(Perk.CHAKRA_POOL), "its perks are the blood's, not the full clan's");
        for (Map.Entry<Nature, Float> e : blood.natures().entrySet()) {
            helper.assertTrue(ninja.jutsuAffinity(e.getKey()) >= e.getValue(), "its natures are the rolled ones");
        }
        Lineage l = Lineage.of(ninja).orElseThrow();
        helper.assertTrue(l.clans().equals(List.of("uzumaki", "hozuki")) && "uzumaki".equals(l.motherClan()), "the Lineage API reads NPCs");
        CompoundTag tag = new CompoundTag();
        ninja.saveWithoutId(tag);
        SparringNinja copy = NoirmEntities.SPARRING_NINJA.get().create(helper.getLevel());
        copy.load(tag);
        helper.assertTrue("hozuki".equals(copy.secondClanId()) && copy.blood().perks().equals(blood.perks()), "the blood is saved");
        copy.discard();
        // NPCs who roll their own clan follow the same rules: most of a dozen are mixed
        List<SparringNinja> crowd = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) {
            crowd.add(helper.spawn(NoirmEntities.SPARRING_NINJA.get(), 0.5f + (i % 3), 1f, 0.5f + (i / 4) * 0.5f));
        }
        helper.succeedWhen(() -> {
            long rolled = crowd.stream().filter(n -> !n.clanId().isEmpty()).count();
            helper.assertTrue(rolled == crowd.size(), "every ninja rolled its blood");
            long mixed = crowd.stream().filter(n -> !n.secondClanId().isEmpty()).count();
            helper.assertTrue(mixed >= 3, "NPCs roll two clans too (" + mixed + " of 12)");
            crowd.forEach(Entity::discard);
            ninja.discard();
        });
    }

    // ---------------------------------------------------------------- old saves

    @GameTest(template = "empty", batch = BATCH)
    public static void oldSavesStayPure(GameTestHelper helper) {
        Clan uzumaki = canon(helper, "uzumaki");
        ClanIdentity old = new ClanIdentity();
        old.setFrom(uzumaki);
        CompoundTag tag = old.save();
        tag.remove("Lineage"); // as saved before bloodlines existed
        ClanIdentity loaded = new ClanIdentity();
        loaded.load(tag);
        helper.assertTrue(loaded.isPure() && loaded.secondClanId().isEmpty() && !loaded.hasDormant(), "an old character stays pure");
        helper.assertTrue(loaded.perks().equals(new java.util.TreeMap<>(uzumaki.perks())), "with the clan's full perks");
        helper.assertTrue("uzumaki".equals(loaded.lineage().dominant()) && loaded.lineage().natures().equals(uzumaki.natures()),
                "the Lineage view still works for old saves");
        GeneticRoll oldRoll = GeneticRoll.load(new GeneticRoll("uzumaki", 10, 10, 10, 10, 10).save());
        helper.assertTrue(!oldRoll.hasBlood(), "an old creator roll is the clan as its file says");
        // the cheat gives a second clan; a mixed identity saves and loads whole
        Player player = helper.makeMockPlayer();
        ShinobiData data = data(player);
        ClanSystem.assign(player, data, uzumaki);
        com.noirm.command.BloodlineCommand.giveSecond(player, data, uzumaki, canon(helper, "hozuki"));
        helper.assertTrue("hozuki".equals(data.identity().secondClanId()), "the cheat adds a second clan");
        helper.assertTrue(data.identity().affinity(Nature.WIND) >= 1.5f, "it keeps the natures you had");
        ClanIdentity round = new ClanIdentity();
        round.load(data.identity().save());
        helper.assertTrue("hozuki".equals(round.secondClanId()) && round.perks().equals(data.identity().perks())
                && round.lineage().picks().equals(data.identity().lineage().picks()), "a mixed identity saves and loads");
        // a born second clan is not an implant
        helper.assertTrue(com.noirm.dna.Genome.bloods(data) == 1, "no genetic load for a born second clan");
        helper.assertTrue(com.noirm.dna.Genome.implant(player, data, "hozuki", 0.9f, new com.noirm.dna.Genome.Context(true, true, 1f),
                RandomSource.create(1)) == com.noirm.dna.Genome.Result.OWN_BLOOD, "implanting your own second blood is refused");
        helper.succeed();
    }
}
