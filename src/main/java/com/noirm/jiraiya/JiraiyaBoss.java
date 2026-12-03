package com.noirm.jiraiya;

import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.master.Apprentices;
import com.noirm.registry.NoirmEntities;
import com.noirm.summon.Summons;
import com.noirm.summon.Toad;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Jiraiya as a boss, "Jiraiya, Gallant Sage" (wave "Jiraiya", design 2.10), on top of the framework's legend fight
 * ({@code MasterBoss}; his jutsu and stats are in his JSON's {@code boss}). Phases by his health:
 * <ol>
 *   <li><b>The Showman</b> (above {@link #DUO_AT}): every {@link #DISTRACT_EVERY} ticks he's distracted for
 *       {@link #DISTRACT_TICKS} (an opening: he stops and looks away).</li>
 *   <li><b>Toad Duo</b> (below {@link #DUO_AT}): a battle toad answers him, and he springs the Toad Mouth Trap.</li>
 *   <li><b>Sage</b> (below {@link #SAGE_AT}): Toad Sage Mode (faster, harder), and the Big Ball Rasengan with a
 *       {@link #RASENGAN_TELL}-tick tell (a rising roar and swirling chakra) every {@link #RASENGAN_EVERY} ticks.</li>
 * </ol>
 */
public final class JiraiyaBoss {
    public static final float DUO_AT = 0.7f, SAGE_AT = 0.35f;
    public static final int DISTRACT_EVERY = 300, DISTRACT_TICKS = 60;
    public static final int RASENGAN_EVERY = 200, RASENGAN_TELL = 30;
    public static final int TOAD_TICKS = 20 * 90;
    public static final ResourceLocation BIG_BALL = Noirm.id("universal/big_ball_rasengan");
    public static final ResourceLocation TOAD_MOUTH = Noirm.id("ninpo/toad_mouth_trap");

    /** One fight's progress. */
    public static final class Fight {
        public int phase = 1;
        long nextDistract;
        long distractedUntil;
        long rasenganAt = -1;
        long nextRasengan;
        Toad toad;
    }

    private static final Map<MasterNinja, Fight> FIGHTS = new WeakHashMap<>();

    private JiraiyaBoss() {}

    public static Fight fight(MasterNinja master) {
        return FIGHTS.get(master);
    }

    public static void tick(MasterNinja master) {
        if (!Jiraiya.is(master) || !(master.level() instanceof ServerLevel level)) {
            return;
        }
        Player player = master.modePlayer();
        if (player == null) {
            return;
        }
        long now = level.getGameTime();
        Fight f = FIGHTS.computeIfAbsent(master, m -> {
            Fight fresh = new Fight();
            fresh.nextDistract = now + DISTRACT_EVERY;
            return fresh;
        });
        float health = master.getHealth() / master.getMaxHealth();
        if (f.phase == 1 && health < DUO_AT) {
            f.phase = 2;
            say(player, "boss.duo");
            Toad toad = NoirmEntities.MYOBOKU_TOAD.get().create(level);
            if (toad != null) {
                Vec3 at = master.position().add(master.getLookAngle().multiply(1, 0, 1).normalize().scale(-3));
                toad.moveTo(at.x, master.getY(), at.z, master.getYRot(), 0f);
                toad.setKind(Toad.Kind.BATTLE);
                toad.bindTo(player, TOAD_TICKS);
                level.addFreshEntity(toad);
                Summons.smoke(level, toad);
                f.toad = toad;
            }
            JutsuCaster.npcCast(master, TOAD_MOUTH, 1f);
        } else if (f.phase == 2 && health < SAGE_AT) {
            f.phase = 3;
            say(player, "boss.sage");
            master.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 600, 1, false, false));
            master.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 20 * 600, 1, false, false));
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, master.getX(), master.getY() + 1, master.getZ(), 60, 0.6, 1, 0.6, 0.05);
            level.playSound(null, master.blockPosition(), SoundEvents.FROG_AMBIENT, SoundSource.HOSTILE, 2f, 0.5f);
            f.nextRasengan = now + 40;
        }
        if (f.phase == 1) {
            if (now >= f.nextDistract && f.distractedUntil < now) {
                f.distractedUntil = now + DISTRACT_TICKS;
                f.nextDistract = now + DISTRACT_EVERY;
                say(player, "boss.distracted");
            }
            if (now < f.distractedUntil) {
                master.setTarget(null);
                master.getNavigation().stop();
                if (now % 10 == 0) {
                    level.sendParticles(ParticleTypes.HEART, master.getX(), master.getY() + 2.2, master.getZ(), 1, 0.2, 0.1, 0.2, 0);
                }
            }
        }
        if (f.phase == 3) {
            if (f.rasenganAt < 0 && now >= f.nextRasengan) {
                f.rasenganAt = now + RASENGAN_TELL;
                say(player, "boss.rasengan");
                level.playSound(null, master.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 2f, 0.5f);
            }
            if (f.rasenganAt >= 0) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, master.getX(), master.getY() + 1.2, master.getZ(), 12, 0.5, 0.5, 0.5, 0.2);
                if (now >= f.rasenganAt) {
                    f.rasenganAt = -1;
                    f.nextRasengan = now + RASENGAN_EVERY;
                    JutsuCaster.npcCast(master, BIG_BALL, 1f);
                }
            }
        }
    }

    /** Whether he's distracted right now (an opening). */
    public static boolean distracted(MasterNinja master) {
        Fight f = FIGHTS.get(master);
        return f != null && f.distractedUntil > master.level().getGameTime();
    }

    private static void say(Player player, String key) {
        Apprentices.say(player, Jiraiya.ID, Component.translatable("master.noirm.jiraiya." + key));
    }

    /** The fight is over: forget it, send the toad home. */
    public static void end(MasterNinja master) {
        Fight f = FIGHTS.remove(master);
        if (f != null && f.toad != null && f.toad.isAlive()) {
            f.toad.poof();
        }
    }
}
