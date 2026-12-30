package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.SparringNinja;
import com.noirm.world.Destruction;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.rinnegan.BeastKind;
import com.noirm.rinnegan.Kin;
import com.noirm.rinnegan.RinneArms;
import com.noirm.rinnegan.RinneBeast;
import com.noirm.rinnegan.RinneBeasts;
import com.noirm.rinnegan.RinneBell;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinneHusk;
import com.noirm.rinnegan.RinneMinds;
import com.noirm.rinnegan.RinneNpcs;
import com.noirm.rinnegan.RinneOuter;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneReturn;
import com.noirm.rinnegan.RinneRods;
import com.noirm.rinnegan.RinneShade;
import com.noirm.rinnegan.RinneShades;
import com.noirm.rinnegan.RinneSix;
import com.noirm.rinnegan.RinneStar;
import com.noirm.rinnegan.Rinnegan;
import com.noirm.rinnegan.WheelDead;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** The other paths of the wheel, the shadows and the stars (docs/WAVE_RINNEGAN.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RinnePathsGameTests {
    private RinnePathsGameTests() {}

    // ---------------------------------------------------------------- the Warriors

    @GameTest(template = "empty", batch = "noirm_rinne_arms", timeoutTicks = 80)
    public static void fourArmsComeOutAndShoot(GameTestHelper helper) {
        TestKit.openHall(helper, -2, -2, 4, 9, 6);
        ServerPlayer player = ringed(helper);
        ShinobiData data = RinneganGameTests.data(player);
        SparringNinja foe = ninja(helper, 1.5f, 8f);
        TestKit.face(player, foe);
        float before = data.getChakra(), life = foe.getHealth();
        helper.assertTrue(RinneArms.unfold(player, data) && RinneArms.out(player), "they come out of the back");
        helper.assertTrue(data.getChakra() < before, "which costs chakra");
        RinneArms.shot(player, 1f, 0.5f);
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(foe.getHealth() < life, "the barrels hit what they look at: " + foe.getHealth() + " of " + life);
            RinneArms.breakOff(player, 0);
            helper.assertTrue(RinneArms.life(player, 0) <= 0f && RinneArms.life(player, 1) > 0f, "one of them can be broken off by itself");
            RinneArms.fold(player);
            helper.assertFalse(RinneArms.out(player), "and they go back in");
            Destruction.healNear(helper.getLevel(), helper.absoluteVec(new Vec3(1.5, 1, 8)), 12);
            TestKit.clearStrays(helper, 14);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- the Beasts

    @GameTest(template = "empty", batch = "noirm_rinne_beasts", timeoutTicks = 120)
    public static void everyBeastComesAndKnowsItsCaller(GameTestHelper helper) {
        TestKit.openHall(helper, -8, -8, 10, 10, 8);
        ServerPlayer player = ringed(helper);
        for (BeastKind kind : BeastKind.values()) {
            RinneBeast beast = RinneBeasts.raise(player, kind, 1f, 0.2f);
            helper.assertTrue(beast != null && beast.kind() == kind && beast.getMaxHealth() > 50, kind + " comes up");
            helper.assertTrue(Kin.with(player, beast) && Kin.head(beast).equals(player.getUUID()), kind + " is yours");
        }
        helper.assertTrue(RinneBeasts.pack(player).size() == BeastKind.values().length, "all eight at once: " + RinneBeasts.pack(player).size());
        helper.assertTrue(RinneBeasts.most(0) == 3 && RinneBeasts.most(5) == 8, "three for new eyes, all of them for old ones");
        helper.runAfterDelay(RinneBeast.RISES + 4, () -> {
            helper.assertTrue(RinneBeasts.pack(player).stream().allMatch(LivingEntity::isAlive), "they don't tear at each other");
            RinneBeasts.release(player);
        });
        helper.runAfterDelay(RinneBeast.RISES + RinneBeast.SINKS + 20, () -> {
            helper.assertTrue(RinneBeasts.pack(player).isEmpty(), "and go down again when you let them");
            TestKit.clearStrays(helper, 20);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- the People

    @GameTest(template = "empty", batch = "noirm_rinne_minds")
    public static void aSoulComesOutAndWhoIsReadHasNoSecrets(GameTestHelper helper) {
        ServerPlayer player = ringed(helper);
        SparringNinja read = ninja(helper, 2.5f, 2.5f), other = ninja(helper, 0.5f, 2.5f);
        RinneMinds.read(player, read);
        helper.assertTrue(RinneMinds.hasRead(player, read) && !RinneMinds.hasRead(player, other), "only the one who was read");
        LivingHurtEvent known = new LivingHurtEvent(read, player.damageSources().playerAttack(player), 10f), plain = new LivingHurtEvent(other, player.damageSources().playerAttack(player), 10f);
        RinneMinds.nothingNew(known);
        RinneMinds.nothingNew(plain);
        helper.assertTrue(known.getAmount() > 10f && plain.getAmount() == 10f, "you know where it hurts: " + known.getAmount());
        LivingHurtEvent back = new LivingHurtEvent(player, read.damageSources().mobAttack(read), 10f);
        RinneMinds.nothingNew(back);
        helper.assertTrue(back.getAmount() < 10f, "and see their blows coming: " + back.getAmount());

        player.setHealth(player.getMaxHealth() * 0.5f);
        RinneMinds.tear(player, other);
        helper.assertFalse(other.isAlive(), "without a soul a body stops");
        helper.assertTrue(player.getHealth() > player.getMaxHealth() * 0.6f, "and you are fuller for it");
        TestKit.clearStrays(helper);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_minds_far", timeoutTicks = 80)
    public static void whoRunsComesToTheHand(GameTestHelper helper) {
        TestKit.openHall(helper, -2, -2, 4, 14, 6);
        ServerPlayer player = ringed(helper);
        ShinobiData data = RinneganGameTests.data(player);
        SparringNinja far = ninja(helper, 1.5f, 10.5f);
        TestKit.face(player, far);
        player.setXRot(player.getXRot() - 4f); // a little over their head: near enough
        RinneMinds minds = new RinneMinds();
        helper.assertTrue(far.distanceTo(player) > 8 && minds.press(player, data, 0), "somebody ten blocks off can be meant");
        int[] ticks = {0};
        double[] nearest = {99};
        helper.onEachTick(() -> {
            if (ticks[0] < 40 && minds.hold(player, data, 0, ++ticks[0])) {
                nearest[0] = Math.min(nearest[0], far.distanceTo(player));
            }
        });
        helper.runAfterDelay(34, () -> {
            helper.assertTrue(nearest[0] < 3.2, "and comes to the hand: " + nearest[0]);
            minds.drop(player, 0);
            TestKit.clearStrays(helper, 14);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- the Judged

    @GameTest(template = "empty", batch = "noirm_rinne_bell", timeoutTicks = 260)
    public static void theBellTakesFromOneAndGivesToAnother(GameTestHelper helper) {
        TestKit.openHall(helper, -8, -8, 10, 10, 9);
        ServerPlayer player = ringed(helper);
        SparringNinja judged = ninja(helper, -4f, 1.5f), mate = ninja(helper, 7f, 1.5f);
        judged.setChakra(judged.maxChakra());
        mate.setYielded(player.getUUID(), helper.getLevel().getGameTime() + 100);
        helper.assertTrue(com.noirm.ally.Crew.recruit(player, mate), "one of yours");
        mate.setHealth(mate.getMaxHealth() * 0.2f);
        mate.setChakra(0f);
        RinneBell bell = RinneBell.judge(player, judged, judged.position(), 1f);
        RinneBell warm = RinneBell.mend(player, mate, 1f);
        helper.assertTrue(bell.isAlive() && warm.isAlive(), "both are lowered");
        helper.succeedWhen(() -> {
            helper.assertTrue(judged.chakra() < judged.maxChakra() * 0.6f, "the strike takes chakra: " + judged.chakra() + " of " + judged.maxChakra());
            helper.assertTrue(mate.getHealth() > mate.getMaxHealth() * 0.95f && mate.chakra() > 0, "the warm one gives everything back: " + mate.getHealth());
            bell.discard();
            warm.discard();
            TestKit.clearStrays(helper, 20);
        });
    }

    @GameTest(template = "empty", batch = "noirm_rinne_return", timeoutTicks = 160)
    public static void whoFellGetsUpWhereTheyFell(GameTestHelper helper) {
        ServerPlayer player = ringed(helper);
        ServerLevel level = helper.getLevel();
        SparringNinja fell = ninja(helper, 2.5f, 2.5f);
        fell.joinClan(com.noirm.clan.ClanData.canon("hyuga").orElseThrow()); // (a clan made up for a test isn't there when they are read back)
        String name = fell.getName().getString();
        WheelDead dead = WheelDead.of(level.getServer());
        WheelDead.Dead page = dead.remember(level, fell, player.getUUID());
        Vec3 at = fell.position();
        fell.discard();
        helper.assertTrue(dead.beaten(player.getUUID()).contains(page) && dead.near(level, at, 3).contains(page), "the wheel remembers who, where, and by whose hand");
        RinneReturn.bring(player, page, 0);
        helper.assertTrue(dead.find(page.id()) == null, "nobody gets up twice");
        helper.succeedWhen(() -> {
            SparringNinja back = level.getEntitiesOfClass(SparringNinja.class, new AABB(at, at).inflate(3), n -> RinneReturn.broughtBack(n, player)).stream().findFirst().orElse(null);
            helper.assertTrue(back != null && !back.isNoAi(), "they get up");
            helper.assertTrue(back.getName().getString().equals(name), "the same one: " + back.getName().getString() + ", not " + name);
            helper.assertTrue(back.getHealth() > back.getMaxHealth() * 0.95f, "and whole: " + back.getHealth() + " of " + back.getMaxHealth());
            back.setTarget(player);
            helper.assertTrue(back.getTarget() == null, "and never raise a hand against you");
            back.discard();
            TestKit.clearStrays(helper);
        });
    }

    @GameTest(template = "empty", batch = "noirm_rinne_sure")
    public static void oneTapNeverWakesEverybody(GameTestHelper helper) {
        ServerPlayer player = ringed(helper);
        ShinobiData data = RinneganGameTests.data(player);
        WheelDead dead = WheelDead.of(helper.getLevel().getServer());
        List<WheelDead.Dead> fell = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            SparringNinja one = ninja(helper, 0.5f + 0.4f * i, 2.5f);
            fell.add(dead.remember(helper.getLevel(), one, player.getUUID()));
            one.discard();
        }
        player.setXRot(-85f); // at none of them
        data.setChakra(data.getMaxChakra());
        new RinneOuter().release(player, data, 1, 1);
        helper.assertTrue(data.getChakra() > data.getMaxChakra() * 0.99f, "the first tap only asks: " + data.getChakra());
        helper.assertTrue(fell.stream().allMatch(d -> dead.find(d.id()) != null), "and nobody gets up yet");
        fell.forEach(d -> dead.forget(d.id()));
        helper.succeed();
    }

    // ---------------------------------------------------------------- the Outer path

    @GameTest(template = "empty", batch = "noirm_rinne_rods")
    public static void fiveRodsAndTheyKneel(GameTestHelper helper) {
        ServerPlayer player = ringed(helper);
        SparringNinja foe = ninja(helper, 2.5f, 2.5f);
        helper.assertTrue(RinneRods.cost(foe) == 1f && !RinneRods.silent(foe), "free");
        RinneRods.stick(foe, player);
        helper.assertTrue(RinneRods.in(foe) == 1 && RinneRods.cost(foe) > 1f, "one: every jutsu costs more");
        double speed = foe.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        RinneRods.stick(foe, player);
        helper.assertTrue(foe.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < speed * 0.8, "two: they can't run");
        RinneRods.stick(foe, player);
        helper.assertTrue(RinneRods.silent(foe), "three: no chakra comes together");
        RinneRods.stick(foe, player);
        helper.assertFalse(CombatSystem.isStaggered(foe), "they still stand");
        RinneRods.stick(foe, player);
        helper.assertTrue(CombatSystem.isStaggered(foe), "five: they kneel");
        foe.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_six", timeoutTicks = 200)
    public static void sixWhoFellStandUpWithYourEyes(GameTestHelper helper) {
        TestKit.openHall(helper, -8, -8, 10, 10, 8);
        ServerPlayer player = ringed(helper);
        ServerLevel level = helper.getLevel();
        List<WheelDead.Dead> dead = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            SparringNinja one = ninja(helper, i * 1.2f - 2, 4.5f);
            if (i == 1) { // two who had great eyes of their own: yours lie over them, and stay there
                com.noirm.dojutsu.MangekyoNpcs.makeMangekyo(one, one.getRandom());
            } else if (i == 4) {
                RinneNpcs.make(one, RinneNpcs.Kind.WILD, RinnePath.byId(0), 2, true);
            }
            dead.add(WheelDead.page(level, one, player.getUUID()));
            one.discard();
        }
        RinneSix.raise(player, dead, 1f, 0.2f);
        helper.runAfterDelay(RinneSix.RISES + 12, () -> {
            SparringNinja[] six = RinneSix.of(player);
            helper.assertTrue(Arrays.stream(six).filter(Objects::nonNull).count() == 6, "all six stand: " + Arrays.toString(six));
            for (int i = 0; i < 6; i++) {
                helper.assertTrue(RinneSix.is(six[i]) && Kin.with(player, six[i]) && Kin.with(six[0], six[i]), "they are yours, and with each other");
                int look = six[i].mangekyoLook();
                helper.assertTrue(Rinnegan.rings(look) == 2 && (look & RinneSix.DRIVEN) != 0 && Rinnegan.ringPath(look).ordinal() == i, "with your eyes, one path each: " + i + " looks " + Integer.toHexString(look) + ", clan " + six[i].clanId());
            }
            six[0].hurt(level.damageSources().genericKill(), 1e5f);
        });
        helper.runAfterDelay(RinneSix.RISES + 20, () -> {
            helper.assertTrue(RinneSix.fallen(player) == 1 && RinneSix.any(player), "one falls, five are left");
            RinneSix.release(player, true);
        });
        helper.runAfterDelay(RinneSix.RISES + 60, () -> {
            helper.assertFalse(RinneSix.any(player), "let go, they lie down");
            TestKit.clearStrays(helper, 20);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_rinne_husk", timeoutTicks = 260)
    public static void theHollowWakesAndBreaks(GameTestHelper helper) {
        ServerPlayer player = ringed(helper);
        RinneHusk husk = RinneHusk.call(player, helper.absoluteVec(new Vec3(1.5, 1, -24)), 1f);
        helper.assertTrue(RinneHusk.of(player) == husk && husk.open() == 0, "it comes up with its eyes shut");
        husk.hurt(player.damageSources().genericKill(), 30f);
        helper.runAfterDelay(RinneHusk.WAKES + 6, () -> {
            helper.assertTrue(husk.isAlive() && husk.leaves() == 0, "it sits there");
            husk.hurt(player.damageSources().playerAttack(player), 50f);
            helper.assertTrue(husk.hurtShare() == 0f, "its own caller can't hurt it");
            SparringNinja foe = ninja(helper, 1.5f, 2.5f);
            for (int i = 0; i < 60 && husk.leaves() == 0; i++) {
                husk.invulnerableTime = 0;
                husk.hurt(foe.damageSources().mobAttack(foe), 40f);
            }
            helper.assertTrue(husk.leaves() != 0 || !husk.isAlive(), "enough of it, and it breaks: " + husk.hurtShare());
            husk.discard();
            foe.discard();
            TestKit.clearStrays(helper, 30);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- your own: stars and shadows

    @GameTest(template = "empty", batch = "noirm_rinne_star", timeoutTicks = 60)
    public static void aStarCanBeMetInTheAir(GameTestHelper helper) {
        TestKit.settle(helper, -20, -20, 20, 20);
        ServerPlayer player = ringed(helper);
        ServerLevel level = helper.getLevel();
        Vec3 to = helper.absoluteVec(new Vec3(1.5, 90, 20)); // (it is met long before it is there)
        RinneStar.call(player, to, 1f, 0f);
        helper.assertTrue(RinneStar.count(0f) == 1 && RinneStar.count(1f) == 3, "one for new eyes, three for old ones");
        helper.assertTrue(RinneStar.crater(1f, 0) > RinneStar.crater(0f, 0) * 1.5f, "and wider");
        helper.runAfterDelay(3, () -> {
            RinneStar star = level.getEntitiesOfClass(RinneStar.class, new AABB(to, to).inflate(400)).stream().findFirst().orElse(null);
            helper.assertTrue(star != null, "it falls");
            SparringNinja foe = ninja(helper, 2.5f, 2.5f);
            Vec3 look = star.middle(0f).subtract(foe.getEyePosition()).normalize();
            helper.assertTrue(RinneStar.meet(foe, look.scale(-1), 600, 60f) == 0, "not behind them");
            for (int i = 0; i < 40; i++) {
                RinneStar.meet(player, look, 600, 60f);
            }
            helper.assertTrue(star.isAlive(), "whoever called it can't take it back");
            for (int i = 0; i < 40 && star.isAlive(); i++) {
                RinneStar.meet(foe, look, 600, 60f);
            }
            helper.assertFalse(star.isAlive(), "a giant's fists break it before it lands");
            foe.discard();
            level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new AABB(to, to).inflate(120, 400, 120), e -> e.getType().getDescriptionId().contains("falling_star")).forEach(net.minecraft.world.entity.Entity::discard);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_rinne_shades", timeoutTicks = 80)
    public static void aShadowTakesTheLastBlow(GameTestHelper helper) {
        ServerPlayer player = ringed(helper);
        RinneShades.rise(player, 2, 1f, 600);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(RinneShades.of(player).size() == 2, "two stand beside you");
            LivingDamageEvent scratch = new LivingDamageEvent(player, player.damageSources().generic(), 1f), last = new LivingDamageEvent(player, player.damageSources().generic(), 1e4f);
            RinneShades.shadeTakesIt(scratch);
            helper.assertFalse(scratch.isCanceled(), "a scratch is yours");
            RinneShades.shadeTakesIt(last);
            helper.assertTrue(last.isCanceled(), "the last blow is theirs");
            RinneShades.home(player);
            helper.assertTrue(RinneShades.of(player).isEmpty(), "and they go home");
        });
        helper.runAfterDelay(50, () -> {
            helper.getLevel().getEntitiesOfClass(RinneShade.class, player.getBoundingBox().inflate(20)).forEach(RinneShade::discard);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- helpers

    static ServerPlayer ringed(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "senju");
        Rinnegan.give(player, RinneganGameTests.data(player), RinneData.Eyes.BOTH);
        return player;
    }

    static SparringNinja ninja(GameTestHelper helper, float x, float z) {
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.joinClan(TestClans.PLAIN);
        return TestKit.steady(ninja);
    }

    static BlockPos at(GameTestHelper helper, int x, int y, int z) {
        return helper.absolutePos(new BlockPos(x, y, z));
    }
}
