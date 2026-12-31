package com.noirm.chakra;

import com.noirm.combat.CombatStats;
import com.noirm.data.BodyMaps;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.Mastery;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/**
 * Chakra anybody can see (docs/WAVE_CHAKRA_LOOKS.md, "Aura"). A body at rest shows nothing. In a fight it heats up: blows given and taken, big jutsu,
 * little health left, anger. Past {@link #SHOWS} flames of its own colour stand round it, as big as its pool, as wild as its heat, in the way its
 * chakra is made ({@link #STYLES}). Gathering chakra shows it whole.
 */
public final class Aura {
    /** The order the shader knows ({@code noirm_ink.fsh}, shape 9). */
    public static final List<String> STYLES = List.of("smooth", "jagged", "heavy", "cold", "warm", "electric", "radiant", "regal", "abyssal");
    public static final float SHOWS = 0.35f, COOLS = 0.0022f;
    /** Every this many ticks it is told again; it lasts a little longer than that. */
    private static final int EVERY = 8;
    /** Ninjas below this much reserves have too little to see. */
    private static final float SEEN_FROM = 22f;
    /** Whoever has less than this share of your reserves gives ground when it breaks out of you, within {@link #AWE} blocks. */
    public static final float WEAK_SHARE = 0.4f;
    public static final double AWE = 9;

    /** What one body's chakra is doing. */
    private static final class State {
        float heat;
        long special = Long.MIN_VALUE / 2, fight = Long.MIN_VALUE / 2;
    }

    private static final Map<LivingEntity, State> STATES = BodyMaps.weak();

    private Aura() {}

    /** Heats {@code body} up, by 0-1. */
    public static void stir(LivingEntity body, float by) {
        if (body.level().isClientSide()) {
            return;
        }
        State s = STATES.computeIfAbsent(body, b -> new State());
        s.heat = Math.min(1.2f, s.heat + by);
        s.fight = body.level().getGameTime();
    }

    public static float heat(LivingEntity body) {
        State s = STATES.get(body);
        return s == null ? 0 : s.heat;
    }

    /** A blow landed. */
    public static void blow(LivingEntity victim, LivingEntity from, float amount) {
        float share = Math.min(0.4f, amount / Math.max(1f, victim.getMaxHealth()));
        stir(victim, 0.05f + share * 0.7f);
        if (from != null) {
            stir(from, 0.04f + share * 0.35f);
        }
    }

    /** Another aura (the gates, a cloak, Sage Mode) stands round this body now: its own keeps back. */
    public static void special(LivingEntity body) {
        STATES.computeIfAbsent(body, b -> new State()).special = body.level().getGameTime();
    }

    /** How much there is to see, by the pool: a faint line on a student, a pillar on a Kage. */
    public static float size(float reserves) {
        return (float) (0.12 + 1.15 * (1 - Math.exp(-reserves / 75.0)));
    }

    public static int style(LivingEntity body) {
        ChakraIdentity id = ChakraIdentity.of(body);
        return id == null ? 0 : Math.max(0, STYLES.indexOf(id.texture()));
    }

    /** One look at it: {@code much} times this body's own size, {@code wild} 0-1.5. */
    public static Ink ink(LivingEntity body, float much, float wild) {
        return Ink.of(InkKind.AURA, InkLook.COLOR).edge(Vfx.chakraColor(body)).on(body).size(Math.min(1.7f, much * size(Mastery.reserves(body)))).wide(1 + style(body))
                .power(wild).life(EVERY + 5).seed(body.getId() * 131 & 0x7FFF).key(body, 1);
    }

    public static void tick(LivingEntity body) {
        boolean player = body instanceof Player;
        if (!player && !(body instanceof CombatStats)) {
            return;
        }
        State s = STATES.get(body);
        long now = body.level().getGameTime();
        ShinobiData data = player ? ShinobiCapability.get((Player) body).orElse(null) : null;
        boolean locked = data != null && data.awakening().isLockedIn();
        if (s == null) {
            if (!locked) {
                return;
            }
            s = STATES.computeIfAbsent(body, b -> new State());
        }
        float share = body.getHealth() / Math.max(1f, body.getMaxHealth());
        if (now - s.fight < 160 && share < 0.35f) {
            s.heat = Math.max(s.heat, 0.55f + (0.35f - share)); // the last of it burns brightest
        }
        if (locked) {
            s.heat = Math.max(s.heat, 1f);
        }
        s.heat = Math.max(0, s.heat - (now - s.fight > 100 ? COOLS * 4 : COOLS));
        if ((body.tickCount + body.getId()) % EVERY != 0 || !body.isAlive() || body.isInvisible() || body.isSpectator() || Charging.charging(body) || now - s.special < 14) {
            return;
        }
        float angry = data == null ? 0 : 0.2f * Math.min(1f, data.awakening().resolve() / com.noirm.awakening.AwakeningData.MAX_RESOLVE);
        float after = Charging.boosted(body) ? 0.55f : 0f, heat = Math.max(after, s.heat);
        if (heat < SHOWS || Mastery.reserves(body) < SEEN_FROM && !locked && after == 0 && !player) {
            return;
        }
        float left = data != null ? data.getUsableChakra() / Math.max(1f, data.getMaxChakra()) : body instanceof SparringNinja n ? n.chakra() / n.maxChakra() : 1f;
        if (left < 0.18f && body.getRandom().nextFloat() < 0.55f) {
            return; // nearly empty: it gutters
        }
        float k = Math.min(1f, (heat - SHOWS) / (1f - SHOWS));
        ink(body, (0.35f + 0.6f * k + (locked ? 0.2f : 0f)) * (left < 0.18f ? 0.6f : 1f), 0.25f + 0.75f * k + angry + (locked ? 0.3f : 0f)).send(body.level());
    }

    /** It breaks out of {@code body}: the weak around it give ground. Nothing else in the world moves. */
    public static void awe(LivingEntity body) {
        float mine = Mastery.reserves(body);
        for (LivingEntity other : body.level().getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(AWE))) {
            if (other == body || other instanceof Player || !(other instanceof SparringNinja || other instanceof net.minecraft.world.entity.monster.Enemy)
                    || com.noirm.jutsu.JutsuEffects.isFriendly(body, other)) {
                continue;
            }
            float theirs = other instanceof CombatStats stats ? stats.combatReserves() : 8f;
            if (theirs < mine * WEAK_SHARE && other.onGround()) {
                Vec3 away = other.position().subtract(body.position()).multiply(1, 0, 1).normalize();
                other.setDeltaMovement(other.getDeltaMovement().add(away.x * 0.32, 0.12, away.z * 0.32));
                other.hurtMarked = true;
                com.noirm.combat.CombatSystem.addPostureDamage(other, 6f);
            }
        }
    }
}
