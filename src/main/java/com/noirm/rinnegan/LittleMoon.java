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
import net.minecraft.server.level.ServerPlayer;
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
 * near is drawn into the hollow at its heart. It stays as long as its maker's chakra holds it, or until they bring it down; only
 * the greatest ever break out of it. Practice makes it massive: from thirty blocks across to sixty.
 */
public class LittleMoon extends Entity {
    public enum Phase {SEED, GATHER, WHOLE, FALL, RISE}

    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(LittleMoon.class, EntityDataSerializers.INT);
    /** The game time at which the phase began. */
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(LittleMoon.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(LittleMoon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> FROM = SynchedEntityData.defineId(LittleMoon.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> TO = SynchedEntityData.defineId(LittleMoon.class, EntityDataSerializers.VECTOR3);
    /** Ticks the seed rises, the ground gathers, and the whole thing falls. */
    public static final int RISES = 34;
    private static final int GATHERS = 150, FALLS = 46;
    /** Ticks it takes to leave for good, and how far it can be followed. */
    public static final int LEAVES = 190;
    private static final double FAR = 620;
    /** How high it hangs over the land it is made of (and half its own size more). */
    private static final int HIGH = 34;
    /** How thick its crust is, and the ball of stone round whoever is inside; between the two there is nothing. */
    private static final float CRUST = 5f, CORE = 2.6f;
    /** Chakra a second it takes to hold it: so much, and so much of all its maker can hold. A maker who is no player holds it this long (ticks). */
    private static final float HOLDS = 3f, HOLDS_SHARE = 0.015f;
    private static final int OTHERS_HOLD = 20 * 40;
    /** Farther than this from it its maker loses it. */
    private static final double TETHER = 220;
    /** Ticks after which those who can break out of it do, and the tails it takes. */
    private static final int BREAKS = 110;
    public static final int TAILS = 8;
    /** Water deeper than this is left alone. */
    private static final int SHALLOW = 5;
    /** Land lower than the bowl still gives this share of the bowl's depth. */
    private static final float STEEP = 0.7f;
    /** Minutes of regrowth its blocks get, as a share of the usual: longer than it stays. */
    private static final float KEEPS = 60f;

    private record Loose(BlockPos pos, float when) {}

    private record Coming(BlockPos slot, BlockState state, long at) {}

    private UUID owner;
    private float power = 1f;
    private Vec3 land = Vec3.ZERO;
    private final List<Loose> loose = new ArrayList<>();
    private final ArrayDeque<BlockPos> slots = new ArrayDeque<>();
    private final ArrayDeque<Coming> coming = new ArrayDeque<>();
    /** What was in the sky there before it: a cliff, a tower. That isn't part of it. */
    private final java.util.Set<BlockPos> before = new java.util.HashSet<>();
    private int taken;
    /** Where the land is missing now. */
    private final List<BlockPos> left = new ArrayList<>();
    private final List<LivingEntity> inside = new ArrayList<>();
    /** What fell: kept for the blast. */
    private List<BlockState> made = List.of();
    /** Its blocks, on their way out of the world while the picture of it falls. */
    private final ArrayDeque<BlockPos> going = new ArrayDeque<>();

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

    /** How big it is: somebody with one eye makes one 26 blocks across, both eyes 32, and a master ({@code grown} 1) 60 and more. */
    public static float size(float power, float grown) {
        return Math.min(32f, 4f + 12f * power + 14f * grown);
    }

    public static LittleMoon call(LivingEntity caster, Vec3 over, float power) {
        return call(caster, over, power, 0f);
    }

    public static LittleMoon call(LivingEntity caster, Vec3 over, float power, float grown) {
        if (!(caster.level() instanceof ServerLevel level)) {
            return null;
        }
        LittleMoon moon = RinneThings.LITTLE_MOON.get().create(level);
        if (moon == null) {
            return null;
        }
        float radius = size(power, grown);
        moon.land = new Vec3(over.x, Math.max(over.y - 2, surface(level, over)), over.z);
        double y = Math.min(moon.land.y + high(radius), level.getMaxBuildHeight() - radius - 3);
        Vec3 hangs = Vec3.atCenterOf(BlockPos.containing(over.x, y, over.z)), hand = caster.getEyePosition().add(caster.getLookAngle().scale(0.8));
        moon.owner = caster.getUUID();
        moon.power = power;
        moon.entityData.set(RADIUS, radius);
        moon.entityData.set(FROM, hand.toVector3f());
        moon.entityData.set(TO, hangs.toVector3f());
        moon.begin(Phase.SEED);
        moon.setPos(hand);
        level.addFreshEntity(moon);
        RinneDeed.did(caster, RinneDeed.MOONS, 1);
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
        return Phase.values()[Mth.clamp(entityData.get(PHASE), 0, 4)];
    }

    public float radius() {
        return entityData.get(RADIUS);
    }

    /** Its middle over the land. */
    private static float high(float radius) {
        return HIGH + radius * 1.5f;
    }

    public float high() {
        return high(radius());
    }

    /** The hollow in its heart. */
    public float hollow() {
        return Math.max(2.3f, radius() * 0.17f);
    }

    /** The bigger, the longer: ticks the ground gathers, and the whole thing falls. */
    public int gathers() {
        return GATHERS + Math.max(0, Math.round((radius() - 12) * 9));
    }

    public int falls() {
        return FALLS + Math.max(0, Math.round((radius() - 12) * 0.9f));
    }

    /** Ticks since the phase began. */
    public float age(float partial) {
        return level().getGameTime() - entityData.get(SINCE) + partial;
    }

    /** Where this part of its way began. */
    public Vec3 from() {
        return new Vec3(entityData.get(FROM));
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
                t = Mth.clamp(age(partial) / falls(), 0f, 1f);
                return from.lerp(to, t * t * (0.35 + 0.65 * t));
            }
            case RISE -> { // for a breath it only shakes; then nothing holds it
                t = Mth.clamp((age(partial) - 14) / (LEAVES - 14f), 0f, 1f);
                float up = t * t * (0.25f + 0.75f * t), side = t * t * t * t;
                return new Vec3(Mth.lerp(side, from.x, to.x), Mth.lerp(up, from.y, to.y), Mth.lerp(side, from.z, to.z));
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
        if (phase() == Phase.RISE && !level().isClientSide()) { // it goes beyond what is sent to anybody: they'd not be told of it
            at = new Vec3(from().x, Math.min(at.y, level().getMaxBuildHeight() - 1), from().z);
        }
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
                if (age % 20 == 0 && phase() == Phase.WHOLE && !held(level, age)) { // nobody holds it any more
                    bringDown(new Vec3(to().x, land.y, to().z));
                }
            }
            case RISE -> rising(level, age);
            case FALL -> {
                for (int i = 0, n = Mth.ceil(made.size() / 6f) + 8; i < n && !going.isEmpty(); i++) {
                    Destruction.lift(level, going.poll());
                }
                if (age % 3 == 0) {
                    Rinnegan.ripple(level, at.subtract(0, radius() * 0.4, 0), radius() * 0.8f, radius() * 1.9f, 10, 0.7f, 1.6f, 0xFFC890, 0);
                }
                for (LivingEntity body : inside) {
                    if (body.isAlive()) {
                        body.setDeltaMovement(at.subtract(body.position()));
                        body.hurtMarked = true;
                    }
                }
                if (age >= falls()) {
                    crash(level);
                    discard();
                }
            }
        }
    }

    /** What will come loose, and when: what stands on the land first, then the land from the middle outward and down. */
    private void loosen(ServerLevel level) {
        float radius = radius(), wide = radius * (radius < 12 ? 2.3f : 2f);
        List<BlockPos> ball = ball(radius);
        // a bowl that holds enough of it, and never a shaft
        float deep = radius < 12 ? radius * 0.95f : Mth.clamp(2.9f * ball.size() / (Mth.PI * wide * wide), radius * 0.45f, radius);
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
                float share = 1 - d * d / (wide * wide);
                // on a peak or a cliff the land beside the middle lies under the bowl: a shallower one is taken out of it there, or
                // the moon stays almost empty (0.65.0: 129 blocks of 2,800 over windswept hills)
                int bottom = Mth.floor(Math.min(middle.getY() - deep * share, top - deep * STEEP * share));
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
        BlockPos heart = BlockPos.containing(to());
        // from the heart outward, a little ragged
        ball.sort(Comparator.comparingDouble(p -> Math.sqrt(p.distSqr(BlockPos.ZERO)) + Math.floorMod(p.hashCode() * 31, 100) / 100.0 * 1.3));
        ball.forEach(p -> slots.add(heart.offset(p)));
        around(level, before::add);
        taken = 0;
        looseAt = 0;
        perTick = Math.max(6, Mth.ceil(slots.size() * 1.25f / (gathers() - 34)));
    }

    /** The places it is made of: a ball of stone round the hollow, nothing, and a crust with a skin that isn't smooth. */
    private List<BlockPos> ball(float radius) {
        List<BlockPos> ball = new ArrayList<>();
        float hollow = hollow(), crust = radius < 14 ? 0f : radius - CRUST;
        int b = Mth.ceil(radius + 1);
        for (BlockPos pos : BlockPos.betweenClosed(-b, -b, -b, b, b, b)) {
            double d = Math.sqrt(pos.distSqr(BlockPos.ZERO));
            double skin = radius < 14 ? radius : radius + 0.9 * Math.sin(pos.getX() * 0.31 + pos.getY() * 0.17) * Math.sin(pos.getZ() * 0.27 - pos.getY() * 0.23);
            if (d <= skin && d >= hollow && (d >= crust || d <= hollow + CORE)) {
                ball.add(pos.immutable());
            }
        }
        return ball;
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
        if (age >= gathers() && coming.isEmpty()) {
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
        float wide = radius() * 2f;
        Vec3 heart = to();
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, new AABB(land, heart).inflate(wide, 8, wide), e -> e.isAlive() && e != by
                && e.getBbWidth() < Math.max(2.2f, radius() * 0.42f) && !inside.contains(e))) {
            if (by != null && !JutsuEffects.isTarget(by, body) || Math.hypot(body.getX() - land.x, body.getZ() - land.z) > wide || inside.size() >= 12) {
                continue;
            }
            Vec3 way = heart.subtract(body.position());
            if (way.length() < hollow() + 1 || age > gathers() * 0.4 && way.length() < radius()) {
                body.teleportTo(heart.x, heart.y - Math.max(1, hollow() - 1.2), heart.z);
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
            } else if (breaksOut(body)) { // the whole thing shakes, and then it isn't there any more
                if (age % 22 == 0) {
                    Vfx.quake(level, to(), 0.3f + 0.7f * age / BREAKS, radius() * 4);
                    RinneArts.sound(level, to(), NoirmSounds.RINNE_PUSH.get(), 3f, 0.5f + 0.4f * age / BREAKS);
                    Rinnegan.ripple(level, to(), radius() * 0.6f, radius() * 1.5f, 14, 0.9f, 1.4f, 0xFFB060, 0);
                }
                if (age >= BREAKS) {
                    burst(level, body);
                    return;
                }
            }
            if (age % 20 == 0 && by != null) {
                JutsuEffects.hit(by, body, 3f * power + body.getMaxHealth() * 0.015f, 0f, 10f, 0, Vec3.ZERO);
            }
        }
        if (phase() == Phase.WHOLE && age % 20 == 10 && inside.stream().anyMatch(e -> e instanceof net.minecraft.world.entity.player.Player && !breaksOut(e))) {
            closes(level);
        }
    }

