package com.noirm.client.speed;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.DefaultedVertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Somebody further away doesn't have to be worked out for every frame: once drawn, their corners are kept, and for a few hundredths of a second
 * they are moved along as they are, as one piece. They go where they go and turn with the camera in every frame; only arms and legs take
 * their next step a little less often, the less the further away, and never under ten times a second. Near by nothing changes.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class Mould {
    /** From here on, in blocks, and how long a mould lasts there, in milliseconds. */
    private static final double[] FROM = {14, 30, 60};
    private static final int[] LASTS = {24, 45, 90};

    private static final Int2ObjectOpenHashMap<Mould> MOULDS = new Int2ObjectOpenHashMap<>();
    private static final ArrayDeque<Take> SPARE = new ArrayDeque<>();
    /** Off = everybody whole, to compare. */
    private static boolean on = true;
    private static boolean world;
    private static Mould making;
    private static int cast, castBefore;

    /** What they are made of, in the order it was drawn. */
    private final List<Take> takes = new ArrayList<>();
    private final Matrix4f back = new Matrix4f();
    private long made;
    private int overlay;
    private boolean pouring, good;

    private Mould() {}

    /** How many were drawn from a mould in the last frame. */
    public static int count() {
        return castBefore;
    }

    /** Draws {@code who} from a mould if there is a good one, or else whole, by {@code draw}, and keeps it if that is allowed. */
    public static void render(LivingEntityRenderer<?, ?> renderer, LivingEntity who, float partial, PoseStack pose, MultiBufferSource buffers, int light,
                              Consumer<MultiBufferSource> draw) {
        if (!Tailor.ready(who)) {
            return; // still being dressed
        }
        int lasts = making != null || !(buffers instanceof MultiBufferSource.BufferSource) ? 0 : lasts(who);
        if (lasts == 0) {
            draw.accept(buffers);
            return;
        }
        long now = System.nanoTime();
        int over = LivingEntityRenderer.getOverlayCoords(who, 0f);
        Mould mould = MOULDS.get(who.getId());
        if (mould != null && mould.good && now - mould.made < lasts * 1_000_000L && mould.overlay == over) {
            if (!MinecraftForge.EVENT_BUS.post(event(new RenderLivingEvent.Pre<>(who, cast(renderer), partial, pose, buffers, light)))) {
                mould.pour(pose, buffers);
                cast++;
                MinecraftForge.EVENT_BUS.post(event(new RenderLivingEvent.Post<>(who, cast(renderer), partial, pose, buffers, light)));
            }
            return;
        }
        if (mould == null) {
            MOULDS.put(who.getId(), mould = new Mould());
        }
        mould.empty();
        mould.made = now;
        mould.overlay = over;
        Mould m = making = mould;
        try {
            draw.accept(type -> m.pouring ? m.take(type) : buffers.getBuffer(type));
        } finally {
            making = null;
            mould.pouring = false;
        }
        if (mould.good) {
            mould.pour(pose, buffers);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static LivingEntityRenderer cast(LivingEntityRenderer<?, ?> renderer) {
        return renderer;
    }

    private static RenderLivingEvent<?, ?> event(RenderLivingEvent<?, ?> event) {
        return event;
    }

    private static int lasts(LivingEntity who) {
        Minecraft mc = Minecraft.getInstance();
        if (!world || !on || Speed.inShadowPass() || who == mc.player || who == mc.crosshairPickEntity || who.isCustomNameVisible() || who.deathTime > 0 || mc.shouldEntityAppearGlowing(who)) {
            return 0;
        }
        double d = mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(who.getX(), who.getEyeY(), who.getZ());
        for (int i = FROM.length - 1; i >= 0; i--) {
            if (d > FROM[i] * FROM[i]) {
                return LASTS[i];
            }
        }
        return 0;
    }

    // what others draw round a body (before and after it) is drawn as ever: only the body goes into the mould

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mouldOpens(RenderLivingEvent.Pre<?, ?> event) {
        if (making != null && !making.pouring && !making.good) {
            making.back.set(event.getPoseStack().last().pose()).invertAffine();
            making.pouring = making.good = true;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void mouldCloses(RenderLivingEvent.Post<?, ?> event) {
        if (making != null) {
            making.pouring = false;
        }
    }

    @SubscribeEvent
    public static void mouldWindow(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            world = true;
            castBefore = cast;
            cast = 0;
            long now = System.nanoTime();
            if (MOULDS.size() > 0 && (now >> 20 & 63) == 0) { // somebody gone for a second is forgotten
                MOULDS.values().removeIf(m -> {
                    if (now - m.made > 1_000_000_000L) {
                        m.empty();
                        return true;
                    }
                    return false;
                });
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            world = false;
        }
    }

    private void empty() {
        good = false;
        for (Take take : takes) {
            if (SPARE.size() < 64) {
                take.reset();
                SPARE.add(take);
            } else {
                take.free();
            }
        }
        takes.clear();
    }

    private Take take(RenderType type) {
        for (Take take : takes) {
            if (take.type == type) {
                return take;
            }
        }
        Take take = SPARE.isEmpty() ? new Take() : SPARE.pop();
        take.type = type;
        takes.add(take);
        return take;
    }

    private void pour(PoseStack pose, MultiBufferSource buffers) {
        Matrix4f move = new Matrix4f(pose.last().pose()).mul(back);
        for (Take take : takes) {
            if (take.n > 0) {
                Corners.move(buffers.getBuffer(take.type), take.at, take.n, move, take.type.format() == DefaultVertexFormat.NEW_ENTITY);
            }
        }
    }

    /** One picture's corners, as {@link Corners} lays them. */
    static final class Take extends DefaultedVertexConsumer {
        RenderType type;
        private long at = MemoryUtil.nmemAllocChecked(256L * Corners.SIZE);
        private int room = 256, n;
        private float x, y, z, u, v;
        private int colour = -1, over, glow, way;

        void add(long from, int count) {
            if (n + count > room) {
                room = Math.max(room * 2, n + count);
                at = MemoryUtil.nmemReallocChecked(at, (long) room * Corners.SIZE);
            }
            MemoryUtil.memCopy(from, at + (long) n * Corners.SIZE, (long) count * Corners.SIZE);
            n += count;
        }

        void reset() {
            n = 0;
            type = null;
            defaultColorSet = false;
        }

        void free() {
            MemoryUtil.nmemFree(at);
            at = 0;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            this.x = (float) x;
            this.y = (float) y;
            this.z = (float) z;
            colour = -1;
            u = v = 0f;
            over = glow = way = 0;
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            colour = (a & 255) << 24 | (b & 255) << 16 | (g & 255) << 8 | r & 255;
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            this.u = u;
            this.v = v;
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            over = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            glow = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            way = Corners.way(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            if (defaultColorSet) {
                color(defaultR, defaultG, defaultB, defaultA);
            }
            if (n == room) {
                room *= 2;
                at = MemoryUtil.nmemReallocChecked(at, (long) room * Corners.SIZE);
            }
            Corners.lay(at + (long) n++ * Corners.SIZE, x, y, z, colour, u, v, over, glow, way);
        }
    }
}
