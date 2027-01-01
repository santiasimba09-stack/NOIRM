package com.noirm.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.bounty.NinjaClass;
import com.noirm.data.CodecJsonLoader;
import com.noirm.network.CombatClientPackets;
import com.noirm.network.NoirmNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A struggle (the evasion wave, part 2): two strong attacks meet and both fighters lock, facing each other, for a moment.
 * A meter runs from -1 (A loses) to +1 (A wins). Players push it by pressing attack (a steady rhythm pushes more than
 * frantic clicking); NPCs push by power. It ends at ±1, or when time runs out: near the middle it's a tie and both are
 * thrown back, otherwise the side ahead wins. The winner knocks the loser back and staggers them.
 *
 * <p>Starts from {@link CombatSystem} (heavy meets heavy; two armed fighters' blades meet) and from
 * {@code jutsu.JutsuClash} (two strong jutsu of close power). Numbers: {@code data/noirm/combat/struggle/rules.json}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Struggle {
    public enum Kind {
        STRIKE, WEAPON, JUTSU,
        /** Two Susanoo with their weapons locked (dojutsu/Susanoo). */
        GIANT
    }

    public enum Outcome { A_WINS, B_WINS, TIE }

    /**
     * @param ticks        how long it can last (40 = 2 s)
     * @param tieMargin    at time out, closer to the middle than this is a tie
     * @param pressPush    how far one attack press pushes the meter
     * @param rhythmMin    a press this many ticks (or more) after the last one is "in rhythm"...
     * @param rhythmMax    ...up to this many: × {@code rhythmBonus}; presses closer than 2 ticks push half
     * @param rhythmBonus  the rhythm's multiplier
     * @param npcPush      how far an NPC pushes per tick (at equal power)
     * @param powerCap     power ratio limits: a side pushes × clamp(√(its power / theirs), 1/cap, cap)
     * @param winKnockback the loser's knockback
     * @param winStun      the loser's stagger (ticks)
     * @param winPosture   posture damage to the loser
     * @param tieKnockback both are thrown back this hard on a tie
     * @param tieStun      ...and staggered this long
     * @param cooldown     ticks before the same fighter can be caught in another struggle
     * @param jutsuMargin  two jutsu struggle only when their clash powers are within this share of each other
     * @param jutsuMinPower ...and both have at least this much clash power (strong jutsu only)
     */
    public record Rules(int ticks, float tieMargin, float pressPush, int rhythmMin, int rhythmMax, float rhythmBonus, float npcPush,
                        float powerCap, float winKnockback, int winStun, float winPosture, float tieKnockback, int tieStun, int cooldown,
                        float jutsuMargin, float jutsuMinPower) {
        public static final Rules DEFAULT = new Rules(40, 0.2f, 0.09f, 3, 6, 1.5f, 0.022f, 2f, 1.5f, 24, 30f, 0.9f, 10, 60, 0.35f, 8f);
        public static final Codec<Rules> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(10, 200).optionalFieldOf("ticks", DEFAULT.ticks).forGetter(Rules::ticks),
                Codec.floatRange(0f, 1f).optionalFieldOf("tie_margin", DEFAULT.tieMargin).forGetter(Rules::tieMargin),
                Codec.floatRange(0f, 1f).optionalFieldOf("press_push", DEFAULT.pressPush).forGetter(Rules::pressPush),
                Codec.intRange(1, 20).optionalFieldOf("rhythm_min", DEFAULT.rhythmMin).forGetter(Rules::rhythmMin),
                Codec.intRange(1, 40).optionalFieldOf("rhythm_max", DEFAULT.rhythmMax).forGetter(Rules::rhythmMax),
                Codec.floatRange(1f, 4f).optionalFieldOf("rhythm_bonus", DEFAULT.rhythmBonus).forGetter(Rules::rhythmBonus),
                Codec.floatRange(0f, 0.5f).optionalFieldOf("npc_push", DEFAULT.npcPush).forGetter(Rules::npcPush),
                Codec.floatRange(1f, 10f).optionalFieldOf("power_cap", DEFAULT.powerCap).forGetter(Rules::powerCap),
                Codec.floatRange(0f, 5f).optionalFieldOf("win_knockback", DEFAULT.winKnockback).forGetter(Rules::winKnockback),
                Codec.intRange(0, 100).optionalFieldOf("win_stun", DEFAULT.winStun).forGetter(Rules::winStun),
                Codec.floatRange(0f, 200f).optionalFieldOf("win_posture", DEFAULT.winPosture).forGetter(Rules::winPosture),
                Codec.floatRange(0f, 5f).optionalFieldOf("tie_knockback", DEFAULT.tieKnockback).forGetter(Rules::tieKnockback),
                Codec.intRange(0, 100).optionalFieldOf("tie_stun", DEFAULT.tieStun).forGetter(Rules::tieStun),
                Codec.intRange(0, 1200).optionalFieldOf("cooldown", DEFAULT.cooldown).forGetter(Rules::cooldown),
                Codec.floatRange(0f, 1f).optionalFieldOf("jutsu_margin", DEFAULT.jutsuMargin).forGetter(Rules::jutsuMargin),
                Codec.floatRange(0f, 1000f).optionalFieldOf("jutsu_min_power", DEFAULT.jutsuMinPower).forGetter(Rules::jutsuMinPower)
        ).apply(i, Rules::new));
    }

    /** Two jutsu lean against each other for longer. */
    public static final int JUTSU_TICKS = 64;

    private static Rules rules = Rules.DEFAULT;
    private static final List<Struggle> ACTIVE = new ArrayList<>();
    private static final Map<LivingEntity, Struggle> BY_FIGHTER = com.noirm.data.BodyMaps.weak();
    private static final Map<LivingEntity, Long> FREE_AT = com.noirm.data.BodyMaps.weak();

    final LivingEntity a;
    final LivingEntity b;
    final Kind kind;
    final Vec3 contact;
    /** Each side's push multiplier (power, and for jutsu the clash power). */
    final float pushA, pushB;
    private final Consumer<Outcome> onEnd;
    float meter;
    int age;
    private long lastPressA = Long.MIN_VALUE / 2, lastPressB = Long.MIN_VALUE / 2;
    Outcome outcome;

    private Struggle(LivingEntity a, LivingEntity b, Kind kind, Vec3 contact, float pushA, float pushB, Consumer<Outcome> onEnd) {
        this.a = a;
        this.b = b;
        this.kind = kind;
        this.contact = contact;
        this.pushA = pushA;
        this.pushB = pushB;
        this.onEnd = onEnd;
    }

    public static Rules rules() {
        return rules;
    }

    /** The struggle {@code entity} is locked in, or null. */
    public static Struggle of(LivingEntity entity) {
        Struggle s = entity == null ? null : BY_FIGHTER.get(entity);
        return s != null && s.outcome == null ? s : null;
    }

    public static boolean isStruggling(LivingEntity entity) {
        return of(entity) != null;
    }

    /** Could {@code entity} be caught in a new struggle now (not in one, not just out of one)? */
    public static boolean free(LivingEntity entity) {
        return of(entity) == null && FREE_AT.getOrDefault(entity, Long.MIN_VALUE) <= entity.level().getGameTime();
    }

    /** How long it can last. */
    private int total() {
        return kind == Kind.JUTSU ? Math.max(JUTSU_TICKS, rules.ticks()) : rules.ticks();
    }

    public float meter() {
        return meter;
    }

    public Kind kind() {
        return kind;
    }

    public Outcome outcome() {
        return outcome;
    }

    /**
     * Locks {@code a} and {@code b} in a struggle. {@code biasA}/{@code biasB} scale each side's push on top of their
     * power (a jutsu's clash power). Returns the struggle, or null if either can't struggle now.
     */
    public static Struggle start(LivingEntity a, LivingEntity b, Kind kind, float biasA, float biasB, Consumer<Outcome> onEnd) {
        if (a == b || !a.isAlive() || !b.isAlive() || !free(a) || !free(b) || !(a.level() instanceof ServerLevel)) {
            return null;
        }
        float pa = Math.max(5f, NinjaClass.power(a)) * Math.max(0.01f, biasA);
        float pb = Math.max(5f, NinjaClass.power(b)) * Math.max(0.01f, biasB);
        float cap = rules.powerCap();
        float ratio = Mth.clamp((float) Math.sqrt(pa / pb), 1f / cap, cap);
        Vec3 contact = a.position().add(b.position()).scale(0.5).add(0, kind == Kind.GIANT ? 4.2 : Math.min(a.getBbHeight(), b.getBbHeight()) * 0.6, 0);
        Struggle s = new Struggle(a, b, kind, contact, ratio, 1f / ratio, onEnd);
        ACTIVE.add(s);
        BY_FIGHTER.put(a, s);
        BY_FIGHTER.put(b, s);
        int lock = s.total() + 2;
        CombatSystem.stun(a, lock);
        CombatSystem.stun(b, lock);
        CombatEffects.struggleStart(s);
        s.sync();
        return s;
    }

    /** {@code entity} pressed attack while locked: their push, better in rhythm, worse when frantic. */
    public static boolean press(LivingEntity entity) {
        Struggle s = of(entity);
        if (s == null) {
            return false;
        }
        long now = entity.level().getGameTime();
        boolean isA = entity == s.a;
        long gap = now - (isA ? s.lastPressA : s.lastPressB);
        float push = rules.pressPush() * (isA ? s.pushA : s.pushB);
        if (gap < 2) {
            push *= 0.5f;
        } else if (gap >= rules.rhythmMin() && gap <= rules.rhythmMax()) {
            push *= rules.rhythmBonus();
        }
        if (isA) {
            s.lastPressA = now;
            s.meter += push;
        } else {
            s.lastPressB = now;
            s.meter -= push;
        }
        s.meter = Mth.clamp(s.meter, -1f, 1f);
        return true;
    }

    /** Pushes the meter by hand (tests). Positive helps A. */
    public void push(float amount) {
        meter = Mth.clamp(meter + amount, -1f, 1f);
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) {
            return;
        }
        for (Struggle s : new ArrayList<>(ACTIVE)) {
            s.tick();
        }
    }

    private void tick() {
        if (outcome != null) {
            return;
        }
        if (!a.isAlive() || !b.isAlive() || a.level() != b.level()) {
            finish(!a.isAlive() && b.isAlive() ? Outcome.B_WINS : !b.isAlive() && a.isAlive() ? Outcome.A_WINS : Outcome.TIE);
            return;
        }
        age++;
        if (Math.abs(meter) >= 1f) {
            finish(meter > 0 ? Outcome.A_WINS : Outcome.B_WINS); // pressed all the way since the last tick
            return;
        }
        // NPCs push by power (a little unevenly, so two NPCs don't always tie).
        if (!(a instanceof Player)) {
            meter += rules.npcPush() * pushA * (0.7f + 0.6f * a.getRandom().nextFloat());
        }
        if (!(b instanceof Player)) {
            meter -= rules.npcPush() * pushB * (0.7f + 0.6f * b.getRandom().nextFloat());
        }
        meter = Mth.clamp(meter, -1f, 1f);
        hold(a, b);
        hold(b, a);
        CombatEffects.struggleTick(this);
        if (meter >= 1f) {
            finish(Outcome.A_WINS);
        } else if (meter <= -1f) {
            finish(Outcome.B_WINS);
        } else if (age >= total()) {
            finish(Math.abs(meter) < rules.tieMargin() ? Outcome.TIE : meter > 0 ? Outcome.A_WINS : Outcome.B_WINS);
        } else if (age % 2 == 0) {
            sync();
        }
    }

    /** Locked in place, facing the other. */
    private static void hold(LivingEntity self, LivingEntity other) {
        self.setDeltaMovement(0, Math.min(0, self.getDeltaMovement().y), 0);
        self.hurtMarked = true;
        if (!(self instanceof Player)) {
            float yaw = (float) (Mth.atan2(other.getZ() - self.getZ(), other.getX() - self.getX()) * Mth.RAD_TO_DEG) - 90f;
            self.setYRot(yaw);
            self.setYHeadRot(yaw);
            self.setYBodyRot(yaw);
        }
    }

    private void finish(Outcome result) {
        outcome = result;
        ACTIVE.remove(this);
        BY_FIGHTER.remove(a, this); // (the struggle holds both fighters: leaving it in the map would keep them alive)
        BY_FIGHTER.remove(b, this);
        long free = a.level().getGameTime() + rules.cooldown();
        FREE_AT.put(a, free);
        FREE_AT.put(b, free);
        CombatSystem.clearStun(a);
        CombatSystem.clearStun(b);
        switch (result) {
            case A_WINS -> beat(a, b, kind);
            case B_WINS -> beat(b, a, kind);
            case TIE -> {
                throwBack(a, b, rules.tieKnockback());
                throwBack(b, a, rules.tieKnockback());
                CombatSystem.stun(a, rules.tieStun());
                CombatSystem.stun(b, rules.tieStun());
            }
        }
        CombatEffects.struggleEnd(this);
        sync();
        if (onEnd != null) {
            onEnd.accept(result);
        }
    }

    private static void beat(LivingEntity winner, LivingEntity loser, Kind kind) {
        if (kind != Kind.JUTSU) { // the jutsu that wins does that itself
            throwBack(loser, winner, rules.winKnockback());
        }
        CombatSystem.addPostureDamage(loser, kind == Kind.GIANT ? 0 : rules.winPosture()); // a giant's clash costs the giant
        if (!CombatSystem.isStaggered(loser)) {
            CombatSystem.stun(loser, rules.winStun());
        }
        if (winner instanceof ServerPlayer player) {
            com.noirm.training.TrainingSystem.onParry(player, loser); // winning a struggle trains like a parry
        }
    }

    private static void throwBack(LivingEntity who, LivingEntity from, float strength) {
        Vec3 away = who.position().subtract(from.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1e-4) {
            away = Vec3.directionFromRotation(0, who.getYRot()).scale(-1);
        }
        away = away.normalize();
        who.knockback(strength, -away.x, -away.z);
        Vec3 m = who.getDeltaMovement();
        who.setDeltaMovement(m.x, Math.max(m.y, 0.25), m.z);
        who.hurtMarked = true;
    }

    /** The bar for the players in it. */
    private void sync() {
        int left = outcome == null ? Math.max(0, total() - age) : 0;
        CombatClientPackets.StruggleSync packet = new CombatClientPackets.StruggleSync(a.getId(), b.getId(), meter, left,
                total(), outcome == null, kind.ordinal());
        if (a instanceof ServerPlayer pa) {
            NoirmNetwork.sendToPlayer(pa, packet);
        }
        if (b instanceof ServerPlayer pb) {
            NoirmNetwork.sendToPlayer(pb, packet);
        }
    }

    /** Ends every struggle at once (tests). */
    public static void clearAll() {
        for (Struggle s : new ArrayList<>(ACTIVE)) {
            s.finish(Outcome.TIE);
        }
        FREE_AT.clear();
    }

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("combat/struggle", Rules.CODEC, loaded ->
                rules = loaded.getOrDefault(Noirm.id("rules"), Rules.DEFAULT)));
    }
}
