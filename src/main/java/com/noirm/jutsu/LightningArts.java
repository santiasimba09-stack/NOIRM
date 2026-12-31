package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.world.Destruction;
import com.noirm.world.ground.Craters;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

import static com.noirm.jutsu.Arts.*;

/** Lightning Release, jutsu by jutsu (docs/WAVE_CHAKRA_LOOKS.md). */
final class LightningArts {
    /** What Kirin keeps of its size and strength without a storm (or a sky heated by great fire) to call it from. */
    static final float NO_STORM = 0.6f;

    private LightningArts() {}

    /** Electromagnetic Murder: a current let into the ground. It runs out in a fan of {@code spread} degrees, up through whoever stands on it. */
    static void murder(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 way = ctx.flatLook(), from = ground(level, caster.position().add(way.scale(0.8)));
        double range = p.range() * Math.min(1.5, grow(ctx));
        Set<LivingEntity> shocked = new HashSet<>();
        sound(level, from, NoirmSounds.LIGHTNING_SNAP.get(), 1.2f, 1.1f);
        show(InkKind.FORKS, InkLook.LIGHTNING, from).size(2).wide(5).life(9).send(level);
        goesOn(caster, t -> {
            double k = range * Math.min(1, t / 6.0);
            if (t % 3 == 1 && t < 13) {
                for (int i = 0; i < 5; i++) {
                    double g = Math.toRadians(p.spread() * ((i + level.random.nextFloat() * 0.5) / 4.5 - 0.5));
                    Vec3 end = ground(level, from.add(way.yRot((float) g).scale(k * (0.75 + 0.25 * level.random.nextFloat()))));
                    show(InkKind.BOLT, InkLook.LIGHTNING, from.add(0, 0.12, 0)).to(end.add(0, 0.12, 0)).size(0.13).wide(0.28).power(0.7).life(9).send(level);
                }
            }
            for (LivingEntity victim : cone(caster, from.add(0, 0.8, 0), way, k, p.spread() * 0.5)) {
                if (Math.abs(victim.getY() - from.y) < 1.6 && shocked.add(victim)) {
                    hit(ctx, victim, 1, way);
                    show(InkKind.BOLT, InkLook.LIGHTNING, victim.position()).to(victim.position().add(0, victim.getBbHeight() * 1.4, 0)).size(0.1).wide(0.5).power(1).life(9).send(level);
                    show(InkKind.ARCS, InkLook.LIGHTNING, Vec3.ZERO).on(victim).size(victim.getBbWidth()).wide(4).power(victim.getBbHeight()).life(Math.max(10, p.stun())).send(level);
                    sound(level, victim.position(), NoirmSounds.LIGHTNING_SNAP.get(), 0.7f, 1.5f);
                }
            }
            return t >= 13;
        });
    }

    /** Four Pillar Bind: four pillars of rock shoot up round the prey and hold it in a cage of lightning. */
    static void pillars(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        ServerLevel level = ctx.level();
        if (prey == null) {
            JutsuBehaviors.message(caster, Component.translatable("message.noirm.jutsu.no_target"));
            return;
        }
        Vec3 at = ground(level, prey.position());
        double r = p.radius() + prey.getBbWidth() * 0.5;
        float tall = Math.max(4.6f, prey.getBbHeight() * 1.8f);
        int hold = Math.round(p.stun() * Math.min(1.5f, ctx.power()));
        Vec3[] foot = new Vec3[4];
        double turn = Math.toRadians(caster.getYRot()) + Math.PI / 4;
        for (int i = 0; i < 4; i++) {
            Vec3 out = new Vec3(Math.cos(turn + i * Math.PI / 2), 0, Math.sin(turn + i * Math.PI / 2));
            foot[i] = ground(level, at.add(out.scale(r)));
            show(InkKind.PRISM, InkLook.EARTH, foot[i]).along(out.scale(-1)).size(tall).wide(0.75).life(hold + 14).send(level);
        }
        sound(level, at, NoirmSounds.EARTH_CRACK.get(), 1.8f, 0.7f);
        Vfx.quake(level, at, 0.5f, 16);
        CombatSystem.stun(prey, 8);
        goesOn(caster, t -> {
            if (t < 7) {
                return false;
            }
            if (!prey.isAlive() || t > hold + 7) {
                return true;
            }
            Vec3 body = chest(prey);
            if (t % 4 == 3) {
                for (int i = 0; i < 4; i++) {
                    Vec3 a = foot[i].add(0, tall * (0.35 + 0.6 * level.random.nextFloat()), 0), b = foot[(i + 1) % 4].add(0, tall * (0.35 + 0.6 * level.random.nextFloat()), 0);
                    show(InkKind.BOLT, InkLook.LIGHTNING, a).to(i % 2 == t / 5 % 2 ? body : b).size(0.13).wide(0.6).power(1).life(8).send(level);
                }
                sound(level, body, NoirmSounds.LIGHTNING_SNAP.get(), 0.7f, 1.2f + level.random.nextFloat() * 0.4f);
            }
            if (t == 7) {
                show(InkKind.FLASH, InkLook.LIGHTNING, body).size(2).life(6).send(level);
                show(InkKind.FORKS, InkLook.LIGHTNING, at).size(r * 1.5).wide(8).life(12).send(level);
            }
            CombatSystem.stun(prey, 6);
            prey.setDeltaMovement(Mth.clamp((at.x - prey.getX()) * 0.2, -0.2, 0.2), Math.min(0, prey.getDeltaMovement().y), Mth.clamp((at.z - prey.getZ()) * 0.2, -0.2, 0.2));
            prey.hurtMarked = true;
            if (t % 12 == 7) {
                JutsuEffects.hit(caster, prey, p.damage() * ctx.power(), 0, p.posture() * ctx.power() * 0.4f, 0, Vec3.ZERO);
            }
            return false;
        });
    }

