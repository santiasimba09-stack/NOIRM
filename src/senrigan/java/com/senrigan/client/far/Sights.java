package com.senrigan.client.far;

import com.noirm.world.lands.LandKind;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;
import com.senrigan.far.FarStore;
import com.senrigan.horizon.Sight;
import com.senrigan.world.AtlasMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** What lives on the horizon: the lights and the smoke of villages, and what the server says can be seen from afar. */
public final class Sights {
    /** A village as it looks from afar. */
    private record Village(Settlement place, boolean found, float[] lamps) {}

    private static final class Shown {
        Sight sight;
        int age;
        float strength;
        final RandomSource random = RandomSource.create();
        /** Flashes that are burning now: x, y, z, age, size, colour. */
        final List<float[]> flashes = new ArrayList<>();
    }

    private record Later(int at, SoundEvent sound, Vec3 from, float volume, float pitch) {}

    private static volatile List<Village> villages = List.of();
    private static volatile Settlement mist;
    private static final Map<Integer, Shown> SHOWN = new HashMap<>();
    private static final List<Later> LATER = new ArrayList<>();
    private static int now;

    private Sights() {}

    static void clear() {
        villages = List.of();
        mist = null;
        SHOWN.clear();
        LATER.clear();
    }

    /** Which villages lie within reach and which of them have been found. On the memory thread. */
    static void look(AtlasMap map, FarStore store, MistWall wall, int x, int z, int range) {
        if (map == null) { // a world with no plan of ours has no villages of ours
            villages = List.of();
            mist = null;
            wall.round(null);
            return;
        }
        Set<Settlement> all = new LinkedHashSet<>();
        for (int d = 0; d < 5; d++) {
            int ax = x + (d == 1 ? range : d == 2 ? -range : 0), az = z + (d == 3 ? range : d == 4 ? -range : 0);
            all.addAll(map.settlementsNear(ax, az, range * 2));
        }
        List<Village> out = new ArrayList<>();
        Settlement misty = null;
        for (Settlement s : all) {
            double far = s.distanceTo(x, z);
            if (s.role() == SettlementRole.CAPITAL && s.kind() == LandKind.WATER && far < range + 5000 && (misty == null || far < misty.distanceTo(x, z))) {
                misty = s;
            }
            if (far < range && s.role() != SettlementRole.ELDERS) {
                Random r = new Random(s.x() * 31L + s.z());
                int n = s.role() == SettlementRole.CAPITAL ? 70 : s.role() == SettlementRole.TOWN ? 22 : 5;
                float reach = s.role() == SettlementRole.CAPITAL ? 130 : s.role() == SettlementRole.TOWN ? 55 : 12;
                float[] lamps = new float[n * 4];
                for (int i = 0; i < n; i++) {
                    double a = r.nextDouble() * Math.PI * 2, q = Math.sqrt(r.nextDouble()) * reach;
                    lamps[i * 4] = (float) (Math.cos(a) * q);
                    lamps[i * 4 + 1] = 2 + r.nextFloat() * (s.role() == SettlementRole.CAPITAL ? 14 : 6);
                    lamps[i * 4 + 2] = (float) (Math.sin(a) * q);
                    lamps[i * 4 + 3] = r.nextFloat();
                }
                out.add(new Village(s, store.knows(s.x(), s.z()), lamps));
            }
        }
        out.sort(Comparator.comparingDouble(v -> v.place.distanceTo(x, z)));
        villages = List.copyOf(out.subList(0, Math.min(out.size(), 90)));
        mist = misty;
        wall.round(misty);
    }

    /** The village of the Mist whose wall stands near, or null. */
    static Settlement mist() {
        return mist;
    }

    public static void show(Sight s) {
        if (s.ticks() <= 0) {
            Shown old = SHOWN.get(s.id());
            if (old != null) {
                old.sight = new Sight(old.sight.kind(), s.id(), old.sight.x(), old.sight.y(), old.sight.z(), old.sight.colour(), old.sight.power(), Math.min(old.sight.ticks(), old.age + 60));
            }
            return;
        }
        Shown n = SHOWN.computeIfAbsent(s.id(), k -> new Shown());
        if (n.sight == null || n.sight.kind() != s.kind()) {
            n.age = 0;
            if (s.kind() == Sight.Kind.PILLAR) {
                hear(SoundEvents.WARDEN_SONIC_CHARGE, s.x(), s.y(), s.z(), 1.6f, .5f, 6000);
                hear(SoundEvents.LIGHTNING_BOLT_THUNDER, s.x(), s.y(), s.z(), 1.4f, .55f, 9000);
            }
        }
        n.sight = s;
    }

