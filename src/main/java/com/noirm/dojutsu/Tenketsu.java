package com.noirm.dojutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.entity.TailedBeast;
import com.noirm.entity.TrainingDummy;
import com.noirm.bounty.NinjaClass;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.function.IntFunction;

/**
 * The chakra points of a body (docs/WAVE_BOTH_EYES.md "Gentle Fist"). Twenty-four of them, six behind each of four
 * <b>gates</b>. A palm of the Gentle Fist closes points behind the gate it lands on; a gate with all six closed is
 * <b>shut</b>, and what it feeds stops:
 * <ul>
 *   <li><b>chest</b>: no chakra at all. It empties, the mode ends, the eyes close, no jutsu;</li>
 *   <li><b>arms</b>: they hang. No seals, a weak blow, no guard;</li>
 *   <li><b>legs</b>: limp. Slow, and no jump;</li>
 *   <li><b>head</b>: dizzy. They lose the thread of the fight and look away.</li>
 * </ul>
 * All twenty-four and the chakra is gone for good: they go down on their knees and die of it a moment later (a giant beast
 * only loses a great piece of its strength). A point is a number, not a yes or no: a weak palm half closes one, and a
 * stronger ninja's points are harder to close ({@link #resistance}). Left alone for {@link #REST} ticks the points open
 * again by themselves; a Byakugan bearer pushes theirs open all the time ({@link GentleFistArts}).
 */
public final class Tenketsu {
    /** The gates, in the order they go over the wire. */
    public enum Gate { CHEST, HEAD, ARMS, LEGS }

    public static final int PER_GATE = 6, ALL = PER_GATE * Gate.values().length;
    /** A shut gate opens again once this few of its points are still closed. */
    public static final float OPENS_AT = 3f;
    /** Ticks without a palm before points open by themselves, and how many a gate gets back each second after that. */
    public static final int REST = 200;
    public static final float REOPEN = 0.5f;
    /** Ticks on the knees between the last point closing and the end. */
    public static final int DEPLETION = 34;
    /** A body this big (max health) or a tailed beast doesn't die of it: it loses this share of its health. */
    public static final float GIANT_HEALTH = 200f, GIANT_LOSS = 0.25f;
    private static final int EFFECT = 30, DIZZY_EVERY = 45;

    private static final Map<LivingEntity, Body> BODIES = BodyMaps.weak();
    /** What this client was told about a body, by entity id (set by the client; a jump is decided on both sides). */
    public static IntFunction<float[]> told = id -> null;

    private Tenketsu() {}

    private static final class Body {
        final float[] closed = new float[Gate.values().length];
        final boolean[] shut = new boolean[Gate.values().length];
        long lastPalm;
        /** The last palm's owner: the death is theirs. */
        LivingEntity by;
        /** When the depletion takes them, or 0. */
        long endsAt;

        float sum() {
            return closed[0] + closed[1] + closed[2] + closed[3];
        }
    }

    // ---------------------------------------------------------------- closing

    /** Things with no chakra of their own to stop. */
    public static boolean hasPoints(LivingEntity target) {
        return !(target instanceof TrainingDummy) && !(target instanceof ArmorStand);
    }

    /**
     * How much of a point a palm of {@code attacker} closes on {@code target}: 1 between equals, down to 0.2 against
     * someone far above them, a little more against someone below.
     */
    public static float resistance(LivingEntity attacker, LivingEntity target) {
        if (attacker == null) {
            return 1f;
        }
        return Mth.clamp((NinjaClass.power(attacker) + 15f) / (NinjaClass.power(target) + 15f), 0.2f, 1.25f);
    }

    /** Closes {@code points} behind {@code gate}; what doesn't fit goes on to the next gates. Returns true if a gate shut. */
    public static boolean close(LivingEntity attacker, LivingEntity target, Gate gate, float points) {
        if (points <= 0f || target.level().isClientSide() || !target.isAlive() || !hasPoints(target)) {
            return false;
        }
        Body body = BODIES.computeIfAbsent(target, t -> new Body());
        body.lastPalm = target.level().getGameTime();
        body.by = attacker;
        boolean shutOne = false;
        float left = points;
        for (int i = 0; i < Gate.values().length && left > 0f; i++) {
            int g = (gate.ordinal() + i) % Gate.values().length;
            float fits = Math.min(left, PER_GATE - body.closed[g]);
            body.closed[g] += fits;
            left -= fits;
            if (!body.shut[g] && body.closed[g] >= PER_GATE - 0.01f) {
                body.closed[g] = PER_GATE;
                body.shut[g] = true;
                shutOne = true;
                onShut(attacker, target, Gate.values()[g]);
            }
        }
        if (body.endsAt == 0L && body.sum() >= ALL - 0.05f) {
            deplete(attacker, target, body);
        }
        sync(target, body);
        return shutOne;
    }