    /**
     * Lightning Beast: a hound of lightning on a leash of it, let go from the hand. It runs where you look and tears into the first one it meets.
     * {@code look} panther: the Black Panther, bigger, black, faster, without a leash; it hunts by itself.
     */
    static void beast(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        boolean panther = "panther".equals(p.look());
        InkLook look = panther ? InkLook.BLACK_LIGHTNING : InkLook.LIGHTNING;
        float tall = (panther ? 2.5f : 1.55f) * grow(ctx) * (0.7f + 0.3f * ctx.charge()), blast = p.radius() * grow(ctx);
        LivingEntity[] prey = {JutsuBehaviors.lookTarget(caster, p.range(), 25)};
        Vec3[] at = {ground(level, caster.position().add(ctx.flatLook().scale(1 + tall * 0.6))), ctx.flatLook()};
        Set<LivingEntity> trampled = new HashSet<>();
        sound(level, at[0], NoirmSounds.LIGHTNING_SNAP.get(), 1.6f, panther ? 0.6f : 1f);
        sound(level, at[0], SoundEvents.WOLF_GROWL, 1.6f, panther ? 0.5f : 0.9f);
        show(InkKind.FLASH, look, at[0].add(0, tall * 0.6, 0)).size(tall).life(6).send(level);
        show(InkKind.FORKS, look, at[0]).size(tall * 1.8).wide(7).life(10).send(level);
        play(caster, t -> {
            Vec3 want = !panther ? caster.getViewVector(1f).multiply(1, 0, 1).normalize() : at[1];
            if (prey[0] != null && prey[0].isAlive()) {
                Vec3 to = prey[0].position().subtract(at[0]).multiply(1, 0, 1);
                want = to.length() < 1e-3 ? want : panther ? to.normalize() : want.lerp(to.normalize(), 0.5);
            } else if (panther && t % 5 == 0) {
                prey[0] = near(caster, at[0], 16).stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(at[0]))).orElse(null);
            }
            if (want.lengthSqr() > 1e-4) {
                at[1] = at[1].lerp(want, panther ? 0.3 : 0.24).normalize();
            }
            double speed = p.speed() * Math.min(1, 0.4 + t * 0.1);
            Vec3 next = at[0].add(at[1].scale(speed)), over = ground(level, next.add(0, 1.6, 0));
            boolean wall = solid(level, next.add(0, 1.7, 0)) || over.y - at[0].y > 1.7;
            if (!wall) {
                at[0] = over.y < at[0].y - 1 ? new Vec3(over.x, at[0].y - 1, over.z) : over;
            }
            show(InkKind.HOUND, look, at[0]).along(at[1]).size(tall).power(panther ? 1 : 0).life(4).key(caster, 16).send(level);
            if (!panther && t % 2 == 0) {
                show(InkKind.BOLT, look, hands(caster)).to(at[0].add(0, tall * 0.8, 0)).size(0.05).wide(0.4).power(0.5).life(4).send(level);
            }
            if (t % 4 == 0) {
                show(InkKind.FORKS, look, at[0]).size(tall * 0.9).wide(3).life(7).send(level);
                sound(level, at[0], NoirmSounds.LIGHTNING_SNAP.get(), 0.5f, 1.4f);
            }
            Vec3 jaws = at[0].add(at[1].scale(tall * 0.8)).add(0, tall * 0.7, 0);
            LivingEntity bitten = null;
            for (LivingEntity victim : near(caster, jaws, tall * 0.75)) {
                if (victim == prey[0] || prey[0] == null || !prey[0].isAlive()) {
                    bitten = victim;
                } else if (trampled.add(victim)) {
                    hit(ctx, victim, 0.35f, at[1]);
                }
            }
            if (bitten == null && !wall && t * p.speed() < p.range() * 1.6) {
                return false;
            }
            Vec3 c = bitten == null ? jaws : chest(bitten);
            show(InkKind.BLAST, look, c).size(blast).life(24).send(level);
            show(InkKind.FORKS, look, ground(level, c)).size(blast * 1.8).wide(9).life(14).send(level);
            for (LivingEntity victim : near(caster, c, blast)) {
                hit(ctx, victim, victim == bitten ? 1 : 0.6f, chest(victim).subtract(c).add(at[1]));
                show(InkKind.ARCS, look, Vec3.ZERO).on(victim).size(victim.getBbWidth()).wide(5).power(victim.getBbHeight()).life(Math.max(12, p.stun())).send(level);
            }
            Craters.dig(level, ground(level, c), blast * 0.6f, ctx.power(), Craters.Kind.SHOCK);
            sound(level, c, NoirmSounds.LIGHTNING_SNAP.get(), 2.6f, panther ? 0.55f : 0.8f);
            sound(level, c, NoirmSounds.EXPLOSION_BOOM.get(), 1.8f, panther ? 0.6f : 0.9f);
            Vfx.quake(level, c, panther ? 1.1f : 0.7f, 24);
            return true;
        });
    }

    /** False Darkness: three spears of lightning out of the mouth, thick as arms, through everybody in the way. */
    static void darkness(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 way = ctx.look(), from = mouth(caster), side = way.cross(new Vec3(0, 1, 0)).normalize();
        double range = free(caster, from, way, p.range());
        Vec3 end = from.add(way.scale(range));
        float grow = grow(ctx);
        Set<LivingEntity> pierced = new HashSet<>();
        sound(level, from, NoirmSounds.LIGHTNING_SNAP.get(), 2f, 0.7f);
        show(InkKind.FLASH, InkLook.LIGHTNING, from).size(1.4 * grow).life(6).send(level);
        play(caster, t -> {
            if (t % 5 == 1 && t < 12) {
                for (int i = -1; i <= 1; i++) {
                    Vec3 tip = end.add(side.scale(i * range * 0.09)).add(0, i == 0 ? 0.3 : -0.15, 0);
                    show(InkKind.BOLT, InkLook.LIGHTNING, from).to(tip).size((i == 0 ? 0.42 : 0.26) * grow).wide(1.1).power(1).life(11).send(level);
                }
                show(InkKind.FORKS, InkLook.LIGHTNING, ground(level, end)).size(3 * grow).wide(7).life(11).send(level);
                show(InkKind.BLAST, InkLook.LIGHTNING, end).size(1.3 * grow).life(14).send(level);
                sound(level, end, NoirmSounds.LIGHTNING_SNAP.get(), 1.4f, 0.9f + t * 0.03f);
            }
            for (LivingEntity victim : cone(caster, from, way, range + 0.6, 12)) {
                if (pierced.add(victim)) {
                    hit(ctx, victim, 1, way);
                    show(InkKind.ARCS, InkLook.LIGHTNING, Vec3.ZERO).on(victim).size(victim.getBbWidth()).wide(5).power(victim.getBbHeight()).life(Math.max(12, p.stun())).send(level);
                }
            }
            return t >= 14;
        });
        Craters.dig(level, end, 0.9f * grow, ctx.power(), Craters.Kind.SHOCK);
    }

    // ------------------------------------------------------------------ Kirin

    private record Heat(ServerLevel level, Vec3 at, long until) {}

    private static final java.util.List<Heat> HEATED = new java.util.ArrayList<>();

    /** Great fire sends the hot air up: clouds pile up over it for a minute and a half, enough for Kirin. */
    static void heat(ServerLevel level, Vec3 at) {
        HEATED.removeIf(h -> h.level.getServer() != level.getServer() || h.level == level && h.until < level.getGameTime());
        HEATED.add(new Heat(level, at, level.getGameTime() + 1800));
    }

    static boolean stormy(ServerLevel level, Vec3 at) {
        return level.isThundering() || level.isRaining() || HEATED.stream().anyMatch(h -> h.level == level && level.getGameTime() < h.until && h.at.distanceToSqr(at) < 80 * 80);
    }

    /** Kirin: nobody makes it, it is called. Clouds close over the prey, the beast in them turns once and comes down faster than anything can move. */
    static void kirin(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 25);
        ServerLevel level = ctx.level();
        boolean storm = stormy(level, caster.position());
        float whole = storm ? 1 : NO_STORM, radius = p.radius() * grow(ctx) * (storm ? 1.25f : 0.7f);
        Vec3[] at = {ground(level, prey != null ? prey.position() : ElementalBehaviors.aim(caster, p.range()))};
        int wait = Math.max(12, p.duration()), falls = 12;
        double high = 34;
        int seed = level.random.nextInt(30000);
        sound(level, at[0], SoundEvents.LIGHTNING_BOLT_THUNDER, 3f, 0.55f);
        if (!storm && caster instanceof net.minecraft.world.entity.player.Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.kirin.no_storm"), true);
        }
        play(caster, t -> {
            if (prey != null && prey.isAlive() && t < wait + falls - 3) {
                at[0] = ground(level, prey.position());
            }
            Vec3 foot = at[0], sky = foot.add(0, high, 0);
            if (t == 1 || t == 9) {
                for (int i = 0; i < 5; i++) { // the clouds close
                    double g = i * 1.2566 + t, r = (t == 1 ? 8 : 15) * whole;
                    show(InkKind.PUFF, InkLook.SMOKE, sky.add(Math.cos(g) * r, 2 + i % 2, Math.sin(g) * r)).size(9 * whole).life(wait + 60).send(level);
                }
            }
            if (t < wait && t % 4 == 2) {
                double g = level.random.nextDouble() * 6.28, r = 12 * whole;
                Vec3 a = sky.add(Math.cos(g) * r, -1, Math.sin(g) * r), b = sky.add(Math.cos(g + 2.4) * r, -2, Math.sin(g + 2.4) * r);
                show(InkKind.BOLT, InkLook.LIGHTNING, a).to(b).size(0.35 * whole).wide(2.4).power(1).life(8).send(level);
                sound(level, foot, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.4f, 0.8f + level.random.nextFloat() * 0.4f);
            }
            if (t >= wait - 10 && t < wait && t % 3 == 0) {
                show(InkKind.FORKS, InkLook.LIGHTNING, foot).size(radius * 0.6).wide(5).life(6).send(level);
                show(InkKind.LINES_UP, InkLook.LIGHTNING, foot).size(5).wide(radius * 0.7).life(8).send(level);
            }
            if (t == wait) { // the beast itself
                double g = Math.toRadians(caster.getYRot());
                Vec3 from = sky.add(Math.sin(g) * 16 * whole, 0, -Math.cos(g) * 16 * whole);
                show(InkKind.DRAGON, InkLook.LIGHTNING, from).to(foot.add(0, 0.5, 0)).size(4.4 * whole).power(1).life(Math.round(falls / com.noirm.vfx.ink.InkPaths.FLIES) + 5).seed(seed).send(level);
                sound(level, foot, NoirmSounds.LIGHTNING_SNAP.get(), 4f, 0.5f);
            }
            if (t < wait + falls) {
                return false;
            }
            for (int i = 0; i < 4; i++) {
                Vec3 off = i == 0 ? Vec3.ZERO : new Vec3(level.random.nextGaussian(), 0, level.random.nextGaussian()).scale(radius * 0.5);
                show(InkKind.BOLT, InkLook.LIGHTNING, sky.add(off.scale(2))).to(foot.add(off)).size((i == 0 ? 1.15 : 0.45) * whole).wide(i == 0 ? 2.4 : 3).power(1).life(i == 0 ? 20 : 14).send(level);
            }
            show(InkKind.BLAST, InkLook.LIGHTNING, foot.add(0, 0.6, 0)).size(radius * 1.15).life(36).send(level);
            show(InkKind.SHOCK, InkLook.WIND, foot).size(radius * 2.4).life(18).send(level);
            show(InkKind.FORKS, InkLook.LIGHTNING, foot).size(radius * 2.2).wide(13).life(20).send(level);
            show(InkKind.SKIRT, InkLook.SMOKE, foot).size(radius * 1.6).wide(1).life(50).send(level);
            sound(level, foot, NoirmSounds.LIGHTNING_SNAP.get(), 4f, 0.6f);
            sound(level, foot, NoirmSounds.BIG_IMPACT.get(), 4f, 0.6f);
            Vfx.quake(level, foot, 1.6f * whole, radius * 9);
            float power = ctx.power() * whole;
            for (LivingEntity victim : near(caster, foot.add(0, 1, 0), radius + 1)) {
                float fall = 1 - (float) Math.min(1, victim.position().distanceTo(foot) / (radius + 1));
                float wet = WaterArts.flooded(level, victim.position(), 0.5) != null ? WaterArts.CONDUCTS : 1;
                JutsuEffects.hit(caster, victim, p.damage() * power * wet * (0.4f + 0.6f * fall), p.knockback(), p.posture() * power, 0, victim.position().subtract(foot).add(0, 0.3, 0));
                CombatSystem.stun(victim, p.stun());
            }
            Craters.dig(level, foot, radius * 0.75f, power * 1.8f, Craters.Kind.SHOCK);
            Destruction.scorch(level, foot, radius);
            return true;
        });
    }
}
