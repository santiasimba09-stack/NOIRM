package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.ByakuganVision;
import com.noirm.client.ClientPowers;
import com.noirm.client.ClientShinobiData;
import com.noirm.client.EyeEffects;
import com.noirm.client.ui.HudLayout;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.vfx.VfxDefs;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.Sharingan;
import com.noirm.dojutsu.SightReport;
import com.noirm.vfx.VfxSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * What an open Byakugan writes on the screen ({@link WhiteSight}): the strip along the top with the shapes behind you, where a
 * blow from there is marked before it lands; the reading of the body you look at; the lids that close when the view leaves the
 * body, and how far it has gone.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class WhiteSightHud {
    private static final int HEIGHT = 27, LINE = 0xB8D8FF, HOSTILE = 0xFF8A6C, BLOW = 0xFF3A30;
    /** What lies this far to each side of straight ahead you see yourself (degrees). */
    private static final float AHEAD = 52f;
    private static final int MOST = 14;
    private static final double STRIP_RANGE = 48;

    private static LivingEntity read;
    private static int readFor, since;
    private static float shown;

    private WhiteSightHud() {}

    /** How much of the top the strip takes. */
    public static int stripHeight() {
        Minecraft mc = Minecraft.getInstance();
        return ClientPowers.localByakuganActive() && !mc.options.hideGui ? HEIGHT + 5 : 0;
    }

    @SubscribeEvent
    public static void read(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.player == null || mc.level == null) {
            return;
        }
        LivingEntity found = ClientPowers.localByakuganActive() ? lookedAt(mc) : null;
        if (found != null && found == read) {
            readFor++;
            since = 0;
        } else if (found != null && (read == null || since > 2 || !read.isAlive())) {
            read = found;
            readFor = since = 0;
        } else if (++since > 12) {
            read = null;
        }
        shown = Mth.clamp(shown + (read != null && readFor > 3 && since < 6 ? 0.25f : -0.2f), 0f, 1f);
    }

    /** Whoever the middle of the view rests on, walls or not. */
    private static LivingEntity lookedAt(Minecraft mc) {
        Vec3 eye = WhiteSight.eye(), look = mc.player.getViewVector(1f);
        LivingEntity best = null;
        double closest = 1;
        for (LivingEntity entity : WhiteSight.targets()) {
            if (!entity.isAlive()) {
                continue;
            }
            Vec3 to = entity.getBoundingBox().getCenter().subtract(eye);
            double off = to.length();
            if (off < 0.4) {
                continue;
            }
            double angle = Math.toDegrees(Math.acos(Mth.clamp(to.dot(look) / off, -1, 1)));
            double room = Math.toDegrees(Math.atan(Math.max(entity.getBbHeight(), entity.getBbWidth()) * 0.55 / off)) + 1.3;
            if (angle / room < closest) {
                closest = angle / room;
                best = entity;
            }
        }
        return best;
    }

    static void render(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = gui.getMinecraft();
        if (mc.player == null || mc.level == null) {
            return;
        }
        float lids = WhiteSight.lids(partial);
        if (!mc.options.hideGui && ClientPowers.localByakuganActive()) {
            strip(mc, g, partial, width);
            if (shown > 0.01f && read != null) {
                card(mc, g, width, height);
            }
            if (WhiteSight.away()) {
                Component text = Component.translatable("hud.noirm.sight.away", Math.round(WhiteSight.gone()), Math.round(WhiteSight.leash()), WhiteSight.FOCUS.getTranslatedKeyMessage());
                g.drawString(mc.font, text, (width - mc.font.width(text)) / 2, height - 66, 0xFFB8D8FF, true);
            }
        }
        if (WhiteSight.sinceWheel() < 30 && !mc.options.hideGui) {
            int w = 90, x = (width - w) / 2, y = height / 2 + 26;
            float a = Mth.clamp((30 - WhiteSight.sinceWheel()) / 8f, 0f, 1f);
            Component label = Component.translatable("screen.noirm.eyes.dark");
            g.drawString(mc.font, label, x, y, Theme.alpha(0xFFFFFFFF, Math.max(0.05f, a)), true);
            String now = VfxSettings.darkView() + "%";
            g.drawString(mc.font, now, x + w - mc.font.width(now), y, Theme.alpha(0xFFB8D8FF, Math.max(0.05f, a)), true);
            bar(g, x, y + 11, w, VfxSettings.darkView() / 100f, Theme.alpha(0xFFB8D8FF, a), Theme.alpha(0xFF122036, a));
        }
        if (lids > 0f) {
            lids(g, width, height, lids);
        }
    }

    // ---------------------------------------------------------------- the strip

    private static void strip(Minecraft mc, GuiGraphics g, float partial, int width) {
        int half = Math.min(150, Math.round(width * 0.25f)), cx = width / 2, top = HudLayout.belowBossBars(), floor = top + HEIGHT;
        // dark behind, gone at the ends
        fade(g, cx - half, top, cx, floor, 0x000A1020, 0x8C0A1020);
        fade(g, cx, top, cx + half, floor, 0x8C0A1020, 0x000A1020);
        float yaw = mc.player.getViewYRot(partial);
        Vec3 eye = WhiteSight.away() ? WhiteSight.eye() : mc.player.getPosition(partial);
        var stats = ClientShinobiData.get();
        var powers = ClientPowers.get();
        float blind = WhiteSight.away() || powers != null && powers.sun() >= 2 ? 0f : Byakugan.blindSpotDegrees(stats == null ? 10f : stats.control());
        int gap = Math.round(blind / (180f - AHEAD) * half);
        // the ground they stand on, broken where the eye is blind
        fade(g, cx - half, floor, cx - gap, floor + 1, 0x00000000 | LINE, 0xD0000000 | LINE);
        fade(g, cx + gap, floor, cx + half, floor + 1, 0xD0000000 | LINE, 0x00000000 | LINE);
        if (gap > 0) {
            fade(g, cx - gap, top + 3, cx, floor, 0x00000000, 0x90000000);
            fade(g, cx, top + 3, cx + gap, floor, 0x90000000, 0x00000000);
        } else {
            g.fill(cx, floor, cx + 1, floor + 3, 0xD0000000 | LINE);
        }
        int side = Math.round((180f - 90f) / (180f - AHEAD) * half); // straight to the left and to the right
        g.fill(cx - side, floor + 1, cx - side + 1, floor + 3, 0x90000000 | LINE);
        g.fill(cx + side, floor + 1, cx + side + 1, floor + 3, 0x90000000 | LINE);
        List<LivingEntity> behind = new ArrayList<>();
        for (LivingEntity entity : WhiteSight.targets()) { // nearest first
            if (behind.size() >= MOST) {
                break;
            }
            if (entity.isAlive() && entity.position().distanceToSqr(eye) < STRIP_RANGE * STRIP_RANGE && Math.abs(bearing(entity, eye, yaw, partial)) > AHEAD) {
                behind.add(entity);
            }
        }
        g.enableScissor(cx - half, top, cx + half, floor);
        MultiBufferSource.BufferSource buffers = g.bufferSource();
        for (int i = behind.size() - 1; i >= 0; i--) {
            LivingEntity entity = behind.get(i);
            float bearing = bearing(entity, eye, yaw, partial), back = 180f - Math.abs(bearing);
            if (back < blind) {
                continue; // the eye misses it
            }
            float x = cx + Math.signum(bearing) * back / (180f - AHEAD) * half;
            float threat = EyeEffects.threat(entity.getId());
            double off = entity.position().distanceTo(eye);
            float alpha = (float) Mth.clamp(1.15 - off / STRIP_RANGE, 0.25, 1) * Mth.clamp((back > 180 - AHEAD - 14 ? 180 - AHEAD - back : 14) / 14f, 0.1f, 1f);
            int rgb = threat >= 0 ? Theme.mix(0xFF000000 | HOSTILE, 0xFFFFFFFF, 0.5f + 0.5f * Mth.sin((mc.player.tickCount + partial) * 1.4f)) & 0xFFFFFF
                    : entity instanceof Enemy || entity instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == mc.player ? HOSTILE : 0xA9D4FF;
            shape(mc, g, buffers, entity, x, floor, eye, off, partial, Math.round(alpha * 235) << 24 | rgb);
        }
        g.disableScissor();
        for (LivingEntity entity : behind) { // where a blow is about to come from: two brackets close on it as it lands
            float threat = EyeEffects.threat(entity.getId()), bearing = bearing(entity, eye, yaw, partial), back = 180f - Math.abs(bearing);
            if (threat < 0 || back < blind) {
                continue;
            }
            int x = Math.round(cx + Math.signum(bearing) * back / (180f - AHEAD) * half), open = Math.round(3 + 11 * (1 - threat));
            g.fill(x - open - 4, floor, x - open, floor + 2, 0xFF000000 | BLOW);
            g.fill(x + open + 1, floor, x + open + 5, floor + 2, 0xFF000000 | BLOW);
            g.fill(x - 1, floor + 2, x + 2, floor + 3, 0xFF000000 | BLOW);
            g.fill(x, floor + 3, x + 1, floor + 5, 0xFF000000 | BLOW);
        }
        if (WhiteSight.dark(partial) > 0.05f) {
            String reach = Math.round(WhiteSight.reach()) + " m";
            g.drawString(mc.font, reach, cx + half + 2, floor - 7, Theme.alpha(0xFFB8D8FF, WhiteSight.dark(partial)), true);
        }
    }

    /** -180 to 180: how far to the right of where you look. */
    private static float bearing(LivingEntity entity, Vec3 eye, float yaw, float partial) {
        Vec3 to = entity.getPosition(partial).subtract(eye);
        return Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - yaw);
    }

    /** The body itself, as you'd see it if you turned round. */
    private static void shape(Minecraft mc, GuiGraphics g, MultiBufferSource.BufferSource buffers, LivingEntity entity, float x, int floor, Vec3 eye, double off, float partial,
                              int argb) {
        Vec3 to = entity.getPosition(partial).subtract(eye);
        float way = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        // someone three blocks away fills it; farther ones shrink, but never to nothing
        float size = (float) Math.min(13.5 * Math.pow(3 / Math.max(3, off), 0.62), (HEIGHT - 1) / Math.max(1.9, entity.getBbHeight()));
        size = Math.max(size, 3.2f / Math.max(0.5f, entity.getBbHeight()));
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, floor, 100);
        pose.scale(size, size, -size * 0.2f);
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        pose.mulPose(Axis.YP.rotationDegrees(way));
        EntityRenderer<? super LivingEntity> renderer = mc.getEntityRenderDispatcher().getRenderer(entity);
        try {
            renderer.render(entity, Mth.lerp(partial, entity.yRotO, entity.getYRot()), partial, pose, ByakuganVision.shapes(buffers, argb), LightTexture.FULL_BRIGHT);
        } catch (RuntimeException ignored) {
            // one from another mod that can't draw this way
        }
        pose.popPose();
        ByakuganVision.flushSilhouettes(buffers);
    }

    /** From one colour to another, left to right. */
    private static void fade(GuiGraphics g, int x0, int y0, int x1, int y1, int from, int to) {
        if (x1 <= x0) {
            return;
        }
        var vc = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        var m = g.pose().last().pose();
        vc.vertex(m, x0, y0, 0).color(from >> 16 & 255, from >> 8 & 255, from & 255, from >>> 24).endVertex();
        vc.vertex(m, x0, y1, 0).color(from >> 16 & 255, from >> 8 & 255, from & 255, from >>> 24).endVertex();
        vc.vertex(m, x1, y1, 0).color(to >> 16 & 255, to >> 8 & 255, to & 255, to >>> 24).endVertex();
        vc.vertex(m, x1, y0, 0).color(to >> 16 & 255, to >> 8 & 255, to & 255, to >>> 24).endVertex();
        g.flush();
    }

    // ---------------------------------------------------------------- the reading

    private record Line(Component text, int colour) {}

    private static void card(Minecraft mc, GuiGraphics g, int width, int height) {
        SightReport.Body body = WhiteSight.body(read.getId());
        Font font = mc.font;
        float a = shown, small = Ui.smallScale();
        int x = width / 2 + 40, y = height / 2 - 30, w = 84;
        List<Line> lines = new ArrayList<>();
        if (body != null) {
            tell(body, lines);
        }
        int tall = 24 + (body != null && body.chakra() >= 0 ? 5 : 0) + (body != null && body.giant() > 0 ? 5 : 0) + lines.size() * 9;
        g.fill(x - 6, y - 3, x - 5, y - 3 + Math.round((tall + 4) * a), Theme.alpha(0xFFB8D8FF, 0.85f * a));
        fade(g, x - 5, y - 3, x + w + 22, y + tall + 1, Math.round(0x90 * a) << 24 | 0x080E1C, 0x080E1C);
        Component name = read == mc.player ? Component.translatable("hud.noirm.sight.you") : Ui.fit(font, read.getDisplayName(), w + 14);
        g.drawString(font, name, x, y, Theme.alpha(0xFFFFFFFF, a), false);
        Ui.small(g, font, Component.literal(Math.round(read.position().distanceTo(WhiteSight.eye())) + " m"), x, y + 10, small, Theme.alpha(0xFF9AB4D8, a));
        y += 19;
        if (body != null) {
            bar(g, x, y, w, body.health(), Theme.alpha(body.wounded() ? 0xFFFF5A4C : 0xFFE88A80, a), Theme.alpha(0xFF2A1416, a));
            y += 5;
            if (body.chakra() >= 0) {
                bar(g, x, y, w, body.chakra(), Theme.alpha(0xFF8CCBFF, a), Theme.alpha(0xFF122036, a));
                y += 5;
            }
            if (body.giant() > 0) { // the giant round it
                bar(g, x, y, w, body.strength(), Theme.alpha(0xFFC79CFF, a), Theme.alpha(0xFF21163A, a));
                y += 5;
            }
        }
        for (Line line : lines) {
            Ui.small(g, font, line.text, x, y, small, Theme.alpha(line.colour, a));
            y += 9;
        }
    }

    private static void bar(GuiGraphics g, int x, int y, int w, float full, int colour, int track) {
        g.fill(x, y, x + w, y + 2, track);
        g.fill(x, y, x + Math.round(w * Mth.clamp(full, 0f, 1f)), y + 2, colour);
    }

    /** Everything that is out of the ordinary, the most pressing first. */
    private static void tell(SightReport.Body body, List<Line> out) {
        if (body.casting() != null) {
            out.add(new Line(Component.translatable("hud.noirm.sight.casting", Sharingan.jutsuName(body.casting())), 0xFFFFE08A));
        }
        if (body.giant() > 0) {
            out.add(new Line(Component.translatable("hud.noirm.sight.giant", Math.round(body.strength() * 100)), 0xFFC79CFF));
        }
        if (body.is(SightReport.CLONE)) {
            out.add(new Line(Component.translatable("hud.noirm.sight.clone"), 0xFFB8C4D8));
        }
        if (body.is(SightReport.GENJUTSU)) {
            out.add(new Line(Component.translatable("hud.noirm.sight.genjutsu"), 0xFFE07CFF));
        }
        if (body.is(SightReport.HELD)) {
            out.add(new Line(Component.translatable("hud.noirm.sight.held"), 0xFFE07CFF));
        }
        if (body.health() < 0.3f) {
            out.add(new Line(Component.translatable("hud.noirm.sight.dying"), 0xFFFF5A4C));
        } else if (body.wounded()) {
            out.add(new Line(Component.translatable("hud.noirm.sight.wounded"), 0xFFFF9A8A));
        }
        if (body.is(SightReport.POISON)) {
            out.add(new Line(Component.translatable("hud.noirm.sight.poison"), 0xFFA8E05A));
        }
        if (body.is(SightReport.ILL)) {
            out.add(new Line(Component.translatable("hud.noirm.sight.ill"), 0xFFD8D07A));
        }
        if (body.tails() > 0) {
            out.add(new Line(Component.translatable("hud.noirm.sight.beast", Component.translatable("biju.noirm." + body.tails())),
                    0xFF000000 | VfxDefs.cloak(body.tails()).tones(1, false).core()));
        }
        float[] points = ClientPowers.points(body.id());
        if (points != null) {
            int closed = (int) (points[0] + points[1] + points[2] + points[3]);
            if (closed > 0) {
                out.add(new Line(Component.translatable("hud.noirm.sight.points", closed), 0xFFB07A88));
            }
        }
        if (body.is(SightReport.EYES)) {
            out.add(new Line(Component.translatable("hud.noirm.sight.eyes"), 0xFFDCE8FF));
        }
    }

    // ---------------------------------------------------------------- the lids

    /** From above and below, curved, soft at the edge; {@code shut} 0-1. */
    static void lids(GuiGraphics g, int width, int height, float shut) {
        float s = shut * shut * (3 - 2 * shut);
        int soft = Math.round(26 * (1 - s) + 2);
        g.pose().pushPose();
        g.pose().translate(0, 0, 500); // over the items in the hotbar too
        for (int x = 0; x < width; x += 2) {
            float u = x / (float) width * 2 - 1, bow = u * u * height * 0.34f * (1 - s); // the corners close first
            int top = Math.round(height * 0.62f * s + bow * Math.min(1, s * 4)), bottom = height - Math.round(height * 0.40f * s + bow * 0.7f * Math.min(1, s * 4));
            g.fill(x, 0, x + 2, top, 0xFF000000);
            g.fillGradient(x, top, x + 2, top + soft, 0xFF000000, 0x00000000);
            g.fill(x, bottom, x + 2, height, 0xFF000000);
            g.fillGradient(x, bottom - soft, x + 2, bottom, 0x00000000, 0xFF000000);
        }
        g.pose().popPose();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class WhiteSightOverlay {
        private WhiteSightOverlay() {}

        @SubscribeEvent
        public static void registerWhiteSight(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("byakugan_strip", WhiteSightHud::render);
        }
    }
}
