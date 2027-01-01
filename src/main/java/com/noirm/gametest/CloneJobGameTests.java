package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.clone.CloneJob;
import com.noirm.clone.CloneOrders;
import com.noirm.clone.CloneWork;
import com.noirm.entity.ShadowClone;
import com.noirm.jutsu.JutsuBehaviors;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuData;
import com.noirm.player.ShinobiData;
import com.noirm.senjutsu.Sage;
import com.noirm.training.CloneTraining;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Shadow clones with a job (docs/WAVE_CLONES.md): they do it, and what they learnt is their owner's when they go. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CloneJobGameTests {
    private static final String BATCH = "noirm_clone_job";
    private static final ResourceLocation RASENGAN = Noirm.id("universal/rasengan");

    private CloneJobGameTests() {}

    /** Two clones spar: they stand face to face, learn taijutsu, and it comes home with the price of a tired mind. */
    @GameTest(template = "empty", batch = BATCH + "_spar", timeoutTicks = 400)
    public static void clonesSparAndYouLearnFromIt(GameTestHelper helper) {
        Player player = owner(helper);
        ShinobiData data = data(player);
        List<ShadowClone> clones = make(helper, player);
        helper.assertTrue(CloneOrders.give(player, clones, new CloneJob.Order(CloneJob.TAIJUTSU, "")) == 2, "both listen");
        helper.assertTrue(clones.stream().allMatch(c -> c.life() >= CloneWork.LIFE), "work holds them together longer");
        helper.assertTrue(clones.get(0).shownJob() != null, "and their owner sees what they do");
        helper.runAfterDelay(200, () -> {
            clones.forEach(c -> helper.assertTrue(c.isAlive() && c.memories().work("taijutsu") > 0f, "it learns: " + c.memories().work("taijutsu")));
            helper.assertTrue(clones.get(0).distanceTo(clones.get(1)) < 2.5f, "face to face: " + clones.get(0).distanceTo(clones.get(1)));
            clones.forEach(c -> c.memories().add("taijutsu", 30f));
            float before = tai(data);
            clones.forEach(ShadowClone::dispel);
            helper.assertTrue(tai(data) > before, "it is yours now");
            helper.assertTrue(CloneTraining.fatigue(player) > 2 * CloneTraining.FATIGUE_PER_CLONE, "and tires the mind: " + CloneTraining.fatigue(player));
            done(helper);
        });
    }

    /** One jutsu, a nature, and nature energy: each comes back to the right place. */
    @GameTest(template = "empty", batch = BATCH + "_craft", timeoutTicks = 400)
    public static void craftNatureAndStillnessComeBack(GameTestHelper helper) {
        Player player = owner(helper);
        ShinobiData data = data(player);
        data.jutsu().learn(RASENGAN, false);
        List<ShadowClone> clones = make(helper, player);
        List<Nature> learnable = CloneOrders.learnable(data);
        helper.assertFalse(learnable.isEmpty(), "there is a nature to learn");
        Nature nature = learnable.get(0);
        ShadowClone one = clones.get(0), two = clones.get(1);
        helper.assertFalse(CloneOrders.can(data, new CloneJob.Order(CloneJob.JUTSU, "noirm:katon/no_such_thing")), "not a jutsu you don't know");
        helper.assertTrue(CloneOrders.give(player, List.of(one), new CloneJob.Order(CloneJob.JUTSU, RASENGAN.toString())) == 1, "practise");
        helper.assertTrue(CloneOrders.give(player, List.of(two), new CloneJob.Order(CloneJob.NATURE, nature.getSerializedName())) == 1, "drill");
        helper.runAfterDelay(160, () -> {
            helper.assertTrue(one.memories().practice(RASENGAN) > 0f, "the Rasengan: " + one.memories().practice(RASENGAN));
            helper.assertTrue(two.memories().drilled(nature) > 0f, "the nature: " + two.memories().drilled(nature));
            one.memories().practised(RASENGAN, 12f);
            int casts = data.jutsu().xp(RASENGAN);
            one.dispel();
            helper.assertTrue(data.jutsu().xp(RASENGAN) >= casts + 12, "twelve times more: " + data.jutsu().xp(RASENGAN));
            CloneOrders.give(player, List.of(two), new CloneJob.Order(CloneJob.SENJUTSU, ""));
            two.memories().gathered(500f, 500f);
            float drilled = data.natureTraining().progress(nature);
            two.dispel();
            helper.assertTrue(data.natureTraining().progress(nature) > drilled, "the nature comes back");
            helper.assertTrue(data.senjutsu().natureEnergy() > 0f && data.senjutsu().natureEnergy() <= Sage.meditationCap(data) + 0.01f,
                    "nature energy, never more than the body can take: " + data.senjutsu().natureEnergy());
            done(helper);
        });
    }

    /** What the last ones did, the next ones do. And what a clone knows isn't lost when its land goes to sleep. */
    @GameTest(template = "empty", batch = BATCH + "_plan", timeoutTicks = 200)
    public static void theNextOnesKnowWhatToDo(GameTestHelper helper) {
        Player player = owner(helper);
        ShinobiData data = data(player);
        CloneOrders.setPlan(data, List.of(new CloneJob.Order(CloneJob.CONTROL, ""), new CloneJob.Order(CloneJob.GUARD, "")));
        ShinobiData read = new ShinobiData();
        read.load(data.save());
        helper.assertTrue(CloneOrders.plan(read).size() == 2, "the plan is saved");
        List<ShadowClone> clones = make(helper, player);
        helper.assertTrue(clones.stream().anyMatch(c -> c.work().job() == CloneJob.CONTROL) && clones.stream().anyMatch(c -> c.work().job() == CloneJob.GUARD),
                "one each: " + clones.stream().map(c -> c.work().job()).toList());
        float before = tai(data);
        clones.get(0).memories().add("taijutsu", 40f);
        clones.get(0).remove(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK);
        helper.assertTrue(tai(data) > before, "it came home before its land went to sleep");
        ShadowClone two = clones.get(1);
        for (int i = 0; i < 400 && two.isAlive(); i++) {
            two.spend(0.01f);
        }
        helper.assertFalse(two.spend(0.01f), "work uses up its chakra");
        done(helper);
    }

    private static float tai(ShinobiData data) {
        return data.training().xp(com.noirm.training.TrainingSystem.Stat.TAIJUTSU) + data.getTaijutsu() * 1000;
    }

    private static ShinobiData data(Player player) {
        return com.noirm.player.ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static Player owner(GameTestHelper helper) {
        TestKit.openFloor(helper, -4, -4, 6, 8, 4); // room for the group
        Player player = helper.makeMockPlayer();
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z);
        ShinobiData data = data(player);
        com.noirm.clan.ClanSystem.assign(player, data, TestClans.PLAIN);
        data.talents().set(List.of());
        com.noirm.training.TrainingSystem.applyReserves(data);
        data.setChakra(data.getMaxChakra());
        CloneTraining.setFatigue(player, 0f);
        return player;
    }

    private static List<ShadowClone> make(GameTestHelper helper, Player player) {
        ResourceLocation id = Noirm.id("universal/shadow_clone");
        var def = JutsuData.get(id);
        JutsuBehaviors.get(def.behavior()).cast(new JutsuContext(player, id, def, JutsuCaster.power(player, id, def), 1f));
        AABB area = new AABB(helper.absolutePos(new BlockPos(1, 1, 1))).inflate(8);
        List<ShadowClone> clones = helper.getLevel().getEntitiesOfClass(ShadowClone.class, area, c -> c.isOwnedBy(player) && c.isAlive());
        helper.assertTrue(clones.size() == 2, "two clones, found " + clones.size());
        return clones;
    }

    private static void done(GameTestHelper helper) {
        AABB area = new AABB(helper.absolutePos(new BlockPos(1, 1, 1))).inflate(12);
        helper.getLevel().getEntitiesOfClass(ShadowClone.class, area).forEach(ShadowClone::discard);
        helper.succeed();
    }
}
