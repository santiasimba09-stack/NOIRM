package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.ClanSystem;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.EyeSide;
import com.noirm.dojutsu.Izanagi;
import com.noirm.dojutsu.Izanami;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.MangekyoTransplant;
import com.noirm.dojutsu.MangekyoTransplant.EyeInfo;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.heart.HeartData;
import com.noirm.heart.HeartPackets;
import com.noirm.heart.Standing;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.TrainingSystem;
import com.noirm.world.village.BuiltVillages;
import com.noirm.world.village.VillagePalette;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Love and hatred, what villages think of you, Izanagi and Izanami (docs/WAVE_BOTH_EYES.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HeartGameTests {
    private HeartGameTests() {}

    private static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static ServerPlayer uchiha(GameTestHelper helper, int tomoe) {
        TestKit.floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        Vec3 pos = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        ClanSystem.assign(player, data(player), tomoe < 0 ? TestClans.PLAIN : TestClans.SHARINGAN);
        for (int i = 0; i < tomoe; i++) {
            Sharingan.advance(player, data(player), "x");
        }
        return player;
    }

    @GameTest(template = "empty", batch = "noirm_heart")
    public static void anUchihaFeelsMoreAndLoveTurnsToHatred(GameTestHelper helper) {
        ServerPlayer uchiha = uchiha(helper, 3), other = uchiha(helper, -1), lover = uchiha(helper, 3);
        HeartData heart = data(uchiha).eyes().heart();
        helper.assertTrue(Heart.power(uchiha) == 1f && Mangekyo.powerScale(uchiha) == 1f, "an untouched heart adds nothing");
        Heart.hate(uchiha, 20, "crew_died");
        Heart.hate(other, 20, "crew_died");
        data(lover).eyes().heart().setLove(100);
        Heart.hate(lover, 20, "crew_died");
        helper.assertTrue(heart.hate() == 20f && data(other).eyes().heart().hate() == 20f * 0.35f, "anyone else feels a third of it");
        helper.assertTrue(data(lover).eyes().heart().hate() == 30f, "whoever loved most hates most, got " + data(lover).eyes().heart().hate());
        helper.assertTrue(Heart.power(lover) > Heart.power(uchiha) && Heart.power(uchiha) > 1f, "both feed the eyes");
        heart.setHate(100);
        heart.setLove(100); // so that nothing is asked
        float before = data(other).getMaxChakra();
        TrainingSystem.applyReserves(data(uchiha));
        helper.assertTrue(Heart.chakraScale(data(uchiha)) == 1f + Heart.THICKER && Heart.chakraScale(data(other)) == 1f && before > 0, "hatred makes the chakra thick");
        float warm = 0;
        for (int i = 0; i < 30; i++) {
            Heart.warm(other, 3f, "meal");
            warm = data(other).eyes().heart().love();
        }
        helper.assertTrue(Math.abs(warm - 16f * 0.35f) < 0.01f, "one day only warms so much, got " + warm);
        HeartData copy = new HeartData();
        copy.load(heart.save());
        helper.assertTrue(copy.hate() == heart.hate() && copy.love() == heart.love() && copy.deeds().equals(heart.deeds()), "saved");
        HeartPackets.Candle candle = HeartPackets.candle(uchiha);
        helper.assertTrue(candle.blood() && candle.hate() == 100 && candle.deeds().size() == 1, "shown as a candle");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_heart_dark")
    public static void theDarkChoiceAndTheWayBack(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 3);
        ShinobiData data = data(player);
        HeartData heart = data.eyes().heart();
        data.eyes().setMangekyo(true);
        Heart.hate(player, 100, "family_died");
        helper.assertTrue(Asks.waiting(player), "a full heart has to choose");
        Asks.answer(player, 1);
        helper.assertTrue(heart.hate() < 80 && heart.path() == HeartData.Path.OPEN && !Asks.waiting(player), "held on");
        Heart.hate(player, 100, "family_died");
        helper.assertTrue(!Asks.waiting(player), "isn't asked again the same day");
        float light = Heart.power(player);
        Heart.fall(player);
        helper.assertTrue(heart.isDark() && Heart.power(player) >= light + Heart.DARK - 0.001f && Heart.cold(player), "the dark is stronger");
        ServerLevel level = helper.getLevel();
        Standing standing = Standing.of(level);
        BuiltVillages.Entry far = new BuiltVillages.Entry(new BlockPos(900000, 64, 900000), 40, VillagePalette.values()[0]);
        helper.assertTrue(standing.get(player.getUUID(), far) <= Standing.HOSTILE, "no village opens its gates");
        Heart.candle(player);
        helper.assertTrue(heart.path() == HeartData.Path.BACK, "the first candle begins the way back");
        for (int i = 0; i < 5; i++) {
            Heart.saved(player);
        }
        Heart.candle(player);
        helper.assertTrue(heart.path() == HeartData.Path.BACK, "not yet: nobody was spared");
        for (int i = 0; i < 3; i++) {
            Heart.spared(player);
        }
        Heart.candle(player);
        helper.assertTrue(heart.path() == HeartData.Path.RETURNED && heart.hate() == 0 && standing.get(player.getUUID(), far) == 0, "came back");
        standing.set(player.getUUID(), far, -500);
        helper.assertTrue(standing.get(player.getUUID(), far) == -Standing.MAX && Standing.load(standing.save(new net.minecraft.nbt.CompoundTag())).get(player.getUUID(), far) == -Standing.MAX, "kept and saved");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_heart_surge")
    public static void eyesBurnForAFriendInDanger(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 2);
        SparringNinja friend = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 1.5f);
        helper.assertTrue(!Heart.surge(player, friend), "a stranger's danger is only a danger");
        data(player).eyes().heart().setLove(50);
        float before = Heart.power(player);
        helper.assertTrue(Heart.surge(player, friend) && Heart.power(player) == before + Heart.SURGE && data(player).eyes().isActive(), "love opens the eyes wider");
        helper.assertTrue(!Heart.surge(player, friend), "not over and over");
        friend.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_izanagi")
    public static void izanagiUndoesEveryDeathAndTakesTheEye(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 3);
        EyeData eyes = data(player).eyes();
        helper.assertTrue(Izanagi.begin(player, 200) && Izanagi.isDreaming(player), "the dream begins");
        for (int i = 1; i <= 2; i++) {
            player.setHealth(0);
            helper.assertTrue(ForgeHooks.onLivingDeath(player, player.damageSources().generic()), "the death doesn't happen");
            helper.assertTrue(player.getHealth() >= player.getMaxHealth() * Izanagi.MIN_HEALTH && Izanagi.undone(player) == i, "whole again, as often as it takes");
        }
        com.noirm.downed.Downed.testing = true; // as in a real game, where the dying collapse first
        try {
            helper.assertTrue(ForgeHooks.onLivingDeath(player, player.damageSources().magic()) && !com.noirm.downed.Downed.isDowned(player) && Izanagi.undone(player) == 3,
                    "a dreamer doesn't collapse either");
        } finally {
            com.noirm.downed.Downed.testing = false;
        }
        helper.assertTrue(!ForgeHooks.onLivingDeath(player, player.damageSources().genericKill()), "/kill still kills");
        player.setHealth(20);
        Izanagi.end(player);
        helper.assertTrue(eyes.isBlind(EyeSide.RIGHT) && !eyes.isBlind(EyeSide.LEFT) && Izanagi.pays(eyes) == EyeSide.LEFT, "the right eye closed, the left still sees");
        EyeData copy = new EyeData();
        copy.load(eyes.save());
        helper.assertTrue(copy.isGone(EyeSide.RIGHT), "for good");
        helper.assertTrue(MangekyoTransplant.transplant(player, data(player), EyeInfo.sharingan(1, "x")) == MangekyoTransplant.Outcome.MENDED && !eyes.isBlind(EyeSide.RIGHT),
                "surgery puts a new one in");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_izanami", timeoutTicks = 400)
    public static void izanamiHoldsThemUntilTheyAccept(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 3);
        // the circle is three blocks wide and leaves the 3x3 arena: whatever lies out there (lava, a hole) would end them before they accept
        TestKit.openHall(helper, -2, -2, 5, 6, 4);
        SparringNinja foe = helper.spawn(NoirmEntities.SPARRING_NINJA.get(), new Vec3(1.5, 1, 1.5));
        TestKit.steady(foe);
        foe.setYRot(0); // round the middle of the hall
        SparringNinja second = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 2.5f, 1f, 2.5f);
        helper.assertTrue(Izanami.canCatch(foe), "a ninja can choose");
        Izanami.begin(player, foe);
        float health = foe.getHealth();
        foe.hurt(player.damageSources().mobAttack(second), 5);
        helper.assertTrue(foe.getHealth() == health && Izanami.isCaught(foe), "no blow reaches them there");
        // the two ways out of it
        Izanami.accepts(second, player, 0.99f);
        helper.assertTrue(second.isRemoved(), "most go their own way");
        helper.succeedWhen(() -> helper.assertTrue(!Izanami.isCaught(foe) && Izanami.peace(foe, player.getUUID()),
                "they accept it in the end (alive " + foe.isAlive() + ", health " + foe.getHealth() + ", at " + helper.relativeVec(foe.position()) + ")"));
    }
}
