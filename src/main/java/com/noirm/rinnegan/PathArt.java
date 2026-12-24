package com.noirm.rinnegan;

import com.noirm.player.ShinobiData;
import net.minecraft.server.level.ServerPlayer;

/** What one path of the wheel does with its two keys. {@link RinneArts} asks it; what it costs and how long it rests is its own affair. */
interface PathArt {
    /** The key goes down. True: from now on it is held ({@link #hold} every tick, {@link #release} at the end). False: that was all, or it can't. */
    boolean press(ServerPlayer player, ShinobiData data, int which);

    /** Still down, for {@code ticks} now. False: it is let go here, whatever the finger does. */
    boolean hold(ServerPlayer player, ShinobiData data, int which, int ticks);

    void release(ServerPlayer player, ShinobiData data, int which, int ticks);

    /** Broken off (a blow, the eyes shut, another path): nothing comes of it. */
    default void drop(ServerPlayer player, int which) {}

    /** Does the key answer although the power rests? (Folding arms away costs nothing.) */
    default boolean answers(ServerPlayer player, int which) {
        return false;
    }

    /** Do small blows leave whoever holds this standing? */
    default boolean firm(int which, int ticks) {
        return false;
    }

    /** Every tick of a wearer's life, whichever path the eyes are turned to. */
    default void tick(ServerPlayer player, ShinobiData data) {}

    default void forget(ServerPlayer player) {}
}
