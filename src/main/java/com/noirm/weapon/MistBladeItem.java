package com.noirm.weapon;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeMod;

import java.util.List;
import java.util.UUID;

/**
 * One of the seven blades of the Seven Swordsmen of the Mist (docs/WAVE_UNIQUE.md, "The Seven Swordsmen"): taken from
 * its swordsman. Each has its own {@link Power}; what it does is in {@link MistBladeEvents}, its numbers in
 * {@code data/noirm/living/tuning.json} ({@code blades.*}).
 */
public class MistBladeItem extends SwordItem implements WeaponMoves.Armed {
    public enum Power {
        /** Kubikiribōchō: heals on hits, rebuilds itself from the blood (whole again on a kill). */
        BLOOD_MEND,
        /** Samehada: eats chakra and feeds it to its wielder. */
        DEVOUR,
        /** Kiba: lightning stuns, and an arc jumps to a second enemy. */
        TWIN_THUNDER,
        /** Nuibari: the wire stitches the target in place, then draws it in. */
        NEEDLE,
        /** Kabutowari: smashes guards. */
        SPLIT,
        /** Shibuki: the tags on the blade blow up on a hit (now and then). */
        BLAST,
        /** Hiramekarei: hits store chakra; right click lets it out as a blade wave. */
        STORE,
        // The other great weapons of the old stories (0.65.0): one of each in a world, and mostly nobody knows where.
        /** The Raijin sword: a blade of lightning; what guards it is cut through. */
        RAIJIN,
        /** The Totsuka blade: an ethereal edge; it seals what it runs through. */
        TOTSUKA,
        /** The Seven Star Sword: curses the words the Golden Rope draws out. */
        SEVEN_STAR,
        /** The Banana Palm Fan: all five natures, one sweep each, for a sea of chakra. */
        BANANA_FAN,
        /** The Golden Rope: whoever it touches leaves their word-soul on it. */
        GOLDEN_ROPE,
        /** The Crimson Gourd: takes in whoever the sword has cursed. */
        GOURD;

        public boolean mist() {
            return ordinal() <= STORE.ordinal();
        }
    }

    private static final UUID REACH_ID = UUID.fromString("5c1e7a2d-3b4f-4e6a-9d8c-7f1a2b3c4d5e");

    private final Moveset moveset;
    private final Power power;
    private final Multimap<Attribute, AttributeModifier> modifiers;

    public MistBladeItem(int damage, float speed, Moveset moveset, double reach, Power power) {
        super(WeaponTiers.LEGENDARY, damage, speed, new Properties().rarity(Rarity.EPIC).fireResistant());
        this.moveset = moveset;
        this.power = power;
        @SuppressWarnings("deprecation")
        Multimap<Attribute, AttributeModifier> base = super.getDefaultAttributeModifiers(EquipmentSlot.MAINHAND);
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.<Attribute, AttributeModifier>builder().putAll(base);
        if (reach > 0) {
            builder.put(ForgeMod.ENTITY_REACH.get(), new AttributeModifier(REACH_ID, "Blade reach", reach, AttributeModifier.Operation.ADDITION));
        }
        modifiers = builder.build();
    }

    public Power power() {
        return power;
    }

    @Override
    public Moveset moveset() {
        return moveset;
    }

    @Override
    @SuppressWarnings("deprecation")
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND ? modifiers : super.getDefaultAttributeModifiers(slot);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (power == Power.STORE && hand == InteractionHand.MAIN_HAND) {
            if (!level.isClientSide()) {
                MistBladeEvents.release(player, stack);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(power.mist() ? "tooltip.noirm.mist_blade" : power == Power.RAIJIN || power == Power.TOTSUKA ? "tooltip.noirm.legend_blade" : "tooltip.noirm.sage_tool").withStyle(ChatFormatting.DARK_AQUA));
        tooltip.add(Component.translatable("tooltip.noirm.mist_blade." + power.name().toLowerCase(java.util.Locale.ROOT))
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.noirm.great." + power.name().toLowerCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.GRAY));
        if (power == Power.STORE) {
            tooltip.add(Component.translatable("tooltip.noirm.mist_blade.stored", MistBladeEvents.stored(stack))
                    .withStyle(ChatFormatting.AQUA));
        }
    }
}