    // ================================================================ every tick

    static void tick(Minecraft mc, ClientLevel world) {
        now++;
        for (var it = SHOWN.values().iterator(); it.hasNext(); ) {
            Shown s = it.next();
            s.age++;
            int left = s.sight.ticks() - s.age;
            if (left < 0) {
                it.remove();
                continue;
            }
            s.strength = Math.min(1, Math.min(s.age / 30f, left / 60f));
            s.flashes.removeIf(f -> ++f[3] > 14);
            if (s.sight.kind() == Sight.Kind.WAR) {
                war(s);
            }
        }
        if (mist != null && now % 20 == 0) {
            bells(mc);
        }
        for (var it = LATER.iterator(); it.hasNext(); ) {
            Later l = it.next();
            if (l.at <= now) {
                it.remove();
                Vec3 ear = mc.gameRenderer.getMainCamera().getPosition(), way = l.from.subtract(ear);
                Vec3 at = ear.add(way.normalize().scale(Math.min(14, way.length())));
                mc.getSoundManager().play(new SimpleSoundInstance(l.sound, SoundSource.WEATHER, l.volume, l.pitch, RandomSource.create(), at.x, at.y, at.z));
            }
        }
    }

    /** In the white wall a ship's bell answers from somewhere: low and far, once or twice. */
    private static void bells(Minecraft mc) {
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        RandomSource r = RandomSource.create();
        if (FarView.wall().at(ear.x, ear.y, ear.z) < .35f || r.nextInt(11) != 0) {
            return;
        }
        double a = r.nextDouble() * Math.PI * 2;
        Vec3 from = ear.add(Math.cos(a) * 60, 0, Math.sin(a) * 60);
        float pitch = .5f + .12f * r.nextInt(3);
        for (int i = 0; i <= r.nextInt(2); i++) {
            LATER.add(new Later(now + 1 + i * 26, SoundEvents.BELL_BLOCK, from, .5f - .15f * i, pitch));
        }
        if (r.nextInt(3) == 0) { // and wood that creaks
            LATER.add(new Later(now + 40, SoundEvents.WOODEN_TRAPDOOR_CLOSE, from, .25f, .5f));
        }
    }

    private static final int[] BLOWS = {0xFF8A2E, 0xFFC04A, 0x9FD4FF, 0xBFE8FF, 0xFF5A3C, 0xFFF0C0, 0x7FB4FF};

    /** A battle: bursts of fire and lightning, sometimes a quick string of them, now and then a great one. */
    private static void war(Shown s) {
        RandomSource r = s.random;
        float power = s.sight.power();
        boolean string = !s.flashes.isEmpty() && r.nextInt(5) == 0;
        if (string || r.nextInt(Math.max(4, (int) (26 / power))) == 0) {
            boolean great = r.nextInt(14) == 0;
            double a = r.nextDouble() * Math.PI * 2, q = Math.sqrt(r.nextDouble()) * 70;
            float x = (float) (Math.cos(a) * q), z = (float) (Math.sin(a) * q), y = 2 + r.nextFloat() * (great ? 30 : 16);
            s.flashes.add(new float[] {x, y, z, 0, (great ? 60 : 16 + r.nextFloat() * 18) * Mth.sqrt(power), r.nextInt(BLOWS.length)});
            hear(great ? SoundEvents.LIGHTNING_BOLT_THUNDER : SoundEvents.GENERIC_EXPLODE, s.sight.x() + x, s.sight.y(), s.sight.z() + z, great ? 1.8f : .9f, great ? .6f : .5f + r.nextFloat() * .2f,
                    great ? 7000 : 3200);
        }
    }

    /** A sound far away: it comes when it has crossed the land, and softer the longer it took. */
    private static void hear(SoundEvent sound, double x, double y, double z, float volume, float pitch, double reach) {
        Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double d = ear.distanceTo(new Vec3(x, y, z));
        if (d < 90 || d > reach || LATER.size() > 24) { // near by, the real thing makes the noise
            return;
        }
        LATER.add(new Later(now + (int) (d / 340 * 20), sound, new Vec3(x, y, z), (float) (volume * Math.pow(1 - d / reach, 1.6)), pitch));
    }

