package com.senrigan.world;

import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Wonder;

/** How each one-time place bends the ground it stands on. */
final class Shapes {
    static final int MYOBOKU = 1 << 22;

    private Shapes() {}

    /** Shapes a column {@code dx, dz} from the wonder's middle: {@code out} is height, smoothness and jaggedness. Returns flags to add. */
    static int shape(Wonder w, double dx, double dz, double[] out, Ground.Spot g) {
        return 0;
    }
}
