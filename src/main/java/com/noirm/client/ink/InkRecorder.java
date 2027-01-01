package com.noirm.client.ink;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.jutsu.JutsuProjectile;
import com.noirm.registry.NoirmEntities;
import com.noirm.vfx.ink.Ink;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Makes the {@link InkShow}s: lets one ninja cast every jutsu at another on flat grass and writes down what this client is told. A tool for whoever changes
 * how a jutsu looks (docs/GENERATED.md); it does nothing unless it is started, and only in single player.
 */
public final class InkRecorder {
    private static final int WIDE = 26, HIGH = 22, DEEP = 5, MOST = 130, REST = 14;
    private static final Deque<ResourceLocation> TODO = new ArrayDeque<>();
    private static File into;
    private static BlockPos middle;

    private static ResourceLocation now;
    private static InkShow show;
    private static int tick, quiet, casterId, targetId, waited;
    private static volatile int ready; // 0 asked, 1 standing, 2 cast, -1 refused
    private static Vec3 origin;
    private static final Map<Integer, InkShow.Track> TRACKS = new HashMap<>();
    private static final Map<Integer, java.util.List<Integer>> WAYS = new HashMap<>();
    private static final Map<BlockState, Integer> STATES = new HashMap<>();
    private static final Set<Integer> KEYS = new HashSet<>();
    private static BlockState[] before;
    private static int casterSeq, targetSeq;

    private InkRecorder() {}

    /** Records {@code jutsu} one after the other round {@code middle} (its block under the feet), into {@code folder}. */
    public static void start(java.util.Collection<ResourceLocation> jutsu, BlockPos where, File folder) {
        TODO.addAll(jutsu);
        middle = where;
        into = folder;
    }

    public static boolean busy() {
        return now != null || !TODO.isEmpty();
    }

    /** {@link InkWorld} was asked for this. */
    static void heard(Ink ask) {
        if (show == null || ready < 1) {
            return;
        }
        int on = ask.on < 0 ? 0 : ask.on == casterId ? InkShow.CASTER : ask.on == targetId ? InkShow.TARGET : ask.on + 100;
        if (on == 0 && (Math.abs(ask.at.x - origin.x) > 60 || Math.abs(ask.at.z - origin.z) > 60)) {
            return;
        }
        Vec3 at = on == 0 ? ask.at.subtract(origin) : ask.at, way = ask.to.subtract(ask.at);
        show.asked.add(new InkShow.Asked(tick, ask.kind, ask.look, on, ask.key, ask.life, ask.edge, ask.seed,
                new float[]{(float) at.x, (float) at.y, (float) at.z, (float) way.x, (float) way.y, (float) way.z, ask.size, ask.wide, ask.power}));
    }

    static void tick(Minecraft mc) {
        if (now == null) {
            if (TODO.isEmpty() || mc.getSingleplayerServer() == null) {
                return;
            }
            now = TODO.poll();
            show = null;
            ready = 0;
            waited = 0;
            prepare(mc, now);
            return;
        }
        if (show == null) { // until both stand here
            if (ready < 0 || ++waited > 200) {
                Noirm.LOGGER.warn("NOT RECORDED {}", now);
                now = null;
                return;
            }
            if (ready == 1 && mc.level.getEntity(casterId) instanceof SparringNinja one && mc.level.getEntity(targetId) instanceof SparringNinja two && waited > REST) {
                show = new InkShow();
                tick = quiet = 0;
                TRACKS.clear();
                WAYS.clear();
                STATES.clear();
                KEYS.clear();
                casterSeq = one.animationSeq();
                targetSeq = two.animationSeq();
                before = blocks(mc);
                TRACKS.put(casterId, show.caster);
                TRACKS.put(targetId, show.target);
                cast(mc, now);
            }
            return;
        }
        watch(mc);
        tick++;
        boolean going = tick < 24 || InkWorld.showing() > 0;
        quiet = going ? 0 : quiet + 1;
        if (tick >= MOST || quiet > 10 || ready < 0) {
            finish();
        }
    }

