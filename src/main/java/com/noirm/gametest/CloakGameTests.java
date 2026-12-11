package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.mojang.authlib.GameProfile;
import com.noirm.Noirm;
import com.noirm.biju.BijuData;
import com.noirm.biju.BijuSystem;
import com.noirm.biju.CloakLooks;
import com.noirm.biju.TailLash;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.vfx.fx.CloakDef;
import com.noirm.vfx.fx.EffectDef;
import com.noirm.vfx.fx.VfxFiles;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The VFX base and the beast cloak (docs/WAVE_UNIQUE_RUNS.md wave 4): the effect and cloak files, the look each client
 * draws (beast, tails, version 1/2, full mode, the seal's stir, burns), tails that hit, previews that don't.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CloakGameTests {
    private CloakGameTests() {}

    private static Player jinchuriki(GameTestHelper helper, int beast) {
        Player player = helper.makeMockPlayer();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0f, 0f);
        BijuSystem.seal(player, data(player), beast);
        return player;
    }

    private static ShinobiData data(Player player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    /** Every effect file and every beast's cloak file in the mod parses; all nine beasts have one. */
    @GameTest(template = "empty", batch = "noirm_cloak_files")
    public static void everyEffectAndCloakFileParses(GameTestHelper helper) {
        List<String> errors = new ArrayList<>();
        Map<String, EffectDef> effects = VfxFiles.readBundled(VfxFiles.EFFECTS, EffectDef.CODEC, errors);
        Map<String, CloakDef> cloaks = VfxFiles.readBundled(VfxFiles.CLOAKS, CloakDef.CODEC, errors);
        helper.assertTrue(errors.isEmpty(), "bad files: " + errors);
        for (String id : List.of("cloak_burst", "cloak_burst_v2", "cloak_burst_full", "chakra_flare", "chakra_ring", "fire_coat")) {
            helper.assertTrue(effects.containsKey(id), "no effect file " + id + " in " + effects.keySet());
            helper.assertFalse(effects.get(id).layers().isEmpty(), id + " draws nothing");
        }
        for (int beast = 1; beast <= BijuData.MAX_TAILS; beast++) {
            CloakDef def = cloaks.get(String.valueOf(beast));
            helper.assertTrue(def != null, "no cloak file for beast " + beast);
            helper.assertTrue(def.beast() == beast, "cloak " + beast + " says it's beast " + def.beast());
            helper.assertFalse(def.tones(1, false).equals(def.tones(2, false)), "beast " + beast + ": version 2 looks like version 1");
            helper.assertFalse(def.tones(1, true).equals(def.tones(1, false)), "beast " + beast + ": full mode looks like version 1");
        }
        helper.succeed();
    }

    /** The look follows the beast: no cloak, version 1, version 2 at four tails or the beast's control, full mode. */
    @GameTest(template = "empty", batch = "noirm_cloak_look")
    public static void theLookFollowsTheBeast(GameTestHelper helper) {
        Player player = jinchuriki(helper, 9);
        BijuData biju = data(player).biju();
        CloakLooks.Look calm = CloakLooks.of(player, data(player));
        helper.assertTrue(calm.beast() == 9 && !calm.cloaked(), "a beast inside, no cloak yet: " + calm);
        biju.setUnlockedTails(9);
        biju.setCloak(1, 200);
        biju.setCloakTails(2);
        CloakLooks.Look v1 = CloakLooks.of(player, data(player));
        helper.assertTrue(v1.cloaked() && v1.version() == 1 && v1.tails() == 2 && !v1.full(), "two tails: version 1, " + v1);
        helper.assertTrue(v1.stir() >= 2, "the seal glows while the cloak is out: " + v1.stir());
        biju.setCloakTails(4);
        helper.assertTrue(CloakLooks.of(player, data(player)).version() == 2, "four tails: version 2");
        biju.setCloakTails(1);
        biju.setCloak(2, 200);
        CloakLooks.Look rage = CloakLooks.of(player, data(player));
        helper.assertTrue(rage.version() == 2 && rage.stir() == 3, "the beast's control: version 2, full glow, " + rage);
        biju.setCloak(1, 200);
        biju.setCloakTails(9);
        biju.setBond(90);
        CloakLooks.Look full = CloakLooks.of(player, data(player));
        helper.assertTrue(full.full() && full.version() == 1 && full.tails() == 9, "partners with all nine tails: full mode, " + full);
        helper.assertTrue(full.burstFrom(rage) && full.burstFrom(v1) && !full.burstFrom(full), "stage changes burst, the same look doesn't");
        player.discard();
        helper.succeed();
    }

    /** Version 2 burns the host and leaves scars that fade when the cloak is off; scars are saved. */
    @GameTest(template = "empty", batch = "noirm_cloak_burn")
    public static void versionTwoBurnsAndTheScarsFade(GameTestHelper helper) {
        Player player = jinchuriki(helper, 9);
        BijuData biju = data(player).biju();
        biju.setUnlockedTails(9);
        biju.setCloak(1, 400);
        biju.setCloakTails(2);
        player.tickCount = 40;
        BijuSystem.tick(player, data(player));
        helper.assertTrue(biju.burn() == 0f, "version 1 doesn't burn: " + biju.burn());
        biju.setCloakTails(4);
        player.tickCount = 80;
        BijuSystem.tick(player, data(player));
        helper.assertTrue(Math.abs(biju.burn() - CloakLooks.BURN_PER_HIT) < 1e-4f, "version 2 burns: " + biju.burn());
        helper.assertTrue(CloakLooks.of(player, data(player)).burn() == 1, "and the scars show");
        BijuData copy = new BijuData();
        copy.load(biju.save());
        helper.assertTrue(Math.abs(copy.burn() - biju.burn()) < 1e-4f, "scars are saved: " + copy.burn());
        biju.setCloak(0, 0);
        float before = biju.burn();
        player.tickCount = 100;
        CloakLooks.tick(player, data(player));
        helper.assertTrue(biju.burn() < before, "scars fade with the cloak off: " + biju.burn());
        biju.setBurn(0.01f);
        helper.assertTrue(CloakLooks.burnLevel(biju.burn()) == 0 && CloakLooks.burnLevel(2.4f) == 3, "faint scars don't show, deep ones do");
        player.discard();
        helper.succeed();
    }

    /** The seal stirs when you're hurt, worse when you're dying, and for a while after the beast speaks. */
    @GameTest(template = "empty", batch = "noirm_cloak_stir")
    public static void theSealStirsWhenHurt(GameTestHelper helper) {
        Player player = jinchuriki(helper, 9);
        BijuData biju = data(player).biju();
        player.setHealth(player.getMaxHealth());
        biju.setStirredAt(-10_000L);
        biju.setRequest(null); // (a wish from the beast makes it glow too)
        helper.assertTrue(CloakLooks.stir(player, biju) == 0, "calm at full health: " + CloakLooks.stir(player, biju));
        player.setHealth(player.getMaxHealth() * 0.4f);
        helper.assertTrue(CloakLooks.stir(player, biju) == 2, "hurt: it stirs");
        player.setHealth(player.getMaxHealth() * 0.2f);
        helper.assertTrue(CloakLooks.stir(player, biju) == 3, "dying: it pushes to get out");
        player.setHealth(player.getMaxHealth());
        CloakLooks.stirred(player, biju);
        helper.assertTrue(CloakLooks.stir(player, biju) == 2, "it just spoke: it glows");
        player.discard();
        helper.succeed();
    }

    /** The cloak's tails strike an enemy in reach; not without the cloak, and not from a preview. Reach grows with tails. */
    @GameTest(template = "empty", batch = "noirm_cloak_lash", timeoutTicks = 60)
    public static void tailsLashAnEnemyInReach(GameTestHelper helper) {
        floor(helper);
        helper.assertTrue(TailLash.reach(9) > TailLash.reach(1) && TailLash.damage(9) > TailLash.damage(1), "more tails reach and hit harder");
        helper.assertTrue(TailLash.cooldown(9) < TailLash.cooldown(1) && TailLash.cooldown(9) >= TailLash.MIN_COOLDOWN, "and come back faster");
        Player player = jinchuriki(helper, 9);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3f, 1f, 1.5f);
        float full = zombie.getHealth();
        TailLash.tick(player);
        helper.assertTrue(zombie.getHealth() == full, "no cloak, no tails");
        CloakLooks.preview(player, new CloakLooks.Look(9, 9, 2, false, 3, 0), 200);
        helper.assertTrue(TailLash.tails(player) == 0, "a preview is looks only");
        TailLash.tick(player);
        helper.assertTrue(zombie.getHealth() == full, "its tails don't hit");
        CloakLooks.clearPreview(player);
        BijuData biju = data(player).biju();
        biju.setUnlockedTails(9);
        biju.setCloak(1, 200);
        biju.setCloakTails(1);
        helper.assertTrue(TailLash.tails(player) == 1, "a real cloak with one tail");
        TailLash.ready(player);
        TailLash.tick(player);
        helper.assertTrue(zombie.getHealth() < full, "the tail struck the zombie 1.5 blocks away: " + zombie.getHealth());
        float after = zombie.getHealth();
        TailLash.tick(player);
        helper.assertTrue(zombie.getHealth() == after, "then it needs a moment");
        zombie.discard();
        player.discard();
        CloakLooks.forget(helper.getLevel());
        helper.succeed();
    }

    /** A preview shows on a ninja for everyone, a new tail bursts, the same look doesn't, and it comes off cleanly. */
    @GameTest(template = "empty", batch = "noirm_cloak_preview", timeoutTicks = 60)
    public static void previewsShowOnNinjasAndBurstOnNewTails(GameTestHelper helper) {
        floor(helper);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 1.5f);
        helper.assertTrue(CloakLooks.of(ninja).equals(CloakLooks.Look.NONE), "an ordinary ninja has no cloak");
        int bursts = CloakLooks.bursts();
        CloakLooks.preview(ninja, new CloakLooks.Look(1, 2, 1, false, 2, 0), 200);
        helper.assertTrue(CloakLooks.sent(ninja).tails() == 2 && CloakLooks.sent(ninja).beast() == 1, "the look went out: " + CloakLooks.sent(ninja));
        helper.assertTrue(CloakLooks.bursts() == bursts + 1, "putting it on bursts");
        CloakLooks.preview(ninja, new CloakLooks.Look(1, 2, 1, false, 2, 0), 200);
        helper.assertTrue(CloakLooks.bursts() == bursts + 1, "the same look again doesn't");
        CloakLooks.preview(ninja, new CloakLooks.Look(1, 3, 1, false, 2, 0), 200);
        helper.assertTrue(CloakLooks.bursts() == bursts + 2, "a new tail does");
        helper.assertTrue(TailLash.tails(ninja) == 0, "previews never hit");
        CloakLooks.clearPreview(ninja);
        helper.assertTrue(CloakLooks.sent(ninja).equals(CloakLooks.Look.NONE) && !CloakLooks.previewing(ninja), "and it comes off");
        ninja.discard();
        CloakLooks.forget(helper.getLevel());
        helper.succeed();
    }

    /** {@code /noirm cloak} puts a preview on you, sets real burns and takes the preview off. */
    @GameTest(template = "empty", batch = "noirm_cloak_command", timeoutTicks = 60)
    public static void cloakCommandsDoWhatTheySay(GameTestHelper helper) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "noirm_cloak_test"));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0f, 90f); // looking at the floor: the command is about you
        CommandSourceStack source = player.createCommandSourceStack().withPermission(4).withSuppressedOutput();
        var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        try {
            dispatcher.execute("noirm cloak preview 9 v2 4", source);
            CloakLooks.Look look = CloakLooks.of(player);
            helper.assertTrue(look.beast() == 9 && look.tails() == 4 && look.version() == 2, "the preview is on: " + look);
            dispatcher.execute("noirm cloak burn 2", source);
            helper.assertTrue(data(player).biju().burn() == 2f, "real burns: " + data(player).biju().burn());
            dispatcher.execute("noirm cloak preview off", source);
            helper.assertFalse(CloakLooks.previewing(player), "the preview is off");
            helper.assertTrue(CloakLooks.of(player).burn() == 2 && !CloakLooks.of(player).cloaked(), "the burns stay: " + CloakLooks.of(player));
            helper.assertTrue(dispatcher.execute("noirm cloak lash", source) == 0, "no real cloak, no lash");
            dispatcher.execute("noirm vfx play cloak_burst", source);
        } catch (Exception e) {
            throw new IllegalStateException("a /noirm cloak command failed: " + e.getMessage(), e);
        } finally {
            data(player).biju().setBurn(0f);
            CloakLooks.forget(helper.getLevel());
        }
        helper.succeed();
    }
}
