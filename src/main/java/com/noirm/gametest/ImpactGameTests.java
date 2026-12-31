package com.noirm.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.noirm.Noirm;
import com.noirm.impact.Impact;
import com.noirm.impact.ImpactPackets;
import com.noirm.impact.PowerMoments;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.world.Destruction;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * Hits that land (docs/WAVE_UNIQUE_RUNS.md, wave 2): the impact weight, the extra hit stop, the finisher frame, the
 * crater and its cooldown, the power moments (the first time, the flinch, every form named and coloured), the mode
 * JSONs' moments, and the packets. The camera, sky and shader parts are client-only (checked in the client smoke run).
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ImpactGameTests {
    private ImpactGameTests() {}

    private static FakePlayer player(GameTestHelper helper) {
        TestKit.floor(helper);
        FakePlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "impact_tester"));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0f, 0f);
        return p;
    }

    private static <T extends LivingEntity> T spawn(GameTestHelper helper, EntityType<T> type, double x, double z) {
        T e = helper.spawn(type, new Vec3(x, 1, z));
        if (e instanceof net.minecraft.world.entity.Mob mob) {
            mob.setNoAi(true);
        }
        return e;
    }

    // ---------------------------------------------------------------- the weight

    @GameTest(template = "empty", batch = "noirm_impact")
    public static void theWeightFollowsTheShareOfHealth(GameTestHelper helper) {
        helper.assertTrue(Impact.weight(2f, 20f, false) < Impact.MIN_WEIGHT, "a jab is a tap");
        helper.assertTrue(Impact.weight(8f, 20f, false) >= Impact.ECHO_WEIGHT, "8 of 20 health echoes");
        helper.assertTrue(Impact.weight(12f, 20f, false) >= Impact.CRATER_WEIGHT, "12 of 20 health craters");
        helper.assertTrue(Impact.weight(12f, 200f, false) < Impact.MIN_WEIGHT, "the same blow on a giant is a tap");
        helper.assertTrue(Impact.weight(3f, 5f, false) == Impact.weight(3f, 20f, false), "small things count as 20 health");
        helper.assertTrue(Impact.weight(5f, 20f, true) > Impact.weight(5f, 20f, false), "heavy blows weigh more");
        helper.assertTrue(Impact.weight(500f, 20f, true) == 1f && Impact.weight(0f, 20f, true) == 0f, "0 to 1");
        helper.assertTrue(Impact.hitstopBonusFor(1f) == Impact.MAX_HITSTOP_BONUS && Impact.hitstopBonusFor(Impact.MIN_WEIGHT) == 0
                && Impact.hitstopBonusFor(0.1f) == 0, "the hit stop grows from 0 to +4 ticks");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_impact_hitstop")
    public static void aHeavyBlowHoldsTheHitStopLonger(GameTestHelper helper) {
        FakePlayer p = player(helper);
        Pig pig = spawn(helper, EntityType.PIG, 1.5, 2.5);
        pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(40);
        pig.setHealth(40f);
        Impact.resetCounts();
        pig.hurt(helper.getLevel().damageSources().playerAttack(p), 12f); // 12 of 40 health: weight 0.48
        int bonus = Impact.hitstopBonus(pig);
        float w = Impact.lastWeight(pig);
        helper.assertTrue(w >= Impact.MIN_WEIGHT && w < Impact.CRATER_WEIGHT, "the blow was weighed: " + w);
        helper.assertTrue(bonus == Impact.hitstopBonusFor(w) && bonus >= 1, "+" + bonus + " hit-stop ticks");
        helper.assertTrue(Impact.counts()[2] == 1, "it was felt");
        pig.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_impact_frame")
    public static void aKillingBlowFreezesInAFrame(GameTestHelper helper) {
        FakePlayer p = player(helper);
        Pig pig = spawn(helper, EntityType.PIG, 1.5, 2.5);
        Sheep sheep = spawn(helper, EntityType.SHEEP, 0.5, 2.5);
        Impact.resetCounts();
        sheep.hurt(helper.getLevel().damageSources().playerAttack(p), 50f);
        helper.assertTrue(Impact.counts()[0] == 0, "a sheep (8 health) is too frail for a frame");
        pig.hurt(helper.getLevel().damageSources().playerAttack(p), 50f);
        helper.assertTrue(Impact.counts()[0] == 1, "killing the pig froze the moment");
        helper.assertTrue(!pig.isAlive(), "the pig died");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_impact_frame")
    public static void anEnderUnderTenPercentIsAFinisher(GameTestHelper helper) {
        FakePlayer p = player(helper);
        Zombie zombie = spawn(helper, EntityType.ZOMBIE, 1.5, 2.5);
        Impact.resetCounts();
        zombie.setHealth(zombie.getMaxHealth() * 0.5f);
        Impact.enderLanded(p, zombie);
        helper.assertTrue(Impact.counts()[0] == 0, "half health left: no frame");
        zombie.setHealth(1f);
        Impact.enderLanded(p, zombie);
        helper.assertTrue(Impact.counts()[0] == 1, "one heart left: the frame");
        zombie.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_impact_crater")
    public static void aCraterNeedsWeightAndWaits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer p = player(helper);
        Zombie zombie = spawn(helper, EntityType.ZOMBIE, 1.5, 1.5);
        helper.runAfterDelay(5, () -> {
            boolean was = level.getGameRules().getBoolean(Destruction.TERRAIN_DAMAGE);
            level.getGameRules().getRule(Destruction.TERRAIN_DAMAGE).set(false, level.getServer()); // count, don't dig
            try {
                Impact.resetCounts();
                Impact.land(level, p, zombie, 0.6f, false, false);
                helper.assertTrue(Impact.counts()[1] == 0, "0.6 cracks but doesn't crater");
                Impact.land(level, p, zombie, 1f, false, true);
                helper.assertTrue(Impact.counts()[1] == 0, "nor does a killing blow break the ground");
                Impact.land(level, p, zombie, 0.95f, false, false);
                helper.assertTrue(Impact.counts()[1] == 1, "0.95 craters");
                Impact.land(level, p, zombie, 0.95f, false, false);
                helper.assertTrue(Impact.counts()[1] == 1, "not twice in two seconds");
                Impact.land(level, p, zombie, 0.1f, false, false);
                helper.assertTrue(Impact.counts()[2] == 4, "a tap isn't felt");
            } finally {
                level.getGameRules().getRule(Destruction.TERRAIN_DAMAGE).set(was, level.getServer());
                zombie.discard();
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_impact_dummy")
    public static void aTrainingDummyStaysPlanted(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer p = player(helper);
        com.noirm.entity.TrainingDummy dummy = helper.spawn(com.noirm.registry.NoirmEntities.TRAINING_DUMMY.get(), 1.5f, 1f, 2.5f);
        helper.runAfterDelay(5, () -> {
            Impact.resetCounts();
            Impact.land(level, p, dummy, 1f, false, true);
            Impact.enderLanded(p, dummy);
            helper.assertTrue(Impact.counts()[1] == 0, "no crater under a dummy");
            helper.assertTrue(Impact.counts()[0] == 0, "and no finisher frame (it never dies)");
            helper.assertTrue(Impact.counts()[2] == 1, "but the blow is felt");
            dummy.discard();
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- power moments

    @GameTest(template = "empty", batch = "noirm_impact")
    public static void theFirstTimeIsRemembered(GameTestHelper helper) {
        FakePlayer p = player(helper);
        PowerMoments.forget(p);
        helper.assertTrue(!PowerMoments.seen(p, PowerMoments.Form.SAGE), "never in Sage Mode");
        helper.assertTrue(PowerMoments.firstTime(p, PowerMoments.Form.SAGE), "the first time");
        helper.assertTrue(!PowerMoments.firstTime(p, PowerMoments.Form.SAGE), "not the second");
        helper.assertTrue(PowerMoments.seen(p, PowerMoments.Form.SAGE) && !PowerMoments.seen(p, PowerMoments.Form.CLOAK), "only Sage Mode seen");
        helper.assertTrue(p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG)
                .contains(PowerMoments.SEEN_TAG), "kept in the persisted data (survives death)");
        PowerMoments.forget(p);
        helper.assertTrue(!PowerMoments.seen(p, PowerMoments.Form.SAGE), "forgotten");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_impact_flinch")
    public static void aPowerMomentPushesNinjasBack(GameTestHelper helper) {
        FakePlayer p = player(helper);
        Zombie zombie = spawn(helper, EntityType.ZOMBIE, 1.5, 2.5);
        helper.runAfterDelay(2, () -> {
            PowerMoments.resetCounts();
            zombie.setDeltaMovement(Vec3.ZERO);
            PowerMoments.play(p, PowerMoments.Form.CLOAK, 2, PowerMoments.palette(PowerMoments.Form.CLOAK));
            Vec3 push = zombie.getDeltaMovement();
            helper.assertTrue(push.z > 0.05, "the zombie (south of you) was pushed south: " + push);
            helper.assertTrue(PowerMoments.counts()[0] == 1, "one moment played");
            PowerMoments.exhausted(p, PowerMoments.Form.CLOAK, PowerMoments.palette(PowerMoments.Form.CLOAK));
            helper.assertTrue(PowerMoments.counts()[1] == 1, "and its exhaustion");
            zombie.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_impact")
    public static void everyFormHasANameColoursAndASky(GameTestHelper helper) {
        JsonObject en = json("/assets/noirm/lang/en_us.json");
        JsonObject es = json("/assets/noirm/lang/es_es.json");
        helper.assertTrue(en != null && es != null, "lang files load");
        for (PowerMoments.Form f : PowerMoments.Form.values()) {
            helper.assertTrue(en.has("moment.noirm." + f.id()) && es.has("moment.noirm." + f.id()), "no title for " + f.id());
            helper.assertTrue(PowerMoments.palette(f) != null, "no colours for " + f.id());
            helper.assertTrue(PowerMoments.Form.byId(f.id()) == f, "byId round-trips " + f.id());
        }
        helper.assertTrue(PowerMoments.Form.CLOAK.skyAt(1) == 0 && PowerMoments.Form.CLOAK.skyAt(2) != 0, "the sky turns red from two tails");
        helper.assertTrue(PowerMoments.Form.CURSE_MARK.skyAt(1) == 0 && PowerMoments.Form.CURSE_MARK.skyAt(2) != 0, "and at the mark's stage 2");
        helper.assertTrue(PowerMoments.Form.SAGE.skyAt(1) != 0, "Sage Mode turns it gold");
        helper.assertTrue(!PowerMoments.Form.GATES.shakes() && PowerMoments.Form.CLOAK.shakes(), "the Gates never shake the camera");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_impact")
    public static void everyModesMomentNamesARealForm(GameTestHelper helper) {
        int named = 0;
        for (Map.Entry<ResourceLocation, JutsuDefinition> e : JutsuData.all().entrySet()) {
            JutsuDefinition.Mode mode = e.getValue().mode().orElse(null);
            if (mode == null || mode.moment().isBlank()) {
                continue;
            }
            named++;
            String id = mode.moment().contains(":") ? mode.moment().substring(0, mode.moment().indexOf(':')) : mode.moment();
            helper.assertTrue(PowerMoments.Form.byId(id) != null, e.getKey() + " names no form: " + mode.moment());
        }
        helper.assertTrue(named >= 9, "Jugo, Kama, the armours and the pills have moments (" + named + ")");
        helper.assertTrue(JutsuData.get(Noirm.id("kama/kama_release")).mode().map(m -> m.moment().equals("kama")).orElse(false),
                "Kama's release is Kama's moment");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_impact")
    public static void impactPacketsRoundTrip(GameTestHelper helper) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ImpactPackets.Moment m = new ImpactPackets.Moment(42, "cloak", 3, 0xFF5A10, 0xA01010, true, true, false);
        try {
            java.lang.reflect.Method enc = ImpactPackets.Moment.class.getDeclaredMethod("encode", FriendlyByteBuf.class);
            enc.setAccessible(true);
            enc.invoke(m, buf);
            java.lang.reflect.Method dec = ImpactPackets.Moment.class.getDeclaredMethod("decode", FriendlyByteBuf.class);
            dec.setAccessible(true);
            helper.assertTrue(m.equals(dec.invoke(null, buf)), "the moment survives the trip");
            buf.clear();
            ImpactPackets.Hit h = new ImpactPackets.Hit(7, -1, 1.5, 64, -3.25, 0.9f, 0x8FD0FF, ImpactPackets.Hit.CHAKRA | ImpactPackets.Hit.GROUNDED);
            java.lang.reflect.Method henc = ImpactPackets.Hit.class.getDeclaredMethod("encode", FriendlyByteBuf.class);
            henc.setAccessible(true);
            henc.invoke(h, buf);
            java.lang.reflect.Method hdec = ImpactPackets.Hit.class.getDeclaredMethod("decode", FriendlyByteBuf.class);
            hdec.setAccessible(true);
            helper.assertTrue(h.equals(hdec.invoke(null, buf)), "the hit survives the trip");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        } finally {
            buf.release();
        }
        helper.succeed();
    }

    private static JsonObject json(String path) {
        try (InputStream in = ImpactGameTests.class.getResourceAsStream(path)) {
            return in == null ? null : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            return null;
        }
    }
}
