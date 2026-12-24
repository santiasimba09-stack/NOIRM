package com.noirm.client.rinnegan;

import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.Theme;
import com.noirm.network.NoirmNetwork;
import com.noirm.rinnegan.DoorPlaces;
import com.noirm.rinnegan.RinneDoors;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The ring of places: crouch, hold the second key, point at one, let go, and a door to it opens. Six round windows, each with
 * the place painted in it: the world below, the End, home, and three the eye keeps because it was told to.
 */
public final class DoorWheel extends Screen implements NoirmStyled {
    private static final int VIOLET = 0xFFCDBEFF;
    private static RinnePackets.Doors doors = new RinnePackets.Doors(List.of(), -1, 0, 1, 0, true);
    private static final List<DoorPicture> PICTURES = new ArrayList<>();
    private static long saidAt;

    private final long born = Anim.now();
    private final HoverTracker hover = new HoverTracker();
    private int picked = -1, sounded = -1;
    private static boolean comes = true;
    private float leaves;
    private final net.minecraft.client.KeyMapping key = PathWheel.shown(3);

    public DoorWheel() {
        super(Component.translatable("screen.noirm.door_wheel"));
        NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.ASK, 0));
    }

    // ---------------------------------------------------------------- what the server tells

    public static void accept(RinnePackets.Doors next) {
        doors = next;
        saidAt = now();
        comes = next.comes();
        PICTURES.clear();
        next.places().forEach(place -> PICTURES.add(new DoorPicture(place)));
    }

    private static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    /** Ticks until the eye can open the next one. */
    static int restTicks() {
        return (int) Math.max(0, doors.rest() - (now() - saidAt));
    }

    /** What is left of that rest, 1 just used to 0 ready. */
    static float rest() {
        return Mth.clamp(restTicks() / (float) Math.max(1, doors.restFor()), 0f, 1f);
    }

    /** Has one been opened before, that a bare press can open again? */
    static boolean again() {
        return doors.last() >= 0;
    }

    // ---------------------------------------------------------------- drawn

    private float ring() {
        return Math.min(Math.min(width * 0.27f, height * 0.285f), 138);
    }

    private float cx() {
        return width / 2f;
    }

    private float cy() {
        return height * 0.425f;
    }

    private static float angle(int i) {
        return -Mth.HALF_PI + i * Mth.PI / 3;
    }

    private void point(double mx, double my) {
        float dx = (float) mx - cx(), dy = (float) my - cy(), d = Mth.sqrt(dx * dx + dy * dy);
        picked = d < ring() * 0.30f || doors.places().isEmpty() ? -1 : (int) Math.floor(((float) Mth.atan2(dy, dx) + Mth.HALF_PI + Mth.PI / 6 + Mth.TWO_PI) % Mth.TWO_PI / (Mth.PI / 3)) % 6;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        com.noirm.time.TimeFlow.set(0.5f);
        point(mx, my);
        if (picked != sounded) {
            sounded = picked;
            if (picked >= 0) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.RINNE_DROP.get(), 0.85f + picked * 0.06f, 0.5f));
            }
        }
        float t = Anim.clamp01((Anim.now() - born) / 300f), come = Anim.easeOutCubic(t), time = (Anim.now() % 1000000) / 1000f;
        float cx = cx(), cy = cy(), r = ring();
        g.fill(0, 0, width, height, Theme.alpha(0xFF05030A, 0.52f * come));
        IrisArt.halo(g, cx, cy, 0, r * 1.9f, 0x50100A20, 0x00100A20, come);
        // the water they lie in: rings from the middle that never stop
        for (int i = 0; i < 6; i++) {
            float at = Mth.frac(i / 6f + time * 0.045f);
            RinneArt.ring(g, cx, cy, r * (0.30f + 1.35f * at), 0.8f, i, time * 0.03f * (i % 2 == 0 ? 1 : -1), VIOLET, come * 0.30f * Mth.sin(at * Mth.PI));
        }
        List<DoorPlaces.Place> places = doors.places();
        for (int i = 0; i < places.size() && i < PICTURES.size(); i++) {
            if (i != picked) {
                window(g, i, cx, cy, r, come, time, mx);
            }
        }
        if (picked >= 0 && picked < PICTURES.size()) {
            window(g, picked, cx, cy, r, come, time, mx);
        }
        middle(g, cx, cy, r, time, come);
        below(g, come);
        crew(g, come);
    }

    /** Those who follow you, as small lights: beside the door's own eye when they come along, left outside when they wait. */
    private void crew(GuiGraphics g, float come) {
        int many = Math.min(8, doors.crew());
        if (many <= 0) {
            return;
        }
        leaves += Mth.clamp((comes ? 0f : 1f) - leaves, -0.12f, 0.12f);
        Component text = Component.translatable(comes ? "screen.noirm.door_wheel.crew.comes" : "screen.noirm.door_wheel.crew.waits", doors.crew());
        int y = Math.round(cy() - ring() * 1.56f), w = font.width(text);
        IrisArt.plate(g, Math.round(cx() - w / 2f) - 10, y - 5, w + 20, 18, VIOLET, come * 0.9f);
        text(g, text, y, Theme.alpha(comes ? 0xFFFFFFFF : 0xFF9C90BC, come));
        for (int i = 0; i < many; i++) {
            float a = Mth.HALF_PI + (i - (many - 1) / 2f) * 0.24f, d = ring() * Mth.lerp(leaves, 0.36f, 1.47f);
            float x = cx() + Mth.cos(a) * d, z = cy() - Mth.sin(a) * d;
            IrisArt.halo(g, x, z, 0, 5.5f, Theme.alpha(VIOLET, 0.55f * (1 - 0.6f * leaves)), VIOLET & 0xFFFFFF, come);
            IrisArt.halo(g, x, z, 0, 2f, 0xFFFFFFFF, VIOLET, come * (1 - 0.5f * leaves));
        }
    }

    private void window(GuiGraphics g, int i, float cx, float cy, float ring, float come, float time, int mx) {
        DoorPlaces.Place place = doors.places().get(i);
        float h = hover.get(i, picked == i), a = angle(i) + (1 - come) * 0.7f, d = ring * (0.45f + 0.55f * come);
        float x = cx + Mth.cos(a) * d, y = cy + Mth.sin(a) * d, r = ring * (0.385f + 0.055f * h) * (0.6f + 0.4f * come) * (1 + 0.006f * Mth.sin(time * 1.6f + i * 2));
        boolean kept = place.kind() == DoorPlaces.Kind.KEPT;
        IrisArt.halo(g, x, y, r, r * (1.20f + 0.14f * h), Theme.alpha(VIOLET, 0.16f + 0.34f * h), VIOLET & 0xFFFFFF, come);
        IrisArt.halo(g, x, y, 0, r + 1.5f, 0xFF090611, 0xFF090611, come);
        if (place.known()) {
            PICTURES.get(i).draw(g, x, y, r, h, h * 1.2f + (mx - cx) / Math.max(1f, ring) * 0.35f, time + i * 3, 0.42f * (1 - h) + (restTicks() > 0 ? 0.25f : 0f), come);
        } else {
            for (int k = 1; k < 4; k++) {
                RinneArt.ring(g, x, y, r * k * 0.25f, 0.6f, k + i, time * 0.05f * k, VIOLET, come * (0.12f + 0.25f * h));
            }
            Component mark = Component.literal(kept ? "+" : "?");
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(2, 2, 1);
            g.drawString(font, mark, Math.round(-font.width(mark) / 2f), -4, Theme.alpha(Theme.mix(0xFF6E6390, 0xFFFFFFFF, h), come), false);
            g.pose().popPose();
        }
        // the water's edge: it shivers when it is looked at
        for (int k = 0; k < 2 + Math.round(h); k++) {
            RinneArt.ring(g, x, y, r * (1.005f + 0.085f * k) + h * 0.9f * Mth.sin(time * 9 + k * 2), 0.9f - 0.2f * k, i * 3 + k, time * 0.12f * (k % 2 == 0 ? 1 : -1),
                    k == 0 ? Theme.mix(VIOLET, 0xFFFFFFFF, 0.3f + 0.7f * h) : VIOLET, come * (0.85f - 0.3f * k));
        }
        if (doors.last() == i) { // where the last one led: a bare press opens it again
            IrisArt.halo(g, x, y - r * 1.005f, 0, 2.6f, 0xFFFFFFFF, VIOLET, come);
        }
    }

    private void middle(GuiGraphics g, float cx, float cy, float r, float time, float come) {
        RinneArt.eye(g, cx, cy, r * 0.25f, 5f, 1f, time * (picked >= 0 ? 0.5f : 0.2f), ClientRinne.path(), time, come);
        float rest = rest();
        if (rest > 0) {
            IrisArt.wedge(g, cx, cy, r * 0.285f, r * 0.305f, -Mth.HALF_PI, -Mth.HALF_PI + Mth.TWO_PI * (1 - rest), VIOLET, VIOLET, come);
        }
    }

    /** What the place is called, where it lies, and what letting go would do. */
    private void below(GuiGraphics g, float come) {
        int y = Math.round(cy() + ring() * 1.52f);
        Component title, line, more = null;
        if (picked < 0 || picked >= doors.places().size()) {
            title = Component.translatable("screen.noirm.door_wheel");
            line = Component.translatable("screen.noirm.door_wheel.hint", key.getTranslatedKeyMessage());
        } else {
            DoorPlaces.Place place = doors.places().get(picked);
            title = RinneDoors.name(place);
            boolean kept = place.kind() == DoorPlaces.Kind.KEPT;
            if (!place.known()) {
                line = Component.translatable(kept ? "screen.noirm.door_wheel.keep" : "screen.noirm.door_wheel.unseen");
            } else {
                Minecraft mc = Minecraft.getInstance();
                boolean here = mc.level != null && mc.level.dimension() == place.level();
                line = here ? Component.translatable("screen.noirm.door_wheel.far", Math.round(Math.sqrt(place.at().distSqr(mc.player.blockPosition()))))
                        : Component.translatable("screen.noirm.door_wheel.other_world");
                int left = restTicks();
                if (left > 0 && !mc.player.getAbilities().instabuild) {
                    more = Component.translatable("message.noirm.rinnegan.rests", Mth.ceil(left / 20f));
                } else if (kept) {
                    more = Component.translatable("screen.noirm.door_wheel.forget");
                }
            }
        }
        int w = Math.max(font.width(title), Math.max(font.width(line), more == null ? 0 : font.width(more)));
        IrisArt.plate(g, Math.round(cx() - w / 2f) - 10, y - 6, w + 20, more == null ? 32 : 43, VIOLET, come);
        text(g, title, y, Theme.alpha(0xFFFFFFFF, come));
        text(g, line, y + 12, Theme.alpha(0xFFCFC4E6, come));
        if (more != null) {
            text(g, more, y + 23, Theme.alpha(0xFF9C90BC, come));
        }
    }

    private void text(GuiGraphics g, Component text, int y, int color) {
        g.drawString(font, text, Math.round(cx() - font.width(text) / 2f), y, color, true);
    }

    // ---------------------------------------------------------------- picking

    private void choose() {
        if (picked >= 0) {
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.DOOR, picked));
        }
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_X && !PathWheel.SECOND.matches(keyCode, scanCode) || keyCode == GLFW.GLFW_KEY_DELETE) {
            if (picked >= 3 && picked < doors.places().size() && doors.places().get(picked).known()) {
                NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.FORGET, picked));
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.RINNE_DROP.get(), 0.6f, 0.7f));
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (key.matches(keyCode, scanCode) || PathWheel.SECOND.matches(keyCode, scanCode)) {
            choose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (key.matchesMouse(button) || PathWheel.SECOND.matchesMouse(button)) {
            choose();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        point(mx, my);
        if (button == 1 && doors.crew() > 0 && !key.matchesMouse(1)) {
            comes = !comes;
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.CREW, comes ? 1 : 0));
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.RINNE_DROP.get(), comes ? 1.1f : 0.7f, 0.7f));
            return true;
        }
        choose();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
