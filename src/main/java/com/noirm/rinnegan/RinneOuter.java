package com.noirm.rinnegan;

import com.noirm.genjutsu.BorrowedBody;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Outer Path, the middle of the wheel. The first key throws a black rod; held, six of those you beat stand up ({@link RinneSix}), and
 * once they stand it is the ring of their faces. The second brings back whoever fell where you look, or with every bit of your chakra
 * everybody who fell round you ({@link RinneReturn}); held, the husk comes up behind you ({@link RinneHusk}), and while it sits there the
 * same key says where it breathes, and held sends it back down.
 */
public final class RinneOuter implements PathArt {
    static final float ROD_COST = 8f, ONE_SHARE = 0.4f, HUSK_SHARE = 0.6f;
    /** Ticks of rest; the husk's own runs beside the others, so that nobody waits for a friend because of it. */
    static final int ROD_REST = 7, SIX_REST = 100, ONE_REST = 200, ALL_REST = 2400, HUSK_REST = 2400;
    /** Held so long, the six get up; held so long, the husk does. */
    static final int RAISES = 24, CALLS = 30;
    /** So many have to have fallen near for everybody to be meant, and so full one has to be. */
    static final int MANY = 5;
    static final float FULL = 0.95f;
    static final double SEES = 64;

    private static final Map<UUID, Long> HUSKS = new HashMap<>();
    /** When somebody was asked whether they mean everybody; the second tap within so many ticks is a yes. */
    private static final Map<UUID, Long> ASKED = new HashMap<>();
    private static final int SURE = 80;

    @Override
    public boolean answers(ServerPlayer player, int which) {
        return which == 1; // the husk listens, and it may be called while the dead rest
    }

    @Override
    public boolean press(ServerPlayer player, ShinobiData data, int which) {
        return which != 1 || !RinneSix.next(player, data); // out of the next pair of eyes
    }

    @Override
    public boolean hold(ServerPlayer player, ShinobiData data, int which, int ticks) {
        if (which == 0) {
            if (ticks == RinneArts.TAP + 1 && !RinneSix.any(player)) {
                RinneArts.pose(player, "six", 60);
            }
            return ticks < RAISES;
        }
        if (ticks == RinneArts.TAP + 1 && RinneHusk.of(player) == null) {
            RinneArts.pose(player, "husk", 60);
            Rinnegan.ripple(player.serverLevel(), player.position().add(0, 0.1, 0), 14f, 0.5f, 22, 0.8f, 1.2f, RinnePath.OUTER.color(), RinnePackets.Ripple.FLAT);
        }
        return ticks < CALLS;
    }

    @Override
    public void release(ServerPlayer player, ShinobiData data, int which, int ticks) {
        ServerLevel level = player.serverLevel();
        if (which == 0) {
            if (ticks <= RinneArts.TAP) {
                rod(player, data);
            } else if (RinneSix.any(player)) {
                RinneSix.ask(player, data, -1);
            } else if (ticks < RAISES) {
                RinneArts.pose(player, "rest", 8);
            } else if (RinneSix.raise(player, data)) {
                RinneArts.spent(player, data, RinnePath.OUTER, 0, SIX_REST, 5);
            }
            return;
        }
        RinneHusk husk = RinneHusk.of(player);
        if (husk != null) {
            if (ticks <= RinneArts.TAP) {
                LivingEntity seen = eyes(player), prey = RinneArms.aimed(seen, 90);
                husk.tell(prey, RinneArts.aim(seen, 90));
                RinneArts.pose(player, "send", 16);
            } else if (ticks >= CALLS) {
                husk.sink();
                RinneArts.pose(player, "send", 16);
            }
            return;
        }
        if (ticks <= RinneArts.TAP) {
            bring(player, data);
        } else if (ticks < CALLS) {
            RinneArts.pose(player, "rest", 8);
        } else {
            long waits = HUSKS.getOrDefault(player.getUUID(), 0L) - level.getGameTime();
            Vec3 at = RinneHusk.place(player);
            if (waits > 0 && !player.getAbilities().instabuild) {
                Rinnegan.tell(player, "message.noirm.rinnegan.rests", net.minecraft.util.Mth.ceil(waits / 20f));
            } else if (at == null) {
                Rinnegan.tell(player, "message.noirm.rinnegan.husk_room");
            } else if (!data.tryConsumeChakra(data.getMaxChakra() * HUSK_SHARE)) {
                Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            } else {
                RinneHusk.call(player, at, Rinnegan.power(player));
                RinneArts.quiet(player, 110);
                HUSKS.put(player.getUUID(), level.getGameTime() + RinneHusk.WAKES + RinneHusk.SITS + Math.round(HUSK_REST * Rinnegan.restScale(data.eyes().rinne())));
                RinneArts.spent(player, data, RinnePath.OUTER, 1, 0, 6);
            }
        }
    }

    /** Whoever they look out of. */
    private static LivingEntity eyes(ServerPlayer player) {
        LivingEntity body = BorrowedBody.bodyOf(player);
        return body != null && RinneSix.is(body) ? body : player;
    }

