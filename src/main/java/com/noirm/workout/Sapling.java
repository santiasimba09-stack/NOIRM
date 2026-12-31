package com.noirm.workout;

import com.noirm.registry.NoirmBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Leaping hemp: an old ninja legend. It grows a little every day; whoever plants it and jumps clean over it each morning grows with it. The jump is watched from
 * take-off until landing ({@link #tick}).
 */
public final class Sapling extends BaseEntityBlock {
    /** Blocks tall when planted, more each day, and its end. */
    public static final float FIRST = 0.55f, DAILY = 0.09f, TALLEST = 14f;

    public Sapling(BlockBehaviour.Properties properties) {
        super(properties);
    }

    /** How tall after so many days. */
    public static float tall(long days) {
        return Mth.clamp(FIRST + DAILY * days, FIRST, TALLEST);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE; // drawn by client/workout/SaplingRenderer at its real height
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        float t = level.getBlockEntity(pos) instanceof Plant p ? p.tall() : FIRST;
        return box(6, 0, 6, 10, Math.min(16f, t * 16f), 10);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return net.minecraft.world.phys.shapes.Shapes.empty();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Plant(pos, state);
    }

    /** When it was planted. */
    public static final class Plant extends BlockEntity {
        long planted = -1;

        public Plant(BlockPos pos, BlockState state) {
            super(NoirmBlocks.LEAPING_HEMP_ENTITY.get(), pos, state);
        }

        @Override
        public void onLoad() {
            if (planted < 0 && level != null && !level.isClientSide()) {
                planted = level.getDayTime() / Body.DAY;
                setChanged();
            }
        }

        public long days() {
            return level == null || planted < 0 ? 0 : Math.max(0, level.getDayTime() / Body.DAY - planted);
        }

        public float tall() {
            return Sapling.tall(days());
        }

        @Override
        protected void saveAdditional(CompoundTag tag) {
            tag.putLong("Planted", planted);
        }

        @Override
        public void load(CompoundTag tag) {
            super.load(tag);
            planted = tag.contains("Planted") ? tag.getLong("Planted") : -1;
        }

        @Override
        public CompoundTag getUpdateTag() {
            return saveWithoutMetadata();
        }

        @Override
        public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public net.minecraft.world.phys.AABB getRenderBoundingBox() {
            return new net.minecraft.world.phys.AABB(worldPosition).expandTowards(0, TALLEST, 0);
        }
    }

    private static final java.util.Map<Player, BlockPos> OVER = com.noirm.data.BodyMaps.weak();

    /** They left the ground: is there one near? */
    static void jumped(Player player) {
        BlockPos at = player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(4, 1, 4))) {
            if (player.level().getBlockState(p).getBlock() instanceof Sapling) {
                OVER.put(player, p.immutable());
                return;
            }
        }
    }

    /** In the air near one: over its top, and only once a day for all its worth. */
    static void tick(ServerPlayer player, Body body) {
        BlockPos p = OVER.get(player);
        if (p == null) {
            return;
        }
        if (player.onGround() && player.tickCount % 4 == 0 || !(player.level().getBlockEntity(p) instanceof Plant plant)) {
            OVER.remove(player);
            return;
        }
        double dx = player.getX() - p.getX() - 0.5, dz = player.getZ() - p.getZ() - 0.5;
        if (dx * dx + dz * dz > 0.3 || player.getY() < p.getY() + plant.tall() - 0.05) {
            return;
        }
        OVER.remove(player);
        ServerLevel level = player.serverLevel();
        level.playSound(null, p, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.8f, 1.4f);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY(), player.getZ(), 5, 0.3, 0.1, 0.3, 0);
        int today = (int) Journal.day(player);
        boolean first = body.count("hemp_day") != today + 1;
        float worth = first ? 14f + 10f * plant.tall() : 0.8f;
        Gains.work(player, "legs", worth);
        Gains.work(player, "speed", worth * 0.6f);
        if (first) {
            body.add("hemp_day", today + 1 - body.count("hemp_day"));
            int days = body.add("hemp", 1);
            Journal.came(player, body);
            player.displayClientMessage(Component.translatable("message.noirm.hemp.over", days, String.format(java.util.Locale.ROOT, "%.1f", plant.tall())), true);
        }
    }
}
