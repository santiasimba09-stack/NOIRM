package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.world.Destruction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Block;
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
 * earth leaves ring by ring. What stays behind is the mark of the eye: rings inside rings, and a step where the pupil would be.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class GroundWave {
    /** How many rings the ground is left with. */
    private static final int RINGS = 5;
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
    private int age, ring;

    private GroundWave(ServerLevel level, LivingEntity caster, Vec3 at, float reach, float ground, float depth, float harm, float shove, int ticks, boolean great) {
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
        RUNNING.add(new GroundWave(level, caster, at, reach, big ? reach * CRATER : 4.2f, big ? 2.2f + 8.8f * great + 6f * more : 0.9f,
                (big ? 12f + 60f * great + 40f * more : 6f) * power, big ? 1.7f + 1.9f * great + 0.8f * more : 1.35f, big ? 16 + Math.round(32 * great + 28 * more) : 7, big));
    }

    /** Somebody's rings open in a fight: far, but the land gets off with a scratch that heals. */
    static void wake(ServerLevel level, LivingEntity caster, Vec3 at) {
        RUNNING.add(new GroundWave(level, caster, at, 30f, 8f, 1.6f, 26f, 2.8f, 14, false));
    }

    /** Something as heavy as a hill strikes at {@code at}. */
    static void strike(ServerLevel level, LivingEntity caster, Vec3 at, float ground, float power) {
        RUNNING.add(new GroundWave(level, caster, at, ground * (ground > 40 ? 1.7f : 2.1f), ground, Math.min(20f, ground * 0.42f), (40f + ground * 0.8f) * power, 2.4f, 26 + Math.round(Math.max(0f, ground - 25) * 0.8f), true));
    }

    /** A star lands: as {@link #strike}, but a roof helps whoever isn't right under it. */
    static void star(ServerLevel level, LivingEntity caster, Vec3 at, float ground, float power) {
        GroundWave wave = new GroundWave(level, caster, at, ground * 1.9f, ground, Math.min(22f, ground * 0.46f), (46f + ground) * power, 2.6f, 30 + Math.round(ground * 0.5f), true);
        wave.sheltered = true;
        RUNNING.add(wave);
    }

    /** The edge isn't a circle drawn with a compass. */
    private float edge(int dx, int dz) {
        float a = (float) Mth.atan2(dz, dx);
        return ground * (1f + 0.06f * Mth.sin(a * 5 + 1.3f) + 0.05f * Mth.sin(a * 11 + (float) at.x));
    }

    /** How deep the ground is taken {@code d} blocks out: a bowl in rings, and a step in the middle. */
    private float deep(float d) {
        float u = d / ground;
        if (great && u < 0.07f) {
            return depth * 0.45f;
        }
        float bowl = depth * (1 - u * u);
        float f = Mth.frac(u * RINGS);
        return Math.max(0f, bowl - (great && u < 0.97f && f > 0.66f ? Math.min(2.1f, depth * 0.34f) : 0f));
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
        return true;
    }

    private void take(int x, int z, List<BlockPos> gone, List<BlockState> what) {
        float d = Mth.sqrt((float) ((x + 0.5 - at.x) * (x + 0.5 - at.x) + (z + 0.5 - at.z) * (z + 0.5 - at.z)));
        if (great && d > edge(x - Mth.floor(at.x), z - Mth.floor(at.z))) {
            strip(x, z, d, gone, what);
            return;
        }
        float deep = deep(d);
        int from = Mth.floor(at.y - deep + 0.5f), top = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), Mth.floor(at.y) + (great ? 30 : 3));
        if (!great && level.random.nextFloat() > 0.72f) {
            return;
        }
        for (int y = top; y >= from; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (!(great ? Destruction.uproot(level, pos, 3.5f) : Destruction.erase(level, pos, 0.7f))) {
                continue;
            }
            if (great && d > ground * 0.8f) {
                rim.add(pos);
            }
            if (flies(state) && level.random.nextFloat() < showOne) {
                gone.add(pos);
                what.add(state);
            }
        }
    }

    /** Past the crater the ground holds, but roofs, windows and treetops don't: less and less of them the farther out. */
    private void strip(int x, int z, float d, List<BlockPos> gone, List<BlockState> what) {
        float left = Mth.clamp(1f - (d - ground) / Math.max(1f, reach - ground), 0f, 1f);
        int floor = Mth.floor(at.y), top = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), floor + 30);
        // whole pieces go together: what flies is decided for every three blocks, not for each
        float luck = Math.floorMod((x / 3) * 73856093 ^ (z / 3) * 19349663, 1000) / 1000f;
        int roof = luck < left * 0.9f ? 1 + Math.round(3.4f * left * (1f - luck)) : 0;
        for (int y = top; y > floor + 1; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            boolean loose = Destruction.isFragile(state) && level.random.nextFloat() < 0.25f + left;
            if ((loose || roof > 0 && y > floor + 2) && Destruction.uproot(level, pos, 2.4f)) {
                rim.add(pos);
                if (flies(state) && level.random.nextFloat() < 0.5f) {
                    gone.add(pos);
                    what.add(state);
                }
            }
            roof--;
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
                body.setDeltaMovement(away.multiply(1, 0.4, 1).normalize().scale(shove * close * light).add(0, (great ? 0.75 : 0.38) * close * light, 0));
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
