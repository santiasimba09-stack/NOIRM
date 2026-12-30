package com.noirm.living.origin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What a family does for a living ({@code data/noirm/family/<id>.json}, {@code /reload}; docs/WAVE_ROOTS.md): the blocks in its corner
 * of the house and what a parent hands you now and then. What growing up with it leaves in you is the answer to the childhood
 * question "family" ({@code data/noirm/childhood/family.json}), whose choices have the same ids.
 */
public final class FamilyTrades {
    public record Gift(String item, int count) {
        static final Codec<Gift> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("item").forGetter(Gift::item),
                Codec.INT.optionalFieldOf("count", 1).forGetter(Gift::count)).apply(i, Gift::new));

        public ItemStack stack() {
            Item item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(this.item));
            return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item, Math.max(1, count));
        }
    }

    /** @param corner up to four blocks: two along the front wall, one beside them, one on top of the first */
    public record Trade(List<String> corner, List<Gift> gifts) {
        static final Codec<Trade> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.listOf().fieldOf("corner").forGetter(Trade::corner),
                Gift.CODEC.listOf().fieldOf("gifts").forGetter(Trade::gifts)).apply(i, Trade::new));

        public List<Block> blocks() {
            return corner.stream().map(id -> ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse(id))).map(b -> b == null ? Blocks.AIR : b).toList();
        }

        public ItemStack gift(RandomSource random) {
            return gifts.isEmpty() ? ItemStack.EMPTY : gifts.get(random.nextInt(gifts.size())).stack();
        }
    }

    private static final Trade NONE = new Trade(List.of(), List.of());
    private static Map<String, Trade> trades = Map.of();

    private FamilyTrades() {}

    public static Map<String, Trade> all() {
        return trades;
    }

    public static Trade get(String id) {
        return trades.getOrDefault(id, NONE);
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
    public static final class FamilyTradeLoading {
        private FamilyTradeLoading() {}

        @SubscribeEvent
        public static void loadFamilyTrades(AddReloadListenerEvent event) {
            event.addListener(new CodecJsonLoader<>("family", Trade.CODEC, loaded -> {
                Map<String, Trade> byId = new TreeMap<>();
                loaded.forEach((id, t) -> byId.put(id.getPath(), t));
                trades = byId;
            }));
        }
    }
}
