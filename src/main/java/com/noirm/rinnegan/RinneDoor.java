package com.noirm.rinnegan;

import com.noirm.network.NoirmNetwork;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.ITeleporter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * A door in the air: a disc of black water that stands on its edge, and another one just like it somewhere else. While the other
 * place is looked for the water stays black; then it clears, and what is seen in it is that very place ({@link DoorSight}). Whatever
 * goes in at one side comes out of the other with the way it was going: people, arrows, and whoever is after you.
 */
public class RinneDoor extends Entity {
    /** Half its width and half its height, and how high over the ground its lower edge hangs. */
    public static final float WIDE = 1.35f, TALL = 1.85f, LIFT = 0.04f;
    /** Ticks it takes to open and to shut, and how long the other side is looked for before it gives up. */
    public static final int OPENS = 16, SHUTS = 14, PATIENCE = 600;
    private static final EntityDataAccessor<Float> FACING = SynchedEntityData.defineId(RinneDoor.class, EntityDataSerializers.FLOAT);
    /** The game times at which it opened, at which its water cleared (0: not yet), and at which it shuts. */
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(RinneDoor.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> CLEAR = SynchedEntityData.defineId(RinneDoor.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> UNTIL = SynchedEntityData.defineId(RinneDoor.class, EntityDataSerializers.LONG);
    private static final TicketType<ChunkPos> TICKET = TicketType.create("noirm_door", Comparator.comparingLong(ChunkPos::toLong), 100);
    /** Whoever has just come through any door isn't taken back by it at once (game time until which). */
    private static final Map<UUID, Long> THROUGH = new HashMap<>();

    private UUID owner;
    private RinneDoor other;
    /** Where the other side is to be, while it is still being looked for. */
    private DoorPlaces.Goal goal;
    private int looked, stays, waited;
    private DoorSight sight;
    /** How far before (+) or behind (-) the water everybody near was a tick ago. */
    private final Map<Integer, Double> before = new HashMap<>();
    /** Those who go in after somebody, and until when. */
    private final Map<Mob, Long> after = new HashMap<>();

    public RinneDoor(EntityType<? extends RinneDoor> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        noCulling = true;
    }

    // ---------------------------------------------------------------- it is made

    /** The one {@code owner} has open in {@code level}, or null. */
    public static RinneDoor of(ServerLevel level, UUID owner) {
        for (Entity e : level.getAllEntities()) {
            if (e instanceof RinneDoor door && owner.equals(door.owner) && !door.isRemoved()) {
                return door;
            }
        }
        return null;
    }

    /** Opens one at {@code at} (the ground under it), its front to {@code facing}, that leads to {@code goal} for {@code stays} ticks. */
    public static RinneDoor open(LivingEntity maker, Vec3 at, float facing, DoorPlaces.Goal goal, int stays) {
        ServerLevel level = (ServerLevel) maker.level();
        RinneDoor door = make(level, maker.getUUID(), at, facing);
        if (door != null) {
            door.goal = goal;
            door.stays = stays;
            door.entityData.set(UNTIL, level.getGameTime() + PATIENCE + 20);
        }
        return door;
    }

    private static RinneDoor make(ServerLevel level, UUID owner, Vec3 at, float facing) {
        RinneDoor door = RinneThings.DOOR.get().create(level);
        if (door == null) {
            return null;
        }
        door.owner = owner;
        door.setPos(at);
        door.entityData.set(FACING, facing);
        door.entityData.set(SINCE, level.getGameTime());
        level.addFreshEntity(door);
        RinneArts.sound(level, door.middle(), NoirmSounds.RINNE_DOOR.get(), 1.6f, 1f);
        Rinnegan.ripple(level, door.middle(), 0.3f, 9f, 18, 0.8f, 1.1f, RinnePath.DEVA.color(), 0);
        return door;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(FACING, 0f);
        entityData.define(SINCE, 0L);
        entityData.define(CLEAR, 0L);
        entityData.define(UNTIL, 0L);
    }

    /** The way its front looks (degrees, as a body's turn). */
    public float facing() {
        return entityData.get(FACING);
    }

    public Vec3 middle() {
        return position().add(0, LIFT + TALL, 0);
    }

    /** How far open it is, 0 to 1. */
    public float openness(float partial) {
        float now = level().getGameTime() + partial, in = Mth.clamp((now - entityData.get(SINCE)) / OPENS, 0f, 1f), out = Mth.clamp((entityData.get(UNTIL) - now) / SHUTS, 0f, 1f);
        in = 1 - (1 - in) * (1 - in) * (1 - in);
        return in * out * out * (3 - 2 * out);
    }

    /** How far the water has cleared, 0 to 1. */
    public float clearness(float partial) {
        long since = entityData.get(CLEAR);
        return since == 0 ? 0f : Mth.clamp((level().getGameTime() + partial - since) / 22f, 0f, 1f);
    }

    /** How many blocks round this door are shown in the other one, or -1 while they are still being looked at. */
    public int shows() {
        return sight != null && sight.done() ? sight.count() : -1;
    }

    /** Ticks until it is gone. */
    public int left() {
        return (int) Math.max(0, entityData.get(UNTIL) - level().getGameTime());
    }

    public RinneDoor other() {
        return other;
    }

    public DoorSight sight() {
        return sight;
    }

    public UUID owner() {
        return owner;
    }

    /** It shuts now. */
    public void shut() {
        long now = level().getGameTime();
        if (entityData.get(UNTIL) > now + SHUTS) {
            entityData.set(UNTIL, now + SHUTS);
            if (other != null && !other.isRemoved()) {
                other.shut();
            }
        }
    }

    // ---------------------------------------------------------------- every tick

    @Override
    public void tick() {
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        long now = level.getGameTime();
        if (entityData.get(UNTIL) - now == SHUTS) {
            RinneArts.sound(level, middle(), NoirmSounds.RINNE_DOOR_SHUT.get(), 1.4f, 1f);
        }
        if (now >= entityData.get(UNTIL) || goal == null && other == null) {
            discard();
            return;
        }
        if (other != null && other.isRemoved()) {
            other = null;
            discard();
            return;
        }
        if (tickCount % 20 == 1) { // both sides stay awake while it is open
            hold(level, new ChunkPos(blockPosition()), 3);
            if (other != null) { // it can't wake itself
                hold((ServerLevel) other.level(), new ChunkPos(other.blockPosition()), 3);
            }
        }
        if (goal != null) {
            look(level);
        }
        if (sight != null && !sight.done() && (waited > 80 || sight.stands() || ++waited > 80)) { // a land that is still being made is waited for, but not for ever
            sight.work();
            if (sight.done() && other != null) {
                other.cleared(this);
            }
        }
        if (other != null && entityData.get(CLEAR) != 0 && openness(0f) > 0.6f) { // black water is no door yet
            swallow(level, now);
        }
    }

    static void hold(ServerLevel level, ChunkPos chunk, int far) {
        level.getChunkSource().addRegionTicket(TICKET, chunk, far, chunk);
        level.resetEmptyTime(); // a world with nobody in it stops after a while: then the door on that side would stay black
    }

    /** The other side: once its land is there, a free place on it is found, and the second door opens. */
    private void look(ServerLevel level) {
        ServerLevel there = level.getServer().getLevel(goal.level());
        if (there == null || ++looked > PATIENCE) {
            goal = null;
            if (level.getPlayerByUUID(owner) instanceof ServerPlayer player) {
                RinneDoors.lost(player);
            }
            shut();
            return;
        }
        ChunkPos chunk = new ChunkPos(BlockPos.containing(goal.at()));
        if (looked % 20 == 1) {
            hold(there, chunk, 1); // only what it needs to find its feet: a land nobody has seen yet takes long to make
        }
        if (looked < OPENS / 2) {
            return;
        }
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (there.getChunkSource().getChunkNow(chunk.x + x, chunk.z + z) == null) {
                    return;
                }
            }
        }
        DoorPlaces.Spot spot = DoorPlaces.spot(there, goal);
        goal = null;
        other = make(there, owner, spot.at(), spot.facing());
        if (other == null) {
            shut();
            return;
        }
        other.other = this;
        hold(there, new ChunkPos(other.blockPosition()), 3);
        long until = level.getGameTime() + stays;
        entityData.set(UNTIL, until);
        other.entityData.set(UNTIL, until);
        sight = new DoorSight(level, this);
        other.sight = new DoorSight(there, other);
    }

