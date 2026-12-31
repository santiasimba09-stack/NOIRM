package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.combat.CombatData;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.registry.NoirmEntities;
import com.noirm.weapon.Disarm;
import com.noirm.weapon.FamousMoves;
import com.noirm.weapon.MistBladeItem;
import com.noirm.weapon.MistBlades;
import com.noirm.weapon.NinjaBlades;
import com.noirm.weapon.NinjaWeapons;
import com.noirm.weapon.NinjaWire;
import com.noirm.weapon.Smithing;
import com.noirm.weapon.SmokeCloud;
import com.noirm.weapon.ThrownWeapon;
import com.noirm.weapon.TripWire;
import com.noirm.weapon.WardrobeArms;
import com.noirm.weapon.WeaponCare;
import com.noirm.weapon.WeaponPackets;
import com.noirm.weapon.WeaponScrollItem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The weapons and tools of the wardrobe wave (docs/WEAPONS.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WardrobeArmsGameTests {
    private WardrobeArmsGameTests() {}

    private static SparringNinja ninja(GameTestHelper helper, float x, float z) {
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(CombatData.DEFAULT_STYLE);
        ninja.joinClan(TestClans.PLAIN);
        return ninja;
    }

    private static void sweep(GameTestHelper helper) {
        AABB all = new AABB(helper.absolutePos(new BlockPos(1, 1, 1))).inflate(16);
        helper.getLevel().getEntitiesOfClass(ThrownWeapon.class, all).forEach(ThrownWeapon::discard);
        helper.getLevel().getEntitiesOfClass(TripWire.class, all).forEach(TripWire::discard);
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, all).forEach(ItemEntity::discard);
        clearAround(helper);
    }

    /** Steel bites: a katana beats a ninja of your level in four to six clean blows, whatever the level; a kunai needs more, a great blade fewer. */
    @GameTest(template = "empty", batch = "noirm_arms_edge")
    public static void fourToSixCleanCuts(GameTestHelper helper) {
        floor(helper);
        for (float stat : new float[] {20, 60, 120}) {
            SparringNinja attacker = ninja(helper, 1.5f, 0.5f);
            SparringNinja target = ninja(helper, 1.5f, 2.5f);
            attacker.setCombatStats(stat, stat);
            target.setCombatStats(stat, stat);
            target.setInvulnerable(false);
            float kunai = share(attacker, target, NinjaWeapons.KUNAI.get());
            float katana = share(attacker, target, NinjaBlades.KATANA.get());
            float great = share(attacker, target, NinjaBlades.NODACHI.get());
            int blows = (int) Math.ceil(1f / katana);
            helper.assertTrue(blows >= 4 && blows <= 6, "at " + stat + ": " + blows + " cuts of " + katana);
            helper.assertTrue(kunai < katana && katana < great && great < 0.5f, "small and great blades: " + kunai + ", " + katana + ", " + great);
            attacker.discard();
            target.discard();
        }
        clearAround(helper);
    }

    /** The share of {@code target}'s health that a clean opening blow with {@code item} takes. */
    private static float share(SparringNinja attacker, SparringNinja target, net.minecraft.world.item.Item item) {
        var hand = net.minecraft.world.entity.EquipmentSlot.MAINHAND;
        attacker.getAttributes().removeAttributeModifiers(attacker.getMainHandItem().getAttributeModifiers(hand));
        attacker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
        attacker.getAttributes().addTransientAttributeModifiers(attacker.getMainHandItem().getAttributeModifiers(hand));
        var move = CombatData.move(CombatData.style(com.noirm.combat.CombatSystem.styleFor(attacker)).opener(com.noirm.combat.AttackInput.LIGHT));
        target.setHealth(target.getMaxHealth());
        target.invulnerableTime = 0;
        target.hurt(attacker.damageSources().mobAttack(attacker), com.noirm.weapon.WeaponFeel.edge(attacker, target, move.hit().damage()));
        return 1f - target.getHealth() / target.getMaxHealth();
    }

    /** The smith's work: a mark and a name, then better steel step by step, and nothing without a hammer and an anvil. */
    @GameTest(template = "empty", batch = "noirm_arms_forge")
    public static void theForgeMakesItBetter(GameTestHelper helper) {
        floor(helper);
        ServerPlayer smith = ProgressGameTests.player(helper);
        smith.setPos(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        ItemStack katana = new ItemStack(NinjaBlades.KATANA.get());
        smith.getInventory().setItem(0, katana);
        smith.getInventory().setItem(1, new ItemStack(WardrobeArms.SMITH_HAMMER.get()));
        smith.getInventory().setItem(2, new ItemStack(Items.IRON_INGOT, 64));
        Smithing.forge(smith, 0, 1, 1, 1);
        helper.assertTrue(Smithing.quality(smith.getInventory().getItem(0)) == -1, "no anvil, no work");
        helper.setBlock(new BlockPos(2, 1, 2), Blocks.ANVIL);
        Smithing.forge(smith, 0, 1f, 0.95f, 1f);
        katana = smith.getInventory().getItem(0);
        helper.assertTrue(Smithing.quality(katana) == 3 && Smithing.step(katana) == 0, "a masterwork: " + Smithing.quality(katana));
        helper.assertTrue(smith.getInventory().getItem(2).getCount() == 62, "for two iron");
        Smithing.forge(smith, 0, 0.8f, 0.8f, 0.8f);
        Smithing.forge(smith, 0, 0.8f, 0.8f, 0.8f);
        helper.assertTrue(Smithing.step(katana) == 2 && Smithing.quality(katana) == 3, "two steps better, still a masterwork");
        Smithing.forge(smith, 0, 1, 1, 1);
        helper.assertTrue(Smithing.step(katana) == 2, "the third step asks for chakra metal");
        smith.getInventory().setItem(3, new ItemStack(WardrobeArms.CHAKRA_METAL_INGOT.get(), 9));
        Smithing.forge(smith, 0, 0, 0, 0);
        helper.assertTrue(Smithing.step(katana) == 2 && smith.getInventory().getItem(3).getCount() == 8, "spoilt: the metal is gone, the sword is not");
        Smithing.forge(smith, 0, 1, 1, 1);
        helper.assertTrue(Smithing.step(katana) == 3 && Smithing.damage(katana) > 1.3f, "and then it is made: " + Smithing.damage(katana));
        Smithing.dress(smith, 0, new int[] {0xFF0000, -1, 0x00FF00}, "Dawn");
        helper.assertTrue(Smithing.colour(katana, 1) == 0xFF0000 && Smithing.colour(katana, 2) == -1 && Smithing.engraving(katana).equals("Dawn"), "dressed and engraved");
        helper.setBlock(new BlockPos(2, 1, 2), Blocks.AIR);
        smith.discard();
        helper.succeed();
    }

    /** A coating lasts its dozen hits, a fresh edge and poured chakra cut deeper, and poured chakra runs out. */
    @GameTest(template = "empty", batch = "noirm_arms_care")
    public static void coatingsEdgesAndPouredChakra(GameTestHelper helper) {
        floor(helper);
        SparringNinja attacker = steady(ninja(helper, 1.5f, 0.5f)), target = steady(ninja(helper, 1.5f, 2.5f));
        target.setInvulnerable(false);
        ItemStack sword = new ItemStack(NinjaWeapons.NINJATO.get());
        attacker.setItemInHand(InteractionHand.MAIN_HAND, sword);
        WeaponCare.coat(sword, WeaponCare.Coat.NUMBING);
        target.hurt(attacker.damageSources().mobAttack(attacker), 2f);
        helper.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "numbed");
        for (int i = 0; i < 12; i++) {
            target.invulnerableTime = 0;
            target.setHealth(target.getMaxHealth());
            target.hurt(attacker.damageSources().mobAttack(attacker), 1f);
        }
        helper.assertTrue(WeaponCare.coat(sword) == null, "wiped off after a dozen");
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setPos(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        ItemStack blade = new ItemStack(NinjaBlades.KATANA.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, blade);
        for (int i = 0; i < 60; i++) {
            ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getMaxChakra()));
            WeaponCare.pouring(player, true);
        }
        float half = WeaponCare.poured(blade);
        helper.assertTrue(half > 0.4f && half < 0.6f, "three seconds fill half of it: " + half);
        ShinobiCapability.get(player).ifPresent(d -> d.setChakra(0));
        WeaponCare.pouring(player, true);
        helper.assertTrue(WeaponCare.poured(blade) == half, "no chakra, nothing to pour");
        player.discard();
        sweep(helper);
    }

    /** Smoke hides, a flash blinds, and both are gone soon. */
    @GameTest(template = "empty", batch = "noirm_arms_smoke", timeoutTicks = 80)
    public static void aSmokeBombBurstsIntoACloud(GameTestHelper helper) {
        floor(helper);
        SparringNinja thrower = steady(ninja(helper, 1.5f, 0.5f));
        ThrownWeapon bomb = ThrownWeapon.thrownBy(thrower, new ItemStack(WardrobeArms.SMOKE_BOMB.get()));
        bomb.setPos(helper.absoluteVec(new Vec3(1.5, 2.2, 2.0)));
        bomb.shoot(0, -1, 0, 0.8f, 0);
        helper.getLevel().addFreshEntity(bomb);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1.5, 2.0));
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(bomb.isRemoved(), "it burst");
            helper.assertTrue(SmokeCloud.thick(helper.getLevel(), at), "and the smoke stands there");
            SmokeCloud.clear(helper.getLevel());
            sweep(helper);
        });
    }

    /** A wire across the path: whoever runs into it goes down, its maker doesn't. */
    @GameTest(template = "empty", batch = "noirm_arms_wire", timeoutTicks = 60)
    public static void aTripWireTripsRunners(GameTestHelper helper) {
        floor(helper);
        SparringNinja maker = steady(ninja(helper, 0.5f, 0.5f));
        SparringNinja runner = steady(ninja(helper, 1.5f, 0.6f));
        runner.setInvulnerable(false);
        TripWire wire = TripWire.place(helper.getLevel(), maker, helper.absoluteVec(new Vec3(0.2, 1.3, 1.6)), helper.absoluteVec(new Vec3(2.8, 1.3, 1.6)), TripWire.Kind.SPIKES);
        helper.assertTrue(wire.span().distanceTo(new Vec3(2.6, 0, 0)) < 0.02 && wire.getBoundingBox().getXsize() > 2.4, "from wall to wall: " + wire.span());
        float before = runner.getHealth();
        wire.spring(helper.getLevel(), runner);
        helper.assertTrue(wire.isRemoved() && runner.getHealth() < before && runner.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the spikes took them");
        TripWire bell = TripWire.place(helper.getLevel(), maker, helper.absoluteVec(new Vec3(0.2, 1.3, 1.6)), helper.absoluteVec(new Vec3(2.8, 1.3, 1.6)), TripWire.Kind.BELL);
        bell.spring(helper.getLevel(), runner);
        helper.assertTrue(!bell.isRemoved() && runner.hasEffect(MobEffects.GLOWING), "a bell hangs on and tells");
        sweep(helper);
    }

    /** What is thrown with the reel in the other hand can be pulled back. */
    @GameTest(template = "empty", batch = "noirm_arms_tied", timeoutTicks = 80)
    public static void aWiredKunaiDragsWhoItHits(GameTestHelper helper) {
        floor(helper);
        SparringNinja thrower = steady(ninja(helper, 1.5f, 0.5f)), target = steady(ninja(helper, 1.5f, 5.5f));
        target.setInvulnerable(false);
        target.setNoAi(true);
        ThrownWeapon kunai = ThrownWeapon.thrownBy(thrower, new ItemStack(NinjaWeapons.KUNAI.get()));
        kunai.setPos(helper.absoluteVec(new Vec3(1.5, 2.1, 4.0)));
        kunai.setWired(true);
        kunai.shoot(0, 0, 1, 1.4f, 0);
        helper.getLevel().addFreshEntity(kunai);
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(kunai.tiedTo() == target, "wound round them: " + kunai.tiedTo());
            helper.assertTrue(NinjaWire.pull(thrower) == 1, "one wire out");
            helper.assertTrue(target.getDeltaMovement().z < -0.2, "and they come: " + target.getDeltaMovement());
            sweep(helper);
        });
    }

    /** Thirty in the scroll, ten at a time. */
    @GameTest(template = "empty", batch = "noirm_arms_scroll")
    public static void theScrollHoldsThirty(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setPos(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        ItemStack scroll = new ItemStack(WardrobeArms.WEAPON_SCROLL.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, scroll);
        player.getInventory().setItem(4, new ItemStack(NinjaWeapons.SHURIKEN.get(), 32));
        player.setShiftKeyDown(true);
        scroll.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(WeaponScrollItem.count(scroll) == 30 && player.getInventory().getItem(4).getCount() == 2, "thirty go in: " + WeaponScrollItem.count(scroll));
        player.setShiftKeyDown(false);
        player.setXRot(-60);
        scroll.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        int out = helper.getLevel().getEntitiesOfClass(ThrownWeapon.class, player.getBoundingBox().inflate(4), w -> w.getOwner() == player).size();
        helper.assertTrue(out == 10 && WeaponScrollItem.count(scroll) == 20, "ten fly: " + out);
        player.discard();
        sweep(helper);
    }

    /** Each of the thirteen answers its great move once, then rests. */
    @GameTest(template = "empty", batch = "noirm_arms_great", timeoutTicks = 100)
    public static void everyFamousWeaponHasItsMove(GameTestHelper helper) {
        floor(helper);
        SparringNinja user = steady(ninja(helper, 1.5f, 0.5f)), target = steady(ninja(helper, 1.5f, 2.5f));
        target.setInvulnerable(false);
        user.setNoAi(true);
        target.setNoAi(true);
        face(user, target);
        MistBlades.great().forEach(w -> {
            ItemStack stack = new ItemStack(w.get());
            user.setItemInHand(InteractionHand.MAIN_HAND, stack);
            target.setHealth(target.getMaxHealth());
            helper.assertTrue(FamousMoves.great(user, stack), w.getId() + " answers");
            helper.assertFalse(FamousMoves.great(user, stack), w.getId() + " rests after it");
        });
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(target.getHealth() < target.getMaxHealth() || !target.isAlive(), "and somebody felt it");
            sweep(helper);
        });
    }

    /** Samehada: a stranger's hand is bitten; the hand that feeds it is saved at death's door. */
    @GameTest(template = "empty", batch = "noirm_arms_shark")
    public static void samehadaKnowsItsHand(GameTestHelper helper) {
        floor(helper);
        SparringNinja wielder = steady(ninja(helper, 1.5f, 0.5f));
        ItemStack shark = new ItemStack(MistBlades.SAMEHADA.get());
        wielder.setItemInHand(InteractionHand.MAIN_HAND, shark);
        wielder.setHealth(wielder.getMaxHealth() * 0.15f);
        float before = wielder.getHealth();
        wielder.tickCount = 20;
        FamousMoves.sharkskinLives(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(wielder));
        helper.assertTrue(wielder.getHealth() > before && wielder.hasEffect(MobEffects.DAMAGE_RESISTANCE), "it grows into who carries it: " + wielder.getHealth());
        Player stranger = helper.makeMockSurvivalPlayer();
        ItemStack mine = new ItemStack(MistBlades.SAMEHADA.get());
        stranger.setItemInHand(InteractionHand.MAIN_HAND, mine);
        stranger.tickCount = 20;
        FamousMoves.sharkskinLives(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(stranger));
        helper.assertTrue(FamousMoves.trust(mine) < FamousMoves.BITES + 5, "it doesn't know this hand: " + FamousMoves.trust(mine));
        sweep(helper);
    }

    /** A weapon twisted out of the hand lies on the ground; a famous one stays. */
    @GameTest(template = "empty", batch = "noirm_arms_disarm")
    public static void disarmingLeavesTheWeaponOnTheGround(GameTestHelper helper) {
        floor(helper);
        SparringNinja one = steady(ninja(helper, 1.5f, 0.5f)), by = steady(ninja(helper, 1.5f, 2.5f));
        one.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(NinjaBlades.KATANA.get()));
        helper.assertTrue(Disarm.drop(one, by) && one.getMainHandItem().isEmpty(), "out of the hand");
        helper.assertTrue(!helper.getLevel().getEntitiesOfClass(ItemEntity.class, one.getBoundingBox().inflate(3), i -> i.getItem().is(NinjaBlades.KATANA.get())).isEmpty(), "and there it lies");
        one.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MistBlades.KIBA.get()));
        helper.assertFalse(Disarm.drop(one, by), "nobody twists Kiba away");
        sweep(helper);
    }

    /** The pouch key throws whatever is in the hands; the gather key brings it back. */
    @GameTest(template = "empty", batch = "noirm_arms_pouch", timeoutTicks = 60)
    public static void thePouchThrowsAndGathers(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setPos(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        player.setXRot(80);
        player.getInventory().setItem(5, new ItemStack(NinjaWeapons.KUNAI.get(), 3));
        WeaponPackets.press(player, WeaponPackets.Key.POUCH);
        helper.assertTrue(player.getInventory().getItem(5).getCount() == 2, "one is out");
        helper.runAfterDelay(20, () -> {
            WeaponPackets.press(player, WeaponPackets.Key.GATHER);
            helper.assertTrue(player.getInventory().countItem(NinjaWeapons.KUNAI.get()) == 3, "and back: " + player.getInventory().countItem(NinjaWeapons.KUNAI.get()));
            player.discard();
            sweep(helper);
        });
    }

    /** Every famous weapon has a power of its own. */
    @GameTest(template = "empty", batch = "noirm_arms_forge")
    public static void thirteenPowers(GameTestHelper helper) {
        java.util.Set<MistBladeItem.Power> seen = java.util.EnumSet.noneOf(MistBladeItem.Power.class);
        MistBlades.great().forEach(w -> seen.add(w.get().power()));
        helper.assertTrue(seen.size() == 13, "thirteen: " + seen);
        helper.assertTrue(MistBlades.byId("noirm:totsuka") != null, "found by name too");
        helper.succeed();
    }
}
