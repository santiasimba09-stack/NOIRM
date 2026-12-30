package com.noirm.client.creator;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.noirm.client.run.WorldTableSkin;
import com.noirm.client.ui.Theme;
import com.noirm.creator.Childhood;
import com.noirm.creator.Dreams;
import com.noirm.creator.NinjaCard;
import com.noirm.run.RunCard;
import com.noirm.run.RunOdds;
import com.noirm.run.RunSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * Paints a ninja card ({@link NinjaCard}) on two pictures of its own, front and back, so that it can be turned over in the air and saved
 * as a file. The front: you in your pose before your clan's colours, your name, your dream, what your body can do. The back: what fate
 * dealt you and how rare it was, on your clan's cloth.
 */
final class CardPainter {
    static final int W = 204;
    static final int H = 292;
    private static final int PX = 11;
    private static final int PY = 41;
    private static final int PW = W - 22;
    private static final int PH = 132;
    private static final String[] STAT_SIGNS = {"res", "tai", "spd", "ctl", "wil"};

    final NinjaCard card;
    private final StandIn person;
    private final Font font = Minecraft.getInstance().font;
    private final TextureTarget[] sides = new TextureTarget[2];
    private int scale;
    private float time;

    CardPainter(NinjaCard card) {
        this.card = card;
        this.person = new StandIn(card.look(), card.clothes(), card.pose());
    }

    void release() {
        for (int i = 0; i < 2; i++) {
            if (sides[i] != null) {
                sides[i].destroyBuffers();
                sides[i] = null;
            }
        }
        person.leave();
    }

    /** Paints the side that is seen; {@code dt} in ticks, {@code detail} pixels to a card pixel. */
    void paint(boolean front, float dt, int detail) {
        if (detail != scale) {
            for (int i = 0; i < 2; i++) {
                if (sides[i] != null) {
                    sides[i].destroyBuffers();
                    sides[i] = null;
                }
            }
            scale = detail;
        }
        time += dt;
        person.live(dt);
        int side = front ? 0 : 1;
        Minecraft mc = Minecraft.getInstance();
        if (sides[side] == null) {
            sides[side] = new TextureTarget(W * scale, H * scale, true, Minecraft.ON_OSX);
            sides[side].setFilterMode(GL11.GL_LINEAR);
            sides[side].setClearColor(0f, 0f, 0f, 0f);
        }
        TextureTarget to = sides[side];
        to.clear(Minecraft.ON_OSX);
        to.bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0f, W, H, 0f, 1000f, 21000f), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack view = RenderSystem.getModelViewStack();
        view.pushPose();
        view.setIdentity();
        view.translate(0, 0, -11000);
        RenderSystem.applyModelViewMatrix();
        Lighting.setupFor3DItems();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (front) {
            front(g);
        } else {
            back(g);
        }
        g.flush();
        // the paper is solid everywhere but at its worn corners
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        GlStateManager._colorMask(false, false, false, true);
        quad(g, 2, 0, W - 4, H);
        quad(g, 0, 2, W, H - 4);
        GlStateManager._colorMask(true, true, true, true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        view.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        mc.getMainRenderTarget().bindWrite(true);
    }

    private static void quad(GuiGraphics g, float x, float y, float w, float h) {
        Matrix4f m = g.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        b.vertex(m, x, y + h, 0).color(255, 255, 255, 255).endVertex();
        b.vertex(m, x + w, y + h, 0).color(255, 255, 255, 255).endVertex();
        b.vertex(m, x + w, y, 0).color(255, 255, 255, 255).endVertex();
        b.vertex(m, x, y, 0).color(255, 255, 255, 255).endVertex();
        BufferUploader.drawWithShader(b.end());
    }

    int texture(boolean front) {
        TextureTarget t = sides[front ? 0 : 1];
        return t == null ? 0 : t.getColorTextureId();
    }

