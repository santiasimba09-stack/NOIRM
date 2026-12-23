package com.noirm.master;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.chakra.WaterWalking;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.training.ChakraDrills;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Where the world feeds the apprenticeship ({@link Apprentices}): drills on our existing controls (tree climbing,
 * water walking, sprinting), kills, jutsu casts, homework (clean hits, guards, dodges), the master's spar counts,
 * fighting beside a master, and Kakashi's Team Tactics perk.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ApprenticeEvents {
    /** Drill progress is counted every this many ticks (in seconds of practice). */
    public static final int DRILL_TICKS = 10;
    /** A master within this many blocks of a kill counts as fighting beside you. */
    public static final double BESIDE_RANGE = 24;

    /** Who last hit what (for Team Tactics): victim → (attacker side, game time). */
    private static final Map<LivingEntity, long[]> lastHitBy = new WeakHashMap<>();
    private static final Map<LivingEntity, UUID> lastHitter = new WeakHashMap<>();

    private ApprenticeEvents() {}

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase != TickEvent.Phase.END || player.level().isClientSide() || player.tickCount % DRILL_TICKS != 0) {
            return;
        }
        var data = ShinobiCapability.get(player).orElse(null);
        if (data == null || data.masters().apprentices().isEmpty() && data.masters().trials().isEmpty()) {
            return; // no apprenticeship and no lesson trial running
        }
        float seconds = DRILL_TICKS / 20f;
        if (ChakraDrills.climbing(player)) {
            Apprentices.progress(player, "tree_climb", seconds);
        }
        if (WaterWalking.isOnSurface(player)) {
            Apprentices.progress(player, "water_walk", seconds);
        }
        if (player.isSprinting() && player.onGround()) {
            Apprentices.progress(player, "sprint", seconds);
        }
        if (player.isShiftKeyDown() && player.getDeltaMovement().horizontalDistanceSqr() < 0.0025
                && player.getMainHandItem().is(net.minecraft.tags.ItemTags.LEAVES)) {
            Apprentices.progress(player, "leaf", seconds);
        }
        if (player.tickCount % 100 == 0) {
            Apprentices.tick(player, data);
            LessonTrials.tick(player, data);
        }
    }

    /** From {@code JutsuCaster} when a jutsu goes off. */
    public static void onJutsuCast(LivingEntity caster, ResourceLocation id) {
        if (!(caster instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        Apprentices.progress(player, "jutsu:" + id, 1f);
        Apprentices.progress(player, "jutsu", 1f);
        Apprentices.homework(player, "jutsu");
        for (MasterNinja master : player.level().getEntitiesOfClass(MasterNinja.class, player.getBoundingBox().inflate(MasterNinja.SPAR_LEASH),
                m -> m.sparPartner() == player)) {
            master.countJutsu();
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        Entity killer = event.getSource().getEntity();
        if (victim.level().isClientSide() || victim instanceof MasterNinja || killer == null) {
            return;
        }
        Player player = killer instanceof Player p ? p : null;
        if (player == null && killer instanceof LivingEntity ally) {
            UUID side = Crew.sideOf(ally);
            Player owner = side == null ? null : victim.level().getPlayerByUUID(side);
            if (owner != null && owner != ally) {
                Apprentices.progress(owner, "crew_kill", 1f);
            }
            return;
        }
        if (player == null) {
            return;
        }
        boolean hostile = victim instanceof Enemy || victim instanceof SparringNinja;
        if (hostile) {
            Apprentices.progress(player, "kill", 1f);
        }
        if (hostile && ShinobiCapability.get(player).map(d -> d.eyes().isCovered()).orElse(false)) {
            Apprentices.progress(player, "kill_covered", 1f); // without the borrowed eye
        }
        if (victim instanceof SparringNinja) {
            Apprentices.progress(player, "kill_ninja", 1f);
        }
        if (hostile) {
            var data = ShinobiCapability.get(player).orElse(null);
            for (MasterNinja master : player.level().getEntitiesOfClass(MasterNinja.class, player.getBoundingBox().inflate(BESIDE_RANGE),
                    m -> m.mode() == MasterNinja.Mode.AID && m.modePlayer() == player)) {
                if (data != null && master.masterId() != null) {
                    Apprentices.addBond(player, data, master.masterId(), Apprentices.FIGHT_BOND); // fighting beside them
                }
            }
        }
    }

    /** Homework and the spar's counts: guards and dodges against attacks on a player. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttacked(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide() || event.getSource().getEntity() == null) {
            return;
        }
        CombatState state = CombatStates.getIfPresent(player);
        if (state == null) {
            return;
        }
        CombatSystem.Outcome outcome = CombatSystem.classify(player, state, event.getSource().getEntity());
        if (outcome == CombatSystem.Outcome.GUARDED || outcome == CombatSystem.Outcome.PARRIED) {
            Apprentices.homework(player, "guards");
            if (event.getSource().getEntity() instanceof MasterNinja master && master.sparPartner() == player) {
                master.countGuard();
            }
        } else if (outcome == CombatSystem.Outcome.DODGED) {
            Apprentices.homework(player, "dodges");
        }
    }

    /** Clean hits for homework, and Team Tactics. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        Entity source = event.getSource().getEntity();
        if (victim.level().isClientSide() || !(source instanceof LivingEntity attacker)) {
            return;
        }
        if (attacker instanceof Player player && !(victim instanceof MasterNinja) && event.getSource().getDirectEntity() == player) {
            Apprentices.homework(player, "hits");
        }
        UUID side = Crew.sideOf(attacker);
        if (side == null) {
            return;
        }
        long now = victim.level().getGameTime();
        long[] last = lastHitBy.get(victim);
        UUID lastSide = lastHitter.get(victim);
        // Team Tactics: the other half of the team hit this within the window.
        if (last != null && side.equals(lastSide) && now - last[0] <= MasterPerks.TEAM_WINDOW && last[1] != attacker.getId()) {
            Player owner = victim.level().getPlayerByUUID(side);
            if (owner != null && MasterPerks.has(owner, MasterPerks.TEAM_TACTICS)) {
                event.setAmount(event.getAmount() * (attacker == owner ? MasterPerks.TEAM_OWN_BONUS : MasterPerks.TEAM_ALLY_BONUS));
            }
        }
        lastHitBy.put(victim, new long[] {now, attacker.getId()});
        lastHitter.put(victim, side);
    }
}
