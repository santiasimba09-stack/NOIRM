package com.noirm.gametest;

import static com.noirm.gametest.TestKit.clearAround;
import static com.noirm.gametest.TestKit.face;
import static com.noirm.gametest.TestKit.floor;
import static com.noirm.gametest.TestKit.steady;

import com.noirm.Noirm;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.bounty.BingoEvents;
import com.noirm.dojutsu.BlackFire;
import com.noirm.dojutsu.ColourSealItem;
import com.noirm.dojutsu.EyeTactics;
import com.noirm.dojutsu.MangekyoAbilities;
import com.noirm.dojutsu.MangekyoAbility;
import com.noirm.dojutsu.MangekyoArts;
import com.noirm.dojutsu.MangekyoNpcs;
import com.noirm.dojutsu.MangekyoPattern;
import com.noirm.entity.SparringNinja;
import com.noirm.living.history.NamedUchiha;
import com.noirm.registry.NoirmEntities;
import com.noirm.registry.NoirmItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The Uchiha canon knows by name, how a ninja picks its Mangekyō's powers, and the colour seal. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NamedUchihaGameTests {
    private NamedUchihaGameTests() {}

    @GameTest(template = "empty", batch = "noirm_named_uchiha", timeoutTicks = 60)
    public static void eachNamedUchihaWalksAWorldOnce(GameTestHelper helper) {
        floor(helper);
        ServerLevel level = helper.getLevel();
        BingoBook book = BingoBook.get(level.getServer());
        BlockPos here = helper.absolutePos(new BlockPos(1, 1, 1));
        List<BingoEntry> pages = new ArrayList<>();
        // a day that broke while other tests ran may have brought one already: this one starts from an empty book
        List.copyOf(book.entries()).stream().filter(e -> NamedUchiha.ROLE.equals(e.role)).forEach(book::remove);
        Set<String> who = new HashSet<>();
        try {
            BingoEntry first = NamedUchiha.newDay(level, RandomSource.create(1));
            helper.assertTrue(first != null, "one is about from the first day");
            pages.add(first);
            for (int i = 0; i < 8; i++) {
                BingoEntry next = NamedUchiha.appear(level, RandomSource.create(i), null);
                if (next != null) {
                    pages.add(next);
                }
            }
            pages.forEach(e -> who.add(e.roleData));
            helper.assertTrue(pages.size() == 6 && who.equals(Set.of("itachi", "shisui", "obito", "madara", "izuna", "fugaku")), "each once, then no more: " + who);
            helper.assertTrue(NamedUchiha.newDay(level, RandomSource.create(2)) == null, "and no more on the days after");
            BingoEntry itachi = pages.stream().filter(e -> e.roleData.equals("itachi")).findFirst().orElseThrow();
            BingoEntry read = BingoEntry.load(itachi.save());
            helper.assertTrue(read.given.equals("Itachi Uchiha") && read.look.equals("itachi:1") && read.role.equals(NamedUchiha.ROLE), "a page keeps who it is");
            SparringNinja body = BingoEvents.spawn(level, book, itachi, here);
            helper.assertTrue(body != null && MangekyoNpcs.hasMangekyo(body), "Itachi comes with his eyes");
            MangekyoAbility[] eyes = MangekyoNpcs.abilities(body);
            helper.assertTrue(eyes[0] == MangekyoPattern.ITACHI.left() && eyes[1] == MangekyoPattern.ITACHI.right(), "his own: " + eyes[0] + " " + eyes[1]);
            helper.assertTrue(body.outfit().equals("itachi:1") && body.clanId().equals("uchiha"), "his own face: " + body.outfit());
            body.discard();
        } finally {
            pages.forEach(book::remove);
        }
        clearAround(helper);
        helper.succeed();
    }

    private static SparringNinja eyed(GameTestHelper helper, MangekyoPattern pattern, float x, float z) {
        SparringNinja ninja = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z));
        ninja.joinClan(TestClans.SHARINGAN);
        MangekyoNpcs.makeMangekyo(ninja, RandomSource.create(3), pattern);
        ninja.setHealth(ninja.getMaxHealth());
        return ninja;
    }

    @GameTest(template = "empty", batch = "noirm_eye_tactics", timeoutTicks = 80)
    public static void ninjasPickTheMomentForTheirEyes(GameTestHelper helper) {
        TestKit.clearStrays(helper, 28);
        floor(helper);
        SparringNinja obito = eyed(helper, MangekyoPattern.OBITO, 0.5f, 1.5f);
        SparringNinja foe = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 2.5f, 1f, 1.5f));
        face(obito, foe);
        face(foe, obito);
        float calm = EyeTactics.wish(obito, foe, MangekyoAbility.KAMUI);
        Arrow arrow = new Arrow(helper.getLevel(), foe);
        Vec3 from = foe.getEyePosition(), way = obito.getBoundingBox().getCenter().subtract(from).normalize();
        arrow.moveTo(from.x, from.y, from.z);
        arrow.setDeltaMovement(way.scale(0.8));
        helper.getLevel().addFreshEntity(arrow);
        helper.assertTrue(EyeTactics.wish(obito, foe, MangekyoAbility.KAMUI) > calm + 0.3f, "an arrow on its way calls for Kamui");
        arrow.discard();
        boolean shapes = com.noirm.bounty.NinjaClass.of(obito).ordinal() >= com.noirm.bounty.NinjaClass.A.ordinal();
        helper.assertTrue(EyeTactics.wish(obito, foe, MangekyoAbility.AMATERASU) > 0 == shapes, "too close for black fire, unless it knows the thorns");
        helper.assertTrue(EyeTactics.wish(obito, foe, MangekyoAbility.TSUKUYOMI) > 0.5f, "it meets its eyes");
        foe.setYRot(foe.getYRot() + 180);
        foe.setYHeadRot(foe.getYRot());
        helper.assertTrue(EyeTactics.wish(obito, foe, MangekyoAbility.TSUKUYOMI) == 0, "who looks away can't be caught");
        float before = EyeTactics.wish(obito, foe, MangekyoAbility.YASAKANI);
        obito.setHealth(obito.getMaxHealth() * 0.4f);
        helper.assertTrue(EyeTactics.wish(obito, foe, MangekyoAbility.YASAKANI) > before, "losing, it ties its life to theirs");
        MangekyoArts.raiseThorns(obito, 40);
        helper.assertTrue(EyeTactics.wish(obito, foe, MangekyoAbility.AMATERASU) == 0, "thorns stand: not twice");
        MangekyoArts.reset(obito);
        obito.setHealth(obito.getMaxHealth());
        // and it does use them: Kamui, sooner or later, on someone this close
        obito.setTarget(foe);
        boolean[] used = {false};
        Vec3 stood = foe.position();
        helper.onEachTick(() -> {
            if (!used[0]) {
                obito.setChakra(obito.maxChakra());
                for (int i = 0; i < 8 && !used[0]; i++) {
                    obito.tickCount++;
                    used[0] = EyeTactics.tick(obito, foe, obito.distanceTo(foe));
                }
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(used[0], "it uses its eyes");
            helper.assertTrue(MangekyoAbilities.isPhased(obito) || foe.position().distanceTo(stood) > 1, "Kamui: gone through or thrown away");
            foe.discard();
            obito.discard();
            TestKit.clearStrays(helper, 28);
        });
    }

    @GameTest(template = "empty", batch = "noirm_colour_seal", timeoutTicks = 40)
    public static void aColourSealAndASealingScroll(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoAbility.TSUKUYOMI, MangekyoAbility.KAMUI);
        TransientCraftingContainer grid = new TransientCraftingContainer(new AbstractContainerMenu(MenuType.CRAFTING, 0) {
            @Override
            public ItemStack quickMoveStack(Player p, int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player p) {
                return true;
            }
        }, 3, 3);
        Item[] laid = {Items.RED_DYE, Items.RED_DYE, Items.INK_SAC, Items.YELLOW_DYE, Items.RED_DYE};
        for (int i = 0; i < laid.length; i++) {
            grid.setItem(i, new ItemStack(laid[i]));
        }
        ItemStack seal = helper.getLevel().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, helper.getLevel())
                .map(r -> r.assemble(grid, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
        helper.assertTrue(seal.is(NoirmItems.COLOUR_SEAL.get()), "ink and four dyes make a seal: " + seal);
        int color = ColourSealItem.color(seal);
        helper.assertTrue((color >> 16 & 255) > (color >> 8 & 255) && (color >> 8 & 255) > (color & 255), "an orange red: " + Integer.toHexString(color));
        grid.setItem(4, ItemStack.EMPTY);
        helper.assertTrue(helper.getLevel().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, helper.getLevel())
                .map(r -> !r.assemble(grid, helper.getLevel().registryAccess()).is(NoirmItems.COLOUR_SEAL.get())).orElse(true), "three aren't enough");
        helper.assertTrue(ColourSealItem.apply(player, color) && MangekyoTestKit.data(player).eyes().susanooColor() == color, "the Susanoo takes the colour");
        helper.assertFalse(ColourSealItem.apply(helper.makeMockPlayer(), color), "no Mangekyō, no Susanoo to colour");
        // an empty sealing scroll takes in black flames, once
        ItemStack scroll = new ItemStack(NoirmItems.SEALING_SCROLL.get());
        helper.assertFalse(com.noirm.biju.SealingScrollItem.sealFlames(helper.getLevel(), player, scroll), "nothing to seal yet");
        SparringNinja burning = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 1.5f));
        BlackFire.ignite(burning, null, 1f, 200);
        BlackFire.light(helper.getLevel(), helper.absoluteVec(new Vec3(2.5, 1.1, 2.5)), 0.4f, null);
        helper.assertTrue(com.noirm.biju.SealingScrollItem.sealFlames(helper.getLevel(), player, scroll) && !BlackFire.isBurning(burning), "the scroll swallows the flames");
        burning.discard();
        helper.assertTrue(scroll.isEmpty() || player.getAbilities().instabuild, "and is spent");
        TestKit.clearStrays(helper);
        helper.succeed();
    }
}
