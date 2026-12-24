package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.ally.CrewBrain;
import com.noirm.ally.CrewPackets;
import com.noirm.ally.Order;
import com.noirm.entity.SparringNinja;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** The one eye's second power: which door is opened, from where, and what it costs. The door itself is {@link RinneDoor}. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneDoors {
    /** Ticks a door stays (and stays when the eye is {@link RinneTrade#MASTERED}), ticks the eye then rests, and the chakra it takes. */
    public static final int STAYS = 400, STAYS_LONG = 800, REST = 900;
    private static final float COST = 40f;
    /** How long the crew has to walk through after you (ticks). */
    private static final int COMES = 260;
    private static final String WAITS = "noirm_door_waits";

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
            } else if (!data.tryConsumeChakra(COST * share(rinne))) {
                Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            } else {
                boolean mastered = Rinnegan.grownOwn(rinne) >= RinneTrade.MASTERED;
                open(player, at, DoorPlaces.goal(place), mastered ? STAYS_LONG : STAYS);
                rinne.opened(which, now, Math.round(REST * (mastered ? 0.7f : 1f) * share(rinne)));
                rinne.useOwn(3);
                RinneMastery.usedOwn(player);
                Rinnegan.changed(player, data);
            }
        }
    }

    /** The eye that was asked to see opens them for less. */
    private static float share(RinneData rinne) {
        return rinne.gift() == SageGift.SEE ? SageGift.SEE_DOORS : 1f;
    }

    /** The other side was never found: what the door took is given back. */
    static void lost(ServerPlayer player) {
        Rinnegan.tell(player, "message.noirm.rinnegan.door.lost");
        com.noirm.player.ShinobiCapability.get(player).ifPresent(data -> {
            RinneData rinne = data.eyes().rinne();
            long now = player.level().getGameTime();
            if (rinne.doorRest(now) > 0) {
                data.setChakra(data.getChakra() + COST * share(rinne));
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

    /** Where a door can stand before {@code player}: where they can walk to it, or else in the air where there is no ground. Null: no room. */
    static Vec3 before(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 way = Vec3.directionFromRotation(0, player.getYRot()), foot = player.position();
        for (int i = player.onGround() ? 0 : 1; i < 2; i++) {
            for (double far : new double[] {2.9, 2.3, 1.7, 1.2}) {
                if (i == 0 && !leads(level, foot, way, far)) {
                    continue; // a brink on the way: nearer, then
                }
                Vec3 at = foot.add(way.scale(far));
                double y = floor(level, at);
                Vec3 stands = new Vec3(at.x, Double.isNaN(y) ? foot.y : y, at.z);
                if (level.noCollision(player, new AABB(stands.x - 0.45, stands.y + 0.05, stands.z - 0.45, stands.x + 0.45, stands.y + 2.4, stands.z + 0.45))) {
                    return stands;
                }
            }
        }
        return null;
    }

    /** Does the ground lead {@code far} blocks on, with no step deeper than one block? */
    private static boolean leads(ServerLevel level, Vec3 foot, Vec3 way, double far) {
        double y = foot.y;
        for (double d = 0.4; d <= far + 0.2; d += 0.4) {
            Vec3 at = foot.add(way.scale(d));
            double next = floor(level, new Vec3(at.x, y, at.z));
            if (Double.isNaN(next) || y - next > 1.05) {
                return false;
            }
            y = next;
        }
        return true;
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
            NoirmNetwork.sendToPlayer(player, new RinnePackets.Doors(DoorPlaces.of(player, rinne), rinne.lastDoor(), rinne.doorRest(now), rinne.doorFor(), followers(player).size(), rinne.doorCrew()));
        }
    }

    /** Those who follow {@code player} here: they come along, or they are told to wait. */
    static List<SparringNinja> followers(ServerPlayer player) {
        return CrewPackets.loaded(player).stream().filter(n -> n.isAlive() && n.level() == player.level() && n.distanceTo(player) < 40 && n.order() == Order.FOLLOW && !RinneSix.is(n)).toList();
    }

    static void crew(ServerPlayer player, ShinobiData data, boolean comes) {
        data.eyes().rinne().doorCrew(comes);
    }

    /** {@code player} goes through: their crew is told to follow, or to stay. Returns those who come. */
    static List<Mob> gone(ServerPlayer player, RinneDoor door) {
        List<SparringNinja> crew = followers(player);
        boolean comes = com.noirm.player.ShinobiCapability.get(player).map(d -> d.eyes().rinne().doorCrew()).orElse(true);
        if (!comes) {
            for (SparringNinja mate : crew) {
                CrewBrain.giveOrder(mate, Order.WAIT, null);
                mate.getPersistentData().putBoolean(WAITS, true);
            }
            if (!crew.isEmpty()) {
                Rinnegan.tell(player, "message.noirm.rinnegan.door.waits");
            }
            return List.of();
        }
        List<Mob> out = new ArrayList<>(crew);
        crew.forEach(mate -> mate.allyState().throughUntil = player.level().getGameTime() + Math.min(COMES, door.left()));
        out.addAll(player.serverLevel().getEntitiesOfClass(TamableAnimal.class, player.getBoundingBox().inflate(20), pet -> pet.isAlive() && pet.isOwnedBy(player) && !pet.isOrderedToSit()));
        return out;
    }

    /** Whoever was told to wait before a door follows again once you are back. */
    @SubscribeEvent
    public static void backAgain(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && player.tickCount % 40 == 7) {
            for (SparringNinja mate : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(12), n -> n.getPersistentData().getBoolean(WAITS))) {
                if (mate.order() != Order.WAIT) { // told something else since
                    mate.getPersistentData().remove(WAITS);
                } else if (player.getUUID().equals(mate.leaderId())) {
                    mate.getPersistentData().remove(WAITS);
                    CrewBrain.giveOrder(mate, Order.FOLLOW, player);
                }
            }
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
