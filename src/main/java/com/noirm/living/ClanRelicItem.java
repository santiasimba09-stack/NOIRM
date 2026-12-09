package com.noirm.living;

import com.noirm.economy.Ryo;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * A clan's relic (docs/WAVE_UNIQUE.md, "last of your blood"), found in the ruins the world roll hides for nearly
 * extinct clans, or a parent's heirloom. Used by someone of that clan: it teaches a clan technique they lack (or, if
 * they know them all, raises their best stat by 2). Anyone else sells it for ryo when they use it.
 */
public class ClanRelicItem extends Item {
    public static final String CLAN = "Clan";
    public static final String HEIRLOOM = "Heirloom";

    public ClanRelicItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(String clanId, String heirloomOf) {
        ItemStack stack = new ItemStack(LivingItems.CLAN_RELIC.get());
        stack.getOrCreateTag().putString(CLAN, clanId);
        if (heirloomOf != null && !heirloomOf.isEmpty()) {
            stack.getOrCreateTag().putString(HEIRLOOM, heirloomOf);
        }
        return stack;
    }

    public static String clanOf(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getString(CLAN) : "";
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        Component result = useRelic(sp, stack);
        player.sendSystemMessage(result);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 0.8f);
        return InteractionResultHolder.consume(stack);
    }

    /** What using the relic does for {@code player} (the message to show). */
    public static Component useRelic(ServerPlayer player, ItemStack stack) {
        String clan = clanOf(stack);
        String name = Lineage.clanName(player.server, clan);
        if (stack.hasTag() && stack.getTag().contains(HEIRLOOM)) {
            com.noirm.living.origin.Origins.finish(player, "read_letter"); // the orphan's first quest: open the keepsake
        }
        if (!Lineage.clans(player).contains(clan)) {
            int ryo = com.noirm.config.NoirmConfig.ryoReward(LivingData.integer("last_of_clan.relic_ryo", 600));
            Ryo.give(player, ryo);
            return Component.translatable("item.noirm.clan_relic.sold", name, Ryo.format(ryo)).withStyle(ChatFormatting.GOLD);
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return Component.empty();
        }
        for (ResourceLocation id : com.noirm.traits.ClanJutsu.of(clan)) {
            if (!data.jutsu().knows(id) && data.jutsu().learn(id, false)) {
                data.markDirty();
                data.markPowersDirty();
                return Component.translatable("item.noirm.clan_relic.taught", name, Component.translatable("jutsu.noirm." + id.getPath()))
                        .withStyle(ChatFormatting.AQUA);
            }
        }
        float[] stats = {data.getTaijutsu(), data.getSpeed(), data.getControl(), data.getReserves(), data.getWillpower()};
        int best = 0;
        for (int i = 1; i < stats.length; i++) {
            best = stats[i] > stats[best] ? i : best;
        }
        float v = Math.min(ShinobiData.MAX_STAT, stats[best] + 2f);
        switch (best) {
            case 0 -> data.setTaijutsu(v);
            case 1 -> data.setSpeed(v);
            case 2 -> data.setControl(v);
            case 3 -> data.setReserves(v);
            default -> data.setWillpower(v);
        }
        data.markDirty();
        data.markPowersDirty();
        return Component.translatable("item.noirm.clan_relic.stat", name).withStyle(ChatFormatting.AQUA);
    }

    @Override
    public Component getName(ItemStack stack) {
        String clan = clanOf(stack);
        if (clan.isEmpty()) {
            return super.getName(stack);
        }
        String key = stack.getTag().contains(HEIRLOOM) ? "item.noirm.clan_relic.heirloom" : "item.noirm.clan_relic.of";
        return Component.translatable(key, Component.translatableWithFallback("clan.noirm." + clan, clan));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        if (stack.hasTag() && stack.getTag().contains(HEIRLOOM)) {
            tooltip.add(Component.translatable("item.noirm.clan_relic.from", stack.getTag().getString(HEIRLOOM)).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("item.noirm.clan_relic.tip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
