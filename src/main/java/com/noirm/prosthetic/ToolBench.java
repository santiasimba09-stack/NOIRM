package com.noirm.prosthetic;

import com.noirm.jutsu.JutsuData;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * The tool bench's menu (clickable lines in chat, each running {@code /noirm bench ...}): make a Kote, make a prosthetic
 * module, record a jutsu you know into a Kote scroll. Every action needs a bench within {@link #REACH} blocks.
 */
public final class ToolBench {
    /** How close a bench must be. */
    public static final int REACH = 4;

    /** How a bench action went. */
    public enum Result { OK, NO_BENCH, NO_MATERIALS, NOT_KNOWN, NOT_RECORDABLE, NO_CHAKRA }

    private ToolBench() {}

    /** Whether a tool bench is within {@link #REACH} blocks of {@code player}. */
    public static boolean near(Player player) {
        BlockPos at = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-REACH, -2, -REACH), at.offset(REACH, 2, REACH))) {
            if (player.level().getBlockState(pos).is(BodyTech.TOOL_BENCH.get())) {
                return true;
            }
        }
        return false;
    }

    private static MutableComponent option(String key, String run, Object... args) {
        return Component.literal("  ▸ ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.translatable(key, args).withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, run))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(run)))));
    }

    /** The bench's main menu. */
    public static void menu(Player player) {
        player.sendSystemMessage(Component.translatable("bench.noirm.header", BodyTech.count(player, BodyTech.SCIENTIFIC_PARTS.get()))
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        player.sendSystemMessage(option("bench.noirm.make_kote", "/noirm bench kote", Kote.KOTE_IRON, Kote.KOTE_PARTS));
        for (Prosthetics.Module m : Prosthetics.Module.values()) {
            player.sendSystemMessage(option("bench.noirm.make_module", "/noirm bench module " + m.key(),
                    Component.translatable("prosthetic.noirm.module." + m.key()), m.parts, Prosthetics.MODULE_IRON));
        }
        player.sendSystemMessage(option("bench.noirm.record", "/noirm bench record", Kote.RECORD_PAPER, Kote.RECORD_PARTS,
                Math.round(Kote.RECORD_CHAKRA)));
        com.noirm.science.LabRecipes.menu(player); // the gauge, training gear, reagents, lab machines (docs/WAVE_SCIENCE.md)
    }

    /** The jutsu {@code player} could record, as clickable lines. */
    public static void recordMenu(Player player, ShinobiData data) {
        List<ResourceLocation> ids = recordableKnown(data);
        player.sendSystemMessage(Component.translatable(ids.isEmpty() ? "bench.noirm.record_none" : "bench.noirm.record_header")
                .withStyle(ChatFormatting.AQUA));
        for (ResourceLocation id : ids) {
            player.sendSystemMessage(option("bench.noirm.record_line", "/noirm bench record " + id,
                    Component.translatable("jutsu." + id.getNamespace() + "." + id.getPath().replace('/', '.')),
                    data.jutsu().masteryLevel(id), com.noirm.jutsu.JutsuBook.maxMastery(id)));
        }
    }

    /** Known jutsu that a scroll can hold, sorted. */
    public static List<ResourceLocation> recordableKnown(ShinobiData data) {
        List<ResourceLocation> ids = new ArrayList<>();
        for (ResourceLocation id : data.jutsu().known()) {
            if (Kote.recordable(id)) {
                ids.add(id);
            }
        }
        ids.sort(null);
        return ids;
    }

    private static boolean pay(Player player, int iron, int parts, int paper) {
        if (player.getAbilities().instabuild) {
            return true;
        }
        if (BodyTech.count(player, Items.IRON_INGOT) < iron || BodyTech.count(player, BodyTech.SCIENTIFIC_PARTS.get()) < parts
                || BodyTech.count(player, Items.PAPER) < paper) {
            return false;
        }
        BodyTech.take(player, Items.IRON_INGOT, iron);
        BodyTech.take(player, BodyTech.SCIENTIFIC_PARTS.get(), parts);
        BodyTech.take(player, Items.PAPER, paper);
        return true;
    }

    private static void give(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.8f, 1.1f);
    }

    public static Result makeKote(Player player) {
        if (!near(player)) {
            return Result.NO_BENCH;
        }
        if (!pay(player, Kote.KOTE_IRON, Kote.KOTE_PARTS, 0)) {
            return Result.NO_MATERIALS;
        }
        give(player, new ItemStack(BodyTech.KOTE.get()));
        return Result.OK;
    }

    public static Result makeModule(Player player, Prosthetics.Module module) {
        if (!near(player)) {
            return Result.NO_BENCH;
        }
        if (!pay(player, Prosthetics.MODULE_IRON, module.parts, 0)) {
            return Result.NO_MATERIALS;
        }
        give(player, ModuleItem.of(module));
        return Result.OK;
    }

    /** Records {@code id} into a scroll; the tier follows your mastery ({@link Kote#recordTier}). */
    public static Result record(Player player, ResourceLocation id) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (!near(player)) {
            return Result.NO_BENCH;
        }
        if (data == null || !data.jutsu().knows(id) || JutsuData.get(id) == null) {
            return Result.NOT_KNOWN;
        }
        if (!Kote.recordable(id)) {
            return Result.NOT_RECORDABLE;
        }
        boolean free = player.getAbilities().instabuild;
        if (!free && data.getChakra() < Kote.RECORD_CHAKRA) {
            return Result.NO_CHAKRA;
        }
        if (!pay(player, 0, Kote.RECORD_PARTS, Kote.RECORD_PAPER)) {
            return Result.NO_MATERIALS;
        }
        if (!free) {
            data.setChakra(data.getChakra() - Kote.RECORD_CHAKRA);
            data.markPowersDirty();
        }
        Kote.Tier tier = Kote.recordTier(data, id, player.getRandom());
        give(player, Kote.scroll(id, tier));
        player.sendSystemMessage(Component.translatable("bench.noirm.recorded", KoteScrollItem.line(id, tier)));
        return Result.OK;
    }
}
