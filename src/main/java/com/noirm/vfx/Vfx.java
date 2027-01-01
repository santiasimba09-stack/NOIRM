package com.noirm.vfx;

import com.noirm.clan.Nature;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * NOIRM's effect presets, built in layers the way game VFX artists do (see docs/RESEARCH.md §4):
 * a short <b>anticipation</b> (energy gathering), a sharp <b>impact</b> (white-hot flash), a
 * <b>shockwave</b> ring, <b>sparks and debris</b> flying out, then a slow <b>follow-through</b>
 * (smoke, embers). Colours follow a palette per nature: near-white core, saturated middle, dark
 * edge.
 *
 * <p>Works on both sides: on the server the particles are sent to everyone nearby, on the client
 * (projectile trails) they're spawned directly.
 */
public final class Vfx {
    /**
     * Core (white-hot centre), mid (the nature's saturated colour), edge (deep shadow/smoke) and
     * accent (a contrasting second colour for sparks, rings and embers: the "pop").
     */
    public record Palette(int core, int mid, int edge, int accent) {
        public Palette(int core, int mid, int edge) {
            this(core, mid, edge, mid);
        }
    }

    public static final Palette NEUTRAL = new Palette(0xFFFFFF, 0xBFE0FF, 0x2A3040, 0xFFFFFF);
    public static final Palette HIT = new Palette(0xFFFFFF, 0xFFD870, 0x3A2A10, 0xFFFFFF);

    private Vfx() {}

    public static Palette palette(Nature nature) {
        if (nature == null) {
            return NEUTRAL;
        }
        // Vivid, high-contrast: a near-white core, a fully saturated middle, a deep shadow, and an
        // accent that pops against the middle colour.
        return switch (nature) {
            case FIRE -> new Palette(0xFFFBE0, 0xFF5200, 0x220600, 0xFFD000);
            case WATER -> new Palette(0xF2FFFF, 0x0A7CFF, 0x021A44, 0x7FFFFF);
            case WIND -> new Palette(0xFFFFFF, 0xD2DEE2, 0x4A565E, 0xEEFFF8); // pale grey-white air, grey dust (chakra wave)
            case EARTH -> new Palette(0xFFE8B0, 0xC4741E, 0x1E1206, 0xFFB050);
            case LIGHTNING -> new Palette(0xFFFFFF, 0x3FB8FF, 0x060E5A, 0xE0F8FF);
            case WOOD -> new Palette(0xF2FFD0, 0x3FD02A, 0x142808, 0xC8FF60);
            case ICE -> new Palette(0xFFFFFF, 0x6FE6FF, 0x0E3A80, 0xFFFFFF);
            case LAVA -> new Palette(0xFFF4A0, 0xFF3000, 0x140300, 0xFF9800);
            case STORM -> new Palette(0xFFFFFF, 0x2F9CFF, 0x06082E, 0x9FE4FF);
            case BOIL -> new Palette(0xFFFFFF, 0xFFB8A0, 0x4A3030, 0xFFF0E0);
            case EXPLOSION -> new Palette(0xFFFFE0, 0xFF9A10, 0x1E0800, 0xFF3A00);
            case MAGNET -> new Palette(0xE8E8FF, 0x5A5A9A, 0x06060E, 0xB0B0FF);
            case SCORCH -> new Palette(0xFFF6D0, 0xFF7000, 0x2E0C00, 0xFFC830);
            case DUST -> new Palette(0xFFFFFF, 0xEAF6FF, 0x6A88A0, 0xFFFFFF);
            case YIN -> new Palette(0xF0D8FF, 0x7A1AFF, 0x06000E, 0xC090FF);
            case YANG -> new Palette(0xFFFFF4, 0xFFD000, 0x5A3C00, 0xFFF4A0);
            case YIN_YANG -> new Palette(0xFFFFFF, 0xA890FF, 0x0C0C1A, 0xFFE060);
        };
    }

    /** A jutsu in its nature's colours; the caster's own colour shows only on a master's edges ({@link Ink#edge}). */
    public static Palette tint(net.minecraft.world.entity.LivingEntity caster, Palette palette) {
        return palette;
    }

    /** The colour of a body's own chakra; plain blue for whoever has none of their own. */
    public static int chakraColor(net.minecraft.world.entity.LivingEntity body) {
        int c = body == null ? 0 : com.noirm.chakra.ChakraIdentity.displayColor(body);
        return c == 0 ? 0x55B4FF : c;
    }

    /** A drawn body in {@code palette}'s look, or in its colour when it is no nature's. */
    public static Ink ink(InkKind kind, Palette palette) {
        InkLook look = InkLook.of(palette);
        return Ink.of(kind, look).edge(look == InkLook.COLOR ? palette.mid() : 0).near();
    }

