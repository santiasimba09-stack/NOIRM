package com.noirm.aura;

import com.noirm.Noirm;
import com.noirm.aburame.Drain;
import com.noirm.biju.CloakLooks;
import com.noirm.chakra.ChakraIdentity;
import com.noirm.chakra.ChakraLooks;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.ModeSystem;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.senjutsu.Meditation;
import com.noirm.senjutsu.Sage;
import com.noirm.senjutsu.SageData;
import com.noirm.senjutsu.SageMode;
import com.noirm.senjutsu.SageSchools;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Personal auras (docs/WAVE_UNIQUE_RUNS.md wave 6). Every {@link #CHECK_EVERY} ticks the server works out each player's
 * and NPC ninja's {@link AuraLook} (the chakra colour and texture, what the aura is doing, its size from the pool, a rare
 * shape, the Sage Mode school) and sends it to everyone who sees them when it changes. The client draws it
 * ({@code client/aura}). The owner: "shown only in fights and when charging"; "size grows with the chakra pool";
 * "rage = red spikes; low chakra flickers and breaks"; "named NPCs get their own looks".
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Auras {
    public static final int CHECK_EVERY = 5;
    /** "In a fight": hurt, hurt something, or had a target in the last 8 seconds. */
    public static final int FIGHT_TICKS = 160;
    /** Below this share of chakra in a fight the aura flickers and breaks. */
    public static final float EXHAUSTED_BELOW = 0.15f;
    /** Below this share of health in a fight it turns to red spikes. */
    public static final float ANGRY_HEALTH = 0.35f;
    /** Size: 0.85 at 100 chakra, +0.35 for every doubling, at most 2.2 (about 1,400 chakra and up). */
    public static final float SIZE_BASE = 0.85f, SIZE_PER_DOUBLING = 0.35f, SIZE_MAX = 2.2f;
    /** The colour for anyone whose blood has none. */
    public static final int DEFAULT_COLOR = 0x9AD8FF;
    /** Imperfect Sage Mode: level 2 from this much nature energy over the safe limit (or stone stage 1), 3 from stone stage 2. */
    public static final float IMPERFECT_2_OVER = 15f;

    private record Forced(AuraState state, long until) {}

    private record ForcedLevel(int level, long until) {}

    private static final Map<LivingEntity, Forced> FORCED = new WeakHashMap<>();
    private static final Map<LivingEntity, String> FORCED_SHAPE = new WeakHashMap<>();
    private static final Map<LivingEntity, ForcedLevel> FORCED_IMPERFECT = new WeakHashMap<>();
    private static final Map<Entity, AuraLook> SENT = new WeakHashMap<>();
    private static int sends;

    private Auras() {}

    // ---------------------------------------------------------------- what the aura is doing

    public static AuraState state(LivingEntity entity) {
        Forced forced = FORCED.get(entity);
        if (forced != null) {
            if (entity.level().getGameTime() < forced.until()) {
                return forced.state();
            }
            FORCED.remove(entity);
        }
        if (!entity.isAlive()) {
            return AuraState.HIDDEN;
        }
        if (entity instanceof Player player && SageMode.isActive(player)) {
            return AuraState.SAGE;
        }
        if (powered(entity)) {
            return AuraState.POWERED;
        }
        if (JutsuCaster.isCharging(entity)) {
            return AuraState.CHARGING;
        }
        if (entity instanceof Player player && gathering(player)) {
            return AuraState.GATHERING;
        }
        if (!inFight(entity)) {
            return AuraState.HIDDEN;
        }
        float max = Drain.maxChakra(entity);
        if (max > 0f && Drain.chakra(entity) / max < EXHAUSTED_BELOW) {
            return AuraState.EXHAUSTED;
        }
        if (entity.getHealth() < entity.getMaxHealth() * ANGRY_HEALTH || dark(entity)) {
            return AuraState.ANGRY;
        }
        return AuraState.CALM;
    }

    /** A mode (the Gates, lightning armour, a sage transformation…), a beast cloak, or an awakening. */
    public static boolean powered(LivingEntity entity) {
        if (!ModeSystem.activeModes(entity).isEmpty() || CloakLooks.of(entity).cloaked()) {
            return true;
        }
        return entity instanceof Player player && ShinobiCapability.get(player).map(d -> d.awakening().isLockedIn()).orElse(false);
    }

    static boolean gathering(Player player) {
        return Sage.NATURE_GATHERING.equals(JutsuCaster.castingId(player));
    }

    /** Hurt, hurt something, or after someone, in the last {@link #FIGHT_TICKS}. */
    public static boolean inFight(LivingEntity entity) {
        if (entity instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive()) {
            return true;
        }
        if (entity.getLastHurtByMob() != null && entity.tickCount - entity.getLastHurtByMobTimestamp() < FIGHT_TICKS) {
            return true;
        }
        if (entity.getLastHurtMob() != null && entity.tickCount - entity.getLastHurtMobTimestamp() < FIGHT_TICKS) {
            return true;
        }
        return entity instanceof Player player && Meditation.inFight(player);
    }

    /** Dark chakra always looks angry in a fight. */
    static boolean dark(LivingEntity entity) {
        ChakraIdentity id = ChakraIdentity.of(entity);
        return id != null && ChakraLooks.DARK.equals(id.quality());
    }

    /** 0.85 (a normal pool) up to 2.2 (a huge one). */
    public static float size(float maxChakra) {
        if (maxChakra <= 0f) {
            return SIZE_BASE;
        }
        float doublings = (float) (Math.log(maxChakra / 100f) / Math.log(2));
        return Mth.clamp(SIZE_BASE + SIZE_PER_DOUBLING * doublings, SIZE_BASE, SIZE_MAX);
    }

    // ---------------------------------------------------------------- the whole look

    public static AuraLook compute(LivingEntity entity) {
        return compute(entity, state(entity));
    }

    static AuraLook compute(LivingEntity entity, AuraState state) {
        NamedAuras.Named named = NamedAuras.of(entity);
        ChakraIdentity id = ChakraIdentity.of(entity);
        int color = named != null && named.rgb() != 0 ? named.rgb() : ChakraIdentity.displayColor(entity);
        if (color == 0) {
            color = DEFAULT_COLOR;
        }
        String particle = named != null && !named.particle().isEmpty() ? named.particle()
                : id == null ? "glow" : ChakraLooks.texture(id.texture()).map(ChakraLooks.Texture::particle).orElse("glow");
        float max = Drain.maxChakra(entity);
        String shape = "";
        if (state.showsShape()) {
            String forced = FORCED_SHAPE.get(entity);
            if (forced != null) {
                shape = forced;
            } else if (named != null && !named.shape().isEmpty()) {
                shape = named.shape();
            } else if (id != null) {
                if (!id.shapeRolled() && entity instanceof Player player) {
                    id.rollShape(player.getRandom()); // an identity from before 0.48.0
                    ShinobiCapability.get(player).ifPresent(ShinobiData::markDirty);
                }
                shape = AuraShapes.shows(id.shape(), max) ? id.shape() : "";
            }
        }
        String school = "";
        int imperfect = 0;
        if ((state == AuraState.SAGE || state == AuraState.GATHERING) && entity instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data != null) {
                school = SageSchools.of(player, data);
                imperfect = state == AuraState.SAGE ? imperfect(player, data) : 0;
            }
        }
        return new AuraLook(color, particle, state, size(max), shape, school, imperfect);
    }

    /**
     * How imperfect a Sage Mode is (the owner: "imperfect mode grows animal features"): 0 when the energy sits inside the
     * safe limit and no stone has set in; 1 just over it; 2 well over it or at stone stage 1; 3 at stone stage 2 and up.
     */
    public static int imperfect(Player player, ShinobiData data) {
        ForcedLevel forced = FORCED_IMPERFECT.get(player);
        if (forced != null) {
            if (player.level().getGameTime() < forced.until()) {
                return forced.level();
            }
            FORCED_IMPERFECT.remove(player);
        }
        SageData sage = data.senjutsu().sage();
        float over = data.senjutsu().natureEnergy() - Sage.safeLimit(data);
        float stone = sage.petrification();
        if (stone >= Sage.STAGE_2) {
            return 3;
        }
        if (stone >= Sage.STAGE_1 || over >= IMPERFECT_2_OVER) {
            return 2;
        }
        return stone > 0f || over > 0f ? 1 : 0;
    }

    // ---------------------------------------------------------------- sending

    /** Sends {@code entity}'s look to everyone who sees it if it changed ({@code force}: anyway). */
    public static void update(LivingEntity entity, boolean force) {
        if (entity.level().isClientSide()) {
            return;
        }
        AuraState state = state(entity);
        AuraLook before = SENT.get(entity);
        if (!force && before != null && !state.visible() && !before.visible()) {
            return; // still hidden: nothing to work out
        }
        AuraLook look = compute(entity, state);
        if (!force && look.equals(before)) {
            return;
        }
        SENT.put(entity, look);
        sends++;
        NoirmNetwork.sendToTrackingAndSelf(entity, new AuraPackets.Look(entity.getId(), look));
    }

    /** The look last sent for {@code entity} (null: none yet). */
    public static AuraLook sent(Entity entity) {
        return SENT.get(entity);
    }

    public static int sends() {
        return sends;
    }

    // ---------------------------------------------------------------- cheats (/noirm aura)

    /** Puts {@code entity}'s aura in {@code state} for {@code ticks}. */
    public static void force(LivingEntity entity, AuraState state, int ticks) {
        FORCED.put(entity, new Forced(state, entity.level().getGameTime() + ticks));
        update(entity, false);
    }

    public static void clearForce(LivingEntity entity) {
        FORCED.remove(entity);
        update(entity, false);
    }

    /** Shows {@code shape} whenever the aura flares, whatever the pool ("" or null: back to the character's own). */
    public static void forceShape(LivingEntity entity, String shape) {
        if (shape == null || shape.isEmpty()) {
            FORCED_SHAPE.remove(entity);
        } else {
            FORCED_SHAPE.put(entity, shape);
        }
        update(entity, false);
    }

    /** Holds an imperfect Sage Mode at {@code level} for {@code ticks}. */
    public static void forceImperfect(Player player, int level, int ticks) {
        FORCED_IMPERFECT.put(player, new ForcedLevel(level, player.level().getGameTime() + ticks));
        update(player, false);
    }

    // ---------------------------------------------------------------- events

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.level().isClientSide() && event.player.tickCount % CHECK_EVERY == 0) {
            update(event.player, false);
        }
    }

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity() instanceof SparringNinja ninja && !ninja.level().isClientSide() && ninja.tickCount % CHECK_EVERY == 0) {
            update(ninja, false);
        }
    }

    /** Someone starts seeing {@code target}: tell them its aura (sensors feel the colour even when it's hidden). */
    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof LivingEntity target) {
            AuraLook look = SENT.get(target);
            if (look != null) {
                NoirmNetwork.sendToPlayer(viewer, new AuraPackets.Look(target.getId(), look));
            }
        }
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SENT.remove(player);
            update(player, true);
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SENT.remove(player);
            update(player, true);
        }
    }

    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SENT.remove(player);
            update(player, true);
        }
    }

    /** Clears the bookkeeping for a level's entities (game tests). */
    public static void forget(ServerLevel level) {
        SENT.keySet().removeIf(e -> e.level() == level);
        FORCED.keySet().removeIf(e -> e.level() == level);
        FORCED_SHAPE.keySet().removeIf(e -> e.level() == level);
        FORCED_IMPERFECT.keySet().removeIf(e -> e.level() == level);
    }
}
