package com.noirm.jiraiya;

import com.noirm.entity.MasterNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterRoaming;
import com.noirm.player.ShinobiData;
import com.noirm.senjutsu.Meditation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/**
 * The hot springs (wave "Jiraiya", design G): soaking in a hot spring's warm water out of a fight heals you
 * (Regeneration; stronger with Jiraiya near, since he's "keeping watch"). The twist: about once a day, when you're near
 * him at a spring, he's caught peeping and a bath-goer throws him out. Laugh at him (bond +{@link #LAUGH_BOND}) or
 * scold him (bond +{@link #SCOLD_BOND} and a sheepish line).
 */
public final class HotSprings {
    public static final double NEAR = 16;
    public static final float PEEP_CHANCE = 1f / 40f;
    public static final float LAUGH_BOND = 2f, SCOLD_BOND = 1f;

    private HotSprings() {}

    static void tick(ServerPlayer player, ShinobiData data) {
        if (!MasterRoaming.inHotSpring(player.serverLevel(), player.blockPosition()) || Meditation.inFight(player)) {
            return;
        }
        com.noirm.workout.Soak.tick(player, data.body());
        MasterNinja jiraiya = MasterRoaming.body(player.serverLevel(), Jiraiya.ID);
        boolean near = jiraiya != null && jiraiya.level() == player.level() && jiraiya.distanceTo(player) < NEAR;
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, near ? 1 : 0, true, false));
        if (player.tickCount % 60 == 0) {
            player.serverLevel().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.9, player.getZ(), 4, 1.6, 0.1, 1.6, 0.01);
        }
        if (near && jiraiya.mode() == MasterNinja.Mode.CALM && !jiraiya.isSparring()) {
            ApprenticeRecord rec = Apprentices.record(data, Jiraiya.ID);
            long today = Apprentices.day(player.level());
            if ((!rec.flags.containsKey("peep_day") || rec.flagInt("peep_day") != today) && player.getRandom().nextFloat() < PEEP_CHANCE) {
                rec.setFlag("peep_day", today);
                caughtPeeping(player, jiraiya);
                data.markDirty();
            }
        }
    }

    /** The scene: a shriek, a bucket, Jiraiya flying out of the bath-house in a puff of steam. */
    public static void caughtPeeping(ServerPlayer player, MasterNinja jiraiya) {
        player.sendSystemMessage(Component.translatable("message.noirm.hot_spring.shriek").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
        Vec3 away = jiraiya.position().subtract(player.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
        jiraiya.push(away.x * 1.2, 0.5, away.z * 1.2);
        jiraiya.hurtMarked = true;
        player.serverLevel().sendParticles(ParticleTypes.CLOUD, jiraiya.getX(), jiraiya.getY() + 1, jiraiya.getZ(), 20, 0.4, 0.6, 0.4, 0.05);
        player.level().playSound(null, jiraiya.blockPosition(), SoundEvents.GENERIC_SPLASH, SoundSource.NEUTRAL, 1f, 0.8f);
        Jiraiya.say(player, "peep.caught");
        Jiraiya.offer(player, "peep_laugh", Component.translatable("master.noirm.jiraiya.choice.peep_laugh"));
        Jiraiya.offer(player, "peep_scold", Component.translatable("master.noirm.jiraiya.choice.peep_scold"));
    }

    static boolean choose(ServerPlayer player, ShinobiData data, ApprenticeRecord rec, String option) {
        long today = Apprentices.day(player.level());
        if (rec.flagInt("peep_answered") == today && rec.flags.containsKey("peep_answered")) {
            return true;
        }
        rec.setFlag("peep_answered", today);
        boolean laugh = "peep_laugh".equals(option);
        Jiraiya.say(player, laugh ? "peep.laughed" : "peep.scolded");
        Apprentices.addBond(player, data, Jiraiya.ID, laugh ? LAUGH_BOND : SCOLD_BOND);
        return true;
    }
}
