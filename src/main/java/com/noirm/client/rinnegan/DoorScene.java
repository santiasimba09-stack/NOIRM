package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.rinnegan.DoorSight;
import com.noirm.rinnegan.RinnePackets;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;

import java.util.concurrent.CompletableFuture;

/**
 * The land behind a door, built again from what the server saw there ({@link DoorSight}): its blocks with their own light baked into
 * them, so that the lava glows and the night is dark whatever the hour is on this side. Two halves, one for each side of the door,
 * and in each what is solid and what can be seen through.
 */
final class DoorScene implements BlockAndTintGetter {
    final RinnePackets.DoorView view;
    final boolean nether, end;
    /** What the air there looks like: at the horizon and overhead (rgb 0-1). */
    final float[] fog, sky;
    /** The colour of the light that falls out of it. */
    final int glow;
    final Biome biome;
    private final Long2ObjectOpenHashMap<BlockState> states = new Long2ObjectOpenHashMap<>();
    private final Long2ByteOpenHashMap lights = new Long2ByteOpenHashMap();
    private final float day;
    private CompletableFuture<BufferBuilder.RenderedBuffer[]> work;
    /** Front solid, front clear, back solid, back clear. */
    private VertexBuffer[] meshes;
    private boolean closed;
    /** Ticks since its door was last seen, and whether its sounds have begun ({@link DoorRenderer}). */
    int age;
    boolean heard;
    /** Somebody is walking into it: it is kept whatever happens to its door. */
    boolean held;

    DoorScene(RinnePackets.DoorView view) {
        this.view = view;
        Minecraft mc = Minecraft.getInstance();
        nether = view.level().equals("minecraft:the_nether");
        end = view.level().equals("minecraft:the_end");
        ResourceLocation id = ResourceLocation.tryParse(view.biome());
        Biome found = mc.level == null || id == null ? null : mc.level.registryAccess().registryOrThrow(Registries.BIOME).get(id);
        biome = found != null ? found : mc.level.getBiome(BlockPos.ZERO).value();
        day = nether || end ? 0f : daylight(mc.level.getDayTime());
        if (end) {
            fog = new float[] {0.10f, 0.085f, 0.13f};
            sky = new float[] {0.045f, 0.035f, 0.065f};
        } else if (nether) {
            fog = rgb(biome.getFogColor(), 1f);
            sky = fog;
        } else {
            fog = rgb(biome.getFogColor(), 0.06f + 0.94f * day);
            sky = rgb(biome.getSkyColor(), 0.02f + 0.98f * day);
        }
        glow = nether ? 0xFF7A38 : end ? 0xC9A8FF : day > 0.4f ? 0xFFF3D0 : 0x6C82C8;
        for (int i = 0; i < view.where().length; i++) {
            BlockPos at = DoorSight.place(view.where()[i]).offset(view.middle());
            states.put(at.asLong(), view.states().get(view.what()[i]));
            lights.put(at.asLong(), view.light()[i]);
        }
        work = CompletableFuture.supplyAsync(this::build, Util.backgroundExecutor());
    }

    /** How much of the day there is in the sky at that hour, asked from a world that may have no hours of its own. */
    static float daylight(long time) {
        double part = Mth.frac(time / 24000.0 - 0.25), sun = (part * 2 + 0.5 - Math.cos(part * Math.PI) / 2) / 3;
        return Mth.clamp((float) Math.cos(sun * Math.PI * 2) * 2f + 0.5f, 0f, 1f);
    }

    private static float[] rgb(int color, float by) {
        return new float[] {(color >> 16 & 255) / 255f * by, (color >> 8 & 255) / 255f * by, (color & 255) / 255f * by};
    }

    // ---------------------------------------------------------------- built

    /** The two meshes of one half, or null while they are being built. */
    VertexBuffer[] half(boolean front) {
        if (meshes == null && work != null && work.isDone()) {
            BufferBuilder.RenderedBuffer[] made;
            try {
                made = work.join();
            } catch (RuntimeException broken) {
                com.noirm.Noirm.LOGGER.warn("The land behind a door can't be shown", broken);
                made = null;
            }
            work = null;
            if (made != null && !closed) {
                meshes = new VertexBuffer[4];
                for (int i = 0; i < 4; i++) {
                    if (made[i] != null) {
                        meshes[i] = new VertexBuffer(VertexBuffer.Usage.STATIC);
                        meshes[i].bind();
                        meshes[i].upload(made[i]);
                    }
                }
                VertexBuffer.unbind();
            }
        }
        return meshes == null ? null : front ? new VertexBuffer[] {meshes[0], meshes[1]} : new VertexBuffer[] {meshes[2], meshes[3]};
    }

    boolean ready() {
        return half(true) != null;
    }

    void close() {
        closed = true;
        if (meshes != null) {
            for (VertexBuffer mesh : meshes) {
                if (mesh != null) {
                    mesh.close();
                }
            }
            meshes = null;
        }
    }

