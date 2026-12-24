package com.noirm.gametest;

import static com.noirm.gametest.TestKit.face;
import static com.noirm.gametest.TestKit.floor;
import static com.noirm.gametest.TestKit.steady;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.BlackFire;
import com.noirm.dojutsu.MangekyoAbility;
import com.noirm.dojutsu.MangekyoAbilities;
import com.noirm.dojutsu.EyeWheel;
import com.noirm.dojutsu.FirstLight;
import com.noirm.dojutsu.FlameLedger;
import com.noirm.dojutsu.FlameShape;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.MangekyoArts;
import com.noirm.dojutsu.MangekyoPattern;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuBook;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmBlocks;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The eye arts of the Mangekyō wave: black fire on the ground, Kagutsuchi, Ōhirume, Shin's grasp and our own three. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MangekyoArtsGameTests {
    private MangekyoArtsGameTests() {}

    private static SparringNinja foe(GameTestHelper helper, float x, float z) {
        SparringNinja foe = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z));
        foe.setHealth(foe.getMaxHealth());
        return foe;
    }

    /** A real server player whose left eye holds the black fire. */
    private static ServerPlayer burner(GameTestHelper helper) {
        ServerPlayer player = MangekyoTestKit.open(helper, ProgressGameTests.player(helper), MangekyoPattern.SASUKE);
        MangekyoTestKit.data(player).eyes().setAbilities(MangekyoAbility.AMATERASU, MangekyoAbility.TSUKUYOMI);
        Mangekyo.syncJutsu(MangekyoTestKit.data(player));
        return player;
    }

    private static int glow(SparringNinja foe) {
        var glow = foe.getEffect(net.minecraft.world.effect.MobEffects.GLOWING);
        return glow == null ? 0 : glow.getDuration();
    }

    private static int flames(GameTestHelper helper) {
        int[] count = {0};
        BlockPos.betweenClosed(0, 0, 0, 2, 3, 2).forEach(pos -> count[0] += helper.getBlockState(pos).is(NoirmBlocks.BLACK_FLAMES.get()) ? 1 : 0);
        return count[0];
    }

    @GameTest(template = "empty", batch = "noirm_arts_fire", timeoutTicks = 100)
    public static void blackFireBurnsUntilAnEyePutsItOut(GameTestHelper helper) {
        floor(helper);
        Player player = MangekyoTestKit.user(helper, MangekyoAbility.AMATERASU, MangekyoAbility.TSUKUYOMI);
        Vec3 middle = helper.absoluteVec(new Vec3(1.5, 1.1, 1.5));
        helper.assertTrue(BlackFire.light(helper.getLevel(), middle, 0.4f, player) > 0 && flames(helper) > 0, "the ground catches");
        BlockPos at = new BlockPos(1, 1, 1);
        helper.assertBlockPresent(NoirmBlocks.BLACK_FLAMES.get(), at);
        SparringNinja foe = foe(helper, 1.5f, 1.5f);
        helper.setBlock(new BlockPos(2, 1, 1), Blocks.WATER);
        helper.runAfterDelay(25, () -> {
            helper.assertBlockPresent(NoirmBlocks.BLACK_FLAMES.get(), at); // the water beside it finds no way in
            helper.assertTrue(BlackFire.isBurning(foe), "whoever stands in it burns");
            helper.assertTrue(!BlackFire.isBurning(player), "the one who lit it doesn't");
            helper.setBlock(new BlockPos(2, 1, 1), Blocks.AIR);
            player.setShiftKeyDown(true);
            MangekyoTestKit.cast(player, MangekyoAbility.AMATERASU, 0f);
            player.setShiftKeyDown(false);
            helper.assertTrue(flames(helper) == 0, "its own eye puts it out, ground and all");
            helper.assertTrue(!BlackFire.isBurning(foe), "and the one who burned");
            MangekyoAbilities.reset(foe);
            foe.discard();
            TestKit.clearStrays(helper);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_arts_kagu", timeoutTicks = 60)
    public static void blackFireTakesShapes(GameTestHelper helper) {
        TestKit.clearStrays(helper, 28);
        ServerPlayer player = burner(helper);
        SparringNinja foe = foe(helper, 2.5f, 1.5f);
        face(player, foe);
        float health = foe.getHealth();
        ShinobiData data = MangekyoTestKit.data(player);
        var id = MangekyoAbility.AMATERASU.jutsu();
        helper.assertTrue(EyeWheel.pick(player, id, 1) != JutsuCaster.Result.OK, "a spear has to be learned first");
        data.eyes().arts().setFire(FlameShape.CALL.needs());
        MangekyoTestKit.fill(data);
        helper.assertTrue(EyeWheel.pick(player, id, 1) == JutsuCaster.Result.OK, "then the wheel's rim throws it");
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(foe.getHealth() < health && BlackFire.isBurning(foe), "the spear strikes and burns");
            for (int t = 0; t < 400; t++) {
                data.jutsu().tickCooldowns();
            }
            MangekyoTestKit.fill(data);
            helper.assertTrue(EyeWheel.pick(player, id, 2) == JutsuCaster.Result.OK && MangekyoArts.hasThorns(player), "or raises thorns");
            BlackFire.douse(foe);
            Player bare = MangekyoTestKit.user(helper, MangekyoAbility.AMATERASU, MangekyoAbility.TSUKUYOMI); // (no spawn protection)
            MangekyoArts.raiseThorns(bare, 40);
            float before = bare.getHealth();
            bare.hurt(bare.damageSources().mobAttack(foe), 6f);
            helper.assertTrue(before - bare.getHealth() < 6f && BlackFire.isBurning(foe), "who strikes through them burns, and strikes softer");
            MangekyoArts.reset(bare);
            MangekyoAbilities.reset(foe);
            MangekyoArts.reset(player);
            foe.discard();
            TestKit.clearStrays(helper);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_arts_ohirume", timeoutTicks = 80)
    public static void ohirumeDragsThemIn(GameTestHelper helper) {
        TestKit.clearStrays(helper, 28);
        Player player = MangekyoTestKit.user(helper, MangekyoAbility.AMATERASU, MangekyoAbility.OHIRUME);
        SparringNinja foe = foe(helper, 2.5f, 2.5f);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 0.5));
        double before = foe.position().distanceTo(at);
        float health = foe.getHealth();
        for (int i = 0; i < MangekyoArts.MAX_SPHERES + 1; i++) {
            MangekyoArts.openSphere(helper.getLevel(), player, at, 0.8f, 6f, 30);
        }
        helper.assertTrue(MangekyoArts.spheres(player) == MangekyoArts.MAX_SPHERES, "four at once, no more: " + MangekyoArts.spheres(player));
        boolean[] near = {false};
        helper.onEachTick(() -> near[0] |= foe.position().add(0, 1, 0).distanceTo(at) < before - 0.6);
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(near[0], "its weight drags them in");
            helper.assertTrue(foe.getHealth() < health, "and crushes them");
            helper.assertTrue(MangekyoArts.spheres(player) == 0, "then it's gone");
            MangekyoArts.reset(player);
            foe.discard();
            TestKit.clearStrays(helper, 12);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_arts_grasp", timeoutTicks = 60)
    public static void shinsGraspMarksThenThrows(GameTestHelper helper) {
        TestKit.clearStrays(helper, 28);
        Player player = MangekyoTestKit.user(helper, MangekyoAbility.AMATERASU, MangekyoAbility.TELEKINESIS);
        SparringNinja foe = foe(helper, 1.5f, 1.5f), other = foe(helper, 2.5f, 0.5f);
        face(player, foe);
        float health = foe.getHealth(), otherHealth = other.getHealth();
        MangekyoTestKit.cast(player, MangekyoAbility.TELEKINESIS, 0f);
        helper.assertTrue(MangekyoArts.marks(player) == 1 && foe.getHealth() == health, "the first look only marks");
        MangekyoArts.hurl(foe, player, other.position().add(0, 1, 0), 5f);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(foe.getHealth() < health && other.getHealth() < otherHealth, "thrown into each other, both are hurt");
            MangekyoArts.reset(player);
            foe.discard();
            other.discard();
            TestKit.clearStrays(helper, 12);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_arts_crows")
    public static void yatagarasuLeavesOnlyCrows(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoAbility.YATAGARASU, MangekyoAbility.AMATERASU);
        SparringNinja foe = foe(helper, 2.5f, 1.5f);
        face(foe, player);
        MangekyoTestKit.cast(player, MangekyoAbility.YATAGARASU, 0f);
        helper.assertTrue(MangekyoArts.isCrows(player), "waiting");
        float health = player.getHealth();
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().mobAttack(foe), 12f);
        helper.assertTrue(player.getHealth() == health && !MangekyoArts.isCrows(player), "the blow finds only crows, once");
        helper.assertTrue(CombatSystem.isStaggered(foe), "and the one who struck stands open");
        foe.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_arts_still", timeoutTicks = 80)
    public static void tokoyoHoldsAMoment(GameTestHelper helper) {
        floor(helper);
        SparringNinja foe = foe(helper, 1.5f, 1.5f);
        var arrow = net.minecraft.world.entity.EntityType.ARROW.create(helper.getLevel());
        Vec3 from = helper.absoluteVec(new Vec3(0.5, 2.5, 0.5));
        arrow.moveTo(from.x, from.y, from.z);
        arrow.setDeltaMovement(0.2, 0.3, 0);
        helper.getLevel().addFreshEntity(arrow);
        MangekyoArts.hold(foe, 20);
        MangekyoArts.hold(arrow, 20);
        // an effect counts down only while its body lives through time
        foe.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 200));
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(MangekyoArts.isHeld(foe) && glow(foe) == 200, "no time passes for them");
            helper.assertTrue(arrow.position().distanceTo(from) < 0.05, "an arrow hangs in the air");
        });
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(!MangekyoArts.isHeld(foe) && glow(foe) < 197, "then it goes on");
            helper.assertTrue(arrow.position().distanceTo(from) > 0.1, "and the arrow flies on");
            arrow.discard();
            foe.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_arts_cord")
    public static void yasakaniSharesTheWound(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoAbility.YASAKANI, MangekyoAbility.AMATERASU);
        SparringNinja foe = foe(helper, 2.5f, 1.5f);
        face(player, foe);
        MangekyoTestKit.cast(player, MangekyoAbility.YASAKANI, 0f);
        helper.assertTrue(MangekyoArts.tied(player) == foe, "tied");
        float health = foe.getHealth();
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().generic(), 8f);
        helper.assertTrue(foe.getHealth() < health, "what you suffer, they suffer");
        MangekyoArts.reset(player);
        foe.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_arts_wheel", timeoutTicks = 100)
    public static void theWheelUsesTheEyesWithoutASlot(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = MangekyoTestKit.open(helper, ProgressGameTests.player(helper), MangekyoPattern.LATTICE);
        ShinobiData data = MangekyoTestKit.data(player);
        data.eyes().setAbilities(MangekyoAbility.AMATERASU, MangekyoAbility.OHIRUME);
        Mangekyo.syncJutsu(data);
        for (int slot = 0; slot < JutsuBook.SLOTS; slot++) {
            data.jutsu().equip(slot, null);
        }
        var slices = EyeWheel.slices(player, data);
        helper.assertTrue(slices.size() == 3 && slices.get(0).eye() == 0 && slices.get(1).eye() == 1 && slices.get(2).eye() == 2,
                "one power in each eye, and Susanoo: " + slices);

        EyeWheel.tap(player);
        helper.assertTrue(data.eyes().isActive() && !data.eyes().isMangekyoActive(), "a tap hides the pattern, not the tomoe");
        EyeWheel.tap(player);
        helper.assertTrue(data.eyes().isMangekyoActive(), "another shows it");
        data.eyes().setActive(false);

        MangekyoTestKit.fill(data);
        player.setXRot(60);
        helper.assertTrue(EyeWheel.pick(player, MangekyoAbility.AMATERASU.jutsu(), false) == JutsuCaster.Result.OK && data.eyes().isMangekyoActive(),
                "picking a power opens the eyes for it");
        JutsuCaster.cancel(player);
        BlackFire.light(helper.getLevel(), helper.absoluteVec(new Vec3(1.5, 1.1, 1.5)), 0.4f, player);
        helper.assertTrue(flames(helper) > 0, "it burns");
        float chakra = data.getChakra();
        helper.assertTrue(EyeWheel.pick(player, MangekyoAbility.AMATERASU.jutsu(), true) == JutsuCaster.Result.OK, "its second use ignores the rest");
        helper.assertTrue(flames(helper) == 0 && data.getChakra() == chakra, "the flames go out, for nothing");

        MangekyoTestKit.fill(data);
        helper.assertTrue(EyeWheel.pick(player, MangekyoAbility.OHIRUME.jutsu(), false) == JutsuCaster.Result.OK, "a charge starts");
        helper.assertTrue(JutsuCaster.casting(player) != null, "and holds itself");
        for (int i = 0; i < 80 && JutsuCaster.casting(player) != null; i++) {
            MangekyoTestKit.fill(data);
            JutsuCaster.tick(player);
        }
        helper.assertTrue(JutsuCaster.casting(player) == null && MangekyoArts.spheres(player) == 1, "until it's full, then it goes by itself");
        MangekyoArts.reset(player);
        TestKit.clearStrays(helper);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_arts_lasting", timeoutTicks = 420)
    public static void aPlayersFireNeverDies(GameTestHelper helper) {
        floor(helper);
        TestKit.clearStrays(helper, 28);
        ServerPlayer player = burner(helper);
        SparringNinja other = foe(helper, 0.5f, 2.5f);
        BlockPos mine = new BlockPos(1, 1, 1), theirs = new BlockPos(2, 1, 2);
        helper.assertTrue(BlackFire.light(helper.getLevel(), Vec3.atCenterOf(helper.absolutePos(mine)), 0.2f, player) > 0, "lit");
        helper.assertTrue(BlackFire.light(helper.getLevel(), Vec3.atCenterOf(helper.absolutePos(theirs)), 0.2f, other) > 0, "a ninja's, beside it");
        FlameLedger ledger = FlameLedger.get(helper.getLevel());
        helper.assertTrue(ledger.lasts(helper.absolutePos(mine)) && !ledger.lasts(helper.absolutePos(theirs)), "only the player's lasts");
        FlameLedger again = FlameLedger.read(ledger.save(new net.minecraft.nbt.CompoundTag()));
        helper.assertTrue(player.getUUID().equals(again.owner(helper.absolutePos(mine))), "and the world remembers whose it is");
        boolean[] out = {false}; // once is enough: the player's fire beside it may creep into the empty place later
        helper.onEachTick(() -> out[0] |= !helper.getBlockState(theirs).is(NoirmBlocks.BLACK_FLAMES.get()));
        helper.runAfterDelay(360, () -> {
            helper.assertBlockPresent(NoirmBlocks.BLACK_FLAMES.get(), mine);
            helper.assertTrue(out[0], "a ninja's goes out by itself");
            player.moveTo(player.getX() + 60, player.getY(), player.getZ());
            helper.assertTrue(BlackFire.putOutOwn(helper.getLevel(), player) >= 1, "called back from far away");
            helper.assertBlockNotPresent(NoirmBlocks.BLACK_FLAMES.get(), mine);
            other.discard();
            TestKit.clearStrays(helper);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_arts_oldeyes")
    public static void oldKagutsuchiEyesHoldTheFireNow(GameTestHelper helper) {
        var eyes = new com.noirm.dojutsu.EyeData();
        eyes.setMangekyo(true);
        eyes.setAbilities(MangekyoAbility.AMATERASU, MangekyoAbility.KAGUTSUCHI);
        var saved = eyes.save();
        var now = new com.noirm.dojutsu.EyeData();
        now.load(saved);
        helper.assertTrue(now.left() == MangekyoAbility.AMATERASU && now.right() == MangekyoAbility.TSUKUYOMI, "the second eye sees the red moon");
        helper.assertTrue(now.arts().fire() >= FlameShape.CALL.needs(), "and the shapes aren't lost");
        eyes.setAbilities(MangekyoAbility.KAGUTSUCHI, MangekyoAbility.KAMUI);
        now.load(eyes.save());
        helper.assertTrue(now.left() == MangekyoAbility.AMATERASU, "alone, it is the fire itself");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_arts_first")
    public static void theFirstPowerFiresByItself(GameTestHelper helper) {
        TestKit.clearStrays(helper, 28);
        ServerPlayer player = burner(helper);
        ShinobiData data = MangekyoTestKit.data(player);
        net.minecraft.world.entity.monster.Zombie foe = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2.5f, 1f, 2.5f);
        float chakra = data.getChakra();
        var fired = FirstLight.fire(player, data);
        helper.assertTrue(fired != null && !fired.equals(Mangekyo.SUSANOO), "one of the eyes answers: " + fired);
        helper.assertTrue(data.getChakra() == chakra && data.eyes().strain() == 0, "for nothing");
        helper.assertTrue(FirstLight.fire(player, data) == null, "only once");
        MangekyoAbilities.reset(foe);
        BlackFire.putOutOwn(helper.getLevel(), player);
        foe.discard();
        helper.succeed();
    }
}
