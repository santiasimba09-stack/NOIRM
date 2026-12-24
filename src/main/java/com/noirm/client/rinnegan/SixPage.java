package com.noirm.client.rinnegan;

import com.noirm.bounty.NinjaClass;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.entity.SparringNinja;
import com.noirm.network.NoirmNetwork;
import com.noirm.registry.NoirmEntities;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneScreens;
import com.noirm.rinnegan.RinneSix;
import com.noirm.rinnegan.Rinnegan;
import com.noirm.rinnegan.WheelDead;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who stands up when you call the six. Round the eye their six places, each a path; beside it everybody you have beaten, as they were. Click a place,
 * then somebody: that is who stands there from now on. A place nobody was given is taken by whoever is best.
 */
public final class SixPage implements RinnePage {
    private static final int CELL_W = 42, CELL_H = 50;
    private static final List<RinneScreens.Face> FACES = new ArrayList<>();
    private static final UUID[] PLACES = new UUID[RinneSix.COUNT];
    private static final Map<UUID, LivingEntity> BODIES = new HashMap<>();
    private static int[] deeds = new int[0];

    static {
        java.util.Arrays.fill(PLACES, RinneSix.NOBODY);
    }

    private int chosen, scroll;

    // ---------------------------------------------------------------- what the server said

    public static void roster(RinneScreens.Roster roster) {
        if (roster.first()) {
            FACES.clear();
        }
        FACES.addAll(roster.faces());
        for (int i = 0; i < PLACES.length && i < roster.places().size(); i++) {
            PLACES[i] = roster.places().get(i);
        }
        deeds = roster.deeds();
        DeedPage.named(roster);
    }

    static int[] deeds() {
        return deeds;
    }

    static void forget() {
        BODIES.clear();
    }

    /** Somebody as they were, standing still, only for the eye; null: that can't be drawn. */
    private static LivingEntity body(RinneScreens.Face face) {
        if (face == null || BODIES.containsKey(face.id())) {
            return face == null ? null : BODIES.get(face.id());
        }
        Minecraft mc = Minecraft.getInstance();
        LivingEntity made = null;
        try {
            SparringNinja ninja = NoirmEntities.SPARRING_NINJA.get().create(mc.level);
            if (ninja != null) {
                CompoundTag tag = face.body().copy();
                ninja.load(tag);
                ninja.setHealth(ninja.getMaxHealth());
                ninja.setCustomNameVisible(false);
                ninja.setPose(net.minecraft.world.entity.Pose.STANDING);
                made = ninja;
            }
        } catch (RuntimeException broken) {
            com.noirm.Noirm.LOGGER.debug("nobody to draw for {}", face.name(), broken);
        }
        BODIES.put(face.id(), made);
        return made;
    }

    private static RinneScreens.Face face(UUID id) {
        for (RinneScreens.Face face : FACES) {
            if (face.id().equals(id)) {
                return face;
            }
        }
        return null;
    }