    private BufferBuilder.RenderedBuffer[] build() {
        BufferBuilder[] out = new BufferBuilder[4];
        for (int i = 0; i < 4; i++) {
            out[i] = new BufferBuilder(i % 2 == 0 ? 1 << 20 : 1 << 16);
            out[i].begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        }
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        RandomSource random = RandomSource.create();
        PoseStack stack = new PoseStack();
        Vec3 at = view.at();
        float a = view.there() * Mth.DEG_TO_RAD, sin = Mth.sin(a), cos = Mth.cos(a);
        Lit lit = new Lit();
        for (var one : states.long2ObjectEntrySet()) {
            BlockPos pos = BlockPos.of(one.getLongKey());
            BlockState state = one.getValue();
            double before = -(pos.getX() + 0.5 - at.x) * sin + (pos.getZ() + 0.5 - at.z) * cos;
            for (int half = 0; half < 2; half++) {
                if (half == 0 ? before < -0.6 : before > 0.6) {
                    continue;
                }
                FluidState fluid = state.getFluidState();
                if (!fluid.isEmpty()) {
                    lit.to(out[half * 2 + (ItemBlockRenderTypes.getRenderLayer(fluid) == RenderType.translucent() ? 1 : 0)],
                            (pos.getX() & ~15) - at.x, (pos.getY() & ~15) - at.y, (pos.getZ() & ~15) - at.z);
                    blocks.renderLiquid(pos, this, lit, state, fluid);
                }
                if (state.getRenderShape() == RenderShape.MODEL) {
                    var model = blocks.getBlockModel(state);
                    long seed = state.getSeed(pos);
                    random.setSeed(seed);
                    for (RenderType type : model.getRenderTypes(state, random, ModelData.EMPTY)) {
                        lit.to(out[half * 2 + (type == RenderType.translucent() ? 1 : 0)], 0, 0, 0);
                        stack.pushPose();
                        stack.translate(pos.getX() - at.x, pos.getY() - at.y, pos.getZ() - at.z);
                        random.setSeed(seed);
                        blocks.renderBatched(state, pos, this, stack, lit, true, random, ModelData.EMPTY, type);
                        stack.popPose();
                    }
                }
            }
        }
        BufferBuilder.RenderedBuffer[] made = new BufferBuilder.RenderedBuffer[4];
        for (int i = 0; i < 4; i++) {
            made[i] = out[i].endOrDiscardIfEmpty();
        }
        return made;
    }

    /** Every corner with the light of that world in its colour, so that the light of this one can stay out of it. */
    private final class Lit implements VertexConsumer {
        private VertexConsumer out;
        private double ox, oy, oz, x, y, z;
        private int r, g, b, a, block, sky;
        private float u, v, nx, ny, nz;

        void to(VertexConsumer out, double ox, double oy, double oz) {
            this.out = out;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            this.x = x + ox;
            this.y = y + oy;
            this.z = z + oz;
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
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
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            block = u;
            sky = v;
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            nx = x;
            ny = y;
            nz = z;
            return this;
        }

        @Override
        public void endVertex() {
            float fire = curve(block / 240f), sun = curve(sky / 240f) * (0.12f + 0.88f * day), least = nether ? 0.40f : end ? 0.62f : 0.05f;
            float cold = nether || end ? 0f : 1f - day;
            out.vertex(x, y, z).color(tint(r, least + fire + sun * (1 - 0.45f * cold)), tint(g, least * (nether ? 0.86f : end ? 0.92f : 1f) + fire * 0.88f + sun * (1 - 0.3f * cold)),
                    tint(b, least * (nether ? 0.78f : end ? 1.1f : 1.1f) + fire * 0.70f + sun), a).uv(u, v).uv2(240, 240).normal(nx, ny, nz).endVertex();
        }

        private static float curve(float f) {
            f = Mth.clamp(f, 0f, 1f);
            return f / (4f - 3f * f);
        }

        private static int tint(int c, float by) {
            return Mth.clamp(Math.round(c * Math.min(1f, by)), 0, 255);
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {}

        @Override
        public void unsetDefaultColor() {}
    }

    // ---------------------------------------------------------------- the land, as the block models ask for it

    @Override
    public float getShade(Direction side, boolean shaded) {
        if (!shaded) {
            return nether ? 0.9f : 1f;
        }
        return switch (side) {
            case DOWN -> nether ? 0.9f : 0.5f;
            case UP -> nether ? 0.9f : 1f;
            case NORTH, SOUTH -> 0.8f;
            default -> 0.6f;
        };
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return Minecraft.getInstance().level.getLightEngine();
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        int shift = layer == LightLayer.SKY ? 4 : 0;
        long key = pos.asLong();
        if (lights.containsKey(key)) {
            return lights.get(key) >> shift & 15;
        }
        int most = 0; // air wasn't told: it is as bright as the brightest thing it touches
        for (Direction way : Direction.values()) {
            long next = BlockPos.offset(key, way);
            if (lights.containsKey(next)) {
                most = Math.max(most, lights.get(next) >> shift & 15);
            }
        }
        return most;
    }

    @Override
    public int getRawBrightness(BlockPos pos, int darker) {
        return Math.max(getBrightness(LightLayer.BLOCK, pos), getBrightness(LightLayer.SKY, pos) - darker);
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver colors) {
        return colors.getColor(biome, pos.getX(), pos.getZ());
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        BlockState state = states.get(pos.asLong());
        return state == null ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public int getHeight() {
        return 1024;
    }

    @Override
    public int getMinBuildHeight() {
        return -256;
    }
}
