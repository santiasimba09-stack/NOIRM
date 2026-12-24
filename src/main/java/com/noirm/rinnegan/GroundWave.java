package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.world.Destruction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * A ring that runs over the ground and takes it along, as fast as it is seen running: bodies fly when it reaches them, and the
 * earth leaves ring by ring. What a great one leaves is a {@link RinneCrater}: broken rock, cracks, a torn-up lip, and stumps of walls around it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class GroundWave {
    static final float CRATER = 0.62f;
    /** At most this many flying blocks are shown for one push. */
    private static final int SHOWN = 900;
    private static final List<GroundWave> RUNNING = new ArrayList<>();

    private final ServerLevel level;
    private final LivingEntity caster;
    private final Vec3 at;
    private final float reach, ground, depth, harm, shove;
    private final int ticks;
    private final boolean great;
    /** Whoever has stone over them takes little of it (a star). */
    private boolean sheltered;
    private final float showOne;
    private final List<List<int[]>> columns = new ArrayList<>();
    private final Set<Integer> met = new HashSet<>();
    /** What went at the edge of the hole, and beyond it: the land beside it has to notice (water, sand, a torch without its wall). */
    private final List<BlockPos> rim = new ArrayList<>();
    /** The hole of a great one (null: a scratch), what stood there, and what is still to come down. */
    private final RinneCrater crater;
    private final RinneRuins ruins;
    private int age, ring;

    private GroundWave(ServerLevel level, LivingEntity caster, Vec3 at, float reach, float ground, float depth, float harm, float shove, int ticks, boolean great) {
        this(level, caster, at, reach, ground, depth, harm, shove, ticks, great, 0.3f);
    }

    private GroundWave(ServerLevel level, LivingEntity caster, Vec3 at, float reach, float ground, float depth, float harm, float shove, int ticks, boolean great, float heat) {
        this.level = level;
        this.caster = caster;
        this.at = at;
        this.reach = reach;
        this.ground = ground;
        this.depth = depth;
        this.harm = harm;
        this.shove = shove;
        this.ticks = ticks;
        this.great = great;
        this.crater = great ? new RinneCrater(level, at, ground, depth, heat) : null;
        this.ruins = great ? new RinneRuins(level, at, crater) : null;
        int r = Mth.ceil(great ? reach : ground * 1.12f);
        for (int i = 0; i <= r + 1; i++) {
            columns.add(new ArrayList<>());
        }
        int cx = Mth.floor(at.x), cz = Mth.floor(at.z);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                float d = Mth.sqrt(dx * dx + dz * dz);
                if (d <= (great ? reach : edge(dx, dz))) {
                    columns.get((int) d).add(new int[] {cx + dx, cz + dz});
                }
            }
        }
        showOne = Math.min(1f, SHOWN / Math.max(1f, 1.4f * ground * ground * depth));
    }

    /** How far a push goes; the crater is {@link #CRATER} of that. {@code grown}: practice, 0-1 (a hundred blocks of crater become a hundred and seventy). */
    static float reach(float great, float power, float grown) {
        return (great > 0.15f ? 16f + 66f * great + 42f * great * grown : 9f) * Mth.sqrt(Math.min(1.75f, power));
    }

    static void push(ServerLevel level, LivingEntity caster, Vec3 at, float great, float power, float grown) {
        boolean big = great > 0.15f;
        float reach = reach(great, power, grown), more = great * grown;
        RUNNING.add(new GroundWave(level, caster, at, reach, big ? reach * CRATER : 4.2f, big ? 2.4f + 9.6f * great + 8f * more : 0.9f,
                (big ? 12f + 60f * great + 40f * more : 6f) * power, big ? 1.7f + 1.9f * great + 0.8f * more : 1.35f, big ? 16 + Math.round(32 * great + 28 * more) : 7, big));
    }

    /** Somebody's rings open in a fight: far, but the land gets off with a scratch that heals. */
    static void wake(ServerLevel level, LivingEntity caster, Vec3 at) {
        RUNNING.add(new GroundWave(level, caster, at, 30f, 8f, 1.6f, 26f, 2.8f, 14, false));
    }

    /** The ground breaks here, no more than that (between two pushes that lean on each other). */
    static void crack(ServerLevel level, Vec3 at, float ground) {
        RUNNING.add(new GroundWave(level, null, at, ground * 1.6f, ground, ground * 0.6f, 4f, 0.9f, 5, false));
    }

    /** Something as heavy as a hill strikes at {@code at}. */
    static void strike(ServerLevel level, LivingEntity caster, Vec3 at, float ground, float power) {
        RUNNING.add(new GroundWave(level, caster, at, ground * (ground > 40 ? 1.7f : 2.1f), ground, Math.min(20f, ground * 0.42f), (40f + ground * 0.8f) * power, 2.4f, 26 + Math.round(Math.max(0f, ground - 25) * 0.8f), true, 0.5f));
    }

    /** A star lands: as {@link #strike}, but a roof helps whoever isn't right under it. */
    static void star(ServerLevel level, LivingEntity caster, Vec3 at, float ground, float power) {
        GroundWave wave = new GroundWave(level, caster, at, ground * 1.9f, ground, Math.min(22f, ground * 0.46f), (46f + ground) * power, 2.6f, 30 + Math.round(ground * 0.5f), true, 1f);
        wave.sheltered = true;
        RUNNING.add(wave);
    }

    /** The edge isn't a circle drawn with a compass. */
    private float edge(int dx, int dz) {
        float a = (float) Mth.atan2(dz, dx);
        return ground * (1f + 0.06f * Mth.sin(a * 5 + 1.3f) + 0.05f * Mth.sin(a * 11 + (float) at.x));
    }

    /** How deep a small one digs {@code d} blocks out. */
    private float deep(float d) {
        float u = d / ground;
        return Math.max(0f, depth * (1 - u * u));
    }

    @SubscribeEvent
    public static void waves(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !RUNNING.isEmpty()) {
            for (Iterator<GroundWave> it = new ArrayList<>(RUNNING).iterator(); it.hasNext(); ) {
                GroundWave wave = it.next();
                if (wave.tick()) {
                    RUNNING.remove(wave);
                }
            }
        }
    }

    @SubscribeEvent
    public static void stopWaves(ServerStoppingEvent event) {
        RUNNING.clear();
    }

    private boolean tick() {
        age++;
        float t = Math.min(1f, age / (float) ticks), now = reach * (1 - (float) Math.pow(1 - t, 1.7));
        bodies(now);
        List<BlockPos> gone = new ArrayList<>();
        List<BlockState> what = new ArrayList<>();
        while (ring < columns.size() && (ring <= now || t >= 1f)) {
            for (int[] column : columns.get(ring)) {
                take(column[0], column[1], gone, what);
            }
            ring++;
        }
        if (!gone.isEmpty()) {
            Rinnegan.near(level, at, 220, RinnePackets.Blocks.away(at, great ? shove : 0.8f, gone, what));
        }
        if (t < 1f || ring < columns.size()) {
            return false;
        }
        Destruction.settle(level, rim);
        if (great) {
            ruins.settle(caster);
        }
        return true;
    }

    private void take(int x, int z, List<BlockPos> gone, List<BlockState> what) {
        if (great) {
            dig(x, z, gone, what);
            return;
        }
        if (level.random.nextFloat() > 0.72f) {
            return;
        }
        float d = Mth.sqrt((float) ((x + 0.5 - at.x) * (x + 0.5 - at.x) + (z + 0.5 - at.z) * (z + 0.5 - at.z)));
        int from = Mth.floor(at.y - deep(d) + 0.5f), top = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), Mth.floor(at.y) + 3);
        for (int y = top; y >= from; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (Destruction.erase(level, pos, 0.7f)) {
                show(pos, state, gone, what);
            }
        }
    }

    private void show(BlockPos pos, BlockState state, List<BlockPos> gone, List<BlockState> what) {
        if (flies(state) && level.random.nextFloat() < showOne) {
            gone.add(pos);
            what.add(state);
        }
    }

    // ---------------------------------------------------------------- the great ones

    /** The top of the land itself, under whatever has been built or has grown on it. */
    static int soil(ServerLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        for (int i = 0; i < 64; i++, pos.move(0, -1, 0)) {
            if (earth(level.getBlockState(pos))) {
                return pos.getY();
            }
        }
        return y;
    }

    static boolean earth(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(BlockTags.TERRACOTTA) || state.is(BlockTags.ICE) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.CLAY) || state.is(Blocks.SANDSTONE) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.BLACKSTONE);
    }

    private void dig(int x, int z, List<BlockPos> gone, List<BlockState> what) {
        float u = crater.out(x, z);
        int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), soil = Math.min(soil(level, x, z), Mth.floor(at.y) + 46), crack = crater.crack(x, z);
        if (u > 1f) {
            if (u <= RinneCrater.LIP) {
                heap(x, z, u, soil, surface, crack, gone, what);
            } else {
                ruin(x, z, u, soil, surface, crack, gone, what);
            }
            return;
        }
        // in the middle it is as deep as they stood; towards the edge it follows the land, up a hill and down a valley
        float t = Mth.clamp((u - 0.45f) / 0.55f, 0f, 1f), base = Mth.lerp(t * t * (3 - 2 * t), (float) at.y, soil + 1f);
        int from = Math.min(soil + 1, Mth.floor(base - crater.deep(x, z, u) + 0.5f)) - crack;
        for (int y = Math.min(surface, Mth.floor(at.y) + 60); y >= from; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (Destruction.uproot(level, pos, 3.5f)) {
                if (u > 0.82f) {
                    rim.add(pos);
                }
                ruins.was(state);
                show(pos, state, gone, what);
            }
        }
        BlockPos bed = new BlockPos(x, from - 1, z);
        BlockState under = level.getBlockState(bed);
        if (under.getFluidState().isEmpty() && under.isCollisionShapeFullBlock(level, bed)) {
            BlockState left = crack > 0 ? crater.bed(x, z, u) : crater.floor(x, z, u, soil - from);
            if (left.is(Blocks.GRAVEL) && level.getBlockState(bed.below()).isAir()) {
                left = Blocks.TUFF.defaultBlockState();
            }
            Destruction.lay(level, bed, left);
            if (left.is(Blocks.MAGMA_BLOCK)) {
                ruins.ember(bed);
            }
        }
    }

    /** The lip: whatever stood there is gone, and the ground itself stands up. Where there was water it holds it back. */
    private void heap(int x, int z, float u, int soil, int surface, int crack, List<BlockPos> gone, List<BlockState> what) {
        int water = soil;
        for (int y = surface; y > soil; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) {
                water = Math.max(water, y);
            }
            if (Destruction.uproot(level, pos, 3.5f)) {
                ruins.was(state);
                show(pos, state, gone, what);
            }
        }
        if (water > soil) {
            ruins.wet(water);
        } else if (crack > 0) {
            split(x, z, u, soil, crack);
            return;
        }
        int up = water + crater.lip(x, z, u);
        for (int y = soil + 1; y <= up; y++) {
            Destruction.lay(level, new BlockPos(x, y, z), crater.heaped(x, z, y == up));
        }
        BlockPos bed = new BlockPos(x, soil, z);
        if (up == soil && !level.getBlockState(bed).isAir()) {
            Destruction.lay(level, bed, crater.heaped(x, z, true));
        }
    }

    /** A crack runs through the land. */
    private void split(int x, int z, float u, int soil, int crack) {
        for (int y = soil; y > soil - crack; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            if (!level.getBlockState(pos).getFluidState().isEmpty() || !Destruction.uproot(level, pos, 3.5f)) {
                return;
            }
        }
        BlockPos bed = new BlockPos(x, soil - crack, z);
        if (level.getBlockState(bed).isCollisionShapeFullBlock(level, bed)) {
            Destruction.lay(level, bed, crater.bed(x, z, u));
            if (level.getBlockState(bed).is(Blocks.MAGMA_BLOCK)) {
                ruins.ember(bed);
            }
        }
    }

    /** Past the lip the ground holds. Houses don't: stumps of walls first, and farther out only the roofs are missing. Trees lie down, away from it. */
    private void ruin(int x, int z, float u, int soil, int surface, int crack, List<BlockPos> gone, List<BlockState> what) {
        float far = reach / ground, stump = crater.stump(x, z, u);
        boolean close = u < RinneCrater.RUINS, hangs = false, wet = false;
        // farther out whole pieces go together: what flies is decided for every three blocks, not for each
        float left = Mth.clamp(1f - (u - RinneCrater.RUINS) / Math.max(0.05f, far - RinneCrater.RUINS), 0f, 1f), luck = crater.chance(Mth.floor(x / 3f), Mth.floor(z / 3f), 0);
        int roof = luck < left * 0.9f ? 1 + Math.round(3.4f * left * (1f - luck)) : 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState first = level.getBlockState(pos.set(x, soil + 1, z));
        if (first.is(BlockTags.LOGS) && u < far * 0.97f) {
            ruins.fell(level, new BlockPos(x, soil + 1, z), gone, what);
        }
        for (int y = soil + 1; y <= surface; y++) { // from the ground up: what has nothing under it any more goes too
            BlockState state = level.getBlockState(pos.set(x, y, z));
            if (state.isAir()) {
                hangs = true;
                continue;
            }
            if (!state.getFluidState().isEmpty()) {
                wet = true;
                hangs = false;
                continue;
            }
            boolean goes = state.is(BlockTags.LEAVES) ? luck < 0.4f + left : close ? hangs || y - soil > stump || Destruction.isFragile(state)
                    : Destruction.isFragile(state) && level.random.nextFloat() < 0.25f + left || surface - y <= roof && y > soil + 2;
            if (goes && Destruction.uproot(level, pos.immutable(), close ? 3f : 2.4f)) {
                rim.add(pos.immutable());
                ruins.was(state);
                if (flies(state) && level.random.nextFloat() < 0.5f) {
                    show(pos.immutable(), state, gone, what);
                }
            }
        }
        if (wet) {
            ruins.wet(surface - 1);
            return;
        }
        if (crack > 0) {
            split(x, z, u, soil, crack);
            return;
        }
        BlockPos top = new BlockPos(x, soil, z);
        BlockState grass = level.getBlockState(top);
        if (grass.is(Blocks.GRASS_BLOCK) || grass.is(Blocks.PODZOL) || grass.is(Blocks.MYCELIUM)) {
            float dead = crater.dead(x, z, u, far), die = crater.chance(x, z, 1);
            if (die < dead) {
                Destruction.lay(level, top, (die < dead * 0.55f ? Blocks.COARSE_DIRT : die < dead * 0.8f ? Blocks.DIRT : Blocks.ROOTED_DIRT).defaultBlockState());
            }
        }
    }

    /** The ring reaches who stands there. */
    private void bodies(float now) {
        for (Entity e : level.getEntities((Entity) null, new AABB(at, at).inflate(now, great ? now : 5, now), e -> e != caster && e.isAlive())) {
            double d = e.position().distanceTo(at);
            if (d > now || !met.add(e.getId())) {
                continue;
            }
            Vec3 away = e.position().add(0, e.getBbHeight() / 2, 0).subtract(at.add(0, great ? 0 : 0.9, 0));
            away = away.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : away.normalize();
            float close = 1f - 0.6f * (float) (d / reach);
            if (sheltered && d > ground * 0.6f && !level.canSeeSky(e.blockPosition().above())) {
                close *= 0.2f;
            }
            if (e instanceof Projectile || e instanceof ItemEntity) {
                e.setDeltaMovement(away.scale(e instanceof Projectile ? Math.max(1.2, e.getDeltaMovement().length()) : shove * 0.6).add(0, 0.15, 0));
                if (e instanceof Projectile shot && caster != null) {
                    shot.setOwner(caster); // it goes back to who sent it
                }
                e.hurtMarked = true;
            } else if (e instanceof LivingEntity body && (caster == null || JutsuEffects.isTarget(caster, body))) {
                if (great && d < ground && nobody(body)) { // nothing is left of them
                    body.hurt(caster == null ? level.damageSources().flyIntoWall() : level.damageSources().indirectMagic(caster, caster), body.getMaxHealth() * 20f);
                    continue;
                }
                if (caster != null) {
                    JutsuEffects.hit(caster, body, harm * close, 0f, great ? 60f : 28f, 0, away);
                } else {
                    body.hurt(level.damageSources().flyIntoWall(), harm * close);
                }
                float light = Mth.clamp(2.2f / Math.max(0.8f, body.getBbWidth() * body.getBbHeight()), 0.25f, 1f);
                body.setDeltaMovement(away.multiply(1, 0.4, 1).normalize().scale(shove * close * light * com.noirm.star.StarWear.moved(body)).add(0, (great ? 0.75 : 0.38) * close * light, 0));
                body.hurtMarked = true;
                CombatSystem.stun(body, great ? 34 : 14);
            }
        }
    }

    /** The people of a village, and the animals: they have nothing to hold against it. */
    private static boolean nobody(LivingEntity body) {
        return body instanceof net.minecraft.world.entity.npc.AbstractVillager || body instanceof net.minecraft.world.entity.animal.Animal && !(body instanceof net.minecraft.world.entity.TamableAnimal)
                || body instanceof com.noirm.entity.SparringNinja ninja && ninja.isResident() && com.noirm.bounty.NinjaClass.of(ninja).ordinal() < com.noirm.bounty.NinjaClass.B.ordinal();
    }

    /** Can it be seen flying? Water and things with a body of their own (chests, beds, signs) are only gone. */
    static boolean flies(BlockState state) {
        return state.getFluidState().isEmpty() && state.getRenderShape() == RenderShape.MODEL;
    }

    /** What the great ones leave of a block that can't hang in the air or lie loose. */
    static boolean whole(ServerLevel level, BlockPos pos, BlockState state) {
        return flies(state) && !state.hasBlockEntity() && Block.isShapeFullBlock(state.getCollisionShape(level, pos));
    }
}