    /** Both sides next to each other, for a file. */
    NativeImage picture() {
        int kept = scale;
        paint(true, 0f, 4);
        paint(false, 0f, 4);
        int gap = 16;
        NativeImage both = new NativeImage(W * 4 * 2 + gap * 3, H * 4 + gap * 2, true);
        both.fillRect(0, 0, both.getWidth(), both.getHeight(), 0xFF1A1014);
        for (int i = 0; i < 2; i++) {
            try (NativeImage one = new NativeImage(W * 4, H * 4, false)) {
                RenderSystem.bindTexture(sides[i].getColorTextureId());
                one.downloadTexture(0, false);
                one.flipY();
                int left = gap + i * (W * 4 + gap);
                for (int y = 0; y < one.getHeight(); y++) {
                    for (int x = 0; x < one.getWidth(); x++) {
                        int c = one.getPixelRGBA(x, y);
                        if (c >>> 24 > 127) {
                            both.setPixelRGBA(left + x, gap + y, c | 0xFF000000);
                        }
                    }
                }
            }
        }
        scale = 4;
        if (kept > 0 && kept != 4) {
            paint(true, 0f, kept);
        }
        return both;
    }

    // ------------------------------------------------------------ the front

    private int dye() {
        return 0xFF000000 | Crests.colour(card.clan());
    }

    private void front(GuiGraphics g) {
        Desk.nine(g, "card", 0, 0, W, H, 9, 1f);
        int dye = dye();
        // the head: crest, name, what they are
        Crests.draw(g, card.clan(), 11, 10, 26, dye);
        float k = Math.min(1.5f, (W - 54f) / Math.max(1, font.width(card.name())));
        Desk.scaled(g, font, card.name(), 43, 11 + (1.5f - k) * 5, k, Desk.INK, false);
        Component what = Component.translatable("card.noirm.what", Component.translatable("rank.noirm." + card.rank()), card.clans());
        float small = Mth.clamp((W - 54f) / Math.max(1, font.width(what)), 0.5f, 0.75f);
        Desk.scaled(g, font, Desk.fit(font, what.getString(), Math.round((W - 54) / small)), 43, 27 + (0.75f - small) * 5, small, Desk.INK_DIM, false);

        portrait(g, dye);

        // the dream across its foot
        Component dream = Dreams.known(card.dream()) ? Dreams.title(card.dream()) : Component.translatable("card.noirm.no_dream");
        int bw = Mth.clamp(Math.round(font.width(dream)) + 22, 90, W - 14);
        int by = PY + PH - 9;
        g.fill(W / 2 - bw / 2 + 2, by + 3, W / 2 + bw / 2 + 2, by + 19, 0x50000000);
        Desk.nine(g, "red", W / 2 - bw / 2, by, bw, 18, 6, 1f);
        Desk.centred(g, font, Desk.fit(font, dream.getString(), bw - 10), W / 2, by + 5, 0xFFFFF0D8, true);

        // what the body can do
        radar(g, 50, 236, 29, dye);

        // where it comes from
        int x = 103;
        int y = 191;
        int w = W - x - 10;
        y = fact(g, "from", card.from(), x, y, w, 2, Desk.INK);
        if (!card.birth().isEmpty()) {
            y = fact(g, "birth", card.birth().equals("?") ? Component.translatable("run.noirm.card.secret") : Component.translatable("birth.noirm." + card.birth()), x, y, w, 1, Desk.INK);
        }
        if (!card.origin().isEmpty()) {
            y = fact(g, "origin", Component.translatable("living.origin." + card.origin()), x, y, w, 1, Desk.INK);
        }
        if (!card.kekkei().isEmpty()) {
            y = fact(g, "blood", Component.translatable("creator.noirm.genetics.kekkei." + card.kekkei()), x, y, w, 1, 0xFF7A2E8A);
        }
        int room = Math.max(1, (H - 22 - y - 7) / 8);
        label(g, "gifts", x, y);
        y += 7;
        List<String> gifts = card.gifts();
        for (int i = 0; i < gifts.size() && i < room; i++) {
            boolean more = i == room - 1 && gifts.size() > room;
            Component gift = more ? Component.translatable("card.noirm.more", gifts.size() - i)
                    : gifts.get(i).equals("?") ? Component.literal("???") : Component.translatable("talent.noirm." + gifts.get(i));
            Desk.scaled(g, font, Desk.fit(font, gift.getString(), Math.round(w / 0.75f)), x, y, 0.75f, gifts.get(i).equals("?") ? Desk.INK_FAINT : Desk.INK, false);
            y += 8;
        }

        // the foot
        Desk.draw(g, "line", 11, H - 18, W - 22, 3, 0x705A3A22);
        String number = String.format("%04d", Math.floorMod(card.owner().hashCode(), 10000));
        Desk.scaled(g, font, Component.translatable("card.noirm.number", number, card.day() + 1).getString(), 12, H - 13, 0.75f, Desk.INK_FAINT, false);
        RunCard.Pick rarest = card.run() == null ? null : card.run().rarest();
        if (rarest != null && rarest.chance() > 0f) {
            String odds = Component.translatable("run.noirm.card.one_in", RunOdds.oneIn(rarest.chance())).getString();
            Desk.scaled(g, font, odds, W - 12 - font.width(odds) * 0.75f, H - 13, 0.75f, WorldTableSkin.TIER_INK[rarest.tierEnum().ordinal()], false);
        }
    }