    /**
     * The older calls for big soft particles, drawn as what they stood for: a ring runs over the ground, a big puff is a cloud, a big
     * glow is a flash. False: it is small, and stays a spark or fleck.
     */
    private static boolean drawn(Level level, ParticleOptions options, Vec3 at, int count, double spread, double speed) {
        if (!(options instanceof VfxOptions o)) {
            return false;
        }
        float big = Math.max(o.size(), o.endSize());
        switch (o.kind()) {
            case RING -> {
                if (big > 0.6f) {
                    colored(InkKind.SHOCK, o.endColor()).at(at).size(big).life(Math.max(8, o.lifetime())).near().send(level);
                }
                return true;
            }
            case SMOKE, SOOT, STEAM -> {
                double size = spread * 1.5 + big * 0.55 + speed * 2;
                if (count < 2 && big < 0.75f || size < 0.4) {
                    return false;
                }
                Ink.of(InkKind.PUFF, InkLook.COLOR).edge(o.color()).at(at).size(Math.min(7, size)).life(Math.max(10, (int) (o.lifetime() * 0.8))).near().send(level);
                return true;
            }
            case GLOW -> {
                if (big < 0.85f) {
                    return false;
                }
                if (o.lifetime() <= 12) {
                    colored(InkKind.FLASH, o.color() == 0xFFFFFF ? o.endColor() : o.color()).at(at).size(Math.min(3, big * 0.6)).life(6).near().send(level);
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static Ink colored(InkKind kind, int color) {
        for (Nature nature : Nature.values()) {
            Palette p = palette(nature);
            if (p.mid() == color || p.accent() == color && color != 0xFFFFFF) {
                return Ink.of(kind, InkLook.of(nature));
            }
        }
        return Ink.of(kind, InkLook.COLOR).edge(color);
    }

    // ---------------------------------------------------------------- building blocks

    public static VfxOptions glow(int color, int endColor, float size, float endSize, int life) {
        return new VfxOptions(VfxKind.GLOW, color, endColor, size, endSize, life, 0f, 0.9f);
    }

    public static VfxOptions spark(int color, float size, int life) {
        return new VfxOptions(VfxKind.SPARK, 0xFFFFFF, color, size, size * 0.2f, life, 0.04f, 0.88f);
    }

    public static VfxOptions smoke(int color, float size, int life) {
        return new VfxOptions(VfxKind.SMOKE, color, color, size, size * 2.2f, life, -0.004f, 0.92f);
    }

    public static VfxOptions ring(int color, float radius, int life) {
        return new VfxOptions(VfxKind.RING, 0xFFFFFF, color, 0.3f, radius, life, 0f, 1f);
    }

    public static VfxOptions shard(int color, float size, int life) {
        return new VfxOptions(VfxKind.SHARD, color, color, size, size * 0.6f, life, 0.06f, 0.96f);
    }

    /** {@code count} particles in a cloud of {@code spread}, flying out at about {@code speed}. */
    public static void burst(Level level, ParticleOptions options, Vec3 at, int count, double spread, double speed) {
        if (drawn(level, options, at, count, spread, speed)) {
            return;
        }
        if (level instanceof ServerLevel server) {
            server.sendParticles(options, at.x, at.y, at.z, count, spread, spread, spread, speed);
            return;
        }
        RandomSource random = level.random;
        for (int i = 0; i < count; i++) {
            level.addParticle(options, at.x + random.nextGaussian() * spread, at.y + random.nextGaussian() * spread,
                    at.z + random.nextGaussian() * spread, random.nextGaussian() * speed, random.nextGaussian() * speed, random.nextGaussian() * speed);
        }
    }

    /** One particle with an exact velocity. */
    public static void one(Level level, ParticleOptions options, Vec3 at, Vec3 velocity) {
        if (drawn(level, options, at, 1, 0, 0)) {
            return;
        }
        if (level instanceof ServerLevel server) {
            server.sendParticles(options, at.x, at.y, at.z, 0, velocity.x, velocity.y, velocity.z, 1);
        } else {
            level.addParticle(options, at.x, at.y, at.z, velocity.x, velocity.y, velocity.z);
        }
    }

    /** Particles flying straight out in every direction (a sphere of directions). */
    public static void radial(Level level, ParticleOptions options, Vec3 at, int count, double speed) {
        RandomSource random = level.random;
        for (int i = 0; i < count; i++) {
            Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.6, random.nextGaussian()).normalize();
            one(level, options, at, dir.scale(speed * (0.6 + 0.4 * random.nextDouble())));
        }
    }

    // ---------------------------------------------------------------- presets

    /** A blinding flash: the moment of impact, with a halo in the accent colour. */
    public static void flash(Level level, Vec3 at, Palette palette, float size) {
        ink(InkKind.FLASH, palette).at(at).size(size * 0.75).life(7).send(level);
    }

    /** A flat ring spreading over the ground: the nature's colour, then a thinner accent ring outside it. */
    public static void shockwave(Level level, Vec3 at, Palette palette, float radius) {
        ink(InkKind.SHOCK, palette).at(at).size(radius).life(8 + (int) (radius * 0.8f)).send(level);
    }

    /** Shakes the camera of every player within {@code radius} (stronger closer in). */
    public static void quake(Level level, Vec3 at, float strength, double radius) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        for (net.minecraft.server.level.ServerPlayer player : server.players()) {
            float felt = felt(strength, player.position().distanceTo(at), radius);
            if (felt <= 0) {
                continue;
            }
            // one push, never a tremble that goes on: only a clearly harder one comes through while the last is still fresh
            Push last = PUSHED.get(player);
            long now = server.getGameTime();
            if (last != null && now - last.at < PUSH_REST && now >= last.at && felt < last.felt * 1.5f) {
                continue;
            }
            PUSHED.put(player, new Push(now, felt));
            com.noirm.network.NoirmNetwork.sendToPlayer(player, com.noirm.network.CombatClientPackets.Feedback.simple(
                    com.noirm.network.CombatClientPackets.Feedback.Kind.SHAKE, Math.min(1.5f, felt)));
        }
    }

    private record Push(long at, float felt) {}

    private static final java.util.Map<net.minecraft.world.entity.player.Player, Push> PUSHED = com.noirm.data.BodyMaps.weak();
    /** Ticks after a push in which weaker ones aren't felt, and the weakest one that is felt at all. */
    public static final int PUSH_REST = 24;
    public static final float LEAST_PUSH = 0.14f;

    /** How much of a quake is felt {@code distance} away: it falls off fast, so other people's fights and training don't rattle your view. */
    public static float felt(float strength, double distance, double radius) {
        double reach = Math.min(radius, 6 + strength * 16);
        if (distance >= reach) {
            return 0;
        }
        double near = 1 - distance / reach;
        float felt = (float) (strength * near * near);
        return felt < LEAST_PUSH ? 0 : felt;
    }

    /**
     * Every jutsu's opening: the chakra pulled together at the hands. A and S rank jutsu also set the whole body alight with the
     * caster's own chakra and drive the dust away from their feet.
     */
    public static void castFlourish(Level level, net.minecraft.world.entity.LivingEntity caster, Palette palette, String rank) {
        Vec3 hands = caster.getEyePosition().add(caster.getViewVector(1f).scale(0.6)).add(0, -0.45, 0);
        boolean big = "A".equals(rank) || "S".equals(rank);
        ink(InkKind.FLASH, palette).at(hands).size(big ? 0.7 : 0.3).life(6).send(level);
        if (big) {
            boolean most = "S".equals(rank);
            Ink.of(InkKind.AURA, InkLook.COLOR).edge(chakraColor(caster)).on(caster).size(most ? 1.1 : 0.7).power(most ? 1 : 0.6)
                    .life(most ? 34 : 24).key(caster, 1).send(level);
            Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(caster.position()).size(most ? 3 : 2).wide(0.8).life(16).send(level);
        }
    }

    /**
     * A cone of the nature's energy from {@code from} along {@code dir}: layered glows thickening
     * with distance, accent streaks racing outward, smoke at the edges (Air Palm, fire streams).
     */
    public static void cone(Level level, Vec3 from, Vec3 dir, double range, Palette palette, float density) {
        ink(InkKind.JET, palette).at(from.add(dir.scale(0.4))).to(from.add(dir.scale(range))).size(Math.min(2.4, 0.35 + range * 0.13) * Math.min(1.3f, 0.7f + density * 0.3f)).life(5).send(level);
    }

    /** Energy gathering into a point (anticipation): particles start around it and fall inward. */
    public static void gather(Level level, Vec3 at, Palette palette, float radius, int count) {
        ink(InkKind.GATHER, palette).at(at).size(Math.max(0.35, radius * 0.45)).wide(8).life(4).send(level);
    }

    /** A hit landing: flash, sparks, a puff; heavies add a shockwave ring. */
    public static void hit(Level level, Vec3 at, Palette palette, boolean heavy) {
        flash(level, at, palette, heavy ? 1.3f : 0.7f);
        if (heavy) {
            ink(InkKind.SLIVERS, palette).at(at).size(0.9).life(9).send(level);
            shockwave(level, at.subtract(0, 0.8, 0), palette, 1.8f);
        }
    }

    /**
     * An explosion of {@code radius}: flash, a fireball of layered glows, a shockwave, sparks and
     * debris, then smoke rising and embers drifting.
     */
    public static void explosion(Level level, Vec3 at, Palette palette, float radius) {
        float r = Math.max(0.8f, radius);
        ink(InkKind.BLAST, palette).at(at).size(r).life((int) (20 + r * 5)).send(level);
        if (r >= 2.5f) {
            quake(level, at, Math.min(1.2f, r * 0.15f), r * 6);
        }
    }

    /** A ball of energy for one tick of a projectile's flight: hot core, coloured shell, a tail. */
    public static void orb(Level level, Vec3 at, Vec3 motion, Palette palette, float size) {
        ink(InkKind.BALL, palette).at(at).size(size * 0.5).life(3).send(level);
    }

    /**
     * A helix rising around a body: binds wrapping their target, genjutsu spirals, power-ups.
     * Two strands, the nature's colour and the accent, winding {@code turns} times.
     */
    public static void spiral(Level level, Vec3 feet, Palette palette, float radius, float height, float turns) {
        ink(InkKind.LINES_ROUND, palette).at(feet).size(height).wide(radius).life(10 + (int) (turns * 6)).send(level);
    }

    /** A blur from {@code from} to {@code to}: someone moving too fast to see (Body Flicker). */
    public static void streak(Level level, Vec3 from, Vec3 to, Palette palette) {
        for (Vec3 end : new Vec3[]{from, to}) {
            Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(end).size(0.9).wide(0.4).life(10).near().send(level);
        }
    }

    /** A shimmering aura around a body (cloaks, armor). */
    public static void aura(Level level, Vec3 feet, float width, float height, Palette palette, int count) {
        net.minecraft.world.entity.LivingEntity body = null;
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(feet, feet).inflate(0.4))) {
            if (Math.abs(e.getY() - feet.y) < 0.6 && (body == null || e.position().distanceToSqr(feet) < body.position().distanceToSqr(feet))) {
                body = e;
            }
        }
        Ink shown = ink(InkKind.AURA, palette).size(Math.min(1.2, 0.3 + count * 0.05)).wide(1).power(Math.min(1.3, 0.35 + count * 0.05)).life(12);
        if (body == null) {
            shown.at(feet).wide(width);
        } else {
            shown.on(body).seed(body.getId() * 131 + 7).key(body, 2);
            if (!level.isClientSide()) {
                com.noirm.chakra.Aura.special(body);
            }
        }
        shown.send(level);
    }

