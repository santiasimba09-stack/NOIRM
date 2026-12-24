package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.rinnegan.RinnePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The path of People as it is seen: a sheet of paper that unrolls out of somebody's head and is written on while you look, and
 * somebody pale who is drawn out of their own body by the chest.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class PeopleView {
    private static final int PAPER = 0xF3E8CC, SHADE = 0xD9C79C, INK = 0x1C1420, SOUL = 0xD6ECFF;
    /** Ticks a page stays after the hand is gone, and in which a soul comes out whole. */
    private static final float STAYS = 130, WHOLE = 80;

    /** The page in the air. */
    private static int whose = -1;
    private static long begun, over = -1;
    /** The picture out of their past (a place in {@code past.png}), -1 none, and since when it is painted. */
    private static int picture = -1;
    private static long painted;
    private static final net.minecraft.resources.ResourceLocation PAST = Noirm.id("textures/gui/eyes/past.png");
    private static final float PICTURE = 72, WIDE = 132;
    private static final List<List<FormattedCharSequence>> LINES = new ArrayList<>();
    private static final List<Long> WRITTEN = new ArrayList<>();

    private static final class Pulled {
        final LivingEntity body;
        final Entity by;
        final long since;
        int what = RinnePackets.Soul.PULLS;
        long then;
        float out;

        Pulled(LivingEntity body, Entity by, long since) {
            this.body = body;
            this.by = by;
            this.since = since;
        }
    }

    private static final List<Pulled> PULLED = new ArrayList<>();

    private PeopleView() {}

    private static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    // ---------------------------------------------------------------- told

    public static void mind(RinnePackets.Mind mind) {
        Font font = Minecraft.getInstance().font;
        if (mind.body() != whose || over >= 0 && !mind.over()) {
            whose = mind.body();
            begun = now();
            over = -1;
            picture = -1;
            LINES.clear();
            WRITTEN.clear();
        }
        if (picture < 0 && mind.picture() >= 0) {
            picture = mind.picture();
            painted = now();
        }
        for (int i = LINES.size(); i < mind.lines().size(); i++) {
            LINES.add(font.split(mind.lines().get(i), 118));
            WRITTEN.add(now());
        }
        if (mind.over()) {
            over = now();
        }
    }

    public static void soul(RinnePackets.Soul soul) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (soul.what() == RinnePackets.Soul.PULLS) {
            if (mc.level.getEntity(soul.body()) instanceof LivingEntity body && mc.level.getEntity(soul.by()) != null) {
                PULLED.removeIf(p -> p.body == body);
                PULLED.add(new Pulled(body, mc.level.getEntity(soul.by()), now()));
            }
            return;
        }
        for (Pulled one : PULLED) {
            if (one.body.getId() == soul.body() && one.what == RinnePackets.Soul.PULLS) {
                one.out = Math.min(1f, (now() - one.since) / WHOLE);
                one.what = soul.what();
                one.then = now();
            }
        }
    }

    // ---------------------------------------------------------------- drawn

    @SubscribeEvent
    public static void peopleInWorld(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            return;
        }
        if (mc.level == null) {
            PULLED.clear();
            whose = -1;
            return;
        }
        PULLED.removeIf(p -> p.what != RinnePackets.Soul.PULLS && now() - p.then > 16 || now() - p.since > WHOLE + 60 || p.by.level() != mc.level);
        if (whose < 0 && PULLED.isEmpty()) {
            return;
        }
        float partial = event.getPartialTick();
        WorldDraw.draw(event, (stack, buffers) -> {
            for (Pulled one : PULLED) {
                pulled(one, stack, buffers, partial);
            }
            if (whose >= 0) {
                page(mc, event, stack, buffers, partial);
            }
        });
    }

    private static Vec3 at(Entity e, float partial) {
        return new Vec3(Mth.lerp(partial, e.xOld, e.getX()), Mth.lerp(partial, e.yOld, e.getY()), Mth.lerp(partial, e.zOld, e.getZ()));
    }

    /** Where {@code by} holds what they pull. */
    static Vec3 hand(Entity by, float partial) {
        Vec3 look = Vec3.directionFromRotation(0, by instanceof LivingEntity living ? Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot) : by.getYRot());
        return at(by, partial).add(look.scale(0.75)).add(look.yRot(-Mth.HALF_PI).scale(0.28)).add(0, by.getBbHeight() * 0.72, 0);
    }

    private static void pulled(Pulled one, PoseStack stack, MultiBufferSource buffers, float partial) {
        float t = Mth.clamp((now() - one.since + partial) / WHOLE, 0f, 1f), out, whole = 1f, alpha;
        Vec3 home = at(one.body, partial), hand = hand(one.by, partial);
        if (one.what == RinnePackets.Soul.PULLS) {
            out = 0.06f + 0.94f * t * t;
            alpha = 0.28f + 0.42f * t;
        } else {
            float then = Mth.clamp((now() - one.then + partial) / (one.what == RinnePackets.Soul.OUT ? 14f : 6f), 0f, 1f);
            if (one.what == RinnePackets.Soul.OUT) { // it lets go of the body all at once, and goes into the palm
                out = 1f + then;
                whole = 1f - 0.94f * then * then;
                alpha = 0.75f;
            } else {
                out = one.out * one.out * (1 - then);
                alpha = 0.6f * (1 - then);
            }
        }
        float tall = one.body.getBbHeight(), shake = (one.what == RinnePackets.Soul.PULLS ? 0.03f * t : 0f) * one.body.getBbWidth(), time = now() + partial;
        Vec3 way = hand.subtract(home.add(0, tall * 0.6, 0));
        double near = Math.max(0.2, way.length() - one.body.getBbWidth() * 0.2 - 0.35);
        Vec3 to = way.multiply(1, 0, 1).normalize().scale(Math.min(near, 0.55) * Math.min(out, 1f)).add(0, 0.62 * tall * Math.min(1, out), 0); // up and out of the crown, where everybody can see it
        if (out > 1f) {
            to = to.lerp(hand.subtract(home).add(0, -tall * 0.5 * whole, 0), out - 1);
        }
        to = to.add(shake * Mth.sin(time * 2.9f), 0, shake * Mth.cos(time * 3.7f));
        Vec3 heart = home.add(0, tall * 0.62, 0), its = home.add(to).add(0, tall * 0.62 * whole, 0);
        // what still ties the two: threads from chest to chest, that go one after the other
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = stack.last().pose();
        int threads = one.what == RinnePackets.Soul.PULLS ? 9 - Math.round(5 * t) : 0;
        for (int i = 0; i < threads; i++) {
            float turn = i * 2.4f + time * 0.05f, loose = (0.16f + 0.05f * i) * one.body.getBbWidth() * (1.25f - t);
            Vec3 bend = new Vec3(Mth.cos(turn) * loose, Mth.sin(turn * 1.3f) * loose, Mth.sin(turn) * loose);
            Vec3 last = heart;
            for (int k = 1; k <= 7; k++) {
                float u = k / 7f;
                Vec3 next = heart.lerp(its, u).add(bend.scale(Mth.sin(u * Mth.PI)));
                line(glow, m, last, next, 0.012f + 0.01f * (1 - t), SOUL, 0.75f);
                last = next;
            }
        }
        for (int i = 0; i < 5 && one.what != RinnePackets.Soul.BACK; i++) { // and from there into the hand
            float turn = i * 1.26f + time * 0.21f;
            Vec3 off = new Vec3(Mth.cos(turn), Mth.sin(turn), Mth.sin(turn * 0.7f)).scale(0.12);
            Vec3 middle = its.lerp(hand, 0.5).add(off);
            line(glow, m, its, middle, 0.014f, SOUL, 0.55f);
            line(glow, m, middle, hand, 0.010f, 0xFFFFFF, 0.8f);
        }
        alpha *= Mth.clamp(((float) Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(its) - 0.5f) / 1.6f, 0.25f, 1f); // it doesn't fill your own eyes
        stack.pushPose();
        stack.translate(home.x + to.x, home.y + to.y, home.z + to.z);
        stack.scale(whole, whole * (1f + 0.10f * Mth.sin(time * 0.35f) * t), whole);
        PaleBody.draw(stack, buffers, one.body, partial, SOUL, alpha, false);
        stack.popPose();
        if (t > 0.5f && one.what == RinnePackets.Soul.PULLS) { // a second outline that doesn't keep up
            stack.pushPose();
            stack.translate(home.x + to.x * 0.55, home.y + to.y * 0.55, home.z + to.z * 0.55);
            PaleBody.draw(stack, buffers, one.body, partial, 0x9FC4FF, 0.10f * (t - 0.5f) * 2, true);
            stack.popPose();
        }
    }

    /** A thin band of light that turns its flat side to nobody: two of them, crossed. */
    static void line(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, float wide, int color, float alpha) {
        Vec3 along = b.subtract(a);
        if (along.lengthSqr() < 1e-8) {
            return;
        }
        Vec3 one = along.cross(Math.abs(along.normalize().y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(wide), two = along.cross(one).normalize().scale(wide);
        int r = color >> 16 & 255, g = color >> 8 & 255, bl = color & 255, al = (int) (Mth.clamp(alpha, 0f, 1f) * 255);
        for (Vec3 side : new Vec3[] {one, two}) {
            Vec3[] p = {a.subtract(side), b.subtract(side), b.add(side), a.add(side)};
            for (int turn = 0; turn < 2; turn++) {
                for (int i = 0; i < 4; i++) {
                    Vec3 v = p[turn == 0 ? i : 3 - i];
                    out.vertex(m, (float) v.x, (float) v.y, (float) v.z).color(r, g, bl, al).endVertex();
                }
            }
        }
    }

    private static void page(Minecraft mc, RenderLevelStageEvent event, PoseStack stack, MultiBufferSource.BufferSource buffers, float partial) {
        Entity body = mc.level.getEntity(whose);
        float gone = over < 0 ? 0f : Mth.clamp((now() - over + partial - (LINES.isEmpty() ? 0 : STAYS)) / 10f, 0f, 1f);
        if (body == null || gone >= 1f) {
            whose = -1;
            return;
        }
        float open = Mth.clamp((now() - begun + partial) / 12f, 0f, 1f) * (1 - gone);
        open = open * open * (3 - 2 * open);
        Vec3 head = at(body, partial).add(0, body.getBbHeight() + 0.12, 0);
        stack.pushPose();
        stack.translate(head.x, head.y, head.z);
        Vec3 eye = event.getCamera().getPosition();
        float far = (float) eye.distanceTo(head);
        stack.mulPose(Axis.YP.rotationDegrees(-event.getCamera().getYRot()));
        // threads of ink out of the head to the lower rod
        Matrix4f m = stack.last().pose();
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        for (int i = -2; i <= 2; i++) {
            line(glow, m, new Vec3(i * 0.05, -0.05, 0), new Vec3(i * 0.26 * open, 0.5, 0), 0.008f, 0xCDBBFF, 0.7f * open);
        }
        if (event.getCamera().isDetached()) { // seen from behind, it would hang over the edge of the picture: it lies on the screen instead ({@link #mindOnScreen})
            stack.popPose();
            return;
        }
        float unit = 0.0125f * Math.max(1f, far / 6f);
        stack.translate(0, 0.52 + (tall() * open + 6) * unit, 0);
        stack.mulPose(Axis.XP.rotationDegrees(event.getCamera().getXRot() * 0.6f));
        stack.scale(-unit, -unit, unit);
        sheet(mc, stack, buffers, partial, open);
        stack.popPose();
    }

    private static float partialNow() {
        return Minecraft.getInstance().getFrameTime();
    }

    /** How much of the picture is there, in height. */
    private static float pictured(float partial) {
        float drawn = picture < 0 ? 0f : Mth.clamp((now() - painted + partial) / 8f, 0f, 1f);
        return PICTURE * drawn * (2 - drawn);
    }

    private static float tall() {
        float partial = partialNow(), shown = 0;
        for (int i = 0; i < LINES.size(); i++) {
            shown += LINES.get(i).size() * Mth.clamp((now() - WRITTEN.get(i) + partial) / 6f, 0f, 1f);
        }
        return 34 + Math.max(30, pictured(partial) + shown * 10 + LINES.size() * 5 + 8);
    }

    /** The page for somebody who plays from behind: at the right edge of the screen, as large as it can be read. */
    private static void mindOnScreen(GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (whose < 0 || mc.level == null || mc.options.hideGui || mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        float gone = over < 0 ? 0f : Mth.clamp((now() - over + partial - (LINES.isEmpty() ? 0 : STAYS)) / 10f, 0f, 1f), open = Mth.clamp((now() - begun + partial) / 12f, 0f, 1f) * (1 - gone);
        open = open * open * (3 - 2 * open);
        if (open <= 0.01f) {
            return;
        }
        float scale = Math.min(1f, (height - 90) / Math.max(1f, tall() + 10));
        g.pose().pushPose();
        g.pose().translate(width - (WIDE / 2 + 16) * scale + (1 - open) * 30, 34, 200);
        g.pose().scale(scale, scale, -scale);
        g.flush();
        sheet(mc, g.pose(), g.bufferSource(), partial, open);
        g.flush();
        g.pose().popPose();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MindPageRegistration {
        private MindPageRegistration() {}

        @SubscribeEvent
        public static void registerMindPage(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("mind_page", (gui, g, partial, width, height) -> mindOnScreen(g, partial, width, height));
        }
    }

    /** The sheet itself, from its upper rod down, the middle at 0. */
    private static void sheet(Minecraft mc, PoseStack stack, MultiBufferSource.BufferSource buffers, float partial, float open) {
        float wide = WIDE, tall = tall(), pictured = pictured(partial);
        stack.pushPose();
        Matrix4f m = stack.last().pose();
        float low = tall * open, sway = 1.2f * Mth.sin((now() + partial) * 0.07f);
        VertexConsumer flat = buffers.getBuffer(RenderType.debugQuads());
        box(flat, m, -wide / 2 + 2, 2, wide / 2 + 2, low + 3, 0.08f, 0x000000, 0.28f * open);
        box(flat, m, -wide / 2, 0, wide / 2, low, 0.05f, PAPER, 0.98f);
        box(flat, m, -wide / 2, 0, -wide / 2 + 5, low, 0.04f, SHADE, 0.9f);
        box(flat, m, wide / 2 - 5, 0, wide / 2, low, 0.04f, SHADE, 0.9f);
        box(flat, m, -wide / 2 - 5, -4, wide / 2 + 5, 1, 0.03f, 0x3A2030, 1f);
        box(flat, m, -wide / 2 - 5, low - 1 + sway * 0.2f, wide / 2 + 5, low + 4 + sway * 0.2f, 0.03f, 0x3A2030, 1f);
        for (int k = -1; k <= 1; k += 2) {
            box(flat, m, k * (wide / 2 + 5) - 2, -5, k * (wide / 2 + 5) + 2, 2, 0.02f, 0xC8A04A, 1f);
            box(flat, m, k * (wide / 2 + 5) - 2, low - 2, k * (wide / 2 + 5) + 2, low + 5, 0.02f, 0xC8A04A, 1f);
        }
        if (open > 0.6f) { // the eye that reads, at the head of the page
            stack.pushPose();
            stack.translate(0, 16, -0.2);
            Matrix4f eyes = stack.last().pose();
            for (int k = 0; k < 4; k++) {
                float r = 2.2f + k * 2.9f;
                LittleMoonRenderer.ring(flat, eyes, r, r + 1f, INK, 0.9f, INK, 0.9f);
            }
            box(flat, eyes, -wide / 2 + 12, 0.2f, -13, 0.9f, 0f, INK, 0.8f);
            box(flat, eyes, 13, 0.2f, wide / 2 - 12, 0.9f, 0f, INK, 0.8f);
            stack.popPose();
        }
        buffers.endBatch(RenderType.debugQuads());
        if (open > 0.9f) {
            stack.translate(0, 0, -0.35);
            m = stack.last().pose();
            float y = 32 + pictured;
            if (picture >= 0) {
                past(buffers, m, 29, PICTURE, Mth.clamp((now() - painted + partial - 6) / 34f, 0f, 1f));
            }
            for (int i = 0; i < LINES.size(); i++) {
                float written = Mth.clamp((now() - WRITTEN.get(i) + partial) / 16f, 0f, 1f);
                int all = 0, k = 0;
                for (FormattedCharSequence row : LINES.get(i)) {
                    int[] n = {0};
                    row.accept((at, style, code) -> {
                        n[0]++;
                        return true;
                    });
                    all += n[0];
                }
                int left = Math.round(all * written);
                for (FormattedCharSequence row : LINES.get(i)) {
                    int[] some = {left, 0};
                    FormattedCharSequence part = sink -> row.accept((at, style, code) -> {
                        some[1]++;
                        return some[1] <= some[0] && sink.accept(at, style, code) || some[1] > some[0];
                    });
                    int full = mc.font.width(row);
                    some[1] = 0;
                    mc.font.drawInBatch(part, -full / 2f, y + k * 10, 0xFF000000 | (i == LINES.size() - 1 && i >= 3 ? 0x8C1A2A : INK), false, m, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                    int[] n = {0};
                    row.accept((at, style, code) -> {
                        n[0]++;
                        return true;
                    });
                    left = Math.max(0, left - n[0]);
                    k++;
                }
                y += LINES.get(i).size() * 10 + 5;
            }
        }
        stack.popPose();
    }

    /** The picture, from left to right as a brush would. */
    private static void past(MultiBufferSource buffers, Matrix4f m, float y, float size, float come) {
        VertexConsumer out = buffers.getBuffer(RenderType.text(PAST));
        int columns = 24, r = INK >> 16 & 255, g = INK >> 8 & 255, b = INK & 255;
        float u0 = picture % 4 / 4f, v0 = picture / 4 / 3f, edge = come * (columns + 7);
        for (int i = 0; i < columns; i++) {
            int a0 = (int) (Mth.clamp((edge - i) / 7f, 0f, 1f) * 255), a1 = (int) (Mth.clamp((edge - i - 1) / 7f, 0f, 1f) * 255);
            float x0 = size * (i / (float) columns - 0.5f), x1 = size * ((i + 1f) / columns - 0.5f), c0 = u0 + i / (columns * 4f), c1 = u0 + (i + 1) / (columns * 4f);
            out.vertex(m, x0, y, 0).color(r, g, b, a0).uv(c0, v0).uv2(LightTexture.FULL_BRIGHT).endVertex();
            out.vertex(m, x0, y + size, 0).color(r, g, b, a0).uv(c0, v0 + 1 / 3f).uv2(LightTexture.FULL_BRIGHT).endVertex();
            out.vertex(m, x1, y + size, 0).color(r, g, b, a1).uv(c1, v0 + 1 / 3f).uv2(LightTexture.FULL_BRIGHT).endVertex();
            out.vertex(m, x1, y, 0).color(r, g, b, a1).uv(c1, v0).uv2(LightTexture.FULL_BRIGHT).endVertex();
        }
    }

    private static void box(VertexConsumer out, Matrix4f m, float x0, float y0, float x1, float y1, float z, int color, float alpha) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255, a = (int) (alpha * 255);
        out.vertex(m, x0, y0, z * 4).color(r, g, b, a).endVertex();
        out.vertex(m, x0, y1, z * 4).color(r, g, b, a).endVertex();
        out.vertex(m, x1, y1, z * 4).color(r, g, b, a).endVertex();
        out.vertex(m, x1, y0, z * 4).color(r, g, b, a).endVertex();
    }
}