    private void portrait(GuiGraphics g, int dye) {
        g.flush();
        RenderSystem.enableScissor(PX * scale, (H - PY - PH) * scale, PW * scale, PH * scale);
        Dojo.Light light = light();
        int deep = Theme.mix(dye, light == Dojo.Light.NIGHT ? 0xFF0A0D1E : 0xFF1C0C0A, 0.62f);
        int glow = Theme.mix(dye, light == Dojo.Light.NIGHT ? 0xFF8FA6DE : light == Dojo.Light.DAY ? 0xFFFFF6DE : 0xFFFFC27A, 0.5f);
        g.fillGradient(PX, PY, PX + PW, PY + PH, glow, deep);
        int cx = PX + PW / 2;
        Reel.rays(g, cx, PY + 52, 300, time * 0.12f, Desk.alpha(0xFFF4D8, 0.42f));
        Crests.draw(g, card.clan(), cx - 62, PY - 10, 124, Desk.alpha(deep, 0.45f));
        g.fillGradient(PX, PY + PH - 50, PX + PW, PY + PH, 0x00000000, Desk.alpha(deep, 0.85f));
        g.flush();
        int on = light.onYou;
        RenderSystem.setShaderColor((on >> 16 & 255) / 255f, (on >> 8 & 255) / 255f, (on & 255) / 255f, 1f);
        float blocks = 1.85f * (card.look() == null ? 1f : card.look().height());
        float size = 94f;
        g.pose().pushPose();
        g.pose().translate(0, 0, 120);
        person.draw(g.pose(), g.bufferSource(), cx, PY + 27 + blocks * size, size, 24f, -14f, 3f);
        g.pose().popPose();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        g.fillGradient(PX, PY + PH - 34, PX + PW, PY + PH, 0x00000000, Desk.alpha(deep, 0.7f));
        g.flush();
        RenderSystem.disableScissor();
        Desk.nine(g, "frame", PX - 2, PY - 2, PW + 4, PH + 4, 5, 1f);
    }

    private Dojo.Light light() {
        for (Dojo.Light l : Dojo.Light.values()) {
            if (l.key.equals(card.light())) {
                return l;
            }
        }
        return Dojo.Light.SUNSET;
    }

    private void label(GuiGraphics g, String key, int x, int y) {
        Desk.scaled(g, font, Component.translatable("card.noirm." + key).getString(), x, y, 0.6f, Desk.INK_FAINT, false);
    }

