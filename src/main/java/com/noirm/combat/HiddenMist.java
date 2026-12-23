package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.data.BodyMaps;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.network.MistPackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Hidden Mist Technique (Kirigakure no Jutsu; docs/WAVE_SILENT_KILLING.md), and the Smoke Palm's small cousin of it.
 * Inside, whoever isn't on the caster's side sees nothing past {@link #SEE} blocks and fights by ear: footsteps, swings
 * and a raised guard ripple, standing still doesn't, sneaking barely does. The server keeps the mists and what was heard
 * where; each client draws its own share of it ({@code client.flow.MistClient}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class HiddenMist {
    public static final float RADIUS = 12f, SMOKE_RADIUS = 4f;
    /** How long it lasts and takes to close in (ticks); a smoke burst is there at once. */
    public static final int LIFE = 400, RISE = 40, SMOKE_LIFE = 60;
    /** Ticks between two mists of the same caster, and the share of max chakra one costs. */
    public static final int COOLDOWN = 800;
    public static final float CHAKRA = 0.30f;
    /** Sneak and guard held this long raise it. */
    public static final int HOLD_TICKS = 20;
    /** This close, a body shows through the mist. */
    public static final double SEE = 2.5;
    /** Blocks walked per ripple, and per (very faint) ripple when sneaking. */
    public static final double STEP = 1.2, SNEAK_STEP = 2.4;
    /** How loud each noise is, 0-1; one of at least {@link #HEARD} tells an NPC where you are, a fainter one only within {@link #NEAR_EAR}. */
    public static final float WALK = 0.6f, RUN = 0.9f, SNEAK = 0.2f, SWING = 1f, GUARD = 0.45f, HEARD = 0.4f;
    public static final double NEAR_EAR = 4;
    /** How faintly an enemy sees the ripples (the Sharingan sees them whole). */
    public static final float FAINT = 0.4f;
    /** After this long without a sound nobody knows where you are. */
    public static final int FORGET = 100;
    private static final int SYNC = 20;
    private static final double AUDIENCE = 96;

    public static final class Mist {
        final int id;
        final LivingEntity owner;
        final ServerLevel level;
        final Vec3 centre;
        final float radius;
        final long from;
        final boolean smoke;
        long until;
        /** Skips the rise (tests). */
        boolean thick;

        Mist(LivingEntity owner, ServerLevel level, Vec3 centre, boolean smoke) {
            this.id = ++ids;
            this.owner = owner;
            this.level = level;
            this.centre = centre;
            this.smoke = smoke;
            this.radius = smoke ? SMOKE_RADIUS : RADIUS;
            this.from = level.getGameTime();
            this.until = from + (smoke ? SMOKE_LIFE : LIFE);
        }

        /** Thick enough to hide in. */
        boolean risen() {
            return smoke || thick || level.getGameTime() - from >= RISE;
        }

        boolean holds(LivingEntity e) {
            return e.level() == level && e.position().distanceToSqr(centre) <= radius * radius;
        }
    }

    /** What the mist's ears know of one fighter. */
    private static final class Trace {
        Vec3 last;
        double walked;
        int swing = -1;
        Vec3 heard;
        long heardAt = Long.MIN_VALUE / 2, faintAt = Long.MIN_VALUE / 2;
    }

    private static final List<Mist> MISTS = new ArrayList<>();
    private static final Map<LivingEntity, Trace> TRACES = BodyMaps.weak();
    private static int ids;

    private HiddenMist() {}

    // ---------------------------------------------------------------- raising it

    /** {@code owner} breathes the mist out round itself. {@code free}: no chakra asked (an ultimate, a test, a command). */
    public static boolean raise(LivingEntity owner, boolean free) {
        if (!(owner.level() instanceof ServerLevel level) || own(owner) != null || !free && !pay(owner)) {
            return false;
        }
        MISTS.removeIf(m -> m.owner == owner && !m.smoke);
        Mist mist = new Mist(owner, level, owner.position(), false);
        MISTS.add(mist);
        sync(mist);
        level.playSound(null, owner.blockPosition(), NoirmSounds.WIND_GUST.get(), SoundSource.PLAYERS, 0.9f, 0.6f);
        Vfx.burst(level, Vfx.smoke(0xC8D0DC, 1.6f, 40), owner.position().add(0, 0.6, 0), 24, 1.2, 0.06);
        return true;
    }

    private static boolean pay(LivingEntity owner) {
        if (owner instanceof Player player) {
            return player.getAbilities().instabuild
                    || ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(d.getMaxChakra() * CHAKRA)).orElse(false);
        }
        return !(owner instanceof SparringNinja ninja) || ninja.tryUseChakra(ninja.maxChakra() * CHAKRA);
    }

    /** The Smoke Palm's burst at {@code at}: the same rules, smaller, shorter, and there at once. */
    static void smoke(LivingEntity owner, Vec3 at) {
        if (owner.level() instanceof ServerLevel level) {
            Mist mist = new Mist(owner, level, at, true);
            MISTS.add(mist);
            sync(mist);
            Vfx.burst(level, Vfx.smoke(0x9AA0AC, 1.4f, 34), at.add(0, 1, 0), 20, 1.0, 0.08);
            level.playSound(null, at.x, at.y, at.z, NoirmSounds.WIND_GUST.get(), SoundSource.PLAYERS, 0.8f, 1.3f);
        }
    }

    // ---------------------------------------------------------------- asking it

    /** The mist {@code entity} raised and stands in, or null (a smoke burst isn't one). */
    public static Mist own(LivingEntity entity) {
        for (Mist m : MISTS) {
            if (m.owner == entity && !m.smoke && m.holds(entity)) {
                return m;
            }
        }
        return null;
    }

    /** Whether {@code viewer} has lost {@code target} in a mist: past arm's reach, not on the caster's side, no Byakugan. */
    public static boolean hidden(LivingEntity viewer, LivingEntity target) {
        if (MISTS.isEmpty() || viewer == target || viewer.distanceToSqr(target) <= SEE * SEE) {
            return false;
        }
        for (Mist m : MISTS) {
            if (m.risen() && (m.holds(viewer) || m.holds(target)) && !friend(m, viewer)) {
                return !Byakugan.isActive(viewer);
            }
        }
        return false;
    }

    /** Whether {@code viewer} stands in a mist of {@code by}'s side, blind to it, and hasn't heard them lately. */
    static boolean lostTrack(LivingEntity viewer, LivingEntity by) {
        for (Mist m : MISTS) {
            if (m.risen() && m.holds(viewer) && m.holds(by) && friend(m, by) && !friend(m, viewer) && !Byakugan.isActive(viewer)) {
                Trace trace = TRACES.get(by);
                return trace == null || viewer.level().getGameTime() - trace.heardAt > SYNC;
            }
        }
        return false;
    }

    /** Where {@code listener} last heard {@code target}, or null if that was too long ago. */
    public static Vec3 heard(LivingEntity listener, LivingEntity target) {
        Trace trace = TRACES.get(target);
        return trace == null || trace.heard == null || listener.level().getGameTime() - trace.heardAt > FORGET ? null : trace.heard;
    }

    private static boolean friend(Mist mist, LivingEntity entity) {
        return Crew.sameSide(mist.owner, entity);
    }

    // ---------------------------------------------------------------- ticking

    @SubscribeEvent
    public static void mistTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || MISTS.isEmpty()) {
            return;
        }
        MISTS.removeIf(m -> m.level.getGameTime() >= m.until);
        for (Mist m : List.copyOf(MISTS)) {
            long age = m.level.getGameTime() - m.from;
            if (age > 0 && age % SYNC == 0) {
                sync(m);
            }
            AABB box = new AABB(m.centre, m.centre).inflate(m.radius);
            for (LivingEntity e : m.level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !(e instanceof ArmorStand) && m.holds(e))) {
                if (!m.smoke) {
                    listen(m, e);
                }
                if (e instanceof Mob mob && !(mob instanceof SparringNinja) && mob.getTarget() != null && hidden(mob, mob.getTarget())) {
                    mob.setTarget(null); // a beast that can't see you forgets you
                    mob.getNavigation().stop();
                }
            }
        }
    }

    private static void listen(Mist mist, LivingEntity e) {
        if (e.isSpectator()) {
            return;
        }
        Trace trace = TRACES.computeIfAbsent(e, k -> new Trace());
        Vec3 at = e.position();
        double moved = trace.last == null ? 0 : at.subtract(trace.last).horizontalDistance();
        trace.last = at;
        CombatState state = CombatStates.getIfPresent(e);
        long now = mist.level.getGameTime();
        float loud = 0f;
        if (moved > 3) {
            trace.walked = 0; // a vanish makes no footsteps
        } else if (e.onGround() || e.isInWater()) {
            trace.walked += moved;
            boolean soft = e.isShiftKeyDown();
            if (trace.walked >= (soft ? SNEAK_STEP : STEP)) {
                trace.walked = 0;
                loud = soft ? SNEAK : e.isSprinting() ? RUN : WALK;
            }
        }
        if (state != null) {
            if (state.moveSerial() != trace.swing) {
                loud = trace.swing < 0 || state.move == null ? loud : SWING;
                trace.swing = state.moveSerial();
            }
            if (state.isGuarding() && now % 20 == 0) {
                loud = Math.max(loud, GUARD); // the breath held behind a guard
            }
        }
        if (loud > 0f) {
            noise(mist, e, trace, loud, now);
        }
    }

    private static void noise(Mist mist, LivingEntity e, Trace trace, float loud, long now) {
        if (loud >= HEARD) {
            trace.heard = e.position();
            trace.heardAt = now;
        } else {
            LivingEntity ear = mist.level.getNearestEntity(SparringNinja.class, net.minecraft.world.entity.ai.targeting.TargetingConditions
                    .forNonCombat().ignoreLineOfSight().range(NEAR_EAR).selector(o -> !Crew.sameSide(o, e)), e, e.getX(), e.getY(), e.getZ(),
                    e.getBoundingBox().inflate(NEAR_EAR));
            if (ear != null) {
                trace.heard = e.position();
                trace.heardAt = now;
            }
        }
        for (ServerPlayer viewer : mist.level.players()) {
            if (viewer == e || viewer.position().distanceToSqr(mist.centre) > 32 * 32) {
                continue;
            }
            boolean friend = friend(mist, viewer);
            float shown = friend || Sharingan.activeStage(viewer) > 0 ? loud : loud * FAINT;
            NoirmNetwork.sendToPlayer(viewer, new MistPackets.Ripple(e.position(), shown, !Crew.sameSide(viewer, e)));
        }
    }

    /** A ripple with nobody in it: the tell of an ambush about to come out of the mist at {@code at}. */
    static void tell(ServerLevel level, LivingEntity from, Vec3 at) {
        NoirmNetwork.sendNear(level, at, 24, new MistPackets.Ripple(at, 1f, true));
        level.playSound(null, at.x, at.y, at.z, NoirmSounds.WATER_SPLASH.get(), from.getSoundSource(), 0.5f, 1.6f);
    }

    /** Tells every player about {@code mist}, and how much of it they see through. */
    private static void sync(Mist mist) {
        int age = (int) (mist.level.getGameTime() - mist.from), left = (int) Math.max(0, mist.until - mist.level.getGameTime());
        for (ServerPlayer viewer : mist.level.players()) {
            if (viewer.position().distanceToSqr(mist.centre) <= AUDIENCE * AUDIENCE) {
                MistPackets.View view = friend(mist, viewer) ? MistPackets.View.SIDE
                        : Byakugan.isActive(viewer) ? MistPackets.View.THROUGH : MistPackets.View.BLIND;
                NoirmNetwork.sendToPlayer(viewer, new MistPackets.Mist(mist.id, mist.centre, mist.radius, mist.smoke ? 0 : RISE, age, left, view));
            }
        }
    }

    /** A beast can't pick a target it can't see (a ninja listens instead: {@code NinjaFightGoal}). */
    @SubscribeEvent
    public static void noTarget(LivingChangeTargetEvent event) {
        if (!MISTS.isEmpty() && event.getNewTarget() != null && !(event.getEntity() instanceof SparringNinja)
                && !event.getEntity().level().isClientSide() && hidden(event.getEntity(), event.getNewTarget())) {
            event.setCanceled(true);
        }
    }

    /** Clears {@code owner}'s mists (its style changed, a spar ended, a test is over). */
    public static void clear(LivingEntity owner) {
        for (Mist m : MISTS) {
            if (m.owner == owner) {
                m.until = m.level.getGameTime();
                sync(m);
            }
        }
        MISTS.removeIf(m -> m.owner == owner);
    }

    /** Brings {@code owner}'s mist to its full thickness at once (tests). */
    public static boolean thick(LivingEntity owner) {
        Mist mist = own(owner);
        if (mist != null) {
            mist.thick = true;
        }
        return mist != null;
    }

    @SubscribeEvent
    public static void mistsGone(ServerStoppedEvent event) {
        MISTS.clear();
    }
}
