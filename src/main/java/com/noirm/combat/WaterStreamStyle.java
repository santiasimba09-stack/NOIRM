package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterPerks;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Silver Fang's Water Stream Rock Smashing Fist (docs/COMBAT_DESIGN.md "Water Stream"), the second of the five flow
 * styles. Open hands that turn a blow aside like water round a rock, then a flood of palms:
 * <ul>
 *   <li><b>Redirect</b>: every parry. The attacker stumbles on past, you turn side-on into <b>Eddy</b>, and the counter
 *       stance answers at once with the Redirect Palm (identity {@code guard.type: counter}). Guarding in Still Water
 *       widens the window {@value #ARMED_PARRY_BONUS} ticks; perception widens it more (up to
 *       {@value #PERCEPTION_PARRY_MAX}). A <b>perfect</b> Redirect (guard raised in the last {@value #PERFECT_TICKS}
 *       ticks, or a just-frame parry) also turns an NPC's back to you and rocks its balance.</li>
 *   <li><b>Flow</b> (0-100): +{@value #FLOW_REDIRECT} per Redirect (+{@value #FLOW_ARMED} from Still Water,
 *       +{@value #FLOW_PERFECT} if perfect), +{@value #FLOW_STILL} a second standing ready in Still Water during a
 *       fight. Rock Smash costs {@value #ROCK_SMASH_COST}. At 100, with Silver Fang's third lesson, the next finisher
 *       is the Rock Smashing Fist itself: twelve palms, and the last breaks their balance outright and carries them
 *       about 15 blocks. The bar empties.</li>
 *   <li><b>Many palms</b>: Flowing Palms (5), Rock Smash (12) and the ultimate (12) hit once per beat of their active
 *       frames ({@link MoveFlow#palms()}, CombatSystem.palmBeat).</li>
 *   <li><b>Stone in the Stream</b> (Silver Fang's first lesson): for {@value #STONE_TICKS} ticks the next jab you face
 *       slips off you as if parried (a Redirect, without the counter).</li>
 *   <li><b>Projectiles</b>: a guard raised in the window turns a kunai or an arrow back at its thrower; a later guard
 *       sends it glancing aside.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class WaterStreamStyle {
    public static final ResourceLocation STYLE = Noirm.id("water_stream");
    /** Silver-blue: the trail, the Redirect, the full bar. */
    public static final Vfx.Palette PALETTE = new Vfx.Palette(0xFFFFFF, 0x9FC8E8, 0x1A3A5A, 0xE8F6FF);

    public static final String STILL = "still", STREAM = "stream", TORRENT = "torrent", EDDY = "eddy";
    public static final ResourceLocation RIPPLE_PALM = move("ripple_palm"), STONE = move("stone_in_stream"),
            RIVER_TURN = move("river_turn"), TORRENT_PALM = move("torrent_palm"), ROCK_SMASH = move("rock_smash"),
            CRASHING_CURRENT = move("crashing_current"), ULTIMATE = move("rock_smashing_fist"), COUNTER = move("redirect_palm");

    /** Silver Fang's three lessons (masters/silver_fang.json), in order. */
    public static final String PERK_STONE = "water_stream_stone", PERK_ROCK_SMASH = "water_stream_rock_smash",
            PERK_ULTIMATE = "water_stream_ultimate";
    /** The drill events his lessons count ({@link Apprentices#progress}). */
    public static final String EVENT_REDIRECT = "redirect", EVENT_PERFECT = "redirect_perfect", EVENT_STILL = "still_water";

    public static final float FLOW_MAX = 100f, FLOW_REDIRECT = 20f, FLOW_ARMED = 10f, FLOW_PERFECT = 10f, FLOW_STILL = 3f;
    /** A projectile turned back is half a Redirect. */
    public static final float FLOW_PROJECTILE = 10f;
    public static final float ROCK_SMASH_COST = 50f;
    /** A guard raised this many ticks before the blow lands is a perfect Redirect (one more against a slowed attacker). */
    public static final int PERFECT_TICKS = 2;
    /** Extra parry window when the guard goes up in Still Water, and the most perception adds. */
    public static final int ARMED_PARRY_BONUS = 2, PERCEPTION_PARRY_MAX = 3;
    /** The Redirect: the attacker stumbles on along their own line this fast, and this much to the side. */
    public static final double STUMBLE = 0.55, STUMBLE_SIDE = 0.3;
    /** A perfect Redirect rocks the attacker's balance this much and turns an NPC this far (degrees). */
    public static final float PERFECT_POSTURE = 20f, PERFECT_TURN = 150f;
    public static final int STONE_TICKS = 20;
    /** Moves thrown from Eddy (and the counter) hit this much harder: the attacker's back is half turned. */
    public static final float EDDY_DAMAGE = 1.10f;
    /** A projectile that glances off a late guard keeps this share of its speed. */
    public static final double PROJECTILE_GLANCE = 0.45;
    /** The ultimate's last palm: horizontal speed and lift (about 15 blocks) and the posture it deals (a sure break). */
    public static final double ULTIMATE_PUSH = 1.8, ULTIMATE_LIFT = 0.4;
    public static final float ULTIMATE_POSTURE = 1000f;
    /** A fight with this much Flow in the bar lasts this long after the last blow (the bar isn't lost to a short pause). */
    public static final float FLOW_KEEP = 50f;
    public static final long FLOW_KEEP_TICKS = 600L;

    private WaterStreamStyle() {}

    static ResourceLocation move(String name) {
        return Noirm.id("water_stream/" + name);
    }

    /** Water Stream's part of a fight. */
    public static final class Fight {
        float flow;
        long stoneUntil;
        boolean fullAnnounced;

        public float flow() {
            return flow;
        }
    }

    /** Water Stream's hooks into the flow engine ({@link FlowSystem#HOOKS}). */
    public static final FlowHooks HOOKS = new FlowHooks() {
        @Override
        public float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
            return WaterStreamStyle.damageMultiplier(attacker, state, moveId);
        }

        @Override
        public float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId, LivingEntity target) {
            return WaterStreamStyle.damageMultiplier(attacker, state, moveId);
        }

        @Override
        public ResourceLocation deckOverride(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
            return WaterStreamStyle.deckOverride(entity, state, position, slot);
        }

        @Override
        public ResourceLocation finisherOverride(LivingEntity entity, CombatState state, FlowStyle.Position position) {
            return WaterStreamStyle.finisherOverride(entity, state, position);
        }

        @Override
        public int trailColour(LivingEntity entity, CombatState state, ResourceLocation moveId, int base) {
            return ULTIMATE.equals(moveId) || flow(state) >= FLOW_MAX ? 0xFFFFFF : base;
        }

        @Override
        public int modeStage(CombatState state) {
            return flow(state) >= FLOW_MAX ? 1 : 0;
        }

        @Override
        public float resource(CombatState state) {
            return flow(state);
        }

        @Override
        public boolean keepFightAlive(CombatState state, long quiet, long now) {
            return flow(state) >= FLOW_KEEP && quiet <= FLOW_KEEP_TICKS;
        }

        @Override
        public int parryBonus(LivingEntity defender, Entity attacker) {
            return WaterStreamStyle.parryBonus(defender, attacker);
        }

        @Override
        public int perfectWindow(LivingEntity defender, LivingEntity attacker) {
            return PERFECT_TICKS + (Perception.slowFactor(defender, attacker) >= 1.5f ? 1 : 0);
        }

        @Override
        public void onParried(LivingEntity defender, CombatState state, LivingEntity attacker, CombatState attackerState, boolean perfect) {
            redirect(defender, state, attacker, attackerState, perfect);
        }

        @Override
        public boolean slipsOff(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState) {
            return WaterStreamStyle.slipsOff(target, state, attacker, attackerState);
        }

        @Override
        public void onMoveStart(LivingEntity entity, CombatState state, ResourceLocation id, MoveFlow flow) {
            WaterStreamStyle.onMoveStart(entity, state, id);
        }

        @Override
        public void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
            WaterStreamStyle.onHitLanded(attacker, state, target, moveId, guarded);
        }

        @Override
        public void everyTick(LivingEntity entity, CombatState state, long now) {
            WaterStreamStyle.everyTick(entity, state, now);
        }
    };

    public static boolean isWaterStream(LivingEntity entity) {
        return STYLE.equals(CombatSystem.styleFor(entity));
    }

    /** Water Stream's part of this fight, made on first use. */
    public static Fight fight(CombatState state) {
        return state.fight().styleState(Fight.class, Fight::new);
    }

    /** The Flow in the bar (0 with no fight). */
    public static float flow(CombatState state) {
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        return f == null ? 0f : f.flow;
    }

    /** Sets the bar (tests, {@code /noirm flow}). */
    public static void setFlow(LivingEntity entity, float flow) {
        fight(CombatStates.get(entity)).flow = Mth.clamp(flow, 0f, FLOW_MAX);
    }

    /** A Silver Fang lesson: a player needs it; an NPC of the style (a master, a rival) has it. */
    public static boolean knows(LivingEntity entity, String perk) {
        return !(entity instanceof Player) || MasterPerks.has(entity, perk);
    }

    /** Whether the next finisher would be the Rock Smashing Fist: a full bar and the third lesson. */
    public static boolean ultimateReady(LivingEntity entity, CombatState state) {
        return flow(state) >= FLOW_MAX && knows(entity, PERK_ULTIMATE);
    }

    static void addFlow(LivingEntity entity, Fight f, float amount) {
        boolean wasFull = f.flow >= FLOW_MAX;
        f.flow = Math.min(FLOW_MAX, f.flow + amount);
        if (!wasFull && f.flow >= FLOW_MAX && !f.fullAnnounced) {
            f.fullAnnounced = true;
            if (entity instanceof Player player) {
                String key = knows(entity, PERK_ULTIMATE) ? "message.noirm.water_stream.full_ultimate" : "message.noirm.water_stream.full";
                player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.AQUA), true);
            }
            entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 1.0f, 0.8f);
        }
        if (f.flow < FLOW_MAX) {
            f.fullAnnounced = false;
        }
    }

    // ---------------------------------------------------------------- numbers

    public static float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
        if (!isWaterStream(attacker) || moveId == null) {
            return 1f;
        }
        if (COUNTER.equals(moveId)) {
            return EDDY_DAMAGE;
        }
        CombatMove move = CombatData.move(moveId);
        MoveFlow flow = move == null ? null : FlowSystem.flowFor(attacker, state, moveId, move);
        return flow != null && EDDY.equals(flow.from()) ? EDDY_DAMAGE : 1f;
    }

    /** Extra parry-window ticks: guarding from Still Water, and perception against a slower attacker. */
    static int parryBonus(LivingEntity defender, Entity attacker) {
        if (!isWaterStream(defender)) {
            return 0;
        }
        CombatState state = CombatStates.getIfPresent(defender);
        int bonus = state != null && armed(state) ? ARMED_PARRY_BONUS : 0;
        LivingEntity living = attacker instanceof LivingEntity l ? l
                : attacker instanceof Projectile p && p.getOwner() instanceof LivingEntity o ? o : null;
        if (living != null) {
            bonus += Math.min(PERCEPTION_PARRY_MAX, Math.round(3f * (Perception.slowFactor(defender, living) - 1f)));
        }
        return bonus;
    }

    /** Standing in Still Water (or no position yet: the style starts there). */
    static boolean armed(CombatState state) {
        return state.flowPosition == null || STILL.equals(state.flowPosition);
    }

    // ---------------------------------------------------------------- routing

    /** Rock Smash needs the second lesson and 50 Flow; Stone in the Stream the first. Without them: the plain jab. */
    public static ResourceLocation deckOverride(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
        FlowStyle flow = FlowSystem.flowOf(entity);
        ResourceLocation id = flow == null ? null : FlowSystem.deckMove(entity, flow, position, slot);
        if (ROCK_SMASH.equals(id) && !(knows(entity, PERK_ROCK_SMASH) && flow(state) >= ROCK_SMASH_COST)) {
            return TORRENT_PALM;
        }
        if (STONE.equals(id) && !knows(entity, PERK_STONE)) {
            return RIPPLE_PALM;
        }
        return null;
    }

    /**
     * The finisher: the Rock Smashing Fist from any position with a full bar and the third lesson; Torrent's
     * Riverbed only once Rock Smash is taught (Crashing Current before).
     */
    public static ResourceLocation finisherOverride(LivingEntity entity, CombatState state, FlowStyle.Position position) {
        if (!isWaterStream(entity)) {
            return null;
        }
        if (ultimateReady(entity, state)) {
            return ULTIMATE;
        }
        return TORRENT.equals(position.id()) && !knows(entity, PERK_ROCK_SMASH) ? CRASHING_CURRENT : null;
    }

    // ---------------------------------------------------------------- the Redirect

    /** A parry by a Water Stream fighter: the attacker flows on past, you turn into Eddy, and the bar fills. */
    public static void redirect(LivingEntity defender, CombatState state, LivingEntity attacker, CombatState attackerState, boolean perfect) {
        if (!isWaterStream(defender)) {
            return;
        }
        Fight f = fight(state);
        boolean armed = armed(state);
        addFlow(defender, f, FLOW_REDIRECT + (armed ? FLOW_ARMED : 0f) + (perfect ? FLOW_PERFECT : 0f));
        // the blow's own momentum carries them on along their line, a little to the side, out past you
        Vec3 line = Vec3.directionFromRotation(0, attacker.getYHeadRot());
        Vec3 side = new Vec3(-line.z, 0, line.x);
        Vec3 push = line.scale(STUMBLE).add(side.scale(STUMBLE_SIDE));
        attacker.setDeltaMovement(push.x, Math.max(attacker.getDeltaMovement().y, 0.05), push.z);
        attacker.hurtMarked = true;
        if (perfect) {
            CombatSystem.addPostureDamage(attacker, PERFECT_POSTURE);
            if (!(attacker instanceof Player)) {
                float yaw = attacker.getYRot() + PERFECT_TURN;
                attacker.setYRot(yaw);
                attacker.setYHeadRot(yaw);
                attacker.yBodyRot = yaw;
            }
            state.counterTicks = CombatSystem.COUNTER_TICKS;
        }
        state.flowPosition = EDDY;
        state.flowString = 0;
        if (defender.level() instanceof ServerLevel level) {
            Vec3 at = defender.position().add(0, 1.1, 0).add(Vec3.directionFromRotation(0, defender.getYHeadRot()).scale(0.6));
            Vfx.burst(level, Vfx.glow(PALETTE.mid(), PALETTE.edge(), 0.35f, 0.1f, 8), at, perfect ? 14 : 8, 0.3, 0.04);
            if (perfect) {
                Vfx.burst(level, Vfx.ring(PALETTE.accent(), 1.2f, 8), defender.position().add(0, 0.1, 0), 1, 0, 0);
            }
            level.playSound(null, defender.getX(), defender.getY(), defender.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.PLAYERS, 0.7f, perfect ? 1.9f : 1.5f);
        }
        if (defender instanceof Player player) {
            Apprentices.progress(player, EVENT_REDIRECT, 1f);
            if (perfect) {
                Apprentices.progress(player, EVENT_PERFECT, 1f);
                player.displayClientMessage(Component.translatable("message.noirm.water_stream.perfect").withStyle(ChatFormatting.AQUA), true);
            }
        }
    }

    /** Stone in the Stream: a jab you face slips off you while it lasts (one jab, then it's spent). */
    public static boolean slipsOff(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState) {
        if (!isWaterStream(target) || state.fight == null) {
            return false;
        }
        Fight f = state.fight.styleStateIfPresent(Fight.class);
        long now = target.level().getGameTime();
        if (f == null || now >= f.stoneUntil || !CombatSystem.isFacing(target, attacker) || attackerState == null
                || attackerState.move == null
                || FlowSystem.weight(attacker, attackerState, attackerState.moveId, attackerState.move) != MoveFlow.Weight.JAB) {
            return false;
        }
        f.stoneUntil = 0;
        if (target instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.water_stream.stone").withStyle(ChatFormatting.AQUA), true);
        }
        return true;
    }

    // ---------------------------------------------------------------- moves

    public static void onMoveStart(LivingEntity entity, CombatState state, ResourceLocation id) {
        if (!isWaterStream(entity)) {
            return;
        }
        Fight f = fight(state);
        long now = entity.level().getGameTime();
        if (STONE.equals(id)) {
            f.stoneUntil = now + STONE_TICKS;
        } else if (ROCK_SMASH.equals(id)) {
            f.flow = Math.max(0f, f.flow - ROCK_SMASH_COST);
            // a string extender: the flood doesn't use up a hit of the string
            state.flowString = Math.max(1, state.flowString - 1);
            state.comboDepth = Math.max(0, state.flowString - 1);
        } else if (ULTIMATE.equals(id)) {
            f.flow = 0f;
            f.fullAnnounced = false;
            if (entity instanceof Player player) {
                player.displayClientMessage(Component.translatable("message.noirm.water_stream.ultimate")
                        .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD), true);
            }
            if (entity.level() instanceof ServerLevel level) {
                Vfx.burst(level, Vfx.ring(PALETTE.accent(), 2.0f, 12), entity.position().add(0, 0.1, 0), 1, 0, 0);
                level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED,
                        SoundSource.PLAYERS, 1.0f, 1.2f);
            }
        }
    }

    static void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
        if (!isWaterStream(attacker) || guarded || moveId == null) {
            return;
        }
        if (RIVER_TURN.equals(moveId) && !(target instanceof Player)) {
            // the river turns them: an NPC is spun half round, its back to you
            float yaw = target.getYRot() + 120f;
            target.setYRot(yaw);
            target.setYHeadRot(yaw);
            target.yBodyRot = yaw;
        } else if (ULTIMATE.equals(moveId)) {
            CombatMove move = CombatData.move(moveId);
            MoveFlow flow = move == null ? null : move.flow().orElse(null);
            if (flow != null && state.palmBeat >= flow.palms() - 1) {
                ultimateLastPalm(attacker, target);
            }
        }
    }

    /** The Rock Smashing Fist's last palm: their balance breaks outright and the flood carries them away. */
    public static void ultimateLastPalm(LivingEntity attacker, LivingEntity target) {
        CombatSystem.addPostureDamage(target, ULTIMATE_POSTURE);
        Vec3 away = target.position().subtract(attacker.position()).multiply(1, 0, 1);
        Vec3 dir = away.lengthSqr() < 1.0e-4 ? Vec3.directionFromRotation(0, attacker.getYHeadRot()) : away.normalize();
        target.setDeltaMovement(dir.x * ULTIMATE_PUSH, ULTIMATE_LIFT, dir.z * ULTIMATE_PUSH);
        target.hurtMarked = true;
        if (attacker.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.glow(PALETTE.core(), PALETTE.mid(), 0.6f, 0.2f, 14), target.position().add(0, 1, 0), 24, 0.5, 0.12);
        }
    }

    static void everyTick(LivingEntity entity, CombatState state, long now) {
        if (!isWaterStream(entity)) {
            return;
        }
        boolean ready = state.phase == CombatPhase.IDLE && !state.guarding && armed(state);
        boolean still = entity.getDeltaMovement().horizontalDistanceSqr() < 1.0e-3;
        if (now % 20 == 0 && ready) {
            if (state.fight != null) {
                addFlow(entity, fight(state), FLOW_STILL); // the calm between blows fills the bar
            }
            if (entity instanceof Player player && state.combatMode && still) {
                Apprentices.progress(player, EVENT_STILL, 1f); // Silver Fang's drill: a second of standing still
            }
        }
        if (flow(state) >= FLOW_MAX && now % 4 == 0 && entity.level() instanceof ServerLevel level) {
            // the full bar: a faint silver mist rising off the hands
            Vfx.burst(level, Vfx.glow(PALETTE.accent(), PALETTE.mid(), 0.18f, 0.05f, 10), entity.position().add(0, 1.0, 0), 2, 0.35, 0.02);
        }
    }

    // ---------------------------------------------------------------- projectiles

    /** Whether {@code defender}'s guard is up, facing it, inside the parry window: the projectile goes back. */
    public static boolean turnsBack(LivingEntity defender, Projectile projectile) {
        CombatState state = CombatStates.getIfPresent(defender);
        if (!isWaterStream(defender) || state == null || !state.guarding || !CombatSystem.isFacing(defender, projectile)) {
            return false;
        }
        long since = defender.level().getGameTime() - state.guardStartTick;
        return since <= CombatSystem.parryWindow(defender) + parryBonus(defender, projectile);
    }

    /** Whether a later guard, still facing it, sends the projectile glancing aside. */
    public static boolean glancesOff(LivingEntity defender, Projectile projectile) {
        CombatState state = CombatStates.getIfPresent(defender);
        return isWaterStream(defender) && state != null && state.guarding && CombatSystem.isFacing(defender, projectile);
    }

    @SubscribeEvent
    public static void projectile(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (projectile.level().isClientSide() || event.getImpactResult() != ProjectileImpactEvent.ImpactResult.DEFAULT
                || !(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity defender) || projectile.getOwner() == defender) {
            return;
        }
        if (turnsBack(defender, projectile)) {
            turnBack(defender, projectile);
        } else if (glancesOff(defender, projectile)) {
            glance(defender, projectile);
        } else {
            return;
        }
        event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
    }

    /** Sends {@code projectile} back at whoever threw it, now the defender's; half a Redirect's Flow. */
    public static void turnBack(LivingEntity defender, Projectile projectile) {
        Vec3 motion = projectile.getDeltaMovement();
        Entity thrower = projectile.getOwner();
        Vec3 back = thrower != null ? thrower.getEyePosition().subtract(projectile.position()).normalize() : motion.normalize().scale(-1);
        projectile.setDeltaMovement(back.scale(Math.max(0.6, motion.length())));
        projectile.setOwner(defender);
        projectile.hurtMarked = true;
        CombatState state = CombatStates.get(defender);
        addFlow(defender, fight(state), FLOW_PROJECTILE);
        defender.level().playSound(null, defender.getX(), defender.getY(), defender.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 0.8f, 1.8f);
        if (defender.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.glow(PALETTE.mid(), PALETTE.edge(), 0.4f, 0.1f, 6), projectile.position(), 8, 0.2, 0.05);
        }
        if (defender instanceof Player player) {
            Apprentices.progress(player, EVENT_REDIRECT, 1f);
            player.displayClientMessage(Component.translatable("message.noirm.water_stream.turned_back").withStyle(ChatFormatting.AQUA), true);
        }
    }

    /** Turns {@code projectile} a quarter aside, slower: it misses, and nothing comes back. */
    public static void glance(LivingEntity defender, Projectile projectile) {
        Vec3 motion = projectile.getDeltaMovement();
        Vec3 aside = new Vec3(-motion.z, motion.y * 0.5, motion.x).normalize().scale(motion.length() * PROJECTILE_GLANCE);
        projectile.setDeltaMovement(aside);
        projectile.hurtMarked = true;
        defender.level().playSound(null, defender.getX(), defender.getY(), defender.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE,
                SoundSource.PLAYERS, 0.7f, 1.4f);
    }
}
