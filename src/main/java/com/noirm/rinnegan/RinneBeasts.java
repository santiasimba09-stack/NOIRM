package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.genjutsu.BorrowedBody;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The Path of the Beasts (docs/WAVE_RINNEGAN.md): the first key calls the animal you called last, held it turns the ring of
 * eight; the second sends the whole pack at what you look at, held you look out of one of them (press it again: out of the next).
 * No blood and no seals, and one that falls can be called again at once. All they ask is chakra.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneBeasts implements PathArt {
    public static final int COST = 45, CALL_REST = 12, SEND_REST = 6;
    /** Held this long, the second key means looking, not sending. */
    static final int LOOK = 7;
    static final double SEND = 56;
    /** Rings of this path before one of them stays for good, and ticks before it is back when it has fallen. */
    static final int STAYS = 2, HEALS = 2400;
    /** Ticks a word holds before they come back by themselves. */
    static final int WORD = 1200;

    private record Order(LivingEntity prey, Vec3 spot, long until) {}

    private static final Map<LivingEntity, Order> ORDERS = Rinnegan.bodies();
    /** When the one that stays was last seen (the world's time). */
    private static final Map<LivingEntity, Long> FELL = Rinnegan.bodies();

    // ---------------------------------------------------------------- who is out

    /** Everything {@code caller} has called that still stands, nearest first. */
    public static List<RinneBeast> pack(LivingEntity caller) {
        return caller.level().getEntitiesOfClass(RinneBeast.class, caller.getBoundingBox().inflate(192), b -> b.isAlive() && b.act() != RinneBeast.SINK && caller.getUUID().equals(b.caller())).stream()
                .sorted(Comparator.comparingDouble(b -> b.distanceToSqr(caller))).toList();
    }

    /** How many different ones may stand at once: three, and with every ring of this path more, up to all eight. */
    public static int most(int rings) {
        return new int[] {3, 4, 4, 6, 8, 8}[Mth.clamp(rings, 0, 5)];
    }

    /** The one picked from the ring: up it comes, or down it goes if it is out. */
    public static void call(ServerPlayer player, ShinobiData data, BeastKind kind) {
        RinneData rinne = data.eyes().rinne();
        if (rinne.path() != RinnePath.ANIMAL || !data.eyes().isRinneOpen() || !player.isAlive()) {
            return;
        }
        List<RinneBeast> pack = pack(player);
        RinneBeast there = pack.stream().filter(b -> b.kind() == kind).findFirst().orElse(null);
        if (there != null) {
            if (there.stays()) { // the one that lives with you: larger, for a while
                there.wake();
            } else {
                there.sink();
            }
            return;
        }
        if (pack.stream().filter(b -> !b.stays()).count() >= most(RinneMastery.rings(rinne, RinnePath.ANIMAL))) {
            pack.stream().filter(b -> !b.stays()).max(Comparator.comparingDouble(b -> b.distanceToSqr(player))).ifPresent(RinneBeast::sink); // the farthest makes room
        }
        if (!data.tryConsumeChakra(COST)) {
            Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            return;
        }
        rinne.beast(kind.ordinal());
        raise(player, kind, Rinnegan.power(player), Rinnegan.grown(rinne, RinnePath.ANIMAL));
        RinneArts.pose(player, "call", 22);
        RinneArts.spent(player, data, RinnePath.ANIMAL, 0, CALL_REST, 1);
    }

    /** The one that stays at your side, or, asked again, no longer does. */
    static void stays(ServerPlayer player, ShinobiData data, int which) {
        RinneData rinne = data.eyes().rinne();
        int kind = BeastKind.byId(which).ordinal();
        if (rinne.stays() != kind && RinneMastery.rings(rinne, RinnePath.ANIMAL) < STAYS) {
            Rinnegan.tell(player, "message.noirm.rinnegan.beast_shy", STAYS);
            return;
        }
        pack(player).stream().filter(RinneBeast::stays).forEach(RinneBeast::sink);
        rinne.setStays(rinne.stays() == kind ? -1 : kind);
        Rinnegan.tell(player, rinne.stays() < 0 ? "message.noirm.rinnegan.beast_leaves" : "message.noirm.rinnegan.beast_stays", Component.translatable("beast.noirm.wheel." + BeastKind.byId(which).key()));
        RinneScreens.places(player, data);
        FELL.remove(player);
        back(player, 10);
    }

    /** The one that stays is there again: another day, another world, or some time after it fell. */
    static void back(ServerPlayer player, int wait) {
        RinneClock.later(player.serverLevel(), wait, () -> com.noirm.player.ShinobiCapability.get(player).ifPresent(data -> {
            RinneData rinne = data.eyes().rinne();
            if (rinne.stays() < 0 || !rinne.has() || !player.isAlive() || player.hasDisconnected() || player.isSpectator() || pack(player).stream().anyMatch(RinneBeast::stays)) {
                return;
            }
            RinneBeast one = raise(player, BeastKind.byId(rinne.stays()), Rinnegan.power(player), Rinnegan.grown(rinne, RinnePath.ANIMAL));
            if (one != null) {
                one.stay();
            }
        }));
    }

    /** For anyone with these eyes, player or not. */
    public static RinneBeast raise(LivingEntity caller, BeastKind kind, float power, float grown) {
        ServerLevel level = (ServerLevel) caller.level();
        RinneBeast probe = RinneThings.BEAST.get().create(level);
        Vec3 at = footing(level, caller, probe, 3 + kind.width * 2 * RinneBeast.size(grown) * 0.6f);
        RinneArts.sound(level, at, NoirmSounds.RINNE_BEAST_CALL.get(), 1.8f, kind.voice * 0.3f + 0.7f);
        water(level, at, kind.width * RinneBeast.size(grown), true);
        return RinneBeast.call(level, caller, kind, at, power, grown);
    }

    /** Ground a beast can stand on: where its caller looks if that is near, else before them, else beside them. */
    static Vec3 footing(ServerLevel level, LivingEntity caller, RinneBeast beast, float far) {
        Vec3 eye = caller.getEyePosition(), look = caller.getLookAngle();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(20)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caller));
        if (hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == net.minecraft.core.Direction.UP && hit.getLocation().distanceTo(caller.position()) > 2.5) {
            return hit.getLocation();
        }
        Vec3 flat = look.multiply(1, 0, 1).lengthSqr() < 1e-3 ? new Vec3(0, 0, 1) : look.multiply(1, 0, 1).normalize();
        for (float turn : new float[] {0, 0.7f, -0.7f, 1.5f, -1.5f, 2.4f, -2.4f, 3.1f}) {
            Vec3 at = caller.position().add(flat.yRot(turn).scale(far));
            for (int up = 3; up > -8; up--) {
                BlockPos p = BlockPos.containing(at.x, caller.getY() + up, at.z);
                if (!level.getBlockState(p).blocksMotion() && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)) {
                    if (!level.getBlockCollisions(beast, new AABB(at.x - 0.9, p.getY() + 0.1, at.z - 0.9, at.x + 0.9, p.getY() + 2.4, at.z + 0.9)).iterator().hasNext()) {
                        return new Vec3(at.x, p.getY(), at.z);
                    }
                    break;
                }
            }
        }
        return caller.position();
    }

    /** The floor is water for a moment: rings run out over it, or in. */
    static void water(ServerLevel level, Vec3 at, float wide, boolean comes) {
        for (int i = 0; i < 3; i++) {
            float r = wide * (1.1f + 0.75f * i);
            RinneClock.later(level, 1 + i * 6, () -> Rinnegan.ripple(level, at.add(0, 0.08, 0), comes ? 0.2f : r, comes ? r : 0.2f, 22, 0.75f, 0.55f, RinnePath.ANIMAL.color(), RinnePackets.Ripple.FLAT));
        }
        Vfx.burst(level, Vfx.spark(0xD8CCFF, 0.10f, 14), at.add(0, 0.2, 0), 18, wide * 0.4, 0.16);
        RinneArts.sound(level, at, NoirmSounds.RINNE_DROP.get(), 0.9f, comes ? 0.7f : 0.55f);
    }

    // ---------------------------------------------------------------- the two keys

    @Override
    public boolean press(ServerPlayer player, ShinobiData data, int which) {
        if (which == 1 && BorrowedBody.bodyOf(player) instanceof RinneBeast now) { // out of the next pair of eyes
            List<RinneBeast> pack = pack(player).stream().sorted(Comparator.comparingInt(net.minecraft.world.entity.Entity::getId)).toList();
            RinneBeast next = pack.isEmpty() ? null : pack.get((pack.indexOf(now) + 1) % pack.size());
            if (next != null && next != now) {
                BorrowedBody.leave(player, "next");
                BorrowedBody.enter(player, next);
            }
            return false;
        }
        return true;
    }

    @Override
    public boolean hold(ServerPlayer player, ShinobiData data, int which, int ticks) {
        if (which == 1 && ticks == LOOK) {
            RinneBeast near = pack(player).stream().filter(b -> b.lentTo(player)).findFirst().orElse(null);
            if (near == null) {
                Rinnegan.tell(player, "message.noirm.rinnegan.no_beast");
            } else {
                player.stopRiding();
                RinneArts.pose(player, "far_sight", 40);
                BorrowedBody.enter(player, near);
            }
        }
        return ticks < 200;
    }

    @Override
    public void release(ServerPlayer player, ShinobiData data, int which, int ticks) {
        if (which == 0) {
            if (ticks <= 8) { // (held longer, the ring of eight speaks for itself: RinnePackets.Say)
                call(player, data, next(player, data));
            }
        } else if (ticks < LOOK) {
            send(player, data);
        }
    }

    @Override
    public boolean answers(ServerPlayer player, int which) {
        return true;
    }

    /** The one called last, or if that one is out the next that isn't. */
    private static BeastKind next(ServerPlayer player, ShinobiData data) {
        List<BeastKind> out = pack(player).stream().map(RinneBeast::kind).toList();
        int from = data.eyes().rinne().beast();
        for (int i = 0; i < BeastKind.values().length; i++) {
            BeastKind kind = BeastKind.byId(from + i);
            if (!out.contains(kind)) {
                return kind;
            }
        }
        return BeastKind.byId(from);
    }

    private static void send(ServerPlayer player, ShinobiData data) {
        if (pack(player).isEmpty()) {
            Rinnegan.tell(player, "message.noirm.rinnegan.no_beast");
            return;
        }
        ServerLevel level = player.serverLevel();
        List<RinneBeast> full = pack(player).stream().filter(b -> b.held() != null).toList();
        if (!full.isEmpty()) { // whoever hangs up there comes down first
            full.forEach(b -> b.letGo(false));
            ORDERS.remove(player);
            RinneArts.pose(player, "send", 16);
            return;
        }
        long until = level.getGameTime() + WORD;
        LivingEntity prey = RinneArms.aimed(player, SEND);
        RinneArts.pose(player, "send", 16);
        RinneArts.sound(level, player.position(), NoirmSounds.RINNE_BEAST_CALL.get(), 1.2f, 1.25f);
        if (prey != null) {
            order(player, prey);
            Rinnegan.tell(player, "message.noirm.rinnegan.beasts_sent", prey.getDisplayName());
            RinneArts.spent(player, data, RinnePath.ANIMAL, 1, SEND_REST, 1);
            return;
        }
        Vec3 eye = player.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(SEND)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
        if (hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceTo(player.position()) > 6) {
            ORDERS.put(player, new Order(null, hit.getLocation(), until));
            Rinnegan.ripple(level, hit.getLocation(), 0.2f, 3.5f, 18, 0.7f, 0.5f, RinnePath.ANIMAL.color(), RinnePackets.Ripple.FLAT);
            Rinnegan.tell(player, "message.noirm.rinnegan.beasts_there");
        } else {
            ORDERS.remove(player);
            Rinnegan.tell(player, "message.noirm.rinnegan.beasts_back");
        }
    }

    /** All of them, at that one. */
    static void order(LivingEntity caller, LivingEntity prey) {
        ORDERS.put(caller, new Order(prey, null, caller.level().getGameTime() + WORD));
        Rinnegan.ripple((ServerLevel) caller.level(), prey.position().add(0, 0.1, 0), 4f, 0.4f, 14, 0.8f, 0.5f, RinnePath.ANIMAL.color(), RinnePackets.Ripple.FLAT);
    }

    // ---------------------------------------------------------------- one mind

    private static boolean fair(LivingEntity caller, LivingEntity body) {
        return body != null && body.isAlive() && body != caller && body.level() == caller.level() && !Kin.with(caller, body) && !(body instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    private static Order word(LivingEntity caller) {
        Order order = ORDERS.get(caller);
        if (order != null && (order.until() < caller.level().getGameTime() || order.prey() != null && !fair(caller, order.prey()))) {
            ORDERS.remove(caller);
            return null;
        }
        return order;
    }

    /** Whom its caller has pointed at, or null. */
    static LivingEntity said(LivingEntity caller) {
        Order order = word(caller);
        return order == null ? null : order.prey();
    }

    /** What {@code beast} is to hunt: what its caller said, else what its caller fights, else what is after either. */
    static LivingEntity prey(LivingEntity caller, RinneBeast beast) {
        Order order = word(caller);
        if (order != null && order.prey() != null) {
            return order.prey();
        }
        LivingEntity last = caller.getLastHurtMob();
        if (fair(caller, last) && caller.tickCount - caller.getLastHurtMobTimestamp() < 200 && last.distanceTo(caller) < 48) {
            return last;
        }
        LivingEntity by = caller.getLastHurtByMob();
        if (fair(caller, by) && caller.tickCount - caller.getLastHurtByMobTimestamp() < 200 && by.distanceTo(caller) < 48) {
            return by;
        }
        if (caller instanceof Mob mob && fair(caller, mob.getTarget())) {
            return mob.getTarget();
        }
        if (beast.tickCount % 10 != 0 && beast.level().getEntity(beast.prey()) instanceof LivingEntity still && fair(caller, still)) {
            return still;
        }
        return beast.level().getEntitiesOfClass(Mob.class, beast.getBoundingBox().inflate(20), m -> m.getTarget() != null && Kin.with(caller, m.getTarget()) && fair(caller, m)).stream()
                .min(Comparator.comparingDouble(beast::distanceToSqr)).orElse(null);
    }

    /** Each has its own place: in a half ring behind whoever called them (the panda at their side), or round the spot they were sent to. */
    static Vec3 place(LivingEntity caller, RinneBeast beast, Vec3 spot) {
        List<RinneBeast> pack = pack(caller).stream().sorted(Comparator.comparingInt(net.minecraft.world.entity.Entity::getId)).toList();
        int n = Math.max(1, pack.size()), i = Math.max(0, pack.indexOf(beast));
        if (spot != null) {
            return n == 1 ? spot : spot.add(new Vec3(2.2 + 0.7 * n + beast.getBbWidth() * 0.6, 0, 0).yRot(i * net.minecraft.util.Mth.TWO_PI / n));
        }
        if (beast.kind() == BeastKind.PANDA) {
            return caller.position().add(Vec3.directionFromRotation(0, caller.yBodyRot).yRot(1.5f).scale(2.2 + beast.getBbWidth() * 0.5));
        }
        float turn = net.minecraft.util.Mth.PI + (i - (n - 1) / 2f) * Math.min(0.95f, 4.2f / n);
        return caller.position().add(Vec3.directionFromRotation(0, caller.yBodyRot).yRot(turn).scale(3 + beast.getBbWidth() * 1.1 + 0.4 * n));
    }

    /** Where they were told to wait, or null: with their caller. */
    static Vec3 spot(LivingEntity caller) {
        Order order = word(caller);
        return order == null ? null : order.spot();
    }

    // ---------------------------------------------------------------- the one that stands in the way

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void shielded(LivingAttackEvent event) {
        LivingEntity body = event.getEntity();
        if (body.level().isClientSide() || event.getAmount() <= 0 || body instanceof RinneBeast || !(body instanceof Player || body instanceof com.noirm.entity.SparringNinja)
                || event.getSource().getEntity() == null || event.getSource().getEntity() == body || Kin.with(body, event.getSource().getEntity())) {
            return;
        }
        for (RinneBeast beast : body.level().getEntitiesOfClass(RinneBeast.class, body.getBoundingBox().inflate(7), b -> b.kind() == BeastKind.PANDA && body.getUUID().equals(b.caller()))) {
            if (beast.shields(body, event.getSource(), event.getAmount())) {
                event.setCanceled(true);
                return;
            }
        }
    }

    /** The eyes have shut: so have theirs. */
    public static void release(LivingEntity caller) {
        if (BorrowedBody.bodyOf(caller) instanceof RinneBeast && caller instanceof ServerPlayer player) {
            BorrowedBody.leave(player, "back");
        }
        pack(caller).stream().filter(b -> !b.stays()).forEach(RinneBeast::sink); // (the one that stays doesn't ask what your eyes do)
        ORDERS.remove(caller);
    }

    @Override
    public void tick(ServerPlayer player, ShinobiData data) {
        if (player.tickCount % 20 == 0 && !data.eyes().isRinneOpen()) {
            List<RinneBeast> pack = pack(player);
            if (pack.stream().anyMatch(b -> !b.stays())) {
                release(player);
            }
        }
        if (player.tickCount % 100 == 0 && data.eyes().rinne().stays() >= 0) {
            long now = player.serverLevel().getGameTime();
            if (pack(player).stream().anyMatch(RinneBeast::stays)) {
                FELL.put(player, now);
            } else if (now - FELL.computeIfAbsent(player, p -> now) > HEALS) {
                back(player, 1);
            }
        }
    }

    @Override
    public void forget(ServerPlayer player) {
        release(player);
    }
}
