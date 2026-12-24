package com.noirm.gear;

import com.noirm.Noirm;
import com.noirm.rinnegan.RinnePath;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The wheel coat: long, charcoal, closed with small black rods, a wheel of pale thread on the back, lined in the colour of one path. */
public class WheelCoatItem extends GearItem {
    public static final String PATH = "Path";
    private static final Map<Integer, List<Drapes.Part>> CUTS = new ConcurrentHashMap<>();

    public WheelCoatItem(Properties properties) {
        super(GearMaterial.PADDED, ArmorItem.Type.CHESTPLATE, "wheel_coat_deva", properties);
    }

    /** One with the lining of {@code path}. */
    public static ItemStack of(RinnePath path) {
        ItemStack coat = new ItemStack(NoirmGear.WHEEL_COAT.get());
        coat.getOrCreateTag().putInt(PATH, path.ordinal());
        return coat;
    }

    public static RinnePath path(ItemStack stack) {
        return stack.hasTag() ? RinnePath.byId(stack.getTag().getInt(PATH)) : RinnePath.DEVA;
    }

    /** What hangs from {@code stack}: for one of these, in its own path's cloth. */
    public static List<Drapes.Part> cut(ItemStack stack, List<Drapes.Part> parts) {
        if (!(stack.getItem() instanceof WheelCoatItem)) {
            return parts;
        }
        RinnePath path = path(stack);
        return CUTS.computeIfAbsent(path.ordinal(), id -> parts.stream().map(p -> new Drapes.Part(p.kind(),
                new ResourceLocation(p.texture().getNamespace(), p.texture().getPath().replace("wheel_coat_deva", "wheel_coat_" + path.key())), p.length(), p.width(), p.wrap(), p.flare(),
                p.top(), p.open(), p.panels(), p.height(), p.stiff(), p.shape(), p.tinted())).toList());
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return Noirm.MOD_ID + ":textures/models/armor/wheel_coat_" + path(stack).key() + "_layer_1.png";
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        RinnePath path = path(stack);
        tooltip.add(Component.translatable("item.noirm.wheel_coat.of", Component.translatable("path.noirm." + path.key())).withStyle(s -> s.withColor(path.color())));
        tooltip.add(Component.translatable("item.noirm.wheel_coat.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
