package com.senrigan.world;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Puts 4096 blocks into a chunk section at once. Setting them one by one makes Minecraft look each up in the section's list of blocks and
 * grow that list again and again; here the list is known first, and the section reads it the way it would read a chunk sent by a server.
 */
final class Packer {
    private static final ThreadLocal<Packer> EACH = ThreadLocal.withInitial(Packer::new);
    private static final int MOST = 256;

    /** By a block's number in the ink: its place in the section's own list, plus one. */
    private short[] place = new short[256];
    private final char[] list = new char[4096];
    private final short[] number = new short[4096];
    private final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(4200));

    static Packer get() {
        return EACH.get();
    }

    void pack(char[] blocks, Ink ink, LevelChunkSection part) {
        if (place.length < ink.many()) {
            place = new short[Integer.highestOneBit(ink.many()) * 2];
        }
        int many = 0;
        for (int k = 0; k < 4096; k++) {
            char s = blocks[k];
            int is = place[s];
            if (is == 0) {
                list[many++] = s;
                is = place[s] = (short) many;
            }
            number[k] = (short) (is - 1);
        }
        for (int i = 0; i < many; i++) {
            place[list[i]] = 0;
        }
        if (many > MOST) {
            for (int k = 0; k < 4096; k++) {
                part.setBlockState(k & 15, k >> 8, k >> 4 & 15, ink.state(blocks[k]), false);
            }
            return;
        }
        int bits = many == 1 ? 0 : Math.max(4, 32 - Integer.numberOfLeadingZeros(many - 1));
        buf.clear();
        buf.writeByte(bits);
        if (bits > 0) {
            buf.writeVarInt(many);
        }
        for (int i = 0; i < many; i++) {
            buf.writeVarInt(Block.BLOCK_STATE_REGISTRY.getId(ink.state(list[i])));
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
    }
}
