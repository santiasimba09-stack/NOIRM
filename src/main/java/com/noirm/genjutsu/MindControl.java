package com.noirm.genjutsu;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.data.BodyMaps;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.EyeSkill;
import com.noirm.dojutsu.Sharingan;
import com.noirm.dojutsu.TomoeTree;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.SpiritTechniques;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Minds held by a Sharingan (docs/WAVE_BOTH_EYES.md): their eyes show your tomoe, they stand on your side and do what you
 * told them. How long depends on your eyes against their mind ({@link GazePower#holdTicks}): seconds for an equal, years at
 * the top. Written on the creature itself, so it outlives a restart. Players can hold a whole army.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MindControl {
    public enum Order {
        FIGHT, FOLLOW, STAY;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final String TAG = "NoirmHeldMind";
    /** Minds a three-tomoe Sharingan holds at once; what Puppeteer adds; an open Mangekyō doubles it all; Eternal; the most. */
    public static final int BASE = 2, PUPPETEER = 4, ETERNAL = 6, MOST = 24;
    /** Every ten points of mind above ten make room for one more. */
    static final float MIND_PER_ROOM = 10f;
    static final double SEES = 24, STAYS_BY = 4, FAR = 48;
    /** A blow from its own holder's side worth this share of its health wakes it. */
    static final float WAKES = 0.35f;
    static final int CHECK = 100;

    static final class Held {
        final UUID holder;
        final int stage;
        final long until;
        final float ratio;
        Order order;

        Held(UUID holder, int stage, long until, float ratio, Order order) {
            this.holder = holder;
            this.stage = stage;
            this.until = until;
            this.ratio = ratio;
            this.order = order;
        }
    }

    private static final Map<Mob, Held> HELD = BodyMaps.weak();

    private MindControl() {}

    // ---------------------------------------------------------------- questions

    public static boolean isHeld(Entity entity) {
        return entity instanceof Mob mob && HELD.containsKey(mob);
    }

    /** Whose eyes hold {@code entity}'s mind, or null. */
    public static UUID holder(Entity entity) {
        Held held = entity instanceof Mob mob ? HELD.get(mob) : null;
        return held == null ? null : held.holder;
    }

    public static Order order(Entity entity) {
        Held held = entity instanceof Mob mob ? HELD.get(mob) : null;
        return held == null ? null : held.order;
    }

    /** Ticks {@code mob} stays held (0: it isn't). */
    public static long left(Mob mob) {
        Held held = HELD.get(mob);
        return held == null ? 0 : Math.max(0, held.until - mob.level().getGameTime());
    }

    /** Everyone {@code holder} holds who is loaded, nearest first. */
    public static List<Mob> heldBy(LivingEntity holder) {
        List<Mob> out = new ArrayList<>();
        HELD.forEach((mob, held) -> {
            if (held.holder.equals(holder.getUUID()) && mob.isAlive() && !mob.isRemoved() && mob.level() == holder.level()) {
                out.add(mob);
            }
        });
        out.sort(Comparator.comparingDouble(m -> m.distanceToSqr(holder)));
        return out;
    }

    /** How many minds {@code holder}'s eyes can hold at once. */
    public static int room(LivingEntity holder) {
        if (Sharingan.activeStage(holder) < Sharingan.COPY_STAGE) {
            return 0;
        }
        if (!(holder instanceof Player player)) {
            return BASE;
        }
        EyeData eyes = ShinobiCapability.get(player).map(d -> d.eyes()).orElse(null);
        if (eyes == null) {
            return 0;
        }
        int room = BASE + (int) Math.max(0, (SpiritTechniques.mind(player) - 10f) / MIND_PER_ROOM) + (TomoeTree.has(player, EyeSkill.PUPPETEER) ? PUPPETEER : 0);
        room = eyes.isMangekyoActive() ? room * 2 : room;
        return Math.min(MOST, eyes.isEternal() ? room + ETERNAL : room);
    }

    // ---------------------------------------------------------------- taking and letting go

    /** {@code holder} takes {@code mob}'s mind for {@code ticks} (no roll: the gaze rolls first). */
    public static void take(LivingEntity holder, Mob mob, long ticks, float ratio, Order order) {
        List<Mob> now = heldBy(holder);
        for (int i = now.size() - 1; i >= Math.max(0, room(holder) - 1); i--) {
            free(now.get(i), false); // the farthest slips away
        }
        Held held = new Held(holder.getUUID(), Math.max(1, Sharingan.activeStage(holder)), mob.level().getGameTime() + ticks, ratio, order);
        HELD.put(mob, held);
        save(mob, held);
        GenjutsuMinds.release(mob, false);
        mob.setTarget(null);
        mob.setLastHurtByMob(null);
        mob.getNavigation().stop();
        if (mob instanceof SparringNinja ninja) {
            com.noirm.combat.CombatSystem.setGuard(ninja, false);
        }
        mob.setPersistenceRequired();
        tell(mob, held.stage);
        mark(mob);
    }

    public static void order(Mob mob, Order order) {
        Held held = HELD.get(mob);
        if (held != null) {
            held.order = order;
            mob.setTarget(null);
            mob.getNavigation().stop();
            save(mob, held);
            mark(mob);
        }
    }

    /** Lets a mind go. {@code broke}: it tore itself free, and it knows who held it. */
    public static boolean free(Mob mob, boolean broke) {
        Held held = HELD.remove(mob);
        if (held == null) {
            return false;
        }
        mob.getPersistentData().remove(TAG);
        tell(mob, 0);
        mob.setTarget(null);
        LivingEntity holder = holderOf(mob, held);
        if (broke && holder != null) {
            if (holder instanceof Player player) {
                player.displayClientMessage(Component.translatable("message.noirm.gaze.broke", mob.getDisplayName()), true);
            }
            if (!(holder instanceof Player p && p.isCreative())) {
                mob.setTarget(holder);
            }
            mob.level().playSound(null, mob.getX(), mob.getY(), mob.getZ(), NoirmSounds.GENJUTSU_SHATTER.get(), SoundSource.HOSTILE, 0.7f, 1.3f);
        }
        return true;
    }

    private static LivingEntity holderOf(Mob mob, Held held) {
        return mob.level() instanceof ServerLevel level && level.getEntity(held.holder) instanceof LivingEntity living && living.isAlive() ? living : null;
    }

    private static void save(Mob mob, Held held) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Holder", held.holder);
        tag.putInt("Stage", held.stage);
        tag.putLong("Until", held.until);
        tag.putFloat("Ratio", held.ratio);
        tag.putString("Order", held.order.key());
        mob.getPersistentData().put(TAG, tag);
    }

    private static void mark(Mob mob) {
        if (mob.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.ring(0xE01018, 0.9f, 10), mob.getEyePosition(), 1, 0, 0);
            level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), NoirmSounds.SHARINGAN.get(), SoundSource.PLAYERS, 0.5f, 1.4f);
        }
    }

    private static void tell(Mob mob, int stage) {
        NoirmNetwork.sendToTrackingAndSelf(mob, new GazePackets.HeldMind(mob.getId(), stage));
    }

    // ---------------------------------------------------------------- living as someone else's

    @SubscribeEvent
    public static void heldTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Suggestion.sleepers();
        for (Map.Entry<Mob, Held> entry : List.copyOf(HELD.entrySet())) {
            Mob mob = entry.getKey();
            if (mob.isRemoved() || !mob.isAlive()) {
                HELD.remove(mob);
            } else if ((mob.tickCount + mob.getId()) % 5 == 0) {
                live(mob, entry.getValue());
            }
        }
    }

    private static void live(Mob mob, Held held) {
        long now = mob.level().getGameTime();
        if (now >= held.until) {
            free(mob, true);
            return;
        }
        LivingEntity holder = holderOf(mob, held);
        if (holder == null || BorrowedBody.isBorrowed(mob) || com.noirm.biju.BeastRide.rider(mob) != null) {
            return;
        }
        if (now % CHECK < 5 && held.until - now < 24000 && slips(mob, held, holder)) {
            free(mob, true);
            return;
        }
        LivingEntity target = mob.getTarget();
        if (target != null && (!target.isAlive() || Crew.sameSide(holder, target))) {
            mob.setTarget(target = null);
        }
        if (held.order == Order.FIGHT && target == null) {
            mob.setTarget(target = prey(mob, holder));
        } else if (held.order != Order.FIGHT && target != null) {
            mob.setTarget(target = null);
        }
        if (target != null) {
            return;
        }
        double away = mob.distanceTo(holder);
        if (held.order == Order.STAY) {
            mob.getNavigation().stop();
        } else if (mob instanceof com.noirm.entity.TailedBeast beast && beast.isGiant()) {
            if (away > beast.getBbWidth() * 1.2) { // sixty blocks of it follow at their own pace
                beast.giant().walkTo(holder.position(), beast.giant().stride(away > 80));
            } else {
                beast.giant().stop();
            }
        } else if (away > STAYS_BY + mob.getBbWidth() && away < FAR) {
            mob.getNavigation().moveTo(holder, away > 12 ? 1.35 : 1.05);
        } else {
            mob.getNavigation().stop();
            mob.getLookControl().setLookAt(holder);
        }
        if (mob.tickCount % 40 < 5 && mob.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.glow(0xFF2A20, 0x600008, 0.16f, 0.03f, 10), mob.getEyePosition().add(mob.getLookAngle().scale(mob.getBbWidth() * 0.5)), 2, 0.05, 0.01);
        }
    }

    /** A held mind near its own strength may tear loose, sooner the more minds the eyes are shared out over. */
    private static boolean slips(Mob mob, Held held, LivingEntity holder) {
        if (held.ratio >= 2f) {
            return false;
        }
        int many = heldBy(holder).size();
        return mob.getRandom().nextFloat() < 0.02f * (2f - held.ratio) * (1 + many / 4f);
    }

    /** Who it goes for: whoever you fight, whoever fights you, then whoever is after your side. */
    private static LivingEntity prey(Mob mob, LivingEntity holder) {
        LivingEntity yours = holder.getLastHurtMob();
        if (yours != null && holder.tickCount - holder.getLastHurtMobTimestamp() < 200 && fair(mob, holder, yours)) {
            return yours;
        }
        LivingEntity theirs = holder.getLastHurtByMob();
        if (theirs != null && fair(mob, holder, theirs)) {
            return theirs;
        }
        return mob.level().getEntitiesOfClass(Mob.class, holder.getBoundingBox().inflate(SEES), m -> m.getTarget() != null
                        && Crew.sameSide(holder, m.getTarget()) && fair(mob, holder, m))
                .stream().min(Comparator.comparingDouble(m -> m.distanceToSqr(mob))).orElse(null);
    }

    private static boolean fair(Mob mob, LivingEntity holder, LivingEntity prey) {
        return prey != mob && prey.isAlive() && prey.level() == mob.level() && prey.distanceTo(holder) < SEES * 1.5 && !Crew.sameSide(holder, prey)
                && !(prey instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    // ---------------------------------------------------------------- events

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void heldTarget(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewTarget();
        if (target == null || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        Held held = HELD.get(mob);
        if (held != null && (held.order != Order.FIGHT || target.getUUID().equals(held.holder) || Crew.sameSide(mob, target))
                || Suggestion.blindTo(mob, target)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void heldHurt(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity attacker && event.getEntity() instanceof Mob mob) {
            Suggestion.struck(mob, attacker);
            Held held = HELD.get(mob);
            if (held != null && event.getAmount() >= mob.getMaxHealth() * WAKES && attacker.getUUID().equals(held.holder)) {
                free(mob, true);
            }
        }
    }

    @SubscribeEvent
    public static void heldJoins(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob mob) || !mob.getPersistentData().contains(TAG)) {
            return;
        }
        CompoundTag tag = mob.getPersistentData().getCompound(TAG);
        Order order = Order.FOLLOW;
        for (Order o : Order.values()) {
            order = o.key().equals(tag.getString("Order")) ? o : order;
        }
        if (tag.hasUUID("Holder")) {
            HELD.put(mob, new Held(tag.getUUID("Holder"), tag.getInt("Stage"), tag.getLong("Until"), tag.getFloat("Ratio"), order));
        }
    }

    @SubscribeEvent
    public static void heldSeen(PlayerEvent.StartTracking event) {
        Held held = event.getTarget() instanceof Mob mob ? HELD.get(mob) : null;
        if (held != null && event.getEntity() instanceof ServerPlayer player) {
            NoirmNetwork.sendToPlayer(player, new GazePackets.HeldMind(event.getTarget().getId(), held.stage));
        }
    }
}
