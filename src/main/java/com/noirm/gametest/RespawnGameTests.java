package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.clan.ClanSystem;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.SealLock;
import com.noirm.data.BodyMaps;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Dying in a fight and coming back (the v0.50.0 bug "after I die in combat mode, animations break"). A respawned
 * player is a brand-new entity with the dead one's id, on the server and on the client, and Minecraft compares
 * entities by id. State kept per body must go with the body: the new one starts clean ({@link BodyMaps}).
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RespawnGameTests {
    private static final ResourceLocation PHOENIX = Noirm.id("katon/phoenix_flower");

    private RespawnGameTests() {}

    /** Why it happened: a new body with the same id is "equal" to the dead one, and a WeakHashMap mixes them up. */
    @GameTest(template = "empty")
    public static void aRespawnedBodyEqualsTheDeadOne(GameTestHelper helper) {
        Player dead = helper.makeMockPlayer();
        Player reborn = helper.makeMockPlayer();
        reborn.setId(dead.getId()); // what the server's respawn and the client's both do
        helper.assertTrue(dead.equals(reborn), "vanilla compares entities by id");
        Map<Player, String> plain = new WeakHashMap<>();
        plain.put(dead, "the dead body's state");
        helper.assertTrue("the dead body's state".equals(plain.get(reborn)), "a WeakHashMap hands the new body the old state");
        Map<Player, String> bodies = BodyMaps.weak();
        bodies.put(dead, "the dead body's state");
        helper.assertTrue(bodies.get(reborn) == null, "a body map keeps them apart");
        bodies.put(reborn, "the new body's state");
        helper.assertTrue("the dead body's state".equals(bodies.get(dead)) && bodies.size() == 2, "and keeps both");
        helper.succeed();
    }

    /**
     * Died mid-jab in combat mode: the new body is out of combat mode, idle, and jabs as soon as it fights again
     * (before the fix it shared the dead body's state, stuck mid-move).
     */
    @GameTest(template = "empty", batch = "noirm_respawn_combat")
    public static void theNewBodyFightsFromAFreshState(GameTestHelper helper) {
        Player dead = player(helper);
        CombatSystem.setCombatMode(dead, true);
        helper.assertTrue(CombatSystem.requestAttack(dead, AttackInput.LIGHT), "the dead body was mid-jab");
        CombatState old = CombatStates.get(dead);
        helper.assertTrue(old.phase() != CombatPhase.IDLE, "a jab in progress");

        Player reborn = player(helper);
        reborn.setId(dead.getId());
        CombatState fresh = CombatStates.get(reborn);
        helper.assertTrue(fresh != old, "a new body gets its own combat state");
        helper.assertTrue(!fresh.isCombatMode() && fresh.phase() == CombatPhase.IDLE, "out of combat mode and idle");
        CombatSystem.setCombatMode(reborn, true);
        helper.assertTrue(CombatSystem.requestAttack(reborn, AttackInput.LIGHT), "and it jabs once it fights again");
        helper.assertTrue(CombatStates.get(dead) == old, "the dead body's state stays its own");
        helper.succeed();
    }

    /** Died forming seals: the new body's hands are free (a seal lock refuses every jab). */
    @GameTest(template = "empty", batch = "noirm_respawn_seals")
    public static void theNewBodyIsNotFormingTheDeadBodysSeals(GameTestHelper helper) {
        Player dead = player(helper);
        ShinobiData data = ShinobiCapability.get(dead).orElseThrow();
        ClanSystem.assign(dead, data, TestClans.FIRE);
        data.jutsu().learn(PHOENIX, false);
        data.jutsu().equip(0, PHOENIX);
        data.setChakra(100f);
        helper.assertTrue(JutsuCaster.onKey(dead, 0, true) == JutsuCaster.Result.OK, "the dead body was forming seals");
        helper.assertTrue(SealLock.blocksMelee(dead), "its hands were busy");

        Player reborn = player(helper);
        reborn.setId(dead.getId());
        helper.assertTrue(JutsuCaster.casting(reborn) == null, "the new body casts nothing");
        helper.assertTrue(!SealLock.blocksMelee(reborn), "its hands are free");
        helper.assertTrue(CombatSystem.requestAttack(reborn, AttackInput.LIGHT), "so it can jab");
        helper.succeed();
    }

    private static Player player(GameTestHelper helper) {
        floor(helper);
        Player player = helper.makeMockPlayer();
        Vec3 pos = helper.absoluteVec(new Vec3(1.5, 1, 0.5));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        return player;
    }
}
