package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.eyes.EyeVolume;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Once, on one of the days between the dreams, a whole lake is an eye ({@code rinnegan/RinneSigns}): a drop falls in the middle of it, six rings go out and
 * stay where they are, the water between them turns the colour of the eye, and for ten seconds it looks straight up. It ends where the shore begins.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class LakeSign {
    private static final int RINGS = 6, PARTS = 120, CELL = 2;
    /** One ring after the other opens (ticks), and how long all of it takes to go home. */
    private static final int AFTER = 11, OPENS = 26, SHUTS = 34;

    private static Vec3 middle;
    private static float wide;
    private static int age, whole;
    /** Where round the middle there is water, by ring and by part; and the squares of the lake that are coloured, x and z after one another. */
    private static boolean[][] wet;
    private static int[] squares = new int[0];

    private LakeSign() {}

    static void accept(int ticks, String where) {
        ClientLevel level = Minecraft.getInstance().level;
        String[] at = where.split(" ");
        if (level == null || at.length < 4) {
            return;
        }
        BlockPos pos = new BlockPos(Integer.parseInt(at[0]), Integer.parseInt(at[1]), Integer.parseInt(at[2]));
        middle = new Vec3(pos.getX() + 0.5, pos.getY() + 0.905, pos.getZ() + 0.5);
        wide = Integer.parseInt(at[3]);
        age = 0;
        whole = ticks;
        wet = new boolean[RINGS][PARTS];
        for (int k = 0; k < RINGS; k++) {
            for (int i = 0; i < PARTS; i++) {
                float a = Mth.TWO_PI * (i + 0.5f) / PARTS;
                wet[k][i] = water(level, pos.offset(Math.round(Mth.cos(a) * radius(k)), 0, Math.round(Mth.sin(a) * radius(k))));
            }
        }
        it.unimi.dsi.fastutil.ints.IntArrayList in = new it.unimi.dsi.fastutil.ints.IntArrayList();
        int far = Mth.ceil(wide);
        for (int x = -far; x < far; x += CELL) {
            for (int z = -far; z < far; z += CELL) {
                if (Mth.length(x + 1f, z + 1f) < wide && water(level, pos.offset(x, 0, z)) && water(level, pos.offset(x + 1, 0, z + 1)) && water(level, pos.offset(x + 1, 0, z)) && water(level, pos.offset(x, 0, z + 1))) {
                    in.add(x);
                    in.add(z);
                }
            }
        }
        squares = in.toIntArray();
        sound(level, NoirmSounds.RINNE_DROP.get(), 3f, 0.6f);
    }

    private static float radius(int ring) {
        return wide * (0.13f + 0.87f * (ring + 0.6f) / RINGS);
    }

    private static boolean water(ClientLevel level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER) && level.getBlockState(pos.above()).isAir();
    }

    private static void sound(ClientLevel level, net.minecraft.sounds.SoundEvent what, float loud, float pitch) {
        level.playLocalSound(middle.x, middle.y, middle.z, what, SoundSource.PLAYERS, loud * EyeVolume.scale(), pitch, false);
    }

    @SubscribeEvent
    public static void lakeTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || middle == null || mc.isPaused()) {
            return;
        }
        if (mc.level == null || ++age > whole) {
            middle = null;
            return;
        }
        for (int k = 0; k < RINGS; k++) {
            if (age == 14 + k * AFTER) {
                sound(mc.level, NoirmSounds.RINNE_BOWL.get(), 3.2f, 0.42f + 0.07f * k);
                RippleView.add(new RinnePackets.Ripple(middle, 0.4f, radius(k) * 1.1f, OPENS + 8, 0.9f, 0.7f, 0xB9A4FF, RinnePackets.Ripple.FLAT));
            }
        }
        if (age == whole - SHUTS) {
            RippleView.add(new RinnePackets.Ripple(middle, wide, 0.3f, SHUTS - 4, 0.9f, 0.9f, 0xB9A4FF, RinnePackets.Ripple.FLAT));
        }
        if (age == whole - 3) {
            sound(mc.level, NoirmSounds.RINNE_DROP.get(), 3f, 0.8f);
        }
    }

    @SubscribeEvent
    public static void lakeDraws(RenderLevelStageEvent event) {
        if (middle == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            return;
        }
        float t = age + event.getPartialTick(), home = Mth.clamp((whole - t) / SHUTS, 0, 1), goes = home * home * (3 - 2 * home);
        float colour = Mth.clamp((t - 30) / 50f, 0, 1) * goes;
        WorldDraw.draw(event, (stack, buffers) -> {
            stack.pushPose();
            stack.translate(middle.x, middle.y, middle.z);
            VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
            Matrix4f m = stack.last().pose();
            for (int i = 0; i < squares.length; i += 2) { // the colour of the eye, deeper towards the shore
                float x = squares[i] - 0.5f, z = squares[i + 1] - 0.5f, far = (float) Mth.length(x + 1, z + 1) / wide;
                float a = colour * (0.50f + 0.06f * Mth.sin(far * 21 - t * 0.09f)) * Mth.clamp((1.02f - far) * 7f, 0, 1) * Mth.clamp((goes * 1.1f - far) * 8 + 1, 0, 1);
                if (a > 0.01f) {
                    flat(out, m, x, z, x + CELL, z + CELL, 0f, mix(0xB3A4E6, 0x6A55AE, far), a);
                }
            }
            for (int k = 0; k < RINGS; k++) {
                float opens = Mth.clamp((t - 14 - k * AFTER) / OPENS, 0, 1), r = radius(k) * (1 - (1 - opens) * (1 - opens) * (1 - opens)) * goes;
                if (opens <= 0 || r < 0.1f) {
                    continue;
                }
                float thick = wide * 0.030f, lit = opens * Math.min(1f, goes * 3f);
                for (int i = 0; i < PARTS; i++) {
                    if (!wet[k][i]) {
                        continue;
                    }
                    float a = Mth.TWO_PI * i / PARTS, b = Mth.TWO_PI * (i + 1) / PARTS;
                    float wa = 0.05f * wide * 0.12f * Mth.sin(a * 7 + t * 0.07f + k), wb = 0.05f * wide * 0.12f * Mth.sin(b * 7 + t * 0.07f + k);
                    band(out, m, a, b, r + wa - thick / 2, r + wb - thick / 2, thick, 0.07f, 0x1B1038, 0.88f * lit);
                    band(out, m, a, b, r + wa + thick / 2, r + wb + thick / 2, thick * 0.22f, 0.10f, 0xE9DFFF, 0.75f * lit);
                }
            }
            float dot = wide * 0.075f * Mth.clamp((t - 6) / 10f, 0, 1) * Math.min(1f, goes * 2f);
            for (int i = 0; i < 40; i++) {
                band(out, m, Mth.TWO_PI * i / 40, Mth.TWO_PI * (i + 1) / 40, 0, 0, dot, 0.07f, 0x140B2A, 0.95f);
            }
            stack.popPose();
        });
    }

    private static int mix(int a, int b, float u) {
        return com.noirm.client.ui.Theme.mix(0xFF000000 | a, 0xFF000000 | b, Mth.clamp(u, 0, 1)) & 0xFFFFFF;
    }

    private static void flat(VertexConsumer out, Matrix4f m, float x, float z, float x2, float z2, float y, int color, float alpha) {
        point(out, m, x, y, z, color, alpha);
        point(out, m, x, y, z2, color, alpha);
        point(out, m, x2, y, z2, color, alpha);
        point(out, m, x2, y, z, color, alpha);
    }

    private static void band(VertexConsumer out, Matrix4f m, float a, float b, float ra, float rb, float thick, float y, int color, float alpha) {
        point(out, m, Mth.cos(a) * ra, y, Mth.sin(a) * ra, color, alpha);
        point(out, m, Mth.cos(b) * rb, y, Mth.sin(b) * rb, color, alpha);
        point(out, m, Mth.cos(b) * (rb + thick), y, Mth.sin(b) * (rb + thick), color, alpha);
        point(out, m, Mth.cos(a) * (ra + thick), y, Mth.sin(a) * (ra + thick), color, alpha);
    }

    private static void point(VertexConsumer out, Matrix4f m, float x, float y, float z, int color, float alpha) {
        out.vertex(m, x, y, z).color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (Mth.clamp(alpha, 0, 1) * 255)).endVertex();
    }
}
