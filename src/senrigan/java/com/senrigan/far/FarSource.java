package com.senrigan.far;

/** Somebody who can say what far land looks like without making it. */
public interface FarSource {
    /** Works a tile out. Called from the far view's own threads. */
    FarTile make(int level, int x, int z);
}
