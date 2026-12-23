package com.noirm.dojutsu;

import com.noirm.registry.NoirmBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/**
 * Amaterasu on the ground: black fire that water neither puts out nor washes away. {@code LIFE} counts down to nothing;
 * {@code REACH} is how many blocks further it may still creep, so one cast can never burn a world down. It clings to any
 * solid side. What puts it out before its time: the eye that lit it, Kagutsuchi, or a sealing ({@link BlackFire#putOut}).
 */
public class BlackFlameBlock extends Block implements LiquidBlockContainer {
    public static final IntegerProperty LIFE = IntegerProperty.create("life", 0, 7);
    public static final IntegerProperty REACH = IntegerProperty.create("reach", 0, 6);
    public static final BooleanProperty NORTH = PipeBlock.NORTH, EAST = PipeBlock.EAST, SOUTH = PipeBlock.SOUTH, WEST = PipeBlock.WEST, UP = PipeBlock.UP;
    private static final Map<Direction, BooleanProperty> SIDES = Map.of(Direction.NORTH, NORTH, Direction.EAST, EAST, Direction.SOUTH, SOUTH,
            Direction.WEST, WEST, Direction.UP, UP);
    private static final VoxelShape FLOOR = Block.box(0, 0, 0, 16, 2, 16);

    public BlackFlameBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIFE, 0).setValue(REACH, 0).setValue(NORTH, false).setValue(EAST, false)
                .setValue(SOUTH, false).setValue(WEST, false).setValue(UP, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIFE, REACH, NORTH, EAST, SOUTH, WEST, UP);
    }

    /** The flame as it would cling at {@code pos}, or null if there's nothing to cling to. */
    static BlockState clinging(LevelReader level, BlockPos pos, BlockState flame) {
        boolean floor = holds(level, pos, Direction.DOWN), any = floor;
        for (Map.Entry<Direction, BooleanProperty> side : SIDES.entrySet()) {
            boolean on = !floor && holds(level, pos, side.getKey());
            flame = flame.setValue(side.getValue(), on);
            any |= on;
        }
        return any ? flame : null;
    }

    private static boolean holds(LevelReader level, BlockPos pos, Direction side) {
        BlockPos at = pos.relative(side);
        BlockState state = level.getBlockState(at);
        return state.isFaceSturdy(level, at, side.getOpposite()) || !state.isAir() && burns(state);
    }

    /** Would ordinary fire eat it? */
    static boolean burns(BlockState state) {
        return state.ignitedByLava() && !(state.getBlock() instanceof BlackFlameBlock);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return clinging(level, pos, state) != null;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        BlockState now = clinging(level, pos, state);
        return now == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : now;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        level.scheduleTick(pos, this, 20 + level.random.nextInt(14));
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!now.is(this) && level instanceof ServerLevel server) {
            FlameLedger.get(server).forget(pos);
        }
        super.onRemove(state, level, pos, now, moving);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        boolean spreads = state.getValue(REACH) > 0 && BlackFire.spreads(level);
        if (spreads) {
            BlackFire.creep(level, pos, state, random);
        }
        if (FlameLedger.get(level).lasts(pos)) { // it never dies; once there is nothing left to eat it just burns
            if (spreads && (BlackFire.feeds(level, pos) || random.nextInt(8) > 0)) {
                level.scheduleTick(pos, this, 24 + random.nextInt(20));
            }
            return;
        }
        if (state.getValue(LIFE) == 0) {
            level.removeBlock(pos, false);
            return;
        }
        level.setBlock(pos, state.setValue(LIFE, state.getValue(LIFE) - 1), Block.UPDATE_INVISIBLE);
        level.scheduleTick(pos, this, 20 + random.nextInt(14));
    }

    /** A flame its owner put out from far away goes out here, when its chunk next wakes. */
    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!FlameLedger.get(level).lasts(pos) && !level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.removeBlock(pos, false);
        }
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide() && entity.tickCount % 10 == 0 && entity instanceof LivingEntity living) {
            BlackFire.touch((ServerLevel) level, pos, living);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(20) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 1f, 0.45f, false);
        }
        if (random.nextInt(3) == 0) {
            level.addParticle(com.noirm.vfx.Vfx.smoke(0x08000C, 0.4f, 26), pos.getX() + random.nextDouble(), pos.getY() + 0.6, pos.getZ() + random.nextDouble(),
                    0, 0.05, 0);
        }
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FLOOR;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    // Water finds no way in: it flows round the flames and leaves them burning.

    @Override
    public boolean canPlaceLiquid(BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return false;
    }

    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
        return false;
    }

    static BlockState lit(int life, int reach) {
        return NoirmBlocks.BLACK_FLAMES.get().defaultBlockState().setValue(LIFE, Math.min(7, life)).setValue(REACH, Math.min(6, reach));
    }
}
