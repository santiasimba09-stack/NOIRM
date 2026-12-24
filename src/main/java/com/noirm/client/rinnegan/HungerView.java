package com.noirm.client.rinnegan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.vfx.Chakra;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.rinnegan.RinneHunger;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.vfx.fx.Tones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The path of the Hungry as it is seen: the mouth between two palms, what it eats coming apart into threads that wind into it, and
 * the wave that gives it all back in the colours it came in. The rings round the arms ride the body: {@link HoardLayer}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class HungerView {
    /** What is wound round somebody. */
    static final class Shown {
        RinnePackets.Hoard hoard;
        int[] rings = {};
        long told, bite = -100;
        float full, fullBefore, mouth, mouthBefore;

        float full(float partial) {
            return Mth.lerp(partial, fullBefore, full);
        }

        /** Ticks until it breaks, 0 when it holds. */
        float breaks(float partial) {
            return hoard.breaks() <= 0 ? 0f : Math.max(0.01f, hoard.breaks() - (time() - told) - partial);
        }
    }

    /** One thread on its way into the mouth. */
    private record Thread(int eater, Vec3 from, float born, float life, float wind, float wide, float turn, int row, int seed) {}

    /** A wave going out. */
    private record Out(RinnePackets.Given given, long born, int seed) {}

    private static final Map<Integer, Shown> SHOWN = new HashMap<>();
    private static final List<Thread> THREADS = new ArrayList<>();
    private static final List<Out> OUT = new ArrayList<>();
    private static final Chakra.Strip STRIP = new Chakra.Strip();
    private static final RandomSource RANDOM = RandomSource.create();

    private HungerView() {}

    /** How far past the brim somebody has eaten, 0-1. */
    public static float over(int body) {
        Shown shown = SHOWN.get(body);
        return shown == null ? 0f : shown.full(Minecraft.getInstance().getFrameTime());
    }

    /** How far their hair stands up for it, 0-1 (it goes with the light under the skin). */
    public static float rise(LivingEntity body) {
        return SHOWN.isEmpty() || PaleBody.drawing() && !lighting ? 0f : Mth.clamp(over(body.getId()) * 2.2f, 0f, 1f);
    }

    /** Is only the light being drawn now? */
    private static boolean lighting;

    /** The colour of the light in them: what they ate last. */
    static int glow(Shown shown) {
        int color = 0;
        for (int ring : shown.rings) {
            color = ring != 0 ? ring : color;
        }
        return Chakra.lerp(color == 0 ? RinnePath.PRETA.color() : color, 0xFFFFFF, 0.05f);
    }

    /** How bright it runs: it beats faster, and flickers, when it is about to be gone. */
    static float lines(Shown shown, float partial) {
        float full = Mth.clamp(shown.full(partial) * 1.8f + 0.25f, 0f, 1f) * Mth.clamp(shown.full(partial) * 12f, 0f, 1f), breaks = shown.breaks(partial);
        return breaks <= 0 ? full : full * (0.55f + 0.45f * Mth.sin((time() + partial) * 1.7f));
    }

    /** Too much chakra under a skin: it shines through in lines that run up the body, over whatever they wear. */
    @SubscribeEvent
    public static void linesOfLight(net.minecraftforge.client.event.RenderLivingEvent.Post<LivingEntity, ?> event) {
        if (SHOWN.isEmpty() || PaleBody.drawing()) {
            return;
        }
        LivingEntity body = event.getEntity();
        float partial = event.getPartialTick();
        MultiBufferSource lit = body.isInvisible() ? null : lit(event.getMultiBufferSource(), body, partial);
        if (lit == null) {
            return;
        }
        @SuppressWarnings("unchecked")
        net.minecraft.client.renderer.entity.LivingEntityRenderer<LivingEntity, ?> renderer = (net.minecraft.client.renderer.entity.LivingEntityRenderer<LivingEntity, ?>) event.getRenderer();
        lighting = true;
        try {
            PaleBody.drawing(() -> renderer.render(body, Mth.rotLerp(partial, body.yRotO, body.getYRot()), partial, event.getPoseStack(), lit, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT));
        } finally {
            lighting = false;
        }
    }

    /** Buffers that draw only that light on {@code body}, or null: there is none. */
    public static MultiBufferSource lit(MultiBufferSource buffers, LivingEntity body, float partial) {
        Shown shown = SHOWN.get(body.getId());
        float strong = shown == null ? 0f : lines(shown, partial);
        return strong < 0.02f ? null : com.noirm.client.mind.MindFigures.lines(buffers, glow(shown), strong);
    }

    private static long time() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    static Shown shown(int body) {
        return SHOWN.get(body);
    }

    static boolean isOpen(int body) {
        Shown shown = SHOWN.get(body);
        return shown != null && shown.hoard.open();
    }

    private static Tones tones(int color) {
        return new Tones(Chakra.lerp(color, 0xFFFFFF, 0.72f), color, Chakra.lerp(color, 0x000000, 0.45f));
    }

    // ---------------------------------------------------------------- told

    public static void hoard(RinnePackets.Hoard hoard) {
        Shown shown = SHOWN.computeIfAbsent(hoard.eater(), id -> new Shown());
        if (hoard.full() > 0f) { // given away, the rings go in the colours they had
            shown.rings = hoard.rings();
        }
        shown.hoard = hoard;
        shown.told = time();
    }

    public static void swallow(RinnePackets.Swallow swallow) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || THREADS.size() > 900) {
            return;
        }
        Shown shown = SHOWN.get(swallow.eater());
        if (shown != null && time() - shown.bite > 5) { // the jaws clap shut on it
            shown.bite = time();
        }
        int n = 7 + Math.round(30 * swallow.much()), row = Chakra.row(tones(swallow.color()));
        float loose = 0.18f + 0.75f * swallow.much();
        for (int i = 0; i < n; i++) {
            Vec3 off = new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian()).scale(loose * 0.55);
            THREADS.add(new Thread(swallow.eater(), swallow.at().add(off), time() + RANDOM.nextFloat() * 4f, 8f + RANDOM.nextFloat() * 7f, (RANDOM.nextFloat() - 0.5f) * 2.4f,
                    0.018f + 0.03f * RANDOM.nextFloat() + 0.02f * swallow.much(), RANDOM.nextFloat() * Mth.TWO_PI, row, RANDOM.nextInt(0xFFFF)));
        }
    }

    public static void given(RinnePackets.Given given) {
        OUT.add(new Out(given, time(), RANDOM.nextInt(9999)));
    }

    @SubscribeEvent
    public static void hungerTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        if (mc.level == null) {
            SHOWN.clear();
            THREADS.clear();
            OUT.clear();
            return;
        }
        HumanoidAnimator.turnToGestures(mc.level);
        for (Iterator<Map.Entry<Integer, Shown>> it = SHOWN.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Shown> one = it.next();
            Shown shown = one.getValue();
            shown.fullBefore = shown.full;
            shown.full += Mth.clamp(shown.hoard.full() - shown.full, -0.12f, 0.06f);
            shown.mouthBefore = shown.mouth;
            shown.mouth += Mth.clamp((shown.hoard.open() ? 1f : 0f) - shown.mouth, -0.25f, 0.2f);
            if (mc.level.getEntity(one.getKey()) == null || shown.full <= 0f && shown.fullBefore <= 0f && shown.mouth <= 0f && shown.mouthBefore <= 0f && shown.hoard.full() <= 0f && !shown.hoard.open()) {
                it.remove();
            }
        }
    }

    /** Whoever sees with these eyes can't eat ({@link RinneHunger#ash}): the hand doesn't even start. */
    @SubscribeEvent
    public static void noFood(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() == Minecraft.getInstance().player && event.getItem().isEdible() && ClientRinne.open() && ClientRinne.path() == RinnePath.PRETA) {
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------- drawn

    @SubscribeEvent
    public static void hungerInWorld(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || mc.level == null || SHOWN.isEmpty() && THREADS.isEmpty() && OUT.isEmpty()) {
            return;
        }
        PoseStack view = RenderSystem.getModelViewStack(); // as in HyugaView: the points carry the camera's turn themselves
        view.pushPose();
        view.setIdentity();
        RenderSystem.applyModelViewMatrix();
        float partial = event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        PoseStack stack = event.getPoseStack();
        Matrix4f pose = stack.last().pose();
        VertexConsumer over = Chakra.WORLD.getBuffer(Chakra.SHEET), light = Chakra.WORLD.getBuffer(Chakra.GLOW);
        float now = time() + partial;
        for (Iterator<Thread> it = THREADS.iterator(); it.hasNext(); ) {
            Thread thread = it.next();
            Entity body = mc.level.getEntity(thread.eater);
            float t = (now - thread.born) / thread.life;
            if (t > 1.45f || !(body instanceof LivingEntity eater)) {
                it.remove();
            } else if (t > 0f) {
                thread(over, light, pose, thread, mouth(event, eater, partial), eye, t);
            }
        }
        for (Iterator<Out> it = OUT.iterator(); it.hasNext(); ) {
            Out out = it.next();
            float t = (now - out.born) / out.given.ticks();
            if (t >= 1f) {
                it.remove();
            } else {
                wave(over, light, pose, out, eye, Math.max(0f, t));
            }
        }
        for (Map.Entry<Integer, Shown> one : SHOWN.entrySet()) {
            Shown shown = one.getValue();
            float open = Mth.lerp(partial, shown.mouthBefore, shown.mouth);
            if (open > 0.01f && mc.level.getEntity(one.getKey()) instanceof LivingEntity eater && eater.isAlive()) {
                field(over, light, stack, event, shown, eater, eye, open, now, partial);
            }
        }
        Chakra.WORLD.endBatch(Chakra.SHEET);
        Chakra.WORLD.endBatch(Chakra.GLOW);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Map.Entry<Integer, Shown> one : SHOWN.entrySet()) {
            Shown shown = one.getValue();
            float open = Mth.lerp(partial, shown.mouthBefore, shown.mouth);
            if (open > 0.01f && mc.level.getEntity(one.getKey()) instanceof LivingEntity eater && eater.isAlive()) {
                boolean own = own(event, eater);
                Vec3 at = mouth(event, eater, partial).subtract(eye);
                stack.pushPose();
                stack.translate(at.x, at.y, at.z);
                mouth(stack, buffers, at.scale(-1), (own ? 0.13f : 0.21f) * open * (2 - open), now, open);
                stack.popPose();
            }
        }
        buffers.endBatch();
        view.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.depthMask(Minecraft.useShaderTransparency());
    }

    /** Everything the open mouth reaches: threads running into it from all sides, and the jaws round it. */
    private static void field(VertexConsumer over, VertexConsumer light, PoseStack stack, RenderLevelStageEvent event, Shown shown, LivingEntity eater, Vec3 eye, float open, float now, float partial) {
        boolean own = own(event, eater);
        float reach = Math.max(2f, shown.hoard.reach());
        int color = RinnePath.PRETA.color(), row = Chakra.row(tones(color));
        Vec3 mouth = mouth(event, eater, partial), heart = eater.getPosition(partial).add(0, eater.getBbHeight() * 0.62, 0);
        RandomSource random = RandomSource.create(eater.getId() * 31L);
        int threads = own ? 26 : 44;
        for (int i = 0; i < threads; i++) {
            float speed = 0.028f + 0.03f * random.nextFloat(), start = random.nextFloat(), wide = 0.012f + 0.022f * random.nextFloat(), wind = (random.nextFloat() - 0.5f) * 3.2f;
            float at = now * speed + start, t = Mth.frac(at) * 1.4f;
            RandomSource turn = RandomSource.create(i * 7919L + (long) at * 104729L);
            Vec3 way = new Vec3(turn.nextGaussian(), turn.nextGaussian() * 0.7 + 0.1, turn.nextGaussian()).normalize();
            if (t > 0.01f) {
                thread(over, light, stack.last().pose(), new Thread(eater.getId(), heart.add(way.scale(reach)), 0, 1, wind, wide * open, turn.nextFloat() * Mth.TWO_PI, row, i * 37), mouth, eye, t);
            }
        }
        float yaw = own ? eater.getViewYRot(partial) : Mth.rotLerp(partial, eater.yBodyRotO, eater.yBodyRot), pitch = own ? eater.getViewXRot(partial) : eater.getViewXRot(partial) * 0.5f;
        Vec3 at = (own ? eater.getEyePosition(partial) : heart).subtract(eye);
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(Axis.YP.rotationDegrees(-yaw));
        stack.mulPose(Axis.XP.rotationDegrees(pitch));
        Jaws.draw(over, stack, reach * (own ? 0.8f : 0.92f), Jaws.gape(now - shown.bite), open * (2 - open), color, now, own ? 0.5f : 0.62f);
        stack.popPose();
    }

    private static boolean own(RenderLevelStageEvent event, Entity body) {
        return body == event.getCamera().getEntity() && !event.getCamera().isDetached();
    }

    /** Between the palms (as you see it yourself: a little below the middle of your sight). */
    private static Vec3 mouth(RenderLevelStageEvent event, LivingEntity eater, float partial) {
        if (own(event, eater)) {
            return eater.getEyePosition(partial).add(eater.getViewVector(partial).scale(1.05)).add(eater.getUpVector(partial).scale(-0.34));
        }
        float yaw = Mth.rotLerp(partial, eater.yBodyRotO, eater.yBodyRot) * Mth.DEG_TO_RAD, tall = eater.getBbHeight() / 1.8f;
        return eater.getPosition(partial).add(-Mth.sin(yaw) * 0.86 * tall, 1.2 * tall, Mth.cos(yaw) * 0.86 * tall);
    }

    /** From where it was torn off, round the line to the mouth in ever tighter turns. */
    private static void thread(VertexConsumer over, VertexConsumer light, Matrix4f pose, Thread thread, Vec3 mouth, Vec3 eye, float t) {
        Vec3 way = mouth.subtract(thread.from);
        double far = way.length();
        if (far < 0.05) {
            return;
        }
        Vec3 along = way.scale(1 / far), side = (Math.abs(along.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).cross(along).normalize(), up = along.cross(side);
        float head = Math.min(1f, t * t * (0.6f + 0.4f * t)), tail = Mth.clamp((float) Math.pow(Math.max(0f, t - 0.42f), 1.5) * 1.05f, 0f, 1f);
        if (head - tail < 0.004f) {
            return;
        }
        float spread = (float) Math.min(1.5, 0.22 + far * 0.13) * thread.wind;
        STRIP.clear();
        for (int i = 0; i <= 14; i++) {
            float u = Mth.lerp(i / 14f, tail, head), r = spread * Mth.sin(u * Mth.PI) * (1.2f - u), a = thread.turn + u * u * 9f;
            Vec3 p = thread.from.add(way.scale(u)).add(side.scale(Mth.cos(a) * r)).add(up.scale(Mth.sin(a) * r)).subtract(eye);
            STRIP.add((float) p.x, (float) p.y, (float) p.z);
        }
        float alpha = Mth.clamp(t * 7f, 0f, 1f);
        STRIP.draw(over, pose, thread.wide, thread.row, Chakra.STROKE, 0.35f, alpha, thread.seed);
        STRIP.draw(light, pose, thread.wide * 2.4f, thread.row, Chakra.STROKE, 0.8f, alpha * 0.32f, thread.seed);
    }

    /** A hole with rings that fall into it. */
    private static void mouth(PoseStack stack, MultiBufferSource buffers, Vec3 eye, float size, float time, float open) {
        LittleMoonRenderer.hole(buffers, stack.last().pose(), size * 0.8f);
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        int color = RinnePath.PRETA.color(), pale = Chakra.lerp(color, 0xFFFFFF, 0.6f);
        stack.pushPose();
        stack.mulPose(LittleMoonRenderer.entityFacing(eye));
        Matrix4f flat = stack.last().pose();
        LittleMoonRenderer.ring(glow, flat, size * 0.8f, size * 0.93f, pale, 0.95f, color, 0.6f);
        LittleMoonRenderer.ring(glow, flat, size * 0.93f, size * 1.9f, color, 0.35f, color, 0f);
        for (int k = 0; k < 5; k++) {
            float t = Mth.frac(time * 0.045f + k / 5f), r = size * (0.85f + 2.6f * (1 - t) * (1 - t));
            LittleMoonRenderer.ring(glow, flat, r, r + size * (0.03f + 0.05f * t), pale, 0.7f * open * Mth.sin(t * Mth.PI), color, 0.25f * open * Mth.sin(t * Mth.PI));
        }
        stack.popPose();
        for (int k = 0; k < 2; k++) {
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(time * (5.1f + k * 2.3f) + k * 90));
            stack.mulPose(Axis.XP.rotationDegrees(64 + 30 * k));
            LittleMoonRenderer.ring(glow, stack.last().pose(), size * (1.25f + 0.3f * k), size * (1.31f + 0.3f * k), 0xFFFFFF, 0.75f, color, 0.35f);
            stack.popPose();
        }
    }

    /** Bands of strokes that run out one behind the other, each in one of the colours that were eaten. */
    private static void wave(VertexConsumer over, VertexConsumer light, Matrix4f pose, Out out, Vec3 eye, float t) {
        RinnePackets.Given given = out.given;
        int[] colors = given.colors();
        RandomSource random = RandomSource.create(out.seed);
        float front = given.reach() * (1 - (float) Math.pow(1 - t, 1.5)), much = given.much();
        int strokes = 40 + Math.round(70 * much);
        for (int i = 0; i < strokes; i++) {
            int band = i % Math.max(1, colors.length);
            float behind = (band + random.nextFloat()) * (0.5f + 0.9f * much), r = front - behind, a = random.nextFloat() * Mth.TWO_PI, wide = 0.25f + random.nextFloat() * 0.6f;
            float high = (random.nextFloat() - 0.35f) * (0.6f + 2.4f * much) * (0.4f + 0.6f * t), spin = (random.nextFloat() - 0.2f) * 1.2f * t, thick = (0.04f + 0.09f * random.nextFloat()) * (0.7f + much);
            int seed = random.nextInt(0xFFFF);
            if (r < 0.3f || colors.length == 0) {
                continue;
            }
            STRIP.clear();
            for (int k = 0; k <= 12; k++) {
                float b = a + spin + (k / 12f - 0.5f) * wide, lean = r + 0.35f * Mth.sin(k / 12f * Mth.PI);
                STRIP.add((float) (given.at().x + Mth.cos(b) * lean - eye.x), (float) (given.at().y + high - eye.y), (float) (given.at().z + Mth.sin(b) * lean - eye.z));
            }
            int row = Chakra.row(tones(colors[band]));
            float alpha = Mth.clamp((1 - t) * 2.2f, 0f, 1f);
            STRIP.draw(over, pose, thick, row, Chakra.STROKE, 0.4f, alpha, seed);
            STRIP.draw(light, pose, thick * 2.2f, row, Chakra.STROKE, 0.9f, alpha * 0.26f * Mth.clamp(r / 5f, 0.25f, 1f), seed); // little, or the colours drown in white
        }
    }
}
