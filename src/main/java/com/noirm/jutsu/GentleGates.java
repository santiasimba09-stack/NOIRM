package com.noirm.jutsu;

import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.dojutsu.HyugaPackets;
import com.noirm.dojutsu.HyugaPackets.Kind;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.UUID;

/**
 * The Gentle Gates ({@code byakugan/gentle_gates}): the Hyūga's own way through the body's limits. Where the Eight Gates
 * are torn open, these are pushed open one at a time with a palm on one's own points: blue-white light runs along the
 * veins, and it is quiet. Five gates; each cast opens the next one a trained body can bear ({@link #allowed}). Every gate
 * makes the body faster, the palms deeper and the chakra quicker to come back. Afterwards there is a price, and it is only
 * tiredness: the longer and wider they stood open, the longer it lasts. Nobody ever died of them.
 */
public final class GentleGates {
    public static final int GATES = 5;
    /** How long they stand open, less for every gate. */
    public static final int OPEN = 800, LESS_PER_GATE = 80;
    /** Per gate: speed, how fast the moves play, damage, points, chakra a second. */
    public static final float SPEED = 0.06f, ACTION = 0.05f, DAMAGE = 0.07f, POINTS = 0.15f, CHAKRA = 0.8f;
    /** Tired afterwards: this long, and this much longer for every gate. */
    public static final int TIRED = 100, TIRED_PER_GATE = 60;
    private static final UUID MODIFIER = UUID.fromString("5f1c1b60-3d7e-4b8a-9a41-6d0b0f6e2a11");

    private static final class Open {
        int gates;
        long until;
    }

    private static final Map<LivingEntity, Open> OPENED = BodyMaps.weak();

    private GentleGates() {}

    /** How many gates this mastery can bear. */
    public static int allowed(int mastery) {
        return Math.min(GATES, 1 + mastery / 2);
    }

    static void cast(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        Open open = OPENED.computeIfAbsent(caster, c -> new Open());
        int most = caster instanceof Player ? allowed(HyugaTechniques.mastery(ctx)) : Math.min(GATES, 1 + (int) (com.noirm.bounty.NinjaClass.power(caster) / 20f));
        if (open.gates >= most) {
            if (caster instanceof Player player) {
                player.displayClientMessage(Component.translatable(open.gates >= GATES ? "message.noirm.gentle_gates.all" : "message.noirm.gentle_gates.no_more"), true);
            }
            return;
        }
        open.gates++;
        open.until = caster.level().getGameTime() + OPEN - (long) LESS_PER_GATE * open.gates;
        speed(caster, open.gates);
        JutsuCaster.castAnimation(caster, "gentle_fist_gate", 16);
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(), NoirmSounds.GENTLE_GATE.get(), SoundSource.PLAYERS, 1f, 0.9f + open.gates * 0.08f);
        shown(caster, open);
        if (caster instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.gentle_gates.open." + open.gates), true);
        }
    }

    /** How many gates stand open on {@code entity}. */
    public static int open(LivingEntity entity) {
        Open open = OPENED.isEmpty() ? null : OPENED.get(entity);
        return open == null ? 0 : open.gates;
    }

    public static float points(LivingEntity entity) {
        return 1f + POINTS * open(entity);
    }

    public static float damage(LivingEntity entity) {
        return 1f + DAMAGE * open(entity);
    }

    public static float actionSpeed(LivingEntity entity) {
        return 1f + ACTION * open(entity);
    }

    private static void speed(LivingEntity entity, int gates) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(MODIFIER);
            if (gates > 0) {
                speed.addTransientModifier(new AttributeModifier(MODIFIER, "Gentle Gates", SPEED * gates, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
        }
    }

    private static void shown(LivingEntity entity, Open open) {
        HyugaPackets.show(entity, Kind.GATES, (int) Math.max(0, open.until - entity.level().getGameTime()), 1f, open.gates);
    }

    /** Every server tick for every living entity (from {@link HyugaTechniques#tick}). */
    static void tick(LivingEntity entity) {
        if (OPENED.isEmpty()) {
            return;
        }
        Open open = OPENED.get(entity);
        if (open == null) {
            return;
        }
        if (!entity.isAlive() || entity.level().getGameTime() >= open.until) {
            close(entity);
        } else if (entity.tickCount % 20 == 0) {
            if (entity instanceof Player player) {
                ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getChakra() + CHAKRA * open.gates));
            }
            if (entity.tickCount % 60 == 0) {
                shown(entity, open);
            }
        }
    }

    /** They close, and the tiredness comes. */
    public static void close(LivingEntity entity) {
        Open open = OPENED.remove(entity);
        if (open == null) {
            return;
        }
        speed(entity, 0);
        int gates = open.gates;
        HyugaPackets.show(entity, Kind.GATES, 0, 0f, 0);
        if (!entity.isAlive()) {
            return;
        }
        int tired = TIRED + TIRED_PER_GATE * gates;
        entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, tired, gates >= 4 ? 2 : 1, false, false, true));
        entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, tired, 0, false, false, true));
        CombatSystem.drainStamina(entity, CombatStates.get(entity), 1000f);
        entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), NoirmSounds.POWER_EXHALE.get(), SoundSource.PLAYERS, 0.8f, 1.1f);
        if (entity instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.gentle_gates.over"), true);
        }
    }
}