    /** What stands on the other side is known: the water clears for everybody who sees this door. */
    private void cleared(RinneDoor from) {
        entityData.set(CLEAR, level().getGameTime());
        for (ServerPlayer player : ((ServerLevel) level()).players()) {
            if (player.distanceToSqr(this) < 96 * 96) {
                tell(player);
            }
        }
        RinneArts.sound((ServerLevel) level(), middle(), NoirmSounds.RINNE_TURN.get(), 0.9f, 0.8f);
    }

    /** {@code player} is told what is to be seen in the water. */
    void tell(ServerPlayer player) {
        if (other != null && other.sight != null && other.sight.done()) {
            NoirmNetwork.sendToPlayer(player, other.sight.told(getId(), facing()));
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        tell(player);
    }

    // ---------------------------------------------------------------- going through

    /** {@code at} from this door: x to its right, y up, z before it. */
    private Vec3 from(Vec3 at) {
        Vec3 d = at.subtract(position());
        float a = facing() * Mth.DEG_TO_RAD, sin = Mth.sin(a), cos = Mth.cos(a);
        return new Vec3(d.x * cos + d.z * sin, d.y, -d.x * sin + d.z * cos);
    }

    /** A direction or a distance as it is on the other side. */
    private static Vec3 turned(Vec3 v, float by) {
        return v.yRot(-by * Mth.DEG_TO_RAD);
    }

    private void swallow(ServerLevel level, long now) {
        follow(now);
        Map<Integer, Double> seen = new HashMap<>();
        List<Entity> goes = new ArrayList<>();
        for (Entity e : level.getEntities(this, new AABB(position(), position()).inflate(3.2, 1, 3.2).expandTowards(0, 4.4, 0), RinneDoor::fits)) {
            Vec3 at = from(e.position().add(0, e.getBbHeight() * 0.5, 0));
            Double last = before.get(e.getId());
            double was = last == null ? at.z - turned(e.getDeltaMovement(), -facing()).z : last;
            seen.put(e.getId(), at.z);
            boolean crossed = was > 0 != at.z > 0;
            Vec3 on = crossed ? at.subtract(turned(e.getDeltaMovement(), -facing()).scale(Mth.clamp(at.z / (at.z - was), 0, 1))) : at; // where it met the water
            double x = on.x / (WIDE + 0.05), y = (on.y - LIFT - TALL) / (TALL + 0.25);
            if (x * x + y * y > 1 || THROUGH.getOrDefault(e.getUUID(), 0L) > now) {
                continue;
            }
            // whoever sees the water come close goes right up to it; anything else is taken by it a little before
            boolean near = !(e instanceof ServerPlayer) && Math.abs(at.z) < 0.42 && Math.abs(at.z) < Math.abs(was) - 0.004;
            if (crossed || near) {
                goes.add(e);
                seen.put(e.getId(), crossed ? was : at.z); // the side it came from
            }
        }
        before.clear();
        before.putAll(seen);
        for (Entity e : goes) {
            through(e, before.get(e.getId()) > 0);
        }
        if (now % 200 == 0) {
            THROUGH.values().removeIf(until -> until < now);
        }
    }

    private static boolean fits(Entity e) {
        return e.isAlive() && !e.isSpectator() && !e.isPassenger() && !(e instanceof RinneDoor) && !(e instanceof LittleMoon) && !(e instanceof net.minecraft.world.entity.decoration.HangingEntity)
                && e.getBbWidth() <= 2.7f && e.getBbHeight() <= 3.7f && e.canChangeDimensions() && !e.getType().is(net.minecraftforge.common.Tags.EntityTypes.BOSSES);
    }

    /** {@code e} goes in ({@code front}: from the side its maker stood on) and comes out over there. Returns it as it is there. */
    public Entity through(Entity e, boolean front) {
        if (other == null || !(level() instanceof ServerLevel here) || !(other.level() instanceof ServerLevel there)) {
            return null;
        }
        float by = Mth.wrapDegrees(other.facing() - facing() + 180f);
        Vec3 at = from(e.position());
        // over there it steps out of the side it was going to, clear of the water
        double out = e instanceof ServerPlayer ? Mth.clamp(front ? -at.z : at.z, 0.08, 1.2) : 0.55 + e.getBbWidth() * 0.5;
        double half = Math.max(0.05, WIDE - 0.2 - e.getBbWidth() * 0.5);
        Vec3 local = new Vec3(Mth.clamp(-at.x, -half, half), Math.max(0.02, at.y), front ? out : -out);
        float a = other.facing() * Mth.DEG_TO_RAD, sin = Mth.sin(a), cos = Mth.cos(a);
        Vec3 to = other.position().add(local.x * cos - local.z * sin, local.y, local.x * sin + local.z * cos);
        Vec3 speed = turned(e.getDeltaMovement(), by);
        float yaw = e.getYRot() + by, pitch = e.getXRot();
        long until = here.getGameTime() + 12;
        THROUGH.put(e.getUUID(), until);
        Rinnegan.ripple(here, e.position().add(0, 1, 0), 0.2f, 3.2f, 12, 0.7f, 0.5f, RinnePath.DEVA.color(), 0);
        RinneArts.sound(here, middle(), NoirmSounds.RINNE_DOOR_THROUGH.get(), 1f, 0.94f + random.nextFloat() * 0.12f);
        if (e instanceof LivingEntity living) {
            chased(here, living);
        }
        if (e instanceof ServerPlayer player && player.getUUID().equals(owner)) {
            RinneDoors.gone(player, this).forEach(mate -> after.put(mate, here.getGameTime() + 260));
        }
        e.ejectPassengers();
        Entity there2;
        if (e instanceof ServerPlayer player) {
            NoirmNetwork.sendToPlayer(player, new RinnePackets.DoorPass(there.dimension().location().toString(), here != there));
            player.teleportTo(there, to.x, to.y, to.z, yaw, pitch);
            player.setDeltaMovement(speed); // their own client keeps the speed it had (DoorCrossing)
            player.resetFallDistance();
            there2 = player;
        } else if (here == there) {
            e.moveTo(to.x, to.y, to.z, yaw, pitch);
            e.setYHeadRot(yaw);
            e.setDeltaMovement(speed);
            e.hurtMarked = true;
            there2 = e;
        } else {
            Entity target = e instanceof Mob mob ? mob.getTarget() : null;
            there2 = e.changeDimension(there, new ITeleporter() {
                @Override
                public PortalInfo getPortalInfo(Entity who, ServerLevel dest, Function<ServerLevel, PortalInfo> usual) {
                    return new PortalInfo(to, speed, yaw, pitch);
                }

                @Override
                public boolean isVanilla() {
                    return false;
                }

                @Override
                public boolean playTeleportSound(ServerPlayer player, ServerLevel source, ServerLevel dest) {
                    return false;
                }
            });
            if (there2 instanceof Mob mob && target instanceof LivingEntity prey && prey.level() == there) {
                mob.setTarget(prey); // it hasn't forgotten what it came for
            }
        }
        if (there2 instanceof com.noirm.entity.SparringNinja mate) {
            mate.allyState().throughUntil = 0;
        }
        if (there2 != null) {
            THROUGH.put(there2.getUUID(), until);
            other.before.put(there2.getId(), local.z);
            Rinnegan.ripple(there, to.add(0, 1, 0), 0.2f, 3.2f, 12, 0.7f, 0.5f, RinnePath.DEVA.color(), 0);
            RinneArts.sound(there, other.middle(), NoirmSounds.RINNE_DOOR_THROUGH.get(), 1f, 1.0f + random.nextFloat() * 0.12f);
        }
        return there2;
    }

    /** Whoever was after {@code gone} goes in after them. */
    private void chased(ServerLevel level, LivingEntity gone) {
        for (Mob mob : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(14, 6, 14), m -> m.getTarget() == gone && fits(m))) {
            after.put(mob, level.getGameTime() + 120);
        }
    }

    private void follow(long now) {
        for (Iterator<Map.Entry<Mob, Long>> it = after.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Mob, Long> one = it.next();
            Mob mob = one.getKey();
            if (one.getValue() < now || !mob.isAlive() || mob.level() != level()) {
                it.remove();
            } else if (now % 4 == 0) {
                Vec3 at = from(mob.position()), beyond = position().add(turned(new Vec3(0, 0, at.z > 0 ? -1.2 : 1.2), facing()));
                mob.getNavigation().moveTo(beyond.x, beyond.y, beyond.z, 1.25);
                if (Math.abs(at.z) < 1.6 && Math.abs(at.x) < WIDE) { // the last step the path doesn't take
                    mob.getMoveControl().setWantedPosition(beyond.x, beyond.y, beyond.z, 1.25);
                }
            }
        }
    }

    // ---------------------------------------------------------------- what it is not

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false; // it never outlives the world being shut
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