    // ================================================================ every frame

    private static final int LAMP = 0xFFC36B, PALE = 0xFFE9C4;

    /**
     * @param night 0 by day, 1 in the dark
     * @param day   the light on smoke
     */
    static void draw(Sparks out, ClientLevel world, float partial, float night, Vec3 day, int near, boolean sharingan) {
        long clock = Math.floorMod(world.getDayTime(), 24000L);
        float late = clock > 17000 && clock < 23000 ? .45f : 1; // most people sleep
        float t = (now + partial) / 20f, windX = 1.5f, windZ = .7f;
        for (Village v : villages) {
            Settlement s = v.place;
            double far = Math.hypot(s.x() - out.ex, s.z() - out.ez);
            if (far < near - 90) {
                continue;
            }
            float own = Math.floorMod(s.x() * 7 + s.z(), 97) / 97f;
            boolean capital = s.role() == SettlementRole.CAPITAL;
            float size = capital ? 1 : s.role() == SettlementRole.TOWN ? .55f : .22f;
            if (night > .02f) {
                out.add(Sparks.LIGHT, s.x(), s.y() + 14, s.z(), 260 * size, 120 * size, LAMP, .9f, .16f * night, own); // the glow over the roofs
                if (!v.found) {
                    for (int i = 0; i < v.lamps.length; i += 4) {
                        float o = v.lamps[i + 3];
                        if (o < late) {
                            float flicker = .82f + .18f * Mth.sin(t * (2 + o * 5) + o * 60);
                            out.add(Sparks.LIGHT, s.x() + v.lamps[i], s.y() + v.lamps[i + 1], s.z() + v.lamps[i + 2], 3.4f, 3.4f, o < .3f ? PALE : LAMP, 1.1f, night * flicker, o);
                        }
                    }
                }
            }
            int fires = capital ? 5 : s.role() == SettlementRole.TOWN ? 2 : 1;
            for (int f = 0; f < fires && far < 9000; f++) {
                int k = f * 4 % v.lamps.length;
                column(out, s.x() + v.lamps[k], s.y() + 9, s.z() + v.lamps[k + 2], capital ? 95 : 60, 3.2f, 15, 5, t * .55f + own * 9 + f * 3, day, 1, .34f, windX, windZ);
            }
        }
        for (Shown s : SHOWN.values()) {
            Sight g = s.sight;
            float k = s.strength;
            float own = Math.floorMod(g.id(), 89) / 89f;
            switch (g.kind()) {
                case WAR -> {
                    for (int i = 0; i < 3; i++) {
                        column(out, g.x() + Mth.cos(i * 2.1f + own * 6) * 45, g.y(), g.z() + Mth.sin(i * 2.1f + own * 6) * 45, 170 + 60 * i, 12, 52, 9, t * .5f + i * 4, day.scale(.42), 1, .62f * k, windX * 2.2f, windZ * 2.2f);
                    }
                    float fire = .7f + .3f * Mth.sin(t * 7 + own * 20) * Mth.sin(t * 3.1f);
                    out.add(Sparks.LIGHT, g.x(), g.y() + 12, g.z(), 120, 46, 0xFF7A30, 1, (.22f + .5f * night) * fire * k, own);
                    for (float[] f : s.flashes) {
                        float a = (f[3] + partial) / 14, b = a < .12f ? a / .12f : (float) Math.pow(1 - a, 2.2);
                        int c = BLOWS[(int) f[5]];
                        out.add(Sparks.LIGHT, g.x() + f[0], g.y() + f[1], g.z() + f[2], f[4] * (1 + a), f[4] * (1 + a), c, 1.5f, b * k, f[5]);
                        out.add(Sparks.LIGHT, g.x() + f[0], g.y() + f[1] + 30, g.z() + f[2], f[4] * 5, f[4] * 3.4f, c, .5f, b * .5f * k, f[5]); // lights up its own smoke
                    }
                }
                case PILLAR -> {
                    float p = g.power(), rise = Mth.clamp((s.age + partial) / 16f, 0, 1), high = (float) (260 + 190 * p) * (1 - (1 - rise) * (1 - rise));
                    float beat = .9f + .1f * Mth.sin(t * 9);
                    out.add(Sparks.PILLAR, g.x(), g.y() + high - 6, g.z(), 26 + 26 * p, high, g.colour(), 1.15f, k * beat, own);
                    out.add(Sparks.LIGHT, g.x(), g.y() + 10, g.z(), 130 + 90 * p, 70 + 40 * p, g.colour(), 1, .75f * k * beat, own);
                    for (int i = 0; i < 3; i++) {
                        float a = Mth.frac(t * .45f + i / 3f);
                        out.add(Sparks.RING, g.x(), g.y() + 8 + a * high * 1.1, g.z(), 40 + 170 * a, 12 + 40 * a, g.colour(), 1, (1 - a) * .5f * k, i);
                    }
                }
                case FIRE -> {
                    float flick = .75f + .25f * Mth.sin(t * 11 + own * 30) * Mth.sin(t * 4.3f + own);
                    out.add(Sparks.LIGHT, g.x(), g.y() + 9, g.z(), 26, 26, 0xFFA040, 1.5f, (.5f + .5f * night) * flick * k, own);
                    out.add(Sparks.LIGHT, g.x(), g.y() + 12, g.z(), 90, 60, g.colour(), 1, .35f * k * (.3f + .7f * night), own);
                    Vec3 lit = new Vec3((g.colour() >> 16 & 255) / 255.0, (g.colour() >> 8 & 255) / 255.0, (g.colour() & 255) / 255.0).multiply(day.add(.12, .12, .12)).scale(1.15);
                    column(out, g.x(), g.y() + 12, g.z(), 210, 6, 26, 11, t * .7f, lit, 1, .8f * k, windX * .8f, windZ * .8f);
                }
                case ASHES -> column(out, g.x(), g.y(), g.z(), 120, 6, 30, 6, t * .35f, day.scale(.5), 1, .4f * k, windX * 1.6f, windZ * 1.6f);
            }
            if (sharingan && g.kind() != Sight.Kind.PILLAR && g.kind() != Sight.Kind.ASHES) { // the eye sees the chakra under the smoke
                out.add(Sparks.PILLAR, g.x(), g.y() + 70, g.z(), 30, 90, 0x66A8FF, 1, .5f * k, own);
            }
        }
        if (mist != null && night < 2) {
            ships(out, day, t);
        }
    }