    private static void watch(Minecraft mc) {
        for (Entity e : mc.level.entitiesForRendering()) {
            Vec3 at = e.position().subtract(origin);
            if (e instanceof Player || at.horizontalDistance() > 40 || Math.abs(at.y) > 40 || e instanceof net.minecraft.world.entity.item.ItemEntity) {
                continue;
            }
            InkShow.Track track = TRACKS.get(e.getId());
            if (track == null) {
                track = new InkShow.Track();
                track.from = tick;
                track.id = e.getId() + 100;
                track.type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
                if (e instanceof JutsuProjectile ball) {
                    CompoundTag b = new CompoundTag();
                    b.putString("Nature", ball.nature() == null ? "" : ball.nature().name());
                    b.putString("Look", ball.look().name());
                    b.putFloat("Size", ball.size());
                    b.putBoolean("Beast", ball.isBeastChakra());
                    track.ball = b;
                } else {
                    Entity real = mc.getSingleplayerServer().overworld().getEntity(e.getId());
                    CompoundTag saved = (real == null ? e : real).saveWithoutId(new CompoundTag());
                    for (String no : new String[]{"UUID", "Pos", "Motion", "Passengers", "Brain", "Attributes", "ForgeCaps", "ForgeData", "Inventory"}) {
                        saved.remove(no);
                    }
                    track.saved = saved;
                    Noirm.LOGGER.info("SHOW {} has a {}", now, track.type);
                }
                TRACKS.put(e.getId(), track);
                show.others.add(track);
            }
            var way = WAYS.computeIfAbsent(e.getId(), k -> new java.util.ArrayList<>());
            way.add((int) Math.round(at.x * InkShow.FINE));
            way.add((int) Math.round(at.y * InkShow.FINE));
            way.add((int) Math.round(at.z * InkShow.FINE));
            LivingEntity alive = e instanceof LivingEntity l ? l : null;
            way.add(Math.round(alive == null ? e.getYRot() : alive.yBodyRot));
            way.add(Math.round(alive == null ? 0 : alive.yHeadRot));
            way.add(Math.round(e.getXRot()));
            way.add(alive == null ? 0 : alive.hurtTime);
        }
        if (mc.level.getEntity(casterId) instanceof SparringNinja one && one.animationSeq() != casterSeq) {
            casterSeq = one.animationSeq();
            show.moved.add(new InkShow.Moved(tick, InkShow.CASTER, one.animationId(), one.animationTicks()));
        }
        if (mc.level.getEntity(targetId) instanceof SparringNinja two && two.animationSeq() != targetSeq) {
            targetSeq = two.animationSeq();
            show.moved.add(new InkShow.Moved(tick, InkShow.TARGET, two.animationId(), two.animationTicks()));
        }
        BlockState[] here = blocks(mc);
        int i = 0;
        for (int y = -DEEP; y < HIGH; y++) {
            for (int x = -WIDE; x <= WIDE; x++) {
                for (int z = -WIDE; z <= WIDE; z++, i++) {
                    if (here[i] != before[i]) {
                        BlockState state = here[i];
                        Integer number = STATES.get(state);
                        if (number == null) {
                            number = STATES.size();
                            STATES.put(state, number);
                            show.states.add(NbtUtils.writeBlockState(state));
                        }
                        show.laid.add(new InkShow.Laid(tick, x, y, z, number));
                    }
                }
            }
        }
        before = here;
    }

    private static BlockState[] blocks(Minecraft mc) {
        BlockState[] out = new BlockState[(WIDE * 2 + 1) * (WIDE * 2 + 1) * (HIGH + DEEP)];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int i = 0;
        for (int y = -DEEP; y < HIGH; y++) {
            for (int x = -WIDE; x <= WIDE; x++) {
                for (int z = -WIDE; z <= WIDE; z++) {
                    out[i++] = mc.level.getBlockState(p.set(middle.getX() + x, middle.getY() + 1 + y, middle.getZ() + z));
                }
            }
        }
        return out;
    }

