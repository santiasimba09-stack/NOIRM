package com.noirm.combat;

import com.noirm.data.BodyMaps;
import com.noirm.dojutsu.EyeGrowth;
import com.noirm.dojutsu.Sharingan;
import com.noirm.dojutsu.TomoeTree;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Map;

/**
 * Mirror strike (docs/WAVE_SHARINGAN.md, S7): two tomoe read a move as it is thrown. After a perfect parry the next
 * attack is the enemy's own move, thrown back before they recover. It costs chakra and has a wait.
 */
public final class MirrorStrike {
    public static final int WINDOW = 30, COOLDOWN = 200;
    public static final float CHAKRA = 15f;
    /** The Body branch's third rank: this much harder, and half the wait. */
    public static final float BODY_DAMAGE = 1.3f;
    static final int RED = 0xE01018;

    private record Read(ResourceLocation move, long until) {}

    private static final Map<LivingEntity, Read> READ = BodyMaps.weak();
    private static final Map<LivingEntity, Long> READY_AT = BodyMaps.weak();

    private MirrorStrike() {}

    /** {@code defender} just parried {@code attacker}'s move perfectly: with the eyes open, it can be thrown back. */
    public static void read(LivingEntity defender, LivingEntity attacker, CombatState attackerState) {
        if (Sharingan.activeStage(defender) < Sharingan.PRECOGNITION_STAGE || !readable(defender, attacker, attackerState)
                || READY_AT.getOrDefault(defender, 0L) > defender.level().getGameTime() || !affords(defender)) {
            return;
        }
        READ.put(defender, new Read(attackerState.moveId, defender.level().getGameTime() + WINDOW));
        if (defender instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.mirror.ready", GarouStyle.moveName(attackerState.moveId))
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    /** A plain strike bare hands can throw, or one with the same kind of weapon in both hands. */
    private static boolean readable(LivingEntity defender, LivingEntity attacker, CombatState state) {
        if (state.moveId == null || state.move == null || state.move.hit().clinch() != CombatMove.Hit.Clinch.NONE
                || state.hasCounter() || !FlowSystem.copyable(attacker, state.moveId)) {
            return false;
        }
        return FlowSystem.bareHanded(attacker) ? FlowSystem.bareHanded(defender)
                : attacker.getMainHandItem().getItem() == defender.getMainHandItem().getItem();
    }

    /** The move {@code entity} would throw back now, or null. */
    public static ResourceLocation ready(LivingEntity entity) {
        Read read = READ.get(entity);
        return read == null || entity.level().getGameTime() > read.until() || Sharingan.activeStage(entity) < Sharingan.PRECOGNITION_STAGE
                ? null : read.move();
    }

    /** At the start of an attack: with a move read, this attack becomes it (the engine's riposte throws it at once). */
    static void arm(LivingEntity entity, CombatState state) {
        state.mirrorPower = 1f;
        ResourceLocation move = ready(entity);
        READ.remove(entity);
        if (move == null || state.riposte || !pay(entity)) {
            return;
        }
        boolean body = TomoeTree.rank(entity, EyeGrowth.Branch.BODY) >= 3;
        READY_AT.put(entity, entity.level().getGameTime() + (body ? COOLDOWN / 2 : COOLDOWN));
        state.riposte = true;
        state.riposteMove = move;
        state.mirrorPower = body ? BODY_DAMAGE : 1f;
        Director.afterimages(entity, RED);
        entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), NoirmSounds.SHARINGAN.get(), SoundSource.PLAYERS, 0.8f, 1.7f);
    }

    private static boolean affords(LivingEntity entity) {
        return !(entity instanceof Player player) || player.getAbilities().instabuild
                || ShinobiCapability.get(player).map(d -> d.getChakra() >= CHAKRA).orElse(false);
    }

    private static boolean pay(LivingEntity entity) {
        return !(entity instanceof Player player) || player.getAbilities().instabuild
                || ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(CHAKRA)).orElse(false);
    }
}
