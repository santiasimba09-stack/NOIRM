package com.noirm.rinnegan;

/** What somebody has done with these eyes, counted: the page of deeds, the stories people tell ({@link RinneTales}), and the name they are given. */
public enum RinneDeed {
    /** Great pushes, and the widest hole any of them left (blocks across). */
    CRATERS, WIDEST,
    /** Villages that were broken. */
    VILLAGES,
    /** Bodies pulled to a hand; minds read; souls drawn out. */
    PULLED, READ, SOULS,
    /** Jutsu and other things eaten; blows caught by the four arms. */
    EATEN, CAUGHT,
    /** Bells that fell on somebody, and how often the judge asked and heard yes. */
    BELLS, GUILTY,
    /** The dead who live again; stars and moons brought down. */
    WOKEN, STARS, MOONS,
    /** Owners of these eyes who were beaten. */
    EYES;

    public static RinneDeed byId(int id) {
        return values()[Math.floorMod(id, values().length)];
    }

    /** {@code who} did it again, if they are somebody who has these eyes. */
    static void did(net.minecraft.world.entity.Entity who, RinneDeed deed, int times) {
        if (who instanceof net.minecraft.server.level.ServerPlayer player) {
            RinneData rinne = Rinnegan.data(player);
            if (rinne != null && rinne.has()) {
                rinne.did(deed, times);
            }
        }
    }

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
