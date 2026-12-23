package com.noirm.rinnegan;

import com.noirm.combat.CombatSystem;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The little moon. A black seed leaves the hands and hangs in the sky; the land under it comes loose and closes round it, block by
 * block, until a small moon of that very land hangs there. It is real: it can be climbed, dug into and stood on. Whoever was
 * near is drawn into the hollow at its heart. It stays until its time is over, or until its maker brings it down.
 */
public class LittleMoon extends Entity {
    public enum Phase {SEED, GATHER, WHOLE, FALL}

    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(LittleMoon.class, EntityDataSerializers.INT);
    /** The game time at which the phase began. */
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(LittleMoon.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(LittleMoon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> FROM = SynchedEntityData.defineId(LittleMoon.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> TO = SynchedEntityData.defineId(LittleMoon.class, EntityDataSerializers.VECTOR3);
    /** Ticks the seed rises, the ground gathers, and the whole thing falls. */
    public static final int RISES = 34, GATHERS = 150, FALLS = 46;
    /** How high it hangs over the land it is made of, how wide the hollow in its heart is, and how long it stays (ticks). */
    private static final int HIGH = 34;
    public static final float HOLLOW = 2.3f;
    private static final int STAYS = 20 * 60 * 10;
    /** Water deeper than this is left alone. */
    private static final int SHALLOW = 5;
    /** Minutes of regrowth its blocks get, as a share of the usual: longer than it stays. */
    private static final float KEEPS = 11f;

    private record Loose(BlockPos pos, float when) {}

    private record Coming(BlockPos slot, BlockState state, long at) {}

    private UUID owner;
    private float power = 1f;
    private Vec3 land = Vec3.ZERO;
    private final List<Loose> loose = new ArrayList<>();
    private final ArrayDeque<BlockPos> slots = new ArrayDeque<>();
    private final ArrayDeque<Coming> coming = new ArrayDeque<>();
    private int taken;
    /** Where the land is missing now. */
    private final List<BlockPos> left = new ArrayList<>();
    private final List<LivingEntity> inside = new ArrayList<>();
    /** What fell: kept for the blast. */
    private List<BlockState> made = List.of();

    public LittleMoon(EntityType<? extends LittleMoon> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        noCulling = true;
    }

    // ---------------------------------------------------------------- it is made

    /** The one {@code caster} has in the sky, or null. */
    public static LittleMoon of(LivingEntity caster) {
        if (!(caster.level() instanceof ServerLevel level)) {
            return null;
        }
        for (Entity e : level.getAllEntities()) {
            if (e instanceof LittleMoon moon && caster.getUUID().equals(moon.owner) && !moon.isRemoved()) {
                return moon;
            }
        }
        return null;
    }

    private static int surface(ServerLevel level, Vec3 at) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z));
    }

    /** Is there a sky over {@code at} it could hang in? Not deep in a cave, and not under the Nether's roof. */
    static boolean hasSky(ServerLevel level, Vec3 at) {
        return !level.dimensionType().hasCeiling() && surface(level, at) - at.y <= 24;
    }

    public static LittleMoon call(LivingEntity caster, Vec3 over, float power) {
        if (!(caster.level() instanceof ServerLevel level)) {
            return null;
        }
        LittleMoon moon = RinneThings.LITTLE_MOON.get().create(level);
        if (moon == null) {
            return null;
        }
        float radius = 7.5f + 4.5f * power;
        moon.land = new Vec3(over.x, Math.max(over.y - 2, surface(level, over)), over.z);
        double y = Math.min(moon.land.y + HIGH + radius, level.getMaxBuildHeight() - radius - 3);
        Vec3 hangs = Vec3.atCenterOf(BlockPos.containing(over.x, y, over.z)), hand = caster.getEyePosition().add(caster.getLookAngle().scale(0.8));
        moon.owner = caster.getUUID();
        moon.power = power;
        moon.entityData.set(RADIUS, radius);
        moon.entityData.set(FROM, hand.toVector3f());
        moon.entityData.set(TO, hangs.toVector3f());
        moon.begin(Phase.SEED);
        moon.setPos(hand);
        level.addFreshEntity(moon);
        RinneArts.sound(level, hand, NoirmSounds.RINNE_MOON.get(), 5f, 1f);
        return moon;
    }

    private void begin(Phase phase) {
        entityData.set(PHASE, phase.ordinal());
        entityData.set(SINCE, level().getGameTime());
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(PHASE, 0);
        entityData.define(SINCE, 0L);
        entityData.define(RADIUS, 8f);
        entityData.define(FROM, new Vector3f());
        entityData.define(TO, new Vector3f());
    }

