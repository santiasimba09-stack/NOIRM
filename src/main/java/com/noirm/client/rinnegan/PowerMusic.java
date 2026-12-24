package com.noirm.client.rinnegan;

import com.noirm.Noirm;
import com.noirm.rinnegan.LittleMoon;
import com.noirm.rinnegan.RinneHusk;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.VfxSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Three things have music of their own (the owner's round 2, 91): a great push that gathers, a moon that is called, and Utsuro standing there. Deep drums and
 * one low voice, nothing else. The drums aren't a recording: every blow is struck here, so that they can come closer together while a push gathers, and stop
 * where everything stops.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class PowerMusic {
    private enum Piece {
        NONE(40, 1f), PUSH(28, 1f), MOON(36, 0.89f), HUSK(42, 0.75f);

        /** Ticks between two great blows, and how deep it is all sung. */
        final int beat;
        final float deep;

        Piece(int beat, float deep) {
            this.beat = beat;
            this.deep = deep;
        }
    }

    /** How long a push gathers at most ({@code RinneArts}); up to where each of them is heard. */
    private static final float GATHERS = 300f;
    private static final double NEAR = 48, PUSH_FAR = 170, FAR = 260;

    private static Piece piece = Piece.NONE;
    /** How far on (0-1), how loud, what is heard of it now. */
    private static float share, loud, heard;
    private static int next, blow;
    private static Voice voice;

    private PowerMusic() {}

    @SubscribeEvent
    public static void powerMusic(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        if (mc.level == null || mc.player == null) {
            piece = Piece.NONE;
            heard = loud = 0f;
            voice = null;
            return;
        }
        if (ClientRinne.silent()) { // whatever was playing doesn't come back after it
            heard = loud = 0f;
            next = 20;
            if (voice != null) {
                voice.end();
                voice = null;
            }
            return;
        }
        listen(mc);
        heard += Mth.clamp(loud - heard, -0.02f, 0.035f);
        if (heard <= 0.01f && loud <= 0f) {
            piece = Piece.NONE;
            if (voice != null) {
                voice.end();
                voice = null;
            }
            next = blow = 0;
            return;
        }
        mc.getMusicManager().stopPlaying(); // not two at once
        sings(mc);
        if (--next <= 0) {
            strikes(mc);
        }
    }

    /** How much of everything goes away while a great art is held: nearly all, unless there are drums to hear. */
    static float under() {
        return piece == Piece.NONE || VfxSettings.powerMusic() <= 0 ? 0.88f : 0.42f;
    }

    /** What is nearest and greatest of the three. */
    private static void listen(Minecraft mc) {
        loud = 0f;
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        LiftView.Gathering push = LiftView.gathering(ear);
        if (push != null) {
            play(Piece.PUSH, Mth.clamp(push.age() / GATHERS, 0f, 1f), near(push.far(), PUSH_FAR) * Mth.clamp(push.age() / 50f, 0f, 1f));
        }
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof LittleMoon moon && (moon.phase() == LittleMoon.Phase.GATHER || moon.phase() == LittleMoon.Phase.FALL || moon.phase() == LittleMoon.Phase.RISE)) {
                play(Piece.MOON, moon.phase() == LittleMoon.Phase.FALL ? 1f : Mth.clamp(moon.age(0f) / Math.max(1f, moon.gathers()), 0f, 0.8f), near(e.position().distanceTo(ear) - moon.radius(), FAR));
            } else if (e instanceof RinneHusk husk && husk.up(0f) > 0.05f && husk.leaving(0f) <= 0f) {
                play(Piece.HUSK, 0.35f + 0.5f * husk.hurtShare(), near(e.position().distanceTo(ear), PUSH_FAR) * 0.9f);
            }
        }
    }

    private static float near(double far, double most) {
        return (float) Mth.clamp(1 - (far - NEAR) / (most - NEAR), 0, 1);
    }

    private static void play(Piece what, float on, float how) {
        if (how > loud) {
            loud = how;
            share = on;
            if (piece != what) {
                piece = what;
                next = Math.min(next, 6);
                blow = 0;
            }
        }
    }

    private static void sings(Minecraft mc) {
        if (voice == null || voice.isStopped()) {
            voice = new Voice();
            mc.getSoundManager().play(voice);
        }
        // the drums are there first; the voice comes under them, and climbs with a push
        voice.wants = volume() * heard * (piece == Piece.PUSH ? 0.25f + 0.75f * Mth.clamp((share - 0.12f) / 0.5f, 0f, 1f) : 0.8f);
        voice.at = piece.deep * (piece == Piece.PUSH ? 1f + 0.19f * share * share : 1f);
    }

    /** One blow, and how long until the next: great ones on the beat, small ones between them, more of them the further it is. */
    private static void strikes(Minecraft mc) {
        float beat = piece == Piece.PUSH ? Mth.lerp(share * share * 0.4f + share * 0.6f, piece.beat, 9f) : piece.beat;
        int in = blow++ % 4;
        boolean great = in == 0 || in == 2 && (piece == Piece.PUSH || share > 0.75f);
        if (great || in == 3 || in == 1 && share > 0.55f) {
            float v = volume() * heard * (great ? 1f : in == 3 ? 0.55f : 0.35f);
            hit(mc, great ? NoirmSounds.RINNE_DRUM.get() : NoirmSounds.RINNE_DRUM_SMALL.get(), v, (0.55f + 0.45f * piece.deep) * (0.98f + 0.04f * mc.level.random.nextFloat()));
        }
        next = Math.max(4, Math.round(beat * (in == 2 ? 0.62f : in == 3 ? 0.38f : 0.5f))); // (long, long, longer, short: it leans on the one)
    }

    private static void hit(Minecraft mc, SoundEvent what, float volume, float pitch) {
        if (volume > 0.01f) {
            mc.getSoundManager().play(new SimpleSoundInstance(what.getLocation(), SoundSource.PLAYERS, volume, pitch, RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
        }
    }

    private static float volume() {
        return 0.78f * VfxSettings.powerMusic() / 100f; // (the blow must be louder than what leads up to it)
    }

    /** The voice: one loop that follows the listener. */
    private static final class Voice extends AbstractTickableSoundInstance {
        float wants, at = 1f;
        private boolean ends;

        Voice() {
            super(NoirmSounds.RINNE_VOICE.get(), SoundSource.PLAYERS, RandomSource.create());
            looping = true;
            delay = 0;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = 0.001f;
        }

        void end() {
            ends = true;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (ends) {
                volume -= 0.12f;
                if (volume <= 0f) {
                    volume = 0f;
                    stop();
                }
                return;
            }
            volume += Mth.clamp(wants - volume, -0.03f, 0.03f);
            pitch += (at - pitch) * 0.1f;
        }
    }
}