    private static void rod(ServerPlayer player, ShinobiData data) {
        if (!data.tryConsumeChakra(ROD_COST)) {
            Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            return;
        }
        LivingEntity by = eyes(player);
        throwRod(by, Rinnegan.power(player));
        if (RinneMastery.rings(data.eyes().rinne(), RinnePath.OUTER) >= 1) { // two more, a breath later and from the other side
            RinneClock.later(player.serverLevel(), 2, () -> fly(by, Rinnegan.power(player), -0.45, 0.10));
            RinneClock.later(player.serverLevel(), 4, () -> fly(by, Rinnegan.power(player), 0.75, 0.25));
        }
        RinneArts.spent(player, data, RinnePath.OUTER, 0, ROD_REST, player.getRandom().nextInt(3) == 0 ? 1 : 0);
    }

    /** For anyone with these eyes. */
    static void throwRod(LivingEntity by, float power) {
        RinneArts.pose(by, "rod", 14);
        fly(by, power, 0.3, -0.25);
    }

    private static void fly(LivingEntity by, float power, double aside, double over) {
        if (!by.isAlive()) {
            return;
        }
        LivingEntity prey = RinneArms.aimed(by, 48);
        Vec3 look = by.getLookAngle(), side = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 from = by.getEyePosition().add(look.scale(0.7)).add(side.scale(aside)).add(0, over, 0);
        Vec3 to = prey != null ? prey.getBoundingBox().getCenter().add(prey.getDeltaMovement().multiply(1, 0, 1).scale(prey.distanceTo(by) / RinneRod.SPEED)) : RinneArts.aim(by, 60);
        RinneRod.fly(by, from, to.subtract(from).normalize(), power);
        RinneArts.sound((ServerLevel) by.level(), by.position(), com.noirm.sound.NoirmSounds.RINNE_ROD.get(), 0.9f, 1.2f);
    }

    /** Whoever fell where they look; or everybody. */
    private static void bring(ServerPlayer player, ShinobiData data) {
        ServerLevel level = player.serverLevel();
        int rest = data.eyes().rinne().rest(RinnePath.OUTER, 1, level.getGameTime());
        if (rest > 0 && !player.getAbilities().instabuild) {
            Rinnegan.tell(player, "message.noirm.rinnegan.rests", net.minecraft.util.Mth.ceil(rest / 20f));
            return;
        }
        WheelDead dead = WheelDead.of(player.server);
        List<WheelDead.Dead> round = dead.near(level, player.position(), SEES);
        if (round.isEmpty()) {
            Rinnegan.tell(player, "message.noirm.rinnegan.nobody_fell");
            return;
        }
        WheelDead.Dead one = RinneReturn.looked(eyes(player), round);
        if (one == null && round.size() >= MANY) {
            boolean half = RinneMastery.rings(data.eyes().rinne(), RinnePath.OUTER) >= 4; // the fourth ring: half of it is enough
            if (data.getChakra() < data.getMaxChakra() * (half ? 0.5f : FULL)) {
                Rinnegan.tell(player, "message.noirm.rinnegan.all_needs", round.size());
                return;
            }
            if (level.getGameTime() - ASKED.getOrDefault(player.getUUID(), -1000L) > SURE) { // everything they have, and whoever they killed: once is not enough
                ASKED.put(player.getUUID(), level.getGameTime());
                RinneArts.sound(level, player.position(), com.noirm.sound.NoirmSounds.RINNE_BOWL.get(), 1f, 0.8f);
                Rinnegan.tell(player, "message.noirm.rinnegan.all_sure", round.size());
                return;
            }
            ASKED.remove(player.getUUID());
            data.setChakra(half ? data.getChakra() - data.getMaxChakra() * 0.5f : 0);
            RinneReturn.everybody(player, round);
            RinneArts.spent(player, data, RinnePath.OUTER, 1, ALL_REST, 10);
            return;
        }
        if (one == null) {
            one = round.get(0);
        }
        if (!data.tryConsumeChakra(data.getMaxChakra() * ONE_SHARE)) {
            Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            return;
        }
        RinneArts.pose(player, "bring", 60);
        RinneReturn.bring(player, one, 0);
        RinneArts.spent(player, data, RinnePath.OUTER, 1, ONE_REST, 4);
    }

    /** Whoever wears the rings on this path sees where people fell. */
    @Override
    public void tick(ServerPlayer player, ShinobiData data) {
        if (player.tickCount % 20 != 0 || player.connection == null) {
            return;
        }
        boolean sees = data.eyes().isRinneOpen() && data.eyes().rinne().path() == RinnePath.OUTER;
        if (sees || player.getPersistentData().getBoolean(SAW)) {
            List<WheelDead.Dead> round = sees ? WheelDead.of(player.server).near(player.serverLevel(), player.position(), SEES) : List.of();
            round = round.subList(0, Math.min(60, round.size()));
            NoirmNetwork.sendToPlayer(player, new RinnePackets.Fallen(round.stream().map(WheelDead.Dead::at).toList(), round.stream().map(d -> (Component) Component.literal(d.name())).toList()));
            player.getPersistentData().putBoolean(SAW, !round.isEmpty());
        }
    }

    private static final String SAW = "noirm_saw_fallen";

    @Override
    public void forget(ServerPlayer player) {
        HUSKS.remove(player.getUUID());
    }
}
