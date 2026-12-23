package com.noirm.dojutsu;

import com.noirm.registry.NoirmItems;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** An ink sac and four dyes, anywhere in the grid: a {@link ColourSealItem} in their mixed colour (the same dye twice weighs twice). */
public class ColourSealRecipe extends CustomRecipe {
    public static final int DYES = 4;

    public ColourSealRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    /** The mixed colour in {@code grid}, or -1 when it isn't this recipe. */
    private static int mix(CraftingContainer grid) {
        int dyes = 0, ink = 0;
        float r = 0, g = 0, b = 0, brightest = 0;
        for (int i = 0; i < grid.getContainerSize(); i++) {
            ItemStack stack = grid.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.is(Items.INK_SAC)) {
                ink++;
            } else if (stack.getItem() instanceof DyeItem dye) {
                float[] c = dye.getDyeColor().getTextureDiffuseColors();
                r += c[0];
                g += c[1];
                b += c[2];
                brightest += Math.max(c[0], Math.max(c[1], c[2]));
                dyes++;
            } else {
                return -1;
            }
        }
        if (ink != 1 || dyes != DYES) {
            return -1;
        }
        // as leather mixes: the average hue, as bright as the dyes were
        float top = Math.max(r, Math.max(g, b)), lift = top <= 0 ? 0 : brightest / DYES / (top / DYES);
        int ri = Math.min(255, Math.round(r / DYES * lift * 255)), gi = Math.min(255, Math.round(g / DYES * lift * 255)),
                bi = Math.min(255, Math.round(b / DYES * lift * 255));
        return ri << 16 | gi << 8 | bi;
    }

    @Override
    public boolean matches(CraftingContainer grid, Level level) {
        return mix(grid) >= 0;
    }

    @Override
    public ItemStack assemble(CraftingContainer grid, RegistryAccess access) {
        int color = mix(grid);
        return color < 0 ? ItemStack.EMPTY : ColourSealItem.withColor(new ItemStack(NoirmItems.COLOUR_SEAL.get()), color);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height > DYES;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return com.noirm.gear.NoirmGear.COLOUR_SEALING.get();
    }
}