    private static void finish() {
        show.length = Math.max(20, tick - quiet + 2);
        WAYS.forEach((id, way) -> TRACKS.get(id).way = way.stream().mapToInt(Integer::intValue).toArray());
        File file = new File(into, now.getPath() + ".nbt");
        file.getParentFile().mkdirs();
        try {
            NbtIo.writeCompressed(show.save(), file);
            Noirm.LOGGER.info("RECORDED {} {} ticks {} drawings {} others {} blocks {} bytes", now, show.length, show.asked.size(), show.others.size(), show.laid.size(), file.length());
        } catch (IOException e) {
            Noirm.LOGGER.error("Couldn't write {}", file, e);
        }
        show = null;
        now = null;
    }

    private static void prepare(Minecraft mc, ResourceLocation id) {
        var server = mc.getSingleplayerServer();
        BlockPos at = middle;
        server.execute(() -> {
            ServerLevel level = server.overworld();
            AABB all = new AABB(at).inflate(70, 50, 70);
            for (Entity e : level.getEntitiesOfClass(Entity.class, all)) {
                if (!(e instanceof Player)) {
                    e.discard();
                }
            }
            BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
            for (int x = -WIDE - 4; x <= WIDE + 4; x++) {
                for (int z = -WIDE - 4; z <= WIDE + 4; z++) {
                    for (int y = -DEEP; y <= HIGH; y++) {
                        BlockPos p = at.offset(x, y + 1, z);
                        BlockState want = y >= 0 ? air : y == -1 ? grass : dirt;
                        if (level.getBlockState(p) != want) {
                            level.setBlock(p, want, 2 | 16);
                        }
                    }
                }
            }
            JutsuDefinition def = JutsuData.get(id);
            if (def == null) {
                ready = -1;
                return;
            }
            double far = def.params().range() <= 0 ? 7 : Math.max(2.2, Math.min(8, def.params().range() * 0.8));
            SparringNinja one = NoirmEntities.SPARRING_NINJA.get().create(level), two = NoirmEntities.SPARRING_NINJA.get().create(level);
            one.setNoAi(true);
            two.setNoAi(true);
            Vec3 feet = Vec3.atBottomCenterOf(at.above());
            one.moveTo(feet.x, feet.y, feet.z, -90, 0);
            two.moveTo(feet.x + far, feet.y, feet.z, 90, 0);
            for (SparringNinja n : new SparringNinja[]{one, two}) {
                n.setYHeadRot(n.getYRot());
                n.setYBodyRot(n.getYRot());
                n.setPersistenceRequired();
                level.addFreshEntity(n);
                n.getAttribute(Attributes.MAX_HEALTH).setBaseValue(4000);
                n.setHealth(4000);
            }
            one.setTarget(two);
            one.setChakra(5000);
            origin = feet;
            casterId = one.getId();
            targetId = two.getId();
            ready = 1;
        });
    }

    private static void cast(Minecraft mc, ResourceLocation id) {
        var server = mc.getSingleplayerServer();
        int who = casterId;
        server.execute(() -> {
            if (!(server.overworld().getEntity(who) instanceof SparringNinja one)) {
                ready = -1;
                return;
            }
            JutsuDefinition def = JutsuData.get(id);
            try {
                if (def.cast() == com.noirm.jutsu.CastType.CHANNEL) {
                    JutsuCaster.show(one, id, 70);
                } else if (!JutsuCaster.fireStored(one, id, 1f)) {
                    ready = -1;
                }
            } catch (RuntimeException e) {
                Noirm.LOGGER.error("Casting {} for the recorder failed", id, e);
                ready = -1;
            }
        });
    }
}
