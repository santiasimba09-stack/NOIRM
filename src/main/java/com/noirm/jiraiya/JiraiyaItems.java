package com.noirm.jiraiya;

import com.noirm.Noirm;
import com.noirm.master.MasterItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Equipable;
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
 * Jiraiya's items (wave "Jiraiya"; icons: {@code tools/icons/gen_jiraiya_icons.py}): the three Rasengan training
 * aids ({@link RasenganDrill}), the research notebook (the impress test's stories), coded letters (the spy-network
 * chapter), the transformation charm (disguise), and the dedication page (graduation).
 */
public final class JiraiyaItems {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);

    public static final RegistryObject<Item> WATER_BALLOON = ITEMS.register("water_balloon",
            () -> new RasenganDrill.DrillItem(new Item.Properties().stacksTo(16), 1));
    public static final RegistryObject<Item> RUBBER_BALL = ITEMS.register("rubber_ball",
            () -> new RasenganDrill.DrillItem(new Item.Properties().stacksTo(16), 2));
    public static final RegistryObject<Item> PAPER_BALLOON = ITEMS.register("paper_balloon",
            () -> new RasenganDrill.DrillItem(new Item.Properties().stacksTo(16), 3));
    public static final RegistryObject<Item> RESEARCH_NOTEBOOK = ITEMS.register("research_notebook",
            () -> new ImpressTest.NotebookItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> CODED_LETTER = ITEMS.register("coded_letter",
            () -> new MasterItems.Described(new Item.Properties().stacksTo(8), "item.noirm.coded_letter.desc"));
    public static final RegistryObject<Item> TRANSFORMATION_CHARM = ITEMS.register("transformation_charm",
            () -> new Charm(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> DEDICATION_PAGE = ITEMS.register("dedication_page",
            () -> new MasterItems.Described(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC), "item.noirm.dedication_page.desc"));

    private JiraiyaItems() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(JiraiyaItems::creativeTabs);
        Jiraiya.init();
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(WATER_BALLOON);
            event.accept(RUBBER_BALL);
            event.accept(PAPER_BALLOON);
            event.accept(RESEARCH_NOTEBOOK);
            event.accept(CODED_LETTER);
            event.accept(TRANSFORMATION_CHARM);
            event.accept(DEDICATION_PAGE);
        }
    }

    /** The transformation charm: worn on the head, a toad-skin glamour that keeps hunters and ninjas from knowing you ({@link Disguise}). */
    public static class Charm extends MasterItems.Described implements Equipable {
        public Charm(Properties properties) {
            super(properties, "item.noirm.transformation_charm.desc");
        }

        @Override
        public EquipmentSlot getEquipmentSlot() {
            return EquipmentSlot.HEAD;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            return swapWithEquipmentSlot(this, level, player, hand);
        }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tips, TooltipFlag flag) {
            super.appendHoverText(stack, level, tips, flag);
            tips.add(Component.translatable("item.noirm.transformation_charm.how").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