    /** Closes {@code points} evenly over the whole body (64 Palms). */
    public static void closeAll(LivingEntity attacker, LivingEntity target, float points) {
        Body body = BODIES.get(target);
        float room = body == null ? ALL : ALL - body.sum();
        if (room <= 0f) {
            return;
        }
        float share = Math.min(1f, points / room);
        for (Gate gate : Gate.values()) {
            float open = PER_GATE - (body == null ? 0f : body.closed[gate.ordinal()]);
            close(attacker, target, gate, Math.min(open, open * share));
            body = BODIES.get(target);
        }
    }

    private static void onShut(LivingEntity attacker, LivingEntity target, Gate gate) {
        String key = gate.name().toLowerCase(java.util.Locale.ROOT);
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(), NoirmSounds.GATE_SHUT.get(), SoundSource.PLAYERS, 1f, 1f);
        if (target instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.tenketsu.you." + key), true);
        }
        if (attacker instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.tenketsu." + key, target.getDisplayName()), true);
        }
        if (attacker != null) {
            com.noirm.combat.GentleFistStyle.gateShut(attacker);
            ByakuganSight.train(attacker, ByakuganSight.XP_GATE);
        }
        if (gate == Gate.CHEST) {
            shutOff(target);
        } else if (gate == Gate.ARMS) {
            CombatSystem.setGuard(target, false);
        }
    }

    /** The chest is shut: the chakra empties, the mode ends and the eyes close. */
    private static void shutOff(LivingEntity target) {
        if (target instanceof Player player) {
            ShinobiCapability.get(player).ifPresent(d -> {
                d.setChakra(0f);
                if (d.eyes().isActive() && player instanceof ServerPlayer server) {
                    Sharingan.setActive(server, d, false);
                }
            });
        }
        com.noirm.jutsu.ModeSystem.end(target);
    }

    // ---------------------------------------------------------------- the end: chakra depletion

    /** Does this body die when its last point closes? Giants don't. */
    public static boolean mortal(LivingEntity target) {
        return !(target instanceof TailedBeast) && target.getMaxHealth() < GIANT_HEALTH;
    }

    private static void deplete(LivingEntity attacker, LivingEntity target, Body body) {
        if (!mortal(target)) {
            hurt(attacker, target, target.getMaxHealth() * GIANT_LOSS);
            open(body, PER_GATE);
            return;
        }
        body.endsAt = target.level().getGameTime() + DEPLETION;
        CombatSystem.stun(target, DEPLETION + 10);
        target.setDeltaMovement(Vec3.ZERO);
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(), NoirmSounds.LAST_POINT.get(), SoundSource.PLAYERS, 1f, 1f);
        if (attacker instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.tenketsu.last", target.getDisplayName()), true);
        }
        if (target instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.tenketsu.you.last"), true);
        }
    }

    /** Is {@code entity} on its knees, its last point closed? */
    public static boolean depleting(LivingEntity entity) {
        Body body = BODIES.get(entity);
        return body != null && body.endsAt != 0L;
    }

    private static void hurt(LivingEntity attacker, LivingEntity target, float amount) {
        target.invulnerableTime = 0;
        LivingEntity by = attacker != null && attacker.isAlive() ? attacker : target;
        CombatSystem.unblockable(() -> CombatSystem.withoutVanillaKnockback(
                () -> target.hurt(target.damageSources().indirectMagic(by, by), amount)));
    }

    // ---------------------------------------------------------------- opening

    private static void open(Body body, float perGate) {
        for (int g = 0; g < body.closed.length; g++) {
            body.closed[g] = Math.max(0f, body.closed[g] - perGate);
            if (body.shut[g] && body.closed[g] <= OPENS_AT) {
                body.shut[g] = false;
            }
        }
    }

    /** Pushes {@code points} points open, shared between the gates that have any closed. */
    public static void reopen(LivingEntity entity, float points) {
        Body body = BODIES.get(entity);
        if (body == null || points <= 0f || body.endsAt != 0L) {
            return;
        }
        int gates = 0;
        for (float c : body.closed) {
            gates += c > 0f ? 1 : 0;
        }
        if (gates > 0) {
            open(body, points / gates);
            sync(entity, body);
        }
    }

    /** Every point open again (a healer's hands, a night's rest, tests). */
    public static void clear(LivingEntity entity) {
        Body body = BODIES.remove(entity);
        if (body != null && !entity.level().isClientSide()) {
            sync(entity, new Body());
        }
    }

    // ---------------------------------------------------------------- what is shut

    /** Is {@code gate} shut on {@code entity}? On a client, as far as it was told. */
    public static boolean shut(LivingEntity entity, Gate gate) {
        if (entity.level().isClientSide()) {
            float[] known = told.apply(entity.getId());
            return known != null && known[gate.ordinal() + 4] > 0f;
        }
        Body body = BODIES.get(entity);
        return body != null && body.shut[gate.ordinal()];
    }

    /** Points closed behind {@code gate} (0-6). */
    public static float closed(LivingEntity entity, Gate gate) {
        Body body = BODIES.get(entity);
        return body == null ? 0f : body.closed[gate.ordinal()];
    }

    /** Points closed on the whole body (0-24). */
    public static float closed(LivingEntity entity) {
        Body body = BODIES.get(entity);
        return body == null ? 0f : body.sum();
    }

    /** The gate closest to shutting that is still open: where a Hyūga strikes next. */
    public static Gate nearest(LivingEntity entity) {
        Body body = BODIES.get(entity);
        Gate best = Gate.CHEST;
        float most = -1f;
        for (Gate gate : Gate.values()) {
            float c = body == null ? 0f : body.closed[gate.ordinal()];
            if (c > most && (body == null || !body.shut[gate.ordinal()])) {
                most = c;
                best = gate;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- ticking (HyugaTechniques.tick)

    /** Every server tick for every living entity. */
    static void tick(LivingEntity entity) {
        Body body = BODIES.get(entity);
        if (body == null) {
            return;
        }
        long now = entity.level().getGameTime();
        if (!entity.isAlive()) {
            BODIES.remove(entity);
            return;
        }
        if (body.endsAt != 0L) {
            if (now >= body.endsAt) {
                LivingEntity by = body.by;
                BODIES.remove(entity);
                sync(entity, new Body());
                hurt(by, entity, entity.getMaxHealth() * 4f + entity.getAbsorptionAmount());
            }
            return;
        }
        if (now % 20 == 0 && now - body.lastPalm > REST) {
            open(body, REOPEN);
            sync(entity, body);
            if (body.sum() <= 0f) {
                BODIES.remove(entity);
                return;
            }
        }
        if (now % 10 == 0) {
            effects(entity, body, now);
        }
    }

    private static void effects(LivingEntity entity, Body body, long now) {
        if (body.shut[Gate.LEGS.ordinal()]) {
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, EFFECT, 2, false, false, true));
        }
        if (body.shut[Gate.ARMS.ordinal()]) {
            entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, EFFECT, 1, false, false, true));
            CombatSystem.setGuard(entity, false);
        }
        if (body.shut[Gate.HEAD.ordinal()]) {
            if (entity instanceof Player) {
                entity.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0, false, false, true));
            } else if (now % DIZZY_EVERY < 10) {
                CombatSystem.turnAway(entity, entity.getRandom().nextFloat() * 160f - 80f, 14);
            }
        }
        if (body.shut[Gate.CHEST.ordinal()] && entity instanceof Player player) {
            ShinobiCapability.get(player).ifPresent(d -> d.setChakra(0f));
        }
    }

    private static void sync(LivingEntity target, Body body) {
        if (!target.level().isClientSide()) {
            NoirmNetwork.sendToTrackingAndSelf(target, new PowerPackets.Tenketsu(target.getId(), body.closed.clone(), body.shut.clone(),
                    body.endsAt != 0L));
        }
    }
}
