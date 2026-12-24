package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.eyes.EyeVolume;
import com.noirm.sound.NoirmSounds;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.Rinnegan;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * What the days between the dreams are like (docs/WAVE_RINNEGAN.md): no animal makes a sound while they stare ({@code
 * rinnegan/RinneSigns}); rings spread over still water where nothing fell in; and whoever looks down into it long enough is looked
 * back at, by eyes that aren't theirs yet.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class DaySigns {
    /** Looking down at water for this long shows them; they stay this long, and then not again for a while (ticks). */
    private static final int LOOKS = 26, STAYS = 74, AGAIN = 500;

    private static int hush;
    private static int nextRing = 60;
    private static int looked, seen = -1, rests;
    private static Vec3 place = Vec3.ZERO;
    private static float turned;

    private DaySigns() {}

    static void hush(int ticks) {
        hush = ticks;
    }

    /** How many days it has been coming: 0 not at all, 1-5. */
    private static int days() {
        RinnePackets.State state = ClientRinne.state();
        return state.days() < 0 || state.choosing() ? 0 : Mth.clamp(Rinnegan.DAYS - state.days(), 0, Rinnegan.DAYS);
    }

    @SubscribeEvent
    public static void signsTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        if (player == null || mc.level == null) {
            hush = 0;
            seen = -1;
            return;
        }
        hush = Math.max(0, hush - 1);
        rests = Math.max(0, rests - 1);
        if (seen >= 0 && ++seen > STAYS) {
            seen = -1;
            rests = AGAIN;
        }
        int days = days();
        if (days < 1 || WheelDream.playing()) {
            seen = -1;
            looked = 0;
            return;
        }
        if (--nextRing <= 0) {
            nextRing = 70 + player.getRandom().nextInt(240 - 30 * days);
            ring(mc.level, player);
        }
        if (days >= 2 && seen < 0 && rests == 0) {
            look(mc.level, player);
        }
    }

    /** Something under the water, near: three rings, one after the other. */
    private static void ring(Level level, LocalPlayer player) {
        for (int i = 0; i < 24; i++) {
            BlockPos pos = player.blockPosition().offset(player.getRandom().nextInt(19) - 9, player.getRandom().nextInt(6) - 4, player.getRandom().nextInt(19) - 9);
            if (still(level, pos)) {
                Vec3 at = new Vec3(pos.getX() + 0.5, pos.getY() + 0.90, pos.getZ() + 0.5);
                for (int k = 0; k < 3; k++) {
                    RippleView.add(new RinnePackets.Ripple(at, 0.1f, 4.2f - k, 50 + k * 16, 0.8f - 0.15f * k, 0.30f, 0xB9A4FF, RinnePackets.Ripple.FLAT));
                }
                level.playLocalSound(at.x, at.y, at.z, NoirmSounds.RINNE_BOWL.get(), SoundSource.AMBIENT, 0.22f * EyeVolume.scale(), 1.5f, false);
                return;
            }
        }
    }

    private static boolean still(Level level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER) && level.getFluidState(pos).isSource() && level.getBlockState(pos.above()).isAir();
    }

    private static void look(Level level, LocalPlayer player) {
        Vec3 eye = player.getEyePosition(), way = player.getLookAngle();
        BlockHitResult hit = player.getXRot() < 28 ? null : level.clip(new ClipContext(eye, eye.add(way.scale(5)), ClipContext.Block.COLLIDER, ClipContext.Fluid.SOURCE_ONLY, player));
        if (hit == null || hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP || !still(level, hit.getBlockPos())) {
            looked = 0;
            return;
        }
        if (++looked >= LOOKS) {
            looked = 0;
            seen = 0;
            place = new Vec3(hit.getLocation().x, hit.getLocation().y + 0.012, hit.getLocation().z);
            turned = player.getYRot();
            RippleView.add(new RinnePackets.Ripple(place, 0.05f, 3.4f, 60, 0.7f, 0.25f, 0xB9A4FF, RinnePackets.Ripple.FLAT));
            player.playSound(NoirmSounds.RINNE_BOWL.get(), 0.5f * EyeVolume.scale(), 0.62f);
        }
    }

    /** Not a bird, not a cow, not the wind. */
    @SubscribeEvent
    public static void nothingStirs(PlaySoundEvent event) {
        if (hush > 0 && event.getSound() != null) {
            SoundSource from = event.getSound().getSource();
            if (from == SoundSource.NEUTRAL || from == SoundSource.AMBIENT || from == SoundSource.WEATHER || from == SoundSource.MUSIC) {
                event.setSound(null);
            }
        }
    }

    @SubscribeEvent
    public static void eyesInTheWater(RenderLevelStageEvent event) {
        if (seen < 0 || event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            return;
        }
        float t = seen + event.getPartialTick();
        float comes = Mth.clamp(t / 16f, 0, 1) * Mth.clamp((STAYS - t) / 14f, 0, 1);
        float shut = Math.max(Mth.clamp(1 - Math.abs(t - 40) / 3.5f, 0, 1), Mth.clamp((t - (STAYS - 6)) / 5f, 0, 1)), wide = (0.35f + 0.65f * Mth.clamp((t - 6) / 12f, 0, 1)) * (1 - shut);
        WorldDraw.draw(event, (stack, buffers) -> {
            VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
            stack.pushPose();
            stack.translate(place.x, place.y, place.z);
            stack.mulPose(Axis.YP.rotationDegrees(180 - turned));
            stack.mulPose(Axis.XP.rotationDegrees(-90));
            float sway = 0.006f * Mth.sin(t * 0.17f);
            for (int side = -1; side <= 1; side += 2) {
                eye(out, stack, side * 0.30f + sway, 0.008f * Mth.sin(t * 0.23f + side), 0.205f, wide, comes * 0.86f, t);
            }
            stack.popPose();
        });
    }

    /** One eye lying on the water: an almond with four rings round a dot, cut off by its lids. */
    private static void eye(VertexConsumer out, PoseStack stack, float x, float y, float r, float wide, float alpha, float t) {
        Matrix4f m = stack.last().pose();
        int parts = 20;
        float[] rings = {1.18f, 0.88f, 0.60f, 0.34f};
        for (int i = 0; i < parts; i++) {
            float a = -1 + 2f * i / parts, b = -1 + 2f * (i + 1) / parts, ha = lid(a) * wide * 0.72f, hb = lid(b) * wide * 0.72f;
            float wa = 0.10f * Mth.sin(a * 9 + t * 0.21f), wb = 0.10f * Mth.sin(b * 9 + t * 0.21f); // it is only water
            quad(out, m, x + a * r, y - (ha - wa * ha) * r, x + b * r, y - (hb - wb * hb) * r, x + b * r, y + (hb + wb * hb) * r, x + a * r, y + (ha + wa * ha) * r, 0, 0xA595DA, alpha * 0.62f);
            float lidA = (ha + wa * ha) * r, lidB = (hb + wb * hb) * r, line = 0.085f * r;
            quad(out, m, x + a * r, y + lidA, x + b * r, y + lidB, x + b * r, y + lidB + line, x + a * r, y + lidA + line, 0.016f, 0x120D20, alpha * 0.75f);
            quad(out, m, x + a * r, y - (ha - wa * ha) * r - line * 0.5f, x + b * r, y - (hb - wb * hb) * r - line * 0.5f, x + b * r, y - (hb - wb * hb) * r, x + a * r, y - (ha - wa * ha) * r, 0.016f, 0x120D20, alpha * 0.55f);
        }
        for (float ring : rings) {
            arc(out, m, x, y, r * 0.74f * ring, r * 0.066f, r, wide, alpha);
        }
        arc(out, m, x, y, 0, r * 0.13f, r, wide, alpha);
    }

    private static float lid(float u) {
        return (float) Math.pow(Math.max(0, 1 - u * u), 0.8);
    }

    private static void arc(VertexConsumer out, Matrix4f m, float x, float y, float at, float thick, float r, float wide, float alpha) {
        int parts = 28;
        for (int i = 0; i < parts; i++) {
            float a = Mth.TWO_PI * i / parts, b = Mth.TWO_PI * (i + 1) / parts, mid = (a + b) / 2, far = at + thick / 2;
            float mx = Mth.cos(mid) * far / r, my = Mth.sin(mid) * far / r;
            if (Math.abs(my) > lid(mx) * wide * 0.68f) {
                continue; // under the lid
            }
            quad(out, m, x + Mth.cos(a) * at, y + Mth.sin(a) * at, x + Mth.cos(b) * at, y + Mth.sin(b) * at, x + Mth.cos(b) * (at + thick), y + Mth.sin(b) * (at + thick), x + Mth.cos(a) * (at + thick), y + Mth.sin(a) * (at + thick),
                    0.010f, 0x24164C, alpha * 0.85f);
        }
    }

    private static void quad(VertexConsumer out, Matrix4f m, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, float z, int color, float alpha) {
        int a = (int) (Mth.clamp(alpha, 0, 1) * 255);
        for (float[] p : new float[][] {{ax, ay}, {bx, by}, {cx, cy}, {dx, dy}}) {
            out.vertex(m, p[0], p[1], z).color(color >> 16 & 255, color >> 8 & 255, color & 255, a).endVertex();
        }
    }
}
