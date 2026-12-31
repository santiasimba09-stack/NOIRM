package com.noirm.client.workout;

import com.noirm.client.Faces;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Skin;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.UiSounds;
import com.noirm.network.NoirmNetwork;
import com.noirm.workout.ArmWrestle;
import com.noirm.workout.GymPackets;
import com.noirm.workout.GymWish;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Arm wrestling, seen from the side: first the bet, then the ring that closes on every beat, and a line that shows whose hand is going down. */
public final class ArmScreen extends Screen {
    private static final int INK = 0xFFF1EADB, GOLD = 0xFFFFC94A, BLOOD = 0xFFC23A2C;
    private final int foe;
    private final String looks;
    private boolean on;
    private float tilt, tiltShown, push;
    private int beat = ArmWrestle.BEAT;
    private boolean surge, struck;
    /** Ticks into this beat. */
    private float at;
    private int over = -1, age, said;
    private float quality;
    private long markAt;
    private CameraType before;
    private float yaw;

    private ArmScreen(int foe, String looks) {
        super(Component.translatable("exercise.noirm.arm_wrestle"));
        this.foe = foe;
        this.looks = looks;
    }

    public static void receive(GymPackets.Arm p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        // everybody sees both arms move
        GymView.Shown a = GymView.byId(p.who()), b = GymView.byId(p.foe());
        if (a != null && b != null) {
            a.to = 0.5f + p.tilt() * 0.5f;
            b.to = 0.5f - p.tilt() * 0.5f;
            a.effort = b.effort = p.surge() ? 1f : 0.55f;
        }
        if (p.who() == -1) {
            mc.setScreen(new ArmScreen(p.foe(), p.word()));
            return;
        }
        if (p.who() != mc.player.getId() || !(mc.screen instanceof ArmScreen s)) {
            return;
        }
        if (p.word().equals("on")) {
            s.go(p);
        } else {
            s.on = false;
            s.tilt = p.tilt();
            s.leave();
        }
    }

    private void go(GymPackets.Arm p) {
        if (!on) {
            on = true;
            before = minecraft.options.getCameraType();
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            yaw = minecraft.player.getYRot();
            minecraft.player.setYRot(yaw + 78f);
            minecraft.player.yRotO = yaw + 78f;
            minecraft.player.setXRot(14f);
            at = 0;
        }
        tilt = p.tilt();
        if (surge != p.surge()) {
            at = 0;
            struck = false;
            Faces.say(foe, com.noirm.creator.FacePaint.Mouth.TALK, 40);
        }
        surge = p.surge();
        beat = Math.max(4, p.beat());
    }

    private void leave() {
        if (before != null) {
            minecraft.options.setCameraType(before);
            before = null;
            minecraft.player.setYRot(yaw);
            minecraft.player.yRotO = yaw;
            minecraft.player.setXRot(0f);
        }
        minecraft.setScreen(null);
    }

