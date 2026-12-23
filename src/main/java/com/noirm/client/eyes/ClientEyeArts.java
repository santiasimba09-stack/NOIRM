package com.noirm.client.eyes;

import com.noirm.dojutsu.EyeArtPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What the server said the Mangekyō's arts look like right now; {@link EyeArtsRenderer} draws it. */
public final class ClientEyeArts {
    record Held(int other, long since, long until) {}

    static final class Orb {
        Vec3 at, before;
        float radius;
        long since, moved, until;
        long gone = -1;
    }

    static final class Crow {
        Vec3 at, before, speed;
        final Vec3 home;
        final float beat, size;
        int age;
        final int life;

        Crow(Vec3 at, Vec3 speed, Vec3 home, float beat, float size, int life) {
            this.at = before = at;
            this.speed = speed;
            this.home = home;
            this.beat = beat;
            this.size = size;
            this.life = life;
        }
    }

    static final class Feather {
        Vec3 at, before;
        final Vec3 blown;
        final float turn, size;
        final int life;
        int age;

        Feather(Vec3 at, Vec3 blown, float turn, float size, int life) {
            this.at = before = at;
            this.blown = blown;
            this.turn = turn;
            this.size = size;
            this.life = life;
        }
    }

    static final List<Feather> FEATHERS = new ArrayList<>();
    static final Map<Integer, Held> FLAMES = new HashMap<>();
    static final Map<EyeArtPackets.Hold, Map<Integer, Held>> HOLDS = new EnumMap<>(EyeArtPackets.Hold.class);
    static final Map<Integer, Orb> ORBS = new HashMap<>();
    static final List<Crow> CROWS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static ClientLevel world;

    static {
        for (EyeArtPackets.Hold hold : EyeArtPackets.Hold.values()) {
            HOLDS.put(hold, new HashMap<>());
        }
    }

    private ClientEyeArts() {}

    static long now() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime();
    }

    /** Another world (or none): nothing of the last one is left. */
    static void checkWorld() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != world) {
            world = level;
            FLAMES.clear();
            HOLDS.values().forEach(Map::clear);
            ORBS.clear();
            CROWS.clear();
            FEATHERS.clear();
        }
    }

    private static EyeArtPackets.Hearing hearing;
    private static long heardAt;

    public static void hearing(EyeArtPackets.Hearing packet) {
        checkWorld();
        hearing = packet;
        heardAt = now();
    }

    /** How well you hear, blind because your eyes have gone dark (1–3); 0 if they haven't. */
    public static int blindLevel() {
        return hearing == null || !hearing.eyesGone() || now() - heardAt > 50 ? 0 : hearing.level();
    }

    public static void flames(int entity, int ticks) {
        checkWorld();
        put(FLAMES, entity, 0, ticks);
    }

    public static void hold(EyeArtPackets.Body body) {
        checkWorld();
        put(HOLDS.get(body.hold()), body.entity(), body.other(), body.ticks());
    }

    private static void put(Map<Integer, Held> map, int entity, int other, int ticks) {
        if (ticks <= 0) {
            map.remove(entity);
        } else {
            Held old = map.get(entity);
            map.put(entity, new Held(other, old == null || old.until() < now() ? now() : old.since(), now() + ticks));
        }
    }

    static boolean isHeld(EyeArtPackets.Hold hold, int entity) {
        Held held = HOLDS.get(hold).get(entity);
        return held != null && held.until() > now();
    }

    public static void orb(EyeArtPackets.Orb packet) {
        checkWorld();
        Orb orb = ORBS.get(packet.id());
        if (packet.ticks() <= 0) {
            if (orb != null && orb.gone < 0) {
                orb.gone = now();
            }
            return;
        }
        if (orb == null) {
            orb = new Orb();
            orb.since = now();
            orb.at = packet.at();
            ORBS.put(packet.id(), orb);
        }
        orb.before = orb.at;
        orb.at = packet.at();
        orb.moved = now();
        orb.radius = packet.radius();
        orb.until = now() + packet.ticks();
    }

    public static void crows(EyeArtPackets.Crows packet) {
        checkWorld();
        for (int i = 0; i < Math.min(80, packet.count()) && CROWS.size() < 240; i++) {
            boolean returns = i % 3 == 0;
            Vec3 speed = new Vec3(RANDOM.nextGaussian(), RANDOM.nextFloat() * 1.3 + 0.1, RANDOM.nextGaussian()).normalize().scale(0.25 + RANDOM.nextFloat() * 0.3);
            Vec3 at = (returns ? packet.to().add(speed.scale(9)) : packet.from()).add(RANDOM.nextGaussian() * 0.25, RANDOM.nextGaussian() * 0.5, RANDOM.nextGaussian() * 0.25);
            CROWS.add(new Crow(at, returns ? speed.scale(-1) : speed, returns ? packet.to() : null, RANDOM.nextFloat() * 6f, 0.55f + RANDOM.nextFloat() * 0.4f,
                    returns ? 9 : 34 + RANDOM.nextInt(24)));
        }
        for (int i = 0; i < packet.count() / 2; i++) {
            feather((i % 3 == 0 ? packet.to() : packet.from()).add(RANDOM.nextGaussian() * 0.4, RANDOM.nextFloat() * 1.2, RANDOM.nextGaussian() * 0.4), 0.16);
        }
    }

    /** A feather comes loose at {@code at}. */
    public static void feather(Vec3 at, double blow) {
        if (FEATHERS.size() < 160) {
            FEATHERS.add(new Feather(at, new Vec3(RANDOM.nextGaussian() * blow, RANDOM.nextFloat() * blow, RANDOM.nextGaussian() * blow), RANDOM.nextFloat() * 6.28f,
                    0.3f + RANDOM.nextFloat() * 0.25f, 50 + RANDOM.nextInt(40)));
        }
    }

    static void tick() {
        checkWorld();
        FEATHERS.removeIf(f -> ++f.age > f.life);
        for (Feather f : FEATHERS) {
            f.before = f.at;
            f.at = f.at.add(f.blown.scale(Math.pow(0.86, f.age))).add(0, -0.035, 0);
        }
        long now = now();
        FLAMES.values().removeIf(h -> h.until() < now);
        HOLDS.values().forEach(map -> map.values().removeIf(h -> h.until() + StoppedTime.AFTER < now)); // (time's face still has to fall apart)
        ORBS.values().removeIf(o -> o.gone >= 0 && now - o.gone > 8 || o.gone < 0 && now > o.until + 20);
        CROWS.removeIf(c -> ++c.age > c.life);
        for (Crow crow : CROWS) {
            crow.before = crow.at;
            crow.at = crow.at.add(crow.speed);
            if (crow.home == null) {
                crow.speed = crow.speed.scale(0.985).add(RANDOM.nextGaussian() * 0.02, 0.012 + RANDOM.nextGaussian() * 0.015, RANDOM.nextGaussian() * 0.02);
            }
        }
    }
}
