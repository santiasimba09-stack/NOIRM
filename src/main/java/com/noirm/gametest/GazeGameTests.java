package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.clan.ClanSystem;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.EyeSkill;
import com.noirm.dojutsu.Glimpse;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.genjutsu.BorrowedBody;
import com.noirm.genjutsu.EyeDuel;
import com.noirm.genjutsu.Gaze;
import com.noirm.genjutsu.GazePackets;
import com.noirm.genjutsu.GazePower;
import com.noirm.genjutsu.GenjutsuMinds;
import com.noirm.genjutsu.MindControl;
import com.noirm.genjutsu.Suggestion;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Genjutsu by the eyes, the gaze wheel, held minds, the duel and looking ahead (docs/WAVE_BOTH_EYES.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GazeGameTests {
    private GazeGameTests() {}

    @GameTest(template = "empty", batch = "noirm_gaze_contact")
    public static void eyesMustMeet(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 3);
        SparringNinja ninja = ninja(helper);
        look(player, ninja);
        look(ninja, player);
        helper.assertTrue(GazePower.contact(player, ninja) == GazePower.Contact.MET, "face to face");
        turn(ninja, ninja.getYRot() + 180);
        helper.assertTrue(GazePower.contact(player, ninja) == GazePower.Contact.AWAY, "not at someone's back");
        ServerPlayer victim = uchiha(helper, 0);
        victim.moveTo(player.getX(), player.getY(), player.getZ() + 3, 180, 55);
        turn(victim, 180);
        helper.assertTrue(GazePower.contact(player, victim) == GazePower.Contact.AT_FEET, "a player who watches your feet is safe");
        victim.setXRot(0);
        helper.assertTrue(GazePower.contact(player, victim) == GazePower.Contact.MET, "one who looks up isn't");
        helper.assertTrue(GazePower.holdTicks(1f) == GazePower.EQUAL_TICKS && GazePower.holdTicks(2f) > 24000 && GazePower.holdTicks(9f) == GazePower.YEARS,
                "seconds for an equal, days for the weak, years at the top");
        discard(ninja, player, victim);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gaze_mind")
    public static void aHeldMindFightsForYou(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 3);
        SparringNinja ninja = ninja(helper), other = ninja(helper);
        ninja.setTarget(player);
        MindControl.take(player, ninja, 2000, 2f, MindControl.Order.FIGHT);
        helper.assertTrue(MindControl.isHeld(ninja) && Crew.sameSide(player, ninja) && ninja.getTarget() == null, "on your side now");
        ninja.setTarget(player);
        helper.assertTrue(ninja.getTarget() == null, "and it can't turn on you");
        ninja.setTarget(other);
        helper.assertTrue(ninja.getTarget() == other, "but on others it can");
        MindControl.order(ninja, MindControl.Order.STAY);
        ninja.setTarget(other);
        helper.assertTrue(ninja.getTarget() == null, "told to stay, it leaves them be");
        helper.assertTrue(ninja.getPersistentData().contains("NoirmHeldMind"), "written on the ninja, so a restart keeps it");
        helper.assertTrue(MindControl.heldBy(player).size() == 1 && MindControl.room(player) >= MindControl.BASE, "counted");
        MindControl.free(ninja, true);
        helper.assertTrue(!MindControl.isHeld(ninja) && !Crew.sameSide(player, ninja), "free again");
        discard(ninja, other, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gaze_whisper")
    public static void whispersWorkOnVillagers(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 3);
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, 1.5f, 1f, 2.5f);
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FARMER));
        look(player, villager);
        look(villager, player);
        data(player).setMaxChakra(5000);
        List<Gaze.Choice> choices = Gaze.choices(player, villager);
        helper.assertTrue(choices.stream().anyMatch(c -> c.key().equals("give")) && choices.stream().anyMatch(c -> c.key().equals("take")), "the wheel offers it all: " + choices);
        int before = player.getInventory().items.stream().mapToInt(net.minecraft.world.item.ItemStack::getCount).sum();
        int[] tries = {0};
        helper.onEachTick(() -> {
            data(player).setChakra(5000);
            look(villager, player);
            if (++tries[0] % 32 != 1) {
                return;
            }
            Gaze.choose(player, villager, "give");
            if (player.getInventory().items.stream().mapToInt(net.minecraft.world.item.ItemStack::getCount).sum() > before) {
                helper.assertTrue(villager.getOffers().stream().anyMatch(o -> o.getUses() > 0), "out of its own stock");
                discard(villager, player);
                helper.succeed();
            }
        });
    }

    @GameTest(template = "empty", batch = "noirm_gaze_answer")
    public static void anHonestAnswerKnowsThings(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 3);
        SparringNinja ninja = ninja(helper);
        helper.assertTrue(Suggestion.truths(player, ninja).size() >= 2, "its strength and its natures at least");
        helper.assertTrue(Suggestion.way(net.minecraft.core.BlockPos.ZERO, new net.minecraft.core.BlockPos(0, 0, -10)).getString().equals(
                net.minecraft.network.chat.Component.translatable("way.noirm.north").getString()), "and it can point north");
        helper.assertTrue(Suggestion.way(net.minecraft.core.BlockPos.ZERO, new net.minecraft.core.BlockPos(10, 0, 0)).getString().equals(
                net.minecraft.network.chat.Component.translatable("way.noirm.east").getString()), "and east");
        discard(ninja, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gaze_duel", timeoutTicks = 400)
    public static void twoOpenSharinganLock(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 3);
        SparringNinja foe = ninja(helper);
        foe.setSharinganStage(2);
        look(player, foe);
        look(foe, player);
        helper.assertTrue(EyeDuel.would(player, foe), "two open Sharingan meet");
        EyeDuel.begin(player, foe, Sharingan.GENJUTSU);
        helper.assertTrue(EyeDuel.isDuelling(player) && EyeDuel.isDuelling(foe) && CombatSystem.isStaggered(foe), "neither can look away");
        helper.onEachTick(() -> {
            for (int i = 0; i < EyeDuel.ELITE_BEATS; i++) {
                EyeDuel.beat(player, i, 0); // (only counts near its own time)
            }
            if (!EyeDuel.isDuelling(player)) {
                helper.assertTrue(GenjutsuMinds.inScene(foe) && !GenjutsuMinds.inScene(player), "every ring met: the foe is the one who falls");
                GenjutsuMinds.release(foe, false);
                discard(foe, player);
                helper.succeed();
            }
        });
    }

    @GameTest(template = "empty", batch = "noirm_gaze_wrong", timeoutTicks = 200)
    public static void whatIsWrongWakesYou(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 0);
        Zombie caster = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2.5f, 1f, 2.5f);
        GenjutsuMinds.enterScene(caster, player, Noirm.id("falling_petals"), 190, null);
        Vec3 wrong = GenjutsuMinds.wrongIn(player);
        helper.assertTrue(wrong != null, "there is something to find");
        int[] age = {0};
        helper.onEachTick(() -> {
            if (++age[0] > 20 && age[0] < 26) {
                helper.assertTrue(GenjutsuMinds.inScene(player), "looking elsewhere doesn't help");
            } else if (age[0] >= 26) {
                player.lookAt(EntityAnchorArgument.Anchor.EYES, wrong);
                if (!GenjutsuMinds.inScene(player)) {
                    helper.assertTrue(age[0] < 100, "well before its time was up");
                    discard(caster, player);
                    helper.succeed();
                }
            }
        });
    }

    @GameTest(template = "empty", batch = "noirm_gaze_glimpse", timeoutTicks = 200)
    public static void aGlimpseTakesItAllBack(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 3);
        ShinobiData data = data(player);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1.5f, 1f, 2.5f);
        helper.assertFalse(Glimpse.why(player).isEmpty(), "it has to be learned");
        data.eyes().growth().learn(EyeSkill.GLIMPSE);
        data.setMaxChakra(500);
        data.setChakra(500);
        helper.assertTrue(Glimpse.why(player).isEmpty() && Glimpse.look(player), "then you can look: " + Glimpse.why(player));
        Vec3 stood = zombie.position();
        float health = zombie.getHealth();
        zombie.moveTo(stood.x + 1, stood.y, stood.z - 1);
        zombie.hurt(helper.getLevel().damageSources().playerAttack(player), 500f);
        helper.assertTrue(zombie.isAlive(), "nothing dies in a vision");
        data.setChakra(10);
        Glimpse.wake(player, false);
        helper.assertTrue(zombie.position().distanceTo(stood) < 0.01 && zombie.getHealth() == health, "the zombie is back, whole");
        helper.assertTrue(data.getChakra() > 400, "and so is what you spent: " + data.getChakra());
        helper.assertFalse(Glimpse.why(player).isEmpty(), "the eyes must rest");
        discard(zombie, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gaze_body", timeoutTicks = 100)
    public static void aBorrowedBodyGoesWhereYouLook(GameTestHelper helper) {
        ServerPlayer player = uchiha(helper, 3);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new Vec3(1.5, 1, 0.5));
        MindControl.take(player, zombie, 5000, 3f, MindControl.Order.STAY);
        BorrowedBody.enter(player, zombie);
        helper.assertTrue(BorrowedBody.bodyOf(player) == zombie, "inside it");
        double from = zombie.getZ();
        helper.onEachTick(() -> {
            drive(player, new GazePackets.Drive(1, 0, false, 0, 0, (byte) 0)); // yaw 0 is south
            if (zombie.getZ() > from + 0.7) {
                drive(player, new GazePackets.Drive(0, 0, false, 0, 0, (byte) 3));
                helper.assertTrue(BorrowedBody.bodyOf(player) == null, "and out again");
                discard(zombie, player);
                helper.succeed();
            }
        });
    }

    private static void drive(ServerPlayer player, GazePackets.Drive input) {
        BorrowedBody.drive(player, input);
    }

    @GameTest(template = "empty", batch = "noirm_gaze_packets")
    public static void theGazePacketsSurviveTheWire(GameTestHelper helper) {
        GazePackets.Offer offer = new GazePackets.Offer(-1, 3, 2, 6, List.of(new Gaze.Choice("glimpse", -1, "gaze.noirm.why.rest"), new Gaze.Choice("take", 55, "")));
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        offer.encode(buf);
        helper.assertTrue(offer.equals(GazePackets.Offer.decode(buf)) && buf.readableBytes() == 0, "the wheel's offer");
        helper.succeed();
    }

    // ---------------------------------------------------------------- helpers

    private static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static ServerPlayer uchiha(GameTestHelper helper, int tomoe) {
        TestKit.floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        Vec3 pos = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        ClanSystem.assign(player, data(player), TestClans.SHARINGAN);
        for (int i = 0; i < tomoe; i++) {
            Sharingan.advance(player, data(player), "x");
        }
        data(player).eyes().growth().setKnowsKey(true);
        data(player).eyes().setActive(tomoe > 0);
        return player;
    }

    private static SparringNinja ninja(GameTestHelper helper) {
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 2.5f);
        ninja.joinClan(TestClans.PLAIN);
        return ninja;
    }

    private static void look(LivingEntity who, LivingEntity at) {
        who.lookAt(EntityAnchorArgument.Anchor.EYES, at.getEyePosition());
        turn(who, who.getYRot());
    }

    private static void turn(LivingEntity who, float yaw) {
        who.setYRot(yaw);
        who.setYHeadRot(yaw);
        who.setYBodyRot(yaw);
    }

    private static void discard(LivingEntity... all) {
        for (LivingEntity e : all) {
            e.discard();
        }
    }
}
