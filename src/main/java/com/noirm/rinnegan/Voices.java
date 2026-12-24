package com.noirm.rinnegan;

import com.noirm.data.BodyMaps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;

/** What people say out loud where they stand: over their heads for a moment, for whoever is near enough to hear it, instead of in the chat. */
public final class Voices {
    private static final double HEARD = 44;
    private static final Map<LivingEntity, Long> SPOKEN = BodyMaps.weak();

    private Voices() {}

    /** {@code who} says {@code line}; not while they are still saying something else. */
    public static boolean say(LivingEntity who, Component line, int ticks) {
        if (!(who.level() instanceof ServerLevel level) || !who.isAlive() || SPOKEN.getOrDefault(who, 0L) > level.getGameTime()) {
            return false;
        }
        SPOKEN.put(who, level.getGameTime() + ticks);
        Rinnegan.near(level, who.position(), HEARD, new RinnePackets.Spoken(who.getId(), line, ticks));
        return true;
    }

    /** One of {@code many} lines under {@code key}. */
    public static boolean say(LivingEntity who, String key, int many, int ticks, Object... args) {
        return say(who, Component.translatable(key + "." + who.getRandom().nextInt(many), args), ticks);
    }

    static boolean speaks(LivingEntity who) {
        return SPOKEN.getOrDefault(who, 0L) > who.level().getGameTime();
    }
}
