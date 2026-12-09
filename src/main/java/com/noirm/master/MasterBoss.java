package com.noirm.master;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.downed.Downed;
import com.noirm.entity.MasterNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.List;

/**
 * A canon master outside the classroom (docs/WAVE_MASTERS.md, sections A and D):
 * <ul>
 *   <li><b>The real fight:</b> hit them twice within {@link #PROVOKE_WINDOW} ticks outside a spar and they fight for
 *       real at legend tier ({@code apprenticeship.boss}): their jutsu, substitution evasions, their summons at half
 *       health, a boss bar. Run ({@link #BOSS_LEASH}) or go down and they let you go. Killed, they're gone
 *       {@code return_days} days, and their killer gets no lessons for {@code grudge_days}.</li>
 *   <li><b>Aid:</b> when a pupil (student or better) goes down, is ambushed by hunters or joins a war, their master may
 *       come ({@code apprenticeship.help} × the tier's {@link #AID_TIER_SCALE} × config), fight beside them for
 *       {@link #AID_TICKS}, revive them if they're down, and leave.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MasterBoss {
    /** The second hit within this many ticks starts the real fight. */
    public static final int PROVOKE_WINDOW = 200;
    /** Get this far away and the fight is over (they let you go). */
    public static final double BOSS_LEASH = 48;
    /** The boss bar shows to players this close. */
    public static final double BAR_RANGE = 40;
    /** A substitution evasion can't happen again for this many ticks. */
    public static final int EVASION_COOLDOWN = 100;
    /** How long a master stays to help (ticks), and how long before the same master helps again. */
    public static final int AID_TICKS = 20 * 90;
    public static final long AID_COOLDOWN = 24000L;
    /** Aid chance scale by tier (stranger…successor): only pupils get help. */
    public static final float[] AID_TIER_SCALE = {0f, 0f, 0.5f, 1f, 1.6f};
    /** Enemies of the pupil this close are fought. */
    public static final double AID_RANGE = 20;

    /** Set by tests: aid always comes (1) or never (0); -1 rolls. */
    public static float forceAid = -1f;

    private MasterBoss() {}

    // ================================================================ provocation and the real fight

    /** A player hit a calm canon master outside a spar: a warning, or (the second time) the real fight. True if handled. */
    public static boolean provoked(MasterNinja master, Player player) {
        MasterDefinition def = master.definition();
        if (!Apprentices.isCanon(def) || master.isSparring() || !(player instanceof ServerPlayer)) {
            return false;
        }
        if (master.provoke(player, PROVOKE_WINDOW)) {
            startBoss(master, player);
        } else {
            player.displayClientMessage(Component.translatable("message.noirm.master.provoke_warn", master.getDisplayName())
                    .withStyle(ChatFormatting.RED), true);
        }
        return true;
    }

    public static void startBoss(MasterNinja master, Player player) {
        MasterDefinition def = master.definition();
        if (!Apprentices.isCanon(def)) {
            return;
        }
        master.setMode(MasterNinja.Mode.BOSS, player, 0L);
        master.applyBossStrength(def.apprentice().boss());
        master.setTarget(player);
        ResourceLocation id = master.masterId();
        Apprentices.say(player, id, Component.translatable("master.noirm." + id.getPath() + ".boss_start"));
        if (player instanceof ServerPlayer sp) {
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(5, 40, 15));
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
                    master.getDisplayName().copy().withStyle(ChatFormatting.GOLD)));
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(
                    Component.translatable("master.noirm." + id.getPath() + ".epithet").withStyle(ChatFormatting.YELLOW)));
        }
        player.level().playSound(null, master.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.5f, 1.6f);
    }

    /** Ends the real fight with nobody dead: back to the calm teacher, full health. */
    public static void endBoss(MasterNinja master, String messageKey) {
        Player player = master.modePlayer();
        com.noirm.jiraiya.JiraiyaBoss.end(master); // his toad goes home
        com.noirm.orochimaru.OrochimaruBoss.end(master); // the White Snake and his dead go
        master.setMode(MasterNinja.Mode.CALM, null, 0L);
        master.setTarget(null);
        ResourceLocation id = master.masterId();
        if (id != null) {
            master.setMaster(id); // their own stats, jutsu and gear again
        }
        master.setHealth(master.getMaxHealth());
        if (player != null && id != null) {
            Apprentices.say(player, id, Component.translatable("master.noirm." + id.getPath() + "." + messageKey));
        }
    }

    /** Every tick while not calm (from {@link MasterNinja#aiStep}). */
    /** A master's own boss phases (Jiraiya's toads and Sage Mode), every tick of a real fight. */
    public static final java.util.List<java.util.function.Consumer<MasterNinja>> bossTickListeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void tick(MasterNinja master) {
        if (master.mode() == MasterNinja.Mode.BOSS) {
            tickBoss(master);
        } else if (master.mode() == MasterNinja.Mode.AID) {
            tickAid(master);
        }
    }

    private static void tickBoss(MasterNinja master) {
        Player player = master.modePlayer();
        if (player == null || !player.isAlive() || player.isRemoved() || player.level() != master.level()
                || player.distanceTo(master) > BOSS_LEASH) {
            endBoss(master, "boss_escaped");
            return;
        }
        if (player instanceof ServerPlayer sp && Downed.isDowned(sp)) {
            endBoss(master, "boss_won"); // they don't finish a downed opponent
            return;
        }
        master.setTarget(player);
        var bar = master.bossBar();
        if (bar != null) {
            bar.setProgress(Math.max(0f, master.getHealth() / master.getMaxHealth()));
            if (master.tickCount % 20 == 0 && master.level() instanceof ServerLevel level) {
                for (ServerPlayer near : level.players()) {
                    if (near.distanceTo(master) <= BAR_RANGE) {
                        bar.addPlayer(near);
                    } else {
                        bar.removePlayer(near);
                    }
                }
            }
        }
        MasterDefinition def = master.definition();
        if (Apprentices.isCanon(def) && !master.packCalled() && master.getHealth() < master.getMaxHealth() * 0.5f
                && def.apprentice().boss().pack() > 0) {
            master.setPackCalled();
            NinkenPack.summon(master, player, def.apprentice().boss().pack());
        }
        for (var listener : bossTickListeners) {
            listener.accept(master);
        }
    }

    /**
     * A hit on a master who isn't calm. Boss: a share of the player's hits meet a substitution log instead.
     * Aid: the pupil and their side can't hurt them. Returns whether the hit lands.
     */
    public static boolean hurt(MasterNinja master, DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (master.mode() == MasterNinja.Mode.AID) {
            Player pupil = master.modePlayer();
            return attacker == null || pupil == null || attacker != pupil && !BellTest.teammate(pupil, attacker);
        }
        if (master.mode() == MasterNinja.Mode.BOSS && com.noirm.orochimaru.Orochimaru.is(master)
                && !com.noirm.orochimaru.OrochimaruBoss.hurt(master, source, amount)) {
            return false; // shed skin, the true form, his concession
        }
        MasterDefinition def = master.definition();
        if (attacker instanceof Player && Apprentices.isCanon(def) && master.level() instanceof ServerLevel level) {
            long now = level.getGameTime();
            long last = master.getPersistentData().getLong("NoirmLastEvasion");
            if (now - last >= EVASION_COOLDOWN && master.getRandom().nextFloat() < def.apprentice().boss().evasion()) {
                master.getPersistentData().putLong("NoirmLastEvasion", now);
                substitute(level, master, attacker);
                return false;
            }
        }
        return true;
    }

    /** The substitution: a log where they stood, and they're behind you. */
    public static void substitute(ServerLevel level, MasterNinja master, Entity attacker) {
        Vec3 was = master.position();
        level.sendParticles(ParticleTypes.POOF, was.x, was.y + 1, was.z, 16, 0.3, 0.5, 0.3, 0.02);
        ItemEntity log = new ItemEntity(level, was.x, was.y + 0.5, was.z, new ItemStack(Items.OAK_LOG));
        log.setPickUpDelay(40);
        log.lifespan = 100;
        level.addFreshEntity(log);
        Vec3 behind = attacker.position().subtract(attacker.getLookAngle().multiply(1, 0, 1).normalize().scale(2.0));
        if (level.noCollision(master, master.getBoundingBox().move(behind.subtract(was)))) {
            master.teleportTo(behind.x, behind.y, behind.z);
        }
        level.playSound(null, was.x, was.y, was.z, SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.HOSTILE, 1f, 1.6f);
    }

    // ================================================================ death and the grudge

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof MasterNinja master) || master.level().isClientSide()) {
            return;
        }
        MasterDefinition def = master.definition();
        ResourceLocation id = master.masterId();
        if (!Apprentices.isCanon(def) || id == null || master.getServer() == null) {
            return;
        }
        Apprenticeship.Boss boss = def.apprentice().boss();
        long today = Apprentices.day(master.level());
        MasterWorld.of(master.getServer()).kill(id, today + boss.returnDays());
        if (event.getSource().getEntity() instanceof Player killer) {
            ShinobiData data = ShinobiCapability.get(killer).orElse(null);
            if (data != null) {
                ApprenticeRecord rec = Apprentices.record(data, id);
                rec.grudgeUntil = today + boss.returnDays() + boss.grudgeDays();
                rec.clearHomework();
                data.markDirty();
            }
            killer.sendSystemMessage(Component.translatable("message.noirm.master.killed", master.getDisplayName(), boss.returnDays())
                    .withStyle(ChatFormatting.DARK_RED));
        }
    }

    // ================================================================ aid

    /**
     * {@code pupil} is in trouble ({@code why}: "downed", "ambush", "war"): one of their masters may come. Returns
     * the master who came, or null.
     */
    public static MasterNinja comeToAid(ServerPlayer pupil, String why) {
        ShinobiData data = ShinobiCapability.get(pupil).orElse(null);
        if (data == null || pupil.getServer() == null || data.masters().apprentices().isEmpty()) {
            return null;
        }
        MasterWorld world = MasterWorld.of(pupil.getServer());
        long today = Apprentices.day(pupil.level());
        long now = pupil.level().getGameTime();
        for (var entry : data.masters().apprentices().entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
            MasterDefinition def = id == null ? null : MasterData.get(id);
            ApprenticeRecord rec = entry.getValue();
            if (!Apprentices.isCanon(def) || rec.grudgeUntil > today || world.isDead(id, today) || now - world.lastHelp(id) < AID_COOLDOWN
                    || !data.masters().passed(id.toString())) {
                continue;
            }
            float chance = def.apprentice().help() * AID_TIER_SCALE[Apprentices.tier(rec.bond)] * NoirmConfig.f(NoirmConfig.MASTER_AID_CHANCE);
            boolean comes = forceAid >= 0 ? forceAid > 0 && chance > 0 : pupil.getRandom().nextFloat() < chance;
            if (!comes) {
                continue;
            }
            MasterNinja master = MasterRoaming.bodyOrSpawn(pupil.serverLevel(), id, pupil.position().add(
                    Vec3.directionFromRotation(0, pupil.getYRot() + 180).scale(3)), pupil.getYRot());
            if (master == null || master.mode() == MasterNinja.Mode.BOSS) {
                continue;
            }
            if (master.isSparring()) {
                master.endSpar(false, "message.noirm.master.called_off");
            }
            master.setMode(MasterNinja.Mode.AID, pupil, now + AID_TICKS);
            master.applyBossStrength(def.apprentice().boss()); // the real master, not the teacher holding back
            world.helped(id, now);
            pupil.serverLevel().sendParticles(ParticleTypes.POOF, master.getX(), master.getY() + 1, master.getZ(), 20, 0.4, 0.6, 0.4, 0.02);
            Apprentices.say(pupil, id, Component.translatable("master.noirm." + id.getPath() + ".aid." + why));
            return master;
        }
        return null;
    }

    private static void tickAid(MasterNinja master) {
        Player pupil = master.modePlayer();
        if (pupil == null || !pupil.isAlive() || pupil.isRemoved() || pupil.level() != master.level()
                || master.level().getGameTime() > master.modeUntil() || pupil.distanceTo(master) > 64) {
            leaveAfterAid(master);
            return;
        }
        if (master.tickCount % 10 != 0) {
            return;
        }
        LivingEntity enemy = enemyOf(master, pupil);
        if (enemy != null) {
            master.setTarget(enemy);
            return;
        }
        master.setTarget(null);
        if (pupil instanceof ServerPlayer sp && Downed.isDowned(sp)) {
            if (master.distanceTo(pupil) > 2.5) {
                master.getNavigation().moveTo(pupil, 1.2);
            } else {
                Downed.revive(sp, Component.translatable("downed.noirm.revived_by", master.getDisplayName()));
                Apprentices.say(pupil, master.masterId(), Component.translatable("master.noirm." + master.masterId().getPath() + ".aid.revived"));
                leaveAfterAid(master);
            }
        } else if (master.distanceTo(pupil) > 6) {
            master.getNavigation().moveTo(pupil, 1.1);
        }
    }

    /** Whoever is after the pupil: a mob or ninja targeting them, or what last hurt them, near them. */
    static LivingEntity enemyOf(MasterNinja master, Player pupil) {
        LivingEntity lastHurt = pupil.getLastHurtByMob();
        if (lastHurt != null && lastHurt.isAlive() && lastHurt != master && !BellTest.teammate(pupil, lastHurt)
                && !(lastHurt instanceof MasterNinja) && lastHurt.distanceTo(pupil) <= AID_RANGE) {
            return lastHurt;
        }
        List<Mob> hunters = master.level().getEntitiesOfClass(Mob.class, pupil.getBoundingBox().inflate(AID_RANGE),
                m -> m.isAlive() && m != master && m.getTarget() == pupil && !BellTest.teammate(pupil, m) && !(m instanceof MasterNinja));
        return hunters.stream().min(Comparator.comparingDouble(m -> m.distanceToSqr(pupil))).orElse(null);
    }

    /** The help is over: a puff of smoke and they're gone (back to their routine). */
    public static void leaveAfterAid(MasterNinja master) {
        if (master.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.POOF, master.getX(), master.getY() + 1, master.getZ(), 20, 0.4, 0.6, 0.4, 0.02);
        }
        MasterRoaming.leave(master);
    }

    /** Spawns (or moves) the canon master {@code id} next to {@code at}; used by aid and tests. */
    static MasterNinja spawnAt(ServerLevel level, ResourceLocation id, Vec3 at, float yaw) {
        MasterNinja master = NoirmEntities.MASTER.get().create(level);
        if (master == null || MasterData.get(id) == null) {
            return null;
        }
        master.moveTo(at.x, at.y, at.z, yaw, 0f);
        master.finalizeSpawn(level, level.getCurrentDifficultyAt(master.blockPosition()), MobSpawnType.EVENT, null, null);
        master.setMaster(id);
        master.setRoaming(true);
        level.addFreshEntity(master);
        return master;
    }
}
