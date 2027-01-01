package com.noirm.client.ink;

import com.noirm.Noirm;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * The drawn jutsu showing right now (docs/WAVE_CHAKRA_LOOKS.md): started by {@link Ink}, from the server or here, each drawn by
 * {@link InkKinds} until its time is up.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class InkWorld {
    private static final int MOST = 320;
    private static List<Fx> SHOWN = new ArrayList<>();
    private static Level of;
    /** Ticks shown so far. The level's own time jumps back whenever the server lags, and a jutsu would start over. */
    static long clock;
    /** The little stage that is being played or drawn right now, instead of the world ({@link InkStage}). */
    static InkStage stage;
    private static List<Fx> worlds;
    private static long worldClock;

    /** From here to {@link #leave} everything is about {@code other}: its drawings, its clock, its bodies. */
    static void enter(InkStage other) {
        worlds = SHOWN;
        worldClock = clock;
        stage = other;
        SHOWN = other.shown;
        clock = other.clock;
    }

    static void leave() {
        stage.clock = clock;
        stage = null;
        SHOWN = worlds;
        clock = worldClock;
    }

    /** The body with this number, in the world or on the stage. */
    static Entity body(int id) {
        return stage != null ? stage.body(id) : Minecraft.getInstance().level.getEntity(id);
    }

    static int showing() {
        return SHOWN.size();
    }

    /** A tick for the drawings on a stage. */
    static void step() {
        long now = ++clock;
        SHOWN.removeIf(fx -> now > fx.until + (fx.kept ? InkKinds.ending(fx) : 0));
        SHOWN.forEach(fx -> fx.moved++);
    }

    /** One playing: what was asked for and where it is now. */
    static final class Fx {
        final Ink ask;
        final long start;
        long until;
        /** Kept going by being asked for again: when it began to end (-1: not yet). */
        final boolean kept;
        Vec3 at, to, atBefore, toBefore;
        int moved;
        InkTones tones;
        float grown;

        Fx(Ink ask, long now) {
            this.ask = ask;
            this.start = now;
            this.until = now + ask.life;
            this.kept = ask.key > 0 && !beast(ask.kind) || ask.key < 0 && Ink.goesOn(ask.kind);
            this.at = this.atBefore = ask.at;
            this.to = this.toBefore = ask.to;
            this.tones = InkKinds.tones(ask);
        }
    }

    private InkWorld() {}

    public static void start(Ink ask) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (stage == null) {
            InkRecorder.heard(ask);
        }
        long now = clock;
        if (ask.life <= 0) { // somebody's jutsu was cut off
            int whose = (ask.key - 1) / 64;
            SHOWN.removeIf(fx -> fx.ask.by == ask.by && !fx.kept && fx.ask.life > 12 && now - fx.start < 30);
            for (Fx fx : SHOWN) {
                if (fx.kept && fx.ask.key > 0 && (fx.ask.key - 1) / 64 == whose && fx.ask.on < 0) {
                    fx.until = Math.min(fx.until, now);
                }
            }
            return;
        }
        if (ask.key < 0 && !Ink.goesOn(ask.kind)) { // a burst: one of its like beside it a moment ago is enough
            for (Fx fx : SHOWN) {
                double by = 0.35 + ask.size * 0.6;
                if (fx.ask.kind == ask.kind && fx.ask.look == ask.look && now - fx.start < 4 && fx.ask.size >= ask.size * 0.6f && fx.ask.on == ask.on && fx.at.distanceToSqr(ask.at) < by * by) {
                    return;
                }
            }
        } else if (ask.key != 0) {
            for (Fx fx : SHOWN) {
                if (fx.ask.key == ask.key && fx.ask.kind == ask.kind && fx.until > now - 1 && (ask.key > 0 || like(fx, ask))) {
                    fx.atBefore = fx.at;
                    fx.toBefore = fx.to;
                    fx.at = ask.at;
                    fx.to = ask.to;
                    if (beast(ask.kind)) { // it turns after its prey, its time runs on
                        fx.moved = 0;
                        return;
                    }
                    fx.until = now + ask.life;
                    fx.ask.size = Mth.lerp(0.4f, fx.ask.size, ask.size);
                    fx.ask.wide = Mth.lerp(0.4f, fx.ask.wide, ask.wide);
                    fx.ask.power = ask.power;
                    fx.moved = 0;
                    return;
                }
            }
        }
        if (SHOWN.size() >= MOST) {
            SHOWN.remove(0);
        }
        SHOWN.add(new Fx(ask, now));
    }

    /** How far {@code kind} is out on this one now (0-1), and in which colours; null: not at all. */
    static Fx on(int entity, InkKind kind) {
        for (Fx fx : SHOWN) {
            if (fx.ask.on == entity && fx.ask.kind == kind) {
                return fx;
            }
        }
        return null;
    }

    private static boolean beast(InkKind kind) {
        return kind == InkKind.DRAGON || kind == InkKind.SHARK;
    }

    private static boolean like(Fx fx, Ink ask) {
        double by = Math.max(1.6, ask.size);
        return fx.ask.look == ask.look && fx.ask.edge == ask.edge && fx.ask.on == ask.on && fx.at.distanceToSqr(ask.at) < by * by && fx.to.distanceToSqr(ask.to) < Math.max(25, by * by * 9);
    }

    /** Ends every one of {@code key}'s that is being kept going. */
    public static void stop(int key) {
        Minecraft mc = Minecraft.getInstance();
        for (Fx fx : SHOWN) {
            if (fx.ask.key == key && mc.level != null) {
                fx.until = Math.min(fx.until, clock);
            }
        }
    }

    @SubscribeEvent
    public static void inkTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        if (mc.level != of) {
            SHOWN.clear();
            InkGlow.forget();
            of = mc.level;
        }
        if (mc.level == null) {
            return;
        }
        quiet(mc);
        InkRecorder.tick(mc);
        InkIcons.tick();
        long now = ++clock;
        SHOWN.removeIf(fx -> now > fx.until + (fx.kept ? InkKinds.ending(fx) : 0));
        for (Fx fx : SHOWN) {
            fx.moved++;
            glow(mc, fx, now);
        }
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof com.noirm.jutsu.JutsuProjectile ball && ball.nature() != null && ball.size() > 0.45f) {
                int bright = InkGlow.light(com.noirm.vfx.ink.InkLook.of(ball.nature()), ball.size());
                if (bright > 0) {
                    InkGlow.WANTED.add(new InkGlow.Want(ball.position(), bright));
                }
            }
        }
        InkGlow.tick(mc.level, mc.gameRenderer.getMainCamera().getPosition(), now);
    }

    /** What shines lights the dark round it. A bolt does all along its way. */
    private static void glow(Minecraft mc, Fx fx, long now) {
        InkKind kind = fx.ask.kind;
        if (kind == InkKind.PUFF || kind == InkKind.SKIRT || kind == InkKind.STONES || !fx.kept && now - fx.start > fx.ask.life * 0.75f) {
            return;
        }
        int bright = InkGlow.light(fx.ask.look, fx.ask.size);
        if (kind == InkKind.AURA) {
            bright = fx.ask.size < 0.35f ? 0 : Math.round(6 + 6 * Math.min(1, fx.ask.size));
        }
        if (bright <= 0 || fx.ask.size < 0.05f) {
            return;
        }
        Vec3 at = fx.at, to = fx.to;
        if (fx.ask.on >= 0) {
            Entity body = mc.level.getEntity(fx.ask.on);
            if (body == null) {
                return;
            }
            at = at.add(body.position()).add(0, 1, 0);
            to = to.add(body.position());
        }
        if (beast(kind)) {
            at = com.noirm.vfx.ink.InkPaths.beast(at, to, Math.min(1, com.noirm.vfx.ink.InkPaths.head(now - fx.start, fx.ask.life)), now - fx.start, fx.ask.seed * 0.37f % 97f, fx.ask.size, kind == InkKind.SHARK);
        }
        InkGlow.WANTED.add(new InkGlow.Want(at, bright));
        if (kind == InkKind.BOLT || kind == InkKind.BEAM || kind == InkKind.JET) {
            InkGlow.WANTED.add(new InkGlow.Want(to, bright));
            InkGlow.WANTED.add(new InkGlow.Want(at.lerp(to, 0.5), bright));
        }
    }

    /** Hands every one to {@link InkKinds} for this frame. */
    static void gather(float partial, Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        long now = clock;
        for (int i = 0; i < SHOWN.size(); i++) {
            Fx fx = SHOWN.get(i);
            float age = now - fx.start + partial;
            float end = fx.kept ? Math.max(0, now + partial - fx.until) : 0;
            Vec3 at = fx.at, to = fx.to;
            if ((fx.kept || beast(fx.ask.kind)) && fx.moved < 3) { // sent again and again: glide between
                float t = Mth.clamp((fx.moved + partial) / 2f, 0, 1);
                at = fx.atBefore.lerp(fx.at, t);
                to = fx.toBefore.lerp(fx.to, t);
            }
            if (fx.ask.on >= 0) {
                Entity body = body(fx.ask.on);
                if (body == null) {
                    continue;
                }
                Vec3 feet = body.getPosition(partial);
                at = at.add(feet);
                to = to.add(feet);
            }
            try {
                InkKinds.draw(fx, at, to, age, end, mc);
            } catch (RuntimeException e) { // one bad drawing must never take the game down
                Noirm.LOGGER.error("Couldn't draw {} of {}", fx.ask.kind, fx.ask.look, e);
                SHOWN.remove(i--);
            }
        }
    }

    /** How white a body is because it is being taken apart (0-1). */
    public static float blank(Entity body, float partial) {
        for (Fx fx : SHOWN) {
            if (fx.ask.kind == InkKind.UNMAKE && fx.ask.on == body.getId()) {
                float k = (clock - fx.start + partial) / fx.ask.life;
                return k < 0.75f ? 1 : Math.max(0, (1 - k) * 4);
            }
        }
        return 0;
    }

    private static float hush;
    private static boolean silent;

    /** How far all colour and sound is gone (0-1): two spheres are being ground together close by. */
    static float hush() {
        return hush;
    }

    private static void quiet(Minecraft mc) {
        float want = 0;
        for (Fx fx : SHOWN) {
            if (fx.ask.kind == InkKind.ECLIPSE && clock <= fx.until) {
                float near = Mth.clamp(1.6f - (float) Math.sqrt(mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(fx.at)) / 30f, 0, 1);
                want = Math.max(want, near * Mth.clamp((clock - fx.start - 10) / 14f, 0, 1));
            }
        }
        hush = want < hush ? Math.max(want, hush - 0.34f) : want;
        boolean now = want > 0.7f;
        if (now != silent) {
            silent = now;
            if (now) {
                mc.getSoundManager().pause();
            } else {
                mc.getSoundManager().resume();
            }
        }
    }

    @SubscribeEvent
    public static void inkSound(net.minecraftforge.client.event.sound.PlaySoundEvent event) {
        if (silent && event.getSound() != null && event.getSound().getSource() != net.minecraft.sounds.SoundSource.MASTER) {
            event.setSound(null);
        }
    }

    static boolean any(InkKind kind) {
        for (Fx fx : SHOWN) {
            if (fx.ask.kind == kind) {
                return true;
            }
        }
        return false;
    }
}
