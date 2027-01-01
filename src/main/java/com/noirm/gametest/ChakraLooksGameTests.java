package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.Cover;
import com.noirm.jutsu.GiveWay;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.registry.NoirmEntities;
import com.noirm.weapon.WeaponCare;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The chakra and jutsu looks wave (docs/WAVE_CHAKRA_LOOKS.md): what of it is more than a picture. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ChakraLooksGameTests {
    private static final ResourceLocation ANNIHILATION = Noirm.id("katon/great_fire_annihilation");

    private ChakraLooksGameTests() {}

    private static SparringNinja ninja(GameTestHelper helper, int x, int z) {
        SparringNinja ninja = TestKit.steady(helper.spawn(NoirmEntities.SPARRING_NINJA.get(), new BlockPos(x, 1, z)));
        ninja.setPersistenceRequired();
        return ninja;
    }

    @GameTest(template = "empty", batch = "noirm_looks_give_way", timeoutTicks = 200)
    public static void ninjasSpringAsideFromAGreatJutsuAndVillagersDoNot(GameTestHelper helper) {
        TestKit.openFloor(helper, -4, 0, 6, 14, 4);
        SparringNinja caster = ninja(helper, 1, 1);
        caster.setNoAi(true);
        List<SparringNinja> near = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            near.add(ninja(helper, -1 + i % 3 * 2, 5 + i / 3 * 3));
        }
        Villager villager = helper.spawn(EntityType.VILLAGER, new BlockPos(2, 1, 4));
        helper.runAfterDelay(20, () -> {
            caster.moveTo(caster.getX(), caster.getY(), caster.getZ(), 0, 0);
            caster.setYHeadRot(0);
            JutsuDefinition def = JutsuData.get(ANNIHILATION);
            near.forEach(n -> n.setDeltaMovement(0, -0.08, 0));
            GiveWay.before(new JutsuContext(caster, ANNIHILATION, def, 1f, 1f));
            long sprang = near.stream().filter(n -> n.getDeltaMovement().y > 0.3).count();
            helper.assertTrue(sprang >= 4, "most spring aside: " + sprang + " of 8");
            helper.assertTrue(villager.getDeltaMovement().y < 0.3, "the villager stands there");
            near.forEach(net.minecraft.world.entity.Entity::discard);
            caster.discard();
            villager.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_looks_blade")
    public static void aBladeTakesTheNatureOfTheLastJutsu(GameTestHelper helper) {
        TestKit.floor(helper);
        SparringNinja ninja = ninja(helper, 1, 1);
        ninja.setNoAi(true);
        ninja.joinClan(TestClans.EVERY_NATURE);
        ninja.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        WeaponCare.cast(ninja, Nature.LIGHTNING);
        WeaponCare.imbue(ninja, 1);
        ItemStack blade = ninja.getMainHandItem();
        helper.assertTrue(WeaponCare.poured(blade) > 0, "chakra is in it");
        helper.assertTrue(WeaponCare.pouredNature(blade) == Nature.LIGHTNING, "lightning: " + WeaponCare.pouredNature(blade));
        ninja.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_looks_cover")
    public static void theCoverHidesItsCasterFromEveryone(GameTestHelper helper) {
        TestKit.floor(helper);
        SparringNinja hidden = ninja(helper, 1, 1), watcher = ninja(helper, 2, 2);
        hidden.setNoAi(true);
        watcher.setNoAi(true);
        com.noirm.jutsu.JutsuBehaviors.get(JutsuData.get(Cover.ID).behavior()).cast(new JutsuContext(hidden, Cover.ID, JutsuData.get(Cover.ID), 1f, 1f));
        helper.runAfterDelay(12, () -> { // (the first moments it still shivers into place)
            helper.assertTrue(Cover.covers(hidden), "covered");
            watcher.setTarget(hidden);
            helper.assertTrue(watcher.getTarget() == null && Cover.hides(watcher, hidden), "nobody can pick them out");
            Cover.end(hidden, false);
            helper.assertTrue(!Cover.covers(hidden) && !hidden.isInvisible(), "and they are seen again");
            hidden.discard();
            watcher.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_looks")
    public static void theGreatHandJutsuAreRare(GameTestHelper helper) {
        helper.assertTrue(!JutsuData.get(Noirm.id("raiton/chidori")).starter(), "Chidori isn't the first lightning jutsu");
        helper.assertTrue(JutsuData.get(Noirm.id("raiton/lightning_ball")).starter(), "the lightning ball is");
        helper.assertTrue(!JutsuData.get(Noirm.id("universal/rasengan")).starter(), "nobody starts with the Rasengan");
        helper.succeed();
    }
}