    private int fact(GuiGraphics g, String key, Component text, int x, int y, int w, int lines, int ink) {
        label(g, key, x, y);
        y += 6;
        var split = font.split(text, Math.round(w / 0.75f));
        for (int i = 0; i < Math.min(lines, split.size()); i++) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            g.drawString(font, split.get(i), 0, 0, ink, false);
            g.pose().popPose();
            y += 8;
        }
        return y + 2;
    }

    /** Five numbers as a star of ink: the further out, the more. */
    private void radar(GuiGraphics g, int cx, int cy, int r, int dye) {
        g.flush();
        float most = 16f;
        for (float s : card.stats()) {
            most = Math.max(most, s * 1.05f);
        }
        float[][] rim = new float[5][];
        float[][] at = new float[5][];
        for (int i = 0; i < 5; i++) {
            float a = (-90 + 72 * i) * Mth.DEG_TO_RAD;
            rim[i] = new float[] {Mth.cos(a), Mth.sin(a)};
            float k = 0.12f + 0.88f * Mth.clamp(card.stats()[i] / most, 0f, 1f);
            at[i] = new float[] {cx + rim[i][0] * r * k, cy + rim[i][1] * r * k};
        }
        Matrix4f m = g.pose().last().pose();
        for (int ring = 3; ring >= 1; ring--) {
            float q = r * ring / 3f;
            for (int i = 0; i < 5; i++) {
                float[] p = rim[i];
                float[] n = rim[(i + 1) % 5];
                stroke(m, cx + p[0] * q, cy + p[1] * q, cx + n[0] * q, cy + n[1] * q, ring == 3 ? 0.6f : 0.35f, Desk.alpha(Desk.INK_DIM, ring == 3 ? 0.9f : 0.4f));
            }
        }
        for (float[] p : rim) {
            stroke(m, cx, cy, cx + p[0] * r, cy + p[1] * r, 0.35f, Desk.alpha(Desk.INK_DIM, 0.4f));
        }
        for (int i = 0; i < 5; i++) {
            float[] p = at[i];
            float[] n = at[(i + 1) % 5];
            triangle(m, cx, cy, n[0], n[1], p[0], p[1], Desk.alpha(dye, 0.55f));
        }
        for (int i = 0; i < 5; i++) {
            float[] p = at[i];
            float[] n = at[(i + 1) % 5];
            stroke(m, p[0], p[1], n[0], n[1], 0.9f, Theme.mix(dye, 0xFF1A0E0A, 0.45f));
        }
        for (int i = 0; i < 5; i++) {
            String name = Component.translatable("creator.noirm.stat." + STAT_SIGNS[i]).getString();
            String number = String.valueOf(Math.round(card.stats()[i]));
            float lx = cx + rim[i][0] * (r + 9);
            float ly = cy + rim[i][1] * (r + 8) - 5 + (i == 0 ? -2 : 0);
            Desk.scaled(g, font, name, lx - font.width(name) * 0.3f, ly, 0.6f, Desk.INK_FAINT, false);
            Desk.scaled(g, font, number, lx - font.width(number) * 0.375f, ly + 5.5f, 0.75f, Desk.INK, false);
        }
    }

    private static void triangle(Matrix4f m, float ax, float ay, float bx, float by, float cx, float cy, int argb) {
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        b.vertex(m, ax, ay, 0).color(argb).endVertex();
        b.vertex(m, bx, by, 0).color(argb).endVertex();
        b.vertex(m, cx, cy, 0).color(argb).endVertex();
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
    }

    private static void stroke(Matrix4f m, float ax, float ay, float bx, float by, float half, int argb) {
        float dx = bx - ax;
        float dy = by - ay;
        float d = Math.max(0.001f, Mth.sqrt(dx * dx + dy * dy));
        float nx = -dy / d * half;
        float ny = dx / d * half;
        triangle(m, ax + nx, ay + ny, bx + nx, by + ny, bx - nx, by - ny, argb);
        triangle(m, ax + nx, ay + ny, bx - nx, by - ny, ax - nx, ay - ny, argb);
    }

    // ------------------------------------------------------------ the back

    private void back(GuiGraphics g) {
        int dye = dye();
        Desk.nine(g, "card", 0, 0, W, H, 9, 1f);
        int cloth = Theme.mix(dye, 0xFF140A08, 0.35f);
        g.fill(7, 7, W - 7, H - 7, cloth);
        g.flush();
        RenderSystem.enableScissor(7 * scale, 7 * scale, (W - 14) * scale, (H - 14) * scale);
        for (int y = 7; y < H; y += 48) {
            for (int x = 7; x < W; x += 48) {
                Desk.draw(g, "waves", x, y, 48, 48, Desk.alpha(Theme.mix(dye, 0xFFFFE9C0, 0.35f), 0.75f));
            }
        }
        g.flush();
        RenderSystem.disableScissor();
        Desk.nine(g, "frame", 6, 6, W - 12, H - 12, 5, 1f);

        // the crest on its seal
        int cx = W / 2;
        Reel.rays(g, cx, 52, 118, -time * 0.10f, Desk.alpha(0xFFE9B8, 0.4f));
        Desk.draw(g, "seal_on", cx - 32, 20, 64, 64, 0xFF1C110E);
        Desk.draw(g, "seal", cx - 32, 20, 64, 64, 0xFFE9C987);
        Crests.draw(g, card.clan(), cx - 23, 29, 46, 0xFFF6E6C4);

        // what fate dealt
        int x = 17;
        int w = W - 34;
        int y = 92;
        Desk.nine(g, "card", x, y, w, H - y - 17, 9, 1f);
        x += 9;
        w -= 18;
        y += 8;
        Desk.centred(g, font, Component.translatable("run.noirm.card.subtitle").getString(), cx, y, Desk.INK, false);
        y += 11;
        Desk.draw(g, "line", x, y - 1, w, 3, 0x705A3A22);
        y += 5;
        RunCard run = card.run();
        int bottom = H - 26;
        List<RunCard.Pick> picks = run == null ? List.of() : run.picks();
        int story = card.childhood().isEmpty() ? 0 : 11 + Math.min(3, card.childhood().size()) * 15;
        for (RunCard.Pick pick : picks) {
            if (y + 9 > bottom - story - 10) {
                break;
            }
            Component label = pick.literal() ? Component.literal(pick.label()) : Component.translatable(pick.label());
            RunSettings.Tier tier = pick.tierEnum();
            int ink = pick.chance() < 0f ? Desk.INK_FAINT : WorldTableSkin.TIER_INK[tier.ordinal()];
            Desk.scaled(g, font, Component.translatable("run.noirm.card.part." + pick.category()).getString(), x, y + 1, 0.6f, Desk.INK_FAINT, false);
            Desk.scaled(g, font, Desk.fit(font, label.getString(), Math.round((w - 76) / 0.75f)), x + 40, y, 0.75f, Desk.INK, false);
            if (pick.chance() >= 0f) {
                String odds = Component.translatable("run.noirm.card.one_in", RunOdds.oneIn(pick.chance())).getString();
                Desk.scaled(g, font, odds, x + w - font.width(odds) * 0.75f, y, 0.75f, ink, false);
            }
            y += 9;
        }
        if (run != null) {
            y += 1;
            Component spent = run.childOfFate() ? Component.translatable("run.noirm.card.child_of_fate") : Component.translatable("run.noirm.card.rerolls", run.rerollsUsed(), run.rerollsGiven());
            Desk.scaled(g, font, spent.getString(), x, y, 0.75f, run.childOfFate() ? Desk.GOLD_INK : Desk.INK_FAINT, false);
        }
        // the child they were
        if (story > 0) {
            y = bottom - story;
            Desk.draw(g, "line", x, y - 1, w, 3, 0x705A3A22);
            y += 5;
            for (String answer : card.childhood().subList(0, Math.min(3, card.childhood().size()))) {
                String[] at = answer.split("/", 2);
                Component line = Component.translatable("childhood.noirm." + at[0] + "." + (at.length < 2 ? "" : at[1]) + ".then");
                var split = font.split(line, Math.round(w / 0.6f));
                for (int i = 0; i < Math.min(2, split.size()); i++) {
                    g.pose().pushPose();
                    g.pose().translate(x, y, 0);
                    g.pose().scale(0.6f, 0.6f, 1f);
                    g.drawString(font, split.get(i), 0, 0, Desk.INK_DIM, false);
                    g.pose().popPose();
                    y += 7;
                }
                y += 2;
            }
        }
    }
}
