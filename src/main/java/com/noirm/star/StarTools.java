package com.noirm.star;

import com.noirm.Noirm;
import com.noirm.vfx.Vfx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** The tools of star metal: the pick and the spade take a ring of blocks with the one that is struck, the axe the whole tree. Crouching: only the one. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class StarTools {
    /** The most logs one stroke fells. */
    public static final int TREE = 160;
    private static boolean busy;

    private StarTools() {}

    @SubscribeEvent
    public static void starStroke(BlockEvent.BreakEvent event) {
        if (busy || !(event.getPlayer() instanceof ServerPlayer player) || player.isShiftKeyDown() || player.isCreative() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        ItemStack tool = player.getMainHandItem();
        boolean axe = tool.is(StarMetal.AXE.get());
        if (!axe && !tool.is(StarMetal.PICKAXE.get()) && !tool.is(StarMetal.SHOVEL.get())) {
            return;
        }
        BlockPos at = event.getPos();
        BlockState state = event.getState();
        if (!tool.isCorrectToolForDrops(state) && !state.is(axe ? BlockTags.LOGS : tool.is(StarMetal.PICKAXE.get()) ? BlockTags.MINEABLE_WITH_PICKAXE : BlockTags.MINEABLE_WITH_SHOVEL)) {
            return;
        }
        busy = true;
        try {
            if (axe) {
                fell(level, player, at, state);
            } else {
                ring(level, player, tool, at, state);
            }
        } finally {
            busy = false;
        }
    }

    private static void ring(ServerLevel level, ServerPlayer player, ItemStack tool, BlockPos at, BlockState state) {
        HitResult seen = player.pick(6, 0f, false);
        Direction.Axis through = seen instanceof BlockHitResult hit && hit.getBlockPos().equals(at) ? hit.getDirection().getAxis()
                : Direction.getNearest(player.getLookAngle().x, player.getLookAngle().y, player.getLookAngle().z).getAxis();
        float hard = state.getDestroySpeed(level, at);
        int taken = 0;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
            if (p.equals(at) || through.choose(p.getX() - at.getX(), p.getY() - at.getY(), p.getZ() - at.getZ()) != 0) {
                continue;
            }
            BlockState other = level.getBlockState(p);
            float its = other.getDestroySpeed(level, p);
            if (!other.isAir() && its >= 0 && its <= hard * 1.6f + 0.6f && tool.getDestroySpeed(other) > 1f && level.getBlockEntity(p) == null && player.gameMode.destroyBlock(p.immutable())) {
                taken++;
            }
            if (tool.isEmpty()) {
                break;
            }
        }
        if (taken > 0) {
            Vec3 middle = Vec3.atCenterOf(at);
            for (int i = 0; i < 12; i++) { // a ring of sparks where it went through
                double a = i * Math.PI / 6, u = Math.cos(a) * 1.35, v = Math.sin(a) * 1.35;
                Vec3 out = through == Direction.Axis.Y ? new Vec3(u, 0, v) : through == Direction.Axis.X ? new Vec3(0, u, v) : new Vec3(u, v, 0);
                Vfx.one(level, Vfx.glow(0xFFE2A0, 0xE0501A, 0.16f, 0.02f, 12), middle.add(out), out.scale(0.03));
            }
        }
    }

    private static void fell(ServerLevel level, ServerPlayer player, BlockPos at, BlockState state) {
        if (!state.is(BlockTags.LOGS)) {
            return;
        }
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        next.add(at);
        seen.add(at);
        boolean leaves = false;
        while (!next.isEmpty() && seen.size() < TREE) { // up and to the sides, never down: a house stands on its posts
            BlockPos p = next.poll();
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, 0, -1), p.offset(1, 1, 1))) {
                BlockState s = level.getBlockState(q);
                leaves |= s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT);
                if (s.is(BlockTags.LOGS) && Math.abs(q.getX() - at.getX()) < 9 && Math.abs(q.getZ() - at.getZ()) < 9 && seen.add(q.immutable())) {
                    next.add(q.immutable());
                }
            }
        }
        if (!leaves) {
            return; // not a tree: somebody's wall
        }
        seen.remove(at);
        for (BlockPos p : seen) {
            if (player.getMainHandItem().isEmpty()) {
                return;
            }
            player.gameMode.destroyBlock(p);
        }
    }
}