    /** Who will really stand on each path, as {@link RinneSix} picks them. */
    private static RinneScreens.Face[] standing() {
        RinneScreens.Face[] out = new RinneScreens.Face[RinneSix.COUNT];
        List<RinneScreens.Face> left = new ArrayList<>(FACES);
        for (int i = 0; i < out.length; i++) {
            out[i] = face(PLACES[i]);
            left.remove(out[i]);
        }
        for (int i = 0; i < out.length && !left.isEmpty(); i++) {
            if (out[i] == null) {
                out[i] = left.remove(0);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- the page

    @Override
    public void render(RinneScreen s, GuiGraphics g, int x, int y, int w, int h, int mx, int my, float time) {
        Font font = s.font();
        RinneScreens.Face[] standing = standing();
        float r = Math.min(h * 0.5f - 12, w * 0.235f), cx = x + r + 14, cy = y + h * 0.5f - 8, ring = r * 0.68f, win = r * 0.325f;
        IrisArt.halo(g, cx, cy, 0, r * 1.25f, 0x46FFB070 & 0x46FFFFFF, 0x00B9A4FF, 0.5f);
        for (int i = 0; i < 3; i++) {
            RinneArt.ring(g, cx, cy, ring * (0.46f + 0.54f * i), 0.8f, i, time * 0.03f * (i % 2 == 0 ? 1 : -1), 0xFF7B6AB4, 0.6f);
        }
        RinneArt.eye(g, cx, cy, ring * 0.38f, 5f, 0f, time * 0.2f, RinnePath.byId(chosen), time, 1f);
        int over = -1;
        for (int i = 0; i < RinneSix.COUNT; i++) {
            float a = -Mth.HALF_PI + i * Mth.PI / 3, px = cx + Mth.cos(a) * ring, py = cy + Mth.sin(a) * ring;
            int id = i, half = Math.round(win);
            boolean on = chosen == i, inside = Mth.square(mx - px) + Mth.square(my - py) < win * win;
            over = inside ? i : over;
            float hv = s.hover.get(HoverTracker.key(3, i), inside);
            place(g, font, standing[i], RinnePath.byId(i), px, py, win * (1 + 0.05f * hv), on, hv, !PLACES[i].equals(RinneSix.NOBODY), time + i);
            s.hits.add(new RinneScreen.Hit(Math.round(px) - half, Math.round(py) - half, half * 2, half * 2, () -> chosen = id, () -> choose(id, RinneSix.NOBODY), null));
        }
        int rx = Math.round(cx + r + 14), rw = x + w - rx;
        RinnePath path = RinnePath.byId(over >= 0 ? over : chosen);
        int tint = Theme.mix(0xFF000000 | path.color(), 0xFFFFFFFF, 0.3f), ty = y + 2;
        Signs.draw(g, Signs.of(path), rx + 7, ty + 5, 15, tint, 1f);
        g.drawString(font, Component.translatable("path.noirm." + path.key()), rx + 18, ty + 1, tint, false);
        ty = RinneScreen.small(g, font, Component.translatable("screen.noirm.six_wheel." + path.key()), rx, ty + 14, rw, ty + 34, 0xFFB9AED2) + 3;
        int foot = 20, gridH = y + h - foot - ty - 4;
        if (FACES.isEmpty()) {
            RinneScreen.plate(g, rx, ty, rw, gridH, RinneScreen.TINT, 0);
            Ui.wrap(g, font, Component.translatable("screen.noirm.rinne.six.nobody"), rx + 8, ty + 8, rw - 16, ty + gridH - 6, 0xFFF0EAFB);
            RinneScreen.small(g, font, Component.translatable("screen.noirm.rinne.six.how"), rx + 8, ty + 22, rw - 16, ty + gridH - 6, 0xFFB9AED2);
        } else {
            faces(s, g, font, rx, ty, rw, gridH, mx, my, standing, time);
        }
        int by = y + h - foot, bw = (rw - 6) / 2;
        boolean up = SixWheel.any();
        s.button(g, 1, rx, by, bw, 16, Component.translatable(up ? "screen.noirm.rinne.six.down" : "screen.noirm.rinne.six.up"), RinnePath.OUTER.color(), !FACES.isEmpty() && ClientRinne.open(), mx, my,
                () -> call(s, up), Component.translatable(ClientRinne.open() ? "screen.noirm.rinne.six.up.tip" : "screen.noirm.rinne.six.closed"));
        s.button(g, 2, rx + bw + 6, by, rw - bw - 6, 16, Component.translatable("screen.noirm.rinne.six.best"), RinneScreen.TINT, java.util.Arrays.stream(PLACES).anyMatch(p -> !p.equals(RinneSix.NOBODY)), mx, my, () -> {
            for (int i = 0; i < PLACES.length; i++) {
                choose(i, RinneSix.NOBODY);
            }
        }, Component.translatable("screen.noirm.rinne.six.best.tip"));
    }

    private void call(RinneScreen s, boolean up) {
        if (ClientRinne.path() != RinnePath.OUTER) {
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.TURN, RinnePath.OUTER.ordinal()));
        }
        NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.SIX, up ? -2 : 0));
        if (!up) {
            s.onClose(); // so that you see them get up
        }
    }

    private static void choose(int path, UUID who) {
        if (!PLACES[path].equals(who)) {
            NoirmNetwork.sendToServer(new RinneScreens.Choose(path, who));
        }
    }

    private void place(GuiGraphics g, Font font, RinneScreens.Face face, RinnePath path, float x, float y, float r, boolean on, float hv, boolean set, float time) {
        int tint = 0xFF000000 | path.color();
        float lit = Math.max(on ? 0.8f : 0, hv);
        IrisArt.halo(g, x, y, r, r * 1.28f, Theme.alpha(tint, 0.18f + 0.45f * lit), tint & 0xFFFFFF, 1f);
        IrisArt.halo(g, x, y, 0, r, Theme.mix(0xFF1A1330, tint, 0.16f), 0xFF07050D, 1f);
        LivingEntity body = body(face);
        if (body != null) {
            float was = body instanceof SparringNinja ninja ? ninja.mangekyoLook() : 0;
            if (body instanceof SparringNinja ninja) {
                ninja.setMangekyoLook(Rinnegan.look(2, path) | RinneSix.DRIVEN);
            }
            portrait(g, body, x, y, r * 0.72f, r * 1.32f, 0.25f * Mth.sin(time * 0.6f), r * 0.86f);
            if (body instanceof SparringNinja ninja) {
                ninja.setMangekyoLook((int) was);
            }
        } else {
            Signs.draw(g, Signs.of(path), x, y, r * 1.1f, Theme.mix(tint, 0xFF2A2436, 0.55f), 0.8f);
        }
        RinneArt.ring(g, x, y, r * 1.01f, on ? 1.5f : 0.9f, path.ordinal() * 3, time * 0.1f, Theme.mix(tint, 0xFFFFFFFF, 0.25f + 0.6f * lit), 1f);
        if (on) {
            RinneArt.ring(g, x, y, r * 1.10f + 0.6f * Mth.sin(time * 4), 0.7f, path.ordinal() * 3 + 1, -time * 0.1f, tint, 0.7f);
        }
        IrisArt.halo(g, x - r * 0.74f, y - r * 0.74f, 0, 7.5f, 0xF0120C22, 0xF0120C22, 1f);
        Signs.draw(g, Signs.of(path), x - r * 0.74f, y - r * 0.74f, 11, Theme.mix(tint, 0xFFFFFFFF, 0.5f), 1f);
        float s = Ui.smallScale();
        String name = face == null ? "–" : Ui.fit(font, face.name(), Math.round(r * 2.5f / s));
        Ui.small(g, font, Component.literal(name), Math.round(x - font.width(name) * s / 2), Math.round(y + r * 1.02f), s, set ? 0xFFFFFFFF : 0xFFA79CC0);
    }

    private void faces(RinneScreen s, GuiGraphics g, Font font, int x, int y, int w, int h, int mx, int my, RinneScreens.Face[] standing, float time) {
        int cols = Math.max(1, (w - 6) / CELL_W), cw = (w - 6) / cols, rows = Math.max(1, h / CELL_H), all = Mth.positiveCeilDiv(FACES.size(), cols), ch = h / rows;
        scroll = Mth.clamp(scroll, 0, Math.max(0, all - rows));
        float small = Ui.smallScale();
        for (int k = 0; k < rows * cols && scroll * cols + k < FACES.size(); k++) {
            RinneScreens.Face face = FACES.get(scroll * cols + k);
            int px = x + k % cols * cw, py = y + k / cols * ch, on = -1;
            for (int i = 0; i < standing.length; i++) {
                on = standing[i] == face ? i : on;
            }
            int tint = on >= 0 ? 0xFF000000 | RinnePath.byId(on).color() : 0xFF9A8CC8;
            float hv = s.hover.get(HoverTracker.key(4, k), mx, my, px, py, cw - 2, ch - 2);
            RinneScreen.plate(g, px, py, cw - 2, ch - 2, tint, on >= 0 ? 0.5f + 0.5f * hv : hv);
            LivingEntity body = body(face);
            if (body != null) {
                g.flush();
                g.enableScissor(px + 1, py + 1, px + cw - 3, py + ch - 11);
                portrait(g, body, px + (cw - 2) / 2f, py + (ch - 12) / 2f + 1, 0, (ch - 12) * 0.92f, 0.3f * Mth.sin(time * 0.5f + k), 0);
                g.flush();
                g.disableScissor();
            }
            if (face.body().contains(WheelDead.CLASS)) {
                int code = face.body().getInt(WheelDead.CLASS);
                g.drawString(font, NinjaClass.letter(code), px + 3, py + 2, Theme.mix(0xFF000000 | NinjaClass.color(code), 0xFFFFFFFF, 0.2f), true);
            }
            if (on >= 0) {
                Signs.draw(g, Signs.of(RinnePath.byId(on)), px + cw - 10, py + 7, 11, Theme.mix(tint, 0xFFFFFFFF, 0.4f), 1f);
            }
            String name = Ui.fit(font, face.name(), Math.round((cw - 6) / small));
            Ui.small(g, font, Component.literal(name), Math.round(px + (cw - 2) / 2f - font.width(name) * small / 2), py + ch - 11, small, Theme.mix(0xFFC6BCDC, 0xFFFFFFFF, hv));
            s.hits.add(new RinneScreen.Hit(px, py, cw - 2, ch - 2, () -> {
                choose(chosen, face.id());
                chosen = (chosen + 1) % RinneSix.COUNT;
            }, null, about(face)));
        }
        Ui.scrollbar(g, x + w - 3, y, rows * ch - 2, scroll, rows, all, 0xFF8A7CB4);
    }

    private static Component about(RinneScreens.Face face) {
        var out = Component.literal(face.name());
        if (face.body().contains(WheelDead.CLASS)) {
            out.append("\n").append(Component.translatable("screen.noirm.rinne.six.class", NinjaClass.letter(face.body().getInt(WheelDead.CLASS))));
        }
        if (face.body().contains(WheelDead.CLAN)) {
            out.append("\n").append(Component.translatable("screen.noirm.rinne.six.clan", face.body().getString(WheelDead.CLAN)));
        }
        out.append("\n").append(Component.translatable("screen.noirm.rinne.six.day", face.day() + 1));
        return out;
    }

    /** {@code body} from the chest up inside a window {@code half} wide each way (0: whoever calls has cut one out); {@code tall}: pixels from the feet to the crown at 1.8 blocks. */
    static void portrait(GuiGraphics g, LivingEntity body, float x, float y, float half, float tall, float turn, float below) {
        int scale = Math.round(tall / 1.25f / Math.max(1f, body.getBbHeight() / 1.8f));
        g.flush();
        if (half > 0) {
            g.enableScissor(Math.round(x - half), Math.round(y - half * 1.1f), Math.round(x + half), Math.round(y + below));
        }
        body.yBodyRot = body.yBodyRotO = 180 + turn * 40;
        body.setYRot(180 + turn * 55);
        body.setXRot(0);
        body.yHeadRot = body.yHeadRotO = body.getYRot();
        com.noirm.client.anim.HumanoidAnimator.portrait(body, () -> InventoryScreen.renderEntityInInventory(g, Math.round(x), Math.round(y + scale * 1.55f * body.getBbHeight() / 1.8f), scale, new Quaternionf().rotateZ(Mth.PI), null, body));
        g.flush();
        if (half > 0) {
            g.disableScissor();
        }
    }

    @Override
    public void scroll(double mx, double my, double delta) {
        scroll -= (int) Math.signum(delta);
    }
}
