package com.noirm.vfx.ink;

/**
 * The shapes a drawn jutsu can take; how each is drawn stands in {@code client/ink/InkKinds}. {@code at} is where it is, {@code to}
 * where it goes or points, {@code size} its main measure in blocks and {@code wide} a second one. The order is sent: add at the end.
 */
public enum InkKind {
    /** An explosion of {@code size} round. */ BLAST,
    /** A white flash with strokes flying out. */ FLASH,
    /** A ring running over the ground to {@code size}. */ SHOCK,
    /** Strokes flying out of a point, into it, up, round and round. */ LINES_OUT, LINES_IN, LINES_UP, LINES_ROUND,
    /** Something poured from {@code at} to {@code to}, {@code size} thick at its end. Goes on as long as it is sent again (key). */ JET,
    /** The same thickness all the way, a hot thread inside. */ BEAM,
    /** A wave {@code wide} across and {@code size} high rolling from {@code at} to {@code to}. */ WAVE,
    /** A beast with a dragon's head flying from {@code at} to {@code to}, {@code size} its head. */ DRAGON,
    /** A whirl standing on {@code at}, {@code size} high and {@code wide} round. */ WHIRL,
    /** A blade flying from {@code at} to {@code to}, {@code wide} across. */ BLADE,
    /** Crystals, slabs or stakes: a bunch, a ring round it, a line from {@code at} to {@code to}, {@code size} high. */ SPIKES, SPIKE_RING, SPIKE_LINE,
    /** A wall of slabs, {@code wide} across, {@code size} high, its face to {@code to}. */ WALL,
    /** Stones thrown up. */ STONES,
    /** A cloud. */ PUFF,
    /** Drops and a crown thrown up. */ SPLASH,
    /** Flames standing over a disc of {@code size}, or a row {@code wide} across. */ FLAMES, FLAME_ROW,
    /** Half a ball standing on the ground; a whole ball. */ DOME, BALL,
    /** Something lying on the ground, {@code size} round. */ POOL,
    /** A bolt from {@code at} to {@code to}, {@code size} thick, {@code wide} how wild. */ BOLT,
    /** Bolts running out over the ground. */ FORKS,
    /** Written seals in a circle on the ground. */ SEAL,
    /** A shark's head and body from {@code at} to {@code to}. */ SHARK,
    /** A column of it shooting up. */ PILLAR,
    /** Arcs jumping over a body or round a point. */ ARCS,
    /** A ring of water, fire, sand turning round a body. */ HOOP,
    /** A cube of dust. */ CUBE,
    /** Dust kicked up along the ground. */ SKIRT,
    /** Splinters and slivers. */ SLIVERS,
    /** A cut: a stroke through the air. */ CUT,
    /** Flames or water breathed in, held at a mouth or hand. */ GATHER,
    /** A slab, spear or stake flying from {@code at} to {@code to}. */ LANCE,
    /** A thick thing bent through the air to grip or strike: an arm, a root, a tentacle. */ ARM,
    /** A shadow running over the ground from {@code at} to {@code to}. */ SHADOW,
    /** The chest hit through: a drill of strokes on the other side. */ DRILL,
    /** Flames of chakra hugging the body it is on; {@code size} how much (0-1), {@code power} how wild. */ AURA,
    /** Rings of air standing across {@code to}'s way, swelling from {@code wide} to {@code size}. */ RINGS,
    /** A cone of dust, its point at {@code at}, {@code size} wide at {@code to}. */ CONE,
    /** A standing sheet of ice, its face to {@code to}. */ PANE,
    /** A fist of chakra. */ FIST,
    /** A bird. */ BIRD
}
