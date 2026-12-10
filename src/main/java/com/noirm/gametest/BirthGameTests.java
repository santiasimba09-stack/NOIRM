package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.ClanData;
import com.noirm.clan.ClanSystem;
import com.noirm.clan.Nature;
import com.noirm.creator.CharacterCreator;
import com.noirm.creator.CreatorData;
import com.noirm.dna.Engineered;
import com.noirm.dna.Kama;
import com.noirm.dna.Samples;
import net.minecraft.world.damagesource.DamageSource;
import com.noirm.dna.Births;
import com.noirm.dna.DnaData;
import com.noirm.dna.Genome;
import com.noirm.dna.HashiramaCells;
import com.noirm.player.ShinobiData;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static com.noirm.gametest.TestKit.floor;

/** Births: what a new character's body is (docs/WAVE_GENETICS.md, wave G1 "Born different"). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BirthGameTests {
    private BirthGameTests() {}

    /** A random source whose every float is {@code value}. */
    private static RandomSource fixed(float value) {
        return new LegacyRandomSource(11L) {
            @Override
            public float nextFloat() {
                return value;
            }
        };
    }

    private static ServerPlayer player(GameTestHelper helper, String clan) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setGameMode(GameType.SURVIVAL);
        ShinobiData data = ProgressGameTests.data(player);
        ClanSystem.assign(player, data, ClanData.canon(clan).orElseThrow());
        data.dna().clear();
        data.talents().set(List.of());
        return player;
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void birthsLoadAndVillageIsMostCommon(GameTestHelper helper) {
        for (String id : List.of("village", "test_subject", "perfect_clone", "rejects_nothing", "hashirama_survivor")) {
            helper.assertTrue(Births.exists(id), "birth " + id + " loaded");
        }
        float village = Births.share("village");
        for (String id : Births.all().keySet()) {
            helper.assertTrue(id.equals("village") || Births.share(id) < village, id + " is rarer than a village birth");
        }
        helper.assertTrue(village > 0.5f, "most people are born in a village: " + village);
        helper.assertTrue(Births.orVillage("").equals("village") && Births.orVillage("nonsense").equals("village"), "unknown = village");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void testSubjectIsBornWithExpressedDna(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        Births.apply(p, d, "test_subject", 1f, false, RandomSource.create(5L));
        DnaData dna = d.dna();
        helper.assertTrue(dna.birth().equals("test_subject"), "the birth is saved");
        helper.assertTrue(dna.implants().size() >= 1 && dna.implants().size() <= 2, "one or two clans in the body: " + dna.implants().size());
        for (DnaData.Implant implant : dna.implants()) {
            helper.assertFalse(implant.clan().equals("nara"), "never the born clan");
            helper.assertTrue(implant.expression() >= 1f, "fully expressed from birth");
        }
        Genome.tick(p, d, RandomSource.create(1L));
        helper.assertTrue(dna.implants().stream().allMatch(DnaData.Implant::jutsuGiven), "the blood remembers its techniques");
        helper.assertTrue(Perks.get(d, Perk.GENE_REJECTION) < 0f, "used to foreign blood");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void survivorIsBornWithCells(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        Births.apply(p, d, "hashirama_survivor", 1f, false, RandomSource.create(5L));
        helper.assertTrue(d.dna().hasCells(), "born carrying the cells");
        helper.assertTrue(Math.abs(d.dna().takeover() - HashiramaCells.START_TAKEOVER) < 0.01f, "takeover starts low");
        helper.assertTrue(d.identity().affinity(Nature.WOOD) > 0f, "Wood Release comes with them");
        float slower = HashiramaCells.perMinute(d, p.level().getGameTime());
        d.dna().setBirth("village", 1f);
        float normal = HashiramaCells.perMinute(d, p.level().getGameTime());
        helper.assertTrue(normal <= 0f || slower < normal, "the survivor's cells take over slower: " + slower + " vs " + normal);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void perfectCloneQualityGivesStatsAndSage(GameTestHelper helper) {
        helper.assertTrue(Births.cloneStats("perfect_clone", 1f) == 4 && Births.cloneStats("perfect_clone", 0.5f) == 2,
                "quality 1 adds 4 to each stat, 0.5 adds 2");
        helper.assertTrue(Births.cloneStats("village", 1f) == 0, "only clones get lab stats");
        helper.assertTrue(Births.hornChance(1f) > Births.hornChance(0.5f), "a better clone is likelier to get the horn");
        ServerPlayer c = player(helper, "nara");
        ShinobiData cd = ProgressGameTests.data(c);
        float before = cd.getTaijutsu();
        Births.apply(c, cd, "perfect_clone", 1f, false, fixed(0.99f));
        helper.assertTrue(Math.abs(cd.getTaijutsu() - before - 4f) < 0.01f, "the clone's +4 lands on the stats: " + cd.getTaijutsu());
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        Births.apply(p, d, "perfect_clone", 1f, false, fixed(0f)); // 0 < the horn chance: the full transformation
        helper.assertTrue(d.jutsu().knows(Births.SAGE_HORN), "the best clone learns the full Sage Transformation");
        ServerPlayer q = player(helper, "nara");
        ShinobiData e = ProgressGameTests.data(q);
        Births.apply(q, e, "perfect_clone", 0.5f, false, fixed(0.99f));
        helper.assertTrue(e.jutsu().knows(Births.SAGE_SHROUD) && !e.jutsu().knows(Births.SAGE_HORN), "a weaker clone gets the shroud");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void rejectsNothingAndTalentsChangeRejection(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        float base = Genome.rejectionChance(d, "uchiha", 0.9f, Genome.Context.BARE);
        d.talents().set(List.of("stable_genome"));
        float stable = Genome.rejectionChance(d, "uchiha", 0.9f, Genome.Context.BARE);
        helper.assertTrue(stable < base, "Stable Genome lowers rejection: " + stable + " vs " + base);
        d.talents().set(List.of());
        Births.apply(p, d, "rejects_nothing", 1f, false, RandomSource.create(3L));
        float shin = Genome.rejectionChance(d, "uchiha", 0.9f, Genome.Context.BARE);
        helper.assertTrue(shin <= base * 0.15f, "Shin's body rejects almost nothing: " + shin + " vs " + base);
        helper.assertTrue(Genome.threshold(d) >= 4.9f, "and carries far more load: " + Genome.threshold(d));
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void aNewBirthClearsTheOldBody(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        Births.apply(p, d, "hashirama_survivor", 1f, false, RandomSource.create(5L));
        Births.apply(p, d, "village", 1f, false, RandomSource.create(5L));
        helper.assertFalse(d.dna().hasCells(), "a village body carries no cells");
        helper.assertTrue(d.dna().implants().isEmpty(), "and no foreign blood");
        helper.assertTrue(Births.heat(d) == 0f, "and no lab records");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void aSecretBirthHidesUntilRevealed(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        Births.apply(p, d, "engineered_body", 1f, true, RandomSource.create(4L));
        helper.assertTrue(d.dna().birthSecret(), "the birth is a secret");
        helper.assertFalse(d.jutsu().knows(Noirm.id("engineered/limb_blade")), "its techniques wait for the reveal");
        helper.assertTrue(Births.heat(d) == 0f, "no one hunts a secret");
        helper.assertTrue(Births.describe(d).getString().contains(net.minecraft.network.chat.Component.translatable("birth.noirm.village").getString()),
                "a secret birth shows as a village birth");
        helper.assertTrue(Perks.get(d, Perk.MELEE_DAMAGE) > 0f || Perks.get(d, Perk.DAMAGE_TAKEN) != 0f, "but the body already works");
        helper.assertTrue(Births.reveal(p, d, "command"), "it can be revealed");
        helper.assertFalse(d.dna().birthSecret(), "no longer secret");
        helper.assertTrue(d.jutsu().knows(Noirm.id("engineered/limb_blade")), "the techniques come with the reveal");
        helper.assertTrue(Births.heat(d) > 0f, "and now someone is looking");
        helper.assertFalse(Births.reveal(p, d, "command"), "nothing left to reveal");
        Births.hide(p, d, 0.0);
        Births.tick(p, d);
        helper.assertFalse(d.dna().birthSecret(), "a secret comes out on its day");
        Births.hide(p, d, 3.0);
        Births.onCrisis(p, d);
        helper.assertFalse(d.dna().birthSecret(), "a crisis brings it out");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void aMakersKillSwitchFiresOnce(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        Births.apply(p, d, "village", 1f, false, RandomSource.create(4L));
        helper.assertFalse(Births.fireKillSwitch(p, d), "a village body has no maker");
        Births.apply(p, d, "perfect_clone", 1f, true, RandomSource.create(4L));
        helper.assertTrue(d.dna().killSwitch(), "Orochimaru left a switch in his clone");
        helper.assertTrue(Births.fireKillSwitch(p, d), "it fires");
        helper.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "you drop");
        helper.assertFalse(d.dna().birthSecret(), "and you learn what you are");
        helper.assertFalse(Births.fireKillSwitch(p, d), "only once");
        helper.assertTrue(Births.removeKillSwitch(d) && !d.dna().killSwitch(), "it can be taken out");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void mutantsGetOneMutation(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        Births.apply(p, d, "mutant", 1f, false, RandomSource.create(9L));
        String m = d.dna().mutation();
        helper.assertTrue(Births.get("mutant").body().mutations().containsKey(m), "a listed mutation: " + m);
        Births.apply(p, d, "village", 1f, false, RandomSource.create(9L));
        helper.assertTrue(d.dna().mutation().isEmpty(), "a village body has none");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void engineeredDialTradesAttackForDefence(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        helper.assertFalse(Engineered.setDial(p, d, 1f), "a born body has no dial");
        Births.apply(p, d, "engineered_body", 1f, false, RandomSource.create(4L));
        Engineered.setDial(p, d, 1f);
        float hit = Perks.get(d, Perk.MELEE_DAMAGE);
        float taken = Perks.get(d, Perk.DAMAGE_TAKEN);
        Engineered.setDial(p, d, 0f);
        helper.assertTrue(Perks.get(d, Perk.MELEE_DAMAGE) < hit, "full attack hits harder");
        helper.assertTrue(Perks.get(d, Perk.DAMAGE_TAKEN) < taken, "full defence takes less");
        p.setHealth(10f);
        helper.assertTrue(Engineered.lastStand(p, d, 50f) < 10f, "at full defence a killing blow leaves you standing");
        helper.assertTrue(Engineered.lastStand(p, d, 50f) == 50f, "once a minute");
        d.dna().setOverheat(99f);
        Engineered.shutdown(p, d);
        helper.assertTrue(Engineered.shutDown(p, d) && d.dna().overheat() == 0f, "an overheated body shuts down and cools");
        helper.assertTrue(Math.abs(d.dna().dial() - Engineered.DEFAULT_ATTACK) < 1e-4f, "and the dial falls back");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void kamaGrowsAndSwallowsChakra(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        Births.apply(p, d, "kama_born", 1f, true, RandomSource.create(4L));
        DamageSource magic = p.damageSources().magic();
        helper.assertFalse(Kama.absorb(p, d, magic, 0f), "a secret Kāma sleeps");
        Births.reveal(p, d, "command");
        helper.assertTrue(d.jutsu().knows(Kama.RELEASE), "the release comes with the reveal");
        d.setChakra(0f);
        helper.assertTrue(Kama.absorb(p, d, magic, 0f) && d.getChakra() > 0f, "the palm swallows a chakra attack");
        helper.assertFalse(Kama.absorb(p, d, magic, 0.9f), "not every time");
        helper.assertFalse(Kama.absorb(p, d, p.damageSources().generic(), 0f), "never a plain blow");
        Kama.feed(p, d, 60f);
        helper.assertTrue(Kama.stage(d.dna().kama()) == 2, "the mark spreads to the horn");
        Kama.feed(p, d, 50f);
        helper.assertTrue(Math.abs(d.dna().kama() - Kama.AFTER_FIT) < 0.01f, "at 100 the god wakes and the mark falls back");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void birthRerollsAreTheirOwn(GameTestHelper helper) {
        floor(helper);
        net.minecraftforge.common.util.FakePlayer p = net.minecraftforge.common.util.FakePlayerFactory.get(helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "noirm_newborn"));
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0f, 0f);
        ShinobiData d = com.noirm.player.ShinobiCapability.get(p).orElseThrow(IllegalStateException::new);
        CharacterCreator.beginFirstJoin(p, d);
        CreatorData c = d.creator();
        helper.assertTrue(c.birthRerollsLeft() == Births.REROLLS, "three birth rerolls");
        for (int i = 0; i < Births.REROLLS; i++) {
            helper.assertTrue(CharacterCreator.rerollBirth(p, d), "reroll " + i);
        }
        helper.assertFalse(CharacterCreator.rerollBirth(p, d), "then no more");
        int origins = c.originRerollsLeft();
        helper.assertTrue(origins > 0 && CharacterCreator.tradeOriginForBirth(p, d), "an origin reroll can be traded");
        helper.assertTrue(c.originRerollsLeft() == origins - 1 && c.birthRerollsLeft() == 1, "for one more birth reroll");
        helper.assertTrue(CharacterCreator.rerollBirth(p, d), "which works");
        CreatorData back = new CreatorData();
        back.load(c.save());
        helper.assertTrue(back.birthRerollsLeft() == 0 && back.birth().equals(c.birth()), "birth and rerolls are saved");
        helper.succeed();
    }
}
