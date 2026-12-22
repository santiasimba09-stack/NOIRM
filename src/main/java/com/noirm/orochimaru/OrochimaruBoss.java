package com.noirm.orochimaru;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterBoss;
import com.noirm.registry.NoirmEntities;
import com.noirm.summon.Summons;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Orochimaru as a boss, "Orochimaru, the White Snake" (docs/WAVE_OROCHIMARU.md), on top of the framework's legend fight.
 * Phases by his health:
 * <ol>
 *   <li><b>The Host</b> (above {@link #RITUAL_AT}): striking snakes, Kusanagi lunges; hit him from behind and he sheds
 *   his skin (once per {@link #SHED_COOLDOWN} ticks); calm lines.</li>
 *   <li><b>The Ritual</b> (above {@link #TRUE_AT}): a battle snake and two reanimated ninjas answer him; Five-Pronged
 *   Seal attempts with a {@link #SEAL_TELL}-tick tell; a marked player's Mark pulses.</li>
 *   <li><b>True Form</b> (above {@link #LAST_AT}): he sinks into the White Snake (hitting it hurts him; he can't be hit
 *   himself); poison mist; Eight Branches from eight directions after a {@link #BRANCH_TELL}-tick tell.</li>
 *   <li><b>Last Skin</b>: he sheds a husk and flees; one more hit and he concedes, smiling. He never dies in this fight.</li>
 * </ol>
 * Weak to insects (a swarm stuns him {@link #INSECT_STUN} ticks) and to cold (×{@link #COLD_FACTOR}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class OrochimaruBoss {
    public static final float RITUAL_AT = 0.7f, TRUE_AT = 0.4f, LAST_AT = 0.1f;
    public static final int SNAKES_EVERY = 80, LUNGE_EVERY = 120, SHED_COOLDOWN = 160, LINE_EVERY = 240;
    public static final int SEAL_EVERY = 200, SEAL_TELL = 20, MIST_EVERY = 100, BRANCH_EVERY = 160, BRANCH_TELL = 20;
    public static final int INSECT_STUN = 40, ALLY_TICKS = 20 * 90;
    public static final float COLD_FACTOR = 1.5f, LUNGE_DAMAGE = 9f, BRANCH_DAMAGE = 14f, MARK_PULSE = 0.1f;
    public static final ResourceLocation STRIKING = Noirm.id("snake/striking_shadow_snakes");
    private static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(0.55f, 0.25f, 0.75f), 1.6f);

    /** One fight's progress. */
    public static final class Fight {
        public int phase = 1;
        long nextSnakes, nextLunge, lastShed = -10000, nextLine, nextSeal, sealAt = -1, nextMist, nextBranch, branchAt = -1;
        public Snake white;
        final List<LivingEntity> allies = new ArrayList<>();
    }

    private static final Map<MasterNinja, Fight> FIGHTS = new WeakHashMap<>();

    private OrochimaruBoss() {}

    public static Fight fight(MasterNinja master) {
        return FIGHTS.get(master);
    }

    public static void tick(MasterNinja master) {
        if (!Orochimaru.is(master) || !(master.level() instanceof ServerLevel level)) {
            return;
        }
        Player player = master.modePlayer();
        if (player == null) {
            return;
        }
        long now = level.getGameTime();
        Fight f = FIGHTS.computeIfAbsent(master, m -> {
            Fight fresh = new Fight();
            fresh.nextSnakes = now + 40;
            fresh.nextLunge = now + 80;
            fresh.nextLine = now + 60;
            return fresh;
        });
        float health = master.getHealth() / master.getMaxHealth();
        if (f.phase == 1 && health < RITUAL_AT) {
            ritual(master, player, f, level);
        } else if (f.phase == 2 && health < TRUE_AT) {
            trueForm(master, player, f, level, now);
        } else if (f.phase == 3 && (health < LAST_AT || f.white == null || !f.white.isAlive())) {
            lastSkin(master, player, f, level);
        }
        switch (f.phase) {
            case 1 -> host(master, player, f, level, now);
            case 2 -> {
                host(master, player, f, level, now);
                ritualTick(master, player, f, level, now);
            }
            case 3 -> trueTick(master, player, f, level, now);
            default -> flee(master, player, level);
        }
    }

    private static void host(MasterNinja master, Player player, Fight f, ServerLevel level, long now) {
        if (now >= f.nextLine) {
            f.nextLine = now + LINE_EVERY;
            say(player, "boss.host." + (1 + level.getRandom().nextInt(4)));
        }
        if (now >= f.nextSnakes && master.distanceTo(player) < 12) {
            f.nextSnakes = now + SNAKES_EVERY;
            JutsuCaster.npcCast(master, STRIKING, 1f);
        }
        if (now >= f.nextLunge && master.distanceTo(player) < 8) {
            f.nextLunge = now + LUNGE_EVERY;
            Vec3 to = player.position().subtract(master.position()).normalize();
            master.setDeltaMovement(to.x * 1.4, 0.15, to.z * 1.4);
            master.hurtMarked = true;
            level.playSound(null, master.blockPosition(), SoundEvents.TRIDENT_THROW, SoundSource.HOSTILE, 1f, 1.3f);
            if (master.distanceTo(player) < 4.5) {
                // blow: a lunge that reaches its target
                player.hurt(master.damageSources().mobAttack(master), LUNGE_DAMAGE);
            }
        }
    }

    private static void ritual(MasterNinja master, Player player, Fight f, ServerLevel level) {
        f.phase = 2;
        say(player, "boss.ritual");
        Snake snake = NoirmEntities.SNAKE.get().create(level);
        if (snake != null) {
            Vec3 at = master.position().add(master.getLookAngle().multiply(1, 0, 1).normalize().scale(-3));
            snake.moveTo(at.x, master.getY(), at.z, master.getYRot(), 0f);
            snake.setKind(Snake.Kind.BATTLE);
            snake.bindTo(player, ALLY_TICKS);
            level.addFreshEntity(snake);
            Summons.smoke(level, snake);
            f.allies.add(snake);
        }
        for (int i = 0; i < 2; i++) {
            SparringNinja ghost = NoirmEntities.SPARRING_NINJA.get().create(level);
            if (ghost == null) {
                continue;
            }
            Vec3 at = master.position().add(i == 0 ? 3 : -3, 0, 2);
            ghost.moveTo(at.x, master.getY(), at.z, 0f, 0f);
            ghost.finalizeSpawn(level, level.getCurrentDifficultyAt(ghost.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
            ghost.setCustomName(Component.translatable("entity.noirm.edo", Component.translatable("entity.noirm.edo.nameless"))
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
            ghost.addTag(EdoTensei.TAG);
            ghost.setTarget(player);
            level.addFreshEntity(ghost);
            level.sendParticles(ParticleTypes.ASH, at.x, master.getY() + 1, at.z, 80, 0.4, 1, 0.4, 0.02);
            f.allies.add(ghost);
        }
        f.nextSeal = level.getGameTime() + 60;
    }

    private static void ritualTick(MasterNinja master, Player player, Fight f, ServerLevel level, long now) {
        for (LivingEntity a : f.allies) {
            if (a.isAlive() && a instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() != player) {
                mob.setTarget(player);
            }
        }
        if (f.sealAt < 0 && now >= f.nextSeal) {
            f.sealAt = now + SEAL_TELL;
            say(player, "boss.seal");
            level.playSound(null, master.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.HOSTILE, 1.5f, 0.5f);
        }
        if (f.sealAt >= 0) {
            level.sendParticles(VIOLET, master.getX(), master.getY() + 1.4, master.getZ(), 6, 0.3, 0.3, 0.3, 0);
            if (now >= f.sealAt) {
                f.sealAt = -1;
                f.nextSeal = now + SEAL_EVERY;
                if (master.distanceTo(player) < 5) {
                    SnakeArts.seal(master, player, 120);
                }
                if (player instanceof ServerPlayer sp) {
                    ApprenticeRecord rec = Orochimaru.recIfAny(sp);
                    if (CurseMark.level(rec) > 0 && CurseMark.rollTakeover(sp, rec, MARK_PULSE)) {
                        say(player, "boss.pulse");
                    }
                }
            }
        }
    }

    private static void trueForm(MasterNinja master, Player player, Fight f, ServerLevel level, long now) {
        f.phase = 3;
        say(player, "boss.true");
        Snake white = NoirmEntities.SNAKE.get().create(level);
        if (white != null) {
            white.moveTo(master.getX(), master.getY(), master.getZ(), master.getYRot(), 0f);
            white.setKind(Snake.Kind.WHITE);
            white.bindTo(player, 20 * 600);
            white.linkTo(master);
            level.addFreshEntity(white);
            Summons.smoke(level, white);
            f.white = white;
        }
        master.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 20 * 600, 0, false, false));
        level.sendParticles(ParticleTypes.WHITE_ASH, master.getX(), master.getY() + 1, master.getZ(), 200, 1.5, 2, 1.5, 0.05);
        level.playSound(null, master.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1f, 0.6f);
        f.nextMist = now + 40;
        f.nextBranch = now + 80;
    }

    private static void trueTick(MasterNinja master, Player player, Fight f, ServerLevel level, long now) {
        if (f.white != null && f.white.isAlive()) {
            master.teleportTo(f.white.getX(), f.white.getY(), f.white.getZ()); // he is inside it
            master.setDeltaMovement(Vec3.ZERO);
            if (f.white.getTarget() != player) {
                f.white.setTarget(player);
            }
        }
        if (now >= f.nextMist) {
            f.nextMist = now + MIST_EVERY;
            AreaEffectCloud mist = new AreaEffectCloud(level, player.getX(), player.getY(), player.getZ());
            mist.setRadius(3f);
            mist.setDuration(80);
            mist.setRadiusPerTick(-0.01f);
            mist.setFixedColor(0x8A6AA0);
            mist.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
            mist.setOwner(master);
            level.addFreshEntity(mist);
        }
        Entity source = f.white != null && f.white.isAlive() ? f.white : master;
        if (f.branchAt < 0 && now >= f.nextBranch) {
            f.branchAt = now + BRANCH_TELL;
            say(player, "boss.branches");
        }
        if (f.branchAt >= 0) {
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * 2 * i / 8 + Math.toRadians(master.getYRot());
                level.sendParticles(VIOLET, source.getX() + Math.cos(a) * 3, source.getY() + 1, source.getZ() + Math.sin(a) * 3, 2, 0.2, 0.2, 0.2, 0);
            }
            if (now >= f.branchAt) {
                f.branchAt = -1;
                f.nextBranch = now + BRANCH_EVERY;
                SnakeArts.eightStrike(master, 10, BRANCH_DAMAGE, 1.4f);
            }
        }
    }

    private static void lastSkin(MasterNinja master, Player player, Fight f, ServerLevel level) {
        f.phase = 4;
        if (f.white != null && f.white.isAlive()) {
            level.sendParticles(ParticleTypes.WHITE_ASH, f.white.getX(), f.white.getY() + 2, f.white.getZ(), 200, 2, 2, 2, 0.05);
            f.white.discard();
        }
        master.removeEffect(MobEffects.INVISIBILITY);
        SnakeArts.shed(master, player);
        master.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 60, 2, false, false));
        say(player, "boss.last_skin");
    }

    private static void flee(MasterNinja master, Player player, ServerLevel level) {
        Vec3 away = master.position().subtract(player.position()).multiply(1, 0, 1).normalize().scale(8);
        master.setTarget(null);
        master.getNavigation().moveTo(master.getX() + away.x, master.getY(), master.getZ() + away.z, 1.4);
    }

    /**
     * A hit on him in his boss fight (from {@code MasterBoss.hurt}): false cancels it. From behind he sheds; inside the
     * White Snake only its blows reach him; at the end the next hit is his concession; he never dies here.
     */
    public static boolean hurt(MasterNinja master, DamageSource source, float amount) {
        Fight f = FIGHTS.get(master);
        if (f == null || !(master.level() instanceof ServerLevel level)) {
            return true;
        }
        Entity attacker = source.getEntity();
        if (attacker instanceof com.noirm.aburame.InsectSwarm || source.getDirectEntity() instanceof com.noirm.aburame.InsectSwarm) {
            CombatSystem.stun(master, INSECT_STUN);
            if (master.modePlayer() != null) {
                say(master.modePlayer(), "boss.insects");
            }
        }
        if (f.phase == 4) {
            if (attacker instanceof Player p) {
                concede(master, p);
            }
            return false;
        }
        if (f.phase == 3 && f.white != null && f.white.isAlive() && !(source.getEntity() == null && source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC))) {
            return false; // he's inside the snake: only its body carries the blow to him
        }
        long now = level.getGameTime();
        if (f.phase <= 2 && attacker instanceof LivingEntity a && now - f.lastShed >= SHED_COOLDOWN) {
            Vec3 facing = master.getLookAngle().multiply(1, 0, 1).normalize();
            Vec3 fromHim = a.position().subtract(master.position()).multiply(1, 0, 1).normalize();
            if (facing.dot(fromHim) < -0.4) {
                f.lastShed = now;
                SnakeArts.shed(master, a);
                return false;
            }
        }
        if (master.getHealth() - amount <= 1f) {
            if (f.phase < 3) {
                master.setHealth(master.getMaxHealth() * (TRUE_AT - 0.02f));
            } else {
                lastSkin(master, master.modePlayer() == null ? (Player) attacker : master.modePlayer(), f, level);
            }
            return false;
        }
        return true;
    }

    /** Caught: he concedes with a smile and a lesson (no death, no grudge). */
    static void concede(MasterNinja master, Player player) {
        if (player instanceof ServerPlayer sp) {
            ApprenticeRecord rec = Orochimaru.rec(sp);
            if (rec != null) {
                rec.setFlag("boss_beaten", Apprentices.day(sp.level()));
                Orochimaru.dirty(sp);
            }
        }
        MasterBoss.endBoss(master, "boss_concede");
    }

    /** The fight is over: his snake and his dead go, he's visible again. */
    public static void end(MasterNinja master) {
        Fight f = FIGHTS.remove(master);
        master.removeEffect(MobEffects.INVISIBILITY);
        master.removeEffect(MobEffects.MOVEMENT_SPEED);
        if (f == null) {
            return;
        }
        if (f.white != null && f.white.isAlive()) {
            f.white.discard();
        }
        for (LivingEntity a : f.allies) {
            if (a.isAlive()) {
                a.discard();
            }
        }
    }

    /** Cold hurts him more (his least favourite thing). */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof MasterNinja master && Orochimaru.is(master) && event.getSource().is(DamageTypeTags.IS_FREEZING)) {
            event.setAmount(event.getAmount() * COLD_FACTOR);
        }
    }

    private static void say(Player player, String key) {
        Orochimaru.say(player, key);
    }
}
