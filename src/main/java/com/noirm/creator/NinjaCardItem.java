package com.noirm.creator;

import com.noirm.Noirm;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

/**
 * A ninja card ({@link NinjaCard}). Right-click to look at it; whoever holds it can. Your own is written anew each time you look, so it
 * always has your rank and what you have learned about yourself. Held out to another player, they see it. A blank one becomes yours.
 */
public final class NinjaCardItem extends Item {
    private static final DeferredRegister<Item> CARDS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);
    public static final RegistryObject<Item> CARD = CARDS.register("ninja_card", () -> new NinjaCardItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> SCISSORS = CARDS.register("hair_scissors", () -> new HairScissorsItem(new Item.Properties().durability(24)));
    private static final String TAG = "NinjaCard";

    private NinjaCardItem(Properties properties) {
        super(properties);
    }

    public static void register(IEventBus modBus) {
        CARDS.register(modBus);
        modBus.addListener(NinjaCardItem::cardTab);
    }

    private static void cardTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(CARD);
            event.accept(SCISSORS);
        }
    }

    /** The card in a stack, or null for a blank one. */
    public static NinjaCard read(ItemStack stack) {
        CompoundTag tag = stack.getTagElement(TAG);
        return tag == null ? null : NinjaCard.load(tag);
    }

    public static void write(ItemStack stack, NinjaCard card) {
        stack.addTagElement(TAG, card.save());
    }

    /** Writes a player's card into the ones they carry, or gives them their first. */
    public static NinjaCard issue(ServerPlayer player) {
        NinjaCard card = NinjaCard.of(player);
        boolean had = false;
        var bag = player.getInventory();
        for (int i = 0; i < bag.getContainerSize(); i++) {
            if (ours(bag.getItem(i), player)) {
                write(bag.getItem(i), card);
                had = true;
            }
        }
        if (!had) {
            ItemStack stack = new ItemStack(CARD.get());
            write(stack, card);
            if (!player.addItem(stack)) {
                player.drop(stack, false);
            }
        }
        return card;
    }

    private static boolean ours(ItemStack stack, Player player) {
        CompoundTag tag = stack.is(CARD.get()) ? stack.getTagElement(TAG) : null;
        return tag != null && tag.getString("Owner").equals(player.getUUID().toString());
    }

    private static NinjaCard look(ItemStack stack, ServerPlayer player) {
        if (stack.getTagElement(TAG) == null || ours(stack, player)) {
            if (ShinobiCapability.get(player).isPresent()) {
                write(stack, NinjaCard.of(player));
            }
        }
        return read(stack);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            NinjaCard card = look(stack, server);
            if (card != null) {
                NoirmNetwork.sendToPlayer(server, new CreatorPackets.OpenCard(card.save(), false));
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof Player)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer server && target instanceof ServerPlayer reader) {
            NinjaCard card = look(stack, server);
            if (card != null) {
                NoirmNetwork.sendToPlayer(reader, new CreatorPackets.OpenCard(card.save(), false));
            }
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide());
    }

    @Override
    public Component getName(ItemStack stack) {
        CompoundTag tag = stack.getTagElement(TAG);
        return tag == null ? super.getName(stack) : Component.translatable("item.noirm.ninja_card.of", tag.getString("Name"));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        CompoundTag tag = stack.getTagElement(TAG);
        if (tag == null) {
            lines.add(Component.translatable("item.noirm.ninja_card.blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        String dream = tag.getString("Dream");
        if (Dreams.known(dream)) {
            lines.add(Dreams.title(dream).copy().withStyle(ChatFormatting.GOLD));
        }
        lines.add(Component.translatable("item.noirm.ninja_card.use").withStyle(ChatFormatting.GRAY));
    }
}
