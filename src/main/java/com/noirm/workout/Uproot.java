package com.noirm.workout;

import com.noirm.combat.CombatEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Tearing something heavy out of the land with bare hands: a piece of rock as big as they are strong, up to whole blocks, or a trunk. */
public final class Uproot {
    /** What a block weighs, a cubic metre of it. */
    public static final float STONE = 2600f, WOOD = 650f;
    /** At most this much of a cliff, or this many logs, in one go. */
    public static final int BLOCKS = 27, LOGS = 8;

    private Uproot() {}

    /** Kilos of a cubic metre, 0 for what can't be torn out. */
    public static float weighs(BlockState state) {
        return state.is(BlockTags.LOGS) ? WOOD
                : state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE)
                || state.is(BlockTags.TERRACOTTA) || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE) || state.is(Blocks.CALCITE) || state.is(Blocks.DRIPSTONE_BLOCK) ? STONE : 0f;
    }

    public static LiftEntity tear(ServerPlayer player, BlockPos at) {
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(at);
        float cube = weighs(state);
        if (cube <= 0f || !player.mayBuild() || !level.mayInteract(player, at) || Workouts.of(player) != null || LiftEntity.carried(player) != null) {
            player.displayClientMessage(Component.translatable("message.noirm.gym.tear_what"), true);
            return null;
        }
        if (level.getEntitiesOfClass(LiftEntity.class, player.getBoundingBox().inflate(24), LiftEntity::rough).size() >= 16) {
            player.displayClientMessage(Component.translatable("message.noirm.gym.tear_enough"), true);
            return null;
        }
        float most = Load.most(player, Exercise.get("deadlift")) * 0.75f;
        boolean wood = cube == WOOD;
        LiftEntity out;
        if (wood) {
            int n = 0;
            while (n < LOGS && level.getBlockState(at.above(n)).is(BlockTags.LOGS)) {
                n++;
            }
            int take = Math.min(n, (int) (most / WOOD));
            if (take == 0) { // too weak for the trunk: a branch as heavy as they manage
                out = LiftEntity.make(level, Lift.get("log"), Math.max(15f, Math.round(most / 5f) * 5f), out(player, at), player.getYRot());
            } else {
                for (int i = 0; i < take; i++) {
                    level.destroyBlock(at.above(i), false, player);
                }
                out = LiftEntity.make(level, Lift.get("log"), take * WOOD, Vec3.atBottomCenterOf(at), player.getYRot());
            }
        } else if (most < STONE) {
            float kilos = Math.max(10f, most >= 100f ? Math.round(most / 10f) * 10f : Math.round(most / 5f) * 5f);
            if (state.is(BlockTags.BASE_STONE_OVERWORLD) && kilos > STONE * 0.3f) {
                level.setBlockAndUpdate(at, Blocks.COBBLESTONE.defaultBlockState());
            }
            out = LiftEntity.make(level, Lift.get("field_stone"), kilos, out(player, at), player.getYRot());
        } else {
            int want = (int) Math.min(BLOCKS, most / STONE), side = want >= 27 ? 3 : want >= 8 ? 2 : 1, got = 0;
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-(side - 1) / 2, -(side - 1), -(side - 1) / 2), at.offset(side / 2, 0, side / 2))) {
                if (weighs(level.getBlockState(p)) == STONE && level.mayInteract(player, p)) {
                    level.destroyBlock(p, false, player);
                    got++;
                }
            }
            out = LiftEntity.make(level, Lift.get("boulder"), Math.max(1, got) * STONE, Vec3.atBottomCenterOf(at.above()), player.getYRot());
        }
        level.addFreshEntity(out);
        float big = (float) Math.cbrt(out.kilos() / 100f);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, (int) Math.min(80, 16 * big), 0.4, 0.2, 0.4, 0.15);
        level.playSound(null, at, state.getSoundType().getBreakSound(), SoundSource.BLOCKS, 1.2f, 0.5f);
        com.noirm.vfx.Vfx.quake(level, Vec3.atCenterOf(at), Math.min(0.6f, 0.06f * big), 12);
        CombatEffects.play(player, com.noirm.Noirm.id("gym_tear"), 20);
        player.causeFoodExhaustion(1f);
        Gains.work(player, "strength", 3f);
        return out;
    }

    /** Between them and the block, where there is room. */
    private static Vec3 out(ServerPlayer player, BlockPos at) {
        Vec3 middle = Vec3.atCenterOf(at);
        Vec3 way = player.position().add(0, 0.4, 0).subtract(middle).normalize();
        Vec3 p = middle.add(way.scale(1.15));
        return player.level().getBlockState(BlockPos.containing(p)).getCollisionShape(player.level(), BlockPos.containing(p)).isEmpty() ? p : player.position().add(player.getLookAngle().multiply(0.5, 0, 0.5)).add(0, 0.3, 0);
    }
}