    /** A line of energy from {@code from} to {@code to} (beams, chakra threads). */
    public static void line(Level level, Vec3 from, Vec3 to, Palette palette, float width) {
        ink(InkKind.BEAM, palette).at(from).to(to).size(Math.max(0.03, width * 0.4)).life(3).send(level);
    }

    // ------------------------------------------------------------------ lightning

    /** A crackling lightning bolt from {@code from} to {@code to} (drawn by the client). */
    public static void bolt(Level level, Vec3 from, Vec3 to, int color, float width, int life, int branches) {
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            com.noirm.network.NoirmNetwork.sendNear(server, from, 96, new com.noirm.network.VfxPackets.Bolt(
                    from.x, from.y, from.z, to.x, to.y, to.z, color, width, life, branches));
        }
    }

    /** Lightning blue. */
    public static final int LIGHTNING = 0x5FB4FF;

    /** Small arcs crawling over a body (Lightning Armor, Chidori Current). */
    public static void arcs(Level level, net.minecraft.world.entity.Entity entity, int count, int color) {
        net.minecraft.util.RandomSource random = level.getRandom();
        for (int i = 0; i < count; i++) {
            Vec3 a = entity.position().add((random.nextDouble() - 0.5) * entity.getBbWidth() * 1.6, random.nextDouble() * entity.getBbHeight(),
                    (random.nextDouble() - 0.5) * entity.getBbWidth() * 1.6);
            Vec3 b = a.add((random.nextDouble() - 0.5) * 1.4, (random.nextDouble() - 0.5) * 1.2, (random.nextDouble() - 0.5) * 1.4);
            bolt(level, a, b, color, 0.07f, 3, 1);
        }
    }

    /** Bolts lashing outward from a point to the ground around it (impacts, discharges). */
    public static void discharge(Level level, Vec3 at, float radius, int count, int color) {
        net.minecraft.util.RandomSource random = level.getRandom();
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double dist = radius * (0.5 + 0.5 * random.nextDouble());
            Vec3 end = at.add(Math.cos(angle) * dist, -random.nextDouble() * radius * 0.6, Math.sin(angle) * dist);
            bolt(level, at, end, color, 0.12f, 6, 2);
        }
    }
}
