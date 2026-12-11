package com.noirm.traits;

import com.noirm.player.ShinobiData;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What the client needs to show a character's blood and talents (part of {@code SyncPowers}, and
 * each creator roll): the clan's perks, its clan jutsu, the talents with their modifiers (the
 * client can't read data files), and the sensing radius for the radar.
 */
public record ProfileSync(String clanId, Map<Perk, Float> clanPerks, List<String> clanJutsu, List<TalentView> talents, float sensor,
                          String secondClan, int chakraColor) {
    public static final ProfileSync EMPTY = new ProfileSync("", Map.of(), List.of(), List.of(), 0f, "", 0);

    /**
     * A talent as the client shows it. A hidden or sleeping gift (wave 3) travels without its name, kind or numbers:
     * only its family, so screens show "??? (Body)".
     */
    public record TalentView(String id, Talent.Kind kind, Map<Perk, Float> modifiers, int state, Talent.Family family) {
        public static final int KNOWN = 0, HIDDEN = 1, SLEEPING = 2;

        /** A talent id, which may carry a born roll's mark ({@code ?id}, {@code ~id}). */
        public static TalentView of(String raw) {
            Talent t = Talents.get(raw);
            Talent.Family family = t == null ? Talent.Family.QUIRK : t.family();
            if (Talents.isHidden(raw)) {
                return new TalentView("", Talent.Kind.POSITIVE, Map.of(), Talents.isSleeping(raw) ? SLEEPING : HIDDEN, family);
            }
            return new TalentView(raw, t == null ? Talent.Kind.POSITIVE : t.kind(), t == null ? Map.of() : perks(t.modifiers()), KNOWN, family);
        }

        public boolean hidden() {
            return state != KNOWN;
        }

        /** The name to show: the gift's, or "??? (Body)". */
        public net.minecraft.network.chat.MutableComponent name() {
            if (hidden()) {
                return net.minecraft.network.chat.Component.translatable(state == SLEEPING ? "gift.noirm.sleeping" : "gift.noirm.hidden",
                        net.minecraft.network.chat.Component.translatable(family.translationKey()));
            }
            return net.minecraft.network.chat.Component.translatable(Talent.translationKey(id));
        }

        /** The ink: by kind, grey for a hidden one. */
        public int color() {
            return hidden() ? 0x9A9AA8 : kind.color();
        }

        /** The kind line of a tooltip ("A gift", "Hidden"). */
        public net.minecraft.network.chat.MutableComponent kindLine() {
            return net.minecraft.network.chat.Component.translatable(hidden() ? "gift.noirm.kind.hidden"
                    : "talent.noirm.kind." + kind.getSerializedName()).append(" · ")
                    .append(net.minecraft.network.chat.Component.translatable(family.translationKey()));
        }

        /** The description line of a tooltip. */
        public net.minecraft.network.chat.MutableComponent description() {
            return net.minecraft.network.chat.Component.translatable(hidden() ? (state == SLEEPING ? "gift.noirm.sleeping.desc" : "gift.noirm.hidden.desc")
                    : Talent.descriptionKey(id));
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(id, 64);
            buf.writeEnum(kind);
            writePerks(buf, modifiers);
            buf.writeByte(state);
            buf.writeEnum(family);
        }

        static TalentView decode(FriendlyByteBuf buf) {
            return new TalentView(buf.readUtf(64), buf.readEnum(Talent.Kind.class), readPerks(buf), buf.readByte(), buf.readEnum(Talent.Family.class));
        }
    }

    public static ProfileSync of(ShinobiData data) {
        List<TalentView> talents = data.talents().marked().stream().map(TalentView::of).toList();
        return new ProfileSync(data.identity().clanId(), perks(data.identity().perks()),
                data.identity().clanJutsu().stream().map(Object::toString).toList(), talents, Perks.get(data, Perk.SENSOR),
                data.identity().secondClanName(), com.noirm.chakra.ChakraIdentity.displayColor(data)); // the second clan and chakra colour (docs/WAVE_UNIQUE.md)
    }

    /** JSON-style perk keys → perks (unknown keys dropped). */
    public static Map<Perk, Float> perks(Map<String, Float> raw) {
        EnumMap<Perk, Float> out = new EnumMap<>(Perk.class);
        raw.forEach((k, v) -> {
            Perk p = Perk.byKey(k);
            if (p != null && v != 0f) {
                out.merge(p, v, Float::sum);
            }
        });
        return out;
    }

    public static List<TalentView> views(List<String> ids) {
        return ids.stream().map(TalentView::of).toList();
    }

    public static void writePerks(FriendlyByteBuf buf, Map<Perk, Float> perks) {
        buf.writeVarInt(perks.size());
        perks.forEach((p, v) -> {
            buf.writeVarInt(p.ordinal());
            buf.writeFloat(v);
        });
    }

    public static Map<Perk, Float> readPerks(FriendlyByteBuf buf) {
        int n = Math.min(buf.readVarInt(), 128);
        EnumMap<Perk, Float> out = new EnumMap<>(Perk.class);
        for (int i = 0; i < n; i++) {
            int ordinal = buf.readVarInt();
            float value = buf.readFloat();
            if (ordinal >= 0 && ordinal < Perk.values().length) {
                out.put(Perk.values()[ordinal], value);
            }
        }
        return out;
    }

    public static void writeTalents(FriendlyByteBuf buf, List<TalentView> talents) {
        buf.writeVarInt(talents.size());
        talents.forEach(t -> t.encode(buf));
    }

    public static List<TalentView> readTalents(FriendlyByteBuf buf) {
        int n = Math.min(buf.readVarInt(), 16);
        List<TalentView> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(TalentView.decode(buf));
        }
        return out;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(clanId, 64);
        writePerks(buf, clanPerks);
        buf.writeCollection(clanJutsu, (b, s) -> b.writeUtf(s, 256));
        writeTalents(buf, talents);
        buf.writeFloat(sensor);
        buf.writeUtf(secondClan, 64);
        buf.writeInt(chakraColor);
    }

    public static ProfileSync decode(FriendlyByteBuf buf) {
        return new ProfileSync(buf.readUtf(64), readPerks(buf), buf.readList(b -> b.readUtf(256)), readTalents(buf), buf.readFloat(),
                buf.readUtf(64), buf.readInt());
    }
}
