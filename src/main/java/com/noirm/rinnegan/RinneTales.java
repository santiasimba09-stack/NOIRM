package com.noirm.rinnegan;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/** What people make of it all: the name somebody is given for what they did with these eyes, and the stories that go from one village to the next. */
public final class RinneTales {
    /** How much of each deed it takes to be called after it, the heaviest first. */
    private static final Object[][] NAMES = {{RinneDeed.VILLAGES, 1}, {RinneDeed.EYES, 1}, {RinneDeed.WOKEN, 15}, {RinneDeed.MOONS, 3}, {RinneDeed.STARS, 5}, {RinneDeed.CRATERS, 3},
            {RinneDeed.SOULS, 15}, {RinneDeed.GUILTY, 10}, {RinneDeed.EATEN, 80}, {RinneDeed.READ, 25}, {RinneDeed.PULLED, 60}};

    private RinneTales() {}

    /** What {@code player} is called now, or null: whatever they have done most of, and a broken village before all else. */
    public static Component name(ServerPlayer player, RinneData rinne) {
        RinneDeed best = null;
        float most = 0;
        for (Object[] one : NAMES) {
            RinneDeed deed = (RinneDeed) one[0];
            float much = rinne.deed(deed) / (float) (int) (Integer) one[1] * (deed == RinneDeed.VILLAGES ? 3f : 1f);
            if (much >= 1f && much > most) {
                best = deed;
                most = much;
            }
        }
        if (best == null) {
            return null;
        }
        String village = best == RinneDeed.VILLAGES ? RinneScars.of(player.server).lastVillage(player.getUUID()) : "";
        return village.isEmpty() ? Component.translatable("earned.noirm." + best.key()) : Component.translatable("earned.noirm.villages.named", Component.translatable(village));
    }

    /** For their screen: the name (empty: none yet), then the places that carry theirs. */
    static List<Component> words(ServerPlayer player, RinneData rinne) {
        List<Component> out = new ArrayList<>();
        Component name = name(player, rinne);
        out.add(name == null ? Component.empty() : name);
        RinneScars.of(player.server).by(player.getUUID()).forEach(scar -> out.add(scar.named()));
        return out;
    }
}
