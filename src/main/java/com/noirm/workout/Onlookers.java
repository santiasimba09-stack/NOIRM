package com.noirm.workout;

import com.noirm.entity.VillageMerchant;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** People notice somebody who trains: children do the same beside them, old men know better, somebody brings water, and a dog runs along. */
public final class Onlookers {
    public static final int ADVICE = 9;

    private Onlookers() {}

    /** Every second of somebody at an exercise or on a run. */
    static void tick(ServerPlayer player, Body body) {
        if (Running.of(player) != null) {
            if (player.tickCount % 60 == 0) { // whoever is yours and has four legs keeps up
                for (TamableAnimal pet : player.level().getEntitiesOfClass(TamableAnimal.class, player.getBoundingBox().inflate(24), a -> a.isOwnedBy(player) && !a.isInSittingPose())) {
                    pet.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 1, false, false));
                    pet.getNavigation().moveTo(player, 1.3);
                }
            }
            return;
        }
        Workouts.Session s = Workouts.of(player);
        if (s == null || s.reps < 2) {
            return;
        }
        ServerLevel level = player.serverLevel();
        List<VillageMerchant> people = level.getEntitiesOfClass(VillageMerchant.class, player.getBoundingBox().inflate(9, 3, 9), v -> v.isAlive() && !v.isSleeping());
        if (people.isEmpty()) {
            return;
        }
        boolean easy = s.exercise.group().equals("floor") && !s.exercise.id().equals("kata") && !s.exercise.id().equals("iron_body");
        for (VillageMerchant v : people) {
            if (v.role() == VillageMerchant.Role.CHILD && v.distanceToSqr(player) < 64) {
                v.getNavigation().stop();
                if (player.tickCount % 60 == 0) {
                    v.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                    GymPackets.showNear(v, new GymPackets.Show(v.getId(), easy ? s.exercise.id() : "squat", "", 0f, v.getYRot(), 0.55f / (easy ? s.exercise.pace() : 26)));
                }
            }
        }
        LivingEntity who = people.get(level.getRandom().nextInt(people.size()));
        if (!(who instanceof VillageMerchant v) || v.role() == VillageMerchant.Role.CHILD) {
            return;
        }
        long day = Journal.day(player);
        if (body.tired() > 0.45f && body.count("water_day") != (int) day && level.getRandom().nextInt(12) == 0) {
            body.add("water_day", (int) day - body.count("water_day"));
            v.getNavigation().moveTo(player, 0.7);
            for (int i = 0; i < body.tired.length; i++) {
                body.tired[i] = Math.max(0f, body.tired[i] - 0.18f);
            }
            body.touch();
            level.sendParticles(ParticleTypes.SPLASH, player.getX(), player.getY() + 1.6, player.getZ(), 12, 0.2, 0.1, 0.2, 0.05);
            level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.8f, 1f);
            player.sendSystemMessage(Component.translatable("message.noirm.onlooker.water", v.getDisplayName()).withStyle(ChatFormatting.AQUA));
        } else if (level.getRandom().nextInt(45) == 0) {
            boolean stare = s.kilos > 250f;
            v.getLookControl().setLookAt(player);
            player.sendSystemMessage(Component.translatable("message.noirm.onlooker.says", v.getDisplayName(),
                    Component.translatable(stare ? "message.noirm.onlooker.stare." + level.getRandom().nextInt(3) : "message.noirm.onlooker.advice." + level.getRandom().nextInt(ADVICE))).withStyle(ChatFormatting.GRAY));
        }
    }
}
