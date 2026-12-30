package com.noirm.world.ground;

import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Loose earth thrown up by a blow: a slab without an item. The game's own slab asks "is it my item they hold?", and a falling block holds
 * nothing, which is just what this block's item is: it then asked itself for ever and the game crashed when gravel fell on it.
 */
public class TornEarthBlock extends SlabBlock {
    public TornEarthBlock(Properties properties) {
        super(properties);
    }

    /** What falls on it takes its place; nothing is placed into it by hand. */
    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return context.getItemInHand().isEmpty();
    }
}
