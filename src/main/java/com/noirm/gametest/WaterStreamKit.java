package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatData;
import com.noirm.combat.CombatMove;
import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatStyle;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.FlowStyle;
import com.noirm.combat.FlowSystem;
import com.noirm.combat.GarouMimic;
import com.noirm.combat.GarouStyle;
import com.noirm.combat.MoveFlow;
import com.noirm.combat.QuietPalms;
import com.noirm.combat.StyleSystem;
import com.noirm.combat.WaterStreamProjectiles;
import com.noirm.combat.WaterStreamStyle;
import com.noirm.entity.SparringNinja;
import com.noirm.master.MasterPerks;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.InteractionHand;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Helpers the Water Stream game tests share: spawning a fighter of a style, the arrows, and exact comparisons. */
final class WaterStreamKit {
    private WaterStreamKit() {}

    static final ResourceLocation WS = WaterStreamStyle.STYLE;

    static final String SILVER_FANG = "noirm:silver_fang";

    static int palms(GameTestHelper helper, String move) {
        CombatMove m = CombatData.move(Noirm.id("water_stream/" + move));
        helper.assertTrue(m != null && m.flow().isPresent(), move + " is a flow move");
        return m.flow().get().palms();
    }

    static Arrow arrow(GameTestHelper helper, SparringNinja at, SparringNinja archer) {
        Arrow arrow = new Arrow(EntityType.ARROW, helper.getLevel());
        arrow.setOwner(archer);
        double dz = Math.signum(archer.getZ() - at.getZ());
        double dx = Math.signum(archer.getX() - at.getX());
        arrow.setPos(at.getX() + dx * 0.8, at.getY() + 1.2, at.getZ() + dz * 0.8);
        arrow.setDeltaMovement(new Vec3(-dx * 1.5, 0, -dz * 1.5));
        return arrow;
    }

    /** A ninja with its own will (goals running): for the tests of how an NPC fights, not only what a blow does. */
    static SparringNinja fighter(GameTestHelper helper, String style, float x, float z) {
        floor(helper);
        SparringNinja ninja = helper.spawn(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(Noirm.id(style));
        ninja.joinClan(TestClans.PLAIN);
        return ninja;
    }

    static SparringNinja ninja(GameTestHelper helper, String style, float x, float z) {
        floor(helper);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(Noirm.id(style));
        ninja.joinClan(TestClans.PLAIN);
        return ninja;
    }

    static void same(GameTestHelper helper, ResourceLocation expected, ResourceLocation actual, String what) {
        helper.assertTrue(java.util.Objects.equals(expected, actual), what + ": expected " + expected + ", got " + actual);
    }

    static void near(GameTestHelper helper, float expected, float actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < 1.0e-3f, what + ": expected " + expected + ", got " + actual);
    }
}
