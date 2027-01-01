package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.dojutsu.Izanagi;
import com.noirm.dojutsu.Susanoo;
import com.noirm.entity.SparringNinja;
import com.noirm.regent.AshArena;
import com.noirm.regent.AshField;
import com.noirm.regent.FallingStar;
import com.noirm.regent.Regent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The Ash Regent (docs/WAVE_BOTH_EYES.md): his field, the order of his fight, the seals and the falling stars. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RegentGameTests {
    private RegentGameTests() {}

    @GameTest(template = "empty", batch = "noirm_regent_field")
    public static void theAshFieldCanBeFoughtIn(GameTestHelper helper) {
        int stands = 0;
        for (int z = AshArena.RIM; z > AshArena.SEAT.getZ() + 3; z--) {
            int y = 0;
            while (AshArena.built(0, y, z) != null || AshArena.built(0, y + 1, z) != null) {
                y++;
            }
            helper.assertTrue(y <= stands + 1, "the way from the south gate to the seat can be walked, but not at " + z + " (up " + (y - stands) + ")");
            stands = y;
        }
        for (Vec3i t : AshArena.TABLES) {
            boolean roof = false;
            for (int y = 0; y < 8; y++) {
                boolean there = AshArena.built(t.getX(), y, t.getZ()) != null;
                helper.assertTrue(!there || y >= 3, "room to stand under the table at " + t);
                roof |= there;
            }
            helper.assertTrue(roof, "a roof over the table at " + t);
        }
        for (Vec3i s : AshArena.STONES) {
            helper.assertTrue(AshArena.built(s.getX(), 1, s.getZ()) != null, "a sealed stone at " + s);
        }
        for (Vec3i at : List.of(AshArena.SEAT, AshArena.CROWN)) {
            helper.assertTrue(AshArena.built(at.getX(), at.getY() - 1, at.getZ()) != null, "something to stand on at " + at);
            helper.assertTrue(AshArena.built(at.getX(), at.getY() + 1, at.getZ()) == null, "room for his head at " + at);
        }
        helper.succeed();
    }

    /** His seat in the middle of the test, the field round it only on paper. */
    private static Regent.Meeting seated(GameTestHelper helper) {
        TestKit.openFloor(helper, 0, 0, 2, 2, 6);
        ServerLevel level = helper.getLevel();
        AshField field = AshField.of(level);
        BlockPos centre = helper.absolutePos(new BlockPos(1, 1, 1)).subtract(AshArena.SEAT);
        field.place(centre);
        field.setFloor(centre.getY());
        Regent.Meeting m = Regent.sit(level, field);
        helper.assertTrue(m != null, "he is there");
        return m;
    }

    private static void tick(GameTestHelper helper, Regent.Meeting m) {
        Regent.tick(helper.getLevel(), AshField.of(helper.getLevel()), m, List.of());
    }

    private static void at(Regent.Meeting m, float share) {
        m.he.setHealth(m.he.getMaxHealth() * share);
    }

    @GameTest(template = "empty", batch = "noirm_regent_fight")
    public static void theRegentFightsPartByPart(GameTestHelper helper) {
        Regent.Meeting m = seated(helper);
        SparringNinja he = m.he;
        ServerPlayer player = ProgressGameTests.player(helper);
        try {
            var blow = he.damageSources().playerAttack(player);
            float most = he.getMaxHealth();
            helper.assertTrue(m.part == Regent.Part.SITS && he.isPassenger() && he.isInvulnerable(), "he sits");
            Regent.stand(player);
            helper.assertTrue(m.part == Regent.Part.FAN && !he.isPassenger() && !he.isInvulnerable(), "he stands up");
            helper.assertTrue(Susanoo.earned(he) == 0, "no giant yet");
            float taken = ForgeHooks.onLivingDamage(he, blow, most * 3);
            helper.assertTrue(Math.abs(he.getHealth() - taken - most * Regent.GUARDIAN_AT) < 0.5f, "one blow takes him to the end of the part and no further, took " + taken);

            at(m, Regent.GUARDIAN_AT);
            tick(helper, m);
            helper.assertTrue(m.part == Regent.Part.GUARDIAN && Susanoo.isActive(he) && Susanoo.earned(he) == Susanoo.WARRIOR, "then the warrior, " + m.part);
            float strong = Susanoo.strength(he);
            Regent.unseal(helper.getLevel(), m, 0, he.position().add(0, 24, 0));
            helper.assertTrue(!Susanoo.isActive(he) || Susanoo.strength(he) < strong * 0.8f, "a broken seal bites his giant");

            at(m, Regent.SKY_AT);
            tick(helper, m);
            helper.assertTrue(m.part == Regent.Part.SKY && !Susanoo.isActive(he) && he.isInvulnerable(), "then the sky, " + m.part);
            m.since -= Regent.SKY_LASTS;
            tick(helper, m);
            helper.assertTrue(m.part == Regent.Part.WHOLE && !he.isInvulnerable() && Susanoo.earned(he) == Susanoo.WHOLE, "then the whole giant, " + m.part);

            at(m, Regent.COLOSSUS_AT);
            tick(helper, m);
            helper.assertTrue(m.part == Regent.Part.COLOSSUS && Susanoo.isActive(he) && Susanoo.earned(he) == Susanoo.COLOSSUS && Izanagi.isDreaming(he), "then the colossus, " + m.part);
            helper.assertTrue(ForgeHooks.onLivingDeath(he, blow), "his eye says he didn't die");
            tick(helper, m);
            helper.assertTrue(m.part == Regent.Part.LAST && !Susanoo.isActive(he) && Susanoo.earned(he) == 0, "and he fights the end on foot, " + m.part);
            helper.assertTrue(he.getHealth() <= he.getMaxHealth() * Regent.LAST_HEALTH + 1f, "with little left");
            helper.assertTrue(ForgeHooks.onLivingDeath(he, blow) && m.part == Regent.Part.OVER && he.isAlive(), "beaten, he has something to say first");
        } finally {
            Regent.gone();
            TestKit.clearStrays(helper, 40);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_regent_changed")
    public static void theRegentCanBeShownTheWayOut(GameTestHelper helper) {
        Regent.Meeting m = seated(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        try {
            Regent.stand(player);
            Regent.yields(player, true);
            helper.assertTrue(m.part == Regent.Part.OVER && m.he.isAlive() && m.he.isInvulnerable(), "he stops");
            tick(helper, m);
            helper.assertTrue(Regent.meeting() == m, "and waits to speak");
        } finally {
            Regent.gone();
            TestKit.clearStrays(helper, 30);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_regent_star")
    public static void aRoofKeepsAFallingStarOff(GameTestHelper helper) {
        float open = struck(helper, false), roofed = struck(helper, true);
        helper.assertTrue(open > 6f, "it hurts in the open, " + open);
        helper.assertTrue(roofed < open * 0.4f, "and hardly under a roof, " + roofed + " of " + open);
        TestKit.clearStrays(helper);
        helper.succeed();
    }

    private static float struck(GameTestHelper helper, boolean roof) {
        com.noirm.world.Destruction.healNear(helper.getLevel(), helper.absoluteVec(new Vec3(1.5, 1, 1.5)), 8);
        // after the healing (what an older crater gives back must not stand between them), and as high as a star looks for a roof:
        // what another test left hanging 40 blocks up took the blow
        TestKit.openFloor(helper, 0, 0, 2, 2, 48);
        TestKit.floor(helper);
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                helper.setBlock(x, 5, z, roof ? Blocks.OBSIDIAN : Blocks.AIR);
            }
        }
        LivingEntity golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 1, 2, 1);
        float before = golem.getHealth();
        FallingStar star = FallingStar.call(helper.getLevel(), null, golem.position(), false, 1);
        for (int i = 0; i < 3 && !star.isRemoved(); i++) {
            star.tickCount++;
            star.tick();
        }
        helper.assertTrue(star.isRemoved(), "it came down");
        float lost = before - golem.getHealth();
        helper.assertTrue(roof || star.target().y < golem.getY() + 1.5, "nothing stands over the arena, it struck " + (star.target().y - golem.getY()) + " up");
        helper.assertTrue(!roof || star.target().y > golem.getY() + 2, "a roof is what it strikes, at " + (star.target().y - golem.getY()));
        golem.discard();
        return lost;
    }

    @GameTest(template = "empty", batch = "noirm_regent_meet")
    public static void aGreatBlowBreaksAFallingStar(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        Vec3 up = player.getEyePosition().add(0, 9, 3);
        FallingStar star = FallingStar.call(helper.getLevel(), null, player.position(), false, 4000);
        star.setPos(up);
        Vec3 look = up.subtract(player.getEyePosition()).normalize();
        helper.assertTrue(FallingStar.meet(player, look.scale(-1), 14, 50f) == 0 && !star.isRemoved(), "not behind your back");
        helper.assertTrue(FallingStar.meet(player, look, 14, 50f) == 1 && star.isRemoved(), "a giant's blow meets it in the air");
        helper.succeed();
    }
}
