package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import com.noirm.registry.NoirmEntities;
import com.noirm.wear.Folk;
import com.noirm.wear.Wardrobe;
import com.noirm.wear.WearSlot;
import com.noirm.wear.Uniforms;
import com.noirm.wear.Worn;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** How villagers and ninjas dress ({@code data/noirm/wear/folk.json}). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FolkGameTests {
    private FolkGameTests() {}

    /** Every garment the lists name exists. */
    @GameTest(template = "empty", batch = "noirm_folk_data")
    public static void everyOutfitExists(GameTestHelper helper) {
        for (String line : Folk.everyLine()) {
            for (String one : line.split(" ")) {
                String id = one.split("#")[0];
                helper.assertTrue(id.isEmpty() || Wardrobe.garment(id) != null, "a garment named " + id + " in '" + line + "'");
            }
        }
        helper.succeed();
    }

    /** A villager is dressed for their village and their work, always the same; a yukata on a festival; ninjas have something of their own. */
    @GameTest(template = "empty", batch = "noirm_folk_dress")
    public static void peopleDress(GameTestHelper helper) {
        floor(helper);
        var level = helper.getLevel();
        long before = level.getDayTime();
        BlockPos home = helper.absolutePos(new BlockPos(1, 1, 1));
        try {
            level.setDayTime(2000);
            Set<String> seen = new HashSet<>();
            for (String style : List.of("leaf", "sand", "snow", "mist", "cloud", "stone")) {
                VillageMerchant one = helper.spawnWithNoFreeWill(NoirmEntities.VILLAGE_MERCHANT.get(), 1.5f, 1f, 1.5f);
                one.setup(VillageMerchant.Role.CIVILIAN, 0, home, home, 4);
                one.setStyle(style);
                one.dress();
                List<Worn> clothes = Folk.read(one.clothes());
                helper.assertTrue(clothes.size() >= 3, style + ": " + one.clothes());
                helper.assertTrue(clothes.stream().map(w -> w.garment().slot()).anyMatch(s -> s == WearSlot.TOP || s == WearSlot.UNDER || s == WearSlot.CLOAK), "a top: " + one.clothes());
                String first = one.clothes();
                one.dress();
                helper.assertTrue(first.equals(one.clothes()), "the same again: " + first + " / " + one.clothes());
                seen.add(first);
                level.setDayTime(24000L * (Folk.FESTIVAL_DAYS - 1) + 9000);
                one.dress();
                helper.assertTrue(one.clothes().startsWith("yukata"), "a yukata for the festival: " + one.clothes());
                level.setDayTime(2000);
                one.discard();
            }
            helper.assertTrue(seen.size() >= 5, "the villages differ: " + seen);
            int dressed = 0;
            for (int i = 0; i < 12; i++) {
                SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 1.5f);
                ninja.setGearRolled(true);
                dressed += Folk.of(ninja).isEmpty() ? 0 : 1;
                ninja.discard();
            }
            helper.assertTrue(dressed > 8, "ninjas have gloves, wraps, a pouch: " + dressed + " of 12");
        } finally {
            level.setDayTime(before);
        }
        clearAround(helper);
        helper.succeed();
    }

    /** What clothes say: the loudest of them; and who takes you for one of theirs. */
    @GameTest(template = "empty", batch = "noirm_uniforms")
    public static void clothesSayWhoYouAre(GameTestHelper helper) {
        SparringNinja sand = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 0.5f, 1f, 0.5f), other = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 2.5f, 1f, 2.5f);
        for (SparringNinja n : List.of(sand, other)) {
            n.setGearRolled(true);
            for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                n.setItemSlot(slot, net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
        helper.assertTrue(Uniforms.of(sand).sign() == Uniforms.Sign.NONE, "bare: nothing");
        var chest = net.minecraft.world.entity.EquipmentSlot.CHEST;
        sand.setItemSlot(chest, new net.minecraft.world.item.ItemStack(com.noirm.gear.NoirmGear.VEST_SAND.get()));
        other.setItemSlot(chest, new net.minecraft.world.item.ItemStack(com.noirm.gear.NoirmGear.VEST_SAND.get()));
        helper.assertTrue(Uniforms.of(sand).equals(new Uniforms.Colours(Uniforms.Sign.VILLAGE, com.noirm.world.village.VillagePalette.SAND)), "the Sand's vest");
        helper.assertFalse(Uniforms.fooled(sand, other), "too near to be fooled");
        other.moveTo(other.getX() + 20, other.getY(), other.getZ());
        helper.assertTrue(Uniforms.fooled(sand, other), "from afar: one of ours");
        other.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(com.noirm.gear.NoirmGear.KAGE_HAT_RED.get()));
        helper.assertTrue(Uniforms.of(other).sign() == Uniforms.Sign.KAGE, "the hat is louder than the vest");
        helper.assertFalse(Uniforms.fooled(sand, other), "nobody takes a Kage for one of the guards");
        sand.discard();
        other.discard();
        for (com.noirm.mission.PlayerRank rank : com.noirm.mission.PlayerRank.values()) {
            for (var village : com.noirm.world.village.VillagePalette.values()) {
                int n = com.noirm.wear.UniformBringer.uniform(rank, village).size();
                helper.assertTrue(rank == com.noirm.mission.PlayerRank.ACADEMY ? n == 0 : n > 0, rank + " of " + village + ": " + n);
            }
        }
        helper.succeed();
    }
}
