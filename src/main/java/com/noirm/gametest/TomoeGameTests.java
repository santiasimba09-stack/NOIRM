package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanSystem;
import com.noirm.clan.Nature;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.MirrorStrike;
import com.noirm.dojutsu.CopyLedger;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.EyeGrowth;
import com.noirm.dojutsu.EyeGrowth.Moment;
import com.noirm.dojutsu.EyePackets;
import com.noirm.dojutsu.EyeSkill;
import com.noirm.dojutsu.Insight;
import com.noirm.dojutsu.Sharingan;
import com.noirm.dojutsu.SharinganAwakening;
import com.noirm.dojutsu.TomoeMoments;
import com.noirm.dojutsu.TomoeTree;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The Sharingan wave (docs/WAVE_SHARINGAN.md): the kind route, the moments, the shock, the tomoe tree, the ledger, the mirror strike. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TomoeGameTests {
    private static final ResourceLocation WATER_BULLET = Noirm.id("suiton/water_bullet"), ICE = Noirm.id("hyoton/ice_dragon"),
            SECRET = Noirm.id("clan/water_gun");

    private TomoeGameTests() {}

    @GameTest(template = "empty", batch = "noirm_tomoe_kind")
    public static void standingByAComradeAwakensIt(GameTestHelper helper) {
        Player player = uchiha(helper, 0);
        ShinobiData data = data(player);
        SparringNinja mate = ninja(helper, 2.5f, 2.5f), foe = ninja(helper, 2.5f, 0.5f);
        mate.joinCrew(player.getUUID());

        SharinganAwakening.onExchange(player, foe, 1f, true);
        helper.assertTrue(data.eyes().pressure() < SharinganAwakening.PRESSURE_PER_KINDNESS, "a comrade in no trouble: nothing kind about it");
        foe.setTarget(mate);
        float before = data.eyes().pressure();
        SharinganAwakening.onExchange(player, foe, 1f, true);
        helper.assertTrue(data.eyes().pressure() - before >= SharinganAwakening.PRESSURE_PER_KINDNESS, "a blow taken from the comrade's attacker presses hard");
        before = data.eyes().pressure();
        SharinganAwakening.onExchange(player, foe, 1f, true);
        helper.assertTrue(data.eyes().pressure() - before < SharinganAwakening.PRESSURE_PER_KINDNESS, "but only once every few seconds");
        helper.runAfterDelay(SharinganAwakening.KIND_GAP_TICKS + 1, () -> {
            foe.setTarget(mate); // (they had time to look at somebody else)
            data.eyes().setPressure(95);
            SharinganAwakening.onExchange(player, foe, 1f, true);
            helper.assertTrue(data.eyes().sharinganStage() == 1, "at full pressure that blow opens the eyes");
            discard(mate, foe);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_tomoe_moments")
    public static void eachTomoeNeedsItsMoment(GameTestHelper helper) {
        Player player = uchiha(helper, 1);
        ShinobiData data = data(player);
        EyeData eyes = data.eyes();
        SparringNinja foe = ninja(helper, 2.5f, 0.5f);

        int before = eyes.sharinganXp();
        helper.assertFalse(TomoeMoments.happened(player, data, Moment.SHIELD), "too early for a tomoe");
        helper.assertTrue(eyes.sharinganXp() - before == TomoeMoments.EARLY_XP, "but the eyes remember it");
        TomoeMoments.happened(player, data, Moment.SHIELD);
        helper.assertTrue(eyes.sharinganXp() - before == TomoeMoments.EARLY_XP, "once a day");

        eyes.setSharinganXp(Sharingan.STAGE_XP[2]);
        helper.assertTrue(TomoeMoments.waiting(eyes) && eyes.sharinganStage() == 1, "XP alone leaves them waiting");
        TomoeMoments.lost(player, foe);
        TomoeMoments.won(player, foe);
        helper.assertTrue(eyes.sharinganStage() == 2 && eyes.growth().moments().contains(Moment.PAYBACK), "beating who beat you: the second tomoe");

        eyes.setSharinganXp(Sharingan.STAGE_XP[3]);
        TomoeMoments.lost(player, foe);
        TomoeMoments.won(player, foe);
        helper.assertTrue(eyes.sharinganStage() == 2, "payback has given its tomoe already");
        foe.setSharinganStage(2);
        TomoeMoments.won(player, foe);
        helper.assertTrue(eyes.sharinganStage() == 3 && eyes.growth().moments().contains(Moment.EYE_TO_EYE), "beating open eyes: the third");
        discard(foe);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_tomoe_streak")
    public static void fiveAnswersUntouched(GameTestHelper helper) {
        Player player = uchiha(helper, 1);
        ShinobiData data = data(player);
        EyeData eyes = data.eyes();
        SparringNinja foe = ninja(helper, 2.5f, 0.5f);
        eyes.setSharinganXp(Sharingan.STAGE_XP[2]);
        SharinganAwakening.onExchange(player, foe, 1f, false); // a fight is on
        for (int i = 0; i < TomoeMoments.UNTOUCHED - 1; i++) {
            SharinganAwakening.onClutch(player, data);
        }
        SharinganAwakening.onExchange(player, foe, 1f, true);
        SharinganAwakening.onClutch(player, data);
        helper.assertTrue(eyes.sharinganStage() == 1, "a hit taken breaks the row");
        for (int i = 0; i < TomoeMoments.UNTOUCHED - 1; i++) {
            SharinganAwakening.onClutch(player, data);
        }
        helper.assertTrue(eyes.sharinganStage() == 2, "five in a row bring the tomoe");
        discard(foe);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_tomoe_pet")
    public static void yourOwnAnimalCountsAsALoss(GameTestHelper helper) {
        Player player = uchiha(helper, 0);
        ShinobiData data = data(player);
        SparringNinja foe = ninja(helper, 2.5f, 0.5f);
        Wolf stray = helper.spawnWithNoFreeWill(EntityType.WOLF, 2.5f, 1f, 2.5f);
        helper.assertFalse(SharinganAwakening.witnessDeath(player, stray, foe), "a stray is no loss of yours");
        stray.setOwnerUUID(player.getUUID());
        SharinganAwakening.witnessDeath(player, stray, foe);
        helper.assertTrue(data.eyes().sharinganStage() == 0 && data.eyes().pressure() >= SharinganAwakening.PRESSURE_PER_PET, "your own presses hard");
        Sharingan.advance(player, data, "x");
        data.eyes().setSharinganXp(Sharingan.STAGE_XP[2]);
        SharinganAwakening.witnessDeath(player, stray, foe);
        helper.assertTrue(data.eyes().sharinganStage() == 2 && data.eyes().growth().moments().contains(Moment.LOSS), "and later it is a moment");
        discard(foe, stray);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_tomoe_shock")
    public static void aNewTomoeThrowsYourTimingOff(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = uchiha(helper, 1);
        ShinobiData data = data(player);
        EyeGrowth growth = data.eyes().growth();
        helper.assertTrue(growth.shockTicks() == TomoeMoments.SHOCK_TICKS, "two minutes of it");
        helper.assertTrue(TomoeTree.window(player, 5) == 4, "windows a fifth tighter, got " + TomoeTree.window(player, 5));
        growth.setKnowsKey(true);
        data.eyes().setActive(true);
        data.eyes().setFreeTicks(100);
        Sharingan.tick(player, data);
        helper.assertTrue(growth.shockTicks() == TomoeMoments.SHOCK_TICKS - 2, "it passes twice as fast with the eyes open");
        data.eyes().setActive(false);
        Sharingan.tick(player, data);
        helper.assertTrue(growth.shockTicks() == TomoeMoments.SHOCK_TICKS - 3, "than with them closed");
        growth.setShockTicks(0);
        helper.assertTrue(TomoeTree.window(player, 5) == 5, "and then it is over");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_tomoe_key")
    public static void newEyesCloseUntilTheKeyIsFound(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = uchiha(helper, 0);
        ShinobiData data = data(player);
        SharinganAwakening.awaken(player, data, SharinganAwakening.Route.PRESSURE);
        helper.assertTrue(data.eyes().isActive() && EyePackets.Growth.of(data).card(), "open, with the key card");
        data.eyes().setFreeTicks(1);
        Sharingan.tick(player, data);
        Sharingan.tick(player, data);
        helper.assertFalse(data.eyes().isActive(), "unnoticed, they close by themselves");
        Sharingan.toggle(player);
        helper.assertTrue(data.eyes().isActive() && !EyePackets.Growth.of(data).card(), "found: no more card");
        Sharingan.tick(player, data);
        helper.assertTrue(data.eyes().isActive(), "and they stay open");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_tomoe_tree")
    public static void theTomoeTree(GameTestHelper helper) {
        Player player = uchiha(helper, 1);
        ShinobiData data = data(player);
        EyeData eyes = data.eyes();
        eyes.growth().setShockTicks(0);
        helper.assertTrue(TomoeTree.free(eyes) == 2, "two points at the first tomoe, got " + TomoeTree.free(eyes));
        helper.assertFalse(TomoeTree.take(data, EyeSkill.SHARP_TIMING), "the second ring waits for the second tomoe");
        helper.assertTrue(TomoeTree.take(data, EyeSkill.LIGHT_FEET) && !TomoeTree.take(data, EyeSkill.LIGHT_FEET), "learned, once");
        Sharingan.advance(player, data, "x");
        Sharingan.advance(player, data, "x");
        eyes.growth().setShockTicks(0);
        helper.assertTrue(TomoeTree.free(eyes) == 8, "nine at the third, one spent: " + TomoeTree.free(eyes));
        helper.assertFalse(TomoeTree.take(data, EyeSkill.SPARE_BREATH), "a skill needs one that leads to it");
        helper.assertTrue(TomoeTree.take(data, EyeSkill.SHARP_TIMING) && TomoeTree.take(data, EyeSkill.SPARE_BREATH), "either of the two before it will do");
        helper.assertFalse(TomoeTree.take(data, EyeSkill.SLOW_WORLD), "the fourth ring needs a Mangekyō");
        eyes.setActive(false);
        helper.assertTrue(TomoeTree.window(player, 5) == 5, "closed eyes give nothing");
        eyes.setActive(true);
        helper.assertTrue(TomoeTree.window(player, 5) == 5 + TomoeTree.WINDOW_TICKS, "Sharp timing widens the windows");
        eyes.setSharinganXp(Sharingan.STAGE_XP[3] + TomoeTree.XP_PER_POINT);
        helper.assertTrue(TomoeTree.free(eyes) == 7, "fights bring more points: " + TomoeTree.free(eyes));

        ShinobiData copy = new ShinobiData();
        copy.load(data.save());
        helper.assertTrue(copy.eyes().growth().has(EyeSkill.SPARE_BREATH) && copy.eyes().growth().spent() == 3, "the tree is saved");
        net.minecraft.nbt.CompoundTag old = new net.minecraft.nbt.CompoundTag();
        old.putIntArray("Ranks", new int[] {2, 0, 3});
        EyeGrowth from = new EyeGrowth();
        from.load(old);
        helper.assertTrue(from.has(EyeSkill.EARLY_WARNING) && from.has(EyeSkill.TRUE_MIRROR) && !from.has(EyeSkill.LONG_GAZE), "the old tree's ranks become skills");
        TomoeTree.reset(data);
        helper.assertTrue(TomoeTree.free(eyes) == 10, "a reset gives every point back: " + TomoeTree.free(eyes));
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_tomoe_ledger")
    public static void theLedgerKeepsWhatTheEyesSaw(GameTestHelper helper) {
        Player player = uchiha(helper, 3);
        ShinobiData data = data(player);
        SparringNinja caster = ninja(helper, 2.5f, 2.5f);
        look(player, caster);
        data.eyes().setActive(true);
        helper.assertFalse(Sharingan.tryCopy(player, caster, WATER_BULLET), "no water nature: only seen");
        helper.assertTrue(data.eyes().growth().seen(WATER_BULLET.toString()) != null, "the ledger has it");
        data.identity().addNature(Nature.WATER, Clan.TRAINED_AFFINITY);
        CopyLedger.unlockSeen(player, data);
        helper.assertTrue(data.jutsu().isCopied(WATER_BULLET) && data.jutsu().masteryLevel(WATER_BULLET) == 1, "with the nature it is yours, at one star");
        Sharingan.tryCopy(player, caster, WATER_BULLET);
        Sharingan.tryCopy(player, caster, WATER_BULLET);
        helper.assertTrue(data.jutsu().masteryLevel(WATER_BULLET) == 2, "three watches: two stars, got " + data.jutsu().masteryLevel(WATER_BULLET));

        for (int i = 1; i < CopyLedger.WATCHES_SECRET; i++) {
            helper.assertFalse(Sharingan.tryCopy(player, caster, SECRET), "a clan's secret takes more than " + i);
        }
        helper.assertTrue(Sharingan.tryCopy(player, caster, SECRET), "then it is stolen");
        helper.assertTrue(com.noirm.traits.ClanJutsu.allowed(player, SECRET), "and can be used");

        for (int i = 0; i < CopyLedger.WATCHES_KEKKEI + 1; i++) {
            helper.assertFalse(Sharingan.tryCopy(player, caster, ICE), "ice without wind stays out of reach");
        }
        data.identity().addNature(Nature.WIND, Clan.TRAINED_AFFINITY);
        helper.assertTrue(Sharingan.tryCopy(player, caster, ICE), "water and wind together: the kekkei genkai is read");

        CopyLedger.watchMove(player, caster, Noirm.id("basic/jab"));
        ShinobiData copy = new ShinobiData();
        copy.load(data.save());
        helper.assertTrue(copy.eyes().growth().ledger().size() == data.eyes().growth().ledger().size() && copy.eyes().growth().copies() == data.eyes().growth().copies(),
                "the ledger is saved");
        discard(caster);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_tomoe_insight")
    public static void openEyesReadBodies(GameTestHelper helper) {
        Player player = uchiha(helper, 1);
        ShinobiData data = data(player);
        SparringNinja body = ninja(helper, 2.5f, 2.5f);
        look(player, body);
        data.eyes().setActive(true);
        helper.assertTrue(Insight.readsSeals(player, body), "one tomoe reads hand seals");
        body.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200));
        body.setInvisible(true);
        helper.assertTrue(Insight.flags(player, body) == 0, "one tomoe doesn't see through hiding");
        Sharingan.advance(player, data, "x");
        helper.assertTrue(Insight.flags(player, body) == Insight.HIDDEN, "two do");
        data.eyes().setActive(false);
        helper.assertTrue(Insight.flags(player, body) == 0 && !Insight.readsSeals(player, body), "closed eyes read nothing");
        discard(body);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_tomoe_mirror")
    public static void aPerfectParryThrowsTheMoveBack(GameTestHelper helper) {
        SparringNinja attacker = ninja(helper, 1.5f, 0.5f), uchiha = ninja(helper, 1.5f, 2.0f);
        uchiha.setSharinganStage(2);
        face(attacker, uchiha);
        face(uchiha, attacker);
        CombatSystem.requestAttack(attacker, AttackInput.HEAVY);
        CombatState theirs = CombatStates.get(attacker), mine = CombatStates.get(uchiha);
        var thrown = theirs.currentMove();
        boolean[] guarded = {false};
        helper.onEachTick(() -> {
            if (!guarded[0] && theirs.phaseTime() >= theirs.phaseLength() - 1) {
                guarded[0] = true;
                CombatSystem.setGuard(uchiha, true);
            }
            if (MirrorStrike.ready(uchiha) == null) {
                return;
            }
            CombatSystem.setGuard(uchiha, false);
            if (CombatSystem.requestAttack(uchiha, AttackInput.LIGHT)) {
                helper.assertTrue(mine.currentMove() == thrown, "their own move comes back at them");
                helper.assertTrue(MirrorStrike.ready(uchiha) == null, "once");
                discard(attacker, uchiha);
                helper.succeed();
            }
        });
    }

    @GameTest(template = "empty", batch = "noirm_tomoe_packets")
    public static void thePacketsSurviveTheWire(GameTestHelper helper) {
        Player player = uchiha(helper, 2);
        ShinobiData data = data(player);
        TomoeTree.take(data, EyeSkill.FAR_HANDS);
        EyePackets.Growth growth = EyePackets.Growth.of(data);
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        growth.encode(buf);
        helper.assertTrue(growth.equals(EyePackets.Growth.decode(buf)) && buf.readableBytes() == 0, "the growth packet reads back whole");
        helper.assertFalse(growth.equals(EyePackets.Growth.of(new ShinobiData())), "and differs from a stranger's");
        helper.succeed();
    }

    // ---------------------------------------------------------------- helpers

    private static net.minecraft.server.level.ServerPlayer uchiha(GameTestHelper helper, int tomoe) {
        TestKit.floor(helper);
        net.minecraft.server.level.ServerPlayer player = ProgressGameTests.player(helper);
        Vec3 pos = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        ClanSystem.assign(player, data(player), TestClans.SHARINGAN);
        for (int i = 0; i < tomoe; i++) {
            Sharingan.advance(player, data(player), "x");
        }
        data(player).eyes().setActive(tomoe > 0);
        return player;
    }

    private static SparringNinja ninja(GameTestHelper helper, float x, float z) {
        TestKit.floor(helper);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(com.noirm.combat.CombatData.DEFAULT_STYLE);
        ninja.joinClan(TestClans.PLAIN);
        return ninja;
    }

    private static void look(LivingEntity entity, LivingEntity at) {
        entity.lookAt(EntityAnchorArgument.Anchor.EYES, at.getEyePosition());
    }

    private static void face(LivingEntity entity, LivingEntity at) {
        look(entity, at);
        entity.setYHeadRot(entity.getYRot());
        entity.setYBodyRot(entity.getYRot());
    }

    private static void discard(LivingEntity... all) {
        for (LivingEntity e : all) {
            e.discard();
        }
    }

    private static ShinobiData data(Player player) {
        return ShinobiCapability.get(player).orElseThrow();
    }
}
