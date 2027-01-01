package com.noirm.downed;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import net.minecraft.ChatFormatting;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The downed system (docs/WAVE_WORLD.md, Part A): at 0 health a player <b>collapses</b> instead of dying. They
 * crawl (slowed, can't attack), a bleed-out timer runs, and then one of three things happens:
 * <ul>
 *   <li><b>executed:</b> an enemy that wants them stands over them, unhurt, for {@code downed.executeTicks}
 *       (hitting it, or driving it off, interrupts the finisher);</li>
 *   <li><b>saved:</b> a friend stays beside them for {@code downed.reviveTicks}: a crew mate or the hound (they
 *       come running), a village resident, a neutral wild ninja, or another player sneaking. Or they get
 *       themselves up: sneaking with Resolve to spend, chakra for a medical jutsu, the Uzumaki's vitality, or by
 *       swallowing a pill;</li>
 *   <li><b>bled out:</b> nobody came in time: a normal death.</li>
 * </ul>
 * Back up, they're <b>wounded</b> for a few minutes (weaker and slower); downed again while wounded is death.
 * Server side, in memory (logging out while downed is a death). Downed players lie prone (Forge's forced
 * swimming pose: the crawling hitbox), told to every client by {@link DownedPackets.Sync}; rescuers may carry
 * them off to safety first ({@link Carry}, docs/WAVE_DOWNED_POLISH.md).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Downed {
    /** Saved on the player: wounded until this game time. */
    public static final String WOUNDED_TAG = "noirm_wounded_until";
    public static final double EXECUTE_REACH = 2.5;
    public static final double HELP_REACH = 3.0;
    /** Friends this close come running. */
    public static final double CALL_RANGE = 24;
    /** Health on getting up (share of max), at least {@link #MIN_REVIVE_HEALTH}. */
    public static final float REVIVE_HEALTH = 0.3f;
    public static final float MIN_REVIVE_HEALTH = 4f;
    /** Self-revive costs. */
    public static final float RESOLVE_COST = 50f;
    public static final float MEDICAL_CHAKRA = 25f;

    /** One downed player. */
    public static final class State {
        public final long since;
        public int execute;
        public UUID executor;
        public int revive;
        public int self;
        /** Ticks bled so far (the clock stands still while carried). */
        public int bled;
        boolean warned;

        State(long since) {
            this.since = since;
        }
    }

    private static final Map<UUID, State> DOWNED = new HashMap<>();
    /** Players whose next death goes through (a finisher, a bleed-out). */
    private static final Set<UUID> ALLOW = new HashSet<>();
    /** The game tests turn the system on for themselves (it's off on the test server otherwise). */
    public static boolean testing;

    private Downed() {}

    public static boolean isDowned(Player player) {
        return DOWNED.containsKey(player.getUUID());
    }

    public static State state(Player player) {
        return DOWNED.get(player.getUUID());
    }

    public static boolean isWounded(Player player) {
        return player.level().getGameTime() < player.getPersistentData().getLong(WOUNDED_TAG);
    }

    static boolean active(ServerPlayer player) {
        if (!NoirmConfig.DOWNED_ENABLED.get() || player.isCreative() || player.isSpectator()
                || player instanceof net.minecraftforge.common.util.FakePlayer) {
            return false;
        }
        return testing || !com.noirm.gametest.TestWorld.isTestServer(player.getServer());
    }

    // ------------------------------------------------------------ going down

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }
        if (ALLOW.remove(player.getUUID()) || isDowned(player)) {
            // The finisher, a bleed-out, or /kill while down: a real death. Stand the body up for every client, or
            // they would keep the respawned body (same entity id) forced prone.
            if (DOWNED.remove(player.getUUID()) != null) {
                setProne(player, false);
            }
            return;
        }
        if (com.noirm.dojutsu.Izanagi.isDreaming(player) || com.noirm.dojutsu.Glimpse.isSeeing(player)) {
            return; // nobody collapses in a dream: this death is undone where it is dreamt
        }
        DamageSource source = event.getSource();
        if (com.noirm.rinnegan.SageGift.saves(player, source)) {
            event.setCanceled(true); // somebody else was waiting for this
            return;
        }
        if (!active(player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || isWounded(player)) {
            return; // /kill, the void, or down twice: a normal death
        }
        event.setCanceled(true);
        if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity victor && victor != player) {
            com.noirm.dojutsu.TomoeMoments.lost(player, victor);
        }
        if (com.noirm.clanlife.Arrests.seized(player)) {
            return; // the cell, not the grave
        }
        goDown(player);
    }

    /** {@code player} collapses (tests and the death hook). */
    public static void goDown(ServerPlayer player) {
        com.noirm.talk.FightEye.ended(player, false);
        player.setHealth(1f);
        player.invulnerableTime = 20;
        DOWNED.put(player.getUUID(), new State(player.level().getGameTime()));
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1f, 0.6f);
        player.sendSystemMessage(Component.translatable("downed.noirm.down").withStyle(ChatFormatting.RED));
        setProne(player, true);
        crawl(player);
        com.noirm.master.MasterBoss.comeToAid(player, "downed"); // a master may come for their downed pupil
    }

    /** Lying prone (the crawling hitbox) or back on their feet; every client that sees them is told. */
    static void setProne(ServerPlayer player, boolean prone) {
        player.setForcedPose(prone ? net.minecraft.world.entity.Pose.SWIMMING : null);
        player.setPose(prone ? net.minecraft.world.entity.Pose.SWIMMING : net.minecraft.world.entity.Pose.STANDING);
        com.noirm.network.NoirmNetwork.sendToTrackingAndSelf(player, new DownedPackets.Sync(player.getId(), prone));
    }

    /** Whether {@code player} lies downed, on either side (the forced pose is set on the server and the clients). */
    public static boolean looksDowned(Player player) {
        return player.getForcedPose() == net.minecraft.world.entity.Pose.SWIMMING;
    }

    private static void crawl(ServerPlayer player) {
        // (Crawling is already slow: the prone pose moves at sneak speed; a little more on top.)
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 30, 3, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.JUMP, 30, 128, false, false)); // (a huge amplifier wraps round: no jumping)
    }

    /** Downed players take no more damage (only the finisher kills them). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttacked(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isDowned(player) && !ALLOW.contains(player.getUUID())) {
            event.setCanceled(true);
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && isDowned(attacker)) {
            event.setCanceled(true); // and can't fight
        }
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isDowned(player)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------ every few ticks

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 5 != 0) {
            return;
        }
        State state = DOWNED.get(player.getUUID());
        if (state != null) {
            tick(player, state, 5);
        }
    }

    /** One step of {@code ticks} for a downed {@code player} (public for tests). */
    public static void tick(ServerPlayer player, State state, int ticks) {
        if (!player.isAlive()) {
            DOWNED.remove(player.getUUID());
            setProne(player, false);
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        crawl(player);
        if (Carry.isCarried(player)) {
            return; // on someone's shoulders: the clock stops, Carry takes them to safety
        }
        state.bled += ticks;
        int bleed = NoirmConfig.DOWNED_BLEED_SECONDS.get() * 20;
        long left = bleed - state.bled;
        if (left <= 0) {
            die(player, null, "downed.noirm.bled_out");
            return;
        }
        // An enemy over you: the finisher, interrupted when it's hurt or leaves.
        Mob executor = executor(player);
        if (executor != null) {
            if (executor.getUUID().equals(state.executor) && executor.hurtTime == 0) {
                state.execute += ticks;
            } else {
                state.executor = executor.getUUID();
                state.execute = executor.hurtTime == 0 ? ticks : 0;
                player.displayClientMessage(Component.translatable("downed.noirm.executing", executor.getDisplayName()).withStyle(ChatFormatting.DARK_RED), false);
            }
            executor.getNavigation().stop();
            executor.getLookControl().setLookAt(player);
            state.revive = 0;
            if (state.execute >= NoirmConfig.DOWNED_EXECUTE_TICKS.get()) {
                die(player, executor, "downed.noirm.executed");
                return;
            }
        } else {
            state.execute = 0;
            state.executor = null;
            // A friend beside you gets you up (or, with enemies near, carries you off first).
            LivingEntity helper = helper(player);
            if (helper != null && !(helper instanceof Player) && Carry.canCarry(helper)
                    && !Carry.threats(player, helper, Carry.SAFE_RADIUS).isEmpty() && Carry.pickUp(helper, player)) {
                state.revive = 0;
                return;
            }
            state.revive = helper != null ? state.revive + ticks : 0;
            if (helper != null && state.revive >= NoirmConfig.DOWNED_REVIVE_TICKS.get()) {
                revive(player, Component.translatable("downed.noirm.saved", helper.getDisplayName()));
                return;
            }
            // Or you get yourself up.
            String way = player.isShiftKeyDown() ? selfRevive(player) : null;
            state.self = way != null ? state.self + ticks : 0;
            if (way != null && state.self >= NoirmConfig.DOWNED_REVIVE_TICKS.get()) {
                payForSelfRevive(player, way);
                revive(player, Component.translatable("downed.noirm.self." + way));
                return;
            }
        }
        if (now % 20 < ticks) {
            callFriends(player);
            String self = selfRevive(player);
            player.displayClientMessage(Component.translatable(self != null ? "downed.noirm.bar_self" : "downed.noirm.bar", left / 20)
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    /** The nearest enemy close enough to finish {@code player}: a mob that wants them. */
    static Mob executor(ServerPlayer player) {
        Mob best = null;
        double bestD = Double.MAX_VALUE;
        for (Mob m : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(EXECUTE_REACH), m -> m.isAlive() && m.getTarget() == player)) {
            double d = m.distanceToSqr(player);
            if (d < bestD) {
                bestD = d;
                best = m;
            }
        }
        return best;
    }

    /** A friend beside {@code player}: crew, hound, a resident, a neutral wild ninja, or a sneaking player. */
    static LivingEntity helper(ServerPlayer player) {
        List<LivingEntity> near = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(HELP_REACH),
                e -> e != player && e.isAlive());
        for (LivingEntity e : near) {
            if (friendly(player, e)) {
                return e;
            }
        }
        return null;
    }

    static boolean friendly(ServerPlayer player, LivingEntity e) {
        if (e instanceof Player p) {
            return p.isShiftKeyDown() && !p.isSpectator() && !(p instanceof ServerPlayer sp && isDowned(sp));
        }
        if (e instanceof Mob mob && mob.getTarget() == player) {
            return false;
        }
        if (e instanceof SparringNinja ninja) {
            if (com.noirm.ally.Crew.sameSide(player, ninja) || ninja.isResident()) {
                return true;
            }
            var member = com.noirm.world.wild.WildNinjas.member(ninja);
            return member != null && !member.hostile && !com.noirm.world.hunt.HunterSquads.isHuntNinja(ninja)
                    && com.noirm.world.event.WorldEvents.soldierWouldAttack(ninja, player) != Boolean.TRUE;
        }
        return e instanceof com.noirm.hound.NinjaHound && com.noirm.ally.Crew.sameSide(player, e);
    }

    /** Crew mates, your hound and village people nearby come running. */
    static void callFriends(ServerPlayer player) {
        for (Mob m : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(CALL_RANGE),
                m -> m.isAlive() && m.getTarget() == null && m.distanceToSqr(player) > 4)) {
            boolean ours = (m instanceof SparringNinja || m instanceof com.noirm.hound.NinjaHound) && com.noirm.ally.Crew.sameSide(player, m);
            boolean resident = m instanceof SparringNinja n && n.isResident();
            if (ours || resident) {
                m.getNavigation().moveTo(player, 1.2);
            }
        }
    }

    /** How {@code player} could get up alone ("resolve", "medical", "vitality"), or null. */
    public static String selfRevive(ServerPlayer player) {
        ShinobiData d = ShinobiCapability.get(player).orElse(null);
        if (d == null) {
            return null;
        }
        if (Perks.get(player, Perk.HEALTH_REGEN) > 0f || "uzumaki".equals(d.identity().clanId())) {
            return "vitality";
        }
        if (d.getChakra() >= MEDICAL_CHAKRA && knowsMedical(d)) {
            return "medical";
        }
        if (d.awakening().resolve() >= RESOLVE_COST) {
            return "resolve";
        }
        return null;
    }

    private static boolean knowsMedical(ShinobiData d) {
        for (ResourceLocation id : d.jutsu().known()) {
            JutsuDefinition def = JutsuData.get(id);
            if (id.getPath().startsWith("medical/") || def != null && Perks.MEDICAL_BEHAVIORS.contains(def.behavior())) {
                return true;
            }
        }
        return false;
    }

    private static void payForSelfRevive(ServerPlayer player, String way) {
        ShinobiCapability.get(player).ifPresent(d -> {
            if ("medical".equals(way)) {
                d.setChakra(d.getChakra() - MEDICAL_CHAKRA);
            } else if ("resolve".equals(way)) {
                d.awakening().setResolve(d.awakening().resolve() - RESOLVE_COST);
                d.markPowersDirty();
            }
            d.markDirty();
        });
    }

    /** A pill swallowed while downed gets you up. */
    @SubscribeEvent
    public static void onItemUsed(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() instanceof ServerPlayer player && isDowned(player) && event.getItem().getItem() instanceof com.noirm.pills.PillItem) {
            revive(player, Component.translatable("downed.noirm.self.pill"));
        }
    }

    /** {@code player} gets up, wounded. */
    public static void revive(ServerPlayer player, Component how) {
        if (DOWNED.remove(player.getUUID()) == null) {
            return;
        }
        Carry.Carrying carried = Carry.ofBody(player);
        if (carried != null) {
            Carry.drop(carried, player.serverLevel(), false);
        }
        setProne(player, false);
        player.setHealth(Math.max(MIN_REVIVE_HEALTH, player.getMaxHealth() * REVIVE_HEALTH));
        int wounded = NoirmConfig.DOWNED_WOUNDED_MINUTES.get() * 1200;
        player.removeEffect(MobEffects.JUMP);
        player.removeEffect(MobEffects.DIG_SLOWDOWN);
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        player.removeEffect(MobEffects.WEAKNESS);
        if (wounded > 0) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, wounded, 0));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, wounded, 0));
        }
        player.getPersistentData().putLong(WOUNDED_TAG, player.level().getGameTime() + wounded);
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 0.8f);
        player.sendSystemMessage(how.copy().withStyle(ChatFormatting.GREEN));
    }

    /** The end: executed by {@code killer}, or bled out (null). */
    static void die(ServerPlayer player, LivingEntity killer, String message) {
        player.sendSystemMessage(Component.translatable(message, killer == null ? Component.empty() : killer.getDisplayName()).withStyle(ChatFormatting.DARK_RED));
        ALLOW.add(player.getUUID());
        player.invulnerableTime = 0;
        // blow: the finishing blow on a downed player, credited to its killer
        DamageSource source = killer != null ? player.damageSources().mobAttack(killer) : player.damageSources().generic();
        player.hurt(source, Float.MAX_VALUE);
        if (player.isAlive()) {
            player.kill(); // (something blocked it: be sure)
        }
        ALLOW.remove(player.getUUID());
        DOWNED.remove(player.getUUID());
        setProne(player, false);
    }

    /** Someone starts seeing a downed player: they're told it lies prone. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && isDowned(target) && event.getEntity() instanceof ServerPlayer viewer) {
            com.noirm.network.NoirmNetwork.sendToPlayer(viewer, new DownedPackets.Sync(target.getId(), true));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isDowned(player)) {
            die(player, null, "downed.noirm.bled_out"); // no escaping by logging out
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        DOWNED.clear();
        ALLOW.clear();
    }

    // ------------------------------------------------------------ enemy ninjas: execute, spare, recruit

    /**
     * A ninja who yielded to {@code player} is their downed enemy: hitting it again <b>executes</b> it
     * ({@code SparringNinja.hurt} calls this), sneak + use <b>spares</b> it (it flees), plain use
     * <b>recruits</b> it (the crew's way, as before).
     */
    public static boolean executes(SparringNinja ninja, DamageSource source) {
        return ninja.isYielded() && source.getEntity() instanceof Player p && p.getUUID().equals(ninja.yieldedTo());
    }

    /** A downed ninja crawls away from the one who beat it, slowly. */
    public static final double CRAWL_SPEED = 0.35;
    /** It crawls while its victor is this close, to a spot this far off. */
    public static final double CRAWL_FROM = 6;

    /**
     * Every tick of a yielded (downed) {@code ninja}: it crawls slowly away from its victor, and calls its nearest
     * group mate, who picks it up and carries it off ({@link Carry}).
     */
    public static void tickYielded(SparringNinja ninja) {
        if (!(ninja.level() instanceof ServerLevel level) || Carry.isCarried(ninja)) {
            return;
        }
        if (ninja.tickCount % 10 != 0) {
            return;
        }
        Player victor = ninja.yieldedTo() == null ? null : level.getPlayerByUUID(ninja.yieldedTo());
        if (victor != null && victor.distanceToSqr(ninja) < CRAWL_FROM * CRAWL_FROM) {
            net.minecraft.world.phys.Vec3 away = net.minecraft.world.entity.ai.util.LandRandomPos.getPosAway(ninja, 5, 2, victor.position());
            if (away != null) {
                ninja.getNavigation().moveTo(away.x, away.y, away.z, CRAWL_SPEED);
            }
        } else {
            ninja.getNavigation().stop();
        }
        SparringNinja mate = null;
        double best = CALL_RANGE * CALL_RANGE;
        for (SparringNinja other : com.noirm.world.wild.WildNinjas.groupOf(ninja)) {
            double d = other.distanceToSqr(ninja);
            if (other != ninja && d < best && Carry.canCarry(other)) {
                best = d;
                mate = other;
            }
        }
        if (mate == null) {
            return;
        }
        if (best <= HELP_REACH * HELP_REACH) {
            Carry.pickUp(mate, ninja);
        } else {
            mate.setTarget(null);
            mate.getNavigation().moveTo(ninja, 1.2);
        }
    }

    /** Spares a yielded {@code ninja}: it leaves in a puff of smoke. */
    public static void spare(Player player, SparringNinja ninja) {
        if (ninja.level() instanceof ServerLevel level) {
            com.noirm.vfx.Vfx.burst(level, com.noirm.vfx.Vfx.smoke(0xE8E8E8, 0.9f, 22), ninja.position().add(0, 1, 0), 10, 0.4, 0.03);
        }
        player.displayClientMessage(Component.translatable("downed.noirm.spared", ninja.getDisplayName()).withStyle(ChatFormatting.GRAY), true);
        com.noirm.chakra.ChakraEvents.shift(player, com.noirm.chakra.ChakraEvents.SPARE); // mercy brightens your chakra (wave 5)
        com.noirm.heart.Heart.spared(player);
        com.noirm.world.wild.WildNinjas.forget(ninja);
        ninja.discard();
    }
}
