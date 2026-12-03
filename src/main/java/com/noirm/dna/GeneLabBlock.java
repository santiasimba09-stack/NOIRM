package com.noirm.dna;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The gene lab (docs/WAVE_DNA.md). With a sample (or cells): use to store it; sneak + use to start the implant
 * procedure. Empty hand: use takes the last one out; sneak + use lists what's inside. During a procedure any
 * use is a beat of the minigame ({@link LabProcedure}).
 */
public class GeneLabBlock extends BaseEntityBlock {
    public GeneLabBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GeneLabBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer server) || !(level.getBlockEntity(pos) instanceof GeneLabBlockEntity lab)) {
            return InteractionResult.PASS;
        }
        interact(server, lab, player.getMainHandItem());
        return InteractionResult.CONSUME;
    }

    /** What a right-click does (public for tests). */
    public static void interact(ServerPlayer player, GeneLabBlockEntity lab, ItemStack held) {
        if (LabProcedure.running(player) != null) {
            LabProcedure.act(player);
            return;
        }
        boolean dna = Samples.isSample(held) || held.is(DnaRegistry.HASHIRAMA_CELLS.get());
        Level level = player.level();
        if (dna && player.isShiftKeyDown()) {
            if (Samples.isSample(held) && Samples.spoiled(held, level.getGameTime())) {
                player.displayClientMessage(Component.translatable("message.noirm.dna.spoiled"), true);
                return;
            }
            ItemStack taken = held.split(1);
            LabProcedure.start(player, lab.getBlockPos(), taken);
        } else if (dna) {
            if (lab.store(held)) {
                held.shrink(1);
                level.playSound(null, lab.getBlockPos(), SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.8f, 1.2f);
                player.displayClientMessage(Component.translatable("message.noirm.dna.lab_stored", lab.samples().size(),
                        GeneLabBlockEntity.SLOTS), true);
            } else {
                player.displayClientMessage(Component.translatable("message.noirm.dna.lab_full"), true);
            }
        } else if (held.isEmpty() && player.isShiftKeyDown()) {
            list(player, lab);
        } else if (held.isEmpty()) {
            ItemStack out = lab.takeLast();
            if (out.isEmpty()) {
                player.displayClientMessage(Component.translatable("message.noirm.dna.lab_empty"), true);
            } else {
                player.setItemInHand(InteractionHand.MAIN_HAND, out);
                level.playSound(null, lab.getBlockPos(), SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.8f, 1.2f);
            }
        }
    }

    private static void list(ServerPlayer player, GeneLabBlockEntity lab) {
        long now = player.level().getGameTime();
        player.sendSystemMessage(Component.translatable("message.noirm.dna.lab_header", lab.samples().size(), GeneLabBlockEntity.SLOTS)
                .withStyle(ChatFormatting.AQUA));
        for (ItemStack stack : lab.samples()) {
            player.sendSystemMessage(Samples.isSample(stack)
                    ? Component.translatable("message.noirm.dna.lab_line", stack.getHoverName(), Math.round(Samples.purity(stack, now) * 100))
                    : Component.literal(" - ").append(stack.getHoverName()).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        player.sendSystemMessage(Component.translatable("message.noirm.dna.lab_help").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof GeneLabBlockEntity lab) {
                lab.drain().forEach(stack -> net.minecraft.world.Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5,
                        pos.getZ() + 0.5, stack));
            }
            if (level instanceof ServerLevel server) {
                LabProcedure.labGone(server, pos);
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
