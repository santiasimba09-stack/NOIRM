package com.noirm.workout;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A barrel with two leather pads: put your elbow on it and see who takes you on ({@link ArmWrestle}). */
public class ArmBarrel extends Block {
    public ArmBarrel(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer server) {
            ArmWrestle.ask(server, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
