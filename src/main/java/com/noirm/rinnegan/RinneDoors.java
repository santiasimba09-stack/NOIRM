package com.noirm.rinnegan;

import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/** The one eye's second power: which door is opened, from where, and what it costs. The door itself is {@link RinneDoor}. */
public final class RinneDoors {
    /** Ticks a door stays (and stays when the eye is {@link RinneTrade#MASTERED}), ticks the eye then rests, and the chakra it takes. */
    public static final int STAYS = 400, STAYS_LONG = 800, REST = 900;
    private static final float COST = 40f;

    private RinneDoors() {}

    /** {@code player} asks for the door to {@code index} on their ring (-1: where the last one led). */
    public static void ask(ServerPlayer player, ShinobiData data, int index) {
        RinneData rinne = data.eyes().rinne();
        if (rinne.eyes() != RinneData.Eyes.ONE || data.eyes().isBlind(com.noirm.dojutsu.EyeSide.LEFT) || com.noirm.combat.CombatSystem.isStaggered(player)) {
            return;
        }
        if (!data.eyes().isRinneOpen()) {
            Rinnegan.turn(player, data, rinne.path());
        }
        int which = index < 0 ? rinne.lastDoor() : index;
        List<DoorPlaces.Place> all = DoorPlaces.of(player, rinne);
        if (which < 0 || which >= all.size()) {
            return;
        }
        DoorPlaces.Place place = all.get(which);
        if (!place.known() && place.kind() == DoorPlaces.Kind.KEPT) { // an empty one: this very place is kept
            keep(player, data, which);
            return;
        }
        long now = player.level().getGameTime();
        int rest = rinne.doorRest(now);
        if (!place.known()) {
            Rinnegan.tell(player, "message.noirm.rinnegan.door.unseen");
        } else if (rest > 0 && !player.getAbilities().instabuild) {
            Rinnegan.tell(player, "message.noirm.rinnegan.rests", Mth.ceil(rest / 20f));
        } else if (!DoorPlaces.allows(player.level())) {
            Rinnegan.tell(player, "message.noirm.rinnegan.door.closed");
        } else {
            Vec3 at = before(player);
            if (at == null) {
                Rinnegan.tell(player, "message.noirm.rinnegan.door.no_room");
            } else if (!data.tryConsumeChakra(COST)) {
                Rinnegan.tell(player, "message.noirm.no_chakra");
            } else {
                boolean mastered = Rinnegan.grownOwn(rinne) >= RinneTrade.MASTERED;
                open(player, at, DoorPlaces.goal(place), mastered ? STAYS_LONG : STAYS);
                rinne.opened(which, now, Math.round(REST * (mastered ? 0.7f : 1f)));
                rinne.useOwn(3);
                Rinnegan.changed(player, data);
            }
        }
    }

    /** The other side was never found: what the door took is given back. */
    static void lost(ServerPlayer player) {
        Rinnegan.tell(player, "message.noirm.rinnegan.door.lost");
        com.noirm.player.ShinobiCapability.get(player).ifPresent(data -> {
            RinneData rinne = data.eyes().rinne();
            long now = player.level().getGameTime();
            if (rinne.doorRest(now) > 0) {
                data.setChakra(data.getChakra() + COST);
                rinne.opened(rinne.lastDoor(), now, 0);
                Rinnegan.changed(player, data);
            }
        });
    }

    /** A door to {@code place} before {@code player}, for nothing. Null where none can stand. */
    public static RinneDoor open(ServerPlayer player, DoorPlaces.Place place, int stays) {
        Vec3 at = DoorPlaces.allows(player.level()) ? before(player) : null;
        return at == null ? null : open(player, at, DoorPlaces.goal(place), stays);
    }

    /** The door itself, whoever makes it; one they had open shuts. */
    public static RinneDoor open(ServerPlayer player, Vec3 at, DoorPlaces.Goal goal, int stays) {
        for (ServerLevel level : player.server.getAllLevels()) {
            RinneDoor old = RinneDoor.of(level, player.getUUID());
            if (old != null) {
                old.shut();
            }
        }
        RinneArts.pose(player, "door", 24);
        return RinneDoor.open(player, at, Mth.wrapDegrees(player.getYRot() + 180f), goal, stays);
    }

    /** This place is kept as number {@code which} of the ring. */
    public static void keep(ServerPlayer player, ShinobiData data, int which) {
        if (which < 3 || which >= 3 + DoorPlaces.KEEPS) {
            return;
        }
        if (!DoorPlaces.allows(player.level())) {
            Rinnegan.tell(player, "message.noirm.rinnegan.door.closed");
            return;
        }
        data.eyes().rinne().keep(which - 3, DoorPlaces.here(player));
        Rinnegan.tell(player, "message.noirm.rinnegan.door.kept");
        Rinnegan.ripple(player.serverLevel(), player.position(), 0.3f, 5f, 18, 0.8f, 0.7f, RinnePath.DEVA.color(), RinnePackets.Ripple.FLAT);
        RinneArts.sound(player.serverLevel(), player.position(), com.noirm.sound.NoirmSounds.RINNE_TURN.get(), 0.8f, 1.2f);
        Rinnegan.changed(player, data);
    }

    public static void forget(ServerPlayer player, ShinobiData data, int which) {
        if (which >= 3 && which < 3 + DoorPlaces.KEEPS) {
            data.eyes().rinne().keep(which - 3, null);
            Rinnegan.changed(player, data);
        }
    }

    /** Where a door can stand before {@code player}: on the ground there, or in the air where there is none. Null: no room. */
    static Vec3 before(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 way = Vec3.directionFromRotation(0, player.getYRot());
        for (double far : new double[] {2.9, 2.3, 1.7}) {
            Vec3 at = player.position().add(way.scale(far));
            double y = floor(level, at);
            Vec3 stands = new Vec3(at.x, Double.isNaN(y) ? player.getY() : y, at.z);
            if (level.noCollision(player, new AABB(stands.x - 0.45, stands.y + 0.05, stands.z - 0.45, stands.x + 0.45, stands.y + 2.4, stands.z + 0.45))) {
                return stands;
            }
        }
        return null;
    }

    private static double floor(ServerLevel level, Vec3 at) {
        for (int dy = 1; dy >= -3; dy--) {
            BlockPos pos = BlockPos.containing(at.x, at.y + dy - 0.01, at.z);
            VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                double top = pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
                BlockPos over = BlockPos.containing(at.x, top + 0.01, at.z);
                if (top <= at.y + 1.3 && level.getBlockState(over).getCollisionShape(level, over).isEmpty()) {
                    return top;
                }
            }
        }
        return Double.NaN;
    }

    /** What is on the ring now, for the one who turns it. */
    static void send(ServerPlayer player, RinneData rinne) {
        if (rinne.eyes() == RinneData.Eyes.ONE) {
            long now = player.level().getGameTime();
            NoirmNetwork.sendToPlayer(player, new RinnePackets.Doors(DoorPlaces.of(player, rinne), rinne.lastDoor(), rinne.doorRest(now), rinne.doorFor()));
        }
    }

    /** The name of a place, for messages. */
    public static Component name(DoorPlaces.Place place) {
        return switch (place.kind()) {
            case HOME -> Component.translatable("door.noirm.home");
            case END -> Component.translatable("door.noirm.end");
            case WORLD -> Component.translatable(place.level() == net.minecraft.world.level.Level.NETHER ? "door.noirm.nether" : "door.noirm.overworld");
            case KEPT -> place.known() ? Component.translatable("biome." + place.biome().replace(':', '.')) : Component.translatable("door.noirm.empty");
        };
    }
}
