package com.noirm.jutsu;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.Struggle;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.world.Destruction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Two jutsu let go at each other at nearly the same moment (docs/WAVE_CHAKRA_LOOKS.md, "Where jutsu meet"). Neither goes through: they lean
 * against each other with a bright line between, both casters push ({@link Struggle}) and the line wanders to the one who is losing. What the
 * natures do to each other goes on meanwhile: fire and water throw up steam that hides both, wind feeds fire, lightning runs up the water to whoever
 * pours it, earth dams water, lightning splits earth, wind cuts lightning. A jutsu that is far stronger than what it meets just goes through it,
 * whatever the natures. Two spheres in two hands (Rasengan, Chidori) grind together into one black and white ball until it bursts.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class JutsuMeeting {
    /** Jutsu that go straight ahead and can be met. */
    private static final Set<String> FRONT = Set.of("stream", "wave", "beast", "burst", "dust_ray", "wind_crescent", "false_darkness", "laser", "air_drill", "rasenshuriken",
            "tornado", "acid_breath", "oil_flame_bullet", "ice_whale", "ice_lance", "sand_tide", "storm_tide", "lightning_beast", "bending_laser", "spiral", "detach_cone", "projectile");
    /** Spheres held in a hand. */
    private static final Set<String> SPHERES = Set.of("rasengan", "dash_strike");
    /** Chakra a projectile must cost before it is more than something to dodge. */
    private static final float GREAT_SHOT = 25;
    /** How long ago (ticks) the other one may have been let go, and how many ticks of seals may still be missing. */
    private static final int JUST = 14, NEARLY = 12;
    private static final float IN_HAND = 0.55f;
    private static final double REACH = 30, TOUCH = 5.5;
    /** This many times stronger and there is nothing to push against. */
    public static final float ROLLS_OVER = 2.6f;
    /** How much stronger the better nature is. */
    private static final float BETTER = 1.5f;

    /** What a side has in the meeting. */
    private record Side(LivingEntity body, Nature nature, InkLook look, float weight, float damage, float radius, int fire, boolean beast, boolean shark, boolean sphere, JutsuProjectile shot) {
        Vec3 from() {
            return beast ? body.position().subtract(body.getViewVector(1f).multiply(1.2, 0, 1.2)) : nature == Nature.FIRE || nature == Nature.WATER || nature == Nature.LAVA ? Arts.mouth(body) : Arts.hands(body);
        }

        float thick() {
            return Mth.clamp(0.5f + weight * 0.045f, 0.6f, 2.6f);
        }
    }

    private record Out(JutsuContext ctx, long at) {}

    private static final Map<LivingEntity, Out> OUT = com.noirm.data.BodyMaps.weak();
    private static final Map<LivingEntity, Long> CUT = com.noirm.data.BodyMaps.weak();
    private static final List<JutsuMeeting> RUNNING = new ArrayList<>();
    /** Whose jutsu is being let go right now ({@link GreatTechniques#later} asks): what it starts can be cut off. */
    private static LivingEntity letting;
    private static long since;

    private final ServerLevel level;
    private final Side a, b;
    private Struggle struggle;
    private Vec3 line;
    private int age;
    private Struggle.Outcome outcome;

    private JutsuMeeting(ServerLevel level, Side a, Side b) {
        this.level = level;
        this.a = a;
        this.b = b;
        this.line = a.body.position().add(b.body.position()).scale(0.5).add(0, 1.2, 0);
    }

    // ------------------------------------------------------------------ who can meet whom

    public static boolean front(JutsuDefinition def) {
        return FRONT.contains(def.behavior()) && (!"projectile".equals(def.behavior()) || def.chakraCost() >= GREAT_SHOT && def.params().count() <= 2);
    }

    private static boolean sphere(JutsuDefinition def) {
        return SPHERES.contains(def.behavior());
    }

    /** What a jutsu is worth here: its rank, its caster's power, what was poured in. */
    private static float weight(JutsuContext ctx) {
        float rank = switch (ctx.def().rank()) {
            case "S" -> 24;
            case "A" -> 17;
            case "B" -> 12;
            case "C" -> 8;
            default -> 5;
        };
        return rank * ctx.power() * (0.6f + 0.4f * ctx.charge()) * ctx.grown();
    }

    private static Side side(JutsuContext ctx) {
        JutsuDefinition def = ctx.def();
        JutsuDefinition.Params p = ctx.params();
        Nature nature = def.nature().orElse(null);
        boolean sphere = sphere(def), beast = "beast".equals(def.behavior());
        InkLook look = nature == Nature.EXPLOSION && beast ? InkLook.CLAY : "panther".equals(p.look()) ? InkLook.BLACK_LIGHTNING : InkLook.of(nature);
        float damage = (p.damage() + p.chargeDamage() * ctx.charge()) * ctx.power();
        return new Side(ctx.caster(), nature, look, weight(ctx), Math.max(damage, 6 * ctx.power()), Math.max(1.5f, p.radius()), p.fireSeconds(), beast, "shark".equals(p.look()), sphere, null);
    }

    private static Side side(JutsuProjectile shot) {
        return new Side((LivingEntity) shot.getOwner(), shot.nature(), InkLook.of(shot.nature()), shot.clashPower(), shot.damage(), Math.max(1.5f, shot.blastRadius()), shot.nature() == Nature.FIRE ? 4 : 0, false, false, false, shot);
    }

    /** Is {@code other} sending, or about to send, something at {@code me} that could be met? For ninjas who answer it. */
    public static JutsuDefinition coming(LivingEntity other, LivingEntity me) {
        JutsuCaster.Casting casting = JutsuCaster.casting(other);
        return casting != null && front(casting.def()) && casting.sealing() && facing(other, me, 25) ? casting.def() : null;
    }

    private static boolean facing(LivingEntity from, LivingEntity to, double degrees) {
        Vec3 way = Arts.chest(to).subtract(from.getEyePosition());
        return way.length() < 1.5 || way.normalize().dot(from.getViewVector(1f)) > Math.cos(Math.toRadians(degrees));
    }

    /**
     * {@code ctx} is being let go. Is there something coming the other way? Then it is met: nothing else may happen here (true). Otherwise it is remembered
     * for a moment, for whoever answers it.
     */
    static boolean met(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        boolean front = front(ctx.def()), sphere = sphere(ctx.def());
        if (!front && !sphere || in(caster)) {
            return false;
        }
        long now = ctx.level().getGameTime();
        OUT.put(caster, new Out(ctx, now));
        double reach = front ? REACH : TOUCH + ctx.params().range() * 0.6;
        JutsuContext theirs = null;
        double best = reach;
        for (LivingEntity other : ctx.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(reach), e -> e != caster && e.isAlive() && JutsuEffects.isTarget(caster, e))) {
            double far = other.distanceTo(caster);
            if (far < best && !in(other) && facing(caster, other, front ? 22 : 40) && facing(other, caster, front ? 30 : 60) && other.hasLineOfSight(caster)) {
                JutsuContext c = answer(other, front, now);
                if (c != null && !("projectile".equals(c.def().behavior()) && "projectile".equals(ctx.def().behavior()))) { // two shots meet in the air by themselves
                    theirs = c;
                    best = far;
                }
            }
        }
        if (theirs == null) {
            return false;
        }
        Side mine = side(ctx), other = side(theirs);
        float ratio = strength(mine, other) / Math.max(0.1f, strength(other, mine));
        if (ratio >= ROLLS_OVER) { // it goes straight through the other one
            stop(theirs.caster());
            breaks(ctx.level(), other, Arts.hands(other.body).lerp(Arts.hands(caster), 0.4), caster.getViewVector(1f));
            return false;
        }
        if (ratio <= 1 / ROLLS_OVER) {
            breaks(ctx.level(), mine, Arts.hands(caster).add(caster.getViewVector(1f)), other.body.getViewVector(1f));
            return true;
        }
        if (!begin(ctx.level(), mine, other, null)) {
            return false;
        }
        stop(theirs.caster());
        stop(caster);
        return true;
    }

    /** What {@code other} has going against us: just let go, or nearly there (then it comes now). */
    private static JutsuContext answer(LivingEntity other, boolean front, long now) {
        Out out = OUT.get(other);
        if (out != null && now - out.at <= JUST && (front ? front(out.ctx.def()) : sphere(out.ctx.def()))) {
            return out.ctx;
        }
        JutsuCaster.Casting casting = JutsuCaster.casting(other);
        if (casting == null && !front && other instanceof com.noirm.entity.SparringNinja ninja) {
            return inHand(ninja);
        }
        if (casting == null || casting.def().cast() == CastType.CHANNEL || !(front ? front(casting.def()) && (casting.pouring() || casting.sealing() && casting.sealTicks <= NEARLY) : sphere(casting.def()) && !casting.sealing())) {
            return null;
        }
        return JutsuCaster.now(other, casting);
    }

    /** A ninja who knows such a sphere too sees the other one come and thrusts their own against it, now and then. */
    private static JutsuContext inHand(com.noirm.entity.SparringNinja ninja) {
        if (!CombatSystem.canAct(ninja) || ninja.getRandom().nextFloat() > IN_HAND) {
            return null;
        }
        for (net.minecraft.resources.ResourceLocation id : ninja.castableJutsu()) {
            JutsuDefinition def = JutsuData.get(id);
            if (def != null && sphere(def) && JutsuCaster.npcReady(ninja, id) && JutsuCaster.checkRequirements(ninja, id, def) == JutsuCaster.Result.OK && ninja.tryUseChakra(JutsuCaster.cost(ninja, id, def))) {
                JutsuCaster.afterNpcCast(ninja, id, def);
                return new JutsuContext(ninja, id, def, JutsuCaster.power(ninja, id, def), 1f);
            }
        }
        return null;
    }

    /** {@code a}'s weight against {@code b}, its nature's advantage counted. */
    private static float strength(Side a, Side b) {
        return a.weight * (better(a.nature, b.nature) ? BETTER : 1);
    }

    /** The wheel, and what the combined natures inherit from it. */
    private static boolean better(Nature a, Nature b) {
        return a == Nature.DUST && b != Nature.DUST || JutsuClash.beats(plain(a), plain(b)) || plain(a) == Nature.LIGHTNING && plain(b) == Nature.WATER;
    }

    /** The one of the five a nature behaves like when it meets another. */
    private static Nature plain(Nature n) {
        if (n == null) {
            return null;
        }
        return switch (n) {
            case SCORCH, EXPLOSION, LAVA -> Nature.FIRE;
            case ICE, BOIL -> Nature.WATER;
            case STORM -> Nature.LIGHTNING;
            case WOOD, MAGNET -> Nature.EARTH;
            default -> n;
        };
    }

    // ------------------------------------------------------------------ cutting a jutsu off

    /** Runs {@code let}; whatever it leaves behind to play out can be cut off later. */
    static void let(LivingEntity caster, Runnable let) {
        Out out = OUT.get(caster);
        if (out == null || out.at != caster.level().getGameTime()) {
            let.run(); // nothing that could be met
            return;
        }
        during(caster, out.at, () -> {
            let.run();
            return true;
        });
    }

    private static boolean during(LivingEntity caster, long began, java.util.function.BooleanSupplier what) {
        LivingEntity was = letting;
        long before = since;
        net.minecraft.world.entity.Entity whose = Ink.caster;
        letting = caster;
        since = began;
        Ink.caster = caster;
        try {
            return what.getAsBoolean();
        } finally {
            letting = was;
            since = before;
            Ink.caster = whose;
        }
    }

    static java.util.function.LongPredicate canBeCut(java.util.function.LongPredicate step) {
        LivingEntity caster = letting;
        long began = since;
        if (caster == null) {
            return step;
        }
        return now -> CUT.getOrDefault(caster, -1L) >= began && CUT.get(caster) - began <= JUST + 4 || during(caster, began, () -> step.test(now));
    }

    private static void stop(LivingEntity caster) {
        CUT.put(caster, caster.level().getGameTime());
        OUT.remove(caster);
        JutsuCaster.spend(caster);
        Ink.cutOff(caster);
        for (JutsuProjectile shot : caster.level().getEntitiesOfClass(JutsuProjectile.class, caster.getBoundingBox().inflate(REACH), s -> s.getOwner() == caster && s.tickCount <= JUST + 2)) {
            shot.discard();
        }
    }

    // ------------------------------------------------------------------ the push

    public static boolean in(LivingEntity body) {
        for (JutsuMeeting m : RUNNING) {
            if (m.a.body == body || m.b.body == body) {
                return true;
            }
        }
        return false;
    }

    /** Two shots that met in the air ({@link JutsuClash}): the same push, and {@code then} says what becomes of them. */
    static boolean begin(JutsuProjectile a, JutsuProjectile b, java.util.function.Consumer<Struggle.Outcome> then) {
        return begin((ServerLevel) a.level(), side(a), side(b), then);
    }

    private static boolean begin(ServerLevel level, Side a, Side b, java.util.function.Consumer<Struggle.Outcome> then) {
        JutsuMeeting m = new JutsuMeeting(level, a, b);
        float sa = strength(a, b), sb = strength(b, a), mean = Math.max(0.1f, (sa + sb) / 2);
        m.struggle = Struggle.start(a.body, b.body, Struggle.Kind.JUTSU, sa / mean, sb / mean, o -> {
            m.outcome = o;
            m.end(o, then);
        });
        if (m.struggle == null) {
            return false;
        }
        RUNNING.add(m);
        if (a.shot != null && b.shot != null) {
            m.line = a.shot.position().add(b.shot.position()).scale(0.5);
        }
        if (a.sphere && b.sphere) { // hand to hand: nobody stands farther than their arms reach
            Vec3 way = flat(b.body.position().subtract(a.body.position())), mid = a.body.position().add(b.body.position()).scale(0.5);
            put(a.body, mid.subtract(way.scale(1.35)));
            put(b.body, mid.add(way.scale(1.35)));
        }
        Arts.sound(level, m.line, NoirmSounds.BIG_IMPACT.get(), 2f, 0.8f);
        Arts.show(InkKind.FLASH, a.look, m.line).size(1.2 + a.thick()).life(7).send(level);
        m.step();
        return true;
    }

    private static void put(LivingEntity body, Vec3 at) {
        if (body.distanceToSqr(at) > 0.04 && body.level().noCollision(body, body.getBoundingBox().move(at.subtract(body.position())))) {
            body.teleportTo(at.x, at.y, at.z);
        }
    }

    private static Vec3 flat(Vec3 v) {
        Vec3 f = v.multiply(1, 0, 1);
        return f.lengthSqr() < 1e-5 ? new Vec3(1, 0, 0) : f.normalize();
    }

    private boolean pair(Nature one, Nature two) {
        Nature x = plain(a.nature), y = plain(b.nature);
        return x == one && y == two || x == two && y == one;
    }

    private Side of(Nature nature) {
        return plain(a.nature) == nature ? a : b;
    }

    private void step() {
        age++;
        float meter = struggle.meter(), k = Math.min(1, age / 14f);
        Vec3 from = a.from(), to = b.from();
        Vec3 way = to.subtract(from);
        double share = Mth.clamp(0.5 + 0.4 * meter + 0.012 * Mth.sin(age * 1.3f), 0.08, 0.92);
        Vec3 want = from.add(way.scale(share)).add(0, (a.beast ? 0.8 : 0) + (b.beast ? 0.8 : 0), 0);
        line = line.lerp(want, 0.45);
        if (a.sphere && b.sphere) {
            spheres(k);
            return;
        }
        float fed = pair(Nature.WIND, Nature.FIRE) ? 1 + 0.9f * Math.min(1, age / 30f) : 1;
        draw(a, line.subtract(way.normalize().scale(0.3)), plain(a.nature) == Nature.FIRE ? fed : 1);
        draw(b, line.add(way.normalize().scale(0.3)), plain(b.nature) == Nature.FIRE ? fed : 1);
        float big = (a.thick() + b.thick()) * 0.55f * (0.8f + 0.4f * k);
        if (age % 2 == 1) {
            Arts.show(InkKind.CLASH, a.look, line).to(line.add(way.normalize())).size(big).power(b.look.ordinal()).life(5).key(a.body, 29).send(level);
        }
        natures(way.normalize(), big);
        if (age % 6 == 0) {
            Vfx.quake(level, line, 0.16f + big * 0.06f, 18);
            Vec3 ground = Arts.ground(level, line);
            if (ground.distanceTo(line) < 4 + big) {
                Arts.show(InkKind.SKIRT, InkLook.EARTH, ground).size(big * 1.3).wide(0.8).life(16).send(level);
                if (age % 18 == 0) {
                    Destruction.crater(level, ground, 0.8f + big * 0.35f, big * 0.8f);
                }
            }
        }
        if (age % 9 == 1) {
            Arts.sound(level, line, NoirmSounds.forNature(age % 18 == 1 ? a.nature : b.nature, NoirmSounds.Kind.IMPACT), 1.1f, 0.7f + 0.3f * Math.abs(meter));
        }
    }

    /** One side's jutsu, from whoever it comes to the line. */
    private void draw(Side s, Vec3 end, float more) {
        float thick = s.thick() * more;
        if (s.shot != null) {
            s.shot.setPos(end.x, end.y, end.z);
        }
        if (age % 2 == 0 && age > 1) {
            return;
        }
        if (s.beast) {
            Vec3 from = Arts.ground(level, s.body.position().subtract(flat(end.subtract(s.body.position())).scale(1.5)));
            Vec3 back = s.body.position().subtract(end).normalize().scale(thick * 1.25); // its face stays on its own side
            Arts.show(InkKind.NECK, s.look, from).to(end.add(back)).size(thick * 0.95).wide(2.1).power(s.shark ? 1 : 0).life(5).key(s.body, 28).send(level);
        } else {
            InkKind kind = s.nature == Nature.DUST || s.nature == Nature.STORM ? InkKind.BEAM : InkKind.JET;
            Arts.show(kind, s.look, s.from()).to(end).size(s.shot != null ? thick * 0.6 : kind == InkKind.BEAM ? thick * 0.45 : thick).life(5).key(s.body, 28).send(level);
        }
    }

    /** What the two natures do to each other while they push. */
    private void natures(Vec3 way, float big) {
        var random = level.random;
        Vec3 up = new Vec3(0, 1, 0), side = way.cross(up);
        if (pair(Nature.FIRE, Nature.WATER)) {
            if (age % 3 == 0) {
                Vec3 at = line.add(side.scale((random.nextDouble() - 0.5) * (2 + age * 0.16))).add(0, random.nextDouble() * 1.5, 0);
                Arts.show(InkKind.PUFF, InkLook.STEAM, at).size(big * (0.8 + random.nextDouble() * 0.7)).life(34).send(level);
            }
            if (age % 10 == 1) {
                Arts.sound(level, line, NoirmSounds.BOIL_STEAM.get(), 1.4f, 0.9f);
            }
        } else if (pair(Nature.WIND, Nature.FIRE)) {
            if (age % 4 == 0) { // the flames climb over whoever sent the wind
                Side wind = of(Nature.WIND);
                Arts.show(InkKind.WHIRL, InkLook.FIRE, Arts.ground(level, line)).size(2 + age * 0.08).wide(1.2 + age * 0.03).life(6).key(wind.body, 27).send(level);
                Arts.show(InkKind.LINES_IN, InkLook.WIND, line).size(big * 2.2).life(8).send(level);
            }
        } else if (pair(Nature.LIGHTNING, Nature.WATER)) {
            Side water = of(Nature.WATER);
            if (age % 3 == 0) {
                Arts.show(InkKind.BOLT, of(Nature.LIGHTNING).look, line).to(water.from()).size(0.09).wide(0.9).life(5).send(level);
                Arts.show(InkKind.ARCS, of(Nature.LIGHTNING).look, Vec3.ZERO).on(water.body).size(0.9).life(6).send(level);
            }
            if (age % 15 == 8) {
                JutsuEffects.hit(of(Nature.LIGHTNING).body, water.body, 1.5f, 0, 4, 0, way);
            }
        } else if (pair(Nature.EARTH, Nature.WATER)) {
            if (age % 5 == 1) {
                Vec3 ground = Arts.ground(level, line);
                Arts.show(InkKind.SPLASH, InkLook.WATER, line).size(big * 1.2).life(12).send(level);
                Arts.show(InkKind.STONES, InkLook.EARTH, ground).size(big).life(18).send(level);
            }
        } else if (pair(Nature.LIGHTNING, Nature.EARTH)) {
            if (age % 4 == 1) {
                Arts.show(InkKind.STONES, InkLook.EARTH, line.subtract(0, 0.5, 0)).size(big * 1.3).life(18).send(level);
                Arts.show(InkKind.SLIVERS, InkLook.EARTH, line).size(big).life(12).send(level);
            }
        } else if (pair(Nature.WIND, Nature.LIGHTNING)) {
            if (age % 3 == 1) {
                Vec3 off = side.scale(random.nextDouble() - 0.5).add(0, random.nextDouble() - 0.5, 0).normalize().scale(big * 1.5);
                Arts.show(InkKind.CUT, InkLook.WIND, line.subtract(off)).to(line.add(off)).size(0.3).life(7).send(level);
            }
        }
    }

    /** Hand against hand: first the two spheres, then one ball of black and white that grows while everything goes quiet. */
    private void spheres(float k) {
        Vec3 mid = Arts.hands(a.body).add(Arts.hands(b.body)).scale(0.5).add(0, 0.1 + age * 0.012, 0);
        line = mid;
        if (age % 2 == 1) {
            Arts.show(InkKind.ECLIPSE, InkLook.WHITE, mid).size(0.35 + 0.034 * age).life(5).key(a.body, 29).send(level);
        }
        if (age % 12 == 6) {
            Vfx.quake(level, mid, 0.1f + age * 0.004f, 24);
            Arts.show(InkKind.SHOCK, InkLook.WHITE, Arts.ground(level, mid)).size(3 + age * 0.12).life(14).send(level);
        }
        if (age % 16 == 4) {
            Destruction.crater(level, Arts.ground(level, mid), 1f + age * 0.03f, 1.5f);
        }
    }

    // ------------------------------------------------------------------ the end of it

    private void end(Struggle.Outcome o, java.util.function.Consumer<Struggle.Outcome> then) {
        RUNNING.remove(this);
        Ink.cutOff(a.body);
        Ink.cutOff(b.body);
        boolean steam = pair(Nature.FIRE, Nature.WATER);
        if (steam) {
            com.noirm.weapon.SmokeCloud.steam(level, line.subtract(0, 1, 0), a.body);
        }
        if (a.sphere && b.sphere) {
            burstSpheres(o);
            return;
        }
        if (then != null) {
            then.accept(o);
            return;
        }
        if (o == Struggle.Outcome.TIE) {
            Arts.show(InkKind.BLAST, a.look, line).size(a.radius + 1).life(18).send(level);
            Arts.show(InkKind.BLAST, b.look, line).size(b.radius + 0.6).life(18).send(level);
            both(0.35f, a.radius + b.radius);
            JutsuImpacts.land(level, a.nature, line, b.body.position().subtract(a.body.position()), a.radius * 0.7f, a.damage * 0.5f);
            return;
        }
        Side won = o == Struggle.Outcome.A_WINS ? a : b, lost = won == a ? b : a;
        Vec3 way = lost.body.position().subtract(won.body.position()).normalize();
        breaks(level, lost, line, way);
        // and what is left of the other one goes through to who it was for
        float more = pair(Nature.WIND, Nature.FIRE) && plain(won.nature) == Nature.FIRE ? 1.5f : 1f;
        boolean carries = pair(Nature.WIND, Nature.FIRE) && plain(won.nature) == Nature.WIND; // the gale brings the fire back to who breathed it
        Vec3 at = Arts.chest(lost.body);
        if (!won.beast && won.nature != Nature.EARTH) {
            Arts.show(InkKind.JET, won.look, won.from()).to(at).size(won.thick() * 1.25 * more).life(8).send(level);
        }
        float radius = won.radius * (float) Math.sqrt(more), damage = won.damage * 0.85f * more;
        com.noirm.traits.HitNature.push(won.nature);
        try {
            for (LivingEntity victim : Arts.near(won.body, at, radius)) {
                JutsuEffects.hit(won.body, victim, damage * (victim == lost.body ? 1 : 0.6f), 1.1f, damage * 0.8f, carries ? 5 : won.fire, way);
            }
        } finally {
            com.noirm.traits.HitNature.pop();
        }
        JutsuImpacts.land(level, won.nature, at, way, radius, damage);
        if (carries) {
            Arts.show(InkKind.FLAMES, InkLook.FIRE, Arts.ground(level, at)).size(radius).life(30).send(level);
        }
    }

    private void burstSpheres(Struggle.Outcome o) {
        Arts.show(InkKind.BLAST, InkLook.WHITE, line).size(4.5).life(20).send(level);
        Arts.show(InkKind.SHOCK, InkLook.WHITE, Arts.ground(level, line)).size(11).life(20).send(level);
        Arts.show(InkKind.RINGS, InkLook.CHAKRA, line).along(new Vec3(0, 1, 0)).size(6).wide(1).life(16).send(level);
        Arts.sound(level, line, NoirmSounds.EXPLOSION_BOOM.get(), 3f, 0.8f);
        Vfx.quake(level, line, 1f, 40);
        Destruction.crater(level, Arts.ground(level, line), 4f, 4f);
        Vec3 way = flat(b.body.position().subtract(a.body.position()));
        thrown(b, a, way, o == Struggle.Outcome.A_WINS ? 0.9f : o == Struggle.Outcome.TIE ? 0.45f : 0.2f);
        thrown(a, b, way.scale(-1), o == Struggle.Outcome.B_WINS ? 0.9f : o == Struggle.Outcome.TIE ? 0.45f : 0.2f);
    }

    private static void thrown(Side who, Side by, Vec3 way, float share) {
        JutsuEffects.hit(by.body, who.body, by.damage * share, 0, by.damage * share, 0, way);
        who.body.setDeltaMovement(way.scale(0.7 + share).add(0, 0.45, 0));
        who.body.hurtMarked = true;
        CombatSystem.stun(who.body, Math.round(10 + 24 * share));
    }

    private void both(float share, float radius) {
        for (Side s : List.of(a, b)) {
            Side by = s == a ? b : a;
            if (s.body.position().distanceTo(line) <= radius + 1) {
                JutsuEffects.hit(by.body, s.body, by.damage * share, 0.9f, by.damage * share, 0, s.body.position().subtract(line));
            }
        }
    }

    /** {@code s}'s jutsu comes apart into pieces of what it was. */
    private static void breaks(ServerLevel level, Side s, Vec3 at, Vec3 way) {
        float r = s.thick();
        Arts.show(InkKind.FLASH, s.look, at).size(r * 1.6).life(7).send(level);
        switch (s.nature == null ? Nature.YANG : plain(s.nature)) {
            case WATER -> Arts.show(s.nature == Nature.ICE ? InkKind.SLIVERS : InkKind.SPLASH, s.look, at).along(way).size(r * 2).life(20).send(level);
            case EARTH -> Arts.show(InkKind.STONES, s.look, at).size(r * 1.8).life(26).send(level);
            case FIRE -> {
                Arts.show(InkKind.SLIVERS, s.look, at).along(way).size(r * 1.8).life(16).send(level);
                Arts.show(InkKind.PUFF, InkLook.SMOKE, at).size(r * 1.5).life(26).send(level);
            }
            case LIGHTNING -> Arts.show(InkKind.FORKS, s.look, Arts.ground(level, at)).size(r * 2.5).wide(8).life(12).send(level);
            default -> Arts.show(InkKind.RINGS, s.look, at).along(way).size(r * 2).wide(0.4).life(14).send(level);
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.SHIELD_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1f, 0.7f);
        if (s.nature == Nature.WATER) {
            s.body.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1, false, false));
        }
    }

    @SubscribeEvent
    public static void meetingTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !RUNNING.isEmpty()) {
            for (JutsuMeeting m : List.copyOf(RUNNING)) {
                if (m.outcome != null || m.a.body.isRemoved() || m.b.body.isRemoved()) {
                    RUNNING.remove(m);
                } else {
                    m.step();
                }
            }
        }
    }

    @SubscribeEvent
    public static void meetingStopped(ServerStoppedEvent event) {
        RUNNING.clear();
    }
}
