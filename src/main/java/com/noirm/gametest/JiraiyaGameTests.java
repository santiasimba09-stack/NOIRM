package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.jiraiya.Disguise;
import com.noirm.jiraiya.FrogKata;
import com.noirm.jiraiya.ImpressTest;
import com.noirm.jiraiya.Jiraiya;
import com.noirm.jiraiya.JiraiyaBoss;
import com.noirm.jiraiya.JiraiyaItems;
import com.noirm.jiraiya.JiraiyaNovel;
import com.noirm.jiraiya.JiraiyaTechniques;
import com.noirm.jiraiya.LateArc;
import com.noirm.jiraiya.RasenganDrill;
import com.noirm.jiraiya.ToadLetters;
import com.noirm.jiraiya.ToadSage;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuData;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.Apprenticeship;
import com.noirm.master.MasterBoss;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.master.MasterRoaming;
import com.noirm.master.MasterSystem;
import com.noirm.master.MasterWorld;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.senjutsu.Sage;
import com.noirm.senjutsu.SageMode;
import com.noirm.summon.SummonContract;
import com.noirm.summon.SummonContracts;
import com.noirm.summon.SummonData;
import com.noirm.summon.SummonWorld;
import com.noirm.summon.Summons;
import com.noirm.summon.Toad;
import com.noirm.summon.ToadOil;
import com.noirm.traits.PerkEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * Wave "Jiraiya" (docs/WAVE_JIRAIYA.md): his data, the impress test, the Rasengan minigame, arcs and lessons, the
 * summon system and the toad partner, toad oil, Myōboku and the stone, his techniques, letters, the novel, the hot
 * springs, the disguise, the late arc and the boss.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class JiraiyaGameTests {
    private JiraiyaGameTests() {}

    // ---------------------------------------------------------------- helpers

    private static MasterNinja jiraiya(GameTestHelper helper) {
        MasterNinja master = helper.spawnWithNoFreeWill(NoirmEntities.MASTER.get(), 1.5f, 1f, 1.5f);
        master.setMaster(Jiraiya.ID);
        return master;
    }

    private static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static MasterDefinition def() {
        return MasterData.get(Jiraiya.ID);
    }

    private static ApprenticeRecord rec(ServerPlayer player) {
        return Apprentices.record(data(player), Jiraiya.ID);
    }

    private static void nextDays(GameTestHelper helper, int days) {
        var level = helper.getLevel().getServer().overworld();
        level.setDayTime(level.getDayTime() + 24000L * days);
    }

    private static <T extends Mob> T still(GameTestHelper helper, EntityType<T> type, double x, double z) {
        T mob = helper.spawnWithNoFreeWill(type, (float) x, 1f, (float) z);
        mob.setPersistenceRequired();
        return mob;
    }

    private static JutsuContext ctx(LivingEntity caster, String jutsu) {
        ResourceLocation id = Noirm.id(jutsu);
        return new JutsuContext(caster, id, JutsuData.get(id), 1f, 1f);
    }

    /** Starts {@code arc} with Jiraiya for a pupil. */
    private static ApprenticeRecord inArc(ServerPlayer player, String arc) {
        if (!data(player).masters().passed(Jiraiya.ID.toString())) {
            MasterSystem.passTest(player, Jiraiya.ID);
        }
        ApprenticeRecord rec = rec(player);
        rec.arcsDone.remove(arc);
        Apprentices.startArc(player, data(player), Jiraiya.ID, rec, def().apprentice().arc(arc).orElseThrow());
        return rec;
    }

    // ---------------------------------------------------------------- data

    @GameTest(template = "empty", batch = "noirm_jiraiya")
    public static void jiraiyaAndTheToadContractLoad(GameTestHelper helper) {
        MasterDefinition def = def();
        helper.assertTrue(def != null && Apprentices.isCanon(def), "jiraiya.json loads with an apprenticeship");
        Apprenticeship app = def.apprentice();
        helper.assertTrue(app.arcs().size() == 11, "11 chapters after the test (12 with it): " + app.arcs().size());
        helper.assertTrue(ImpressTest.TRIAL.equals(def.trial()), "his test is the impress test");
        helper.assertTrue(MasterRoaming.HOT_SPRING.equals(app.home()), "he lives at hot springs");
        helper.assertTrue(app.rivals().contains(Noirm.id("orochimaru")), "Orochimaru is his rival");
        for (String arc : app.graduation().arcs()) {
            helper.assertTrue(app.arc(arc).isPresent(), "graduation arc exists: " + arc);
        }
        for (Apprenticeship.Arc arc : app.arcs()) {
            helper.assertTrue(arc.bond() <= Apprentices.SUCCESSOR, "no gate but the bond: " + arc.id());
            for (Apprenticeship.Step step : arc.steps()) {
                if (step.event().startsWith("jutsu:")) {
                    helper.assertTrue(JutsuData.get(ResourceLocation.tryParse(step.event().substring(6))) != null, "step jutsu exists: " + step.event());
                }
                if (Apprenticeship.Step.CHOICE.equals(step.type())) {
                    helper.assertTrue(!step.flag().isEmpty() && step.options().size() >= 2, "a choice has a flag and answers: " + arc.id());
                }
            }
        }
        for (MasterDefinition.Lesson lesson : def.lessons()) {
            if (lesson.isService()) {
                continue; // Raise a gift (wave 5): a service every master offers, outside the apprenticeship
            }
            helper.assertTrue(app.arc(lesson.arc()).isPresent(), "lesson's arc exists: " + lesson.id());
            helper.assertTrue(JutsuData.get(lesson.jutsu()) != null, "lesson jutsu exists: " + lesson.id());
        }
        for (ResourceLocation item : app.graduation().items()) {
            helper.assertTrue(net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(item), "graduation item exists: " + item);
        }
        SummonContract toads = SummonContracts.get(SummonContracts.TOADS);
        helper.assertTrue(toads != null && toads.tiers().size() == 4, "the toad contract has four sizes");
        helper.assertTrue("myoboku".equals(toads.home()), "and its home is Myōboku");
        helper.assertTrue(toads.tier("medium").orElseThrow().permanent(), "the medium tier is the permanent partner");
        helper.assertTrue(toads.tier("giant").orElseThrow().chance() < 1f, "the giant chief is rare");
        helper.assertFalse(MasterData.taughtByMaster(JutsuData.get(Jiraiya.RASENGAN)), "the Rasengan stays everyone's (ninjas, Reserves)");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the impress test

    @GameTest(template = "empty", batch = "noirm_jiraiya_impress", timeoutTicks = 200)
    public static void theImpressTestHasThreeActs(GameTestHelper helper) {
        floor(helper);
        MasterNinja master = jiraiya(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        ApprenticeRecord rec = rec(player);
        Apprentices.talk(player, master); // act 1: he offers lines
        helper.assertTrue(ImpressTest.act(rec) == 1 && !data.masters().passed(Jiraiya.ID.toString()), "act 1");
        Apprentices.choose(player, Jiraiya.ID, "impress_weather");
        helper.assertTrue(ImpressTest.act(rec) == 1 && rec.flags.containsKey(ImpressTest.FAIL_DAY), "a dull line fails for today");
        Apprentices.choose(player, Jiraiya.ID, "impress_frog_king");
        helper.assertTrue(ImpressTest.act(rec) == 1, "not twice the same day");
        nextDays(helper, 1);
        float bond = rec.bond;
        Apprentices.choose(player, Jiraiya.ID, "impress_frog_king");
        helper.assertTrue(ImpressTest.act(rec) == 2 && rec.bond > bond, "the absurd line makes him laugh: act 2");
        helper.assertTrue(ImpressTest.wants(player, master), "now the spar button is act 2");
        helper.assertTrue(ImpressTest.start(player, master), "act 2 starts");
        List<Toad> toads = List.copyOf(ImpressTest.toads(master));
        helper.assertTrue(toads.size() == ImpressTest.TOADS, "his tadpoles come out: " + toads.size());
        helper.assertTrue(toads.stream().allMatch(t -> t.bound() && t.getTarget() == player), "and go for you");
        ImpressTest.endNow(master);
        ImpressTest.tickFor(master, player);
        helper.assertTrue(ImpressTest.act(rec) == 3 && toads.stream().noneMatch(Toad::isAlive), "survived: act 3, the toads go home");
        ItemStack book = ImpressTest.notebook(player);
        helper.assertFalse(book.isEmpty(), "with his notebook");
        UUID first = UUID.randomUUID();
        helper.assertTrue(ImpressTest.tellStory(player, book, first, 0f), "a villager tells a story");
        helper.assertTrue(ImpressTest.stories(book).size() == 1, "one story");
        ImpressTest.tellStory(player, book, first, 0f);
        helper.assertTrue(ImpressTest.stories(book).size() == 1, "the same villager has nothing new");
        ImpressTest.tellStory(player, book, UUID.randomUUID(), 0.99f);
        helper.assertTrue(ImpressTest.stories(book).size() == 1, "not every villager has a story");
        for (int i = 0; i < 40 && ImpressTest.stories(book).size() < ImpressTest.KINDS.size(); i++) {
            ImpressTest.tellStory(player, book, UUID.randomUUID(), 0f);
        }
        helper.assertTrue(ImpressTest.stories(book).size() == ImpressTest.KINDS.size(), "five kinds of story");
        Apprentices.talk(player, master);
        helper.assertTrue(data.masters().passed(Jiraiya.ID.toString()), "a full notebook passes the test");
        helper.assertTrue("book_begins".equals(rec.arc), "and the first chapter starts: " + rec.arc);
        master.discard();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_impress_fail", timeoutTicks = 200)
    public static void fallingInActTwoMeansTomorrow(GameTestHelper helper) {
        floor(helper);
        MasterNinja master = jiraiya(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = rec(player);
        rec.setFlag(ImpressTest.FLAG, 2);
        helper.assertTrue(ImpressTest.start(player, master), "act 2 starts");
        player.setHealth(player.getMaxHealth() * 0.2f);
        ImpressTest.tickFor(master, player);
        helper.assertTrue(ImpressTest.act(rec) == 2 && rec.flags.containsKey(ImpressTest.FAIL_DAY), "below 30 %: try tomorrow");
        helper.assertFalse(ImpressTest.start(player, master), "not again today");
        master.discard();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    // ---------------------------------------------------------------- the Rasengan

    @GameTest(template = "empty", batch = "noirm_jiraiya_rasengan")
    public static void theRasenganMinigameCountsGoodBeats(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = inArc(player, "book_begins");
        rec.step = 4; // the water-balloon drill
        RasenganDrill.press(player, 1);
        RasenganDrill.Session s = RasenganDrill.session(player);
        helper.assertTrue(s != null && s.stage == 1, "the first press starts a session");
        long now = player.level().getGameTime();
        s.started = now; // marker at the middle: in the window
        helper.assertTrue(RasenganDrill.press(player, 1), "in the window: a good beat");
        helper.assertTrue(rec.progress >= 1f, "it counts for the drill: " + rec.progress);
        s.started = now - Math.round(3 * Math.PI / 2 / RasenganDrill.SPEED[1]); // marker at the far end
        helper.assertFalse(RasenganDrill.press(player, 1), "out of the window: a miss");
        helper.assertTrue(s.streak == 0 && s.missed == 1, "and the streak resets");
        float before = rec.progress;
        s.started = now;
        RasenganDrill.press(player, 1);
        s.started = now;
        RasenganDrill.press(player, 1);
        s.started = now;
        RasenganDrill.press(player, 1);
        helper.assertTrue(rec.progress - before >= 4f - 0.01f, "every third in a row counts double: " + (rec.progress - before));
        helper.assertTrue(RasenganDrill.WIDTH[3] < RasenganDrill.WIDTH[1], "the shape window is the narrowest");
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_arcs", timeoutTicks = 200)
    public static void chaptersTeachTheirTechniques(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        ApprenticeRecord rec = inArc(player, "book_begins");
        Apprentices.addBond(player, data, Jiraiya.ID, 200);
        MasterNinja master = jiraiya(helper);
        Apprentices.talk(player, master); // story
        helper.assertTrue(rec.step == 1, "the story is told");
        Apprentices.choose(player, Jiraiya.ID, "honest");
        helper.assertTrue("honest".equals(rec.flag("critique")) && rec.step == 2, "a choice step stores the answer: " + rec.flag("critique"));
        // The shape chapter teaches the Rasengan (not as a master's lesson).
        inArc(player, "shape");
        Apprentices.talk(player, master);
        Apprentices.progress(player, "rasengan_3", 10);
        Apprentices.talk(player, master);
        helper.assertTrue(rec.arcsDone.contains("shape"), "the shape chapter is done");
        helper.assertTrue(data.jutsu().knows(Jiraiya.RASENGAN), "and you know the Rasengan");
        // The seal-and-oil chapter's lessons are learned at its end.
        inArc(player, "seal_oil");
        Apprentices.progress(player, "jutsu:noirm:universal/rasengan", 5);
        Apprentices.talk(player, master);
        player.getInventory().add(new ItemStack(Items.PAPER, 8));
        Apprentices.talk(player, master);
        Apprentices.talk(player, master);
        helper.assertTrue(rec.arcsDone.contains("seal_oil"), "seal_oil done, step " + rec.step + " arc " + rec.arc);
        for (String jutsu : List.of("ninpo/toad_oil_bullet", "fuinjutsu/five_elements_seal", "fuinjutsu/five_elements_unseal")) {
            helper.assertTrue(data.jutsu().knows(Noirm.id(jutsu)), "learned " + jutsu);
        }
        master.discard();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    // ---------------------------------------------------------------- summons

    @GameTest(template = "empty", batch = "noirm_jiraiya_summon", timeoutTicks = 200)
    public static void contractsSummonBySize(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        SummonData summons = data.summons();
        helper.assertTrue(Summons.summon(player, SummonContracts.TOADS, 0) == null, "no contract, no summon");
        helper.assertTrue(Summons.sign(player, SummonContracts.TOADS), "signed in blood");
        helper.assertFalse(Summons.sign(player, SummonContracts.TOADS), "once");
        data.setChakra(data.getMaxChakra());
        float chakra = data.getChakra();
        var small = Summons.summon(player, SummonContracts.TOADS, 0);
        helper.assertTrue(small instanceof Toad t && t.kind() == Toad.Kind.MESSENGER && t.expiresAt() > 0, "small: a messenger, for a while");
        helper.assertTrue(data.getChakra() < chakra, "it cost chakra");
        // Large needs the disciple bond: without it, the medium partner answers instead.
        data.setChakra(data.getMaxChakra());
        var asked = Summons.summon(player, SummonContracts.TOADS, 2);
        helper.assertTrue(asked instanceof Toad t && t.kind() == Toad.Kind.PARTNER, "large without the bond: your partner answers");
        Toad partner = (Toad) asked;
        helper.assertTrue(partner.getUUID().equals(summons.partnerEntity) && partner.isOwnedBy(player), "the partner is yours");
        helper.assertFalse(summons.partnerName.isEmpty(), "and has a name: " + summons.partnerName);
        // With the bond, large is a battle toad.
        MasterSystem.passTest(player, Jiraiya.ID);
        Apprentices.addBond(player, data, Jiraiya.ID, 40);
        data.setChakra(data.getMaxChakra());
        var large = Summons.summon(player, SummonContracts.TOADS, 2);
        helper.assertTrue(large instanceof Toad t && t.kind() == Toad.Kind.BATTLE, "large with the bond: a battle toad");
        helper.assertTrue(((Toad) large).scale() > partner.scale(), "bigger than the partner");
        small.discard();
        partner.discard();
        large.discard();
        summons.clear();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_partner", timeoutTicks = 200)
    public static void thePartnerGrowsWithTheBondAndHasAMood(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        SummonData summons = data.summons();
        Summons.sign(player, SummonContracts.TOADS);
        Toad toad = Summons.callPartner(player, SummonContracts.TOADS, null);
        helper.assertTrue(toad != null && toad.kind() == Toad.Kind.PARTNER && toad.toadLevel() == 1, "a level-1 partner");
        helper.assertTrue(Summons.levelCap(player, summons) == 2, "a stranger's toad stops at level 2");
        Summons.giveXp(player, 1000);
        helper.assertTrue(summons.partnerLevel == 2, "capped by the bond: " + summons.partnerLevel);
        MasterSystem.passTest(player, Jiraiya.ID);
        Apprentices.addBond(player, data, Jiraiya.ID, 200);
        helper.assertTrue(Summons.levelCap(player, summons) == Toad.MAX_LEVEL, "a successor's toad can reach level 10");
        Summons.giveXp(player, 2000);
        helper.assertTrue(summons.partnerLevel > 2 && toad.toadLevel() == summons.partnerLevel, "it grows: " + summons.partnerLevel);
        helper.assertTrue(toad.scale() > Toad.scaleFor(Toad.Kind.PARTNER, 1) && toad.getMaxHealth() > 20, "bigger and tougher");
        float mood = summons.partnerMood;
        Summons.feed(player, toad, new ItemStack(Items.COOKIE));
        helper.assertTrue(summons.partnerMood > mood, "a sweet cheers it up: " + summons.partnerMood);
        toad.hurt(player.damageSources().mobAttack(player), 2f);
        helper.assertTrue(summons.partnerMood < mood + Summons.MOOD_FOOD * 1.5f, "your stray blow makes it sulk");
        summons.partnerMood = 5f;
        toad.setMood(summons.partnerMood);
        helper.assertFalse(toad.willingToFight(), "a sulking toad won't fight");
        // Knocked out: home to the mountain, not dead.
        Zombie zombie = still(helper, EntityType.ZOMBIE, 2.5, 2.5);
        toad.hurt(zombie.damageSources().mobAttack(zombie), 10000f);
        helper.assertTrue(toad.isRemoved() && summons.partnerHurtUntil > player.level().getGameTime(), "knocked home, recovering");
        data.setChakra(data.getMaxChakra());
        var again = Summons.summon(player, SummonContracts.TOADS, 1);
        helper.assertFalse(again instanceof Toad t && t.kind() == Toad.Kind.PARTNER, "it can't come while it recovers");
        if (again != null) {
            again.discard();
        }
        zombie.discard();
        summons.clear();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_kinds")
    public static void toadKindsHaveTheirSizesAndTheEldersAreSafe(GameTestHelper helper) {
        floor(helper);
        Toad wild = helper.spawn(NoirmEntities.MYOBOKU_TOAD.get(), 1, 2, 1);
        helper.assertTrue(wild.kind() == Toad.Kind.WILD && wild.getMaxHealth() >= 20, "a sturdy wild toad");
        Toad elder = helper.spawn(NoirmEntities.MYOBOKU_TOAD.get(), 2, 2, 1);
        elder.setKind(Toad.Kind.ELDER_M);
        helper.assertTrue(elder.scale() < wild.scale(), "the elders are tiny");
        Zombie zombie = still(helper, EntityType.ZOMBIE, 2.5, 2.5);
        helper.assertFalse(elder.hurt(zombie.damageSources().mobAttack(zombie), 5f), "nobody lays a hand on an elder");
        helper.assertTrue(Toad.scaleFor(Toad.Kind.CHIEF, 1) >= 5f, "the chief is a giant");
        helper.assertTrue(Toad.scaleFor(Toad.Kind.PARTNER, 10) > Toad.scaleFor(Toad.Kind.PARTNER, 1) * 2f, "the partner more than doubles");
        wild.discard();
        elder.discard();
        zombie.discard();
        helper.succeed();
    }

    // ---------------------------------------------------------------- toad oil

    @GameTest(template = "empty", batch = "noirm_jiraiya_oil", timeoutTicks = 200)
    public static void oilSlicksAndTheFlameBulletCombo(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        Zombie zombie = still(helper, EntityType.ZOMBIE, 1.5, 1.5);
        Toad toad = helper.spawn(NoirmEntities.MYOBOKU_TOAD.get(), 0.5f, 2, 0.5f);
        ToadOil.Patch patch = ToadOil.spit(toad, zombie.position(), player.getUUID(), true);
        helper.assertTrue(patch != null && !patch.burning(), "a slick of oil, not yet burning");
        int lit = ToadOil.ignite(helper.getLevel(), patch.centre, 2, player);
        helper.assertTrue(lit == 1 && patch.burning() && patch.combo, "your fire on your toad's oil: the combo");
        ToadOil.Patch plain = ToadOil.spit(zombie, zombie.position(), zombie.getUUID(), false);
        helper.getLevel().setBlockAndUpdate(BlockPos.containing(plain.centre).offset(1, 0, 0), Blocks.FIRE.defaultBlockState());
        float health = zombie.getHealth();
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(plain.burning() && !plain.combo, "a fire block lights a slick too (no combo)");
            helper.assertTrue(zombie.getHealth() < health || zombie.isOnFire(), "the burning field hurts what's in it");
            ToadOil.patches().clear();
            zombie.discard();
            toad.discard();
            helper.getLevel().setBlockAndUpdate(BlockPos.containing(plain.centre).offset(1, 0, 0), Blocks.AIR.defaultBlockState());
            ProgressGameTests.leave(helper, player);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- Myōboku and the stone

    @GameTest(template = "empty", batch = "noirm_jiraiya_sage", timeoutTicks = 300)
    public static void toadOilAndTheEldersWhack(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        float energy = data.senjutsu().natureEnergy();
        ToadSage.drinkOil(player);
        helper.assertTrue(data.senjutsu().natureEnergy() >= energy + ToadSage.OIL_ENERGY - 0.01f, "the oil gives nature energy");
        helper.assertTrue(ToadSage.petrifyFactor(player) == ToadSage.OIL_PETRIFY, "and the stone creeps at half speed");
        helper.assertFalse(Sage.opened(data), "not opened to nature yet");
        ApprenticeRecord rec = inArc(player, "stillness");
        helper.assertTrue(ToadSage.training(data) && Sage.opened(data), "the stillness chapter opens you");
        helper.assertTrue(Sage.meditationCap(data) >= 100f, "you can draw past your limit (dangerous)");
        // Turned to stone near an elder: whacked free.
        Toad elder = helper.spawn(NoirmEntities.MYOBOKU_TOAD.get(), 2, 2, 2);
        elder.setKind(Toad.Kind.ELDER_F);
        data.senjutsu().setNatureEnergy(60f);
        data.senjutsu().sage().setPetrification(99.99f);
        Sage.tick(player, data);
        helper.assertTrue(Sage.isStatue(player), "over the limit too long: a statue");
        float health = player.getHealth();
        for (int i = 0; i < Sage.RESCUE_DELAY + 2; i++) {
            Sage.tick(player, data);
        }
        helper.assertFalse(Sage.isStatue(player), "the elder whacks the stone off");
        helper.assertTrue(player.getHealth() < health, "and it hurt");
        rec.arc = "";
        elder.discard();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_reverse", timeoutTicks = 200)
    public static void reverseSummoningGoesToMyobokuAndBack(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        SummonWorld world = SummonWorld.of(helper.getLevel());
        BlockPos before = world.known(SummonWorld.MYOBOKU);
        BlockPos seat = helper.absolutePos(new BlockPos(1, 1, -1));
        world.set(SummonWorld.MYOBOKU, seat);
        BlockPos start = helper.absolutePos(new BlockPos(1, 1, 2));
        player.teleportTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
        player.moveTo(start.getX() + 0.5 + 100, start.getY(), start.getZ() + 0.5); // far from the seat
        Summons.sign(player, SummonContracts.TOADS);
        BlockPos away = player.blockPosition();
        helper.assertTrue(Summons.reverseSummon(player), "the toads call you");
        helper.assertTrue(player.blockPosition().distSqr(seat) < 25, "to the elders' seat: " + player.blockPosition());
        helper.assertTrue(Summons.reverseSummon(player), "cast again there");
        helper.assertTrue(player.blockPosition().distSqr(away) < 4, "back where you were: " + player.blockPosition());
        if (before != null) {
            world.set(SummonWorld.MYOBOKU, before);
        } else {
            world.forget(SummonWorld.MYOBOKU);
        }
        data(player).summons().clear();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    // ---------------------------------------------------------------- techniques

    @GameTest(template = "empty", batch = "noirm_jiraiya_seal")
    public static void theFiveElementsSealStopsJutsu(GameTestHelper helper) {
        floor(helper);
        Zombie target = still(helper, EntityType.ZOMBIE, 1.5, 1.5);
        Zombie sealer = still(helper, EntityType.ZOMBIE, 0.5, 0.5);
        JiraiyaTechniques.seal(target, sealer);
        helper.assertTrue(target.hasEffect(PerkEffects.CHAKRA_SEAL.get()), "sealed");
        ResourceLocation fire = Noirm.id("katon/great_fireball");
        helper.assertTrue(JutsuCaster.checkRequirements(target, fire, JutsuData.get(fire)) == JutsuCaster.Result.SEALED, "no jutsu while sealed");
        sealer.setTarget(null);
        target.setPos(sealer.getX() + 1, sealer.getY(), sealer.getZ());
        // The unseal lifts it from friends (here: the caster itself, sealed too).
        sealer.addEffect(new net.minecraft.world.effect.MobEffectInstance(PerkEffects.CHAKRA_SEAL.get(), 200));
        JiraiyaTechniques.fiveUnseal(ctx(sealer, "fuinjutsu/five_elements_unseal"));
        helper.assertFalse(sealer.hasEffect(PerkEffects.CHAKRA_SEAL.get()), "the unseal lifts it");
        target.discard();
        sealer.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_kata")
    public static void frogKataReachGrowsWithEachBlow(GameTestHelper helper) {
        floor(helper);
        Zombie fighter = still(helper, EntityType.ZOMBIE, 0.5, 0.5);
        Zombie target = still(helper, EntityType.ZOMBIE, 1.5, 1.5);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        target.setHealth(1000);
        FrogKata.toggle(ctx(fighter, "taijutsu/frog_kata"));
        helper.assertTrue(FrogKata.active(fighter) && FrogKata.reachBonus(fighter) == 0f, "in the stance, no reach yet");
        for (int i = 0; i < 3; i++) {
            target.invulnerableTime = 0;
            target.hurt(fighter.damageSources().mobAttack(fighter), 1f);
        }
        helper.assertTrue(Math.abs(FrogKata.reachBonus(fighter) - 3 * FrogKata.REACH_PER_HIT) < 0.01f, "three blows: " + FrogKata.reachBonus(fighter));
        helper.assertTrue(SageMode.reachBonus(fighter) >= FrogKata.reachBonus(fighter), "combat swings get the reach");
        for (int i = 0; i < 10; i++) {
            target.invulnerableTime = 0;
            target.hurt(fighter.damageSources().mobAttack(fighter), 1f);
        }
        helper.assertTrue(FrogKata.reachBonus(fighter) <= FrogKata.MAX_REACH, "capped at " + FrogKata.MAX_REACH);
        FrogKata.toggle(ctx(fighter, "taijutsu/frog_kata"));
        helper.assertFalse(FrogKata.active(fighter), "out of the stance");
        fighter.discard();
        target.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_mane")
    public static void lionsManeBluntsBlowsAndPricksBack(GameTestHelper helper) {
        floor(helper);
        Zombie maned = still(helper, EntityType.ZOMBIE, 0.5, 0.5);
        Zombie hitter = still(helper, EntityType.ZOMBIE, 1.5, 1.5);
        Zombie control = still(helper, EntityType.ZOMBIE, 0.5, 1.5);
        maned.getAttribute(Attributes.ARMOR).setBaseValue(0);
        control.getAttribute(Attributes.ARMOR).setBaseValue(0);
        float controlBefore = control.getHealth();
        control.hurt(hitter.damageSources().mobAttack(hitter), 10f);
        float plain = controlBefore - control.getHealth();
        JiraiyaTechniques.lionsMane(ctx(maned, "ninpo/wild_lions_mane"));
        helper.assertTrue(JiraiyaTechniques.maneUp(maned), "the mane is up");
        float before = maned.getHealth(), hitterBefore = hitter.getHealth();
        maned.hurt(hitter.damageSources().mobAttack(hitter), 10f);
        float lost = before - maned.getHealth();
        helper.assertTrue(lost > 0 && lost < plain * 0.7f, "the blow is blunted: lost " + lost + " of " + plain);
        helper.assertTrue(hitter.getHealth() < hitterBefore, "the needles prick the attacker");
        maned.discard();
        hitter.discard();
        control.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_mouth")
    public static void theToadMouthTrapHoldsAndCounts(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = inArc(player, "mountain");
        Zombie a = still(helper, EntityType.ZOMBIE, 1.5, 1.5);
        Zombie b = still(helper, EntityType.ZOMBIE, 0.5, 1.5);
        JiraiyaTechniques.Zone zone = JiraiyaTechniques.zoneAt("toad_mouth", helper.getLevel(), a.position(), 4f, 200, player.getUUID());
        JiraiyaTechniques.tickZone(zone, player);
        helper.assertTrue(a.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "held in the gullet");
        helper.assertTrue(rec.progress >= 2f, "two enemies caught count for the chapter: " + rec.progress);
        JiraiyaTechniques.tickZone(zone, player);
        helper.assertTrue(rec.progress < 3f, "each counts once");
        JiraiyaTechniques.zones().clear();
        a.discard();
        b.discard();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    // ---------------------------------------------------------------- letters, novel, springs, disguise

    @GameTest(template = "empty", batch = "noirm_jiraiya_letters")
    public static void toadLettersComeMoreOftenAsTheBondGrows(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        ApprenticeRecord rec = rec(player);
        helper.assertTrue(ToadLetters.interval(data, rec) == 0, "no letters before you're his pupil");
        MasterSystem.passTest(player, Jiraiya.ID);
        helper.assertTrue(ToadLetters.interval(data, rec) == ToadLetters.HINT_DAYS, "a hint every few days");
        Apprentices.addBond(player, data, Jiraiya.ID, 40);
        helper.assertTrue(ToadLetters.interval(data, rec) == ToadLetters.DISCIPLE_DAYS, "more often as a disciple");
        rec.arcsDone.add("spy_network");
        helper.assertTrue(ToadLetters.interval(data, rec) == ToadLetters.NETWORK_DAYS, "daily with the network");
        helper.assertFalse(ToadLetters.compose(player, rec, true).isEmpty(), "a letter always says something");
        ToadLetters.warnAmbush(player);
        helper.assertTrue(player.getInventory().items.stream().anyMatch(st -> st.is(Items.WRITTEN_BOOK)), "the ambush warning is a letter");
        helper.getLevel().getEntitiesOfClass(Toad.class, player.getBoundingBox().inflate(8)).forEach(Toad::discard);
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_novel")
    public static void theNovelCarriesYourChoices(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = rec(player);
        rec.setFlag("novel_2", "comic");
        rec.setFlag("novel_6", "comic");
        rec.setFlag("novel_9", "tragic");
        helper.assertTrue("comic".equals(JiraiyaNovel.mainTone(rec)), "the tone you chose most");
        ItemStack book = JiraiyaNovel.book(player, rec, false);
        helper.assertTrue(JiraiyaNovel.isNovel(book) && "comic".equals(JiraiyaNovel.toneOf(book)), "the book knows its tone");
        helper.assertTrue(Integer.valueOf(2).equals(JiraiyaNovel.taste(Noirm.id("kakashi"), book)), "Kakashi loves it");
        player.getInventory().add(book);
        double luck = player.getAttributeValue(Attributes.LUCK);
        JiraiyaNovel.tick(player);
        helper.assertTrue(player.getAttributeValue(Attributes.LUCK) > luck, "a comic novel brings luck");
        player.getInventory().clearContent();
        JiraiyaNovel.tick(player);
        helper.assertTrue(player.getAttributeValue(Attributes.LUCK) == luck, "and only while you carry it");
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_springs")
    public static void hotSpringsAreFoundAndHeTakesTurns(GameTestHelper helper) {
        BlockPos base = helper.absolutePos(new BlockPos(0, 2, 0));
        BlockPos grate = MasterRoaming.buildHotSpring(helper.getLevel(), base);
        MasterWorld world = MasterWorld.of(helper.getLevel().getServer());
        helper.assertTrue(world.springs().contains(grate), "a built spring is remembered");
        helper.assertTrue(grate.equals(MasterRoaming.scanForSpring(helper.getLevel(), base)), "and found by its steaming grate");
        helper.assertTrue(MasterRoaming.inHotSpring(helper.getLevel(), base.offset(1, -1, 1)), "its water is a hot spring");
        BlockPos far = grate.offset(500, 0, 0);
        world.addSpring(far);
        BlockPos today = MasterRoaming.currentSpring(helper.getLevel(), Jiraiya.ID);
        nextDays(helper, MasterRoaming.SPRING_STAY_DAYS);
        BlockPos later = MasterRoaming.currentSpring(helper.getLevel(), Jiraiya.ID);
        helper.assertTrue(today != null && later != null && !today.equals(later), "he moves on after a few days");
        world.removeSpring(grate);
        world.removeSpring(far);
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-1, -2, -1), base.offset(6, 1, 4))) {
            helper.getLevel().setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_disguise")
    public static void theDisguiseHidesYouFromNinjas(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        var ninja = still(helper, NoirmEntities.SPARRING_NINJA.get(), 1.5, 1.5);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(JiraiyaItems.TRANSFORMATION_CHARM.get()));
        helper.assertTrue(Disguise.disguised(player), "the charm disguises you");
        helper.assertTrue(Disguise.heatFactor(player) == Disguise.HEAT_FACTOR, "hunters' heat is halved");
        player.moveTo(ninja.getX() + 10, ninja.getY(), ninja.getZ());
        ninja.setTarget(player);
        helper.assertTrue(ninja.getTarget() != player, "from afar a ninja doesn't know you");
        player.moveTo(ninja.getX() + 2, ninja.getY(), ninja.getZ());
        ninja.setTarget(player);
        helper.assertTrue(ninja.getTarget() == player, "up close they see through it");
        ninja.setTarget(null);
        ninja.discard();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    // ---------------------------------------------------------------- the late arc and the boss

    @GameTest(template = "empty", batch = "noirm_jiraiya_late")
    public static void theLateArcRecordsTheChoiceAndStops(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        ApprenticeRecord rec = rec(player);
        MasterWorld world = MasterWorld.of(helper.getLevel().getServer());
        rec.setFlag(LateArc.FLAG, LateArc.WENT);
        LateArc.onArcFinished(player, data, rec, "title_page");
        helper.assertTrue(world.isAway(Jiraiya.ID), "he leaves for the rain village");
        LateArc.tick(player, data, rec);
        helper.assertFalse(rec.flags.containsKey("late_letter"), "no letter the same day");
        nextDays(helper, LateArc.LETTER_DAYS);
        LateArc.tick(player, data, rec);
        helper.assertTrue(rec.flags.containsKey("late_letter"), "his last letter comes, then: to be continued");
        helper.assertTrue(LateArc.WENT.equals(LateArc.outcome(rec)), "the outcome is kept for the next wave");
        LateArc.comeBack(helper.getLevel().getServer());
        helper.assertFalse(world.isAway(Jiraiya.ID), "the command brings him back");
        helper.getLevel().getEntitiesOfClass(Toad.class, player.getBoundingBox().inflate(8)).forEach(Toad::discard);
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_jiraiya_boss", timeoutTicks = 200)
    public static void theBossCallsAToadThenGoesSage(GameTestHelper helper) {
        floor(helper);
        MasterNinja master = jiraiya(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        MasterBoss.startBoss(master, player);
        JiraiyaBoss.tick(master);
        helper.assertTrue(JiraiyaBoss.fight(master).phase == 1, "the showman first");
        master.setHealth(master.getMaxHealth() * 0.6f);
        JiraiyaBoss.tick(master);
        helper.assertTrue(JiraiyaBoss.fight(master).phase == 2, "toad duo below 70 %");
        List<Toad> toads = helper.getLevel().getEntitiesOfClass(Toad.class, master.getBoundingBox().inflate(10), t -> t.kind() == Toad.Kind.BATTLE);
        helper.assertTrue(toads.size() == 1 && toads.get(0).bound(), "a battle toad answers him");
        master.setHealth(master.getMaxHealth() * 0.3f);
        JiraiyaBoss.tick(master);
        helper.assertTrue(JiraiyaBoss.fight(master).phase == 3, "sage below 35 %");
        MasterBoss.endBoss(master, "boss_won");
        helper.assertTrue(toads.get(0).isRemoved(), "the fight's over: his toad goes home");
        JiraiyaTechniques.zones().clear();
        master.discard();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }
}
