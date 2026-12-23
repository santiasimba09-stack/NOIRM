package com.noirm.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TrainingDummy;
import com.noirm.impact.Impact;
import com.noirm.network.DuelPackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.training.TrainingSystem;
import com.noirm.vfx.Vfx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Paired scenes (N10, N19): the finisher a posture break opens, and a style's ultimate at full heat. A scene is a short
 * list of beats in {@code data/noirm/combat/scenes/<id>.json}, each playing an animation on one side or the other; both
 * fighters are held to it, nobody else can touch either of them, and the damage lands with the last blow.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Scenes {
    /** Bigger (or wider) things are fought, not posed with (G5). */
    public static final float MAX_HEIGHT = 2.5f, MAX_WIDTH = 1.0f;
    public static final int FINISHER_WINDOW = CombatSystem.POSTURE_BREAK_STUN;
    public static final double FINISHER_REACH = 4.0, ULTIMATE_REACH = 5.5;
    /** Under this share of health a finisher kills; an NPC's never does, and hurts this much of the victim's health. */
    public static final float KILL_BELOW = 0.30f, NPC_DAMAGE = 0.15f;
    public static final int PROMPTS = 5, POSTURE_BREAK_HITSTOP = 8, AFTER_STUN = 20;
    /** How long a knocked-out one stays down (mercy, a takedown). */
    public static final int OUT_COLD = 160;
    /** Heat an ultimate costs when its target slips it. */
    public static final float WHIFF_HEAT = 2f;

    /** The camera's side shot: which side (1 right, -1 left), how far and high, and how many degrees it drifts. */
    public record Shot(float side, float distance, float height, float orbit) {
        static final Shot DEFAULT = new Shot(1f, 3.6f, 1.5f, 30f);
        static final Codec<Shot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("side", DEFAULT.side).forGetter(Shot::side),
                Codec.FLOAT.optionalFieldOf("distance", DEFAULT.distance).forGetter(Shot::distance),
                Codec.FLOAT.optionalFieldOf("height", DEFAULT.height).forGetter(Shot::height),
                Codec.FLOAT.optionalFieldOf("orbit", DEFAULT.orbit).forGetter(Shot::orbit)
        ).apply(i, Shot::new));
    }

    /**
     * One moment of a scene.
     *
     * @param at        ticks into the scene
     * @param animation what the attacker plays, over {@code ticks}
     * @param victim    what the victim plays, over {@code victimTicks}
     * @param place     where the attacker moves to: {@code front}, {@code behind} or "" (stays)
     * @param hit       a blow lands: "" (none), {@code light} or {@code heavy}
     * @param fx        its look: {@code water}, {@code claw}, {@code leaf}, {@code quake}, {@code mist} or ""
     * @param say       a line spoken as it plays (a lang key), a subtitle for the two in it
     * @param mark      a light that stays on the victim's body at this share of its height (negative: on the back); 0 for none
     * @param push      throws the victim back this many blocks (and lets go of them), {@code lift} up
     */
    public record Beat(int at, Optional<ResourceLocation> animation, int ticks, Optional<ResourceLocation> victim, int victimTicks,
                       String place, String hit, String fx, float push, float lift, String say, float mark) {
        static final Codec<Beat> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 200).fieldOf("at").forGetter(Beat::at),
                ResourceLocation.CODEC.optionalFieldOf("animation").forGetter(Beat::animation),
                Codec.intRange(1, 200).optionalFieldOf("ticks", 10).forGetter(Beat::ticks),
                ResourceLocation.CODEC.optionalFieldOf("victim").forGetter(Beat::victim),
                Codec.intRange(1, 200).optionalFieldOf("victim_ticks", 12).forGetter(Beat::victimTicks),
                Codec.STRING.optionalFieldOf("place", "").forGetter(Beat::place),
                Codec.STRING.optionalFieldOf("hit", "").forGetter(Beat::hit),
                Codec.STRING.optionalFieldOf("fx", "").forGetter(Beat::fx),
                Codec.floatRange(0f, 20f).optionalFieldOf("push", 0f).forGetter(Beat::push),
                Codec.floatRange(0f, 2f).optionalFieldOf("lift", 0f).forGetter(Beat::lift),
                Codec.STRING.optionalFieldOf("say", "").forGetter(Beat::say),
                Codec.floatRange(-1f, 1f).optionalFieldOf("mark", 0f).forGetter(Beat::mark)
        ).apply(i, Beat::new));
    }

    /** A scene: its length, how far apart they stand, the share of the victim's health it takes, the camera and the beats. */
    public record Scene(int ticks, float distance, float damage, Shot camera, List<Beat> beats) {
        public static final Codec<Scene> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(5, 200).fieldOf("ticks").forGetter(Scene::ticks),
                Codec.floatRange(0.5f, 5f).optionalFieldOf("distance", 1.3f).forGetter(Scene::distance),
                Codec.floatRange(0f, 1f).optionalFieldOf("damage", 0.25f).forGetter(Scene::damage),
                Shot.CODEC.optionalFieldOf("camera", Shot.DEFAULT).forGetter(Scene::camera),
                Beat.CODEC.listOf().fieldOf("beats").forGetter(Scene::beats)
        ).apply(i, Scene::new));

        /** The last blow: the one that hurts. */
        int lastHit() {
            return beats.stream().filter(b -> !b.hit.isEmpty()).mapToInt(Beat::at).max().orElse(ticks - 1);
        }
    }

    private static final class Run {
        final LivingEntity attacker, victim;
        final Scene scene;
        final boolean ultimate, kills, sleeps;
        int age;
        boolean loose;

        Run(LivingEntity attacker, LivingEntity victim, Scene scene, boolean ultimate, boolean kills, boolean sleeps) {
            this.attacker = attacker;
            this.victim = victim;
            this.scene = scene;
            this.ultimate = ultimate;
            this.kills = kills;
            this.sleeps = sleeps;
        }
    }

    private static Map<ResourceLocation, Scene> scenes = Map.of();
    private static final List<Run> ACTIVE = new ArrayList<>();
    /** The scene's own damage is landing (everything else bounces off both of them). */
    private static boolean landing;

    private Scenes() {}

    public static Scene get(ResourceLocation id) {
        return scenes.get(id);
    }

    public static Map<ResourceLocation, Scene> all() {
        return scenes;
    }

    private static Run of(LivingEntity entity) {
        for (Run run : ACTIVE) {
            if (run.attacker == entity || run.victim == entity) {
                return run;
            }
        }
        return null;
    }

    public static boolean inScene(LivingEntity entity) {
        return !ACTIVE.isEmpty() && of(entity) != null;
    }

    /** Whether {@code target} is out of everyone else's reach now (G4). */
    static boolean shields(LivingEntity target) {
        return !landing && inScene(target);
    }

    /** Whether {@code victim} can be posed with: a person's shape and size. */
    public static boolean fits(LivingEntity victim) {
        return (victim instanceof Player || victim instanceof SparringNinja || victim instanceof TrainingDummy || victim instanceof Monster)
                && victim.getBbHeight() <= MAX_HEIGHT && victim.getBbWidth() <= MAX_WIDTH && !victim.isPassenger();
    }

    // ---------------------------------------------------------------- finishers

    /** {@code attacker} just broke {@code target}'s posture: the moment, and the finisher's window. */
    static void broken(LivingEntity attacker, LivingEntity target) {
        CombatState mine = CombatStates.get(attacker), theirs = CombatStates.get(target);
        long now = attacker.level().getGameTime();
        CombatSystem.holdHitstop(attacker, mine, target, theirs, POSTURE_BREAK_HITSTOP);
        Director.broken(attacker, target);
        if (!fits(target) || FightCore.rank(attacker) < (attacker instanceof Player ? 0 : 2)) {
            return;
        }
        mine.duel.broken = target;
        mine.duel.finisherUntil = now + POSTURE_BREAK_HITSTOP + FINISHER_WINDOW;
        ShinobiData data = attacker instanceof Player player ? ShinobiCapability.get(player).orElse(null) : null;
        if (data != null && data.flow().finisherPrompts() < PROMPTS) {
            data.flow().addFinisherPrompt();
            Director.prompt(attacker, "message.noirm.duel.finisher_prompt");
        }
    }

    /** The window closes with time, or once they are back up. */
    static void tickWindow(LivingEntity entity, CombatState state, long now) {
        Duel duel = state.duel;
        if (duel.broken != null && (now > duel.finisherUntil || !duel.broken.isAlive()
                || CombatStates.get(duel.broken).phase != CombatPhase.STAGGER)) {
            duel.broken = null;
        }
    }

    /** The heavy press inside the window: the style's finisher. False if there is nobody to finish. */
    static boolean tryFinisher(LivingEntity entity, CombatState state) {
        Duel duel = state.duel;
        LivingEntity victim = duel.broken;
        long now = entity.level().getGameTime();
        if (victim == null || !duel.canFinish(victim, now) || !victim.isAlive() || victim.level() != entity.level()
                || entity.distanceTo(victim) > FINISHER_REACH || state.phase == CombatPhase.STAGGER || state.clinchTarget != null) {
            return false;
        }
        duel.broken = null;
        ResourceLocation id = DuelStyle.of(entity).finisher();
        if (!start(entity, victim, id, false)) {
            return false;
        }
        StyleHeat.add(entity, duel, StyleHeat.FINISHER);
        return true;
    }

    // ---------------------------------------------------------------- ultimates

    /** The ultimate key: at full heat, on whoever is in front of you. */
    public static boolean ultimate(LivingEntity entity) {
        CombatState state = CombatStates.get(entity);
        ResourceLocation id = DuelStyle.of(entity).ultimate().orElse(null);
        if (id == null) {
            Director.prompt(entity, "message.noirm.duel.no_ultimate");
            return false;
        }
        String locked = FlowSystem.hooks(entity).ultimateLocked(entity);
        if (locked != null) {
            Director.prompt(entity, locked);
            return false;
        }
        if (!StyleHeat.ready(state.duel)) {
            Director.prompt(entity, "message.noirm.duel.not_hot", Math.round(state.duel.heat * 10) / 10f, Math.round(StyleHeat.MAX));
            return false;
        }
        if (state.phase == CombatPhase.STAGGER || state.phase == CombatPhase.DODGE || state.clinchedBy != null || SealLock.blocksMelee(entity)) {
            return false;
        }
        LivingEntity victim = CombatSystem.findTarget(entity, (float) ULTIMATE_REACH);
        if (victim == null || !fits(victim) || inScene(victim)) {
            Director.prompt(entity, "message.noirm.duel.no_target");
            return false;
        }
        CombatState theirs = CombatStates.get(victim);
        if (CombatSystem.classify(victim, theirs, entity) == CombatSystem.Outcome.DODGED) {
            StyleHeat.add(entity, state.duel, -WHIFF_HEAT); // they were already gone
            return false;
        }
        if (!start(entity, victim, id, true)) {
            return false;
        }
        StyleHeat.spend(state.duel);
        FlowSystem.hooks(entity).onUltimate(entity, victim);
        return true;
    }

    /** Whether {@code entity}'s style has an ultimate, and they have learned it. */
    static boolean hasUltimate(LivingEntity entity) {
        return DuelStyle.of(entity).ultimate().isPresent() && FlowSystem.hooks(entity).ultimateLocked(entity) == null;
    }

    // ---------------------------------------------------------------- running

    /** Starts scene {@code id} between the two, at once. */
    public static boolean start(LivingEntity attacker, LivingEntity victim, ResourceLocation id, boolean ultimate) {
        return start(attacker, victim, id, ultimate, false);
    }

    /** A finisher on someone who never saw it coming. {@code common}: it takes them in one, or puts them out with mercy on. */
    static boolean takedown(LivingEntity attacker, LivingEntity victim, ResourceLocation id, boolean common) {
        return start(attacker, victim, id, false, common);
    }

    private static boolean start(LivingEntity attacker, LivingEntity victim, ResourceLocation id, boolean ultimate, boolean inOne) {
        Scene scene = scenes.get(id);
        if (scene == null || !(attacker.level() instanceof ServerLevel level) || inScene(attacker) || inScene(victim)
                || Struggle.isStruggling(attacker) || Struggle.isStruggling(victim)) {
            return false;
        }
        boolean kills = mayKill(attacker, victim, inOne);
        Run run = new Run(attacker, victim, scene, ultimate, kills, inOne && !kills && mercy(attacker) && mayEnd(victim));
        CombatState mine = CombatStates.get(attacker), theirs = CombatStates.get(victim);
        CombatSystem.breakFree(attacker, mine);
        CombatSystem.breakFree(victim, theirs);
        FlowSystem.touch(attacker, mine, victim, theirs);
        ACTIVE.add(run);
        // a scene that starts at their back leaves them looking the other way
        boolean atBack = CombatSystem.isBehind(attacker, victim) && scene.beats().stream().anyMatch(b -> b.at() == 0 && "behind".equals(b.place()));
        FightCore.moveBeside(attacker, victim, scene.distance(), !atBack);
        CombatSystem.stun(attacker, scene.ticks() + 2);
        CombatSystem.stun(victim, scene.ticks() + 4);
        mine.hitstop = theirs.hitstop = 0;
        Shot shot = scene.camera();
        NoirmNetwork.sendNear(level, attacker.position(), Director.RADIUS, new DuelPackets.Scene(attacker.getId(), victim.getId(), scene.ticks(),
                shot.side(), shot.distance(), shot.height(), shot.orbit(), title(attacker, id)));
        for (Beat beat : scene.beats()) {
            if (beat.at() == 0) {
                play(run, beat);
            }
        }
        return true;
    }

    /** Does the last blow kill? Under 30% health, by a player who hasn't asked for mercy, and never a player, a master or a named fighter. */
    private static boolean mayKill(LivingEntity attacker, LivingEntity victim, boolean inOne) {
        return attacker instanceof Player && mayEnd(victim) && !mercy(attacker)
                && (inOne || victim.getHealth() <= victim.getMaxHealth() * KILL_BELOW);
    }

    /** Someone a scene may end: not a player, a dummy, a master, a crew mate or a named fighter. */
    private static boolean mayEnd(LivingEntity victim) {
        return !(victim instanceof Player || victim instanceof TrainingDummy
                || victim instanceof com.noirm.entity.MasterNinja || victim.hasCustomName()
                || victim instanceof SparringNinja ninja && ninja.leaderId() != null);
    }

    private static boolean mercy(LivingEntity attacker) {
        return attacker instanceof Player player && ShinobiCapability.get(player).map(d -> d.flow().mercy()).orElse(false);
    }

    /** The scene's name, under the picture, the first time you ever throw it (G12); "" after that. */
    private static String title(LivingEntity attacker, ResourceLocation id) {
        boolean first = attacker instanceof ServerPlayer player
                && ShinobiCapability.get(player).map(d -> d.flow().seeScene(id.toString())).orElse(false);
        return first ? "scene." + id.getNamespace() + "." + id.getPath() : "";
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) {
            return;
        }
        for (Run run : new ArrayList<>(ACTIVE)) {
            tick(run);
        }
    }

    private static void tick(Run run) {
        LivingEntity a = run.attacker, v = run.victim;
        if (!a.isAlive() || a.isRemoved() || v.isRemoved() || a.level() != v.level() || !v.isAlive() && run.age < run.scene.lastHit()) {
            finish(run);
            return;
        }
        run.age++;
        for (Beat beat : run.scene.beats()) {
            if (beat.at() == run.age) {
                play(run, beat);
            }
        }
        hold(a);
        if (!run.loose && v.isAlive()) {
            hold(v);
        }
        if (run.age >= run.scene.ticks()) {
            finish(run);
        }
    }

    private static void hold(LivingEntity entity) {
        entity.setDeltaMovement(0, Math.min(0, entity.getDeltaMovement().y), 0);
        entity.hurtMarked = true;
        entity.fallDistance = 0;
    }

    private static void play(Run run, Beat beat) {
        LivingEntity a = run.attacker, v = run.victim;
        if (!beat.place().isEmpty()) {
            Vec3 from = a.position();
            if (FightCore.moveAround(a, v, "behind".equals(beat.place()), run.scene.distance()) && from.distanceToSqr(a.position()) > 1) {
                Director.vanish(a, from, a.position());
            }
        }
        if (!beat.say().isEmpty()) {
            for (LivingEntity one : new LivingEntity[]{a, v}) {
                if (one instanceof ServerPlayer player) {
                    NoirmNetwork.sendToPlayer(player, new com.noirm.network.MistPackets.Line(beat.say()));
                }
            }
        }
        if (beat.mark() != 0 && a.level() instanceof ServerLevel level) {
            Vec3 out = Vec3.directionFromRotation(0, v.getYRot()).scale((beat.mark() < 0 ? -1 : 1) * (v.getBbWidth() / 2 + 0.05));
            Vec3 at = v.position().add(out).add(0, v.getBbHeight() * Math.abs(beat.mark()), 0);
            Vfx.one(level, Vfx.glow(0xF4F0FF, DuelStyle.of(a).colour(), 0.16f, 0.1f, Math.max(6, run.scene.ticks() - beat.at())), at, Vec3.ZERO);
        }
        beat.animation().ifPresent(id -> CombatEffects.play(a, id, beat.ticks()));
        beat.victim().ifPresent(id -> CombatEffects.play(v, id, beat.victimTicks()));
        if (beat.hit().isEmpty()) {
            return;
        }
        boolean heavy = "heavy".equals(beat.hit());
        boolean last = beat.at() == run.scene.lastHit();
        Vec3 chest = v.position().add(0, v.getBbHeight() * 0.6, 0);
        look(a, v, chest, beat.fx(), heavy);
        if (last) {
            if (a instanceof Player) {
                TrainingSystem.onHitLanded(a, v, true, false);
            }
            Impact.frameAt(a, v, chest);
            hurt(run);
        } else if (a.level() instanceof ServerLevel level) {
            Impact.land(level, a, v, heavy ? 0.55f : 0.35f, false, false); // its feel; the wound comes with the last one
        }
        if (beat.push() > 0 || beat.lift() > 0) {
            run.loose = true;
            Vec3 away = v.position().subtract(a.position()).multiply(1, 0, 1);
            away = away.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, a.getYRot()) : away.normalize();
            double speed = beat.push() * (beat.lift() > 0.2f ? 0.12 : FightCore.SLIDE_PER_BLOCK * 0.8);
            v.setDeltaMovement(away.x * speed, beat.lift(), away.z * speed);
            v.hurtMarked = true;
        }
    }

    private static void hurt(Run run) {
        LivingEntity a = run.attacker, v = run.victim;
        float amount;
        if (run.kills) {
            amount = v.getHealth() * 10f + 200f; // nothing they wear saves them
        } else {
            float share = a instanceof Player ? run.scene.damage() : NPC_DAMAGE;
            amount = Math.min(v.getMaxHealth() * share, v.getHealth() - 1f);
        }
        if (amount <= 0f) {
            return;
        }
        landing = true;
        try {
            v.invulnerableTime = 0;
            CombatSystem.unblockable(() -> v.hurt(CombatSystem.damageSource(a), amount));
        } finally {
            landing = false;
        }
        CombatStates.get(a).lastHitDealt = CombatStates.get(v).lastHitTaken = a.level().getGameTime();
    }

    private static void look(LivingEntity a, LivingEntity v, Vec3 chest, String fx, boolean heavy) {
        if (!(a.level() instanceof ServerLevel level)) {
            return;
        }
        a.level().playSound(null, v.getX(), v.getY(), v.getZ(), heavy ? NoirmSounds.HIT_HEAVY.get() : NoirmSounds.HIT_LIGHT.get(),
                a.getSoundSource(), 1f, heavy ? 0.85f : 1.05f);
        int colour = DuelStyle.of(a).colour();
        if (heavy) {
            Vfx.hit(level, chest, Vfx.HIT, true);
        } else { // many of these land one after the other: sparks in the style's colour, no smoke to pile up
            Vfx.radial(level, Vfx.spark(colour, 0.16f, 8), chest, 8, 0.35);
        }
        switch (fx) {
            case "water" -> {
                Vfx.burst(level, Vfx.ring(colour, heavy ? 3.2f : 1.6f, 10), chest, 1, 0, 0);
                level.sendParticles(ParticleTypes.SPLASH, chest.x, chest.y, chest.z, heavy ? 60 : 20, 0.4, 0.4, 0.4, 0.2);
                level.playSound(null, v.blockPosition(), NoirmSounds.WATER_SPLASH.get(), a.getSoundSource(), heavy ? 0.9f : 0.4f, 1.2f);
            }
            case "claw" -> {
                Vec3 facing = Vec3.directionFromRotation(0, a.getYRot());
                Vec3 side = new Vec3(-facing.z, 0, facing.x);
                for (int i = -1; i <= 1; i++) {
                    Vec3 off = side.scale(i * 0.18);
                    Vfx.line(level, chest.add(off).add(side.scale(-0.5)).add(0, 0.6, 0), chest.add(off).add(side.scale(0.5)).add(0, -0.6, 0), Vfx.HIT, 0.1f);
                }
            }
            case "leaf" -> Vfx.radial(level, Vfx.shard(0x4FA040, 0.17f, 20), chest, heavy ? 22 : 8, 0.4);
            case "quake" -> {
                Vfx.shockwave(level, v.position().add(0, 0.1, 0), Vfx.HIT, heavy ? 4f : 2f);
                level.playSound(null, v.blockPosition(), NoirmSounds.IMPACT_GROUND.get(), a.getSoundSource(), 1f, 1f);
            }
            case "mist" -> Vfx.burst(level, Vfx.smoke(0xC8D0DC, 0.8f, 20), chest, heavy ? 12 : 5, 0.4, 0.02);
            default -> { }
        }
    }

    private static void finish(Run run) {
        ACTIVE.remove(run);
        CombatSystem.clearStun(run.attacker);
        if (run.victim.isAlive()) {
            CombatSystem.clearStun(run.victim);
            CombatSystem.stun(run.victim, run.sleeps ? OUT_COLD : AFTER_STUN);
            if (run.sleeps && run.victim instanceof SparringNinja ninja && run.attacker instanceof Player player) {
                com.noirm.ally.Crew.yieldTo(ninja, player); // a pressure point, not a blade: out of the fight
            }
        }
        CombatState mine = CombatStates.get(run.attacker), theirs = CombatStates.get(run.victim);
        FlowSystem.endExchange(mine);
        FlowSystem.endExchange(theirs);
        mine.duel.crowded = theirs.duel.crowded = 0;
        if (run.age < run.scene.ticks() && run.attacker.level() instanceof ServerLevel level) {
            NoirmNetwork.sendNear(level, run.attacker.position(), Director.RADIUS,
                    new DuelPackets.Scene(run.attacker.getId(), run.victim.getId(), 0, 0, 0, 0, 0, ""));
        }
    }

    /** Ends every scene at once (tests, a server stopping). */
    public static void clearAll() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        clearAll();
    }

    @SubscribeEvent
    public static void listen(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("combat/scenes", Scene.CODEC, loaded -> scenes = loaded));
    }
}
