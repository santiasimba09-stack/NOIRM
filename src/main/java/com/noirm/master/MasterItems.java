package com.noirm.master;

import com.noirm.Noirm;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The canon masters' items (icons: {@code tools/icons/gen_master_icons.py}): the training bell (the bell test; use it
 * on a teammate to hand it over), the joke novel (a gift Kakashi loves), and the master's letter (a graduation
 * keepsake: their recommendation).
 */
public final class MasterItems {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);

    public static final RegistryObject<Item> TRAINING_BELL = ITEMS.register("training_bell",
            () -> new TrainingBellItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> JOKE_NOVEL = ITEMS.register("joke_novel",
            () -> new Described(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON), "item.noirm.joke_novel.desc"));
    public static final RegistryObject<Item> MASTER_LETTER = ITEMS.register("master_letter",
            () -> new Described(new Item.Properties().stacksTo(1).rarity(Rarity.RARE), "item.noirm.master_letter.desc"));

    /** What a messenger hawk brings (living/news). */
    public static final RegistryObject<Item> LETTER = ITEMS.register("letter", () -> new com.noirm.living.news.LetterItem(new Item.Properties().stacksTo(1)));

    private MasterItems() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(MasterItems::creativeTabs);
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(TRAINING_BELL);
            event.accept(JOKE_NOVEL);
            event.accept(MASTER_LETTER);
        }
    }

    /** A plain item with a one-line description. */
    public static class Described extends Item {
        private final String desc;

        public Described(Properties properties, String desc) {
            super(properties);
            this.desc = desc;
        }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tips, TooltipFlag flag) {
            tips.add(Component.translatable(desc).withStyle(ChatFormatting.GRAY));
        }
    }

    /** The bell from the bell test: use it on a teammate to give it to them (you put them first). */
    public static class TrainingBellItem extends Described {
        public TrainingBellItem(Properties properties) {
            super(properties, "item.noirm.training_bell.desc");
        }

        @Override
        public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
            if (player.level().isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            if (BellTest.giveBell(player, target)) {
                stack.shrink(1);
                return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        }
    }
}
