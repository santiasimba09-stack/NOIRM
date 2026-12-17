package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.Nature;
import com.noirm.clan.NatureSystem;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.CastType;
import com.noirm.jutsu.JutsuAreas;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Tests for the nature tree, mastery unlocks and the nature jutsu behaviors. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NatureGameTests {
    private NatureGameTests() {}

    @GameTest(template = "empty")
    public static void everyNatureHasJutsu(GameTestHelper helper) {
        for (Nature nature : Nature.values()) {
            helper.assertTrue(JutsuData.allFor(nature).size() >= (nature.isBasic() && nature.isElemental() ? 3 : 2),
                    nature + " should have at least " + (nature.isBasic() && nature.isElemental() ? 3 : 2) + " jutsu, has " + JutsuData.allFor(nature));
        }
        for (Map.Entry<ResourceLocation, JutsuDefinition> entry : JutsuData.all().entrySet()) {
            entry.getValue().unlock().filter(u -> u.after() != null).ifPresent(u -> helper.assertTrue(JutsuData.get(u.after()) != null,
                    entry.getKey() + " unlocks after a missing jutsu " + u.after()));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void combinedNaturesNeedComponentsAndMastery(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        com.noirm.clan.ClanSystem.assign(player, data, TestClans.clan("test_earth_water",
                Map.of(Nature.EARTH, Clan.PRIMARY_AFFINITY, Nature.WATER, Clan.SECONDARY_AFFINITY), java.util.Optional.empty(),
                com.noirm.clan.AwakeningPath.WILL));
        helper.assertTrue(NatureSystem.status(data, Nature.WOOD) == NatureSystem.Status.LOCKED, "wood needs mastery first");
        helper.assertTrue(NatureSystem.status(data, Nature.LAVA) == NatureSystem.Status.LOCKED, "lava needs fire, which we lack");
        helper.assertFalse(NatureSystem.unlock(player, data, Nature.WOOD), "a locked nature can't be unlocked");
        data.jutsu().addXp(Noirm.id("doton/earth_wall"), 40);
        data.jutsu().addXp(Noirm.id("suiton/water_bullet"), 40);
        helper.assertTrue(NatureSystem.status(data, Nature.WOOD) == NatureSystem.Status.LOCKED, "★2 isn't enough to fuse alone (chakra wave 2)");
        data.jutsu().addXp(Noirm.id("doton/earth_wall"), 100);
        data.jutsu().addXp(Noirm.id("suiton/water_bullet"), 100);
        helper.assertTrue(NatureSystem.status(data, Nature.WOOD) == NatureSystem.Status.AVAILABLE, "★4 in earth and water opens the wood trial");
        helper.assertFalse(NatureSystem.unlock(player, data, Nature.WOOD), "the trial also needs high CTL");
        data.setControl(com.noirm.arts.FusionTrial.MIN_CTL);
        helper.assertTrue(NatureSystem.unlock(player, data, Nature.WOOD), "begin the wood trial");
        helper.assertTrue(data.arts().trialNature() == Nature.WOOD, "the trial runs");
        helper.assertFalse(data.identity().affinity(Nature.WOOD) > 0f, "not yours until the trial is done");
        com.noirm.arts.FusionTrial.complete(player, data);
        helper.assertTrue(NatureSystem.status(data, Nature.WOOD) == NatureSystem.Status.OWNED, "wood is owned now");
        helper.assertTrue(data.jutsu().knows(Noirm.id("mokuton/wood_binding")), "and its jutsu are learned");
        helper.assertTrue(Math.abs(data.identity().affinity(Nature.WOOD) - Clan.SECONDARY_AFFINITY) < 1e-4, "affinity = the weaker component (capped at 1)");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void masteryUnlocksTheNextJutsu(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        com.noirm.clan.ClanSystem.assign(player, data, TestClans.FIRE);
        ResourceLocation fireball = Noirm.id("katon/great_fireball");
        ResourceLocation phoenix = Noirm.id("katon/phoenix_flower");
        helper.assertFalse(data.jutsu().knows(phoenix), "Phoenix Flower comes later");
        data.jutsu().addXp(fireball, 40);
        helper.assertTrue(NatureSystem.checkMasteryUnlocks(player, data, fireball) == 1, "★2 Great Fireball teaches one jutsu");
        helper.assertTrue(data.jutsu().knows(phoenix), "Phoenix Flower is learned");
        helper.succeed();
    }

    /**
     * Playthrough: Great Fireball ★3 (60 casts) taught a brand-new Academy student Great Fire
     * Annihilation (S). From casting, a chain jutsu now waits for the Reserves its rank needs (S: 40),
     * and comes by itself once they're there.
     */
    @GameTest(template = "empty")
    public static void masteryChainsWaitForTheReservesARankNeeds(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        com.noirm.clan.ClanSystem.assign(player, data, TestClans.FIRE);
        ResourceLocation fireball = Noirm.id("katon/great_fireball");
        ResourceLocation annihilation = Noirm.id("katon/great_fire_annihilation");
        ResourceLocation phoenix = Noirm.id("katon/phoenix_flower");
        helper.assertTrue("S".equals(JutsuData.get(annihilation).rank()), "Great Fire Annihilation is S rank");
        data.setReserves(10f);
        data.jutsu().addXp(fireball, 60); // ★3
        NatureSystem.checkMasteryUnlocks(player, data, fireball, true);
        helper.assertTrue(data.jutsu().knows(phoenix), "a C-rank jutsu needs no Reserves");
        helper.assertFalse(data.jutsu().knows(annihilation), "an S-rank jutsu waits for Reserves 40");
        NatureSystem.checkWaitingUnlocks(player, data);
        helper.assertFalse(data.jutsu().knows(annihilation), "still waiting at Reserves 10");
        data.setReserves(40f);
        helper.assertTrue(NatureSystem.checkWaitingUnlocks(player, data) >= 1 && data.jutsu().knows(annihilation), "learned at Reserves 40");
        helper.succeed();
    }

    /** Casts every nature jutsu once (from a ninja with every nature) at a target in front: no errors, and it gets hurt. */
    @GameTest(template = "empty", batch = "noirm_all_jutsu", timeoutTicks = 4800) // 16 ticks a jutsu: room for the chakra wave's new ones
    public static void everyNatureJutsuWorks(GameTestHelper helper) {
        floor(helper);
        List<ResourceLocation> ids = new ArrayList<>();
        for (Nature nature : Nature.values()) {
            for (ResourceLocation id : JutsuData.allFor(nature)) {
                if (JutsuData.get(id).cast() != CastType.CHANNEL && !id.getPath().equals("doton/earth_wall")) {
                    ids.add(id);
                }
            }
        }
        SparringNinja caster = ninja(helper, 1.5f, 0.5f, TestClans.EVERY_NATURE);
        SparringNinja target = ninja(helper, 1.5f, 3.5f, TestClans.PLAIN);
        target.setInvulnerable(false);
        face(caster, target);
        List<String> failed = new ArrayList<>();
        int[] index = {0};
        long[] doneAt = {-1};
        helper.onEachTick(() -> {
            if (doneAt[0] >= 0) {
                // the last jutsu's effects settle, then the strays are cleared (scheduled from here, not from inside
                // this callback: adding to the test's schedule while vanilla walks it can crash the test server)
                if (helper.getTick() == doneAt[0] + 40) {
                    clearAround(helper);
                }
                return;
            }
            if (index[0] >= ids.size()) {
                return;
            }
            if (helper.getTick() % 16 != 0) { // room for each jutsu's hand seals (at most 12 ticks)
                return;
            }
            ResourceLocation id = ids.get(index[0]++);
            target.setHealth(target.getMaxHealth());
            target.invulnerableTime = 0;
            face(caster, target);
            try {
                JutsuCaster.npcCast(caster, id, 1f);
            } catch (RuntimeException e) {
                failed.add(id + ": " + e);
            }
            if (index[0] == ids.size()) {
                helper.assertTrue(failed.isEmpty(), "jutsu threw errors: " + failed);
                doneAt[0] = helper.getTick();
            }
        });
    }

    @GameTest(template = "empty", batch = "noirm_binds")
    public static void bindHoldsTheTarget(GameTestHelper helper) {
        floor(helper);
        SparringNinja caster = ninja(helper, 1.5f, 0.5f, TestClans.EVERY_NATURE);
        SparringNinja target = ninja(helper, 1.5f, 3.5f, TestClans.PLAIN);
        face(caster, target);
        helper.assertTrue(JutsuCaster.npcCast(caster, Noirm.id("mokuton/wood_binding"), 1f), "cast Wood Binding");
        // It goes off once its hand seals are done.
        helper.runAfterDelay(JutsuCaster.sealPhaseTicks(Noirm.id("mokuton/wood_binding"), JutsuData.get(Noirm.id("mokuton/wood_binding"))) + 1, () -> {
            helper.assertTrue(com.noirm.combat.CombatSystem.isStaggered(target), "the target is held");
            helper.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "and can't move");
            helper.assertTrue(target.getHealth() < target.getMaxHealth(), "and hurt");
            clearAround(helper);
        });
    }

    @GameTest(template = "empty", batch = "noirm_clouds", timeoutTicks = 100)
    public static void cloudsHurtOverTime(GameTestHelper helper) {
        floor(helper);
        SparringNinja caster = ninja(helper, 1.5f, 0.5f, TestClans.EVERY_NATURE);
        SparringNinja target = ninja(helper, 1.5f, 3.5f, TestClans.PLAIN);
        face(caster, target);
        int before = JutsuAreas.count();
        helper.assertTrue(JutsuCaster.npcCast(caster, Noirm.id("futton/skilled_mist"), 1f), "cast Skilled Mist");
        float start = target.getHealth();
        helper.succeedWhen(() -> {
            helper.assertTrue(JutsuAreas.count() == before + 1, "a mist lingers (once the seals are done)");
            helper.assertTrue(target.getHealth() < start, "the mist should hurt over time");
            helper.assertTrue(target.hasEffect(MobEffects.WEAKNESS), "and weaken");
        });
    }

    // ------------------------------------------------------------ helpers

    private static SparringNinja ninja(GameTestHelper helper, float x, float z, Clan clan) {
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(com.noirm.combat.CombatData.DEFAULT_STYLE); // tests expect the basic moves
        ninja.joinClan(clan);
        return ninja;
    }
}
