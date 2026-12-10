package com.noirm.prosthetic;

import com.noirm.Noirm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Scientific ninja tools (docs/WAVE_GENETICS.md, G2 part 2): scientific parts, prosthetic modules, the Kote and its
 * scrolls, and the tool bench they're made at. Icons and the bench's faces come from {@code tools/bodygen/gen_bodytech.py}.
 */
public final class BodyTech {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, Noirm.MOD_ID);

    public static final RegistryObject<Block> TOOL_BENCH = BLOCKS.register("tool_bench",
            () -> new ToolBenchBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5f, 6f).sound(SoundType.METAL)));
    public static final RegistryObject<Item> TOOL_BENCH_ITEM = ITEMS.register("tool_bench",
            () -> new BlockItem(TOOL_BENCH.get(), new Item.Properties()));
    /** Gears, wire and chakra conductors: what prosthetics, modules and Kotes are built from (and repaired with). */
    public static final RegistryObject<Item> SCIENTIFIC_PARTS = ITEMS.register("scientific_parts",
            () -> new ScientificPartsItem(new Item.Properties()));
    public static final RegistryObject<Item> PROSTHETIC_MODULE = ITEMS.register("prosthetic_module",
            () -> new ModuleItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> KOTE = ITEMS.register("kote",
            () -> new KoteItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> KOTE_SCROLL = ITEMS.register("kote_scroll",
            () -> new KoteScrollItem(new Item.Properties().stacksTo(16)));

    private BodyTech() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(BodyTech::creativeTabs);
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(KOTE);
            for (Prosthetics.Module m : Prosthetics.Module.values()) {
                event.accept(ModuleItem.of(m));
            }
        } else if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(SCIENTIFIC_PARTS);
        } else if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(TOOL_BENCH_ITEM);
        }
    }

    /** How many of {@code item} {@code player} carries. */
    public static int count(Player player, Item item) {
        int n = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(item)) {
                n += stack.getCount();
            }
        }
        return n;
    }

    /** Takes {@code n} of {@code item}; false (and nothing taken) if there aren't enough. */
    public static boolean take(Player player, Item item, int n) {
        if (count(player, item) < n) {
            return false;
        }
        for (ItemStack stack : player.getInventory().items) {
            if (n <= 0) {
                break;
            }
            if (stack.is(item)) {
                int t = Math.min(n, stack.getCount());
                stack.shrink(t);
                n -= t;
            }
        }
        return true;
    }
}
