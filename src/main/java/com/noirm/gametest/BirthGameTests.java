package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.ClanData;
import com.noirm.clan.ClanSystem;
import com.noirm.clan.Nature;
import com.noirm.creator.CharacterCreator;
import com.noirm.creator.GeneticRoll;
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
        Births.apply(p, d, "test_subject", 1f, RandomSource.create(5L));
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
        Births.apply(p, d, "hashirama_survivor", 1f, RandomSource.create(5L));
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
        GeneticRoll plain = new GeneticRoll("nara", 10, 10, 10, 10, 10, List.of());
        GeneticRoll clone = plain.withBirth("perfect_clone", 1f);
        float[] a = CharacterCreator.finalStats(plain, ClanData.canon("nara").orElseThrow());
        float[] b = CharacterCreator.finalStats(clone, ClanData.canon("nara").orElseThrow());
        for (int i = 0; i < 5; i++) {
            helper.assertTrue(Math.abs(b[i] - a[i] - 4f) < 0.01f, "the creator shows the clone's +4 on stat " + i);
        }
        GeneticRoll back = GeneticRoll.load(clone.save());
        helper.assertTrue(back.birthId().equals("perfect_clone") && Math.abs(back.birthQuality() - 1f) < 1e-4f, "the roll saves its birth");
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        Births.apply(p, d, "perfect_clone", 1f, fixed(0f)); // 0 < the horn chance: the full transformation
        helper.assertTrue(d.jutsu().knows(Births.SAGE_HORN), "the best clone learns the full Sage Transformation");
        ServerPlayer q = player(helper, "nara");
        ShinobiData e = ProgressGameTests.data(q);
        Births.apply(q, e, "perfect_clone", 0.5f, fixed(0.99f));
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
        Births.apply(p, d, "rejects_nothing", 1f, RandomSource.create(3L));
        float shin = Genome.rejectionChance(d, "uchiha", 0.9f, Genome.Context.BARE);
        helper.assertTrue(shin <= base * 0.15f, "Shin's body rejects almost nothing: " + shin + " vs " + base);
        helper.assertTrue(Genome.threshold(d) >= 4.9f, "and carries far more load: " + Genome.threshold(d));
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_birth")
    public static void aNewBirthClearsTheOldBody(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nara");
        ShinobiData d = ProgressGameTests.data(p);
        Births.apply(p, d, "hashirama_survivor", 1f, RandomSource.create(5L));
        Births.apply(p, d, "village", 1f, RandomSource.create(5L));
        helper.assertFalse(d.dna().hasCells(), "a village body carries no cells");
        helper.assertTrue(d.dna().implants().isEmpty(), "and no foreign blood");
        helper.assertTrue(Births.heat(d) == 0f, "and no lab records");
        helper.succeed();
    }
}
