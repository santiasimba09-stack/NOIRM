package com.noirm.workout;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A runner's flag: three or more, one after the other, are a path ({@link Courses}). Touch one to read its best laps. */
public final class Flag extends HorizontalDirectionalBlock {
    private static final VoxelShape SHAPE = box(6.5, 0, 6.5, 9.5, 16, 9.5);

    public Flag(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return net.minecraft.world.phys.shapes.Shapes.empty();
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return canSupportCenter(level, pos.below(), net.minecraft.core.Direction.UP);
    }

    @Override
    public BlockState updateShape(BlockState state, net.minecraft.core.Direction side, BlockState other, net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return side == net.minecraft.core.Direction.DOWN && !canSurvive(state, level, pos) ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity by, ItemStack stack) {
        if (level instanceof ServerLevel server) {
            Courses.Course c = Courses.of(server).set(server, pos);
            if (by instanceof Player player) {
                player.displayClientMessage(Component.translatable(c.flags.size() < 3 ? "message.noirm.course.more" : "message.noirm.course.set", c.flags.size(), Math.round(c.metres())), true);
            }
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!state.is(now.getBlock()) && level instanceof ServerLevel server) {
            Courses.of(server).remove(pos);
        }
        super.onRemove(state, level, pos, now, moving);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            Courses.Course c = Courses.of(server).at(pos);
            if (c == null) {
                c = Courses.of(server).set(server, pos); // one that came with a building
            }
            player.sendSystemMessage(Component.translatable("message.noirm.course.board", c.flags.indexOf(pos) + 1, c.flags.size(), Math.round(c.metres())));
            int i = 1;
            for (Courses.Lap lap : c.best) {
                player.sendSystemMessage(Component.literal("  " + i++ + ".  " + lap.who() + "  " + Running.clock(Math.round(lap.seconds()))));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
