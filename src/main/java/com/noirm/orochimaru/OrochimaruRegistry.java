package com.noirm.orochimaru;

import com.noirm.Noirm;
import com.noirm.master.MasterItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The Orochimaru wave's effects, items and blocks (docs/WAVE_OROCHIMARU.md). The Curse Mark's stages are mob effects so
 * they reach the marked player's client by themselves (no new packet): the client draws the spreading marks from them.
 * None of them is cured by milk.
 */
public final class OrochimaruRegistry {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, Noirm.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, Noirm.MOD_ID);

    /** Level 1: the marks spread; +15 % damage and speed; chakra erodes ({@link CurseMark}). */
    public static final RegistryObject<MobEffect> CURSE_MARK_1 = EFFECTS.register("curse_mark_1", () -> new Lasting(MobEffectCategory.BENEFICIAL, 0x2A0A2E)
            .addAttributeModifier(Attributes.ATTACK_DAMAGE, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f01", 0.15, AttributeModifier.Operation.MULTIPLY_TOTAL)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f02", 0.15, AttributeModifier.Operation.MULTIPLY_TOTAL));
    /** Level 2: the transformation; +40 % damage, +4 armour, +10 % speed. */
    public static final RegistryObject<MobEffect> CURSE_MARK_2 = EFFECTS.register("curse_mark_2", () -> new Lasting(MobEffectCategory.BENEFICIAL, 0x4A4048)
            .addAttributeModifier(Attributes.ATTACK_DAMAGE, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f03", 0.40, AttributeModifier.Operation.MULTIPLY_TOTAL)
            .addAttributeModifier(Attributes.ARMOR, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f04", 4.0, AttributeModifier.Operation.ADDITION)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f05", 0.10, AttributeModifier.Operation.MULTIPLY_TOTAL));
    /** After level 2: spent; −30 % speed, −20 % damage. */
    public static final RegistryObject<MobEffect> CURSE_EXHAUSTION = EFFECTS.register("curse_exhaustion", () -> new Lasting(MobEffectCategory.HARMFUL, 0x3A3036)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f06", -0.30, AttributeModifier.Operation.MULTIPLY_TOTAL)
            .addAttributeModifier(Attributes.ATTACK_DAMAGE, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f07", -0.20, AttributeModifier.Operation.MULTIPLY_TOTAL));
    /** The Mark has you: the client tints the screen; the server drags your aim and swings for you. */
    public static final RegistryObject<MobEffect> CURSE_TAKEOVER = EFFECTS.register("curse_takeover", () -> new Lasting(MobEffectCategory.HARMFUL, 0x5A0A1A)
            .addAttributeModifier(Attributes.ATTACK_DAMAGE, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f08", 0.20, AttributeModifier.Operation.MULTIPLY_TOTAL));
    /** The Mark's fever in the trial (drawn as the marks crawling). */
    public static final RegistryObject<MobEffect> MARK_FEVER = EFFECTS.register("mark_fever", () -> new Lasting(MobEffectCategory.HARMFUL, 0x3A1A40));
    /** A failed trial: −10 % max health and damage for 3 days (never death). */
    public static final RegistryObject<MobEffect> SNAKE_WEAKNESS = EFFECTS.register("snake_weakness", () -> new Lasting(MobEffectCategory.HARMFUL, 0x6A6A5A)
            .addAttributeModifier(Attributes.MAX_HEALTH, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f09", -0.10, AttributeModifier.Operation.MULTIPLY_TOTAL)
            .addAttributeModifier(Attributes.ATTACK_DAMAGE, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f0a", -0.10, AttributeModifier.Operation.MULTIPLY_TOTAL));
    /** A lost mind fight: −15 % max health and damage for 4 days. */
    public static final RegistryObject<MobEffect> MIND_SCAR = EFFECTS.register("mind_scar", () -> new Lasting(MobEffectCategory.HARMFUL, 0x8A80A0)
            .addAttributeModifier(Attributes.MAX_HEALTH, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f0b", -0.15, AttributeModifier.Operation.MULTIPLY_TOTAL)
            .addAttributeModifier(Attributes.ATTACK_DAMAGE, "6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f0c", -0.15, AttributeModifier.Operation.MULTIPLY_TOTAL));

    /** Shed snake skins: a pale papery layer on the ground (the ring round a lab's hatch). */
    public static final RegistryObject<Block> SHED_SKIN = BLOCKS.register("shed_snake_skin",
            () -> new CarpetBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.1f).sound(SoundType.WOOL).noOcclusion()));
    public static final RegistryObject<Item> SHED_SKIN_ITEM = ITEMS.register("shed_snake_skin",
            () -> new BlockItem(SHED_SKIN.get(), new Item.Properties()));
    /** Door B's sealed scroll: carry it a day without opening it (or open it: he'd love that). */
    public static final RegistryObject<Item> SEALED_SCROLL = ITEMS.register("sealed_scroll",
            () -> new SealedScrollItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    private OrochimaruRegistry() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        EFFECTS.register(modBus);
        modBus.addListener(OrochimaruRegistry::creativeTabs);
        Orochimaru.init();
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            event.accept(SHED_SKIN_ITEM);
        }
    }

    /** An effect milk doesn't wash off. */
    static class Lasting extends MobEffect {
        Lasting(MobEffectCategory category, int colour) {
            super(category, colour);
        }

        @Override
        public List<ItemStack> getCurativeItems() {
            return new ArrayList<>();
        }
    }

    /** The sealed scroll. Opened: its seal broken (kept in NBT), a day's bad luck, and he'll know. */
    public static class SealedScrollItem extends MasterItems.Described {
        public static final String OPENED = "NoirmOpened";

        public SealedScrollItem(Properties properties) {
            super(properties, "item.noirm.sealed_scroll.desc");
        }

        public static boolean opened(ItemStack stack) {
            return stack.hasTag() && stack.getTag().getBoolean(OPENED);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (level.isClientSide() || opened(stack)) {
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            stack.getOrCreateTag().putBoolean(OPENED, true);
            player.addEffect(new MobEffectInstance(MobEffects.UNLUCK, 24000, 0));
            level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 0.6f);
            player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.scroll_opened").withStyle(ChatFormatting.DARK_PURPLE,
                    ChatFormatting.ITALIC));
            return InteractionResultHolder.consume(stack);
        }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tips, TooltipFlag flag) {
            super.appendHoverText(stack, level, tips, flag);
            if (opened(stack)) {
                tips.add(Component.translatable("item.noirm.sealed_scroll.opened").withStyle(ChatFormatting.DARK_RED));
            }
        }
    }
}
