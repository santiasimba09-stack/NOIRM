package com.noirm.client.eyes;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.ClientCombat;
import com.noirm.client.vfx.Chakra;
import com.noirm.client.vfx.VfxClient;
import com.noirm.client.vfx.VfxWorld;
import com.noirm.dojutsu.HyugaPackets;
import com.noirm.dojutsu.HyugaPackets.Kind;
import com.noirm.vfx.fx.Tones;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the Hyūga's arts look like in the world (docs/WAVE_BOTH_EYES.md), as {@link HyugaPackets} tells it: the flash of a
 * palm that goes in at the chest and out of the back, the trigram under the feet and the field of the 64 Palms, the turning
 * dome, the net of blades, the Air Palm and the Sun's Eye. The lions and the veins ride the body: {@link HyugaLayer}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class HyugaView {
    /** Something standing round a body: since when, until when, and how it is told. */
    static final class Shown {
        final Kind kind;
        final long since;
        long until;
        float size, sizeBefore;
        int colour, extra;
        double ground = Double.NaN;
        Vec3 from, look;

        Shown(Kind kind, long since) {
            this.kind = kind;
            this.since = since;
        }

        float age() {
            return time() - since;
        }

        /** 1 while it stands, down to 0 as it goes. */
        float fade() {
            return Mth.clamp(1f - (time() - until) / FADE, 0f, 1f);
        }

        Tones tones() {
            return VfxClient.tones(colour);
        }
    }

    private record Flash(int target, Vec3 dir, float height, float power, Tones tones, long since, int seed) {}

    private record Bite(int side, long since) {}

    static final float FADE = 8f;
    private static final Chakra.Strip STRIP = new Chakra.Strip();
    private static final Map<Integer, EnumMap<Kind, Shown>> SHOWN = new HashMap<>();
    private static final List<Flash> FLASHES = new ArrayList<>();
    private static final Map<Integer, Bite> BITES = new HashMap<>();
    private static ClientLevel world;

    private HyugaView() {}

    static float time() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() + mc.getFrameTime();
    }

    private static void checkWorld() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != world) {
            world = level;
            SHOWN.clear();
            FLASHES.clear();
            BITES.clear();
            RhythmHud.clear();
        }
    }

    // ---------------------------------------------------------------- told

    public static void palm(HyugaPackets.Palm packet) {
        checkWorld();
        Entity target = world == null ? null : world.getEntity(packet.target());
        if (target == null) {
            return;
        }
        Entity attacker = world.getEntity(packet.attacker());
        Vec3 dir = attacker == null || attacker == target ? target.getLookAngle().reverse() : target.position().subtract(attacker.position());
        dir = new Vec3(dir.x, 0, dir.z);
        dir = dir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : dir.normalize();
        if (FLASHES.size() > 96) {
            FLASHES.remove(0);
        }
        FLASHES.add(new Flash(target.getId(), dir, packet.height(), packet.power(), VfxClient.tones(packet.colour()), world.getGameTime(), world.random.nextInt(9999)));
        Minecraft mc = Minecraft.getInstance();
        if (packet.power() > 0.8f && (attacker == mc.player || target == mc.player)) {
            ClientCombat.addShake(0.35f);
        }
    }

    public static void show(HyugaPackets.Show packet) {
        checkWorld();
        if (world == null) {
            return;
        }
        long now = world.getGameTime();
        if (packet.kind() == Kind.BITE) {
            BITES.put(packet.entity(), new Bite(packet.extra(), now));
            return;
        }
        EnumMap<Kind, Shown> body = SHOWN.computeIfAbsent(packet.entity(), e -> new EnumMap<>(Kind.class));
        Shown shown = body.get(packet.kind());
        if (packet.ticks() <= 0) {
            if (shown != null) {
                shown.until = Math.min(shown.until, now);
            }
            return;
        }
        if (shown == null || now > shown.until + 2 || packet.kind() == Kind.AIR) {
            shown = new Shown(packet.kind(), now);
            shown.sizeBefore = packet.size();
            Entity entity = world.getEntity(packet.entity());
            if (entity != null) {
                shown.look = entity.getLookAngle();
                shown.from = entity.getEyePosition().add(0, -0.35, 0).add(shown.look.scale(0.7));
            }
            body.put(packet.kind(), shown);
        }
        shown.until = now + packet.ticks();
        shown.size = packet.size();
        shown.colour = packet.colour();
        shown.extra = packet.extra();
    }

    public static void rhythm(HyugaPackets.Rhythm packet) {
        checkWorld();
        RhythmHud.beat(packet);
    }

    /** What of {@code kind} stands round {@code entity}, or null. */
    static Shown shown(int entity, Kind kind) {
        EnumMap<Kind, Shown> body = SHOWN.get(entity);
        return body == null ? null : body.get(kind);
    }

    /** A lion's jaws: 0 nothing, up to 1 opening, -1 just shut. */
    static float bite(int entity, int side, float partial) {
        Bite bite = BITES.get(entity);
        if (bite == null || bite.side != side) {
            return 0f;
        }
        float t = time() - bite.since;
        return t < 3 ? t / 3f : t < 8 ? -1f : 0f;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        checkWorld();
        if (world == null || SHOWN.isEmpty() && FLASHES.isEmpty() && BITES.isEmpty()) {
            return;
        }
        long now = world.getGameTime();
        SHOWN.values().removeIf(body -> {
            body.values().removeIf(s -> now > s.until + FADE);
            body.values().forEach(s -> s.sizeBefore += (s.size - s.sizeBefore) * 0.25f);
            return body.isEmpty();
        });
        FLASHES.removeIf(f -> now - f.since > 16);
        BITES.values().removeIf(b -> now - b.since > 12);
    }

    // ---------------------------------------------------------------- drawn

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            Chakra.world(true);
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) { // after the clouds, which would paint over it
            return;
        }
        Chakra.world(false);
        if (SHOWN.isEmpty() && FLASHES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level != world) {
            return;
        }
        // here the camera's turn is on the model view already, and our points carry it themselves
        PoseStack view = RenderSystem.getModelViewStack();
        view.pushPose();
        view.setIdentity();
        RenderSystem.applyModelViewMatrix();
        draw(mc, event);
        view.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.depthMask(Minecraft.useShaderTransparency());
    }

    private static void draw(Minecraft mc, RenderLevelStageEvent event) {
        Camera camera = event.getCamera();
        Vec3 eye = camera.getPosition();
        float partial = event.getPartialTick();
        PoseStack stack = event.getPoseStack();
        Matrix4f pose = stack.last().pose();
        MultiBufferSource.BufferSource buffers = Chakra.WORLD; // the bodies' own light (HyugaLayer) is in it already
        for (Map.Entry<Integer, EnumMap<Kind, Shown>> entry : SHOWN.entrySet()) {
            Entity entity = mc.level.getEntity(entry.getKey());
            if (entity == null) {
                continue;
            }
            Vec3 at = entity.getPosition(partial).subtract(eye);
            boolean me = entity == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            double off = at.add(0, entity.getBbHeight() * 0.5, 0).length();
            for (Shown shown : entry.getValue().values()) {
                switch (shown.kind) {
                    case TRIGRAM -> {
                        if (shown(entity.getId(), Kind.FIELD) == null) {
                            trigram(buffers, pose, entity, at, shown, partial);
                        }
                    }
                    case FIELD -> field(buffers, pose, entity, at, shown, partial);
                    case DOME -> dome(buffers, stack, at.add(0, entity.getBbHeight() * 0.5, 0), entity.getBbHeight() * 0.5f, shown, me || off < shown.size * 1.05, entity.getId());
                    case NET -> net(buffers, pose, at.add(0, entity.getBbHeight() * 0.55, 0), shown, me || off < shown.size, entity.getId());
                    case AIR -> air(buffers, pose, eye, shown);
                    case SUN -> sun(buffers, pose, camera, entity, at, shown, partial, me);
                    default -> {
                    }
                }
            }
        }
        for (Flash flash : FLASHES) {
            Entity target = mc.level.getEntity(flash.target);
            if (target != null) {
                flash(buffers, pose, camera, target, target.getPosition(partial).subtract(eye), flash);
            }
        }
        buffers.endBatch(Chakra.SHEET);
        buffers.endBatch(Chakra.GLOW);
        Chakra.flushSeen(buffers);
    }

    /** Flat on the ground: strokes and arcs round a middle. */
    private static final class Ground {
        final VertexConsumer over, light;
        final Matrix4f pose;
        final float x, y, z, turn;

        Ground(MultiBufferSource buffers, Matrix4f pose, float x, float y, float z, float turn) {
            this.over = buffers.getBuffer(Chakra.SHEET);
            this.light = buffers.getBuffer(Chakra.GLOW);
            this.pose = pose;
            this.x = x;
            this.y = y;
            this.z = z;
            this.turn = turn;
        }

        /** From one point to another, both given as angle and radius. */
        void stroke(float a0, float r0, float a1, float r1, float half, int row, float alpha, float glow) {
            float x0 = x + (float) Math.cos(a0 + turn) * r0, z0 = z + (float) Math.sin(a0 + turn) * r0;
            float x1 = x + (float) Math.cos(a1 + turn) * r1, z1 = z + (float) Math.sin(a1 + turn) * r1;
            quad(x0, z0, x1, z1, half, row, alpha, glow);
        }

        void quad(float x0, float z0, float x1, float z1, float half, int row, float alpha, float glow) {
            float dx = x1 - x0, dz = z1 - z0, len = Mth.sqrt(dx * dx + dz * dz);
            if (len < 1e-5f) {
                return;
            }
            put(over, x0, z0, x1, z1, -dz / len * half, dx / len * half, row, alpha);
            if (glow > 0) {
                put(light, x0, z0, x1, z1, -dz / len * half * 3.4f, dx / len * half * 3.4f, row, alpha * glow);
            }
        }

        private void put(VertexConsumer vc, float x0, float z0, float x1, float z1, float sx, float sz, int row, float alpha) {
            Chakra.vertex(vc, pose, null, x0 - sx, y, z0 - sz, 0, 0.3f, 0, 1, 0, row, Chakra.LINE, 0, alpha, 0, 0);
            Chakra.vertex(vc, pose, null, x0 + sx, y, z0 + sz, 1, 0.3f, 0, 1, 0, row, Chakra.LINE, 0, alpha, 0, 0);
            Chakra.vertex(vc, pose, null, x1 + sx, y, z1 + sz, 1, 0.4f, 0, 1, 0, row, Chakra.LINE, 0, alpha, 0, 0);
            Chakra.vertex(vc, pose, null, x1 - sx, y, z1 - sz, 0, 0.4f, 0, 1, 0, row, Chakra.LINE, 0, alpha, 0, 0);
        }

        void arc(float cx, float cz, float r, float from, float to, int steps, float half, int row, float alpha, float glow) {
            for (int i = 0; i < steps; i++) {
                float a0 = from + (to - from) * i / steps, a1 = from + (to - from) * (i + 1) / steps;
                quad(cx + Mth.cos(a0) * r, cz + Mth.sin(a0) * r, cx + Mth.cos(a1) * r, cz + Mth.sin(a1) * r, half, row, alpha, glow);
            }
        }

        void circle(float r, int steps, float half, int row, float alpha, float glow) {
            arc(x, z, r, 0, Mth.TWO_PI, steps, half, row, alpha, glow);
        }
    }

    /** The eight trigrams round the circle (bottom bar first; 1 whole, 0 broken). */
    private static final int[] TRIGRAMS = {0b111, 0b011, 0b101, 0b001, 0b000, 0b100, 0b010, 0b110};

    /** Where the ground under someone was when they last stood on it (camera-relative). */
    private static float groundY(Entity entity, Shown shown, Vec3 at, double feet) {
        if (Double.isNaN(shown.ground) || entity.onGround() || Math.abs(feet - shown.ground) > 4) {
            shown.ground = feet;
        }
        return (float) (at.y + shown.ground - feet) + 0.035f;
    }

    private static void trigram(MultiBufferSource buffers, Matrix4f pose, Entity entity, Vec3 at, Shown shown, float partial) {
        float fill = shown.sizeBefore + (shown.size - shown.sizeBefore) * 0.25f * partial;
        float fade = shown.fade() * Mth.clamp(shown.age() / 8f, 0, 1);
        float r = 0.75f + 1.05f * fill;
        Ground g = new Ground(buffers, pose, (float) at.x, groundY(entity, shown, at, entity.getPosition(partial).y), (float) at.z, time() * 0.008f);
        wheel(g, r, fill * 8f, fade * (0.5f + 0.5f * fill), Chakra.row(shown.tones()), fill >= 0.995f ? 0.55f + 0.25f * Mth.sin(time() * 0.35f) : 0.28f);
    }

    /** The circle itself: rims, the two halves turning in the middle, and the eight trigrams, {@code lit} of them burning. */
    private static void wheel(Ground g, float r, float lit, float alpha, int row, float glow) {
        float line = 0.016f + 0.008f * r;
        g.circle(r, 56, line * 1.2f, row, alpha, glow);
        g.circle(r * 0.93f, 56, line * 0.6f, row, alpha * 0.7f, 0);
        g.circle(r * 0.40f, 36, line * 0.9f, row, alpha, glow * 0.6f);
        // the two halves
        float h = r * 0.20f, cos = Mth.cos(-g.turn * 3f), sin = Mth.sin(-g.turn * 3f);
        g.arc(g.x + cos * h, g.z + sin * h, h, -g.turn * 3f, -g.turn * 3f + Mth.PI, 12, line * 0.8f, row, alpha, glow * 0.6f);
        g.arc(g.x - cos * h, g.z - sin * h, h, -g.turn * 3f + Mth.PI, -g.turn * 3f + Mth.TWO_PI, 12, line * 0.8f, row, alpha, glow * 0.6f);
        g.arc(g.x + cos * h, g.z + sin * h, h * 0.18f, 0, Mth.TWO_PI, 8, line, row, alpha, glow);
        g.arc(g.x - cos * h, g.z - sin * h, h * 0.18f, 0, Mth.TWO_PI, 8, line, row, alpha, glow);
        for (int i = 0; i < 8; i++) {
            float a = Mth.TWO_PI * i / 8f;
            float on = Mth.clamp(lit - i, 0f, 1f);
            float strong = alpha * (0.3f + 0.7f * on);
            g.stroke(a + Mth.PI / 8, r * 0.93f, a + Mth.PI / 8, r, line * 0.8f, row, alpha, 0);
            for (int bar = 0; bar < 3; bar++) {
                float rr = r * (0.53f + 0.13f * bar);
                float wide = r * 0.125f;
                float half = line * (1.5f + 0.5f * on);
                float spread = (float) Math.atan2(wide, rr), reach = Mth.sqrt(rr * rr + wide * wide);
                if ((TRIGRAMS[i] >> bar & 1) == 1) {
                    g.stroke(a - spread, reach, a + spread, reach, half, row, strong, glow * on * 1.6f);
                } else {
                    float gap = (float) Math.atan2(wide * 0.22f, rr), near = Mth.sqrt(rr * rr + wide * wide * 0.05f);
                    g.stroke(a - spread, reach, a - gap, near, half, row, strong, glow * on * 1.6f);
                    g.stroke(a + gap, near, a + spread, reach, half, row, strong, glow * on * 1.6f);
                }
            }
        }
    }

    /** The field of the 64 Palms: the wheel in the middle and six rings of 2, 4, 8, 16, 32, 64 marks that light wave by wave. */
    private static void field(MultiBufferSource buffers, Matrix4f pose, Entity entity, Vec3 at, Shown shown, float partial) {
        float grow = Mth.clamp(shown.age() / 7f, 0, 1);
        grow = 1 - (1 - grow) * (1 - grow) * (1 - grow);
        float fade = shown.fade();
        float r = shown.size <= 0 ? shown.sizeBefore : shown.size;
        r *= grow * (1f + 0.12f * (1 - fade));
        float t = time();
        float y = groundY(entity, shown, at, entity.getPosition(partial).y);
        int row = Chakra.row(shown.tones());
        Ground still = new Ground(buffers, pose, (float) at.x, y, (float) at.z, 0);
        still.circle(r * 1.02f, 84, 0.035f, row, fade, 0.5f);
        still.circle(r * 0.98f, 84, 0.012f, row, fade * 0.8f, 0);
        wheel(new Ground(buffers, pose, (float) at.x, y, (float) at.z, t * 0.02f), r * 0.44f, Math.min(8, shown.extra * 1.4f), fade, row, 0.45f);
        for (int ring = 0; ring < 6; ring++) {
            int marks = 2 << ring;
            boolean lit = ring < shown.extra;
            float fresh = lit && ring == shown.extra - 1 ? 1f : 0f;
            float rr = r * (0.52f + 0.082f * ring);
            Ground g = new Ground(buffers, pose, (float) at.x, y + 0.002f * ring, (float) at.z, (ring % 2 == 0 ? 1 : -1) * t * (0.035f - 0.004f * ring) * (lit ? 1f : 0.35f));
            float half = lit ? 0.022f + 0.012f * fresh : 0.012f;
            float span = Mth.TWO_PI / marks;
            for (int i = 0; i < marks; i++) {
                float a = span * i;
                float cut = Math.min(0.72f, 0.5f + 0.03f * marks);
                int steps = Math.max(1, 20 / marks);
                for (int s = 0; s < steps; s++) { // an arc for each palm, and a short tick inward: a hand's edge
                    float a0 = a + span * cut * s / steps, a1 = a + span * cut * (s + 1) / steps;
                    g.stroke(a0, rr, a1, rr, half, row, fade * (lit ? 1f : 0.28f), lit ? 0.35f + 0.35f * fresh : 0f);
                }
                g.stroke(a, rr, a, rr - r * 0.03f, half, row, fade * (lit ? 1f : 0.28f), 0);
            }
        }
    }

    // ---------------------------------------------------------------- the dome

    private static void dome(MultiBufferSource buffers, PoseStack stack, Vec3 at, float feet, Shown shown, boolean inside, int seed) {
        float grow = Mth.clamp(shown.age() / 4f, 0, 1), fade = shown.fade();
        if (time() > shown.until) {
            fade *= fade;
        }
        float r = Math.max(shown.size, shown.sizeBefore) * (0.35f + 0.65f * grow + 0.18f * (float) Math.sin(Math.PI * grow) * (1 - grow)) * (1f + 0.3f * (1 - fade));
        float alpha = fade * (inside ? 0.3f : 0.95f) * Mth.clamp(shown.age() / 2f, 0.2f, 1f);
        Tones tones = shown.tones();
        int row = Chakra.row(tones);
        VertexConsumer over = buffers.getBuffer(Chakra.SHEET);
        PoseStack.Pose p = stack.last();
        ball(over, p, at, r, feet, 40, 18, row, alpha, shown.extra == 1 ? 0.2f : 0.7f, inside ? 0 : Chakra.INK, seed);
        if (!inside) {
            ball(over, p, at, r * 0.86f, feet, 28, 12, row, alpha * 0.45f, 1f, 0, seed + 17);
        }
        // long strokes thrown round it: light ones, and a few of ink
        VertexConsumer light = buffers.getBuffer(Chakra.GLOW);
        int ink = Chakra.row(new Tones(Chakra.lerp(tones.edge(), 0, 0.5f), Chakra.lerp(tones.edge(), 0, 0.6f), 0x05070C));
        RandomSource random = RandomSource.create(seed);
        for (int i = 0; i < 16; i++) {
            boolean dark = i % 4 == 3;
            float h = (random.nextFloat() * 1.5f - 0.35f) * 0.95f, tilt = (random.nextFloat() - 0.5f) * 0.35f, speed = 0.55f + random.nextFloat() * 0.5f;
            float start = random.nextFloat() * Mth.TWO_PI - time() * speed, span = 1.1f + random.nextFloat() * 1.2f;
            float rr = r * (1.01f + 0.05f * random.nextFloat());
            float width = r * (dark ? 0.012f : 0.022f) * (0.7f + random.nextFloat() * 0.8f);
            strokeRound(dark ? over : light, p.pose(), at, rr, h, tilt, start, span, width, dark ? ink : row, alpha * (dark ? 0.7f : 0.8f), -feet);
        }
    }

    /** An arc round an upright ball at height {@code h} of its radius, leaning by {@code tilt}; not under {@code floor}. */
    private static void strokeRound(VertexConsumer vc, Matrix4f pose, Vec3 at, float r, float h, float tilt, float start, float span, float width, int row, float alpha, float floor) {
        int steps = 16;
        STRIP.clear();
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps, a = start + span * t;
            float y = Mth.clamp(h + tilt * Mth.sin(a), -0.99f, 0.99f), flat = Mth.sqrt(1 - y * y) * r;
            STRIP.add((float) at.x + Mth.cos(a) * flat, (float) at.y + Math.max(floor + 0.03f, y * r), (float) at.z + Mth.sin(a) * flat);
        }
        STRIP.draw(vc, pose, width, row, Chakra.STROKE, 0.3f, alpha, 0);
    }

    private static void ball(VertexConsumer vc, PoseStack.Pose p, Vec3 at, float r, float feet, int around, int up, int row, float alpha, float fast, int flags, int seed) {
        // from just under the ground to the crown
        float low = (float) Math.asin(Mth.clamp((-feet - 0.1f) / r, -1f, 1f));
        for (int j = 0; j < up; j++) {
            float f0 = low + (Mth.HALF_PI - low) * j / up, f1 = low + (Mth.HALF_PI - low) * (j + 1) / up;
            for (int i = 0; i < around; i++) {
                float a0 = Mth.TWO_PI * i / around, a1 = Mth.TWO_PI * (i + 1) / around;
                corner(vc, p, at, r, feet, a0, f0, i / (float) around, row, alpha, fast, flags, seed);
                corner(vc, p, at, r, feet, a0, f1, i / (float) around, row, alpha, fast, flags, seed);
                corner(vc, p, at, r, feet, a1, f1, (i + 1) / (float) around, row, alpha, fast, flags, seed);
                corner(vc, p, at, r, feet, a1, f0, (i + 1) / (float) around, row, alpha, fast, flags, seed);
            }
        }
    }

    private static void corner(VertexConsumer vc, PoseStack.Pose p, Vec3 at, float r, float feet, float a, float f, float u, int row, float alpha, float fast, int flags, int seed) {
        float c = (float) Math.cos(f), nx = (float) Math.cos(a) * c, ny = (float) Math.sin(f), nz = (float) Math.sin(a) * c;
        float h = Mth.clamp((ny * r + feet) / (r + feet), 0f, 1f);
        Chakra.vertex(vc, p.pose(), p.normal(), (float) at.x + nx * r, (float) at.y + ny * r, (float) at.z + nz * r, u, h, nx, ny, nz, row, Chakra.SPIN, fast, alpha, flags, seed);
    }

    // ---------------------------------------------------------------- the net of blades

    private static final int BLADE_EVERY = 2, BLADES = 8, BLADE_LIFE = 9;

    private static void net(MultiBufferSource buffers, Matrix4f pose, Vec3 at, Shown shown, boolean inside, int seed) {
        float t = time(), fade = shown.fade() * Mth.clamp(shown.age() / 5f, 0, 1);
        int row = Chakra.row(shown.tones());
        VertexConsumer light = buffers.getBuffer(Chakra.GLOW), over = buffers.getBuffer(Chakra.SHEET);
        long slot = (long) Math.floor(t / BLADE_EVERY);
        for (long k = slot - BLADE_LIFE / BLADE_EVERY - 1; k <= slot; k++) {
            float age = t - k * BLADE_EVERY;
            if (age < 0 || age > BLADE_LIFE) {
                continue;
            }
            RandomSource random = RandomSource.create(k * 7919L + seed);
            random.nextInt();
            for (int b = 0; b < BLADES; b++) {
                // a cut: an arc of a great circle, its tip running ahead and its tail thinning out behind
                Vector3f u = new Vector3f((float) random.nextGaussian(), (float) random.nextGaussian() * 0.8f, (float) random.nextGaussian()).normalize();
                Vector3f v = new Vector3f((float) random.nextGaussian(), (float) random.nextGaussian(), (float) random.nextGaussian()).cross(u).normalize();
                float r = shown.size * (0.72f + 0.3f * random.nextFloat()), span = 1.7f + 1.5f * random.nextFloat();
                float run = Mth.clamp((age - b * 0.35f) / 4.5f, 0f, 1f);
                if (run <= 0f) {
                    continue;
                }
                run = 1 - (1 - run) * (1 - run);
                float tail = Mth.clamp((age - 4f) / (BLADE_LIFE - 4f), 0f, 1f);
                float alpha = fade * (1f - tail * tail) * (inside ? 0.7f : 1f);
                float from = span * tail * 0.8f, to = span * run;
                int steps = 14;
                STRIP.clear();
                for (int i = 0; i <= steps; i++) {
                    float a = from + (to - from) * i / steps, c = Mth.cos(a) * r, s = Mth.sin(a) * r;
                    STRIP.add((float) at.x + u.x * c + v.x * s, (float) at.y + u.y * c + v.y * s, (float) at.z + u.z * c + v.z * s);
                }
                STRIP.draw(over, pose, 0.012f, row, Chakra.STROKE, 0f, alpha, 0);
                STRIP.draw(light, pose, 0.05f, row, Chakra.STROKE, 1f, alpha * 0.6f, 0);
            }
        }
    }

    // ---------------------------------------------------------------- the Air Palm

    private static void air(MultiBufferSource buffers, Matrix4f pose, Vec3 eye, Shown shown) {
        if (shown.from == null) {
            return;
        }
        float life = shown.until - shown.since, p = Mth.clamp(shown.age() / Math.max(1f, life), 0f, 1.4f);
        float far = shown.size * Mth.clamp(p * 3.6f, 0f, 1f), alpha = Mth.clamp(1.5f - p * 1.5f, 0f, 1f);
        if (alpha <= 0f) {
            return;
        }
        Vec3 dir = shown.look, side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir);
        Vec3 from = shown.from.subtract(eye);
        int row = Chakra.row(shown.tones());
        VertexConsumer light = buffers.getBuffer(Chakra.GLOW);
        float big = shown.extra == 1 ? 1f : 0.65f;
        for (int k = 0; k < 5; k++) {
            float s = far - k * 0.75f;
            if (s < 0) {
                continue;
            }
            float r = big * (0.32f + 0.09f * s) * (1f - 0.08f * k);
            disc(light, pose, from.add(dir.scale(s)), side, up, r, row, Chakra.RING, 0.34f - 0.04f * k, alpha * (1f - 0.16f * k), k * 31);
        }
        Vec3 head = from.add(dir.scale(far));
        disc(light, pose, head, side, up, big * Mth.clamp((float) head.length() * 0.28f, 0.1f, 0.75f), row, Chakra.HALO, 0, alpha * 0.8f, 3);
        for (int i = 0; i < 10; i++) {
            float a = Mth.TWO_PI * i / 10f + i * 0.7f, r = big * (0.2f + 0.14f * (i % 3));
            Vec3 off = side.scale(Mth.cos(a) * r).add(up.scale(Mth.sin(a) * r));
            Vec3 b = from.add(dir.scale(Math.max(0, far - 0.2 * (i % 4)))).add(off), c = from.add(dir.scale(Math.max(0, far - 2.4 - 0.5 * (i % 3)))).add(off.scale(0.7));
            Chakra.ribbon(light, pose, (float) c.x, (float) c.y, (float) c.z, (float) b.x, (float) b.y, (float) b.z, 0.03f, 0.03f, 0, 1, row, Chakra.STROKE, 0.5f, alpha * 0.8f, alpha * 0.8f, 0);
        }
    }

    /** A square in the plane of {@code side} and {@code up}. */
    private static void disc(VertexConsumer vc, Matrix4f pose, Vec3 at, Vec3 side, Vec3 up, float r, int row, int mode, float param, float alpha, int seed) {
        for (int i = 0; i < 4; i++) {
            float u = i == 1 || i == 2 ? 1 : 0, v = i >= 2 ? 1 : 0, a = (u * 2 - 1) * r, b = (v * 2 - 1) * r;
            Chakra.vertex(vc, pose, null, (float) (at.x + side.x * a + up.x * b), (float) (at.y + side.y * a + up.y * b), (float) (at.z + side.z * a + up.z * b),
                    u, v, 0, 0, 1, row, mode, param, alpha, 0, seed);
        }
    }

    // ---------------------------------------------------------------- a palm lands

    private static void flash(MultiBufferSource buffers, Matrix4f pose, Camera camera, Entity target, Vec3 at, Flash flash) {
        float t = time() - flash.since, power = flash.power;
        float life = 6f + 8f * power;
        if (t > life) {
            return;
        }
        int row = Chakra.row(flash.tones);
        float half = target.getBbWidth() * 0.5f, big = Mth.clamp(target.getBbHeight() / 1.8f, 0.6f, 3f);
        Vec3 dir = flash.dir, side = new Vec3(-dir.z, 0, dir.x), up = new Vec3(0, 1, 0);
        Vec3 mid = at.add(0, target.getBbHeight() * flash.height, 0).add(side.scale(((flash.seed % 100) / 100.0 - 0.5) * half * 0.9));
        VertexConsumer light = buffers.getBuffer(Chakra.GLOW), seen = buffers.getBuffer(Chakra.SEEN_GLOW);
        // in: a soft bloom on the chest
        float in = Mth.clamp(1f - t / 4f, 0f, 1f);
        if (in > 0f) {
            Vec3 a = mid.subtract(dir.scale(half + 0.06));
            VfxWorld.billboard(light, pose, camera, (float) a.x, (float) a.y, (float) a.z, big * (0.55f + 0.7f * power) * (0.6f + 0.4f * t / 4f), row, Chakra.HALO, 0, in, 1);
            disc(light, pose, a, side, up, big * (0.12f + (0.22f + 0.3f * power) * t / 4f), row, Chakra.RING, 0.3f, in * 0.9f, flash.seed);
        }
        // through: seen inside the body as it crosses
        float cross = t / 3f;
        if (cross < 1.3f) {
            Vec3 a = mid.add(dir.scale(Mth.lerp(Math.min(1f, cross), -half, half)));
            VfxWorld.billboard(seen, pose, camera, (float) a.x, (float) a.y, (float) a.z, big * (0.3f + 0.4f * power), row, Chakra.HALO, 0, 0.8f * (1.3f - cross), 2);
        }
        // out of the back: threads of chakra knocked loose, fanning, and a ring
        float out = (t - 1.5f) / (life - 1.5f);
        if (out > 0f) {
            float ease = 1 - (1 - out) * (1 - out) * (1 - out), alpha = (1 - out) * (1 - out);
            Vec3 b = mid.add(dir.scale(half));
            disc(light, pose, b.add(dir.scale(0.15 + 0.5 * power * ease)), side, up, big * (0.15f + (0.3f + 0.75f * power) * ease), row, Chakra.RING, 0.22f, alpha, flash.seed + 5);
            RandomSource random = RandomSource.create(flash.seed);
            int threads = 5 + Math.round(11 * power);
            float reach = big * (0.55f + 1.7f * power);
            for (int i = 0; i < threads; i++) {
                float a = random.nextFloat() * Mth.TWO_PI, spread = (0.12f + 0.5f * random.nextFloat()) * (0.7f + 0.5f * power), long_ = reach * (0.5f + 0.7f * random.nextFloat());
                Vec3 fan = side.scale(Mth.cos(a) * spread).add(up.scale(Mth.sin(a) * spread + 0.08));
                float head = ease * long_, tail = Math.max(0f, out * 1.25f - 0.15f) * long_;
                Vec3 p0 = b.add(dir.scale(tail)).add(fan.scale(tail)), p1 = b.add(dir.scale(head)).add(fan.scale(head * (1 + 0.4 * head)));
                float w = big * (0.022f + 0.03f * power) * (0.6f + 0.8f * random.nextFloat());
                Chakra.ribbon(light, pose, (float) p0.x, (float) p0.y, (float) p0.z, (float) p1.x, (float) p1.y, (float) p1.z, w, w, 0, 1, row, Chakra.STROKE, 0.35f, alpha, alpha, 0);
            }
            VfxWorld.billboard(light, pose, camera, (float) b.x, (float) b.y, (float) b.z, big * (0.5f + 1.2f * power), row, Chakra.HALO, 0, alpha * 0.8f, 4);
        }
    }

    // ---------------------------------------------------------------- the Sun's Eye

    private static final Tones SUN = new Tones(0xFFFFF4, 0xFFD97A, 0xC46A1C);

    private static void sun(MultiBufferSource buffers, Matrix4f pose, Camera camera, Entity entity, Vec3 at, Shown shown, float partial, boolean me) {
        VertexConsumer light = buffers.getBuffer(Chakra.GLOW);
        int row = Chakra.row(SUN);
        float age = shown.age(), fade = shown.fade();
        Vec3 head = at.add(0, entity.getEyeHeight(), 0);
        float burst = Mth.clamp(age / 26f, 0f, 1f), ease = 1 - (1 - burst) * (1 - burst) * (1 - burst);
        if (burst < 1f) { // it breaks open: a ring over the ground and spokes of light
            VfxWorld.ring(light, pose, (float) at.x, (float) at.y + 0.08f, (float) at.z, Math.max(0.3f, shown.size * ease), row, 1f - burst, 0.16f, entity.getId());
            VfxWorld.ring(light, pose, (float) at.x, (float) at.y + 0.1f, (float) at.z, Math.max(0.2f, shown.size * ease * 0.7f), row, 0.6f * (1f - burst), 0.3f, entity.getId() + 1);
            RandomSource random = RandomSource.create(entity.getId() * 31L + shown.since);
            for (int i = 0; i < 26; i++) {
                Vec3 d = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.7 + 0.25, random.nextGaussian()).normalize();
                float reach = shown.size * (0.45f + 0.6f * random.nextFloat());
                Vec3 a = head.add(d.scale(0.4 + reach * ease * 0.55)), b = head.add(d.scale(0.5 + reach * ease));
                Chakra.ribbon(i % 2 == 0 ? light : buffers.getBuffer(Chakra.SHEET), pose, (float) a.x, (float) a.y, (float) a.z, (float) b.x, (float) b.y, (float) b.z, 0.06f, 0.06f, 0, 1, row, Chakra.STROKE, 0.5f, 1f - burst, 1f - burst, 0);
            }
        }
        if (me) {
            return;
        }
        // while it lasts: a sun stands behind the head
        float in = Mth.clamp(age / 10f, 0f, 1f) * fade * (shown.extra == 5 ? 1f : Mth.clamp((shown.until - time()) / 30f, 0f, 1f));
        if (in <= 0f) {
            return;
        }
        Vec3 away = head.normalize().scale(0.3);
        Vec3 c = head.add(away);
        Vector3f l = camera.getLeftVector(), u = camera.getUpVector();
        Vec3 side = new Vec3(l.x(), l.y(), l.z()), up = new Vec3(u.x(), u.y(), u.z());
        float r = shown.extra == 5 ? 0.62f : 0.48f;
        VertexConsumer over = buffers.getBuffer(Chakra.SHEET); // gold under the light, or a bright sky washes it white
        disc(over, pose, c, side, up, r * 2.4f, row, Chakra.HALO, 0, in * 0.8f, 7);
        disc(over, pose, c, side, up, r * 1.02f, row, Chakra.RING, 0.2f, in * 0.9f, 9);
        disc(light, pose, c, side, up, r * 2.6f, row, Chakra.HALO, 0, in * 0.35f, 7);
        disc(light, pose, c, side, up, r, row, Chakra.RING, 0.14f, in, 9);
        int rays = shown.extra == 5 ? 16 : 12;
        for (int i = 0; i < rays; i++) {
            float a = Mth.TWO_PI * i / rays + time() * 0.012f, long_ = r * (i % 2 == 0 ? 0.75f : 0.4f) * (0.9f + 0.1f * Mth.sin(time() * 0.2f + i));
            Vec3 d = side.scale(Mth.cos(a)).add(up.scale(Mth.sin(a)));
            Vec3 p0 = c.add(d.scale(r * 1.06)), p1 = c.add(d.scale(r * 1.06 + long_));
            Chakra.ribbon(over, pose, (float) p0.x, (float) p0.y, (float) p0.z, (float) p1.x, (float) p1.y, (float) p1.z, 0.05f, 0.012f, 0.35f, 1, row, Chakra.STROKE, 0.3f, in, in, 0);
        }
    }
}
