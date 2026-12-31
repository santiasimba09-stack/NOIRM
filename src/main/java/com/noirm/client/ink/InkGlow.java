package com.noirm.client.ink;

import com.noirm.vfx.ink.InkLook;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fire, lightning and chakra light up what is around them (docs/WAVE_CHAKRA_LOOKS.md): the game's own unseen light block stands in the
 * air at the brightest drawn jutsu, on this computer only (the server never hears of it), and is taken away again. Every renderer
 * understands that, Embeddium and shader packs too. Only a few at a time and only in the dark: each move draws the chunk near it again.
 */
final class InkGlow {
    /** How many at once, how often they may move (ticks) and how far from the eye they still count. */
    private static final int MOST = 5, EVERY = 3;
    private static final double FAR = 72;

    /** One place that wants light. */
    record Want(Vec3 at, int level) {}

    private static final Map<BlockPos, Integer> LIT = new HashMap<>();
    static final List<Want> WANTED = new ArrayList<>();

    private InkGlow() {}

    /** How bright a look is by itself (0-15) at a body of about {@code size} blocks. */
    static int light(InkLook look, float size) {
        int full = switch (look) {
            case FIRE, EXPLOSION, SCORCH, LAVA, BLUE_FIRE -> 15;
            case LIGHTNING, STORM, PURPLE_LIGHTNING, RED_LIGHTNING, YANG, DUST -> 14;
            case CHAKRA, COLOR, HEAL, YIN -> 11;
            case ICE, WHITE -> 6;
            default -> 0;
        };
        return full == 0 ? 0 : Mth.clamp(Math.round(full - 5 + size * 4), 4, full);
    }

    /** Called every tick with {@link #WANTED} filled in. */
    static void tick(ClientLevel level, Vec3 eye, long clock) {
        if (clock % EVERY != 0) {
            WANTED.clear();
            return;
        }
        Map<BlockPos, Integer> now = new HashMap<>();
        WANTED.removeIf(w -> w.at.distanceToSqr(eye) > FAR * FAR);
        WANTED.sort(Comparator.comparingDouble(w -> w.at.distanceTo(eye) - w.level * 3));
        for (Want w : WANTED) {
            if (now.size() >= MOST) {
                break;
            }
            BlockPos pos = room(level, BlockPos.containing(w.at));
            if (pos == null) {
                continue;
            }
            BlockPos kept = null; // one that stands close enough already stays where it is
            for (BlockPos p : LIT.keySet()) {
                if (p.distSqr(pos) < 5 && !now.containsKey(p)) {
                    kept = p;
                    break;
                }
            }
            if (now.keySet().stream().anyMatch(p -> p.distSqr(pos) < 12)) {
                continue;
            }
            now.put(kept != null ? kept : pos, kept != null && Math.abs(LIT.get(kept) - w.level) < 3 ? LIT.get(kept) : w.level);
        }
        WANTED.clear();
        LIT.entrySet().removeIf(e -> {
            if (e.getValue().equals(now.get(e.getKey()))) {
                return false;
            }
            if (level.getBlockState(e.getKey()).is(Blocks.LIGHT)) {
                level.setBlock(e.getKey(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            return true;
        });
        now.forEach((pos, bright) -> {
            if (!LIT.containsKey(pos) && level.getBlockState(pos).isAir()) {
                BlockState light = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, bright);
                level.setBlock(pos, light, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                LIT.put(pos, bright);
            }
        });
    }

    /** Free air at {@code pos} or just beside it where the light would show, or null. By day in the open there is nothing to light. */
    private static BlockPos room(ClientLevel level, BlockPos pos) {
        for (int up = 0; up < 3; up++) {
            BlockPos p = pos.above(up);
            if (!level.hasChunkAt(p)) {
                return null;
            }
            if (LIT.containsKey(p) || level.getBlockState(p).isAir()) {
                return level.getBrightness(net.minecraft.world.level.LightLayer.SKY, p) * level.getSkyDarken(1f) > 10 ? null : p;
            }
        }
        return null;
    }

    static void forget() {
        LIT.clear();
        WANTED.clear();
    }
}
