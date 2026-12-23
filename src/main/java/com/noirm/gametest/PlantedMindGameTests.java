package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.biju.BeastRide;
import com.noirm.clan.ClanSystem;
import com.noirm.clanlife.MaskedMan;
import com.noirm.dojutsu.MangekyoTransplant.EyeInfo;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.EyeCrow;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TailedBeast;
import com.noirm.genjutsu.GenjutsuMinds;
import com.noirm.genjutsu.MindControl;
import com.noirm.genjutsu.PlantedThought;
import com.noirm.jutsu.JutsuBook;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Thoughts that aren't yours, a crow with an eye, a beast that carries you, and the man in the mask (docs/WAVE_BOTH_EYES.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PlantedMindGameTests {
    private PlantedMindGameTests() {}

    private static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static ServerPlayer player(GameTestHelper helper, double x, double z) {
        ServerPlayer player = ProgressGameTests.player(helper);
        Vec3 at = helper.absoluteVec(new Vec3(x, 1, z));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        ClanSystem.assign(player, data(player), TestClans.SHARINGAN);
        return player;
    }

    private static SparringNinja ninja(GameTestHelper helper, double x, double z) {
        SparringNinja n = NoirmEntities.SPARRING_NINJA.get().create(helper.getLevel());
        Vec3 at = helper.absoluteVec(new Vec3(x, 1, z));
        n.moveTo(at.x, at.y, at.z, 180, 0);
        TestKit.steady(n);
        helper.getLevel().addFreshEntity(n);
        return n;
    }

    @GameTest(template = "empty", batch = "noirm_planted_mercy")
    public static void aPlantedThoughtStaysYourHand(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = player(helper, 0.5, 0.5);
        SparringNinja one = ninja(helper, 1.5, 1.5);
        float full = one.getHealth();
        PlantedThought.plant(player, one, PlantedThought.Rule.MERCY, null);
        helper.assertTrue(PlantedThought.spares(player, one), "nobody hurts whoever planted it");
        one.hurt(player.damageSources().playerAttack(player), 6f);
        helper.assertTrue(one.getHealth() == full && PlantedThought.times(player) == 1, "the blow never lands, and it counts");
        PlantedThought.lift(player, true);
        helper.assertTrue(PlantedThought.rule(player) == null && !PlantedThought.spares(player, one), "a week later it's gone");
        one.hurt(player.damageSources().playerAttack(player), 6f);
        helper.assertTrue(one.getHealth() < full, "and the hand is free again");
        one.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_planted_forget")
    public static void aForgottenJutsuComesBackWhole(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = player(helper, 0.5, 0.5);
        SparringNinja one = ninja(helper, 1.5, 1.5);
        JutsuBook book = data(player).jutsu();
        ResourceLocation id = Noirm.id("great_fireball");
        book.learn(id, true);
        book.equip(1, id);
        book.addXp(id, 40);
        int xp = book.xp(id);
        helper.assertTrue(PlantedThought.forgettable(player).contains(id), "a jutsu at hand can be taken");
        PlantedThought.plant(player, one, PlantedThought.Rule.FORGET, id);
        helper.assertTrue(!book.knows(id) && book.slot(1) == null, "it was never there");
        PlantedThought.lift(player, false);
        helper.assertTrue(book.knows(id) && id.equals(book.slot(1)) && book.xp(id) == xp && book.isCopied(id), "it comes back as it was, in its place");
        one.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_eye_crow", timeoutTicks = 200)
    public static void aCrowLooksWhenYouAreAboutToFall(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = player(helper, 0.5, 0.5);
        SparringNinja foe = ninja(helper, 2.5, 2.5);
        foe.setNoAi(true);
        EyeCrow crow = EyeCrow.fly(player, EyeInfo.sharingan(3, "x"), null);
        helper.assertTrue(crow != null && EyeCrow.has(player), "a crow came for the eye");
        crow.testOwner = player;
        player.setLastHurtByMob(foe);
        helper.assertTrue(crow.foe(helper.getLevel(), player) == null, "you are fine: it only watches");
        player.setHealth(player.getMaxHealth() * 0.2f);
        player.setLastHurtByMob(foe);
        helper.assertTrue(crow.foe(helper.getLevel(), player) == foe, "now it looks at whoever did that");
        crow.look(helper.getLevel(), player, foe);
        helper.assertTrue(GenjutsuMinds.inScene(foe) && crow.eyeRests(), "they are in the crows' dream, and the eye rests");
        crow.hurt(helper.getLevel().damageSources().playerAttack(player), 50f);
        helper.assertTrue(crow.isAlive(), "you can't hurt your own");
        crow.hurt(helper.getLevel().damageSources().generic(), 500f);
        List<ItemEntity> eyes = helper.getLevel().getEntitiesOfClass(ItemEntity.class, crow.getBoundingBox().inflate(4), i -> EyeInfo.of(i.getItem()) != null);
        helper.assertTrue(!crow.isAlive() && eyes.size() == 1, "when it dies the eye drops");
        eyes.forEach(ItemEntity::discard);
        GenjutsuMinds.release(foe, false);
        foe.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_beast_ride", timeoutTicks = 200)
    public static void aHeldBeastCarriesAndStrikesForYou(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = player(helper, 0.5, 0.5);
        for (int i = 0; i < 3; i++) {
            Sharingan.advance(player, data(player), "x");
        }
        TailedBeast beast = NoirmEntities.TAILED_BEAST.get().create(helper.getLevel());
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        beast.moveTo(at.x, at.y, at.z, 0, 0);
        beast.setTails(2);
        helper.getLevel().addFreshEntity(beast);
        helper.assertFalse(BeastRide.mount(player, beast), "a free beast carries nobody");
        MindControl.take(player, beast, 24000, 5f, MindControl.Order.FIGHT);
        helper.assertTrue(com.noirm.genjutsu.Gaze.choose(player, beast, "ride") && BeastRide.rider(beast) == player && MindControl.order(beast) == MindControl.Order.FOLLOW, "one you hold does");
        helper.assertTrue(BeastRide.crown(beast).y > beast.getY() + beast.getBbHeight() * 0.7, "you stand on its head");
        float full = player.getHealth();
        player.hurt(beast.damageSources().mobAttack(beast), 5f);
        helper.assertTrue(player.getHealth() == full, "its own claws pass its rider by");
        BeastRide.order(player, BeastRide.CLAW);
        helper.assertTrue(com.noirm.combat.CombatStates.get(beast).phase() != com.noirm.combat.CombatPhase.IDLE, "it strikes when you do");
        player.stopRiding();
        helper.assertTrue(BeastRide.rider(beast) == null, "and you can get down");
        MindControl.free(beast, false);
        beast.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_masked_man", timeoutTicks = 400)
    public static void theMaskedManLeavesWhenHeIsBeaten(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = player(helper, 0.5, 0.5);
        MaskedMan.Attack a = MaskedMan.begin(helper.getLevel(), player.blockPosition(), player, 2, 14);
        helper.assertTrue(a != null && a.beast.isAlive() && a.mask.getVehicle() == a.beast, "he comes riding");
        helper.assertTrue(a.mask.getUUID().equals(MindControl.holder(a.beast)), "his eye holds it");
        a.mask.setNoAi(true);
        a.beast.setNoAi(true);
        player.setLastHurtMob(a.mask);
        a.mask.setHealth(a.mask.getMaxHealth() * 0.4f);
        a.beast.setHealth(a.beast.getMaxHealth() * 0.3f);
        a.mask.setLastHurtByMob(player);
        MaskedMan.tick(helper.getLevel(), a, List.of(player));
        helper.assertTrue(a.mask.isRemoved() && MindControl.holder(a.beast) == null, "at half his strength he is gone, and the beast is free");
        for (int i = 0; i < 110 && MaskedMan.attack() != null; i++) {
            MaskedMan.tick(helper.getLevel(), a, List.of(player));
        }
        MaskedMan data = MaskedMan.of(helper.getLevel());
        helper.assertTrue(MaskedMan.attack() == null && data.stage() == MaskedMan.Stage.DONE && data.won(), "the village stands");
        helper.assertTrue(a.beast.isSubdued(), "hurt that badly the beast sinks down, ready to be sealed");
        data.undo();
        helper.assertTrue(data.stage() == MaskedMan.Stage.NOT_YET, "the command takes it back");
        a.beast.discard();
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(player.blockPosition()).inflate(30)).forEach(ItemEntity::discard);
        helper.succeed();
    }
}
