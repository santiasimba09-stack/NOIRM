package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.Bloodlines;
import com.noirm.clan.ClanData;
import com.noirm.clan.ClanSystem;
import com.noirm.clan.Nature;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.EyeSide;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.MangekyoAbility;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuProjectile;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.rinnegan.DoorPlaces;
import com.noirm.rinnegan.LittleMoon;
import com.noirm.rinnegan.RinneArts;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinneDoor;
import com.noirm.rinnegan.RinneDoors;
import com.noirm.rinnegan.RinneHunger;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneTrade;
import com.noirm.rinnegan.Rinnegan;
import com.noirm.weapon.ThrownWeapon;
import com.noirm.world.Destruction;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The Rinnegan: how it wakes, what it asks of the body, and the path of the gods (docs/WAVE_RINNEGAN.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RinneganGameTests {
    private RinneganGameTests() {}

    // ---------------------------------------------------------------- the waking

    @GameTest(template = "empty", batch = "noirm_rinne_wakes")
    public static void aBrushWithDeathStirsTheEyes(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, "");
        ShinobiData data = data(player);
        data.eyes().setEternal(true);
        hurtAlmostToDeath(player);
        helper.assertTrue(data.eyes().rinne().stirred() < 0, "without the Senju's blood nothing moves");

        ServerPlayer heir = uchiha(helper, "senju");
        ShinobiData two = data(heir);
        hurtAlmostToDeath(heir);
        helper.assertTrue(two.eyes().rinne().stirred() < 0, "nor without Eternal eyes");
        two.eyes().setEternal(true);
        helper.assertTrue(Rinnegan.ready(two), "both bloods and Eternal eyes: " + java.util.Arrays.toString(Rinnegan.needs(two)));
        Rinnegan.brink(new LivingDamageEvent(heir, heir.damageSources().generic(), 1f));
        helper.assertTrue(two.eyes().rinne().stirred() < 0, "a scratch doesn't wake them");
        hurtAlmostToDeath(heir);
        helper.assertTrue(two.eyes().rinne().stirred() == Rinnegan.day(helper.getLevel()), "a brush with death does");
        helper.assertFalse(two.eyes().rinne().has() || Rinnegan.ready(two), "but the rings take their five days, once");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_wakes")
    public static void ringedEyesDoNotTurnIntoAnotherEye(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, "");
        ShinobiData data = data(player);
        data.eyes().setMangekyo(false);
        data.eyes().setSharinganStage(com.noirm.dojutsu.EyeData.MAX_STAGE);
        helper.assertTrue(com.noirm.dojutsu.Mangekyo.canAwaken(data), "three tomoe may open a Mangekyo");
        Rinnegan.give(player, data, RinneData.Eyes.BOTH);
        helper.assertFalse(com.noirm.dojutsu.Mangekyo.canAwaken(data), "but not with a ring in both eyes");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_wakes")
    public static void theDawnCuresBlindEyesAndTakesNothing(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, "senju");
        ShinobiData data = data(player);
        for (EyeSide side : EyeSide.values()) {
            data.eyes().setStrain(side, 100f);
            data.eyes().setGone(side, true);
        }
        helper.assertTrue(data.eyes().isBlind(), "blind before the dawn");
        helper.assertFalse(Rinnegan.woken(player, data), "nothing opens without the dawn");
        Rinnegan.open(player, data);
        helper.assertFalse(data.eyes().isBlind(), "the dawn gives the sight back");
        helper.assertTrue(data.eyes().rinne().choosing() && !data.eyes().rinne().has(), "the rings are given when the scene is over");
        float health = player.getHealth();
        LivingHurtEvent blow = new LivingHurtEvent(player, player.damageSources().generic(), 8f);
        com.noirm.rinnegan.RinneBody.ringedHurt(blow);
        helper.assertTrue(blow.isCanceled() && player.getHealth() == health, "nothing touches who is waking");
        helper.assertTrue(Rinnegan.woken(player, data), "it is over");
        helper.assertTrue(data.eyes().rinne().eyes() == RinneData.Eyes.BOTH && Rinnegan.isOpen(player), "both eyes are rings");
        helper.assertFalse(Rinnegan.woken(player, data), "it happens once");
        helper.assertTrue(Rinnegan.rings(Mangekyo.look(data.eyes())) == 2, "others see two ringed eyes");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_wakes")
    public static void theRingsMakeWayForTheOldEyes(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, "senju");
        ShinobiData data = data(player);
        data.eyes().setAbilities(MangekyoAbility.AMATERASU, MangekyoAbility.TSUKUYOMI);
        Mangekyo.syncJutsu(data);
        Rinnegan.give(player, data, RinneData.Eyes.ONE);
        helper.assertTrue(data.jutsu().knows(MangekyoAbility.AMATERASU.jutsu()) && data.jutsu().knows(MangekyoAbility.TSUKUYOMI.jutsu()), "nothing is lost");
        Rinnegan.makeWay(player, data, MangekyoAbility.TSUKUYOMI.jutsu());
        helper.assertTrue(data.eyes().isRinneOpen(), "the right eye works beside the ringed left one");
        Rinnegan.makeWay(player, data, MangekyoAbility.AMATERASU.jutsu());
        helper.assertTrue(!data.eyes().isRinneOpen() && data.eyes().isMangekyoActive(), "the left eye's own power takes the rings' place");
        com.noirm.dojutsu.EyeWheel.tap(player);
        com.noirm.dojutsu.EyeWheel.tap(player);
        helper.assertTrue(data.eyes().isRinneOpen(), "past the plain Sharingan, the key brings them back");
        float one = Rinnegan.power(player);

        Rinnegan.give(player, data, RinneData.Eyes.BOTH);
        helper.assertTrue(Rinnegan.power(player) > one, "from two eyes the paths come out stronger");
        Rinnegan.makeWay(player, data, Mangekyo.SUSANOO);
        helper.assertTrue(data.eyes().isRinneOpen(), "the giant stands with the rings open");
        com.noirm.dojutsu.EyeWheel.tap(player);
        helper.assertTrue(data.eyes().isActive() && Rinnegan.rings(Mangekyo.look(data.eyes())) == 0 && Mangekyo.look(data.eyes()) != 0, "a tap: everybody sees the Mangekyō again");
        Rinnegan.turn(player, data, RinnePath.NARAKA);
        helper.assertTrue(Rinnegan.ringPath(Mangekyo.look(data.eyes())) == RinnePath.NARAKA && Rinnegan.rings(Mangekyo.look(data.eyes())) == 2, "turning the wheel opens them, and the look carries the path");
        Rinnegan.give(player, data, RinneData.Eyes.BORROWED);
        com.noirm.dojutsu.EyeWheel.tap(player);
        helper.assertTrue(data.eyes().rinne().shown(), "somebody else's rings never leave the eye");
        Rinnegan.give(player, data, RinneData.Eyes.BOTH);
        Rinnegan.turn(player, data, RinnePath.NARAKA);

        RinneData copy = new RinneData();
        data.eyes().rinne().setPaid(3f);
        data.eyes().rinne().use(RinnePath.NARAKA, 7);
        RinneData.load(copy, RinneData.save(data.eyes().rinne()));
        helper.assertTrue(copy.eyes() == RinneData.Eyes.BOTH && copy.path() == RinnePath.NARAKA && copy.paid() == 3f && copy.used(RinnePath.NARAKA) == 7
                && copy.used(RinnePath.DEVA) == 0, "it is all there after the world is closed and opened");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the body

    @GameTest(template = "empty", batch = "noirm_rinne_body")
    public static void nearInvincibleWhileTheRingsAreOpen(GameTestHelper helper) {
        TestKit.openHall(helper, -5, -5, 7, 9, 6);
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju");
        ShinobiData data = data(player);
        SparringNinja ninja = ninja(helper, 1.5f, 7.5f);
        net.minecraftforge.event.entity.living.LivingHurtEvent blow = new net.minecraftforge.event.entity.living.LivingHurtEvent(player, player.damageSources().mobAttack(ninja), 10f);
        com.noirm.rinnegan.RinneBody.ringedHurt(blow);
        helper.assertTrue(blow.getAmount() == 10f * com.noirm.rinnegan.RinneBody.BOTH_TAKE, "half of a blow lands: " + blow.getAmount());
        for (RinnePath path : RinnePath.values()) {
            data.eyes().rinne().use(path, com.noirm.rinnegan.RinneMastery.tenths(1f));
        }
        helper.assertTrue(com.noirm.rinnegan.RinneBody.takes(player) < 0.32f, "of a master's body less than a third: " + com.noirm.rinnegan.RinneBody.takes(player));
        helper.assertTrue(com.noirm.genjutsu.GazePower.suggestChance(ninja, player) == 0f, "no gaze takes hold");
        float regen = data.chakraRegenMultiplier();
        Rinnegan.putAway(player, data);
        helper.assertTrue(com.noirm.rinnegan.RinneBody.takes(player) == 1f && regen > 2.9f * data.chakraRegenMultiplier(), "put away, the body is a body again");
        Rinnegan.turn(player, data, RinnePath.DEVA);

        net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), ninja);
        Vec3 behind = helper.absoluteVec(new Vec3(1.5, 2.2, 4.5));
        arrow.setPos(behind);
        Vec3 way = player.position().add(0, 1.2, 0).subtract(behind).normalize();
        arrow.setDeltaMovement(way.scale(1.5));
        float chakra = data.getChakra();
        net.minecraftforge.event.entity.ProjectileImpactEvent hit = new net.minecraftforge.event.entity.ProjectileImpactEvent(arrow, new net.minecraft.world.phys.EntityHitResult(player));
        com.noirm.rinnegan.RinneBody.ringedShot(hit);
        helper.assertTrue(hit.getImpactResult() == net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult.SKIP_ENTITY && arrow.getDeltaMovement().length() < 0.2,
                "an arrow from behind stops in the air: " + arrow.getDeltaMovement().length());
        helper.assertTrue(data.getChakra() < chakra, "for a little chakra");
        ninja.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_body")
    public static void aGreatPushCostsNothingButChakra(GameTestHelper helper) {
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju");
        ShinobiData data = data(player);
        float whole = data.getMaxChakra(), first = RinneArts.pushCost(data, RinneArts.GREAT - RinneArts.TAP);
        helper.assertTrue(Math.abs(first - whole * RinneArts.GREAT_SHARE) < 0.5f, "the first ones: half of what you hold, " + first + " of " + whole);
        data.eyes().rinne().use(RinnePath.DEVA, com.noirm.rinnegan.RinneMastery.tenths(1f));
        float village = RinneArts.pushCost(data, RinneArts.great(5) - RinneArts.TAP);
        helper.assertTrue(village > whole * 0.82f && village <= whole * RinneArts.VILLAGE_SHARE + 0.01f, "one that takes a village: nearly everything, " + village);
        helper.succeed();
    }

    /** The ground under whoever pushes goes too (v0.57.0: a full push left its caster with one heart at the bottom of their own crater). */
    @GameTest(template = "empty", batch = "noirm_rinne_fall")
    public static void nobodyDiesInTheirOwnCrater(GameTestHelper helper) {
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju"), one = ringed(helper, RinneData.Eyes.ONE, "senju"), plain = ProgressGameTests.player(helper);
        helper.assertTrue(landing(player, 40f) == 0f, "two open rings push back at the ground");
        helper.assertTrue(landing(one, 40f) > 0f && landing(one, 40f) < 1f, "one softens it");
        helper.assertTrue(landing(plain, 40f) == 1f, "and nobody else is spared");
        RinneArts.push(player, 0.2f, 0.4f);
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING), "a great push lets its caster down slowly, whoever they are");
        player.discard();
        helper.runAfterDelay(70, () -> { // (the wave still walks: ended at once, it staggers the fighters of the next test)
            heal(helper, 24);
            TestKit.clearStrays(helper, 14);
            helper.succeed();
        });
    }

    private static float landing(ServerPlayer player, float blocks) {
        var fall = new net.minecraftforge.event.entity.living.LivingFallEvent(player, blocks, 1f);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(fall);
        return fall.getDamageMultiplier();
    }

    // ---------------------------------------------------------------- the price of calling back the dead

    @GameTest(template = "empty", batch = "noirm_rinne_price")
    public static void theBodyPaysAndMendsByTheDay(GameTestHelper helper) {
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju");
        RinneData rinne = data(player).eyes().rinne();
        float whole = player.getMaxHealth();
        Rinnegan.pay(player, 4f);
        helper.assertTrue(player.getMaxHealth() == whole - 4f && rinne.paid() == 4f, "two hearts are gone: " + player.getMaxHealth() + " of " + whole);
        Rinnegan.pay(player, 1000f);
        helper.assertTrue(Math.abs(player.getMaxHealth() - Rinnegan.LEAST) < 0.01f && !Rinnegan.canPay(player, 1f), "it never takes the last ones: " + player.getMaxHealth());
        float owed = rinne.paid();
        rinne.setLastMend(Rinnegan.day(helper.getLevel()) - 1);
        player.tickCount = 40;
        Rinnegan.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
        helper.assertTrue(Math.abs(rinne.paid() - (owed - Rinnegan.MEND)) < 0.01f && Math.abs(player.getMaxHealth() - Rinnegan.LEAST - Rinnegan.MEND) < 0.01f,
                "a heart comes back with the day: " + rinne.paid());

        ServerPlayer uzumaki = ringed(helper, RinneData.Eyes.BOTH, "uzumaki");
        float before = uzumaki.getMaxHealth();
        Rinnegan.pay(uzumaki, 4f);
        helper.assertTrue(uzumaki.getMaxHealth() == before - 2f, "an Uzumaki's body gives half");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the gods

    @GameTest(template = "empty", batch = "noirm_rinne_push", timeoutTicks = 60)
    public static void aPushThrowsAndAPullBrings(GameTestHelper helper) {
        TestKit.openHall(helper, -5, -5, 7, 9, 6);
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju");
        SparringNinja ninja = ninja(helper, 1.5f, 3.5f);
        float health = ninja.getHealth();
        RinneArts.push(player, 0f, 1f);
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(ninja.getHealth() < health, "the push hurts");
            helper.assertTrue(ninja.getZ() - player.getZ() > 3.2, "and throws: " + (ninja.getZ() - player.getZ()));
            ninja.setDeltaMovement(Vec3.ZERO);
            Vec3 far = helper.absoluteVec(new Vec3(1.5, 1, 8.5));
            ninja.moveTo(far.x, far.y, far.z);
            TestKit.face(player, ninja);
            helper.assertTrue(RinneArts.pull(player, 1f) == ninja, "the pull takes whoever is looked at");
        });
        double[] nearest = {99};
        helper.onEachTick(() -> {
            if (helper.getTick() > 9) {
                nearest[0] = Math.min(nearest[0], ninja.distanceTo(player));
            }
        });
        helper.runAfterDelay(34, () -> {
            helper.assertTrue(nearest[0] < 3, "to the hand: " + nearest[0]);
            ninja.discard();
            heal(helper, 16);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_rinne_great", timeoutTicks = 100)
    public static void aGreatPushTakesTheGroundAndGivesTheChestBack(GameTestHelper helper) {
        TestKit.openHall(helper, -5, -5, 7, 7, 6);
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju");
        BlockPos chest = new BlockPos(5, 1, 1), ground = new BlockPos(4, 0, 4);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(4, new ItemStack(Items.DIAMOND, 7));
        com.noirm.config.NoirmConfig.GREAT_SCARS_HEAL.override(true);
        RinneArts.push(player, 0.2f, 1f);
        helper.runAfterDelay(40, () -> {
            com.noirm.config.NoirmConfig.GREAT_SCARS_HEAL.reset();
            helper.assertBlockPresent(Blocks.AIR, chest);
            helper.assertBlockPresent(Blocks.AIR, ground);
            helper.assertTrue(Destruction.willRestore(helper.absolutePos(ground)), "the ground remembers");
            helper.assertItemEntityNotPresent(Items.DIAMOND, chest, 12);
            heal(helper, 60);
            helper.assertBlockPresent(Blocks.CHEST, chest);
            helper.assertBlockPresent(Blocks.STONE, ground);
            ItemStack back = ((ChestBlockEntity) helper.getBlockEntity(chest)).getItem(4);
            helper.assertTrue(back.is(Items.DIAMOND) && back.getCount() == 7, "what was in the chest is in it again: " + back);
            // the way it is played: what a great art tears out stays gone, and what was in the chest lies there
            helper.assertTrue(Destruction.erase(helper.getLevel(), helper.absolutePos(ground), 0.7f), "a small hole first");
            helper.assertTrue(Destruction.uproot(helper.getLevel(), helper.absolutePos(chest), 3.5f), "the chest goes");
            Destruction.uproot(helper.getLevel(), helper.absolutePos(ground), 3.5f);
            helper.assertTrue(!Destruction.willRestore(helper.absolutePos(chest)) && !Destruction.willRestore(helper.absolutePos(ground)), "nothing of it comes back");
            helper.assertItemEntityPresent(Items.DIAMOND, chest, 3);
            helper.setBlock(ground, Blocks.STONE);
            TestKit.clearAround(helper);
        });
    }

    /** Two who gather at the same time: neither push passes, and after three seconds the one who had less to give takes both. */
    @GameTest(template = "empty", batch = "noirm_rinne_clash", timeoutTicks = 240)
    public static void twoGreatPushesLeanOnEachOther(GameTestHelper helper) {
        TestKit.openHall(helper, -3, -3, 6, 14, 6);
        com.noirm.config.NoirmConfig.GREAT_SCARS_HEAL.override(true);
        ServerPlayer strong = ringed(helper, RinneData.Eyes.BOTH, "senju"), weak = ringed(helper, RinneData.Eyes.BOTH, "senju");
        weak.setPos(helper.absoluteVec(new Vec3(1.5, 1, 11.5)));
        helper.getLevel().addFreshEntity(weak); // (a test player isn't in the world by itself, and nobody meets who isn't there)
        ShinobiData theirs = data(weak);
        RinneArts.press(weak, theirs, 0, true);
        for (int i = 0; i < 60; i++) {
            RinneArts.tick(weak, theirs);
        }
        helper.assertTrue(RinneArts.firm(weak), "one gathers");
        theirs.setChakra(theirs.getMaxChakra() * 0.05f);
        RinneArts.push(strong, 0.3f, 0.5f, 0f);
        helper.runAfterDelay(30, () -> helper.assertFalse(com.noirm.combat.CombatSystem.isStaggered(weak), "the other's doesn't pass: they lean on each other"));
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(com.noirm.combat.CombatSystem.isStaggered(weak), "whoever had less to give takes both");
            helper.assertFalse(com.noirm.combat.CombatSystem.isStaggered(strong), "and the other stands");
            weak.discard();
        });
        helper.runAfterDelay(170, () -> { // (its wave still walks over the land for a while: healed too early, the next test stands in the rubble)
            com.noirm.config.NoirmConfig.GREAT_SCARS_HEAL.reset();
            heal(helper, 160);
            TestKit.clearStrays(helper, 60);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_rinne_moon", timeoutTicks = 420)
    public static void theLittleMoonHangsUntilItIsCalledDown(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju");
        ShinobiData data = data(player);
        com.noirm.config.NoirmConfig.GREAT_SCARS_HEAL.override(true); // the tests after this one need the ground
        LittleMoon moon = LittleMoon.call(player, helper.absoluteVec(new Vec3(1.5, 1, 1.5)), 0.4f);
        helper.assertTrue(moon != null && moon.phase() == LittleMoon.Phase.SEED && LittleMoon.of(player) == moon, "a seed leaves the hands");
        int[] called = {0};
        helper.onEachTick(() -> {
            if (called[0] == 0 && moon.phase() == LittleMoon.Phase.WHOLE) {
                called[0] = 1;
                BlockPos heart = BlockPos.containing(moon.to());
                long solid = BlockPos.betweenClosedStream(heart.offset(-11, -11, -11), heart.offset(11, 11, 11)).filter(p -> !helper.getLevel().getBlockState(p).isAir()).count();
                helper.assertTrue(solid > 1200, "it is made of real ground: " + solid + " blocks over " + helper.getLevel().getBiome(heart).unwrapKey());
                helper.assertTrue(helper.getLevel().getBlockState(heart).isAir(), "round a hollow heart");
                // the next one still rests, but the one that hangs there comes when it is called
                data.eyes().rinne().rest(RinnePath.DEVA, 1, helper.getLevel().getGameTime(), 2000);
                player.setXRot(60);
                RinneArts.press(player, data, 1, true);
                helper.assertTrue(moon.phase() == LittleMoon.Phase.WHOLE, "a hand is raised to it (held on, it would rise for good)");
                RinneArts.press(player, data, 1, false);
                helper.assertTrue(moon.phase() == LittleMoon.Phase.FALL, "it falls");
                helper.assertTrue(moon.phase() != LittleMoon.Phase.WHOLE, "and doesn't hang any more");
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(called[0] == 1 && moon.isRemoved(), "still " + moon.phase());
            BlockPos heart = BlockPos.containing(moon.from());
            helper.assertTrue(BlockPos.betweenClosedStream(heart.offset(-9, -9, -9), heart.offset(9, 9, 9)).allMatch(p -> helper.getLevel().getBlockState(p).isAir()),
                    "and leaves nothing hanging: " + left(helper, heart));
            com.noirm.config.NoirmConfig.GREAT_SCARS_HEAL.reset();
            heal(helper, 120);
        });
    }

    /** Called over the tip of a rock, where all the land round it lies far lower, it is as whole as over a meadow. */
    @GameTest(template = "empty", batch = "noirm_rinne_moon_peak", timeoutTicks = 420)
    public static void aMoonOverAPeakIsWholeToo(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju");
        com.noirm.config.NoirmConfig.GREAT_SCARS_HEAL.override(true);
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos foot = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
        for (int i = 0; i < 24; i++) {
            level.setBlockAndUpdate(foot.above(i), Blocks.STONE.defaultBlockState());
        }
        LittleMoon moon = LittleMoon.call(player, helper.absoluteVec(new Vec3(1.5, 1, 1.5)), 0.4f);
        BlockPos heart = BlockPos.containing(moon.to());
        long[] solid = {0};
        helper.onEachTick(() -> {
            if (solid[0] == 0 && moon.phase() == LittleMoon.Phase.WHOLE) {
                solid[0] = BlockPos.betweenClosedStream(heart.offset(-11, -11, -11), heart.offset(11, 11, 11)).filter(p -> !level.getBlockState(p).isAir()).count();
                moon.bringDown(moon.to().subtract(0, 40, 0));
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(solid[0] > 0 && moon.isRemoved(), "still " + moon.phase());
            com.noirm.config.NoirmConfig.GREAT_SCARS_HEAL.reset();
            heal(helper, 400);
            for (int i = 0; i < 24; i++) {
                level.setBlockAndUpdate(foot.above(i), Blocks.AIR.defaultBlockState());
            }
            helper.assertTrue(solid[0] > 1200, "real ground, from round the foot of the rock too: " + solid[0]);
        });
    }

    /** What still hangs there. */
    private static String left(GameTestHelper helper, BlockPos heart) {
        return BlockPos.betweenClosedStream(heart.offset(-9, -9, -9), heart.offset(9, 9, 9)).filter(p -> !helper.getLevel().getBlockState(p).isAir()).limit(5)
                .map(p -> helper.getLevel().getBlockState(p).getBlock().getDescriptionId() + " at " + p.subtract(heart).toShortString()).toList().toString();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_moon_snow", timeoutTicks = 420)
    public static void snowOnAMoonComesDownWithIt(GameTestHelper helper) {
        TestKit.floor(helper);
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju");
        com.noirm.config.NoirmConfig.GREAT_SCARS_HEAL.override(true);
        LittleMoon moon = LittleMoon.call(player, helper.absoluteVec(new Vec3(1.5, 1, 1.5)), 0.4f);
        BlockPos sky = BlockPos.containing(moon.to());
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput(),
                "fillbiome %d %d %d %d %d %d minecraft:snowy_plains".formatted(sky.getX() - 12, sky.getY() - 12, sky.getZ() - 12, sky.getX() + 12, sky.getY() + 14, sky.getZ() + 12));
        helper.assertTrue(level.getBiome(sky).is(net.minecraft.world.level.biome.Biomes.SNOWY_PLAINS), "it is cold up there");
        int[] snow = {0};
        helper.onEachTick(() -> {
            if (moon.phase() == LittleMoon.Phase.WHOLE && snow[0] == 0) { // it snows on it, as it does on any hill
                for (int dx = -5; dx <= 5; dx++) {
                    for (int dz = -5; dz <= 5; dz++) {
                        BlockPos top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, sky.offset(dx, 0, dz));
                        if (level.getBiome(sky).value().shouldSnow(level, top)) {
                            level.setBlockAndUpdate(top, Blocks.SNOW.defaultBlockState());
                            snow[0]++;
                        }
                    }
                }
                moon.bringDown(moon.to().subtract(0, 40, 0));
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(snow[0] > 20 && moon.isRemoved(), "still " + moon.phase() + " with " + snow[0] + " snow");
            helper.assertTrue(left(helper, sky).equals("[]"), "nothing hangs there: " + left(helper, sky));
            com.noirm.config.NoirmConfig.GREAT_SCARS_HEAL.reset();
            heal(helper, 120);
        });
    }

    // ---------------------------------------------------------------- one eye: trading places

    @GameTest(template = "empty", batch = "noirm_rinne_trade", timeoutTicks = 200)
    public static void twoPlacesAreTradedAndTheSpeedStaysWithThePlace(GameTestHelper helper) {
        TestKit.openHall(helper, -5, -5, 7, 11, 6);
        ServerPlayer player = ringed(helper, RinneData.Eyes.ONE, "senju");
        SparringNinja ninja = ninja(helper, 1.5f, 8.5f);
        TestKit.face(player, ninja);
        helper.assertTrue(RinneTrade.seen(player, RinneTrade.RANGE) == ninja, "the eye takes what it looks at");
        Vec3 here = player.position(), there = ninja.position();
        player.fallDistance = 9f; // in the middle of a fall
        RinneArts.press(player, data(player), 2, true);
        RinneArts.press(player, data(player), 2, false);
        helper.assertTrue(player.position().equals(here), "the ring is seen first");
        ThrownWeapon kunai = new ThrownWeapon(com.noirm.weapon.NinjaWeapons.THROWN_WEAPON.get(), helper.getLevel());
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 3, 5.5));
        helper.runAfterDelay(RinneTrade.WARNING + 1, () -> {
            helper.assertTrue(player.position().distanceTo(there) < 0.6 && ninja.position().distanceTo(here) < 0.6,
                    "they changed places: " + player.position().distanceTo(there) + ", " + ninja.position().distanceTo(here));
            helper.assertTrue(player.fallDistance < 1f, "the fall is no longer yours: " + player.fallDistance);
            helper.assertTrue(CombatSystem.isStaggered(ninja), "and they stand lost for a moment");
            Vec3 look = player.getLookAngle(), way = ninja.position().subtract(player.position()).normalize();
            helper.assertTrue(look.dot(way) > 0.9, "you face the one you traded with: " + look.dot(way));
            helper.assertTrue(data(player).eyes().rinne().trades(helper.getLevel().getGameTime()) == RinneTrade.THREE - 1, "two are left");
            // a kunai in the air: you fly on the way it flew
            ninja.discard();
            kunai.setPos(at);
            kunai.setNoGravity(true);
            kunai.setDeltaMovement(helper.absoluteVec(new Vec3(1, 0, 0)).subtract(helper.absoluteVec(Vec3.ZERO)).scale(0.5));
            helper.getLevel().addFreshEntity(kunai);
        });
        int[] left = {-1};
        helper.onEachTick(() -> {
            if (left[0] < 0 && kunai.isAddedToWorld() && kunai.position().distanceTo(at) > 0.2) { // it really flies (where it is may still be asleep)
                helper.assertTrue(RinneTrade.start(player, player, kunai), "a kunai can be traded with");
                left[0] = RinneTrade.WARNING + 1;
                return;
            }
            if (left[0] < 0 || --left[0] != 0) {
                return;
            }
            helper.assertTrue(player.position().distanceTo(at) < 3.5, "you are where the kunai was: " + player.position().distanceTo(at));
            helper.assertTrue(player.getDeltaMovement().horizontalDistance() > 0.2, "and fly on like it: " + player.getDeltaMovement());
            kunai.discard();
            TestKit.clearAround(helper);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_rinne_trade_rules")
    public static void threeInARowThenTheEyeRests(GameTestHelper helper) {
        ServerPlayer player = ringed(helper, RinneData.Eyes.ONE, "senju");
        RinneData rinne = data(player).eyes().rinne();
        for (int i = 0; i < RinneTrade.THREE; i++) {
            helper.assertTrue(rinne.tradeRest(1000 + i * 40) == 0, "trade " + (i + 1) + " is ready");
            rinne.traded(1000 + i * 40, RinneTrade.REST);
        }
        helper.assertTrue(rinne.trades(1090) == 0 && rinne.tradeRest(1090) == 1080 + RinneTrade.REST - 1090, "then it rests: " + rinne.tradeRest(1090));
        helper.assertTrue(rinne.trades(1080 + RinneTrade.REST) == RinneTrade.THREE, "and all three are back at once");
        rinne.traded(5000, RinneTrade.REST);
        helper.assertTrue(rinne.trades(5001) == 2 && rinne.trades(5000 + RinneTrade.REST) == RinneTrade.THREE, "one alone comes back too");
        rinne.useOwn(9);
        RinneData copy = new RinneData();
        RinneData.load(copy, RinneData.save(rinne));
        helper.assertTrue(copy.usedOwn() == 9, "what the eye has learned is kept");
        helper.succeed();
    }

    // ---------------------------------------------------------------- one eye: doors

    @GameTest(template = "empty", batch = "noirm_rinne_door", timeoutTicks = 200)
    public static void aDoorTakesWalkersAndArrowsWithTheWayTheyHad(GameTestHelper helper) {
        TestKit.openHall(helper, -4, -4, 7, 24, 6);
        ServerPlayer player = ringed(helper, RinneData.Eyes.ONE, "senju");
        // its front looks to +z, and so do whoever goes in walk to -z
        RinneDoor door = RinneDoor.open(player, helper.absoluteVec(new Vec3(1.5, 1, 3.5)), 0f, to(helper, 1.5, 1, 17.5), 160);
        SparringNinja early = ninja(helper, 1.5f, 4.5f);
        for (int i = 0; i < 6; i++) {
            helper.runAfterDelay(1 + i, () -> early.setPos(early.position().add(0, 0, -0.4)));
        }
        helper.runAfterDelay(9, () -> {
            helper.assertTrue(door.clearness(1f) > 0f || local(helper, early).z < 3, "black water is no door: " + local(helper, early));
            early.discard();
        });
        SparringNinja[] walker = new SparringNinja[1];
        Arrow[] arrow = new Arrow[1];
        int[] open = {-1};
        boolean[] flown = {false};
        helper.onEachTick(() -> {
            if (open[0] < 0 && door.clearness(0f) > 0f && door.openness(0f) > 0.9f) {
                open[0] = (int) helper.getTick();
                arrow[0] = new Arrow(helper.getLevel(), door.getX(), door.getY() + 2, door.getZ() + 6);
                arrow[0].setNoGravity(true);
                arrow[0].setDeltaMovement(0, 0, -0.9);
                helper.getLevel().addFreshEntity(arrow[0]);
            }
            int t = open[0] < 0 ? -1 : (int) helper.getTick() - open[0];
            if (t == 12) { // (only now, or the arrow would find them first)
                helper.assertTrue(flown[0], "the arrow went in: " + local(helper, arrow[0]));
                walker[0] = ninja(helper, 1.2f, 5.5f);
            }
            if (t > 12 && walker[0].position().distanceTo(door.position()) < 5) {
                walker[0].setYRot(180f);
                walker[0].setPos(walker[0].position().add(0, 0, -0.25));
            }
            RinneDoor other = door.other();
            if (t > 0 && !flown[0] && arrow[0].position().distanceTo(door.position()) > arrow[0].position().distanceTo(other.position())) {
                flown[0] = true;
                Vec3 speed = arrow[0].getDeltaMovement(), front = Vec3.directionFromRotation(0, other.facing());
                helper.assertTrue(local(helper, arrow[0]).z > 12, "the arrow flies on over there: " + local(helper, arrow[0]));
                helper.assertTrue(speed.normalize().dot(front) > 0.98 && speed.length() > 0.7, "out of its front, as fast as before: " + speed + " by " + front);
                arrow[0].discard();
            }
            if (t == 32) {
                Vec3 out = walker[0].position().subtract(other.position()), front = Vec3.directionFromRotation(0, other.facing());
                helper.assertTrue(out.length() < 3 && out.dot(front) > 0, "whoever walks in comes out before the other door: " + local(helper, walker[0]));
                helper.assertTrue(Math.abs(Mth.wrapDegrees(walker[0].getYRot() - other.facing())) < 1, "and looks the way they went: " + walker[0].getYRot() + ", " + other.facing());
                walker[0].discard();
                door.shut();
            }
            if (t == 32 + RinneDoor.SHUTS + 6) {
                helper.assertTrue(door.isRemoved() && other.isRemoved(), "both sides shut together");
                TestKit.clearAround(helper);
                helper.succeed();
            }
        });
    }

    @GameTest(template = "empty", batch = "noirm_rinne_door_player", timeoutTicks = 160)
    public static void aPlayerStepsOutWhereTheirStepWasGoing(GameTestHelper helper) {
        TestKit.openHall(helper, -4, -4, 7, 24, 6);
        ServerPlayer player = ringed(helper, RinneData.Eyes.ONE, "senju");
        RinneDoor door = RinneDoor.open(player, helper.absoluteVec(new Vec3(1.5, 1, 3.5)), 0f, to(helper, 1.5, 1, 17.5), 160);
        boolean[] done = {false};
        helper.onEachTick(() -> {
            if (done[0] || door.clearness(0f) <= 0f) {
                return;
            }
            done[0] = true;
            RinneDoor other = door.other();
            player.moveTo(door.getX() + 0.5, door.getY(), door.getZ() - 0.3, 170f, 12f); // a third of a block past the water, a little to one side
            player.fallDistance = 7f;
            door.through(player, true);
            Vec3 out = player.position().subtract(other.position()), front = Vec3.directionFromRotation(0, other.facing());
            helper.assertTrue(Math.abs(out.dot(front) - 0.3) < 0.02 && Math.abs(out.length() - Math.hypot(0.3, 0.5)) < 0.02, "the same step goes on: " + out + " before " + front);
            helper.assertTrue(Math.abs(Mth.wrapDegrees(player.getYRot() - other.facing() + 10f)) < 0.5f && player.getXRot() == 12f, "and the same look: " + player.getYRot() + ", " + other.facing());
            helper.assertTrue(player.fallDistance == 0f, "nobody lands hard behind a door");
            door.shut();
            TestKit.clearAround(helper);
            helper.succeed();
        });
    }

    /** What the water shows is what stands there: of a closed room its walls, and nothing behind them. */
    @GameTest(template = "empty", batch = "noirm_rinne_door_sight", timeoutTicks = 200)
    public static void theWaterShowsTheRoomBehindAndNoMore(GameTestHelper helper) {
        TestKit.openHall(helper, -4, -4, 7, 24, 8);
        for (BlockPos at : BlockPos.betweenClosed(new BlockPos(-2, 0, 14), new BlockPos(5, 7, 21))) { // two thick, five by five by four inside
            boolean in = at.getX() >= -1 && at.getX() <= 3 && at.getZ() >= 16 && at.getZ() <= 20 && at.getY() >= 1 && at.getY() <= 4;
            helper.setBlock(at, in ? Blocks.AIR : Blocks.STONE);
        }
        ServerPlayer player = ringed(helper, RinneData.Eyes.ONE, "senju");
        RinneDoor door = RinneDoor.open(player, helper.absoluteVec(new Vec3(1.5, 1, 3.5)), 0f, to(helper, 1.5, 1, 18.5), 160);
        boolean[] done = {false};
        helper.onEachTick(() -> {
            if (!done[0] && door.clearness(0f) > 0f) {
                done[0] = true;
                helper.assertTrue(door.other().shows() == 2 * 25 + 4 * 20, "floor, roof and four walls: " + door.other().shows());
                door.shut();
                for (BlockPos at : BlockPos.betweenClosed(new BlockPos(-2, 1, 14), new BlockPos(5, 7, 21))) {
                    helper.setBlock(at, Blocks.AIR);
                }
                TestKit.clearAround(helper);
                helper.succeed();
            }
        });
    }

    /** A world with nobody in it stands still after a quarter of a minute; a door wakes it all the same. */
    @GameTest(template = "empty", batch = "noirm_rinne_door_end", timeoutTicks = 1200)
    public static void aDoorOpensToAWorldWithNobodyInIt(GameTestHelper helper) {
        TestKit.openHall(helper, -4, -4, 7, 7, 6);
        ServerPlayer player = ringed(helper, RinneData.Eyes.ONE, "senju");
        ServerLevel end = helper.getLevel().getServer().getLevel(Level.END);
        RinneDoor[] door = new RinneDoor[1];
        boolean[] done = {false};
        helper.runAfterDelay(320, () -> {
            for (int x = 1; x <= 5; x++) { // ticks run faster than the clock here: the land is made before
                for (int z = -2; z <= 2; z++) {
                    end.getChunk(x, z);
                }
            }
            door[0] = RinneDoor.open(player, helper.absoluteVec(new Vec3(1.5, 1, 4.5)), 180f, new DoorPlaces.Goal(Level.END, new Vec3(62.5, 62, 0.5), false), 600);
        });
        helper.onEachTick(() -> {
            if (!done[0] && door[0] != null && door[0].clearness(0f) > 0f) {
                done[0] = true;
                helper.assertTrue(door[0].other().level() == end && door[0].other().shows() > 200, "the island is seen: " + door[0].other().shows());
                door[0].shut();
                TestKit.clearAround(helper);
                helper.succeed();
            }
        });
    }

    @GameTest(template = "empty", batch = "noirm_rinne_door_rules", timeoutTicks = 60)
    public static void theEyeKeepsThreePlacesAndRestsAfterADoor(GameTestHelper helper) {
        TestKit.openHall(helper, -4, -4, 7, 12, 6);
        ServerPlayer player = ringed(helper, RinneData.Eyes.ONE, "senju");
        ShinobiData data = data(player);
        RinneData rinne = data.eyes().rinne();
        ServerLevel level = helper.getLevel();
        player.setYRot(0f);
        player.setOnGround(true);
        RinneDoors.ask(player, data, 4); // the second of the kept ones is empty
        DoorPlaces.Place kept = DoorPlaces.of(player, rinne).get(4);
        helper.assertTrue(kept.known() && kept.at().equals(player.blockPosition()) && RinneDoor.of(level, player.getUUID()) == null, "an empty window keeps the place, and opens nothing: " + kept);
        RinneData copy = new RinneData();
        RinneData.load(copy, RinneData.save(rinne));
        helper.assertTrue(DoorPlaces.of(player, copy).get(4).equals(kept), "it is remembered");
        float chakra = data.getChakra();
        RinneDoors.ask(player, data, 4);
        RinneDoor door = RinneDoor.of(level, player.getUUID());
        helper.assertTrue(door != null && data.getChakra() < chakra && rinne.doorRest(level.getGameTime()) > 0, "now it opens, and the eye rests after it");
        helper.assertTrue(door.position().distanceTo(player.position()) > 2.5, "three steps before you: " + door.position().distanceTo(player.position()));
        RinneDoors.ask(player, data, 4);
        helper.assertTrue(RinneDoor.of(level, player.getUUID()) == door, "no second one while it rests");
        RinneDoors.forget(player, data, 4);
        helper.assertFalse(DoorPlaces.of(player, rinne).get(4).known(), "a kept place can be let go");
        door.discard();
        // at a brink the door stands where there is still ground
        for (BlockPos at : BlockPos.betweenClosed(new BlockPos(-4, -5, 3), new BlockPos(7, 0, 12))) {
            helper.setBlock(at, Blocks.AIR);
        }
        player.moveTo(helper.absoluteVec(new Vec3(1.5, 1, 1.2)));
        player.setYRot(0f);
        player.setOnGround(true);
        RinneDoor near = RinneDoors.open(player, kept, 40);
        helper.assertTrue(near != null && local(helper, near).z < 3 && local(helper, near).y > 0.9, "on the last of the ground: " + (near == null ? null : local(helper, near)));
        near.discard();
        for (BlockPos at : BlockPos.betweenClosed(new BlockPos(-4, 0, 3), new BlockPos(7, 0, 12))) {
            helper.setBlock(at, Blocks.STONE);
        }
        TestKit.clearAround(helper);
        helper.succeed();
    }

    private static DoorPlaces.Goal to(GameTestHelper helper, double x, double y, double z) {
        return new DoorPlaces.Goal(helper.getLevel().dimension(), helper.absoluteVec(new Vec3(x, y, z)), true);
    }

    private static Vec3 local(GameTestHelper helper, net.minecraft.world.entity.Entity e) {
        return e.position().subtract(helper.absoluteVec(Vec3.ZERO));
    }

    // ---------------------------------------------------------------- the hungry

    @GameTest(template = "empty", batch = "noirm_rinne_hungry", timeoutTicks = 80)
    public static void theHungryEatJutsuAndGiveItBack(GameTestHelper helper) {
        TestKit.openHall(helper, -5, -5, 7, 11, 6);
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju");
        ShinobiData data = data(player);
        Rinnegan.turn(player, data, RinnePath.PRETA);
        SparringNinja ninja = ninja(helper, 1.5f, 7.5f);
        ninja.setHealth(ninja.getMaxHealth());
        data.setChakra(data.getMaxChakra());
        RinneArts.press(player, data, 0, true);
        helper.assertTrue(RinneHunger.isOpen(player), "the mouth is open");
        float health = player.getHealth(), before = data.getChakra();
        JutsuProjectile fire = new JutsuProjectile(NoirmEntities.JUTSU_PROJECTILE.get(), helper.getLevel());
        fire.configure(Nature.FIRE, 0.6f, 12f, 1f, 5f, 0f, 2);
        fire.setOwner(ninja);
        fire.setPos(ninja.getEyePosition());
        fire.setDeltaMovement(player.getEyePosition().subtract(ninja.getEyePosition()).normalize().scale(0.9));
        helper.getLevel().addFreshEntity(fire);
        float[] theirs = {0f};
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(fire.isRemoved() && player.getHealth() == health, "the fire was eaten: " + player.getHealth() + " of " + health);
            float hoard = RinneHunger.hoard(player);
            helper.assertTrue(hoard > 20f, "and is wound round the arms: " + hoard + " (chakra " + before + " to " + data.getChakra() + ")");
            // a jutsu that is simply there is eaten too, a blade is not (a test player can't be hurt, so the blow is only announced)
            LivingAttackEvent stream = new LivingAttackEvent(player, helper.getLevel().damageSources().indirectMagic(ninja, ninja), 5f);
            RinneHunger.chakraStrikes(stream);
            helper.assertTrue(stream.isCanceled() && RinneHunger.hoard(player) > hoard, "the air itself: " + RinneHunger.hoard(player));
            LivingAttackEvent blade = new LivingAttackEvent(player, helper.getLevel().damageSources().mobAttack(ninja), 5f);
            RinneHunger.chakraStrikes(blade);
            helper.assertFalse(blade.isCanceled(), "iron is not food");
            RinneArts.press(player, data, 0, false);
            helper.assertFalse(RinneHunger.isOpen(player), "the mouth shuts");
            theirs[0] = ninja.getHealth();
            RinneArts.press(player, data, 1, true);
            RinneArts.press(player, data, 1, false);
            helper.assertTrue(RinneHunger.hoard(player) == 0f, "nothing is kept back");
        });
        helper.runAfterDelay(24, () -> {
            helper.assertTrue(ninja.getHealth() < theirs[0], "and it lands on whoever stands there: " + ninja.getHealth() + " of " + theirs[0]);
            ninja.discard();
            heal(helper, 20);
        });
        helper.runAfterDelay(42, helper::succeed); // the wave has run out by then
    }

    /** The owner: "it over fills the chakra bar and you have to spend it fast, but the jutsu casted with it is much stronger". */
    @GameTest(template = "empty", batch = "noirm_rinne_too_full", timeoutTicks = 320)
    public static void pastTheBrimItIsSpentFirstAndBurnsAway(GameTestHelper helper) {
        TestKit.openHall(helper, -5, -5, 7, 7, 6);
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju");
        ShinobiData data = data(player);
        Rinnegan.turn(player, data, RinnePath.PRETA);
        data.setChakra(data.getMaxChakra());
        float brim = data.getMaxChakra() * RinneHunger.BEYOND, plain = Rinnegan.power(player);
        helper.assertTrue(RinneHunger.strength(player) == 1f, "nothing eaten, nothing gained");
        RinneHunger.feed(player, brim * 3, 0xFF8030);
        helper.assertTrue(Math.abs(RinneHunger.hoard(player) - brim) < 0.1f, "twice as much as a body holds, and no more: " + RinneHunger.hoard(player));
        helper.assertTrue(Math.abs(RinneHunger.strength(player) - RinneHunger.STRONGEST) < 0.01f && Rinnegan.power(player) > plain * 2, "and everything comes out stronger");
        helper.assertTrue(data.tryConsumeChakra(brim * 0.5f) && data.getChakra() == data.getMaxChakra(), "it goes first: " + data.getChakra());
        helper.assertTrue(Math.abs(RinneHunger.hoard(player) - brim * 0.5f) < 0.1f, "half of it is left: " + RinneHunger.hoard(player));
        helper.runAfterDelay(RinneHunger.KEEPS + 20, () -> helper.assertTrue(RinneHunger.hoard(player) < brim * 0.5f && RinneHunger.hoard(player) > 0f, "it burns away: " + RinneHunger.hoard(player)));
        helper.runAfterDelay(RinneHunger.BURNS, () -> {
            helper.assertTrue(RinneHunger.hoard(player) == 0f && RinneHunger.strength(player) == 1f, "until nothing is left: " + RinneHunger.hoard(player));
            helper.assertFalse(CombatSystem.isStaggered(player), "and it hurts nobody");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_rinne_drink")
    public static void aHandOnSomebodyDrinksThemDry(GameTestHelper helper) {
        ServerPlayer player = ringed(helper, RinneData.Eyes.BOTH, "senju");
        ShinobiData data = data(player);
        SparringNinja ninja = ninja(helper, 1.5f, 2.5f);
        ninja.setChakra(20f);
        data.setChakra(10f);
        helper.assertTrue(RinneHunger.drink(player, ninja), "there is something to drink");
        helper.assertTrue(ninja.chakra() < 20f && data.getChakra() > 10f, "it comes over: " + ninja.chakra() + ", " + data.getChakra());
        for (int i = 0; i < 40 && RinneHunger.drink(player, ninja); i++) {
            helper.assertTrue(i < 39, "it ends");
        }
        helper.assertTrue(ninja.chakra() < 0.2f && CombatSystem.isStaggered(ninja), "and then their legs go: " + ninja.chakra());
        ninja.discard();
        helper.succeed();
    }

    // ---------------------------------------------------------------- helpers

    static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    /** An Uchiha with a Mangekyō, and a second blood ("" for none), in the middle of the floor. */
    static ServerPlayer uchiha(GameTestHelper helper, String second) {
        TestKit.settle(helper, -6, -6, 8, 8);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        var uchiha = ClanData.canon("uchiha").orElseThrow();
        if (second.isEmpty()) {
            ClanSystem.assign(player, data, uchiha);
        } else {
            var other = ClanData.canon(second).orElseThrow();
            ClanSystem.assign(player, data, uchiha, Bloodlines.mix(uchiha, other, true, RandomSource.create(3)), other);
        }
        while (data.eyes().sharinganStage() < 3) {
            Sharingan.advance(player, data, "x");
        }
        Mangekyo.awaken(player, data, Mangekyo.Route.COMMAND);
        data.eyes().growth().setKnowsKey(true);
        data.eyes().setActive(true);
        data.setChakra(data.getMaxChakra());
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static ServerPlayer ringed(GameTestHelper helper, RinneData.Eyes eyes, String second) {
        ServerPlayer player = uchiha(helper, second);
        Rinnegan.give(player, data(player), eyes);
        return player;
    }

    private static void hurtAlmostToDeath(ServerPlayer player) {
        Rinnegan.brink(new LivingDamageEvent(player, player.damageSources().generic(), player.getHealth() - player.getMaxHealth() * 0.1f));
    }

    private static SparringNinja ninja(GameTestHelper helper, float x, float z) {
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.joinClan(TestClans.PLAIN);
        return TestKit.steady(ninja);
    }

    private static void heal(GameTestHelper helper, double far) {
        Destruction.healNear(helper.getLevel(), helper.absoluteVec(new Vec3(1.5, 1, 1.5)), far);
    }
}
