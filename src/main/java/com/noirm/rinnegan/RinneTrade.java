package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.hiraishin.HiraishinJump;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The ringed left eye's own power (docs/WAVE_RINNEGAN.md, "Trading places"): what you look at and you change places. A thin ring
 * closes on both ends two ticks before, and whoever dodges in that moment stays where they are. The speed belongs to the place, not
 * to the body: whoever arrives in the middle of a fall falls on, whoever arrives where a kunai was flies on like the kunai. Three in
 * a row, then the eye rests. An eye that has done it often can hold one with its look and trade them for another.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneTrade {
    public static final double RANGE = 48;
    /** Trades in a row, and the rest after the last of them (ticks). */
    public static final int THREE = 3, REST = 200;
    public static final float COST = 14f;
    /** Ticks between the thin rings and the trade. */
    public static final int WARNING = 2;
    /** Grown this far (0-1), the eye may trade two others. */
    public static final float MASTERED = 0.5f;
    /** Wider or taller than this doesn't move. */
    private static final float WIDE = 4f, TALL = 8f;
    /** Whoever didn't see it coming stands lost for this long. */
    private static final int LOST = 10;
    /** The most speed a place hands on (blocks a tick). */
    private static final double FASTEST = 1.5;
    /** A look shorter than this trades you, however far the eye has grown. */
    private static final int GLANCE = 5;

    /** A trade about to happen. */
    private static final class Trade {
        final ServerLevel level;
        final LivingEntity trader;
        final Entity a, b;
        final Vec3 wasA, wasB;
        int left = WARNING;

        Trade(ServerLevel level, LivingEntity trader, Entity a, Entity b) {
            this.level = level;
            this.trader = trader;
            this.a = a;
            this.b = b;
            this.wasA = a.position();
            this.wasB = b.position();
        }
    }

    /** The eye rests on somebody, waiting for the other one. */
    private record Look(Entity first, long since) {}

    private static final List<Trade> TRADES = new ArrayList<>();
    private static final Map<UUID, Look> LOOKS = new HashMap<>();

    private RinneTrade() {}

    // ---------------------------------------------------------------- the key

    static void press(ServerPlayer player, ShinobiData data, boolean down) {
        RinneData rinne = data.eyes().rinne();
        long now = player.level().getGameTime();
        if (!down) {
            Look look = LOOKS.remove(player.getUUID());
            if (look == null) {
                return;
            }
            Entity second = seen(player, RANGE);
            if (now - look.since <= GLANCE || second == null || second == look.first) {
                trade(player, data, player, look.first);
            } else {
                trade(player, data, look.first, second);
            }
            return;
        }
        int rest = rinne.tradeRest(now);
        if (rest > 0 && !player.getAbilities().instabuild) {
            Rinnegan.tell(player, "message.noirm.rinnegan.rests", Mth.ceil(rest / 20f));
            return;
        }
        Entity seen = seen(player, RANGE);
        if (seen == null) {
            Rinnegan.tell(player, "message.noirm.rinnegan.trade.nobody");
            return;
        }
        if (Rinnegan.grownOwn(rinne) >= MASTERED) {
            LOOKS.put(player.getUUID(), new Look(seen, now));
        } else {
            trade(player, data, player, seen);
        }
    }

    private static void trade(ServerPlayer player, ShinobiData data, Entity a, Entity b) {
        if (tooBig(a) || tooBig(b)) {
            Rinnegan.tell(player, "message.noirm.rinnegan.trade.big");
            return;
        }
        if (!a.isAlive() || !b.isAlive() || a.level() != b.level()) {
            return;
        }
        if (!data.tryConsumeChakra(COST)) {
            Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            return;
        }
        if (start(player, a, b)) {
            RinneData rinne = data.eyes().rinne();
            rinne.traded(player.level().getGameTime(), Math.round(REST * Rinnegan.restScale(rinne)));
            rinne.useOwn(1);
            RinneMastery.usedOwn(player);
            Rinnegan.changed(player, data);
        }
    }

    // ---------------------------------------------------------------- whom

    /** What {@code who} would trade with: the thing nearest to the middle of their sight that can be moved at all. */
    public static Entity seen(LivingEntity who, double range) {
        Vec3 eye = who.getEyePosition(), look = who.getLookAngle();
        Entity best = null;
        double least = Double.MAX_VALUE;
        for (Entity e : who.level().getEntities(who, new AABB(eye, eye.add(look.scale(range))).inflate(4), e -> moves(who, e))) {
            Vec3 mid = e.getBoundingBox().getCenter();
            double along = mid.subtract(eye).dot(look);
            if (along < 1 || along > range) {
                continue;
            }
            double off = Math.sqrt(e.getBoundingBox().distanceToSqr(eye.add(look.scale(along)))), allow = 0.3 + along * 0.06;
            double score = off / allow + along * 0.004 + (e instanceof LivingEntity ? 0 : 0.25);
            if (off <= allow && score < least && sees(who, eye, e, mid)) {
                least = score;
                best = e;
            }
        }
        return best;
    }

    private static boolean sees(LivingEntity who, Vec3 eye, Entity e, Vec3 mid) {
        return clear(who, eye, mid) || e instanceof LivingEntity living && clear(who, eye, living.getEyePosition());
    }

    private static boolean clear(LivingEntity who, Vec3 from, Vec3 to) {
        return who.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS;
    }

    private static boolean moves(LivingEntity who, Entity e) {
        return e.isAlive() && !e.isSpectator() && e.getRootVehicle() != who.getRootVehicle() && !(who instanceof Player p && e.isInvisibleTo(p))
                && (e instanceof LivingEntity || e instanceof Projectile || e instanceof ItemEntity || e instanceof Boat || e instanceof AbstractMinecart
                || e instanceof FallingBlockEntity || e instanceof PrimedTnt);
    }

    public static boolean tooBig(Entity e) {
        return e.getBbWidth() > WIDE || e.getBbHeight() > TALL;
    }

    // ---------------------------------------------------------------- the trade

    /** {@code a} and {@code b} will change places in a moment, because {@code trader} wants it. */
    public static boolean start(LivingEntity trader, Entity a, Entity b) {
        if (!(trader.level() instanceof ServerLevel level) || a == b || a.level() != level || b.level() != level) {
            return false;
        }
        TRADES.add(new Trade(level, trader, a, b));
        for (Entity one : new Entity[] {a, b}) {
            Vec3 heart = one.getBoundingBox().getCenter();
            Rinnegan.ripple(level, heart, 1.3f + one.getBbWidth(), 0.25f, WARNING + 2, 0.9f, 0.32f, RinnePath.DEVA.color(), 0);
        }
        RinneArts.sound(level, b.position(), NoirmSounds.RINNE_TRADE.get(), 1.1f, 0.96f + level.random.nextFloat() * 0.08f);
        RinneArts.sound(level, a.position(), NoirmSounds.RINNE_TRADE.get(), 1.1f, 1.03f + level.random.nextFloat() * 0.08f);
        return true;
    }

    @SubscribeEvent
    public static void trades(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || TRADES.isEmpty()) {
            return;
        }
        for (Trade trade : List.copyOf(TRADES)) {
            if (--trade.left <= 0) {
                TRADES.remove(trade);
                happen(trade);
            }
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        TRADES.clear();
        LOOKS.clear();
    }

    private static void happen(Trade trade) {
        Entity a = trade.a, b = trade.b;
        ServerLevel level = trade.level;
        if (!a.isAlive() || !b.isAlive() || a.level() != level || b.level() != level) {
            return;
        }
        for (Entity one : new Entity[] {a, b}) {
            if (one != trade.trader && slips(one)) {
                Rinnegan.ripple(level, one.getBoundingBox().getCenter(), 0.4f, 2.4f, 7, 0.5f, 0.25f, 0x9A90B0, 0);
                if (trade.trader instanceof Player player) {
                    Rinnegan.tell(player, "message.noirm.rinnegan.trade.slipped");
                }
                return;
            }
        }
        Vec3 pa = a.position(), pb = b.position(), goesA = speed(pa, trade.wasA), goesB = speed(pb, trade.wasB);
        float fallA = a.fallDistance, fallB = b.fallDistance;
        BlockState underA = under(level, a), underB = under(level, b);
        Vec3 toA = HiraishinJump.safeSpot(level, a, place(a, b)), toB = HiraishinJump.safeSpot(level, b, place(b, a));
        if (toA == null || toB == null) {
            if (trade.trader instanceof Player player) {
                Rinnegan.tell(player, "message.noirm.rinnegan.trade.tight");
            }
            return;
        }
        a.stopRiding();
        b.stopRiding();
        // told first: whoever trades keeps the picture they had, and it opens like an iris on the new one
        Rinnegan.near(level, pa.add(pb).scale(0.5), 160 + pa.distanceTo(pb), new RinnePackets.Traded(a.getId(), toA, b.getId(), toB));
        move(a, toA, a == trade.trader ? toB.add(0, b.getBbHeight() * 0.7, 0) : null);
        move(b, toB, null);
        arrive(a, goesB, fallB);
        arrive(b, goesA, fallA);
        for (Entity one : new Entity[] {a, b}) {
            if (one != trade.trader && one instanceof LivingEntity living && !JutsuEffects.isFriendly(trade.trader, living)) {
                lost(trade.trader, living);
            }
        }
        for (Entity one : new Entity[] {a, b}) {
            Vec3 heart = one.getBoundingBox().getCenter();
            Rinnegan.ripple(level, heart, 0.2f, 3.4f, 8, 1f, 0.5f, RinnePath.DEVA.color(), 0);
            BlockState brought = one == a ? underA : underB; // a breath of the place they came from comes with them
            if (!brought.isAir()) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, brought), one.getX(), one.getY() + 0.1, one.getZ(), 14, 0.35, 0.1, 0.35, 0.12);
            }
        }
    }

    /** Out of the way just in time. */
    private static boolean slips(Entity one) {
        if (!(one instanceof LivingEntity living)) {
            return false;
        }
        CombatState state = CombatStates.getIfPresent(living);
        return state != null && state.phase() == CombatPhase.DODGE && state.phaseTime() <= Math.max(state.dodgeIframes(), WARNING + 1);
    }

    /** Where {@code who} stands once it has the place of {@code other}: on the same ground, or round the same middle in the air. */
    private static Vec3 place(Entity who, Entity other) {
        boolean stands = other instanceof LivingEntity || other.onGround();
        if (who instanceof LivingEntity == stands || stands && who.onGround()) {
            return other.position();
        }
        return other.getBoundingBox().getCenter().subtract(0, who.getBbHeight() * 0.5, 0);
    }

    private static Vec3 speed(Vec3 now, Vec3 was) {
        Vec3 v = now.subtract(was).scale(1.0 / WARNING);
        double fast = v.length();
        return fast < 0.05 ? Vec3.ZERO : fast > 6 ? Vec3.ZERO : fast > FASTEST ? v.scale(FASTEST / fast) : v; // faster than six is no motion but another jump
    }

    private static BlockState under(ServerLevel level, Entity one) {
        return level.getBlockState(BlockPos.containing(one.getX(), one.getY() - 0.3, one.getZ()));
    }

    private static void move(Entity one, Vec3 to, Vec3 looksAt) {
        float yaw = one.getYRot(), pitch = one.getXRot();
        if (looksAt != null) {
            Vec3 way = looksAt.subtract(to.add(0, one.getEyeHeight(), 0));
            yaw = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90f;
            pitch = (float) -(Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG);
        }
        if (one instanceof ServerPlayer player) {
            player.connection.teleport(to.x, to.y, to.z, yaw, pitch);
        } else {
            one.moveTo(to.x, to.y, to.z, yaw, pitch);
        }
        if (one instanceof LivingEntity living) {
            living.setYHeadRot(yaw);
            living.setYBodyRot(yaw);
        }
    }

    /** The place's own motion takes hold of whoever comes. */
    private static void arrive(Entity one, Vec3 goes, float fallen) {
        one.setDeltaMovement(goes);
        one.fallDistance = fallen;
        one.hurtMarked = true;
        one.hasImpulse = true;
    }

    /** They were in the middle of something, somewhere else. */
    private static void lost(LivingEntity trader, LivingEntity living) {
        JutsuCaster.cancel(living);
        CombatSystem.stun(living, LOST);
        living.setLastHurtByMob(trader);
        if (trader instanceof Player player) {
            living.setLastHurtByPlayer(player); // a fall that was yours counts as yours
        }
        if (living instanceof Mob mob) {
            mob.getNavigation().stop();
        }
    }

    static void forget(ServerPlayer player) {
        LOOKS.remove(player.getUUID());
    }
}
