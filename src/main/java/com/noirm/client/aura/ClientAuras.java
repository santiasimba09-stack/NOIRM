package com.noirm.client.aura;

import com.noirm.Noirm;
import com.noirm.aura.AuraLook;
import com.noirm.aura.AuraShapeDef;
import com.noirm.aura.AuraState;
import com.noirm.client.vfx.ClientCloaks;
import com.noirm.client.vfx.VfxClient;
import com.noirm.client.vfx.VfxDefs;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.VfxKind;
import com.noirm.vfx.VfxOptions;
import com.noirm.vfx.VfxSettings;
import com.noirm.vfx.fx.Tones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * What the client knows about auras (docs/WAVE_UNIQUE_RUNS.md wave 6): each character's {@link AuraLook} from the server,
 * and what each state throws off every tick. The owner's words, state by state:
 * <ul>
 *   <li><b>charging</b>: "a dust ring, small stones lift, the air ripples" (dust of the very block you stand on);</li>
 *   <li><b>angry</b>: "red spikes"; <b>exhausted</b>: "low chakra flickers and breaks";</li>
 *   <li><b>powered-up</b>: the aura burns high; <b>Sage Mode</b>: "a calm breathing shimmer";</li>
 *   <li>the chakra texture shows in what rises off you (sparks, frost, embers, dust, shards, ink, light, gold);</li>
 *   <li>the rare <b>shapes</b> (shark, lion, dragon…) traced in motes around you, turned with your body.</li>
 * </ul>
 * {@link AuraLayer} draws the glow on the body, {@link AuraSight} what sensors see through walls.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class ClientAuras {
    static final class State {
        AuraLook look = AuraLook.NONE;
        long changed;
        final int seed;

        State(int id) {
            seed = (int) ((id * 2654435761L >>> 16) & 0x7FFF) + 1;
        }
    }

    /** The red that anger pulls the colour toward. */
    public static final int RAGE = 0xE01E14;

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static ClientLevel world;

    private ClientAuras() {}

    public static void receive(int entity, AuraLook look) {
        checkWorld();
        State state = STATES.computeIfAbsent(entity, State::new);
        AuraState before = state.look.state();
        state.look = look;
        Minecraft mc = Minecraft.getInstance();
        if (before != look.state() && mc.level != null) {
            state.changed = mc.level.getGameTime();
            Entity e = mc.level.getEntity(entity);
            if (e instanceof LivingEntity living && !living.isInvisible()) {
                flare(mc.level, living, look, before);
            }
        }
    }

    /** {@code entity}'s aura, or null if the server never sent one. */
    public static AuraLook of(int entity) {
        State state = STATES.get(entity);
        return state == null ? null : state.look;
    }

    /** The chakra colour of {@code entity} (0xRRGGBB), or {@code fallback}. */
    public static int color(int entity, int fallback) {
        AuraLook look = of(entity);
        return look == null ? fallback : look.color();
    }

    /** {@code argb} with its colour swapped for {@code entity}'s chakra colour (the Byakugan's silhouettes). */
    public static int tint(int entity, int argb) {
        AuraLook look = of(entity);
        return look == null ? argb : (argb & 0xFF000000) | (look.color() & 0xFFFFFF);
    }

    /** Ticks since {@code entity}'s aura last changed state (Sage Mode's brush stroke). */
    public static long since(int entity, long now) {
        State state = STATES.get(entity);
        return state == null ? Long.MAX_VALUE : now - state.changed;
    }

    static int seed(int entity) {
        State state = STATES.get(entity);
        return state == null ? 1 : state.seed;
    }

    /** A colour pulled toward red for anger. */
    public static int rage(int rgb) {
        return com.noirm.client.vfx.Chakra.lerp(rgb, RAGE, 0.65f);
    }

    private static void checkWorld() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            world = mc.level;
            STATES.clear();
        }
    }

    // ---------------------------------------------------------------- the moment it changes

    private static void flare(ClientLevel level, LivingEntity e, AuraLook look, AuraState before) {
        Tones tones = VfxClient.tones(look.color());
        Vec3 feet = e.position().add(0, 0.05, 0);
        Vec3 chest = e.position().add(0, e.getBbHeight() * 0.55, 0);
        float size = look.size();
        switch (look.state()) {
            case CHARGING -> {
                Vfx.burst(level, Vfx.ring(tones.mid(), 0.9f * size, 12), feet, 1, 0, 0);
                dust(level, e, 10, 0.8f * size);
            }
            case ANGRY -> Vfx.radial(level, new VfxOptions(VfxKind.SPARK, 0xFFFFFF, rage(look.color()), 0.1f, 0.02f, 10, 0f, 0.86f), chest, 14, 0.35);
            case POWERED -> {
                if (!ClientCloaks.of(e.getId()).cloaked()) {
                    Vfx.burst(level, Vfx.ring(tones.mid(), 1.6f * size, 14), feet, 1, 0, 0);
                    Vfx.burst(level, Vfx.ring(tones.core(), 1.1f * size, 10), chest, 1, 0, 0);
                    Vfx.radial(level, Vfx.glow(tones.core(), tones.mid(), 0.25f, 0.05f, 12), chest, 12, 0.25);
                }
            }
            case SAGE -> Vfx.burst(level, Vfx.ring(tones.mid(), 1.3f, 20), feet, 1, 0, 0);
            case HIDDEN -> {
                if (before.visible()) {
                    Vfx.burst(level, Vfx.glow(tones.mid(), tones.edge(), 0.2f, 0.02f, 10), chest, 5, 0.25, 0.02);
                }
            }
            default -> {
            }
        }
    }

    // ---------------------------------------------------------------- every tick

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        checkWorld();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused() || STATES.isEmpty()) {
            return;
        }
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        long now = mc.level.getGameTime();
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> entry = it.next();
            Entity entity = mc.level.getEntity(entry.getKey());
            if (entity == null || !entity.isAlive()) {
                it.remove();
                continue;
            }
            State state = entry.getValue();
            if (!state.look.visible() || !(entity instanceof LivingEntity living) || living.isInvisible()) {
                continue;
            }
            if (entity == mc.player && mc.options.getCameraType().isFirstPerson() && state.look.state() == AuraState.CALM) {
                continue; // your own calm aura would only fog the view
            }
            VfxSettings.Intensity intensity = VfxSettings.at(entity.distanceToSqr(eye));
            emit(mc.level, living, state, intensity, now);
        }
    }

    private static void emit(ClientLevel level, LivingEntity e, State st, VfxSettings.Intensity in, long now) {
        AuraLook look = st.look;
        RandomSource r = level.random;
        Tones tones = VfxClient.tones(look.color());
        float size = look.size();
        float p = in.particles;
        boolean cloaked = ClientCloaks.of(e.getId()).cloaked();
        switch (look.state()) {
            case CALM -> texture(level, e, look, tones, 0.45f * size * p, 0.6f, r);
            case CHARGING -> {
                dust(level, e, Math.round(3 * p), 0.6f + 0.6f * size);
                if (r.nextFloat() < 0.6f * p) {
                    stone(level, e, 0.5f + 0.7f * size, r);
                }
                if ((now + st.seed) % 8 == 0) {
                    Vfx.one(level, Vfx.ring(tones.mid(), 0.7f * size + 0.4f, 9), e.position().add(0, e.getBbHeight() * 0.5, 0), Vec3.ZERO);
                }
                inward(level, e, tones, 1.5f * size * p, r);
                texture(level, e, look, tones, 0.8f * size * p, 1.2f, r);
            }
            case GATHERING -> shimmer(level, e, tones, 0.5f * p, r);
            case ANGRY -> {
                spikes(level, e, rage(look.color()), 2f * size * p, r);
                texture(level, e, look, tones, 0.6f * size * p, 1.4f, r);
            }
            case EXHAUSTED -> flicker(level, e, tones, size, p, now + st.seed, r);
            case POWERED -> {
                texture(level, e, look, tones, (cloaked ? 0.5f : 2f) * size * p, 1.6f, r);
                if (!cloaked) {
                    licks(level, e, tones, 1.2f * size * p, r);
                    if ((now + st.seed) % 10 == 0) {
                        Vfx.one(level, new VfxOptions(VfxKind.GROUND_GLOW, tones.core(), tones.mid(), 0.6f * size + 0.5f, 1.4f * size, 14, 0f, 1f),
                                e.position().add(0, 0.05, 0), Vec3.ZERO);
                    }
                }
            }
            case SAGE -> shimmer(level, e, tones, 0.6f * p, r);
            default -> {
            }
        }
        if (!look.shape().isEmpty() && look.state().showsShape()) {
            AuraShapeDef def = VfxDefs.auraShape(look.shape());
            if (def != null) {
                trace(level, e, def, tones, Math.min(1.6f, size), p * (look.state() == AuraState.CHARGING ? 0.8f : 1f), r);
            }
        }
    }

    private static int count(float rate, RandomSource r) {
        return (int) rate + (r.nextFloat() < rate - (int) rate ? 1 : 0);
    }

    private static Vec3 onBody(LivingEntity e, double spread, RandomSource r) {
        double w = e.getBbWidth() * spread;
        return new Vec3(e.getX() + (r.nextDouble() - 0.5) * w * 2, e.getY() + r.nextDouble() * e.getBbHeight(), e.getZ() + (r.nextDouble() - 0.5) * w * 2);
    }

    /** What the chakra texture throws off: sparks, frost, embers, dust, shards, ink, light, gold, or soft glows. */
    private static void texture(ClientLevel level, LivingEntity e, AuraLook look, Tones tones, float rate, float speed, RandomSource r) {
        int n = count(rate, r);
        for (int i = 0; i < n; i++) {
            float s = 0.8f + r.nextFloat() * 0.5f;
            VfxOptions o = switch (look.particle()) {
                case "spark" -> new VfxOptions(VfxKind.ZAP, 0xFFFFFF, tones.mid(), 0.08f * s, 0.02f, 6 + r.nextInt(4), 0f, 0.8f);
                case "frost" -> new VfxOptions(VfxKind.CRYSTAL, 0xFFFFFF, tones.mid(), 0.07f * s, 0.03f, 18 + r.nextInt(8), -0.004f, 0.94f);
                case "ember" -> new VfxOptions(VfxKind.SPARK, 0xFFE0A0, tones.mid(), 0.07f * s, 0.02f, 16 + r.nextInt(8), -0.02f, 0.9f);
                case "dust" -> new VfxOptions(VfxKind.ASH, tones.mid(), tones.edge(), 0.1f * s, 0.06f, 22 + r.nextInt(8), -0.003f, 0.94f);
                case "shard" -> new VfxOptions(VfxKind.SHARD, tones.core(), tones.mid(), 0.07f * s, 0.04f, 14 + r.nextInt(6), -0.01f, 0.9f);
                case "ink" -> new VfxOptions(VfxKind.SOOT, tones.edge(), 0x050208, 0.2f * s, 0.45f, 20 + r.nextInt(8), -0.004f, 0.9f);
                case "light" -> new VfxOptions(VfxKind.GLOW, 0xFFFFFF, tones.core(), 0.2f * s, 0.04f, 12, -0.01f, 0.9f);
                case "gold" -> new VfxOptions(VfxKind.SPARK, 0xFFF4C0, 0xE8B030, 0.08f * s, 0.02f, 16 + r.nextInt(6), -0.015f, 0.9f);
                default -> new VfxOptions(VfxKind.GLOW, tones.core(), tones.mid(), 0.16f * s, 0.04f, 12 + r.nextInt(6), -0.01f, 0.9f);
            };
            Vfx.one(level, o, onBody(e, 0.7, r), new Vec3((r.nextDouble() - 0.5) * 0.02, (0.02 + r.nextDouble() * 0.03) * speed,
                    (r.nextDouble() - 0.5) * 0.02));
        }
    }

    /** The dust ring: dust of the block under your feet blown outward in a ring. */
    static void dust(ClientLevel level, LivingEntity e, int n, float radius) {
        RandomSource r = level.random;
        BlockPos below = e.blockPosition().below();
        BlockState ground = level.getBlockState(below);
        if (ground.isAir()) {
            return;
        }
        BlockParticleOption block = new BlockParticleOption(ParticleTypes.BLOCK, ground);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double d = radius * (0.7 + 0.3 * r.nextDouble());
            double x = e.getX() + Math.cos(a) * d, z = e.getZ() + Math.sin(a) * d;
            level.addParticle(block, x, e.getY() + 0.05, z, Math.cos(a) * 0.15, 0.05, Math.sin(a) * 0.15);
        }
    }

    /** Small stones lifting off the ground around you, in the ground's own colour. */
    private static void stone(ClientLevel level, LivingEntity e, float radius, RandomSource r) {
        BlockPos below = e.blockPosition().below();
        BlockState ground = level.getBlockState(below);
        if (ground.isAir()) {
            return;
        }
        int col = ground.getMapColor(level, below).col;
        if (col == 0) {
            col = 0x7A7A7A;
        }
        double a = r.nextDouble() * Math.PI * 2;
        double d = radius * (0.4 + 0.6 * r.nextDouble());
        Vec3 at = new Vec3(e.getX() + Math.cos(a) * d, e.getY() + 0.05, e.getZ() + Math.sin(a) * d);
        Vfx.one(level, new VfxOptions(VfxKind.SHARD, col, com.noirm.client.vfx.Chakra.lerp(col, 0, 0.5f), 0.06f + r.nextFloat() * 0.05f, 0.05f,
                28 + r.nextInt(16), -0.012f, 0.97f), at, new Vec3((r.nextDouble() - 0.5) * 0.01, 0.04 + r.nextDouble() * 0.03, (r.nextDouble() - 0.5) * 0.01));
    }

    /** Chakra drawn in from the air around you while you charge. */
    private static void inward(ClientLevel level, LivingEntity e, Tones tones, float rate, RandomSource r) {
        int n = count(rate, r);
        Vec3 core = e.position().add(0, e.getBbHeight() * 0.55, 0);
        for (int i = 0; i < n; i++) {
            Vec3 dir = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.5, r.nextGaussian()).normalize();
            double d = 1.4 + r.nextDouble() * 0.8;
            Vfx.one(level, Vfx.glow(tones.mid(), tones.core(), 0.14f, 0.05f, 10), core.add(dir.scale(d)), dir.scale(-d / 10));
        }
    }

    /** Red spikes: fast sharp sparks shooting up off the body, now and then a lick of red flame. */
    private static void spikes(ClientLevel level, LivingEntity e, int red, float rate, RandomSource r) {
        int n = count(rate, r);
        for (int i = 0; i < n; i++) {
            Vfx.one(level, new VfxOptions(VfxKind.SPARK, 0xFFE0D0, red, 0.11f, 0.02f, 7 + r.nextInt(4), 0f, 0.82f), onBody(e, 0.6, r),
                    new Vec3((r.nextDouble() - 0.5) * 0.05, 0.16 + r.nextDouble() * 0.12, (r.nextDouble() - 0.5) * 0.05));
        }
        if (r.nextFloat() < 0.35f * rate) {
            Vfx.one(level, new VfxOptions(VfxKind.TONGUE, 0xFF8070, red, 0.22f, 0.04f, 9, -0.03f, 0.9f), onBody(e, 0.5, r), new Vec3(0, 0.08, 0));
        }
    }

    /** Low chakra: a weak glow that keeps going out, and now and then breaks apart. */
    private static void flicker(ClientLevel level, LivingEntity e, Tones tones, float size, float p, long tick, RandomSource r) {
        if (r.nextFloat() < 0.45f * p) {
            Vfx.one(level, new VfxOptions(VfxKind.GLOW, tones.mid(), tones.edge(), 0.14f, 0.02f, 4 + r.nextInt(4), 0f, 0.85f), onBody(e, 0.6, r),
                    new Vec3(0, 0.01, 0));
        }
        if (tick % 30 == 0) {
            Vec3 chest = e.position().add(0, e.getBbHeight() * 0.55, 0);
            Vfx.radial(level, new VfxOptions(VfxKind.GLOW, tones.mid(), tones.edge(), 0.12f, 0.01f, 9, 0.01f, 0.88f), chest, Math.round(6 * size), 0.12);
            Vfx.one(level, new VfxOptions(VfxKind.SMOKE, 0x8A8A8A, 0x303030, 0.2f, 0.35f, 18, -0.005f, 0.92f), chest, new Vec3(0, 0.02, 0));
        }
    }

    /** Powered up: flame tongues licking high off the body. */
    private static void licks(ClientLevel level, LivingEntity e, Tones tones, float rate, RandomSource r) {
        int n = count(rate, r);
        for (int i = 0; i < n; i++) {
            float s = 0.8f + r.nextFloat() * 0.5f;
            Vfx.one(level, new VfxOptions(VfxKind.TONGUE, tones.core(), tones.mid(), 0.22f * s, 0.05f, 10 + r.nextInt(6), -0.03f, 0.9f),
                    onBody(e, 0.5, r), new Vec3((r.nextDouble() - 0.5) * 0.03, 0.06 + r.nextDouble() * 0.05, (r.nextDouble() - 0.5) * 0.03));
        }
    }

    /** Sage Mode and gathering: slow, soft motes drifting up close to the skin. */
    private static void shimmer(ClientLevel level, LivingEntity e, Tones tones, float rate, RandomSource r) {
        int n = count(rate, r);
        for (int i = 0; i < n; i++) {
            Vfx.one(level, new VfxOptions(VfxKind.GLOW, tones.core(), tones.mid(), 0.1f, 0.03f, 24, -0.003f, 0.96f), onBody(e, 0.55, r),
                    new Vec3(0, 0.012, 0));
        }
    }

    /** A shaped aura: motes along its outline (and its eyes), turned with the body. */
    private static void trace(ClientLevel level, LivingEntity e, AuraShapeDef def, Tones tones, float scale, float p, RandomSource r) {
        float total = def.length();
        if (total <= 0f) {
            return;
        }
        float yaw = e.yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);   // forward
        double rx = -Mth.cos(yaw), rz = -Mth.sin(yaw);  // right
        int n = Math.round(def.density() * p);
        for (int i = 0; i < n; i++) {
            float pick = r.nextFloat() * total;
            float[] at = null;
            outer:
            for (List<List<Float>> line : def.lines()) {
                for (int k = 1; k < line.size(); k++) {
                    float len = AuraShapeDef.segment(line, k);
                    if (pick <= len) {
                        float t = len <= 0f ? 0f : pick / len;
                        List<Float> a = line.get(k - 1), b = line.get(k);
                        at = new float[] {Mth.lerp(t, a.get(0), b.get(0)), Mth.lerp(t, a.get(1), b.get(1)), Mth.lerp(t, a.get(2), b.get(2))};
                        break outer;
                    }
                    pick -= len;
                }
            }
            if (at == null) {
                continue;
            }
            Vfx.one(level, new VfxOptions(VfxKind.GLOW, tones.core(), tones.mid(), 0.13f * scale, 0.05f, 5, 0f, 0.9f), place(e, at, scale, fx, fz, rx, rz, r),
                    new Vec3(0, 0.008, 0));
        }
        for (List<Float> eye : def.eyes()) {
            float[] at = {eye.get(0), eye.get(1), eye.get(2)};
            Vfx.one(level, new VfxOptions(VfxKind.GLOW, 0xFFFFFF, tones.core(), 0.22f * scale, 0.1f, 3, 0f, 1f), place(e, at, scale, fx, fz, rx, rz, null),
                    Vec3.ZERO);
        }
    }

    private static Vec3 place(LivingEntity e, float[] at, float scale, double fx, double fz, double rx, double rz, RandomSource jitter) {
        double j = jitter == null ? 0 : 0.03;
        double jx = jitter == null ? 0 : (jitter.nextDouble() - 0.5) * j * 2;
        double jy = jitter == null ? 0 : (jitter.nextDouble() - 0.5) * j * 2;
        double x = at[0] * scale, y = at[1] * scale, z = at[2] * scale;
        return new Vec3(e.getX() + rx * x + fx * z + jx, e.getY() + y + jy, e.getZ() + rz * x + fz * z);
    }
}
