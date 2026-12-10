package com.noirm.mind;

import com.noirm.dna.Kama;
import com.noirm.orochimaru.CurseMark;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Locale;

/**
 * The mindscape's trials (docs/WAVE_SCIENCE.md, S2). The <b>chain of five</b> is faced in order: the flooded hall (endure
 * a genjutsu), your past, your fear, the rival's shadow, the dark self. Then <b>one trial per inhabitant</b>, open as
 * soon as something lives in you: the beast (a tug-of-war for its chakra), Kāma (resist the vessel's pull), the Curse
 * Mark (Orochimaru's shard), Hashirama cells (the takeover).
 */
public enum Trial {
    HALL(1), PAST(2), FEAR(3), RIVAL(4), DARK_SELF(5),
    BEAST(0), KAMA(0), CURSE(0), CELLS(0);

    /** The chain, in order. */
    public static final List<Trial> CHAIN = List.of(HALL, PAST, FEAR, RIVAL, DARK_SELF);
    public static final List<Trial> INHABITANTS = List.of(BEAST, KAMA, CURSE, CELLS);

    /** Place in the chain (1-5), or 0 for an inhabitant's trial. */
    public final int step;

    Trial(int step) {
        this.step = step;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean chain() {
        return step > 0;
    }

    public String nameKey() {
        return "mind.noirm.trial." + id();
    }

    public String descKey() {
        return "mind.noirm.trial." + id() + ".desc";
    }

    public static Trial byId(String id) {
        for (Trial t : values()) {
            if (t.id().equalsIgnoreCase(id)) {
                return t;
            }
        }
        return null;
    }

    /** Whether something lives in {@code player} for this inhabitant's trial (chain trials: always true). */
    public boolean present(Player player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return false;
        }
        return switch (this) {
            case BEAST -> data.biju().isJinchuriki();
            case KAMA -> Kama.active(data);
            case CURSE -> CurseMark.marked(player);
            case CELLS -> data.dna().hasCells() && data.dna().takeover() > 0f;
            default -> true;
        };
    }

    /** The chain trial to face next (null when the chain is done). */
    public static Trial nextInChain(Player player) {
        for (Trial t : CHAIN) {
            if (!MindData.won(player, t)) {
                return t;
            }
        }
        return null;
    }

    /** The chain trials won so far. */
    public static int chainWon(Player player) {
        int n = 0;
        for (Trial t : CHAIN) {
            n += MindData.won(player, t) ? 1 : 0;
        }
        return n;
    }
}
