package com.senrigan.world;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.Arrays;
import java.util.IdentityHashMap;

/**
 * Puts 4096 blocks into a chunk section at once. Setting them one by one makes Minecraft look each up in the section's list of blocks and
 * grow that list again and again; here the list is known first, and the section reads it the way it would read a chunk sent by a server.
 */
final class Packer {
    private static final ThreadLocal<Packer> EACH = ThreadLocal.withInitial(Packer::new);
    private static final int FEW = 12, MOST = 256;

    private final BlockState[] list = new BlockState[MOST];
    private final IdentityHashMap<BlockState, Integer> where = new IdentityHashMap<>();
    private final short[] number = new short[4096];
    private final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(4200));
    private int many;

    static Packer get() {
        return EACH.get();
    }

    void pack(BlockState[] blocks, LevelChunkSection part) {
        many = 0;
        BlockState last = null;
        int is = 0;
        for (int k = 0; k < 4096; k++) {
            BlockState s = blocks[k];
            if (s != last) {
                is = find(s);
                if (is < 0) {
                    oneByOne(blocks, part);
                    return;
                }
                last = s;
            }
            number[k] = (short) is;
        }
        int bits = many == 1 ? 0 : Math.max(4, 32 - Integer.numberOfLeadingZeros(many - 1));
        buf.clear();
        buf.writeByte(bits);
        if (bits > 0) {
            buf.writeVarInt(many);
        }
        for (int i = 0; i < many; i++) {
            buf.writeVarInt(Block.BLOCK_STATE_REGISTRY.getId(list[i]));
        }
        int each = bits == 0 ? 1 : 64 / bits;
        buf.writeVarInt(bits == 0 ? 0 : (4096 + each - 1) / each);
        if (bits > 0) {
            for (int k = 0; k < 4096; ) {
                long v = 0;
                for (int i = 0; i < each && k < 4096; i++) {
                    v |= (long) number[k++] << i * bits;
                }
                buf.writeLong(v);
            }
        }
        part.getStates().read(buf);
        part.recalcBlockCounts();
        Arrays.fill(list, 0, many, null);
        where.clear();
    }

    private int find(BlockState s) {
        if (many <= FEW) {
            for (int i = 0; i < many; i++) {
                if (list[i] == s) {
                    return i;
                }
            }
        } else {
            Integer i = where.get(s);
            if (i != null) {
                return i;
            }
        }
        if (many == MOST) {
            return -1;
        }
        list[many++] = s;
        if (many == FEW + 1) {
            for (int i = 0; i < many; i++) {
                where.put(list[i], i);
            }
        } else if (many > FEW) {
            where.put(s, many - 1);
        }
        return many - 1;
    }

    private void oneByOne(BlockState[] blocks, LevelChunkSection part) {
        for (int k = 0; k < 4096; k++) {
            part.setBlockState(k & 15, k >> 8, k >> 4 & 15, blocks[k], false);
        }
        Arrays.fill(list, 0, many, null);
        where.clear();
    }
}
