package com.noirm.science;

import com.noirm.prosthetic.BodyTech;
import com.noirm.prosthetic.ToolBench;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.function.Supplier;

/**
 * What the tool bench builds for science (docs/WAVE_SCIENCE.md): the gauge, training gear, lab reagents and the four
 * machines, from iron, scientific parts, glass and a few extras. On the bench's chat menu ({@code /noirm bench make
 * <what>}).
 */
public final class LabRecipes {
    /** One bench recipe: what it makes (and how many), and what it costs. */
    public record Recipe(String key, Supplier<Item> result, int count, List<Cost> costs) {}

    public record Cost(Supplier<Item> item, int count) {}

    private static Cost c(Supplier<Item> item, int n) {
        return new Cost(item, n);
    }

    private static final Supplier<Item> IRON = () -> Items.IRON_INGOT, GLASS = () -> Items.GLASS, PARTS = () -> BodyTech.SCIENTIFIC_PARTS.get();

    public static final List<Recipe> ALL = List.of(
            new Recipe("chakra_gauge", () -> Science.CHAKRA_GAUGE.get(), 1, List.of(c(IRON, 2), c(PARTS, 1), c(GLASS, 1), c(() -> Items.AMETHYST_SHARD, 1))),
            new Recipe("weighted_suit", () -> Science.WEIGHTED_SUIT.get(), 1, List.of(c(IRON, 8), c(PARTS, 1), c(() -> Items.LEATHER, 2))),
            new Recipe("chakra_drain_band", () -> Science.DRAIN_BAND.get(), 1, List.of(c(IRON, 2), c(PARTS, 2), c(() -> Items.LAPIS_LAZULI, 4))),
            new Recipe("blindfold", () -> Science.BLINDFOLD.get(), 1, List.of(c(() -> Items.BLACK_WOOL, 1), c(() -> Items.STRING, 2))),
            new Recipe("lab_reagent", () -> Science.LAB_REAGENT.get(), 4, List.of(c(PARTS, 1), c(() -> Items.GLASS_BOTTLE, 4), c(() -> Items.REDSTONE, 2),
                    c(() -> Items.SUGAR, 1))),
            new Recipe("simulator_pod", () -> Science.SIMULATOR_POD_ITEM.get(), 1, List.of(c(IRON, 12), c(PARTS, 8), c(GLASS, 6),
                    c(() -> Items.ENDER_PEARL, 1))),
            new Recipe("body_scanner", () -> Science.BODY_SCANNER_ITEM.get(), 1, List.of(c(IRON, 8), c(PARTS, 5), c(GLASS, 4))),
            new Recipe("reflex_trainer", () -> Science.REFLEX_TRAINER_ITEM.get(), 1, List.of(c(IRON, 6), c(PARTS, 3), c(() -> Items.DISPENSER, 1))),
            new Recipe("chakra_press", () -> Science.CHAKRA_PRESS_ITEM.get(), 1, List.of(c(IRON, 6), c(PARTS, 3), c(GLASS, 2), c(() -> Items.LAPIS_BLOCK, 1))));

    private LabRecipes() {}

    public static Recipe byKey(String key) {
        for (Recipe r : ALL) {
            if (r.key().equals(key)) {
                return r;
            }
        }
        return null;
    }

    /** The bench menu's science lines. */
    public static void menu(Player player) {
        player.sendSystemMessage(Component.translatable("bench.noirm.science").withStyle(ChatFormatting.AQUA));
        for (Recipe r : ALL) {
            MutableComponent cost = Component.empty();
            for (Cost c : r.costs()) {
                cost.append(" ").append(Component.literal(c.count() + "× ")).append(Component.translatable(c.item().get().getDescriptionId()));
            }
            String run = "/noirm bench make " + r.key();
            player.sendSystemMessage(Component.literal("  ▸ ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.translatable("bench.noirm.make", r.count(), Component.translatable(r.result().get().getDescriptionId()), cost)
                            .withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, run))
                                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(run))))));
        }
    }

    /** Builds {@code r} at a bench close by, if {@code player} carries what it costs. */
    public static ToolBench.Result make(Player player, Recipe r) {
        if (!ToolBench.near(player)) {
            return ToolBench.Result.NO_BENCH;
        }
        if (!player.getAbilities().instabuild) {
            for (Cost c : r.costs()) {
                if (BodyTech.count(player, c.item().get()) < c.count()) {
                    return ToolBench.Result.NO_MATERIALS;
                }
            }
            for (Cost c : r.costs()) {
                BodyTech.take(player, c.item().get(), c.count());
            }
        }
        ItemStack stack = new ItemStack(r.result().get(), r.count());
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.8f, 1.3f);
        return ToolBench.Result.OK;
    }
}
