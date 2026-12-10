package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.ModeSystem;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.senjutsu.Sage;
import com.noirm.senjutsu.SageMode;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Modes stack (the owner, 2026-12-09: "you should be able to use the gates and sage mode if you've worked for both"). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ModeStackGameTests {
    private ModeStackGameTests() {}

    private static final ResourceLocation ARMOR = Noirm.id("raiton/lightning_armor");
    private static final ResourceLocation GATE1 = Noirm.id("taijutsu/gate_of_opening");
    private static final ResourceLocation GATE2 = Noirm.id("taijutsu/gate_of_limit");
    private static final ResourceLocation BLADE = Noirm.id("engineered/limb_blade");
    private static final ResourceLocation SAGE_SHROUD = Noirm.id("clone/sage_transformation");

    private static JutsuCaster.Result press(Player player, ShinobiData data, ResourceLocation id) {
        data.jutsu().learn(id, false);
        data.jutsu().equip(0, id);
        data.setChakra(data.getMaxChakra());
        return JutsuCaster.onKey(player, 0, true);
    }

    @GameTest(template = "empty", batch = "noirm_mode_stack")
    public static void modesFromDifferentGroupsStack(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        com.noirm.clan.ClanSystem.assign(player, data, TestClans.FIRE);
        data.setReserves(200f);
        helper.assertTrue(press(player, data, ARMOR) == JutsuCaster.Result.OK, "Lightning Armor on");
        float armorOnly = ModeSystem.damageMultiplier(player);
        helper.assertTrue(press(player, data, GATE1) == JutsuCaster.Result.OK, "the first gate opens");
        helper.assertTrue(ModeSystem.isActive(player, ARMOR) && ModeSystem.isActive(player, GATE1), "both stay on");
        helper.assertTrue(ModeSystem.damageMultiplier(player) > armorOnly * 1.3f, "and their power multiplies");
        helper.assertTrue(ModeSystem.gateTier(player) == 1, "gate 1 is open");
        helper.assertTrue(press(player, data, GATE2) == JutsuCaster.Result.OK, "the second gate opens");
        helper.assertTrue(!ModeSystem.isActive(player, GATE1) && ModeSystem.isActive(player, GATE2), "a higher gate replaces the lower one");
        helper.assertTrue(ModeSystem.gateTier(player) == 2 && ModeSystem.isActive(player, ARMOR), "the armor stays on");
        helper.assertTrue(press(player, data, BLADE) == JutsuCaster.Result.OK, "a limb blade too");
        helper.assertTrue(ModeSystem.activeModes(player).equals(List.of(ARMOR, GATE2, BLADE)), "three at once: " + ModeSystem.activeModes(player));
        helper.assertTrue(press(player, data, SAGE_SHROUD) == JutsuCaster.Result.OK, "a fourth");
        helper.assertTrue(ModeSystem.activeModes(player).size() == ModeSystem.MAX_STACK && !ModeSystem.isActive(player, ARMOR),
                "past the limit the oldest drops: " + ModeSystem.activeModes(player));
        helper.assertTrue(ModeSystem.end(player, GATE2) && ModeSystem.isActive(player, BLADE) && ModeSystem.gateTier(player) == 0,
                "one mode can end alone");
        ModeSystem.end(player);
        helper.assertTrue(ModeSystem.activeModes(player).isEmpty() && ModeSystem.damageMultiplier(player) == 1f, "and all of them");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_mode_stack")
    public static void sageModeAndTheGatesTogether(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        com.noirm.clan.ClanSystem.assign(player, data, TestClans.FIRE);
        data.setReserves(200f);
        data.jutsu().learn(Sage.SAGE_MODE, false);
        data.senjutsu().setNatureEnergy(80f);
        helper.assertTrue(SageMode.start(player), "Sage Mode on");
        helper.assertTrue(press(player, data, GATE1) == JutsuCaster.Result.OK, "then the first gate");
        helper.assertTrue(SageMode.isActive(player) && ModeSystem.gateTier(player) == 1, "both are on");
        helper.assertTrue(SageMode.damageMultiplier(player) > 1f && ModeSystem.damageMultiplier(player) > 1f, "and both add power");
        ModeSystem.end(player);
        SageMode.end(player, false);
        helper.succeed();
    }
}