    public Phase phase() {
        return Phase.values()[Mth.clamp(entityData.get(PHASE), 0, 3)];
    }

    public float radius() {
        return entityData.get(RADIUS);
    }

    /** Ticks since the phase began. */
    public float age(float partial) {
        return level().getGameTime() - entityData.get(SINCE) + partial;
    }

    public Vec3 to() {
        return new Vec3(entityData.get(TO));
    }

    /** Where its middle is, worked out the same on both sides. */
    public Vec3 middle(float partial) {
        Vec3 from = new Vec3(entityData.get(FROM)), to = to();
        float t;
        switch (phase()) {
            case SEED -> {
                t = Mth.clamp(age(partial) / RISES, 0f, 1f);
                float up = 1 - (1 - t) * (1 - t);
                Vec3 at = from.lerp(to, t * t * (3 - 2 * t));
                return new Vec3(at.x, Mth.lerp(up, from.y, to.y), at.z);
            }
            case FALL -> {
                t = Mth.clamp(age(partial) / FALLS, 0f, 1f);
                return from.lerp(to, t * t * (0.35 + 0.65 * t));
            }
            default -> {
                return to;
            }
        }
    }

    // ---------------------------------------------------------------- every tick

    @Override
    public void tick() {
        super.tick();
        Vec3 at = middle(0f);
        setPos(at.x, at.y, at.z);
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        int age = (int) age(0f);
        switch (phase()) {
            case SEED -> {
                if (age >= RISES) {
                    loosen(level);
                    begin(Phase.GATHER);
                    Rinnegan.ripple(level, to(), 0.5f, 70f, 34, 1.2f, 3f, RinnePath.DEVA.color(), 0);
                    Vfx.quake(level, land, 0.5f, 60);
                }
            }
            case GATHER -> gather(level, age);
            case WHOLE -> {
                hold(level, age);
                if (age > STAYS) {
                    discard(); // its blocks go home by themselves
                }
            }
            case FALL -> {
                if (age % 3 == 0) {
                    Rinnegan.ripple(level, at.subtract(0, radius() * 0.4, 0), radius() * 0.8f, radius() * 1.9f, 10, 0.7f, 1.6f, 0xFFC890, 0);
                }
                for (LivingEntity body : inside) {
                    if (body.isAlive()) {
                        body.setDeltaMovement(at.subtract(body.position()));
                        body.hurtMarked = true;
                    }
                }
                if (age >= FALLS) {
                    crash(level);
                    discard();
                }
            }
        }
    }

