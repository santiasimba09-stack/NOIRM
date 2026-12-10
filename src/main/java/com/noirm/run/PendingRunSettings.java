package com.noirm.run;

/**
 * The settings chosen on the NOIRM World screen, waiting for the world they were chosen for: the integrated server
 * adopts them when a world with no run data starts at game time 0 ({@link RunEvents}). The screen and the server share
 * one JVM in single player, so a plain static carries them across.
 */
public final class PendingRunSettings {
    private static RunSettings pending;

    private PendingRunSettings() {}

    public static synchronized void set(RunSettings settings) {
        pending = settings == null ? null : settings.copy();
    }

    /** What the screen chose so far (a copy), or null. */
    public static synchronized RunSettings peek() {
        return pending == null ? null : pending.copy();
    }

    /** Takes the pending settings (null if none), leaving none. */
    public static synchronized RunSettings take() {
        RunSettings s = pending;
        pending = null;
        return s;
    }

    public static synchronized void clear() {
        pending = null;
    }
}
