package com.noirm.biju;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.vfx.EffectPackets;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * How a chakra cloak looks on someone (docs/WAVE_UNIQUE_RUNS.md wave 4): which beast, how many tails, version 1 or 2,
 * full mode, how much the seal on the belly glows (the beast stirring) and the burn scars version 2 left. The server
 * works it out from the jinchūriki's state (players: {@link BijuData}; NPC ninjas: their beast and cloak) and sends it
 * to everyone who can see them whenever it changes ({@link EffectPackets.Cloak}); a stage change comes with a burst.
 * {@code /noirm cloak preview} puts any look on anyone for a while, without its powers.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class CloakLooks {
    /**
     * The seal glowing on the belly and the burn scars version 2 leaves: both off since 0.47.1 (the owner: "remove the
     * seal on the abdomen and the burned state you have after using the cloak"). Looks always carry 0 for them; version
     * 2 still hurts, it just leaves no marks.
     */
    public static final boolean SEAL_SHOWN = false;
    public static final boolean SCARS_SHOWN = false;
    /** Burn scars gained each time version 2 burns you (every 2 s): about 17 s of burning scars you fully. */
    public static final float BURN_PER_HIT = 0.35f;
    /** Scars fade from 3 to nothing in an hour of play (three in-game days). */
    public static final float BURN_FADE_PER_SECOND = 3f / 3600f;
    /** Ticks the seal keeps glowing after the beast speaks or the cloak lets go. */
    public static final int STIR_AFTER = 100;
    /** Health shares at which the beast stirs (2) and wakes (3). */
    public static final float STIR_HURT = 0.5f;
    public static final float STIR_DYING = 0.25f;
    /** How often looks are checked for changes (ticks). */
    public static final int CHECK_EVERY = 5;
    /** An NPC jinchūriki's cloak shows up to this many tails. */
    public static final int NPC_TAILS = 3;

    /**
     * @param beast   1–9, 0 = no beast (scars only)
     * @param tails   tails of chakra drawn
     * @param version 0 = no cloak, 1 = version 1, 2 = version 2 (dark, the skeleton)
     * @param full    full mode (gold, seal marks)
     * @param stir    0–3: how bright the seal glows
     * @param burn    0–3: burn scars
     */
    public record Look(int beast, int tails, int version, boolean full, int stir, int burn) {
        public static final Look NONE = new Look(0, 0, 0, false, 0, 0);

        public Look {
            beast = Mth.clamp(beast, 0, BijuData.MAX_TAILS);
            tails = Mth.clamp(tails, 0, BijuData.MAX_TAILS);
            version = Mth.clamp(version, 0, 2);
            stir = SEAL_SHOWN ? Mth.clamp(stir, 0, 3) : 0;
            burn = SCARS_SHOWN ? Mth.clamp(burn, 0, 3) : 0;
        }

        public boolean cloaked() {
            return beast > 0 && version > 0;
        }

        public boolean visible() {
            return cloaked() || stir > 0 || burn > 0;
        }

        public Look withStir(int value) {
            return new Look(beast, tails, version, full, value, burn);
        }

        public Look withBurn(int value) {
            return new Look(beast, tails, version, full, stir, value);
        }

        /** Whether going from {@code before} to this is a stage change worth a burst. */
        public boolean burstFrom(Look before) {
            return cloaked() && (!before.cloaked() || tails > before.tails || version != before.version
                    || full != before.full || beast != before.beast);
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeByte(beast);
            buf.writeByte(tails);
            buf.writeByte(version | (full ? 4 : 0));
            buf.writeByte(stir | burn << 2);
        }

        public static Look decode(FriendlyByteBuf buf) {
            int beast = buf.readByte();
            int tails = buf.readByte();
            int v = buf.readByte();
            int sb = buf.readByte();
            return new Look(beast, tails, v & 3, (v & 4) != 0, sb & 3, sb >> 2 & 3);
        }
    }

    private record Preview(Look look, long until) {}

    private static final Map<LivingEntity, Preview> PREVIEWS = new WeakHashMap<>();
    private static final Map<Entity, Look> SENT = new WeakHashMap<>();
    /** How many bursts were sent (game tests read it). */
    private static int bursts;

    private CloakLooks() {}

    /** The look {@code entity} has now: a preview if one is on, otherwise its own. */
    public static Look of(LivingEntity entity) {
        Preview preview = PREVIEWS.get(entity);
        if (preview != null && entity.level().getGameTime() < preview.until()) {
            return preview.look();
        }
        return natural(entity);
    }

    /** Its own look, from its beast and cloak. */
    public static Look natural(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> of(player, d)).orElse(Look.NONE);
        }
        if (entity instanceof SparringNinja ninja) {
            return npc(ninja);
        }
        return Look.NONE;
    }

    public static Look of(Player player, ShinobiData data) {
        BijuData biju = data.biju();
        int burn = burnLevel(biju.burn());
        if (!biju.isJinchuriki()) {
            return burn > 0 ? Look.NONE.withBurn(burn) : Look.NONE;
        }
        boolean full = BeastBond.fullMode(biju);
        int version = biju.cloakStage() == 0 ? 0 : !full && (biju.cloakStage() == 2 || biju.cloakTails() >= 4) ? 2 : 1;
        return new Look(biju.tails(), biju.cloakTails(), version, full, stir(player, biju), burn);
    }

    static Look npc(SparringNinja ninja) {
        int beast = ninja.tails();
        if (beast <= 0) {
            return Look.NONE;
        }
        float health = ninja.getHealth() / Math.max(1f, ninja.getMaxHealth());
        int stir = health <= STIR_DYING ? 3 : health <= STIR_HURT ? 2 : 0;
        if (!ninja.isCloaked()) {
            return new Look(beast, 0, 0, false, stir, 0);
        }
        return new Look(beast, Math.min(beast, NPC_TAILS), 1, false, Math.max(1, stir), 0);
    }

    /** 0–3 from the stored scars (anything showing counts as 1). */
    public static int burnLevel(float burn) {
        return burn < 0.05f ? 0 : Mth.clamp((int) Math.ceil(burn), 1, 3);
    }

    /** How hard the beast stirs inside {@code player}: the seal's glow, 0–3. */
    public static int stir(Player player, BijuData biju) {
        float health = player.getHealth() / Math.max(1f, player.getMaxHealth());
        if (biju.cloakStage() == 2 || health <= STIR_DYING) {
            return 3;
        }
        int stir = 0;
        if (biju.cloakStage() == 1) {
            stir = BeastBond.fullMode(biju) ? 1 : biju.cloakTails() >= 4 ? 3 : 2;
        }
        if (health <= STIR_HURT || player.level().getGameTime() - biju.stirredAt() < STIR_AFTER) {
            stir = Math.max(stir, 2);
        }
        if (biju.request() != null) {
            stir = Math.max(stir, 1);
        }
        return stir;
    }

    /** The beast spoke, the cloak let go: the seal glows for {@link #STIR_AFTER} ticks. */
    public static void stirred(Player player, BijuData biju) {
        biju.setStirredAt(player.level().getGameTime());
    }

    // ---------------------------------------------------------------- previews

    /** Puts {@code look} on {@code entity} for {@code ticks} (looks only: no tails that hit, no burns). */
    public static void preview(LivingEntity entity, Look look, int ticks) {
        PREVIEWS.put(entity, new Preview(look, entity.level().getGameTime() + ticks));
        update(entity, false);
    }

    public static void clearPreview(LivingEntity entity) {
        if (PREVIEWS.remove(entity) != null) {
            update(entity, false);
        }
    }

    public static boolean previewing(LivingEntity entity) {
        Preview preview = PREVIEWS.get(entity);
        return preview != null && entity.level().getGameTime() < preview.until();
    }

    // ---------------------------------------------------------------- sending

    /**
     * Sends {@code entity}'s look to everyone who sees it if it changed since the last time ({@code force}: send it
     * anyway). A stage change (more tails, version 1 ↔ 2, full mode) bursts.
     */
    public static void update(LivingEntity entity, boolean force) {
        if (entity.level().isClientSide()) {
            return;
        }
        Look look = of(entity);
        Look before = SENT.getOrDefault(entity, Look.NONE);
        if (!force && look.equals(before)) {
            return;
        }
        send(entity, look, look.burstFrom(before));
    }

    /** Bursts {@code entity}'s cloak again ({@code /noirm cloak burst}); false if it has none. */
    public static boolean burst(LivingEntity entity) {
        Look look = of(entity);
        if (!look.cloaked()) {
            return false;
        }
        send(entity, look, true);
        return true;
    }

    private static void send(LivingEntity entity, Look look, boolean burst) {
        if (burst && look.cloaked()) {
            bursts++;
        }
        if (look.visible()) {
            SENT.put(entity, look);
        } else {
            SENT.remove(entity);
        }
        NoirmNetwork.sendToTrackingAndSelf(entity, new EffectPackets.Cloak(entity.getId(), look, burst && look.cloaked()));
    }

    /** The look last sent for {@code entity} (game tests). */
    public static Look sent(Entity entity) {
        return SENT.getOrDefault(entity, Look.NONE);
    }

    public static int bursts() {
        return bursts;
    }

    /** Every {@link #CHECK_EVERY} ticks for players (from {@link BijuSystem#tick}). */
    public static void tick(Player player, ShinobiData data) {
        if (player.tickCount % CHECK_EVERY != 0) {
            return;
        }
        BijuData biju = data.biju();
        if (!SCARS_SHOWN && biju.burn() > 0f) {
            biju.setBurn(0f); // scars from before 0.47.1 go
        }
        if (biju.burn() > 0f && biju.cloakStage() == 0 && player.tickCount % 20 == 0) {
            biju.setBurn(biju.burn() - BURN_FADE_PER_SECOND);
        }
        if (biju.isJinchuriki() || biju.burn() > 0f || SENT.containsKey(player) || PREVIEWS.containsKey(player)) {
            update(player, false);
        }
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PREVIEWS.isEmpty()) {
            return;
        }
        List<LivingEntity> done = new ArrayList<>();
        for (Map.Entry<LivingEntity, Preview> e : PREVIEWS.entrySet()) {
            LivingEntity entity = e.getKey();
            if (!entity.isAlive() || entity.level().getGameTime() >= e.getValue().until()) {
                done.add(entity);
            } else if (!(entity instanceof Player) && entity.tickCount % CHECK_EVERY == 0) {
                update(entity, false);
            }
        }
        for (LivingEntity entity : done) {
            PREVIEWS.remove(entity);
            if (entity.isAlive()) {
                update(entity, false);
            }
        }
    }

    /** Someone starts seeing {@code target}: tell them how its cloak looks (no burst). */
    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof LivingEntity target) {
            Look look = SENT.get(target);
            if (look != null && look.visible()) {
                NoirmNetwork.sendToPlayer(viewer, new EffectPackets.Cloak(target.getId(), look, false));
            }
        }
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SENT.remove(player);
            update(player, false);
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SENT.remove(player);
            update(player, false);
        }
    }

    /** Clears the bookkeeping for a level's entities (game tests). */
    public static void forget(ServerLevel level) {
        SENT.keySet().removeIf(e -> e.level() == level);
        PREVIEWS.keySet().removeIf(e -> e.level() == level);
    }
}
