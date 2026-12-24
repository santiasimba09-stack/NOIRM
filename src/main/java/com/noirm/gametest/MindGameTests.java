package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.dna.Kama;
import com.noirm.entity.SparringNinja;
import com.noirm.master.MasterPerks;
import com.noirm.mind.MindData;
import com.noirm.mind.MindForm;
import com.noirm.mind.MindWays;
import com.noirm.mind.Mindscape;
import com.noirm.mind.Trial;
import com.noirm.mind.TrialLogic;
import com.noirm.player.ShinobiData;
import com.noirm.science.InnerWorlds;
import com.noirm.science.Science;
import com.noirm.training.Supplementary;
import com.noirm.traits.Perks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The mindscape (docs/WAVE_SCIENCE.md S2, 0.42.0): trials in order, a day's lock, gifts, the dark self, the ways in, the hooks. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MindGameTests {
    private static final String BATCH = "noirm_mind";

    private MindGameTests() {}

    private static ServerPlayer player(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setGameMode(GameType.SURVIVAL);
        ShinobiData data = ProgressGameTests.data(player);
        data.talents().set(List.of());
        MindData.clear(player);
        return player;
    }

    /** The chain opens one door at a time; a lost trial waits until tomorrow. */
    @GameTest(template = "empty", batch = "noirm_mind_chain", timeoutTicks = 100)
    public static void trialsOpenInOrderAndALossWaitsADay(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        long today = Mindscape.today(p.level());
        helper.assertTrue(Mindscape.available(p, Trial.HALL, today), "the hall is open first");
        helper.assertFalse(Mindscape.available(p, Trial.PAST, today), "the past isn't, yet");
        helper.assertFalse(Mindscape.availableTrials(p).contains(Trial.BEAST), "no beast without a beast");
        MindData.setWon(p, Trial.HALL, true);
        helper.assertTrue(Mindscape.available(p, Trial.PAST, today) && !Mindscape.available(p, Trial.HALL, today), "the hall won: the past opens");
        Mindscape.registerTestPlayer(p);
        try {
            helper.assertTrue(Mindscape.enterHere(p, helper.absolutePos(new BlockPos(1, 1, 1))) == Mindscape.Result.OK, "the mind opens");
            helper.assertTrue(Mindscape.startTrial(p, Trial.PAST), "the past begins");
            Mindscape.fail(p, "left");
            Mindscape.Session s = Mindscape.session(p);
            helper.assertTrue(s != null && s.over() && !s.won(), "lost");
            Mindscape.finish(p);
            helper.assertFalse(Mindscape.inSession(p), "awake");
            helper.assertFalse(Mindscape.available(p, Trial.PAST, today), "not again today");
            helper.assertTrue(Mindscape.available(p, Trial.PAST, today + 1), "tomorrow");
        } finally {
            Mindscape.unregisterTestPlayer(p);
            TestKit.clearStrays(helper);
        }
        helper.succeed();
    }

    /** The flooded hall won: Willpower and Control, genjutsu resistance, and the win is kept. */
    @GameTest(template = "empty", batch = "noirm_mind_hall", timeoutTicks = 100)
    public static void winningTheHallGivesWillAndResistance(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        Supplementary.setStat(d, Supplementary.Stat.WILLPOWER, 20f);
        Supplementary.setStat(d, Supplementary.Stat.CONTROL, 20f);
        float before = Perks.genjutsuTakeMultiplier(p);
        Mindscape.registerTestPlayer(p);
        try {
            Mindscape.enterHere(p, helper.absolutePos(new BlockPos(1, 1, 1)));
            Mindscape.startTrial(p, Trial.HALL);
            helper.assertTrue(TrialLogic.gauge(Trial.HALL) == TrialLogic.Gauge.GRIP, "the hall has a grip gauge");
            Mindscape.win(p);
            Mindscape.finish(p);
        } finally {
            Mindscape.unregisterTestPlayer(p);
            TestKit.clearStrays(helper);
        }
        helper.assertTrue(MindData.won(p, Trial.HALL) && MindData.wins(p, Trial.HALL) == 1, "won once");
        helper.assertTrue(Math.abs(Supplementary.stat(d, Supplementary.Stat.WILLPOWER) - (20f + Mindscape.CHAIN_WIL)) < 0.01f, "Willpower up");
        helper.assertTrue(Math.abs(Supplementary.stat(d, Supplementary.Stat.CONTROL) - (20f + Mindscape.CHAIN_CTL)) < 0.01f, "Control up");
        helper.assertTrue(Math.abs(MindData.genjutsuResist(p) - MindData.HALL_RESIST) < 1e-4, "resistance: " + MindData.genjutsuResist(p));
        helper.assertTrue(Perks.genjutsuTakeMultiplier(p) < before - 0.04f, "genjutsu takes less: " + Perks.genjutsuTakeMultiplier(p));
        helper.succeed();
    }

    /** Endured illusions add up to a cap; the hall and the dark self add theirs; everything stops at the total cap. */
    @GameTest(template = "empty", batch = BATCH)
    public static void genjutsuResistanceAddsUpToItsCaps(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        MindData.setEndured(p, MindData.ENDURE_STEP * 2);
        helper.assertTrue(Math.abs(MindData.genjutsuResist(p) - MindData.ENDURE_RESIST * 2) < 1e-4, "two steps endured");
        MindData.setEndured(p, 1_000_000);
        helper.assertTrue(Math.abs(MindData.genjutsuResist(p) - MindData.ENDURE_CAP) < 1e-4, "endurance caps");
        MindData.setWon(p, Trial.HALL, true);
        MindData.setFlag(p, MindData.ACCEPTED, true);
        helper.assertTrue(Math.abs(MindData.genjutsuResist(p) - MindData.RESIST_CAP) < 1e-4, "the total caps: " + MindData.genjutsuResist(p));
        MindData.clear(p);
        helper.assertTrue(MindData.genjutsuResist(p) == 0f && !MindData.won(p, Trial.HALL), "cleared");
        helper.succeed();
    }

    /** Your fear beaten can take a weakness away (a roll); if it stays, the fear comes back tomorrow. */
    @GameTest(template = "empty", batch = "noirm_mind_fear", timeoutTicks = 100)
    public static void beatingYourFearCanTakeAWeakness(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        d.talents().set(List.of("glass_jaw"));
        MindData.setWon(p, Trial.HALL, true);
        MindData.setWon(p, Trial.PAST, true);
        long today = Mindscape.today(p.level());
        helper.assertTrue(Mindscape.available(p, Trial.FEAR, today), "the fear is next");
        Mindscape.registerTestPlayer(p);
        try {
            Mindscape.forceWeaknessRoll = 0.99f; // the roll misses
            Mindscape.enterHere(p, helper.absolutePos(new BlockPos(1, 1, 1)));
            Mindscape.startTrial(p, Trial.FEAR);
            Mindscape.win(p);
            Mindscape.finish(p);
            helper.assertTrue(d.talents().has("glass_jaw"), "the weakness stays");
            helper.assertFalse(Mindscape.available(p, Trial.FEAR, today), "not again today");
            helper.assertTrue(Mindscape.available(p, Trial.FEAR, today + 1), "but tomorrow, while it stays");
            Mindscape.forceWeaknessRoll = 0f; // the roll hits
            Mindscape.enterHere(p, helper.absolutePos(new BlockPos(1, 1, 1)));
            Mindscape.startTrial(p, Trial.FEAR);
            Mindscape.win(p);
            Mindscape.finish(p);
            helper.assertFalse(d.talents().has("glass_jaw"), "the weakness is gone");
            helper.assertFalse(Mindscape.available(p, Trial.FEAR, today + 1), "and the fear with it");
        } finally {
            Mindscape.forceWeaknessRoll = -1f;
            Mindscape.unregisterTestPlayer(p);
            TestKit.clearStrays(helper);
        }
        helper.succeed();
    }

    /** The dark self can't be beaten: a blow heals it and makes it stronger. */
    @GameTest(template = "empty", batch = "noirm_mind_dark", timeoutTicks = 100)
    public static void theDarkSelfFeedsOnBlows(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        Mindscape.registerTestPlayer(p);
        try {
            Mindscape.enterHere(p, helper.absolutePos(new BlockPos(1, 1, 1)));
            Mindscape.startTrial(p, Trial.DARK_SELF);
            Mindscape.spawnNow(p);
            List<SparringNinja> figures = Mindscape.figures(Mindscape.session(p));
            helper.assertTrue(figures.size() == 1, "one figure: " + figures.size());
            SparringNinja dark = figures.get(0);
            helper.assertTrue(MindForm.of(dark.mindForm()) == MindForm.DARK && dark.isSimCopy(), "your dark self, a mind figure");
            float tai = dark.combatTaijutsu();
            dark.hurt(p.damageSources().playerAttack(p), 6f);
            helper.assertTrue(dark.isAlive() && dark.getHealth() >= dark.getMaxHealth() - 0.01f, "it heals at once");
            helper.assertTrue(dark.combatTaijutsu() > tai, "and grows stronger");
            dark.hurt(p.damageSources().playerAttack(p), 10000f);
            helper.assertTrue(dark.isAlive(), "it can't be killed");
            helper.assertFalse(Mindscape.session(p).over(), "the trial goes on");
        } finally {
            Mindscape.unregisterTestPlayer(p);
            TestKit.clearStrays(helper);
        }
        helper.succeed();
    }

    /** Staying by the dark self, sneaking, without striking, wins it: accepted. */
    @GameTest(template = "empty", batch = "noirm_mind_accept", timeoutTicks = 100)
    public static void acceptingTheDarkSelfWins(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        Mindscape.registerTestPlayer(p);
        try {
            Mindscape.enterHere(p, p.blockPosition());
            Mindscape.startTrial(p, Trial.DARK_SELF);
            Mindscape.spawnNow(p);
            SparringNinja dark = Mindscape.figures(Mindscape.session(p)).get(0);
            dark.setNoAi(true);
            dark.moveTo(p.getX() + 2, p.getY(), p.getZ());
            p.setShiftKeyDown(true);
            for (int i = 0; i < 260 && !Mindscape.session(p).over(); i++) {
                Mindscape.tick(p);
            }
            Mindscape.Session s = Mindscape.session(p);
            helper.assertTrue(s != null && s.over() && s.won(), "accepted: " + (s == null ? "no session" : s.meter() + " " + s.why()));
            Mindscape.finish(p);
            helper.assertTrue(MindData.flag(p, MindData.ACCEPTED), "the dark self is part of you now");
        } finally {
            p.setShiftKeyDown(false);
            Mindscape.unregisterTestPlayer(p);
            TestKit.clearStrays(helper);
        }
        helper.succeed();
    }

    /** Nobody dies in their own mind: a lethal blow only ends the trial. */
    @GameTest(template = "empty", batch = "noirm_mind_fall", timeoutTicks = 100)
    public static void aLethalBlowInYourMindOnlyEndsTheTrial(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        Mindscape.registerTestPlayer(p);
        try {
            Mindscape.enterHere(p, helper.absolutePos(new BlockPos(1, 1, 1)));
            Mindscape.startTrial(p, Trial.RIVAL);
            p.setHealth(3f);
            float left = ForgeHooks.onLivingDamage(p, helper.getLevel().damageSources().generic(), 1000f);
            helper.assertTrue(left <= 0f && p.isAlive(), "the blow is stopped");
            Mindscape.Session s = Mindscape.session(p);
            helper.assertTrue(s != null && s.over() && !s.won() && "fallen".equals(s.why()), "the trial ends: fallen");
            helper.assertTrue(MindData.lastDay(p, Trial.RIVAL) == Mindscape.today(p.level()), "the rival waits until tomorrow");
        } finally {
            Mindscape.unregisterTestPlayer(p);
            TestKit.clearStrays(helper);
        }
        helper.succeed();
    }

    /** The door opens after 3 minutes alone, 45 s with Taiko's way, 15 s by falling water, 5 s with his seal. */
    @GameTest(template = "empty", batch = "noirm_mind_falls", timeoutTicks = 100)
    public static void theDoorOpensFasterByFallingWaterAndWithTheSeal(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        ServerLevel level = helper.getLevel();
        BlockPos at = p.blockPosition();
        // the tests stand underground in a real world: whatever water runs there by itself is not this test's
        for (BlockPos p2 : BlockPos.betweenClosed(at.offset(-MindWays.FALLS_REACH - 1, -2, -MindWays.FALLS_REACH - 1), at.offset(MindWays.FALLS_REACH + 1, 9, MindWays.FALLS_REACH + 1))) {
            if (!level.getFluidState(p2).isEmpty()) {
                level.setBlock(p2, Blocks.STONE.defaultBlockState(), 2);
            }
        }
        helper.assertFalse(MindWays.nearFalls(level, at), "no falls here");
        helper.assertTrue(MindWays.doorSeconds(p, d, false) == MindWays.ALONE_SECONDS, "alone: 3 minutes");
        BlockPos col = at.offset(2, 0, 0);
        try {
            level.setBlock(col.above(6), Blocks.WATER.defaultBlockState(), 2);
            for (int y = 0; y < 6; y++) {
                level.setBlock(col.above(y), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 8), 2);
            }
            helper.assertTrue(MindWays.nearFalls(level, at), "a waterfall beside you");
            helper.assertTrue(MindWays.doorSeconds(p, d, true) == MindWays.FALLS_SECONDS, "by the falls: 15 s");
            MindData.setFlag(p, MindData.SEAL, true);
            helper.assertTrue(MindWays.doorSeconds(p, d, false) == MindWays.SEAL_SECONDS, "with the seal: 5 s anywhere");
        } finally {
            for (int y = 0; y <= 8; y++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        level.setBlock(col.offset(dx, y, dz), Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
        helper.succeed();
    }

    /** The inhabitants' gifts: Kāma grows slower, a beast's tail more holds; Taiko knows his lessons. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theInhabitantsGiftsReachTheirSystems(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        d.dna().setKama(0f);
        Kama.feed(p, d, 10f);
        float plain = d.dna().kama();
        d.dna().setKama(0f);
        MindData.setFlag(p, MindData.KAMA_RESOLVE, true);
        Kama.feed(p, d, 10f);
        helper.assertTrue(Math.abs(d.dna().kama() - plain * MindWays.KAMA_RESOLVE_FACTOR) < 0.01f, "Kāma grows slower: " + d.dna().kama());
        d.dna().setKama(0f);
        helper.assertTrue(MindWays.extraTails(p, d) == 0, "no extra tails yet");
        MindData.setFlag(p, MindData.BEAST_CONTROL, true);
        helper.assertTrue(MindWays.extraTails(p, d) == 1, "the beast's tug-of-war won: one more tail");
        helper.assertTrue(com.noirm.master.MasterData.get(Noirm.id("taiko")) != null, "Taiko is a master");
        var taiko = com.noirm.master.MasterData.get(Noirm.id("taiko"));
        for (var lesson : taiko.lessons()) {
            helper.assertTrue(MasterPerks.known(lesson), "Taiko's lesson is known: " + lesson.id());
        }
        helper.succeed();
    }

    /** The mindscape is its own dimension, and its hall raises a door for each open trial. */
    @GameTest(template = "empty", batch = "noirm_mind_dim", timeoutTicks = 200)
    public static void theMindscapeHasAHallWithDoors(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ServerLevel mind = InnerWorlds.level(helper.getLevel().getServer(), InnerWorlds.MINDSCAPE);
        helper.assertTrue(mind != null && InnerWorlds.inner(mind), "the mindscape dimension exists, an inner world");
        BlockPos origin = new BlockPos(900 * Mindscape.SLOT_SPACING, Mindscape.HALL_Y, 0);
        Mindscape.Session s = Mindscape.hallForTest(mind, origin, p, List.of(Trial.HALL, Trial.BEAST));
        try {
            helper.assertTrue(s.doors().size() == 2, "two doors: " + s.doors().size());
            BlockPos door = s.doors().get(Trial.HALL);
            helper.assertTrue(Mindscape.doorAt(s, Vec3.atBottomCenterOf(door)) == Trial.HALL, "walk into the hall's door");
            helper.assertTrue(Mindscape.doorAt(s, Vec3.atBottomCenterOf(origin)) == null, "the middle of the hall is no door");
            helper.assertFalse(mind.getBlockState(origin.below()).isAir(), "a floor to stand on");
        } finally {
            Mindscape.closeHallForTest(s);
        }
        helper.succeed();
    }

    /** A mind seal scroll is a rare item that stacks to 16. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theMindSealScrollIsAnItem(GameTestHelper helper) {
        var stack = new net.minecraft.world.item.ItemStack(Science.MIND_SEAL_SCROLL.get());
        helper.assertTrue(stack.getMaxStackSize() == 16 && stack.getItem() instanceof com.noirm.mind.MindSealItem, "a scroll");
        helper.succeed();
    }

    /**
     * Waking never leaves you in the ground: a way back below the world or inside a solid block lands on the surface,
     * an open spot stays as it was. And a far origin start reads the real ground, not an unloaded chunk's bottom (the
     * bug that dropped players through the bedrock after waking).
     */
    @GameTest(template = "empty", batch = BATCH + "_landing", timeoutTicks = 200)
    public static void wakingNeverLeavesYouInTheGround(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos stone = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos open = helper.absolutePos(new BlockPos(1, 3, 2));
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.STONE);
        helper.setBlock(new BlockPos(1, 3, 2), Blocks.AIR);
        double inStone = InnerWorlds.safeY(level, stone.getX() + 0.5, stone.getY() + 0.1, stone.getZ() + 0.5);
        helper.assertTrue(inStone > stone.getY() + 0.1, "out of the stone: " + inStone);
        double below = InnerWorlds.safeY(level, open.getX() + 0.5, level.getMinBuildHeight() - 20, open.getZ() + 0.5);
        helper.assertTrue(below > level.getMinBuildHeight() + 1, "up from below the world: " + below);
        double air = InnerWorlds.safeY(level, open.getX() + 0.5, open.getY() + 0.25, open.getZ() + 0.5);
        helper.assertTrue(air == open.getY() + 0.25, "an open spot stays: " + air);
        BlockPos far = new BlockPos(stone.getX() + 2400, 0, stone.getZ() - 2400);
        int ground = com.noirm.living.origin.Places.ground(level, far).getY();
        helper.assertTrue(ground > level.getMinBuildHeight() + 8, "a far start is on the ground: " + ground);
        helper.succeed();
    }
}