    /** Whoever digs at the stone round them finds it closed again: it wants to be whole. */
    private void closes(ServerLevel level) {
        BlockPos heart = BlockPos.containing(to());
        int b = Mth.ceil(hollow() + CORE);
        for (BlockPos p : BlockPos.betweenClosed(heart.offset(-b, -b, -b), heart.offset(b, b, b))) {
            double d = Math.sqrt(p.distSqr(heart));
            if (d >= hollow() && d <= hollow() + CORE && level.getBlockState(p).isAir() && level.getEntitiesOfClass(LivingEntity.class, new AABB(p)).isEmpty()) {
                Destruction.temporary(level, p.immutable(), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), KEEPS);
            }
        }
    }

    /** Is there a way out for {@code body}? Only for eight tails and more, and for the last regent (the owner: "you need to be crazy powerful"). */
    public static boolean breaksOut(LivingEntity body) {
        if (com.noirm.regent.Regent.isHe(body)) {
            return true;
        }
        if (body instanceof com.noirm.entity.TailedBeast beast) {
            return beast.tails() >= TAILS;
        }
        if (body instanceof com.noirm.entity.SparringNinja ninja) {
            return ninja.tails() >= TAILS && ninja.isCloaked();
        }
        return body instanceof net.minecraft.world.entity.player.Player player && com.noirm.player.ShinobiCapability.get(player)
                .map(d -> d.biju().tails() >= TAILS && (d.biju().cloakStage() >= 2 || d.biju().cloakTails() >= TAILS)).orElse(false);
    }

    /** It is blown apart from inside. */
    private void burst(ServerLevel level, LivingEntity by) {
        Vec3 heart = to();
        lets(level);
        going.forEach(pos -> Destruction.lift(level, pos));
        going.clear();
        blast(level, heart, 2.3f);
        Rinnegan.ripple(level, heart, 1f, radius() * 5, 34, 1.5f, 4f, 0xFFB060, 0);
        RinneArts.sound(level, heart, NoirmSounds.RINNE_GREAT_PUSH.get(), 8f, 0.8f);
        Vfx.explosion(level, heart, new Vfx.Palette(0xFFF0C0, 0xFF7A20, 0x2A1810), radius());
        Vfx.quake(level, heart, 1.4f, radius() * 6);
        for (LivingEntity body : inside) {
            CombatSystem.clearStun(body);
            body.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 120, 0, false, false, false));
        }
        if (maker(level) instanceof net.minecraft.world.entity.player.Player player) {
            Rinnegan.tell(player, "message.noirm.rinnegan.moon.burst", by.getDisplayName());
        }
        discard();
    }

    /** The moon whose stone something as wide as {@code radius} meets at {@code at}, or null. */
    static LittleMoon met(ServerLevel level, Vec3 at, float radius) {
        for (LittleMoon moon : level.getEntitiesOfClass(LittleMoon.class, new AABB(at, at).inflate(radius + 70))) {
            if ((moon.phase() == Phase.WHOLE || moon.phase() == Phase.FALL) && moon.middle(0f).distanceTo(at) < moon.radius() + radius * 0.75f) {
                return moon;
            }
        }
        return null;
    }

    /** A star strikes it: nothing hangs there any more, and it rains over a wide piece of land ({@link MoonRain}). */
    void shattered(ServerLevel level, LivingEntity by, Vec3 way, float star) {
        Vec3 heart = middle(0f);
        List<BlockPos> where;
        List<BlockState> what;
        if (phase() == Phase.WHOLE) {
            RinnePackets.Mass mass = lets(level);
            where = mass.where();
            what = mass.what();
        } else {
            where = new ArrayList<>();
            what = new ArrayList<>();
            for (BlockPos p : ball(radius())) {
                if (p.distSqr(BlockPos.ZERO) > Math.pow(radius() - 2.6, 2) && !made.isEmpty()) {
                    where.add(p);
                    what.add(made.get(level.random.nextInt(made.size())));
                }
            }
        }
        going.forEach(pos -> Destruction.lift(level, pos));
        going.clear();
        for (LivingEntity body : inside) { // whoever sat in it has seen better days
            CombatSystem.clearStun(body);
            JutsuEffects.hit(by == null ? body : by, body, 40f * power + body.getMaxHealth() * 0.2f, 0f, 60f, 0, way);
            body.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 60, 0, false, false, false));
        }
        inside.clear();
        if (maker(level) instanceof net.minecraft.world.entity.player.Player player) {
            Rinnegan.tell(player, "message.noirm.rinnegan.moon.shattered");
        }
        discard();
        MoonRain.falls(level, by, heart, radius(), star, way, power, where, what);
    }

    /** Does somebody still hold it up there? */
    private boolean held(ServerLevel level, int age) {
        LivingEntity by = maker(level);
        if (by == null || !by.isAlive() || by.distanceToSqr(to()) > TETHER * TETHER) {
            return false;
        }
        if (!(by instanceof net.minecraft.world.entity.player.Player player)) {
            return age < OTHERS_HOLD;
        }
        com.noirm.player.ShinobiData data = com.noirm.player.ShinobiCapability.get(player).orElse(null);
        if (data == null || player.getAbilities().instabuild) {
            return data != null;
        }
        return data.tryConsumeChakra(HOLDS + data.getMaxChakra() * HOLDS_SHARE);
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

    /** Its maker lets go of it upwards: it is a moon now, and stays one. */
    public boolean rise(ServerPlayer by) {
        if (!(level() instanceof ServerLevel level) || phase() != Phase.WHOLE) {
            return false;
        }
        RinnePackets.Mass mass = lets(level);
        Vec3 from = to(), way = KeptMoons.direction(by.getUUID());
        entityData.set(FROM, from.toVector3f());
        entityData.set(TO, from.add(way.x * 330, 420, way.z * 330).toVector3f());
        for (LivingEntity body : inside) { // nobody has to come along
            CombatSystem.clearStun(body);
            body.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 200));
        }
        inside.clear();
        begin(Phase.RISE);
        Rinnegan.near(level, from, 400, mass);
        RinneArts.sound(level, from, NoirmSounds.RINNE_MOON.get(), 8f, 0.7f);
        Rinnegan.ripple(level, from, radius(), 120f, 50, 1.4f, 4f, RinnePath.DEVA.color(), 0);
        Vfx.quake(level, land, 0.7f, 120);
        return true;
    }

    private void rising(ServerLevel level, int age) {
        for (int i = 0, n = Mth.ceil(made.size() / 6f) + 8; i < n && !going.isEmpty(); i++) {
            Destruction.lift(level, going.poll());
        }
        if (age % 11 == 3 && age < 120) { // what it stood on pushes after it
            Rinnegan.ripple(level, middle(0f).subtract(0, radius(), 0), radius() * 0.3f, radius() * (2f + age * 0.02f), 26, 0.7f, 1.6f, 0xE9E0FF, RinnePackets.Ripple.FLAT);
        }
        if (age == LEAVES - 6 && maker(level) instanceof ServerPlayer player) {
            Rinnegan.tell(player, KeptMoons.keep(player) ? "message.noirm.rinnegan.moon.kept" : "message.noirm.rinnegan.moon.one");
        }
        if (age >= LEAVES) {
            discard();
        }
    }

    /** Its maker lets it fall on {@code at}. */
    public void bringDown(Vec3 at) {
        if (!(level() instanceof ServerLevel level) || phase() != Phase.WHOLE) {
            return;
        }
        RinnePackets.Mass mass = lets(level);
        Vec3 from = to();
        float reach = (float) from.distanceTo(at);
        Vec3 there = reach > 110 ? new Vec3(from.x, land.y, from.z) : at;
        entityData.set(FROM, from.toVector3f());
        entityData.set(TO, there.toVector3f());
        begin(Phase.FALL);
        Rinnegan.near(level, from, 300, mass);
        RinneArts.sound(level, there, NoirmSounds.RINNE_GREAT_PUSH.get(), 6f, 0.55f);
        Vfx.quake(level, there, 0.5f, 90);
    }

    /** It isn't of this world's ground any more: {@link #going} has its blocks, and what is returned is the picture of its crust. */
    private RinnePackets.Mass lets(ServerLevel level) {
        BlockPos heart = BlockPos.containing(to());
        List<BlockPos> where = new ArrayList<>();
        List<BlockState> what = new ArrayList<>();
        made = new ArrayList<>();
        double shown = radius() < 14 ? 0 : Math.pow(radius() - 2.6, 2);
        for (BlockPos p : ball(radius())) {
            BlockPos pos = heart.offset(p);
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0) {
                continue;
            }
            going.add(pos);
            made.add(state);
            if (p.distSqr(BlockPos.ZERO) >= shown) {
                where.add(p);
                what.add(state);
            }
        }
        java.util.Set<BlockPos> ground = new java.util.HashSet<>(going);
        around(level, pos -> { // snow that fell on it, what somebody built on it
            if (!before.contains(pos) && !ground.contains(pos)) {
                if (level.getBlockEntity(pos) != null) {
                    level.destroyBlock(pos, true);
                } else if (level.getBlockState(pos).getDestroySpeed(level, pos) >= 0) {
                    going.add(pos);
                }
            }
        });
        return new RinnePackets.Mass(getId(), where, what);
    }

    /** Every block that isn't air, where it hangs and a little farther. */
    private void around(ServerLevel level, java.util.function.Consumer<BlockPos> each) {
        BlockPos heart = BlockPos.containing(to());
        float far = radius() + 3.5f;
        int b = Mth.ceil(far);
        for (BlockPos p : BlockPos.betweenClosed(heart.offset(-b, -b, -b), heart.offset(b, b, b))) {
            if (p.distSqr(heart) <= far * far && !level.getBlockState(p).isAir()) {
                each.accept(p.immutable());
            }
        }
    }

    /** Pieces of it, thrown every way. */
    private void blast(ServerLevel level, Vec3 at, float force) {
        List<BlockPos> from = new ArrayList<>();
        List<BlockState> what = new ArrayList<>();
        for (int i = 0; i < made.size() && what.size() < 700; i += Math.max(1, made.size() / 700)) {
            Vec3 dir = new Vec3(level.random.nextGaussian(), Math.abs(level.random.nextGaussian()) + 0.2, level.random.nextGaussian()).normalize().scale(radius() * 0.8);
            from.add(BlockPos.containing(at.add(dir)));
            what.add(made.get(i));
        }
        Rinnegan.near(level, at, 260, RinnePackets.Blocks.away(at.subtract(0, 2, 0), force, from, what));
    }

    private void crash(ServerLevel level) {
        going.forEach(pos -> Destruction.lift(level, pos));
        going.clear();
        Vec3 at = to();
        LivingEntity by = maker(level);
        inside.forEach(CombatSystem::clearStun);
        GroundWave.strike(level, by, at, radius() * 2.3f, power);
        blast(level, at, 1.9f);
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
        return distance < FAR * FAR;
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