    @Override
    public void onClose() {
        NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.PUSH, -1, ""));
        leave();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        age++;
        if (!on) {
            return;
        }
        tiltShown = Mth.lerp(0.35f, tiltShown, tilt);
        push *= 0.75f;
        at += 1f;
        if (at >= beat) {
            at -= beat;
            struck = said == 1;
            said = 0;
            minecraft.player.playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), surge ? 0.7f : 0.45f, surge ? 1.1f : 0.8f);
        }
    }

    private void hit() {
        if (!on || struck || said == 1) {
            return;
        }
        float off = Math.min(at, beat - at); // the ring closes on the drum
        quality = Mth.clamp(1f - (off - 0.8f) / (beat * 0.42f), 0f, 1f);
        if (at > beat / 2f) {
            said = 1; // a little early: it counts for the coming beat
        } else {
            struck = true;
        }
        markAt = System.currentTimeMillis();
        push = 1f;
        minecraft.player.playSound(quality > 0.9f ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK, 0.5f, 0.7f + 0.3f * quality);
        NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.PUSH, Math.round(quality * 1000f), ""));
    }

    private void bet(int i) {
        UiSounds.click();
        NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.PUSH, -10 - i, ""));
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (on) {
            hit();
        } else if (over >= 0) {
            bet(over);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (on && minecraft.options.keyJump.matches(key, scan)) {
            hit();
            return true;
        }
        if (on && minecraft.options.keyShift.matches(key, scan)) {
            onClose();
            return true;
        }
        if (!on && key >= 49 && key < 49 + ArmWrestle.BETS.length) {
            bet(key - 49);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private Component name() {
        Entity e = minecraft.level == null ? null : minecraft.level.getEntity(foe);
        return e == null ? Component.literal("?") : e.getDisplayName();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int cx = width / 2;
        if (!on) {
            offer(g, cx, mouseX, mouseY, Mth.clamp((age + partial) / 6f, 0f, 1f));
            return;
        }
        float cy = height * 0.3f, r = 27f, t = (at + partial) / beat, since = (System.currentTimeMillis() - markAt) / 1000f;
        float flash = Mth.clamp(1f - since / 0.3f, 0f, 1f);
        int color = quality >= 0.9f ? GOLD : quality >= 0.35f ? INK : BLOOD;
        GymHud.ring(g, cx + 1.5f, cy + 1.5f, r, 0, 0xFF120D0B, 0.75f);
        GymHud.ring(g, cx, cy, r * (1f + 0.18f * push), 0, Theme.mix(surge ? BLOOD : INK, color, flash), 1f);
        if (!struck && said == 0) {
            float near = 1f - Mth.clamp(t, 0f, 1f);
            GymHud.ring(g, cx, cy, r * (1f + 1.3f * near), 1, near < 0.15f ? GOLD : surge ? BLOOD : INK, 0.35f + 0.65f * (1f - near));
        }
        // whose hand goes down: a stroke of ink with a knot in it
        int w = Math.min(230, width - 60), y = height - 62;
        Skin.stroke(g, cx - w / 2 - 5, y - 2, w + 10, 8, 0xFF120D0B, 0.75f);
        g.fill(cx - w / 2, y, cx + w / 2, y + 3, 0xFF4A3D36);
        int x = cx + Math.round(tiltShown * w / 2f);
        g.fill(Math.min(cx, x), y, Math.max(cx, x), y + 3, tiltShown > 0 ? GOLD : BLOOD);
        g.fill(cx, y - 3, cx + 1, y + 6, Theme.alpha(INK, 0.6f));
        g.fill(x - 2, y - 5, x + 2, y + 8, 0xFF120D0B);
        g.fill(x - 1, y - 4, x + 1, y + 7, INK);
        HudKit.text(g, font, name(), cx - w / 2, y - 15, BLOOD, 1f);
        Component you = Component.translatable("hud.noirm.arm.you");
        HudKit.text(g, font, you, cx + w / 2 - font.width(you), y - 15, GOLD, 1f);
        Component how = Component.translatable(surge ? "hud.noirm.arm.surge" : "hud.noirm.arm.how");
        if (surge || age < 200) {
            HudKit.text(g, font, how, cx - font.width(how) / 2, y + 14, surge ? BLOOD : Theme.TEXT, 1f);
        }
    }

    private void offer(GuiGraphics g, int cx, int mouseX, int mouseY, float in) {
        int y = height / 2 - 38;
        g.fill(0, 0, width, height, Theme.alpha(0xFF0A0706, 0.35f * in));
        GymHud.sweep(g, cx, y + 36, 300, 128, in * 0.25f + (age > 6 ? 1f : 0f), 0.9f * in);
        Component line = Component.translatable("hud.noirm.arm.offer", name());
        HudKit.text(g, font, line, cx - font.width(line) / 2, y, Theme.TEXT, in);
        Component l = Component.translatable("hud.noirm.arm.looks." + looks);
        HudKit.text(g, font, l, cx - font.width(l) / 2, y + 12, looks.equals("famous") ? GOLD : Theme.TEXT_DIM, in);
        over = -1;
        int n = ArmWrestle.BETS.length, each = 58, x0 = cx - n * each / 2;
        for (int i = 0; i < n; i++) {
            int x = x0 + i * each;
            boolean h = mouseX >= x + 2 && mouseX < x + each - 2 && mouseY >= y + 32 && mouseY < y + 54;
            over = h ? i : over;
            Component c = i == 0 ? Component.translatable("hud.noirm.arm.nothing") : com.noirm.economy.Ryo.text(ArmWrestle.BETS[i]);
            Skin.stroke(g, x + 4, y + 50, each - 8, h ? 4 : 2, h ? GOLD : INK, (h ? 1f : 0.4f) * in);
            HudKit.text(g, font, c, x + each / 2 - font.width(c) / 2, y + 38, h ? GOLD : Theme.TEXT, in);
        }
        Component bet = Component.translatable("hud.noirm.arm.bet");
        HudKit.text(g, font, bet, cx - font.width(bet) / 2, y + 62, Theme.TEXT_FAINT, in);
    }
}
