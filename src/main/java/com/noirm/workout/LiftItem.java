package com.noirm.workout;

import com.noirm.registry.NoirmItems;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A made weight (stone lock, ring, bar, hammer, round stone) to set down somewhere; its kilos come along. */
public class LiftItem extends Item {
    private final String lift;
    private final float kilos;

    public LiftItem(String lift, float kilos, Properties properties) {
        super(properties);
        this.lift = lift;
        this.kilos = kilos;
    }

    public String lift() {
        return lift;
    }

    public float kilos(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains("Kilos") ? Math.max(1f, stack.getTag().getFloat("Kilos")) : kilos;
    }

    /** The item of a weight, or nothing for rough stones. */
    public static ItemStack of(Lift lift, float kilos) {
        for (var item : NoirmItems.LIFTS) {
            if (item.get() instanceof LiftItem l && l.lift.equals(lift.id())) {
                ItemStack stack = new ItemStack(l);
                if (Math.abs(kilos - l.kilos) > 0.1f) {
                    stack.getOrCreateTag().putFloat("Kilos", kilos);
                }
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        float yaw = context.getPlayer() == null ? 0f : Math.round(context.getPlayer().getYRot() / 45f) * 45f;
        LiftEntity e = LiftEntity.make(level, Lift.get(lift), kilos(context.getItemInHand()), new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5), yaw);
        if (!level.noCollision(e, e.getBoundingBox().deflate(0.15, 0, 0.15))) {
            return InteractionResult.FAIL;
        }
        level.addFreshEntity(e);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1f, 0.6f);
        if (context.getPlayer() == null || !context.getPlayer().getAbilities().instabuild) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal(LiftEntity.kilos(kilos(stack))).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.noirm.lift").withStyle(ChatFormatting.DARK_GRAY));
    }
}
