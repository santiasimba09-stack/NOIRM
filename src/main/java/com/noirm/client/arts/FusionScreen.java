package com.noirm.client.arts;

import com.noirm.arts.ArtsSync;
import com.noirm.arts.FusionTrial;
import com.noirm.clan.Nature;
import com.noirm.client.ArtsScreens;
import com.noirm.client.ClientShinobiData;
import com.noirm.client.ink.InkOrbs;
import com.noirm.client.ink.InkStage;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.Skin;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.network.NoirmNetwork;
import com.noirm.workshop.WorkshopPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Fusing two natures by hand: you sit, the natures hang over you, and each stage is a little game of skill ({@link Game}). The server only hears that one
 * began and how well it went ({@link FusionTrial#play}, {@link FusionTrial#score}).
 */
public class FusionScreen extends Screen implements NoirmStyled {
    /** Where it all happens, over your head. */
    private static final Vec3 MIDDLE = new Vec3(0, 2.75, 0);

    private final Nature nature;
    private final InkStage stage = new InkStage();
    private final HoverTracker hover = new HoverTracker();
    private long before = System.nanoTime(), opened = Anim.now(), ended;
    private Game game;
    private float last = -1, gained;
    private float barAt = -1;
    private boolean asked;
    private int[] button = new int[4];
    private boolean canPlay;

    FusionScreen(Nature nature) {
        super(Component.translatable("screen.noirm.fusion", Component.translatable(nature.translationKey())));
        this.nature = nature;
    }

    @Override
    protected void init() {
        stage.alone("meditate", new Vec3(0, 2.3, 0), 7.4f, 1);
        stage.more = this::bodies;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private ArtsSync arts() {
        return ArtsScreens.arts();
    }

    private boolean running() {
        return arts().trialNature() == nature.ordinal();
    }

    private FusionTrial.Stage now() {
        List<FusionTrial.Stage> stages = FusionTrial.stages(nature);
        return stages.get(running() ? Math.min(stages.size() - 1, arts().trialStage()) : 0);
    }

    private void act(WorkshopPackets.Action what, int value) {
        NoirmNetwork.sendToServer(new WorkshopPackets.Act(what, "", value));
    }

    private void begin() {
        if (!canPlay) {
            return;
        }
        if (!running()) {
            act(WorkshopPackets.Action.START_FUSION, nature.ordinal());
        }
        act(WorkshopPackets.Action.PLAY_FUSION, -1);
        var stats = ClientShinobiData.get();
        float ease = 1 + FusionTrial.ease(stats == null ? 0 : stats.control());
        FusionTrial.Stage s = now();
        game = switch (s.step()) {
            case ATTUNE -> new Listen(s.part(), ease);
            case BLEND -> new Balance(FusionTrial.parts(nature), ease);
            case PROOF -> new Press(nature, ease);
        };
        last = -1;
    }

    private void over() {
        last = Mth.clamp(game.score(), 0, 1);
        gained = last < FusionTrial.BREAKS_BELOW && now().step() != FusionTrial.Step.ATTUNE ? -FusionTrial.FAIL_POINTS
                : FusionTrial.gain(last, arts().trialLast() >= FusionTrial.GREAT);
        act(WorkshopPackets.Action.SCORE_FUSION, Math.round(last * 100));
        game = null;
        ended = Anim.now();
        asked = true;
        ring(last >= FusionTrial.GREAT ? 1.5f : last >= 0.5f ? 1.1f : 0.7f);
    }

    @Override
    public void removed() {
        if (game != null) { // left in the middle: nothing gained, the rest stays
            act(WorkshopPackets.Action.SCORE_FUSION, 0);
        }
        stage.close();
        super.removed();
    }

    static void ring(float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), pitch, 0.5f));
    }

    static void knock(float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), pitch, volume));
    }

    // ------------------------------------------------------------------ drawing

    private void bodies(Vec3 origin, float age) {
        Vec3 at = MIDDLE.add(origin);
        if (game != null) {
            game.bodies(at, age);
            return;
        }
        List<Nature> parts = FusionTrial.parts(nature);
        float done = running() ? FusionView.done(arts()) : 0;
        for (int i = 0; i < parts.size(); i++) {
            float a = age * 0.03f + i * Mth.TWO_PI / parts.size();
            InkOrbs.draw(parts.get(i), at.add(Mth.cos(a) * (1.5 - done * 0.6), Mth.sin(age * 0.05f + i) * 0.1, Mth.sin(a) * 0.6), 0.34f, 1, age, i * 5);
        }
        InkOrbs.draw(nature, at, 0.16f + 0.26f * done, done > 0.5f ? 1 : 0, age, 40);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long t = System.nanoTime();
        float ticks = Math.min(6f, (t - before) / 5e7f);
        before = t;
        if (game != null) {
            game.run(ticks);
            if (game.finished()) {
                over();
            }
        }
        stage.aura(0.95, game == null ? 0.35 : 0.7, 0xFF000000 | (game == null ? nature : game.nature()).color());
        stage.live(ticks);
        stage.draw(g, 0, 0, width, height);
        ArtsScreen.wash(g, 0, 0, width, 40, 0x90070A10, 0x90070A10);
        g.drawString(font, title, 12, 9, 0xFFFFFFFF, true);
        Skin.stroke(g, 9, 16, font.width(title) + 8, 6, 0xFF000000 | nature.color(), 0.95f);
        stages(g);
        float[] at = stage.on(MIDDLE.x, MIDDLE.y, MIDDLE.z);
        if (game != null) {
            game.draw(g, this, at[0] * width, at[1] * height, at[2] * height);
            String left = String.valueOf((int) Math.ceil(Math.max(0, game.left()) / 20f));
            g.drawString(font, left, width - 14 - font.width(left), 9, Theme.TEXT, true);
        } else {
            menu(g, mouseX, mouseY);
        }
        float dark = 1 - Anim.easeOutCubic(Anim.progress(opened, 300));
        if (dark > 0.01f) {
            g.fill(0, 0, width, height, Theme.alpha(0xFF05060A, dark));
        }
    }

    /** The stages along the top right, and how full each is. */
    private void stages(GuiGraphics g) {
        List<FusionTrial.Stage> stages = FusionTrial.stages(nature);
        int w = Math.min(82, (width - 190) / stages.size()), x = width - 34 - stages.size() * (w + 6);
        for (int i = 0; i < stages.size(); i++) {
            FusionTrial.Stage s = stages.get(i);
            int at = running() ? arts().trialStage() : 0;
            float full = !running() ? 0 : i < at ? 1 : i == at ? Math.min(1, arts().trialProgress() / s.needed()) : 0;
            int color = 0xFF000000 | (s.part() == null ? nature : s.part()).color();
            g.drawString(font, Ui.fit(font, FusionView.name(s), w), x, 8, i == at ? 0xFFFFFFFF : i < at ? Theme.GREEN : 0xFF8A8690, true);
            Ui.bar(g, x, 19, w, 3, full, color);
            x += w + 6;
        }
    }

    private void menu(GuiGraphics g, int mouseX, int mouseY) {
        int w = Math.min(300, width - 40), x = (width - w) / 2, y = height - (last >= 0 ? 96 : 82);
        ArtsScreen.wash(g, x - 60, y - 10, x + w / 2, height, 0x000A0B11, 0xD80A0B11);
        ArtsScreen.wash(g, x + w / 2, y - 10, x + w + 60, height, 0xD80A0B11, 0x000A0B11);
        FusionTrial.Stage s = now();
        boolean finished = asked && !running() && ArtsScreens.owns(com.noirm.client.ClientPowers.get(), nature);
        if (last >= 0) {
            String word = gained < 0 ? "broke" : last >= FusionTrial.GREAT ? "great" : last >= 0.6f ? "good" : last >= 0.35f ? "fair" : "poor";
            Component text = Component.translatable("screen.noirm.fusion.result." + word);
            float in = Anim.easeOutCubic(Anim.progress(ended, 260)), big = 2.6f - 0.8f * in;
            g.pose().pushPose();
            g.pose().translate(width / 2f, height * 0.5f, 50);
            g.pose().scale(big, big, 1);
            int color = gained < 0 ? Theme.RED : last >= FusionTrial.GREAT ? Theme.GOLD : 0xFFFFFFFF;
            Skin.stroke(g, -font.width(text) / 2 - 5, 5, font.width(text) + 10, 7, 0xFF000000 | nature.color(), in);
            g.drawString(font, text, -font.width(text) / 2, 0, Theme.alpha(color, Math.max(0.05f, in)), true);
            g.pose().popPose();
            Component sub = Component.translatable(gained < 0 ? "screen.noirm.fusion.lost" : "screen.noirm.fusion.gained", Math.round(Math.abs(gained)), Math.round(last * 100));
            g.drawCenteredString(font, sub, width / 2, Math.round(height * 0.5f) + 24, Theme.TEXT);
        }
        long rest = running() ? FusionView.rest(arts()) : 0;
        canPlay = rest <= 0 && !finished;
        if (finished) {
            g.drawCenteredString(font, Component.translatable("screen.noirm.fusion.yours", Component.translatable(nature.translationKey())), width / 2, y + 6, Theme.GOLD);
        } else {
            g.drawCenteredString(font, FusionView.name(s), width / 2, y, 0xFF000000 | (s.part() == null ? nature : s.part()).color());
            int ty = y + 12;
            for (var line : font.split(Component.translatable("screen.noirm.fusion.how." + s.step().name().toLowerCase(java.util.Locale.ROOT)), w)) {
                g.drawCenteredString(font, line, width / 2, ty, Theme.TEXT);
                ty += 10;
            }
            if (rest > 0) {
                g.drawCenteredString(font, Component.translatable("screen.noirm.fusion.settling", FusionView.time(rest)), width / 2, ty + 2, Theme.AMBER);
            }
        }
        Component label = Component.translatable(finished ? "screen.noirm.fusion.done" : canPlay ? "screen.noirm.fusion.begin" : "screen.noirm.fusion.back");
        int bw = Math.max(90, font.width(label) + 24);
        button = new int[]{(width - bw) / 2, height - 26, bw, 18};
        Ui.button(g, font, button[0], button[1], bw, 18, label, hover.get(HoverTracker.key(1, 1), Ui.in(mouseX, mouseY, button[0], button[1], bw, 18)), true, Theme.SEAL, true);
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        if (game != null) {
            game.press(true);
            return true;
        }
        if (Ui.in((int) mx, (int) my, button[0], button[1], button[2], button[3])) {
            UiSounds.click();
            push();
            return true;
        }
        return super.mouseClicked(mx, my, b);
    }

    private void push() {
        if (canPlay) {
            begin();
        } else {
            onClose();
        }
    }

    @Override
    public boolean mouseReleased(double mx, double my, int b) {
        if (game != null) {
            game.press(false);
        }
        return true;
    }

    @Override
    public void mouseMoved(double mx, double my) {
        if (game != null) {
            game.point((float) (mx / width) * 2 - 1);
        }
    }

    @Override
    public boolean mouseDragged(double mx, double my, int b, double dx, double dy) {
        mouseMoved(mx, my);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (game != null) {
            if (key == GLFW.GLFW_KEY_SPACE) {
                game.press(true);
                return true;
            }
            if (game.key(key, true)) {
                return true;
            }
        } else if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) {
            push();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        if (game != null) {
            if (key == GLFW.GLFW_KEY_SPACE) {
                game.press(false);
            }
            game.key(key, false);
        }
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(new ArtsScreen(ArtsScreens.TAB_TREE));
    }

    // ------------------------------------------------------------------ the games

    /** One game: it runs in ticks (fractions too). */
    private abstract static class Game {
        final java.util.Random dice = new java.util.Random();
        float time, good; // good: a flash after something went well

        abstract Nature nature();

        void run(float ticks) {
            time += ticks;
            good = Math.max(0, good - ticks * 0.12f);
        }

        abstract float left();

        boolean finished() {
            return left() <= 0;
        }

        abstract float score();

        abstract void bodies(Vec3 at, float age);

        abstract void draw(GuiGraphics g, FusionScreen s, float x, float y, float block);

        void press(boolean down) {}

        void point(float to) {}

        boolean key(int key, boolean down) {
            return false;
        }

        static void word(GuiGraphics g, FusionScreen s, String key, float x, float y, float age, int color) {
            if (age > 14) {
                return;
            }
            Component text = Component.translatable("screen.noirm.fusion.word." + key);
            float k = Math.min(1, age / 3f), big = 1.9f - 0.5f * k;
            g.pose().pushPose();
            g.pose().translate(x, y - age * 0.5f, 60);
            g.pose().scale(big, big, 1);
            g.drawString(s.font, text, -s.font.width(text) / 2, -4, Theme.alpha(color, Mth.clamp((14 - age) / 5f, 0.05f, 1)), true);
            g.pose().popPose();
        }
    }

    /** Attuning: every nature has its own beat. Rings close in on it; press as they touch. */
    private static final class Listen extends Game {
        private final Nature part;
        private final float window;
        private final List<Float> beats = new ArrayList<>();
        private final float close;
        private int next, strokes;
        private float points, end, saidAt = -99, squeeze;
        private String said = "good";

        Listen(Nature part, float ease) {
            this.part = part;
            window = 1.35f * ease;
            float t = 40;
            close = switch (part) {
                case EARTH -> 34;
                case WATER -> 28;
                case FIRE -> 22;
                case WIND -> 19;
                default -> 16;
            };
            switch (part) {
                case FIRE -> { // flares up in threes
                    for (int i = 0; i < 6; i++) {
                        beats.add(t);
                        beats.add(t + 8);
                        beats.add(t + 16);
                        t += 46 - i;
                    }
                }
                case WATER -> { // a swell: quicker, slower
                    for (int i = 0; i < 17; i++) {
                        beats.add(t);
                        t += 19 + 8 * Mth.sin(i * 0.8f);
                    }
                }
                case WIND -> { // light and off the beat
                    for (int i = 0; i < 20; i++) {
                        beats.add(t);
                        t += i % 4 == 3 ? 27 : i % 4 == 1 ? 9 : 14;
                    }
                }
                case EARTH -> { // slow, heavy, never wrong
                    for (int i = 0; i < 12; i++) {
                        beats.add(t);
                        t += i > 7 && i % 2 == 0 ? 15 : 30;
                    }
                }
                default -> { // lightning: no beat at all
                    for (int i = 0; i < 18; i++) {
                        beats.add(t);
                        t += 8 + dice.nextInt(21);
                    }
                }
            }
            end = t + 10;
        }

        @Override
        Nature nature() {
            return part;
        }

        @Override
        void run(float ticks) {
            super.run(ticks);
            squeeze = Math.max(0, squeeze - ticks * 0.14f);
            while (next < beats.size() && time > beats.get(next) + window * 3.2f) {
                say("miss");
                next++;
            }
        }

        private void say(String what) {
            said = what;
            saidAt = time;
        }

        @Override
        void press(boolean down) {
            if (!down) {
                return;
            }
            squeeze = 1;
            if (next >= beats.size() || beats.get(next) - time > window * 5) {
                strokes++; // into the air: costs a little
                knock(0.6f, 0.3f);
                return;
            }
            float off = Math.abs(beats.get(next) - time);
            if (off <= window) {
                points += 1;
                good = 1;
                say("perfect");
                ring(1 + 0.06f * Math.min(12, next));
            } else if (off <= window * 2.1f) {
                points += 0.65f;
                good = 0.5f;
                say("good");
                ring(0.9f);
            } else if (off <= window * 3.2f) {
                points += 0.3f;
                say("late");
                knock(1f, 0.5f);
            } else {
                say("miss");
                knock(0.7f, 0.5f);
            }
            next++;
        }

        @Override
        float left() {
            return end - time;
        }

        @Override
        float score() {
            return (points - strokes * 0.25f) / beats.size();
        }

        @Override
        void bodies(Vec3 at, float age) {
            float have = next == 0 ? 0 : points / beats.size();
            InkOrbs.draw(part, at, 0.5f + 0.2f * have + 0.16f * good - 0.08f * squeeze, 1, age, 3);
        }

        @Override
        void draw(GuiGraphics g, FusionScreen s, float x, float y, float block) {
            float aim = block * 1.0f;
            int color = 0xFF000000 | part.color();
            Brush.ring(g, x, y, aim, 2.2f + 2.5f * good, Theme.mix(0xFFF2E6CC, color, good * 0.5f), 0.95f, 5);
            for (int i = next; i < beats.size(); i++) {
                float to = beats.get(i) - time;
                if (to > close) {
                    break;
                }
                float k = Math.max(0, to / close);
                Brush.ring(g, x, y, aim + block * 1.7f * k, 1.4f + 2.6f * (1 - k), Theme.mix(0xFFFFFFFF, color, 0.25f + 0.6f * k), Math.min(1, (1 - k) * 2.2f), 9 + i);
            }
            word(g, s, said, x, y + aim + 16, time - saidAt, said.equals("perfect") ? Theme.GOLD : said.equals("good") ? 0xFFFFFFFF : said.equals("late") ? Theme.AMBER : Theme.RED);
            g.drawCenteredString(s.font, Component.translatable("screen.noirm.fusion.key.listen"), s.width / 2, s.height - 24, Theme.TEXT_DIM);
        }
    }

    /** Blending: the parts pull at each other and will not stay level. Lean against it. */
    private static final class Balance extends Game {
        private static final float LONG = 440;
        private final List<Nature> parts;
        private final float ease;
        private float tilt, speed, held, mouse = Float.NaN, points, clock, pullA, pullB, nextPull, over;
        private boolean left, right;

        Balance(List<Nature> parts, float ease) {
            this.parts = parts;
            this.ease = ease;
        }

        @Override
        Nature nature() {
            return parts.get((int) (time / 30) % parts.size());
        }

        /** How a nature pulls: how hard, in its own way. */
        private float pull(Nature n, float t, float seed) {
            return switch (n) {
                case FIRE -> Math.max(0, Mth.sin(t * 0.11f + seed)) * 1.5f;
                case WATER -> 0.55f + 0.6f * Mth.sin(t * 0.055f + seed);
                case WIND -> 0.4f + 0.8f * Mth.sin(t * 0.17f + seed) * Mth.sin(t * 0.043f);
                case EARTH -> 0.75f;
                default -> ((int) (t / 9 + seed) * 7919 % 5) < 2 ? 1.5f : 0.15f;
            };
        }

        @Override
        void run(float ticks) {
            super.run(ticks);
            int steps = Math.max(1, Math.round(ticks * 4));
            float dt = ticks / steps;
            for (int i = 0; i < steps; i++) {
                clock += dt;
                if (clock > nextPull) {
                    nextPull = clock + 24 + dice.nextInt(40);
                    float hard = 0.5f + dice.nextFloat();
                    boolean a = dice.nextBoolean();
                    pullA = a ? hard : 0.2f;
                    pullB = a ? 0.2f : hard;
                }
                float grow = 0.55f + 0.75f * clock / LONG;
                float force = (pull(parts.get(0), clock, 1) * pullA - pull(parts.get(1), clock, 4) * pullB) * grow;
                if (parts.size() > 2) {
                    force += Mth.sin(clock * 0.09f) * pull(parts.get(2), clock, 8) * 0.5f * grow;
                }
                float lean = (left ? -1 : 0) + (right ? 1 : 0);
                if (lean == 0 && !Float.isNaN(mouse)) {
                    lean = Mth.clamp(mouse * 2.2f, -1, 1);
                }
                held += (lean - held) * 0.25f * dt;
                speed += (-force * 0.0105f + tilt * 0.006f + held * 0.021f) * dt / ease;
                speed *= 1 - 0.07f * dt;
                tilt += speed * dt;
                if (Math.abs(tilt) >= 1) { // the heavier one hits the edge
                    over += dt;
                    tilt = Math.signum(tilt);
                    speed *= 0.5f;
                }
                float far = Math.abs(tilt), fine = 0.2f * ease, edge = 0.62f * ease;
                float now = far <= fine ? 1 : far >= edge ? 0 : 1 - (far - fine) / (edge - fine);
                if (clock > 20) {
                    points += now * dt;
                }
                good = far <= fine ? Math.min(1, good + 0.2f * dt) : good;
            }
        }

        @Override
        void point(float to) {
            mouse = to;
        }

        @Override
        boolean key(int key, boolean down) {
            if (key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_LEFT) {
                left = down;
            } else if (key == GLFW.GLFW_KEY_D || key == GLFW.GLFW_KEY_RIGHT) {
                right = down;
            } else {
                return false;
            }
            mouse = Float.NaN;
            return true;
        }

        @Override
        float left() {
            return LONG - clock;
        }

        @Override
        float score() {
            return points / (LONG - 20) - over / 200f;
        }

        @Override
        void bodies(Vec3 at, float age) {
            float near = 1.25f - 0.75f * clock / LONG, turn = age * (0.05f + 0.1f * clock / LONG);
            for (int i = 0; i < parts.size(); i++) {
                float a = turn + i * Mth.TWO_PI / parts.size();
                float heavy = i == 0 ? -tilt : i == 1 ? tilt : 0;
                InkOrbs.draw(parts.get(i), at.add(Mth.cos(a) * near, -0.22 * heavy + Mth.sin(a * 2) * 0.05, Mth.sin(a) * near * 0.7), 0.4f * (1 + 0.5f * heavy), 1, age, i * 5);
            }
        }

        @Override
        void draw(GuiGraphics g, FusionScreen s, float x, float y, float block) {
            float r = block * 2.3f, cy = y - block * 0.9f, span = 0.9f;
            float mid = Mth.HALF_PI, fine = 0.2f * ease * span, edge = 0.62f * ease * span;
            Brush.arc(g, x, cy, r, 5f, mid - span, mid + span, 0xFF1C1A20, 0.85f, 3);
            Brush.arc(g, x, cy, r, 5f, mid - edge, mid + edge, 0xFFB88A3A, 0.7f, 4);
            Brush.arc(g, x, cy, r, 6f + 2 * good, mid - fine, mid + fine, good > 0.5f ? 0xFF8FE08A : 0xFF5E9A5C, 1f, 5);
            int a = 0xFF000000 | parts.get(0).color(), b = 0xFF000000 | parts.get(1).color();
            Brush.dot(g, x + Mth.cos(mid + span + 0.08f) * r, cy + Mth.sin(mid + span + 0.08f) * r, 5, a);
            Brush.dot(g, x + Mth.cos(mid - span - 0.08f) * r, cy + Mth.sin(mid - span - 0.08f) * r, 5, b);
            float at = mid - tilt * span;
            float px = x + Mth.cos(at) * r, py = cy + Mth.sin(at) * r;
            Brush.dot(g, px, py, 7, 0xFF0A0A0E);
            Brush.dot(g, px, py, 5, Math.abs(tilt) <= 0.2f * ease ? 0xFFFFFFFF : Math.abs(tilt) < 0.62f * ease ? Theme.GOLD : Theme.RED);
            g.drawCenteredString(s.font, Component.translatable("screen.noirm.fusion.key.balance"), s.width / 2, s.height - 24, Theme.TEXT_DIM);
        }
    }

    /** The proof: hold to press the new chakra into a ball, let go when it is just small enough. */
    private static final class Press extends Game {
        private static final int ROUNDS = 6;
        private final Nature made;
        private final float ease;
        private int round;
        private float press, points, aim, wide, wait = 24, saidAt = -99, shown;
        private boolean down;
        private String said = "good";

        Press(Nature made, float ease) {
            this.made = made;
            this.ease = ease;
            set();
        }

        private void set() {
            aim = 0.55f + 0.33f * dice.nextFloat();
            wide = (0.105f - 0.011f * round) * ease;
        }

        @Override
        Nature nature() {
            return made;
        }

        @Override
        void run(float ticks) {
            super.run(ticks);
            shown += (press - shown) * Math.min(1, ticks * 0.8f);
            if (wait > 0) {
                wait -= ticks;
                press = Math.max(0, press - ticks * 0.06f);
                return;
            }
            if (down) { // it gives way slowly, then all at once
                float was = press;
                press += ticks * (0.008f + 0.003f * round + press * press * (0.03f + 0.006f * round));
                if ((int) (was * 10) != (int) (press * 10)) {
                    knock(0.6f + press, 0.35f);
                }
                if (press >= 1) {
                    end(0, "broke");
                }
            } else if (press > 0) {
                float off = Math.abs(press - aim);
                float got = off <= wide * 0.45f ? 1 : off <= wide ? 0.72f : off <= wide * 2 ? 0.35f : 0.05f;
                end(got, got == 1 ? "perfect" : got > 0.7f ? "good" : press < aim ? "early" : "late");
            }
        }

        private void end(float got, String what) {
            points += got;
            good = got;
            said = what;
            saidAt = time;
            if (got > 0.5f) {
                ring(1 + round * 0.1f);
            } else {
                knock(0.5f, 0.8f);
            }
            round++;
            down = false;
            wait = 30;
            set();
        }

        @Override
        void press(boolean now) {
            down = now && wait <= 0;
        }

        @Override
        boolean finished() {
            return round >= ROUNDS && wait <= 8;
        }

        @Override
        float left() {
            return (ROUNDS - round) * 20;
        }

        @Override
        float score() {
            return points / ROUNDS;
        }

        @Override
        void bodies(Vec3 at, float age) {
            float shake = shown > 0.8f ? (shown - 0.8f) * 0.25f : 0;
            Vec3 to = at.add(Mth.sin(age * 9) * shake, Mth.cos(age * 11) * shake, 0);
            InkOrbs.draw(made, to, 0.95f - 0.62f * shown + 0.2f * good, 1, age * (1 + shown), 3);
        }

        @Override
        void draw(GuiGraphics g, FusionScreen s, float x, float y, float block) {
            float r = block * 1.3f, from = -Mth.HALF_PI, turn = Mth.TWO_PI * 0.94f;
            Brush.arc(g, x, y, r, 3, from, from + turn, 0xFF1C1A20, 0.85f, 3);
            if (round < ROUNDS) {
                Brush.arc(g, x, y, r, 6, from + turn * (aim - wide), from + turn * (aim + wide), 0xFF5E9A5C, 0.95f, 4);
                Brush.arc(g, x, y, r, 7, from + turn * (aim - wide * 0.45f), from + turn * (aim + wide * 0.45f), 0xFF9BEB90, 1f, 5);
            }
            if (shown > 0.01f) {
                Brush.arc(g, x, y, r, 4, from, from + turn * Math.min(1, shown), Theme.mix(0xFF000000 | made.color(), 0xFFFFFFFF, 0.35f), 1f, 6);
                float a = from + turn * Math.min(1, shown);
                Brush.dot(g, x + Mth.cos(a) * r, y + Mth.sin(a) * r, 5, 0xFFFFFFFF);
            }
            for (int i = 0; i < ROUNDS; i++) {
                Brush.dot(g, s.width / 2f + (i - ROUNDS / 2f + 0.5f) * 11, s.height - 10, 3, i < round ? Theme.GOLD : 0xFF3A3740);
            }
            word(g, s, said, x, y + r + 16, time - saidAt, said.equals("perfect") ? Theme.GOLD : said.equals("good") ? 0xFFFFFFFF : said.equals("broke") ? Theme.RED : Theme.AMBER);
            g.drawCenteredString(s.font, Component.translatable("screen.noirm.fusion.key.press"), s.width / 2, s.height - 24, Theme.TEXT_DIM);
        }
    }
}
