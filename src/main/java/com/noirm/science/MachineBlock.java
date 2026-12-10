package com.noirm.science;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A lab machine (docs/WAVE_SCIENCE.md): the simulator pod (lie in it: the sim screen), the body scanner (stand in it:
 * the potential scan), the reflex trainer (a dart turret) and the chakra press (a control drill). The pod and the
 * scanner stand two blocks tall, so they need room above them.
 */
public class MachineBlock extends HorizontalDirectionalBlock {
    /** Which machine. */
    public enum Kind {
        SIMULATOR(true), SCANNER(true), REFLEX(false), PRESS(false);

        public final boolean tall;

        Kind(boolean tall) {
            this.tall = tall;
        }
    }

    private static final VoxelShape POD = Shapes.or(Block.box(1, 0, 1, 15, 4, 15), Block.box(2, 4, 2, 14, 16, 14));
    private static final VoxelShape SCANNER = Block.box(0, 0, 0, 16, 2, 16);
    private static final VoxelShape TURRET = Shapes.or(Block.box(2, 0, 2, 14, 6, 14), Block.box(4, 6, 4, 12, 14, 12));
    private static final VoxelShape PRESS = Shapes.or(Block.box(1, 0, 1, 15, 3, 15), Block.box(3, 3, 3, 13, 13, 13));

    private final Kind kind;

    public MachineBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public Kind kind() {
        return kind;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (kind.tall && !context.getLevel().getBlockState(context.getClickedPos().above()).canBeReplaced(context)) {
            return null; // no room for the top half
        }
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (kind) {
            case SIMULATOR -> POD;
            case SCANNER -> SCANNER;
            case REFLEX -> TURRET;
            case PRESS -> PRESS;
        };
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }
        switch (kind) {
            case SIMULATOR -> SciencePackets.openSimMenu(sp, pos);
            case SCANNER -> Machines.startScan(sp, pos);
            case REFLEX -> {
                if (Machines.reflexRunning(sp)) {
                    Machines.stopReflex(sp, "stop");
                } else {
                    Machines.startReflex(sp, pos);
                }
            }
            case PRESS -> Machines.press(sp, pos);
        }
        return InteractionResult.CONSUME;
    }

    /** A line under the block's name in the creative menu and in hand. */
    public Component hint() {
        return Component.translatable("block.noirm." + switch (kind) {
            case SIMULATOR -> "simulator_pod";
            case SCANNER -> "body_scanner";
            case REFLEX -> "reflex_trainer";
            case PRESS -> "chakra_press";
        } + ".tip");
    }
}
