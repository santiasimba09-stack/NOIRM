package com.noirm.gametest;

import static com.noirm.gametest.TestKit.face;
import static com.noirm.gametest.TestKit.floor;

import com.mojang.authlib.GameProfile;
import com.noirm.Noirm;
import com.noirm.clan.ClanSystem;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.EyeSide;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.MangekyoAbilities;
import com.noirm.dojutsu.MangekyoAbility;
import com.noirm.dojutsu.MangekyoTransplant;
import com.noirm.dojutsu.Sharingan;
import com.noirm.dojutsu.kamui.Kamui;
import com.noirm.dojutsu.kamui.KamuiData;
import com.noirm.dojutsu.kamui.KamuiRegistry;
import com.noirm.dojutsu.kamui.KamuiSpace;
import com.noirm.dojutsu.kamui.KamuiVortex;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuBehaviors;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuData;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.weapon.NinjaWeapons;
import com.noirm.weapon.ThrownWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Eye wave 1 (docs/WAVE_EYES.md): each eye's own strain and blindness, old saves, the cover over an implanted eye,
 * and the Kamui split between the eyes: the left eye's charged vortex (whole or a tear), the store and its barrage,
 * the right eye's phase and its gap, same-origin users, the way out of the dimension and its void catch.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KamuiGameTests {
    private KamuiGameTests() {}

    private static final ResourceLocation LEFT_EYE = MangekyoAbility.KAMUI.jutsu();

    // ------------------------------------------------------------ two eyes

    @GameTest(template = "empty", batch = "noirm_eyes_two")
    public static void eachEyeStrainsAndBlindsOnItsOwn(GameTestHelper helper) {
        Player player = mangekyoUser(helper, MangekyoAbility.AMATERASU, MangekyoAbility.KAMUI);
        EyeData eyes = data(player).eyes();
        Mangekyo.addStrain(player, 30f, EyeSide.LEFT);
        helper.assertTrue(eyes.strain(EyeSide.LEFT) >= 29f && eyes.strain(EyeSide.RIGHT) == 0f,
                "a left-eye technique wears only the left eye: " + eyes.strain(EyeSide.LEFT) + " / " + eyes.strain(EyeSide.RIGHT));
        helper.assertTrue(eyes.strain() == eyes.strain(EyeSide.LEFT), "the strain shown is the worse eye");
        eyes.setStrain(EyeSide.RIGHT, Mangekyo.MAX_STRAIN);
        helper.assertTrue(eyes.isBlind(EyeSide.RIGHT) && !eyes.isBlind(EyeSide.LEFT) && !eyes.isBlind(), "one eye dark, still not blind");
        helper.assertTrue(eyes.workingEyes() == 1, "one working eye");
        eyes.setActive(true);
        helper.assertFalse(Mangekyo.canUse(player, null), "no Susanoo with one eye");
        helper.assertTrue(Mangekyo.canUse(player, MangekyoAbility.AMATERASU), "the seeing eye's ability still works");
        helper.assertTrue(Sharingan.eyeShare(player) == 0.5f, "half the sight");
        eyes.setStrain(EyeSide.LEFT, Mangekyo.MAX_STRAIN);
        helper.assertTrue(eyes.isBlind() && eyes.workingEyes() == 0, "both dark: blind");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_eyes_two")
    public static void anOldSaveGivesBothEyesItsStrain(GameTestHelper helper) {
        CompoundTag old = new CompoundTag();
        old.putInt("SharinganStage", 3);
        old.putBoolean("Mangekyo", true);
        old.putString("Left", MangekyoAbility.AMATERASU.key());
        old.putString("Right", MangekyoAbility.TSUKUYOMI.key());
        old.putFloat("Strain", 42f);
        EyeData eyes = new EyeData();
        eyes.load(old);
        helper.assertTrue(eyes.strain(EyeSide.LEFT) == 42f && eyes.strain(EyeSide.RIGHT) == 42f, "both eyes start from the old strain");
        eyes.setStrain(EyeSide.LEFT, 60f);
        EyeData again = new EyeData();
        again.load(eyes.save());
        helper.assertTrue(again.strain(EyeSide.LEFT) == 60f && again.strain(EyeSide.RIGHT) == 42f, "each eye is saved on its own");
        CompoundTag oneKamui = old.copy();
        oneKamui.putString("Left", MangekyoAbility.KAMUI.key());
        EyeData repaired = new EyeData();
        repaired.load(oneKamui);
        helper.assertTrue(repaired.left() == MangekyoAbility.KAMUI && repaired.right() == MangekyoAbility.KAMUI,
                "an old save's one-eyed Kamui becomes both eyes' Kamui");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_eyes_two")
    public static void aCoverClosesAnImplantedEye(GameTestHelper helper) {
        FakePlayer player = fakeUser(helper, "noirm_eyes_cover", MangekyoAbility.KAMUI, null);
        EyeData eyes = data(player).eyes();
        eyes.setTransplanted(true);
        eyes.setImplantSide(EyeSide.LEFT);
        helper.assertTrue(eyes.hasEye(EyeSide.LEFT) && !eyes.hasEye(EyeSide.RIGHT), "an implant sits in one eye");
        Sharingan.cover(player, data(player), true);
        helper.assertTrue(eyes.isCovered() && !eyes.isActive(), "covered: closed");
        helper.assertFalse(Mangekyo.canUseJutsu(player, LEFT_EYE), "no Kamui through a cover");
        Sharingan.cover(player, data(player), false);
        helper.assertTrue(!eyes.isCovered() && eyes.isActive(), "lifted: open again");
        helper.assertTrue(Mangekyo.canUseJutsu(player, LEFT_EYE), "the left eye's Kamui works");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_eyes_two")
    public static void kamuiJutsuNeedTheirOwnEye(GameTestHelper helper) {
        Player player = mangekyoUser(helper, MangekyoAbility.AMATERASU, MangekyoAbility.KAMUI);
        ResourceLocation phase = Noirm.id("mangekyo/kamui_phase");
        helper.assertTrue(Mangekyo.canUseJutsu(player, phase), "the right eye's Kamui phases");
        helper.assertFalse(Mangekyo.canUseJutsu(player, LEFT_EYE), "the left eye carries Amaterasu, not the vortex");
        helper.assertTrue(data(player).jutsu().knows(phase) && !data(player).jutsu().knows(LEFT_EYE), "only the right eye's jutsu are learned");
        data(player).eyes().setStrain(EyeSide.RIGHT, Mangekyo.MAX_STRAIN);
        helper.assertFalse(Mangekyo.canUseJutsu(player, phase), "a blind right eye: no phase");
        helper.assertTrue(Mangekyo.canUseJutsu(player, MangekyoAbility.AMATERASU.jutsu()), "the left eye still burns");
        helper.succeed();
    }

    // ------------------------------------------------------------ the left eye

    @GameTest(template = "empty", batch = "noirm_kamui_whole", timeoutTicks = 200)
    public static void theLeftEyeTakesANinjaWholeAndLetsItOut(GameTestHelper helper) {
        FakePlayer player = fakeUser(helper, "noirm_kamui_whole", MangekyoAbility.KAMUI, MangekyoAbility.KAMUI);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 4.5f);
        UUID id = ninja.getUUID();
        face(player, ninja);
        helper.assertTrue(Kamui.chargeNeeded(player, ninja) <= 1f, "a person can be taken whole");
        cast(player, LEFT_EYE, 1f);
        ServerLevel kamui = KamuiSpace.level(helper.getLevel().getServer());
        Entity held = kamui.getEntity(id);
        helper.assertTrue(helper.getLevel().getEntity(id) == null && held != null, "gone from here, standing in the Kamui");
        helper.assertTrue(held.getY() >= KamuiSpace.ARRIVAL_Y, "on the arrival slab: " + held.getY());
        KamuiData data = KamuiData.get(helper.getLevel().getServer());
        UUID origin = KamuiSpace.origin(player);
        helper.assertTrue(data.captivesOf(origin).size() == 1, "held");
        helper.assertTrue(data(player).eyes().strain(EyeSide.LEFT) > 0 && data(player).eyes().strain(EyeSide.RIGHT) == 0, "the left eye did the work");

        cast(player, MangekyoAbility.KAMUI_RELEASE, 1f);
        Entity out = helper.getLevel().getEntity(id);
        helper.assertTrue(out != null && kamui.getEntity(id) == null, "let out in front of you");
        helper.assertTrue(data.captivesOf(origin).isEmpty(), "no longer held");
        out.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_kamui_tear")
    public static void aShortChargeTearsAPieceInstead(GameTestHelper helper) {
        FakePlayer player = fakeUser(helper, "noirm_kamui_tear", MangekyoAbility.KAMUI, MangekyoAbility.KAMUI);
        SparringNinja ninja = TestKit.steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 4.5f));
        float health = ninja.getHealth();
        face(player, ninja);
        cast(player, LEFT_EYE, 0.1f);
        helper.assertTrue(helper.getLevel().getEntity(ninja.getUUID()) != null, "too small a vortex: they stay");
        helper.assertTrue(ninja.getHealth() < health, "but a piece is torn away (" + ninja.getHealth() + " of " + health + ")");
        ninja.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_kamui_store")
    public static void swallowedKunaiAreKeptAndFiredBack(GameTestHelper helper) {
        FakePlayer player = fakeUser(helper, "noirm_kamui_store", MangekyoAbility.KAMUI, MangekyoAbility.KAMUI);
        SparringNinja thrower = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 4.5f);
        ThrownWeapon kunai = ThrownWeapon.thrownBy(thrower, new ItemStack(NinjaWeapons.KUNAI.get()));
        kunai.setPos(player.getX(), player.getEyeY(), player.getZ() + 2);
        helper.getLevel().addFreshEntity(kunai);
        Kamui.swallow(player, kunai);
        helper.assertTrue(kunai.isRemoved(), "the kunai is gone");
        var box = KamuiData.get(helper.getLevel().getServer()).storage(KamuiSpace.origin(player));
        helper.assertTrue(box.countItem(NinjaWeapons.KUNAI.get()) == 1, "and kept in the Kamui");

        face(player, thrower);
        cast(player, MangekyoAbility.KAMUI_RELEASE, 1f);
        helper.assertTrue(box.countItem(NinjaWeapons.KUNAI.get()) == 0, "fired back out");
        AABB around = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(12);
        var shots = helper.getLevel().getEntitiesOfClass(ThrownWeapon.class, around);
        helper.assertTrue(shots.size() == 1, "one kunai flies out: " + shots.size());
        shots.forEach(Entity::discard);
        thrower.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_kamui_same")
    public static void kamuiUsersOfOneOriginCantWarpEachOther(GameTestHelper helper) {
        FakePlayer obito = fakeUser(helper, "noirm_kamui_obito", MangekyoAbility.KAMUI, MangekyoAbility.KAMUI);
        FakePlayer kakashi = fakeUser(helper, "noirm_kamui_kakashi", MangekyoAbility.KAMUI, null);
        UUID shared = UUID.randomUUID();
        data(obito).eyes().setKamuiOrigin(shared);
        data(kakashi).eyes().setKamuiOrigin(shared);
        helper.assertTrue(KamuiSpace.sameKamui(obito, kakashi), "the same dimension");
        FakePlayer other = fakeUser(helper, "noirm_kamui_other", MangekyoAbility.KAMUI, MangekyoAbility.KAMUI);
        helper.assertFalse(KamuiSpace.sameKamui(obito, other), "another Kamui is another space");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_kamui_same")
    public static void aTransplantedKamuiEyeOpensItsFirstOwnersSpace(GameTestHelper helper) {
        FakePlayer obito = fakeUser(helper, "noirm_kamui_first", MangekyoAbility.KAMUI, MangekyoAbility.KAMUI);
        data(obito).eyes().setKamuiOrigin(obito.getUUID());
        MangekyoTransplant.EyeInfo eye = MangekyoTransplant.EyeInfo.of(
                MangekyoTransplant.fromEyes(data(obito).eyes(), "Obito").toStack());
        helper.assertTrue(eye != null && obito.getUUID().equals(eye.origin()), "the eye item keeps its first owner: " + eye);
        FakePlayer kakashi = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "noirm_kamui_second"));
        helper.assertTrue(MangekyoTransplant.transplant(kakashi, data(kakashi), eye) == MangekyoTransplant.Outcome.IMPLANTED,
                "implanted");
        helper.assertTrue(KamuiSpace.sameKamui(obito, kakashi), "the new owner reaches the same space");
        MangekyoTransplant.EyeInfo old = new MangekyoTransplant.EyeInfo(3, true, 0, MangekyoAbility.KAMUI, null, 0, 0f, "Obito");
        helper.assertTrue(MangekyoTransplant.donorOrigin("Obito").equals(old.kamuiOrigin()), "an older item falls back to the name");
        helper.succeed();
    }

    // ------------------------------------------------------------ the right eye

    @GameTest(template = "empty", batch = "noirm_kamui_phase")
    public static void theRightEyePhasesAndNeedsAMomentToPhaseAgain(GameTestHelper helper) {
        FakePlayer player = fakeUser(helper, "noirm_kamui_phase", MangekyoAbility.AMATERASU, MangekyoAbility.KAMUI);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 2.5f);
        ResourceLocation phase = Noirm.id("mangekyo/kamui_phase");
        cast(player, phase, 1f);
        helper.assertTrue(Kamui.isKamuiPhased(player) && Kamui.phaseTicksLeft(player) > 0, "intangible");
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(KamuiVortex.class, player.getBoundingBox().inflate(3))
                .stream().anyMatch(v -> v.isVeil() && v.targetId() == player.getId()), "a veil shows the others you're intangible");
        helper.assertTrue(JutsuCaster.cost(player, phase, JutsuData.get(phase)) == 0f, "turning solid again costs nothing");
        helper.assertTrue(data(player).eyes().strain(EyeSide.RIGHT) > 0 && data(player).eyes().strain(EyeSide.LEFT) == 0, "the right eye strains");
        AttackEntityEvent swing = new AttackEntityEvent(player, ninja);
        MinecraftForge.EVENT_BUS.post(swing);
        helper.assertTrue(swing.isCanceled(), "you can't strike while intangible");
        helper.assertTrue(JutsuCaster.checkRequirements(player, LEFT_EYE, JutsuData.get(LEFT_EYE)) == JutsuCaster.Result.PHASED,
                "no other jutsu while intangible");
        helper.assertTrue(JutsuCaster.checkRequirements(player, phase, JutsuData.get(phase)) != JutsuCaster.Result.PHASED,
                "but the phase itself still answers (to turn solid)");
        PlayerInteractEvent.RightClickItem use = new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND);
        MinecraftForge.EVENT_BUS.post(use);
        helper.assertTrue(use.isCanceled(), "nor using what you hold (a bow, a kunai, food)");
        net.minecraft.world.entity.item.ItemEntity lying = new net.minecraft.world.entity.item.ItemEntity(helper.getLevel(),
                player.getX(), player.getY(), player.getZ(), new ItemStack(net.minecraft.world.item.Items.STICK));
        net.minecraftforge.event.entity.player.EntityItemPickupEvent pickup =
                new net.minecraftforge.event.entity.player.EntityItemPickupEvent(player, lying);
        MinecraftForge.EVENT_BUS.post(pickup);
        helper.assertTrue(pickup.isCanceled(), "nor picking things up: they fall through your hands");
        cast(player, phase, 1f);
        helper.assertFalse(Kamui.isKamuiPhased(player), "solid again");
        cast(player, phase, 1f);
        helper.assertFalse(Kamui.isKamuiPhased(player), "not straight away: the gap");
        helper.runAfterDelay(Kamui.SOLID_GAP + 2, () -> {
            cast(player, phase, 1f);
            helper.assertTrue(Kamui.isKamuiPhased(player), "after the gap it works again");
            Kamui.reset(player);
            ninja.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_kamui_walls")
    public static void thePhasedWalkThroughWallsButNotIntoRock(GameTestHelper helper) {
        floor(helper);
        for (int x = 0; x < 3; x++) {
            for (int y = 1; y <= 2; y++) {
                helper.setBlock(new BlockPos(x, y, 1), Blocks.STONE);
            }
        }
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "noirm_kamui_walls"));
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 1, 0.35));
        player.moveTo(start.x, start.y, start.z, 0f, 0f); // facing +z, into the wall
        Vec3 through = Kamui.wallExit(player);
        Vec3 rel = through == null ? null : through.subtract(helper.absoluteVec(Vec3.ZERO));
        helper.assertTrue(rel != null && rel.z > 2 && rel.z < 3, "out on the far side of the wall: " + rel);
        helper.setBlock(new BlockPos(1, 2, 2), Blocks.STONE);
        Vec3 blocked = Kamui.wallExit(player);
        Vec3 relBlocked = blocked == null ? null : blocked.subtract(helper.absoluteVec(Vec3.ZERO));
        helper.assertTrue(relBlocked == null || relBlocked.z > 3, "never into a space you don't fit (head height): " + relBlocked);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_kamui_save")
    public static void theKamuiIsSavedAndReadBack(GameTestHelper helper) {
        KamuiData data = new KamuiData();
        UUID origin = UUID.randomUUID();
        UUID held = UUID.randomUUID();
        UUID walker = UUID.randomUUID();
        int slot = data.slot(origin);
        data.store(origin, new ItemStack(NinjaWeapons.KUNAI.get(), 5));
        data.capture(new KamuiData.Captive(held, origin, helper.getLevel().dimension(), new Vec3(1, 2, 3), 77L, false, "Ninja"));
        data.enter(walker, new KamuiData.Entry(helper.getLevel().dimension(), new Vec3(4, 5, 6), KamuiSpace.arrival(slot)));
        KamuiData back = KamuiData.load(data.save(new CompoundTag()));
        helper.assertTrue(back.slot(origin) == slot, "the same region");
        helper.assertTrue(back.storage(origin).countItem(NinjaWeapons.KUNAI.get()) == 5, "the store's kunai");
        KamuiData.Captive c = back.captive(held);
        helper.assertTrue(c != null && c.origin().equals(origin) && c.takenAt() == 77L && c.from().equals(new Vec3(1, 2, 3)),
                "who's held, by whom, from where and since when");
        KamuiData.Entry e = back.entry(walker);
        helper.assertTrue(e != null && e.at().equals(new Vec3(4, 5, 6)), "where a walker went in");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_kamui_death", timeoutTicks = 100)
    public static void dyingInsideClearsTheRecord(GameTestHelper helper) {
        FakePlayer player = fakeUser(helper, "noirm_kamui_death", MangekyoAbility.KAMUI, MangekyoAbility.KAMUI);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 2.5f);
        UUID id = ninja.getUUID();
        Entity held = KamuiSpace.capture(player, ninja);
        helper.assertTrue(held instanceof LivingEntity, "taken in");
        KamuiData data = KamuiData.get(helper.getLevel().getServer());
        helper.assertTrue(data.captive(id) != null, "held");
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent((LivingEntity) held, helper.getLevel().damageSources().generic()));
        helper.assertTrue(data.captive(id) == null, "dead inside: no longer held, nothing to let out");
        held.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_kamui_exit")
    public static void walkingInsideMovesWhereYouComeOut(GameTestHelper helper) {
        Vec3 in = new Vec3(100, 70, -40);
        Vec3 arrival = KamuiSpace.arrival(3);
        KamuiData.Entry entry = new KamuiData.Entry(helper.getLevel().dimension(), in, arrival);
        Vec3 same = KamuiSpace.exitPoint(entry, arrival);
        helper.assertTrue(same.distanceTo(in) < 1e-6, "out where you went in");
        Vec3 walked = KamuiSpace.exitPoint(entry, arrival.add(5, 3, -2));
        helper.assertTrue(walked.distanceTo(in.add(5 * KamuiSpace.EXIT_SCALE, 0, -2 * KamuiSpace.EXIT_SCALE)) < 1e-6,
                "each block walked inside is " + KamuiSpace.EXIT_SCALE + " outside: " + walked);
        Vec3 far = KamuiSpace.exitPoint(entry, arrival.add(500, 0, 0));
        helper.assertTrue(Math.abs(far.distanceTo(in) - KamuiSpace.MAX_EXIT_DISTANCE) < 1e-6, "never further than the cap");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_kamui_path", timeoutTicks = 200)
    public static void steppingStonesLeadOutFromTheSlab(GameTestHelper helper) {
        ServerLevel kamui = KamuiSpace.level(helper.getLevel().getServer());
        int slot = KamuiData.get(helper.getLevel().getServer()).slot(UUID.randomUUID());
        KamuiSpace.ensureBuilt(kamui, slot);
        java.util.List<BlockPos> pads = KamuiSpace.pathPads(slot);
        helper.assertTrue(pads.size() >= 8 * 6, "eight lines of stepping stones: " + pads.size());
        BlockPos centre = BlockPos.containing(KamuiSpace.arrival(slot));
        double farthest = 0;
        for (BlockPos pad : pads) {
            helper.assertTrue(kamui.getBlockState(pad).is(KamuiRegistry.KAMUI_STONE.get()), "a stone pad at " + pad);
            helper.assertTrue(kamui.getBlockState(pad.above()).isAir() && kamui.getBlockState(pad.above(2)).isAir(),
                    "room to stand on " + pad);
            farthest = Math.max(farthest, Math.sqrt(pad.distSqr(centre.atY(pad.getY()))));
        }
        double needed = KamuiSpace.MAX_EXIT_DISTANCE / KamuiSpace.EXIT_SCALE;
        helper.assertTrue(farthest >= needed, "the path reaches the farthest way out: " + farthest + " < " + needed);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_kamui_void", timeoutTicks = 200)
    public static void fallingOffThePrismsBringsYouBackToTheSlab(GameTestHelper helper) {
        FakePlayer player = fakeUser(helper, "noirm_kamui_void", MangekyoAbility.KAMUI, MangekyoAbility.KAMUI);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 2.5f);
        UUID id = ninja.getUUID();
        Entity held = KamuiSpace.capture(player, ninja);
        helper.assertTrue(held != null, "taken in");
        held.teleportTo(held.getX() + 3, KamuiSpace.VOID_CATCH_Y - 4, held.getZ());
        ServerLevel kamui = KamuiSpace.level(helper.getLevel().getServer());
        // The held slab's chunks load over a few ticks (forced, not by a player), so wait for the catch.
        helper.succeedWhen(() -> {
            Entity now = kamui.getEntity(id);
            if (now == null) {
                now = held; // not yet visible in the level's lookup: watch the moved entity itself
            }
            helper.assertTrue(!now.isRemoved(), "still held, not lost to the void: " + now.getRemovalReason());
            helper.assertTrue(now.getY() > KamuiSpace.ARRIVAL_Y - 2, "caught and back on the slab: " + now.getY());
            KamuiSpace.forget(kamui.getServer(), id);
            now.discard();
        });
    }

    @GameTest(template = "empty", batch = "noirm_kamui_safe")
    public static void leavingTheKamuiLandsOnGroundNotInTheAirOrInLava(GameTestHelper helper) {
        floor(helper);
        ServerLevel level = helper.getLevel();
        // Over a drop: out in the air above the floor, you land on the floor, not mid-air.
        Vec3 high = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        Vec3 landed = KamuiSpace.safeSpot(level, high);
        helper.assertTrue(landed != null && Math.abs(landed.y - helper.absoluteVec(new Vec3(0, 1, 0)).y) < 0.01,
                "down to the floor: " + landed);
        // Over lava: never on top of it or in it.
        helper.setBlock(new BlockPos(1, 0, 1), Blocks.LAVA);
        Vec3 overLava = KamuiSpace.safeSpot(level, helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        if (overLava != null) {
            BlockPos feet = BlockPos.containing(overLava);
            helper.assertTrue(level.getFluidState(feet.below()).isEmpty() && level.getFluidState(feet).isEmpty(),
                    "not on or in lava: " + overLava);
        }
        // And a berry bush is no place to stand either (it scratches).
        helper.setBlock(new BlockPos(1, 0, 1), Blocks.GRASS_BLOCK);
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.SWEET_BERRY_BUSH);
        Vec3 inBush = KamuiSpace.safeSpot(level, helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        helper.assertTrue(inBush == null || Math.abs(inBush.y - helper.absoluteVec(new Vec3(0, 1, 0)).y) > 0.01,
                "not in a berry bush: " + inBush);
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.AIR);
        helper.succeed();
    }

    // ------------------------------------------------------------ helpers

    private static void cast(Player player, ResourceLocation id, float charge) {
        JutsuBehaviors.get(JutsuData.get(id).behavior()).cast(new JutsuContext(player, id, JutsuData.get(id), 1f, charge));
    }

    /** A Kamui user that is a real server player (the warp and the store need one). */
    private static FakePlayer fakeUser(GameTestHelper helper, String name, MangekyoAbility left, MangekyoAbility right) {
        floor(helper);
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0f, 0f);
        player.setOnGround(true);
        setUp(player, left, right);
        return player;
    }

    private static Player mangekyoUser(GameTestHelper helper, MangekyoAbility left, MangekyoAbility right) {
        floor(helper);
        Player player = helper.makeMockPlayer();
        Vec3 at = helper.absoluteVec(new Vec3(0.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        setUp(player, left, right);
        return player;
    }

    private static void setUp(Player player, MangekyoAbility left, MangekyoAbility right) {
        ShinobiData data = data(player);
        ClanSystem.assign(player, data, TestClans.SHARINGAN);
        for (int i = 0; i < 3; i++) {
            Sharingan.advance(player, data, "x");
        }
        Mangekyo.awaken(player, data, Mangekyo.Route.COMMAND);
        data.eyes().setAbilities(left, right);
        data.eyes().setStrain(0f);
        Mangekyo.syncJutsu(data);
        data.eyes().setActive(true);
        MangekyoAbilities.reset(player);
    }

    private static ShinobiData data(Player player) {
        return ShinobiCapability.get(player).orElseThrow();
    }
}
