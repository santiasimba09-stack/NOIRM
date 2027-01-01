package com.noirm.client.speed;

import com.noirm.Noirm;
import com.noirm.client.HairLayer;
import com.noirm.client.NinjaSkins;
import com.noirm.client.wear.WearTextures;
import com.noirm.data.BodyMaps;
import com.noirm.entity.NinjaLook;
import com.noirm.entity.SparringNinja;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Dresses somebody before they are first seen: skin, clothes and hair are made on other threads, and only then are they drawn. A group of two
 * dozen used to stop the game for a good half second when it came into view; now they walk in a few a frame, a blink later.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class Tailor {
    /** Nobody stays unseen longer than this, ready or not (but always this many frames: on a slow moment the time alone runs out). */
    private static final long MOST = 700_000_000L;
    private static final int FRAMES = 20;
    /** How many newcomers may send their pictures to the card in one frame. */
    private static final int A_FRAME = 3;
    /** How many are dressed at once; the rest wait their turn, so what is ready isn't piled up. */
    private static final int AT_ONCE = 8;
    private static final Map<LivingEntity, Fitting> FITTINGS = BodyMaps.weak();
    private static final Fitting DRESSED = new Fitting(CompletableFuture.completedFuture(null), 0);
    private static int frame, let;
    private static final List<Fitting> NOW = new ArrayList<>();

    private static final class Fitting {
        final CompletableFuture<?> work;
        final long since;
        final int from = frame;
        /** Drawn from now on. */
        boolean let;

        Fitting(CompletableFuture<?> work, long since) {
            this.work = work;
            this.since = since;
        }

        boolean late(long now) {
            return now - since > MOST && frame - from > FRAMES;
        }
    }

    private Tailor() {}

    @SubscribeEvent
    public static void tailorFrame(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            frame++;
            let = 0;
        }
    }

    /** Whether somebody of the world may be drawn yet. Pictures of people who aren't in it never wait. */
    static boolean ready(LivingEntity who) {
        Fitting fitting = FITTINGS.get(who);
        if (fitting == DRESSED) {
            return true;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.getEntity(who.getId()) != who) {
            return true;
        }
        if (com.noirm.client.Likeness.of(who) != null) {
            FITTINGS.put(who, DRESSED); // all of it is on its owner already
            return true;
        }
        if (who.tickCount < 2 || who.tickCount < 20 && who instanceof SparringNinja ninja && NinjaLook.drawn(ninja).isEmpty()) {
            return false; // a ninja picks clan, face and clothes on their first tick in the world
        }
        long now = System.nanoTime();
        if (fitting == null) {
            NOW.removeIf(f -> f.let || f.late(now));
            if (NOW.size() >= AT_ONCE) {
                return false;
            }
            List<CompletableFuture<?>> work = new ArrayList<>();
            NinjaSkins.prepare(who, work);
            WearTextures.prepare(who, work);
            HairLayer.prepare(who, work);
            if (!work.isEmpty()) {
                fitting = new Fitting(CompletableFuture.allOf(work.toArray(CompletableFuture[]::new)), now);
                FITTINGS.put(who, fitting);
                NOW.add(fitting);
            }
        }
        if (fitting != null) {
            if (let >= A_FRAME || !fitting.work.isDone() && !fitting.late(now)) {
                return false;
            }
            let++;
            fitting.let = true;
        }
        FITTINGS.put(who, DRESSED);
        return true;
    }
}
