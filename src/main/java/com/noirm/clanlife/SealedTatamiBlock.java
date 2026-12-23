package com.noirm.clanlife;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The seventh mat in the Naka shrine: it slides away for an open Sharingan ({@link NakaHall}) and back again when nobody is on the way down. */
public class SealedTatamiBlock extends RotatedPillarBlock {
    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    private static final int STAYS_OPEN = 160;
    /** Open, it's still there to be found by the hand that closes it: a thin edge at the bottom. */
    private static final VoxelShape EDGE = Block.box(0, 0, 0, 16, 1, 16);

    public SealedTatamiBlock(Properties properties) {
        super(properties.dynamicShape());
        registerDefaultState(defaultBlockState().setValue(OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? EDGE : Shapes.block();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? Shapes.empty() : Shapes.block();
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(OPEN) ? Shapes.empty() : Shapes.block();
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return state.getValue(OPEN) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    public boolean isLadder(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos, LivingEntity entity) {
        return state.getValue(OPEN);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && hand == InteractionHand.MAIN_HAND) {
            NakaHall.touch(server, pos, state);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    static void slide(ServerLevel level, BlockPos pos, BlockState state, boolean open) {
        if (state.getValue(OPEN) != open) {
            level.setBlock(pos, state.setValue(OPEN, open), 3);
            level.playSound(null, pos, SoundEvents.BAMBOO_WOOD_DOOR_OPEN, SoundSource.BLOCKS, 0.9f, open ? 0.55f : 0.45f);
            level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.25f, 0.5f);
        }
        if (open) {
            level.scheduleTick(pos, state.getBlock(), STAYS_OPEN);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(OPEN)) {
            if (level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(0.6, 3, 0.6)).isEmpty()) {
                slide(level, pos, state, false);
            } else {
                level.scheduleTick(pos, this, 40);
            }
        }
    }
}
