package com.noirm.client.eyes;

import com.noirm.dojutsu.EyeSync;

/** The client's copy of the player's eye state ({@link EyeSync.EyeState}), for the eye HUD. */
public final class ClientEyes {
    private static EyeSync.EyeState state = EyeSync.EyeState.NONE;
    /** When each eye last changed (client ticks), for a short flash on the icon. */
    private static long changedAt;

    private ClientEyes() {}

    public static void accept(EyeSync.EyeState next) {
        if (!next.equals(state)) {
            boolean blindChange = next.left().blind() != state.left().blind() || next.right().blind() != state.right().blind()
                    || next.covered() != state.covered();
            if (blindChange) {
                changedAt = net.minecraft.client.Minecraft.getInstance().level == null ? 0
                        : net.minecraft.client.Minecraft.getInstance().level.getGameTime();
            }
        }
        boolean was = state.mangekyo() && state.active() && !state.shut(), is = next.mangekyo() && next.active() && !next.shut();
        if (was != is) {
            com.noirm.client.MangekyoEffects.onOpened(next.pattern(), is);
        }
        state = next;
    }

    public static EyeSync.EyeState state() {
        return state;
    }

    public static long changedAt() {
        return changedAt;
    }
}
