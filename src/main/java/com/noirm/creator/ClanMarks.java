package com.noirm.creator;

import com.noirm.creator.PlayerLook.Slot;
import com.noirm.creator.PlayerLook.Tone;

import java.util.List;

/**
 * The signs a clan paints on its children: on when the clan is yours, off with a click. Some of the clans only one world has
 * have one of their own too, the same for everybody of that clan.
 */
public final class ClanMarks {
    /** One sign: what is set, to what; {@code colour} for paint, or -1. */
    public record Mark(Slot slot, String option, int colour) {}

    private static final List<String> OWN = List.of("eye_band", "jaw_lines", "chin_stripe", "forehead_dot", "crescent", "cheek_bars", "lightning", "spiral", "brow_flames");
    private static final int[] DYES = {0x8A1E1E, 0x2B3A6E, 0x2F5A3A, 0x1B1C22, 0x5A2A8A, 0xE0A030, 0xF2F0EA};

    private ClanMarks() {}

    /** The sign of a clan, or null for one that has none. */
    public static Mark of(String clan, boolean canon) {
        return switch (clan) {
            case "inuzuka" -> new Mark(Slot.FACE_PAINT, "cheek_fangs", 0xB8261F);
            case "kaguya" -> new Mark(Slot.FACE_PAINT, "forehead_dot", 0xB8261F);
            case "akimichi" -> new Mark(Slot.FACE_PAINT, "spiral", 0xB8261F);
            case "chinoike" -> new Mark(Slot.EYE_DETAIL, "red_liner", -1);
            case "hoshigaki", "hozuki" -> new Mark(Slot.MOUTH, "fangs", -1);
            default -> {
                int h = clan.hashCode() * 0x9E3779B1;
                h = (h ^ h >>> 15) & 0x7FFFFFFF;
                yield canon || clan.isEmpty() || h % 5 > 1 ? null : new Mark(Slot.FACE_PAINT, OWN.get(h / 5 % OWN.size()), DYES[h / 97 % DYES.length]);
            }
        };
    }

    public static void wear(PlayerLook look, Mark mark) {
        if (mark != null) {
            look.set(mark.slot(), mark.slot().indexOf(mark.option()));
            if (mark.colour() >= 0) {
                look.setColor(Tone.PAINT, mark.colour());
            }
        }
    }

    /** Takes a sign off again, if it is still there. */
    public static void wash(PlayerLook look, Mark mark) {
        if (mark != null && look.id(mark.slot()).equals(mark.option())) {
            look.set(mark.slot(), 0);
        }
    }
}