    /** What will come loose, and when: what stands on the land first, then the land from the middle outward and down. */
    private void loosen(ServerLevel level) {
        float radius = radius(), wide = radius * 2.3f, deep = radius * 0.95f;
        int r = Mth.ceil(wide);
        BlockPos middle = BlockPos.containing(land);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                float d = Mth.sqrt(dx * dx + dz * dz) + (level.random.nextFloat() - 0.5f) * 2.4f;
                if (d > wide) {
                    continue;
                }
                int x = middle.getX() + dx, z = middle.getZ() + dz;
                int top = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), middle.getY() + 20);
                int bottom = Mth.floor(middle.getY() - deep * (1 - d * d / (wide * wide)));
                int bed = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                boolean sea = top - bed > SHALLOW && level.getFluidState(new BlockPos(x, bed, z)).is(FluidTags.WATER); // the water stays where it is and the bed comes up through it
                if (sea) {
                    bottom -= top - bed;
                }
                for (int y = sea ? bed : top; y >= bottom; y--) {
                    int under = sea ? bed - y : middle.getY() - y; // over the land: negative
                    loose.add(new Loose(new BlockPos(x, y, z), (under < 0 ? under * 0.25f : under * 1.7f) + Math.max(0f, d) * 0.55f + level.random.nextFloat() * 5f));
                }
            }
        }
        loose.sort(Comparator.comparingDouble(Loose::when));
        List<BlockPos> ball = new ArrayList<>();
        BlockPos heart = BlockPos.containing(to());
        int b = Mth.ceil(radius);
        for (BlockPos pos : BlockPos.betweenClosed(-b, -b, -b, b, b, b)) {
            double d = Math.sqrt(pos.distSqr(BlockPos.ZERO));
            if (d <= radius && d >= HOLLOW) {
                ball.add(pos.immutable());
            }
        }
        // from the heart outward, a little ragged
        ball.sort(Comparator.comparingDouble(p -> Math.sqrt(p.distSqr(BlockPos.ZERO)) + Math.floorMod(p.hashCode() * 31, 100) / 100.0 * 1.3));
        ball.forEach(p -> slots.add(heart.offset(p)));
        taken = 0;
        looseAt = 0;
        perTick = Math.max(6, Mth.ceil(slots.size() * 1.25f / (GATHERS - 34)));
    }

    private int looseAt, perTick;

    private void gather(ServerLevel level, int age) {
        long now = level.getGameTime();
        if (looseAt < loose.size() && !slots.isEmpty()) {
            List<BlockPos> gone = new ArrayList<>();
            List<BlockState> what = new ArrayList<>();
            List<BlockPos> goes = new ArrayList<>();
            int want = Math.round(perTick * Mth.clamp(age / 26f, 0.15f, 1f));
            while (gone.size() < want && looseAt < loose.size() && !slots.isEmpty()) {
                BlockPos pos = loose.get(looseAt++).pos();
                BlockState state = level.getBlockState(pos);
                if (state.isAir() || !state.getFluidState().isEmpty() && level.getFluidState(pos.above(SHALLOW)).is(FluidTags.WATER)) {
                    continue; // (what grows on the bed of a deep sea is full of water: it stays)
                }
                boolean whole = GroundWave.whole(level, pos, state);
                if (Destruction.uproot(level, pos, 3.5f)) {
                    left.add(pos);
                    if (!GroundWave.flies(state)) {
                        continue;
                    }
                    BlockPos slot = whole ? slots.poll() : slots.peek();
                    int flight = 24 + level.random.nextInt(14);
                    gone.add(pos);
                    what.add(state);
                    goes.add(slot);
                    if (whole) {
                        coming.add(new Coming(slot, settled(state), now + flight));
                    }
                    taken++;
                }
            }
            if (!gone.isEmpty()) {
                Rinnegan.near(level, land, 260, RinnePackets.Blocks.to(to(), gone, what, goes));
            }
        }
        for (int i = coming.size(); i > 0; i--) {
            Coming one = coming.poll();
            if (one.at() <= now) {
                Destruction.temporary(level, one.slot(), one.state(), KEEPS);
            } else {
                coming.add(one);
            }
        }
        draw(level, age);
        if (age % 22 == 0) {
            Rinnegan.ripple(level, to(), radius() * 4.5f, 1f, 22, 0.8f, 3f, RinnePath.DEVA.color(), 0);
            Vfx.quake(level, land, 0.25f, 40);
        }
        if (age >= GATHERS && coming.isEmpty()) {
            begin(Phase.WHOLE);
            Destruction.settle(level, left);
            left.clear();
            loose.clear();
            slots.clear();
            Rinnegan.ripple(level, to(), radius(), 90f, 40, 1.3f, 3.5f, RinnePath.DEVA.color(), 0);
            RinneArts.sound(level, to(), NoirmSounds.RINNE_OPEN.get(), 5f, 0.5f);
            Vfx.quake(level, land, 0.6f, 70);
        }
    }

    /** Bodies come too, into the hollow. */
    private void draw(ServerLevel level, int age) {
        LivingEntity by = maker(level);
        float wide = radius() * 2.3f;
        Vec3 heart = to();
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, new AABB(land, heart).inflate(wide, 8, wide), e -> e.isAlive() && e != by
                && e.getBbWidth() < 2.2f && !inside.contains(e))) {
            if (by != null && !JutsuEffects.isTarget(by, body) || Math.hypot(body.getX() - land.x, body.getZ() - land.z) > wide || inside.size() >= 6) {
                continue;
            }
            Vec3 way = heart.subtract(body.position());
            if (way.length() < HOLLOW + 1 || age > GATHERS * 0.4 && way.length() < radius()) {
                body.teleportTo(heart.x, heart.y - 1, heart.z);
                inside.add(body);
                continue;
            }
            body.setDeltaMovement(body.getDeltaMovement().scale(0.6).add(way.normalize().scale(0.22 + 0.5 * Math.min(1f, age / 40f))));
            body.hurtMarked = true;
            body.fallDistance = 0;
            CombatSystem.stun(body, 12);
        }
        hold(level, age);
    }

    /** Those inside are held in the hollow, and it closes on them. */
    private void hold(ServerLevel level, int age) {
        LivingEntity by = maker(level);
        inside.removeIf(body -> !body.isAlive() || body.position().distanceTo(to()) > radius() + 2);
        for (LivingEntity body : inside) {
            body.fallDistance = 0;
            if (phase() == Phase.GATHER) {
                body.setDeltaMovement(to().subtract(0, 1, 0).subtract(body.position()).scale(0.3));
                body.hurtMarked = true;
                CombatSystem.stun(body, 12);
            }
            if (age % 20 == 0 && age < 400 && by != null) {
                JutsuEffects.hit(by, body, 2.5f * power, 0f, 10f, 0, Vec3.ZERO);
            }
        }
    }

    private LivingEntity maker(ServerLevel level) {
        return owner != null && level.getEntity(owner) instanceof LivingEntity l ? l : null;
    }

    /** What a block becomes when it has to hang in the sky: sand packs together, leaves hold on. */
    private static BlockState settled(BlockState state) {
        if (state.getBlock() instanceof FallingBlock) {
            return (state.is(Blocks.SAND) ? Blocks.SANDSTONE : state.is(Blocks.RED_SAND) ? Blocks.RED_SANDSTONE : Blocks.COBBLESTONE).defaultBlockState();
        }
        return state.getBlock() instanceof LeavesBlock ? state.setValue(LeavesBlock.PERSISTENT, true) : state;
    }

    // ---------------------------------------------------------------- it comes down

    /** Its maker lets it fall on {@code at}. */
    public void bringDown(Vec3 at) {
        if (!(level() instanceof ServerLevel level) || phase() != Phase.WHOLE) {
            return;
        }
        BlockPos heart = BlockPos.containing(to());
        int b = Mth.ceil(radius());
        List<BlockPos> where = new ArrayList<>();
        List<BlockState> what = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(heart.offset(-b, -b, -b), heart.offset(b, b, b))) {
            BlockPos pos = p.immutable();
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && Destruction.erase(level, pos, 9f)) {
                where.add(pos.subtract(heart));
                what.add(state);
            }
        }
        made = what;
        Vec3 from = to();
        float reach = (float) from.distanceTo(at);
        Vec3 there = reach > 110 ? new Vec3(from.x, land.y, from.z) : at;
        entityData.set(FROM, from.toVector3f());
        entityData.set(TO, there.toVector3f());
        begin(Phase.FALL);
        Rinnegan.near(level, from, 300, new RinnePackets.Mass(getId(), where, what));
        RinneArts.sound(level, there, NoirmSounds.RINNE_GREAT_PUSH.get(), 6f, 0.55f);
        Vfx.quake(level, there, 0.5f, 90);
    }

    private void crash(ServerLevel level) {
        Vec3 at = to();
        LivingEntity by = maker(level);
        inside.forEach(CombatSystem::clearStun);
        GroundWave.strike(level, by, at, radius() * 2.3f, power);
        List<BlockPos> from = new ArrayList<>();
        List<BlockState> what = new ArrayList<>();
        for (int i = 0; i < made.size() && what.size() < 700; i += Math.max(1, made.size() / 700)) {
            Vec3 dir = new Vec3(level.random.nextGaussian(), Math.abs(level.random.nextGaussian()) + 0.2, level.random.nextGaussian()).normalize().scale(radius() * 0.8);
            from.add(BlockPos.containing(at.add(dir)));
            what.add(made.get(i));
        }
        Rinnegan.near(level, at, 260, RinnePackets.Blocks.away(at.subtract(0, 2, 0), 1.9f, from, what));
        int color = RinnePath.DEVA.color();
        Vfx.Palette fire = new Vfx.Palette(0xFFF0C0, 0xFF7A20, 0x2A1810);
        Vfx.explosion(level, at.add(0, 1, 0), fire, radius() * 1.3f);
        Vfx.flash(level, at.add(0, 3, 0), fire, radius() * 2.6f);
        for (int i = 0; i < 70; i++) { // the pillar it leaves
            double up = Math.pow(level.random.nextDouble(), 1.4) * radius() * 3.2, a = level.random.nextDouble() * Math.PI * 2, out = radius() * (0.35 + 0.5 * level.random.nextDouble()) * (up < radius() ? 1.2 : 0.7);
            Vfx.one(level, Vfx.smoke(i % 3 == 0 ? 0x8A7A6A : i % 3 == 1 ? 0x5E5248 : 0x3E3430, 3.2f + level.random.nextFloat() * 3.4f, 90 + level.random.nextInt(80)),
                    at.add(Math.cos(a) * out, up * 0.4, Math.sin(a) * out), new Vec3(Math.cos(a) * 0.05, 0.10 + 0.012 * up, Math.sin(a) * 0.05));
        }
        Rinnegan.ripple(level, at, 1f, 110f, 48, 1.6f, 5f, 0xFFD8B0, 0);
        Rinnegan.ripple(level, at, 1f, 70f, 54, 1.2f, 3f, color, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        Rinnegan.ripple(level, at, 0.5f, 160f, 90, 0.8f, 8f, 0xE8E0FF, 0);
        RinneArts.sound(level, at, NoirmSounds.RINNE_GREAT_PUSH.get(), 9f, 0.7f);
        Vfx.quake(level, at, 2f, 120);
    }

    // ---------------------------------------------------------------- the rest

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 300 * 300;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
