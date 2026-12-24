package com.noirm.rinnegan;

import com.noirm.combat.CombatSystem;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What two ringed eyes can do of their own, whatever path they are turned to: crouched and the first key, the shadows nobody sees
 * ({@link RinneShades}); crouched and the second, the stars ({@link RinneStar}).
 */
public final class RinneOwn {
    /** The hand is up for this long before a star answers; the shadows go home when the key is held this long. */
    public static final int RAISED = 30, HOME = 16;
    public static final int SHADES_REST = 900, STARS_REST = 3600;
    public static final float SHADES_SHARE = 0.25f, STARS_SHARE = 0.70f;
    public static final double STAR_REACH = 170;

    private static final class Held {
        final int which;
        int ticks;

        Held(int which) {
            this.which = which;
        }
    }

    private static final Map<UUID, Held> HELD = new HashMap<>();

    private RinneOwn() {}

    static boolean holds(ServerPlayer player) {
        return HELD.containsKey(player.getUUID());
    }

    /** {@code which}: 0 the shadows, 1 the stars. */
    static void press(ServerPlayer player, ShinobiData data, int which, boolean down) {
        if (!down) {
            release(player, data, which);
            return;
        }
        RinneData rinne = data.eyes().rinne();
        long now = player.level().getGameTime();
        boolean out = which == 0 && !RinneShades.of(player).isEmpty();
        int rest = rinne.ownRest(which, now);
        if (rest > 0 && !out && !player.getAbilities().instabuild) {
            Rinnegan.tell(player, "message.noirm.rinnegan.rests", Mth.ceil(rest / 20f));
            return;
        }
        if (which == 0 && !out) {
            if (!data.tryConsumeChakra(data.getMaxChakra() * SHADES_SHARE)) {
                Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
                return;
            }
            float grown = Rinnegan.grownOwn(rinne);
            int lives = Math.round(Mth.lerp(grown, RinneShades.SHORT, RinneShades.LONG));
            RinneShades.rise(player, RinneShades.count(grown), Rinnegan.power(player) * (1f + 0.5f * grown), lives);
            RinneArts.pose(player, "shades", 34);
            rinne.restOwn(0, now, SHADES_REST + lives);
            rinne.useOwn(3);
            RinneMastery.usedOwn(player);
            Rinnegan.changed(player, data);
            return;
        }
        if (which == 1) {
            if (!player.serverLevel().canSeeSky(net.minecraft.core.BlockPos.containing(aim(player)).above()) && player.serverLevel().dimensionType().hasCeiling()) {
                Rinnegan.tell(player, "message.noirm.rinnegan.no_sky");
                return;
            }
            RinneArts.pose(player, "star", 400);
            RinneArts.sound(player.serverLevel(), player.position(), NoirmSounds.RINNE_TURN.get(), 0.9f, 0.55f);
        }
        HELD.put(player.getUUID(), new Held(which));
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.HOLD, 100 + which, ""));
    }

    static Vec3 aim(ServerPlayer player) {
        Vec3 at = RinneArts.aim(player, STAR_REACH), way = player.getLookAngle().multiply(1, 0, 1);
        double near = RinneStar.crater(Rinnegan.grownOwn(ShinobiCapability.get(player).map(d -> d.eyes().rinne()).orElseGet(RinneData::new)), 0) * 1.25;
        if (at.subtract(player.position()).horizontalDistance() >= near || way.lengthSqr() < 0.0004) {
            return at;
        }
        // not on your own head because a wall or the ground before your feet was in the way
        Vec3 out = player.position().add(way.normalize().scale(near));
        int top = player.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(out.x), Mth.floor(out.z));
        return new Vec3(out.x, top, out.z);
    }

    static void tick(ServerPlayer player, ShinobiData data) {
        Held held = HELD.get(player.getUUID());
        if (held == null) {
            return;
        }
        held.ticks++;
        if (CombatSystem.isStaggered(player) || !data.eyes().isRinneOpen() || !player.isAlive()) {
            letGo(player);
            return;
        }
        if (held.which == 1 && held.ticks % 12 == 6) { // where it will be
            float grown = Rinnegan.grownOwn(data.eyes().rinne()), ground = RinneStar.crater(grown, 0), t = Mth.clamp(held.ticks / (float) RAISED, 0f, 1f);
            Rinnegan.ripple(player.serverLevel(), aim(player).add(0, 0.3, 0), ground, ground * (0.94f - 0.4f * t), 16, 0.4f, 1f, 0xFFE9C0, RinnePackets.Ripple.FLAT);
        }
        if (held.which == 0 && held.ticks == HOME) {
            RinneShades.home(player);
            RinneArts.pose(player, "rest", 8);
            letGo(player);
        }
    }

    static void letGo(ServerPlayer player) {
        if (HELD.remove(player.getUUID()) != null) {
            NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.LET, 0, ""));
            RinneArts.pose(player, "rest", 8);
        }
    }

    private static void release(ServerPlayer player, ShinobiData data, int which) {
        Held held = HELD.get(player.getUUID());
        if (held == null || held.which != which) {
            return;
        }
        letGo(player);
        if (which == 0) { // at them
            order(player);
            return;
        }
        if (held.ticks < RAISED) {
            return;
        }
        if (!data.tryConsumeChakra(data.getMaxChakra() * STARS_SHARE)) {
            Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            return;
        }
        RinneData rinne = data.eyes().rinne();
        RinneArts.pose(player, "star_falls", 40);
        RinneStar.call(player, aim(player), Rinnegan.power(player), Rinnegan.grownOwn(rinne));
        RinneArts.quiet(player, 130);
        rinne.did(RinneDeed.STARS, RinneStar.count(Rinnegan.grownOwn(rinne)));
        rinne.restOwn(1, player.level().getGameTime(), STARS_REST);
        rinne.useOwn(6);
        RinneMastery.usedOwn(player);
        Rinnegan.changed(player, data);
    }

    /** At somebody: all on them. At the ground: keep that place. Before your own feet, or at the sky: back to you. */
    private static void order(ServerPlayer player) {
        LivingEntity prey = RinneArms.aimed(player, 64);
        RinneArts.pose(player, "send", 16);
        if (prey != null) {
            RinneShades.send(player, prey);
            Rinnegan.tell(player, "message.noirm.rinnegan.shades_on", prey.getDisplayName());
            return;
        }
        net.minecraft.world.phys.HitResult hit = player.pick(48, 1f, false);
        boolean ground = hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && hit.getLocation().distanceTo(player.position()) > 3.5;
        RinneShades.keep(player, ground ? hit.getLocation() : null);
        if (ground) {
            Rinnegan.ripple(player.serverLevel(), hit.getLocation().add(0, 0.1, 0), 4f, 0.4f, 18, 0.5f, 0.6f, 0xFFFFFF, RinnePackets.Ripple.FLAT);
        }
        Rinnegan.tell(player, ground ? "message.noirm.rinnegan.shades_keep" : "message.noirm.rinnegan.shades_back");
    }

    static void forget(ServerPlayer player) {
        HELD.remove(player.getUUID());
    }
}