    /** Smoke that climbs, spreads and leans with the wind. */
    private static void column(Sparks out, double x, double y, double z, float high, float from, float to, int puffs, float t, Vec3 light, float bright, float alpha, float wx, float wz) {
        for (int i = 0; i < puffs; i++) {
            float a = Mth.frac(i / (float) puffs + t / puffs), own = Mth.frac(i * .618f + (float) Math.floor(i / (float) puffs + t / puffs) * .37f);
            float lean = a * a * high * .35f, r = from + (to - from) * (float) Math.sqrt(a);
            float b = Mth.clamp(a * 6, 0, 1) * (1 - a) * (1 - a * .3f);
            out.add(Sparks.SMOKE, x + wx * lean + Mth.sin(own * 40 + t) * r * .25, y + a * high, z + wz * lean, r, r * .9f, (float) light.x * bright, (float) light.y * bright, (float) light.z * bright, alpha * b * 1.6f, own);
        }
    }

    /** From inside the white wall: shapes of ships that slide by, a bell somewhere. */
    private static void ships(Sparks out, Vec3 day, float t) {
        float in = FarView.wall().at(out.ex, out.ey, out.ez);
        if (in < .15f || out.ey > 110) {
            return;
        }
        for (int i = 0; i < 3; i++) {
            float turn = t * .012f + i * 2.4f, away = 34 + 10 * Mth.sin(t * .05f + i * 2), here = Mth.clamp(Mth.sin(t * .07f + i * 1.9f) * 2, 0, 1);
            var world = Minecraft.getInstance().level;
            if (world == null || world.getFluidState(net.minecraft.core.BlockPos.containing(out.ex + Mth.cos(turn) * away, 62.5, out.ez + Mth.sin(turn) * away)).isEmpty()) {
                continue; // no ships on land
            }
            out.add(Sparks.SHIP, out.ex + Mth.cos(turn) * away, 71 + .4 * Mth.sin(t + i), out.ez + Mth.sin(turn) * away, 13, 12, (float) day.x * .55f, (float) day.y * .6f, (float) day.z * .66f, .32f * here * in, i);
        }
    }

    static Set<Integer> shown() {
        return new HashSet<>(SHOWN.keySet());
    }
}
