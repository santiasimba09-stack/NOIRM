package com.noirm.client.talk;

import com.noirm.Noirm;
import com.noirm.client.Faces;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.config.NoirmConfig;
import com.noirm.creator.FacePaint.Mouth;
import com.noirm.network.NoirmNetwork;
import com.noirm.sound.NoirmSounds;
import com.noirm.talk.TalkPackets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * The box beside a speaker's head (docs/WAVE_MASTERS_PEOPLE.md): a strip of old paper between two rods, its tail to the mouth. Letters come one by one and breathe at commas;
 * answers hang below it on slips of their own. Whoever speaks in passing gets the same paper without answers, a shout gets a small dark box, and a voice nobody is there for a
 * torn strip low on the screen. What is said is the server's; how long it takes to read is decided here.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class TalkBox {
    private static final int WIDTH = 196, NARROW = 128, PAD = 10, LINE = 10, TOP = 25;
    private static final int PAPER = 0xFFEADFC4, PAPER_DARK = 0xFFC7B48E, INK = 0xFF2A1C14, INK_DIM = 0xFF8A6A48, NAME = 0xFF7A2A20, SEAL = 0xFFB8322E;
    /** Letters per tick for a voice of speed 1. */
    private static final float LETTERS = 1.9f;
    /** Ticks the paper takes to unroll. */
    private static final float UNROLL = 5f;
    private static final int KEPT = 100;

    /** One box: who speaks, page by page. */
    private static final class Box {
        int entity;
        int talk = -1;
        Component name;
        TalkPackets.Voice voice;
        boolean loud, inner;
        final List<Component> pages = new ArrayList<>();
        int page;
        float typed, typedBefore;
        int length, pause, age, done;
        List<Component> answers = List.of();
        List<Runnable> commands = List.of();
        /** How many of the server's answers found no room (they come before the one that did). */
        int skipped;
        int pick;
        /** Where it was drawn last (so that it glides), and which side of the head it hangs on. */
        float x = Float.NaN, y;
        int side = 1;
        boolean leaving;
        int left;

        boolean last() {
            return page >= pages.size() - 1;
        }

        boolean read() {
            return typed >= length;
        }

        void turn(int to) {
            page = to;
            typed = typedBefore = 0;
            done = pause = 0;
            length = pages.get(page).getString().length();
            remember(name, pages.get(page));
        }

        /** Answers can be given before they have finished: that is interrupting them. */
        boolean asks() {
            return last() && !answers.isEmpty() && (read() || typed > 14 && typed > length * 0.35f);
        }
    }

    /** Something that was said, for the Handbook. */
    public record Said(Component name, Component text, long day) {}

    private static Box talk;
    private static final List<Box> PASSING = new ArrayList<>();
    private static final Deque<Said> SAID = new ArrayDeque<>();
    private static Matrix4f view;
    private static final RandomSource RANDOM = RandomSource.create();
    private static final TalkPackets.Voice PLAIN = new TalkPackets.Voice(1f, 1f, "人", 0x5A4028);

    private TalkBox() {}

    // ------------------------------------------------------------ what comes in

    public static void show(TalkPackets.Show packet) {
        Minecraft mc = Minecraft.getInstance();
        Entity who = mc.level == null ? null : mc.level.getEntity(packet.entity());
        Box b = new Box();
        b.entity = packet.entity();
        b.talk = packet.talk();
        b.voice = packet.voice();
        b.name = who == null ? Component.empty() : nameOf(who);
        // what they said in passing this very moment (an errand taken, a story told) belongs to the same breath
        for (Box p : List.copyOf(PASSING)) {
            if (p.entity == b.entity && p.age < 40 && !p.loud) {
                b.pages.addAll(p.pages.subList(p.page, p.pages.size()));
                b.answers = p.answers;
                b.commands = p.commands;
                PASSING.remove(p);
            }
        }
        if (talk != null && talk.entity == b.entity && talk.talk < 0) { // they asked something just now, by the old lines: that question stays open
            b.pages.addAll(talk.pages.subList(talk.page, talk.pages.size()));
            b.answers = talk.answers;
            b.commands = talk.commands;
        }
        b.pages.addAll(packet.pages());
        List<Component> answers = new ArrayList<>(b.answers);
        int before = answers.size(); // those come first; of the new ones there is room for the last (goodbye)
        List<Component> mine = packet.answers();
        int from = before == 0 ? 0 : Math.max(0, mine.size() - Math.min(1, 6 - before));
        answers.addAll(mine.subList(from, mine.size()));
        b.skipped = from;
        b.answers = answers;
        if (b.pages.isEmpty()) {
            b.pages.add(talk != null && talk.entity == b.entity && !talk.pages.isEmpty() ? talk.pages.get(talk.pages.size() - 1) : Component.literal("..."));
        }
        if (talk != null && talk.entity == b.entity) {
            b.x = talk.x;
            b.y = talk.y;
            b.side = talk.side;
            b.age = 20; // the same paper, a new line on it
        } else {
            UiSounds.open();
        }
        talk = b;
        b.turn(0);
    }

    public static void over(int id) {
        if (talk != null && talk.talk == id) {
            leave();
        }
    }

    private static void leave() {
        if (talk != null) {
            talk.leaving = true;
            talk.answers = List.of();
            PASSING.add(talk);
            talk = null;
        }
    }

    public static void word(TalkPackets.Word packet) {
        Minecraft mc = Minecraft.getInstance();
        Entity who = mc.level == null ? null : mc.level.getEntity(packet.entity());
        pass(who, who == null ? Component.empty() : nameOf(who), packet.voice(), packet.text(), packet.loud());
    }

    /** Somebody says this in passing. */
    public static void pass(Entity who, Component name, TalkPackets.Voice voice, Component text, boolean loud) {
        int id = who == null ? Integer.MIN_VALUE : who.getId();
        if (talk != null && talk.entity == id && !loud) {
            if (talk.answers.isEmpty() && talk.typed > 3) {
                talk.pages.add(text);
            } else { // they say this first, and then ask again
                talk.pages.add(talk.page, text);
                talk.turn(talk.page);
            }
            return;
        }
        for (Box p : PASSING) {
            if (p.entity == id && !p.leaving && p.loud == loud) {
                if (loud) {
                    p.pages.clear();
                    p.pages.add(text);
                    p.age = 0;
                    p.turn(0);
                } else if (p.pages.size() < 8) {
                    p.pages.add(text);
                }
                return;
            }
        }
        Box b = new Box();
        b.entity = id;
        b.name = name;
        b.voice = voice == null ? voiceOf(who) : voice;
        b.loud = loud;
        b.inner = who == null;
        b.pages.add(text);
        b.turn(0);
        PASSING.add(b);
        while (PASSING.size() > 5) {
            PASSING.remove(0);
        }
    }

    /** An answer that runs a command (what used to be a line to click in the chat), for whoever spoke last. */
    static boolean answer(Component text, String command) {
        Box b = talk;
        if (b == null) {
            for (Box p : PASSING) {
                if (!p.leaving && !p.loud && (b == null || p.age <= b.age)) {
                    b = p;
                }
            }
        }
        if (b == null || b.answers.size() >= 6) {
            return false;
        }
        List<Component> answers = new ArrayList<>(b.answers);
        List<Runnable> commands = new ArrayList<>(b.commands);
        answers.add(commands.size(), text);
        commands.add(() -> {
            var player = Minecraft.getInstance().player;
            if (player != null) {
                player.connection.sendCommand(command.startsWith("/") ? command.substring(1) : command);
            }
        });
        b.answers = answers;
        b.commands = commands;
        if (talk == null) {
            PASSING.remove(b);
            talk = b; // somebody who waits for an answer is a talk
        }
        return true;
    }

    /** A voice made up from who they are, for everybody without lines of their own. */
    static TalkPackets.Voice voiceOf(Entity who) {
        if (who == null) {
            return new TalkPackets.Voice(0.7f, 0.9f, "心", 0x3A3038);
        }
        float pitch = 0.82f + Math.floorMod(who.getUUID().hashCode(), 100) / 100f * 0.36f;
        if (who instanceof LivingEntity l && l.isBaby()) {
            pitch += 0.4f;
        }
        return new TalkPackets.Voice(pitch, 1f, "人", 0x5A4028);
    }

    private static Component nameOf(Entity who) {
        if (who instanceof com.noirm.entity.VillageMerchant v) {
            return v.calledAs();
        }
        return who.getDisplayName() == null ? Component.empty() : who.getName();
    }

    private static void remember(Component name, Component text) {
        var level = Minecraft.getInstance().level;
        if (text.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("talk.noirm.sleep.z")) {
            return; // snoring is nothing to write down
        }
        String words = text.getString();
        SAID.removeIf(s -> s.text().getString().equals(words) && s.name().getString().equals(name.getString()));
        SAID.addLast(new Said(name, text, level == null ? 0 : level.getDayTime() / 24000L));
        while (SAID.size() > KEPT) {
            SAID.removeFirst();
        }
    }

    /** The last things anybody said, the newest first. */
    public static List<Said> said() {
        List<Said> out = new ArrayList<>(SAID);
        java.util.Collections.reverse(out);
        return out;
    }

    /** Is the player in a talk (so that keys and clicks belong to it)? */
    public static boolean talking() {
        return talk != null && Minecraft.getInstance().screen == null;
    }

    // ------------------------------------------------------------ time

    @SubscribeEvent
    public static void boxTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START) {
            if (talking()) {
                keys(mc);
            }
            return;
        }
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        if (talk != null) {
            grow(mc, talk);
            if (talk.talk >= 0 && mc.level.getEntity(talk.entity) != null) {
                talk.name = nameOf(mc.level.getEntity(talk.entity)); // (somebody may tell you their real name as they say hello)
            }
            if (talk.talk < 0 && mc.player != null && mc.level.getEntity(talk.entity) != null && mc.level.getEntity(talk.entity).distanceTo(mc.player) > 9) {
                leave();
            } else if (talk.answers.isEmpty() && talk.last() && talk.read() && talk.done > stay(talk)) {
                leave();
            } else if (talk.read() && !talk.last() && talk.done > stay(talk) + 30) {
                talk.turn(talk.page + 1);
            }
        }
        for (Box p : elsewhere(mc) ? List.<Box>of() : List.copyOf(PASSING)) { // (behind a shop's counter their words wait for you)
            grow(mc, p);
            if (p.leaving) {
                if (++p.left > 4) {
                    PASSING.remove(p);
                }
            } else if (p.read() && p.done > (p.loud ? 18 : stay(p))) {
                if (p.last()) {
                    p.leaving = true;
                } else {
                    p.turn(p.page + 1);
                }
            }
        }
    }

    private static int stay(Box b) {
        return 36 + (int) (b.length * 0.75f);
    }

    private static void grow(Minecraft mc, Box b) {
        b.age++;
        b.typedBefore = b.typed;
        if (b.read()) {
            b.done++;
            return;
        }
        if (b.pause > 0) {
            b.pause--;
            return;
        }
        if (b.age < UNROLL - 1) {
            return;
        }
        String s = b.pages.get(b.page).getString();
        int from = (int) b.typed;
        b.typed = Math.min(b.length, b.typed + (b.loud ? 4 : LETTERS * b.voice.speed()));
        boolean sounds = false;
        for (int i = from; i < (int) b.typed && i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ends = i + 1 >= s.length() || s.charAt(i + 1) == ' ';
            if (ends && (c == ',' || c == ';' || c == ':')) {
                b.typed = i + 1;
                b.pause = 3;
                break;
            }
            if (ends && i + 1 < s.length() && (c == '.' || c == '!' || c == '?')) {
                b.typed = i + 1;
                b.pause = i > 1 && s.charAt(i - 1) == '.' ? 11 : 7;
                break;
            }
            sounds |= Character.isLetter(c);
        }
        Entity who = mc.level.getEntity(b.entity);
        if (who instanceof LivingEntity && !b.loud) {
            Faces.say(b.entity, b.pause > 0 ? Mouth.REST : Mouth.TALK, 4);
        }
        if (sounds && !b.loud && b.age % 3 == 0 && NoirmConfig.TALK_VOICES.get()) {
            float pitch = b.voice.pitch() * (0.93f + RANDOM.nextFloat() * 0.14f);
            float far = who == null || mc.player == null ? 1f : Mth.clamp(1.15f - who.distanceTo(mc.player) / 14f, 0f, 1f);
            if (far > 0.02f) {
                mc.getSoundManager().play(new SimpleSoundInstance(NoirmSounds.TALK_MURMUR.get().getLocation(), SoundSource.VOICE, 0.34f * far, pitch, RANDOM, false, 0,
                        net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE, 0, 0, 0, true));
            }
        }
    }

    // ------------------------------------------------------------ answering

    private static void keys(Minecraft mc) {
        var slots = mc.options.keyHotbarSlots;
        for (int i = 0; i < slots.length; i++) {
            boolean pressed = false;
            while (slots[i].consumeClick()) {
                pressed = true;
            }
            if (pressed && talk != null && i < talk.answers.size() && talk.asks()) {
                choose(i);
                return;
            }
        }
    }

    /** Show the rest of the page, then the next one, then the chosen answer. */
    private static void press() {
        if (talk == null) {
            return;
        }
        if (!talk.read()) {
            talk.typed = talk.typedBefore = talk.length;
            talk.pause = 0;
        } else if (!talk.last()) {
            talk.turn(talk.page + 1);
        } else if (!talk.answers.isEmpty()) {
            choose(talk.pick);
        } else {
            leave();
        }
    }

    private static void choose(int which) {
        Box b = talk;
        if (b == null || which < 0 || which >= b.answers.size()) {
            return;
        }
        UiSounds.click();
        boolean cut = !b.read();
        remember(Minecraft.getInstance().player == null ? Component.empty() : Minecraft.getInstance().player.getName(), b.answers.get(which));
        if (which < b.commands.size()) {
            b.commands.get(which).run();
            leave();
        } else {
            NoirmNetwork.sendToServer(new TalkPackets.Answer(b.talk, which - b.commands.size() + b.skipped, cut));
            b.answers = List.of();
            b.commands = List.of();
            b.typed = b.length;
            b.done = -60; // they think
        }
    }

    /** Escape leaves a talk before it opens the menu. */
    @SubscribeEvent
    public static void talkEscape(net.minecraftforge.client.event.ScreenEvent.Opening event) {
        if (talking() && event.getNewScreen() instanceof net.minecraft.client.gui.screens.PauseScreen && Minecraft.getInstance().isWindowActive()) {
            leave();
            event.setCanceled(true);
        }
    }

    /** Clicks belong to the talk while there is one. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void talkClicks(InputEvent.InteractionKeyMappingTriggered event) {
        if (!talking()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Entity who = mc.level.getEntity(talk.entity);
        if (!talk.inner && who != null && mc.player != null && mc.player.getLookAngle().dot(who.getEyePosition().subtract(mc.player.getEyePosition()).normalize()) < 0.35) {
            leave(); // you turned your back on them: the click is for something else
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        if (clicked != Minecraft.getInstance().level.getGameTime() && (event.isAttack() || event.isUseItem())) {
            if (Minecraft.getInstance().level.getGameTime() - clicked > 3) {
                press();
            }
            clicked = Minecraft.getInstance().level.getGameTime();
        }
    }

    private static long clicked;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void talkWheel(InputEvent.MouseScrollingEvent event) {
        if (talking() && talk.asks()) {
            talk.pick = Math.floorMod(talk.pick - (int) Math.signum(event.getScrollDelta()), talk.answers.size());
            UiSounds.hover();
            event.setCanceled(true);
        }
    }

    /** No name over a head that has its name on the paper beside it. */
    @SubscribeEvent
    public static void talkNames(RenderNameTagEvent event) {
        int id = event.getEntity().getId();
        if (talk != null && talk.entity == id || PASSING.stream().anyMatch(p -> p.entity == id && !p.loud)) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent
    public static void talkLeaves(ClientPlayerNetworkEvent.LoggingOut event) {
        talk = null;
        PASSING.clear();
        SAID.clear();
    }

    // ------------------------------------------------------------ drawing

    @SubscribeEvent
    public static void talkView(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES && (talk != null || !PASSING.isEmpty())) {
            view = new Matrix4f(event.getProjectionMatrix()).mul(event.getPoseStack().last().pose());
        }
    }

    @SubscribeEvent
    public static void talkDraw(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (view == null || mc.level == null || talk == null && PASSING.isEmpty() || mc.options.hideGui) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        List<int[]> taken = new ArrayList<>();
        if (talk != null) {
            draw(mc, g, talk, event.getPartialTick(), taken);
        }
        for (int i = elsewhere(mc) ? -1 : PASSING.size() - 1; i >= 0; i--) {
            draw(mc, g, PASSING.get(i), event.getPartialTick(), taken);
        }
        g.pose().popPose();
    }

    /** Is a page open that hides the world? */
    private static boolean elsewhere(Minecraft mc) {
        return mc.screen != null && !(mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen);
    }

    private static void draw(Minecraft mc, GuiGraphics g, Box b, float partial, List<int[]> taken) {
        Font font = mc.font;
        float size = NoirmConfig.TALK_SIZE.get().floatValue();
        int sw = (int) (g.guiWidth() / size), sh = (int) (g.guiHeight() / size);
        Entity who = b.inner ? null : mc.level.getEntity(b.entity);
        float hx = sw / 2f, hy = sh * 0.72f, head = 0;
        boolean seen = false;
        if (who != null) {
            Vec3 cam = mc.gameRenderer.getMainCamera().getPosition(), at = who.getEyePosition(partial).subtract(cam);
            Vector4f v = view.transform(new Vector4f((float) at.x, (float) at.y, (float) at.z, 1f));
            float w = Math.max(0.05f, Math.abs(v.w));
            hx = (v.x / w * 0.5f + 0.5f) * sw;
            hy = (0.5f - v.y / w * 0.5f) * sh;
            head = Math.min(sw * 0.22f, 0.5f / w * sh);
            seen = v.w > 0 && hx > -20 && hx < sw + 20 && hy > -40 && hy < sh + 40;
            if (v.w <= 0) { // behind you: the box waits at the edge it would come from
                hx = hx < sw / 2f ? sw + 30 : -30;
                hy = sh * 0.4f;
            }
            if (!seen && b.loud) {
                return;
            }
        }
        Component text = b.pages.get(b.page);
        if (b.loud) {
            shout(g, font, b, text, hx, hy, head, sw, sh, size, partial);
            return;
        }
        int width = WIDTH, room = Math.max((int) (sw - hx - head), (int) (hx - head)) - 20;
        if (room < WIDTH) {
            width = Mth.clamp(room, NARROW, WIDTH);
        }
        boolean asks = b.asks();
        int widest = 0;
        for (Component a : b.answers) {
            widest = Math.max(widest, font.width(a) + 34);
        }
        width = Math.max(width, Math.min(WIDTH, widest)); // the answers hang on it
        List<FormattedCharSequence> lines = font.split(text, width - 2 * PAD);
        int h = TOP + Math.max(1, lines.size()) * LINE + 8, tall = h + (b.answers.isEmpty() ? 0 : 8 + b.answers.size() * 15);
        if (b.inner || who == null) {
            hx = sw / 2f - width / 2f - 12;
            hy = sh - 70 - h / 2f;
            b.side = 1;
        } else if (Float.isNaN(b.x)) {
            b.side = hx + head + 12 + width < sw - 4 ? 1 : hx - head - 12 - width > 4 ? -1 : hx < sw / 2f ? 1 : -1;
        } else if (b.side > 0 && hx + head + width * 0.8f > sw && hx - head - 12 - width > 4) {
            b.side = -1;
        } else if (b.side < 0 && hx - head - width * 0.8f < 0 && hx + head + 12 + width < sw - 4) {
            b.side = 1;
        }
        float wantX = b.side > 0 ? hx + head + 12 : hx - head - 12 - width, wantY = hy - h * 0.45f;
        wantX = Mth.clamp(wantX, 8, sw - width - 8);
        wantY = Mth.clamp(wantY, 8, Math.max(8, sh - tall - 46));
        for (int[] t : taken) { // two people at once: their papers don't lie on each other
            if (wantX < t[0] + t[2] + 6 && wantX + width + 6 > t[0] && wantY < t[1] + t[3] + 6 && wantY + tall + 6 > t[1]) {
                wantY = t[1] + t[3] / 2f > sh / 2f ? t[1] - tall - 8 : t[1] + t[3] + 8;
            }
        }
        float glide = Float.isNaN(b.x) ? 1f : Mth.clamp(mc.getDeltaFrameTime() * 0.55f, 0f, 1f);
        b.x = Float.isNaN(b.x) ? wantX : Mth.lerp(glide, b.x, wantX);
        b.y = glide == 1f ? wantY : Mth.lerp(glide, b.y, wantY);
        int x = Math.round(b.x), y = Math.round(b.y);
        taken.add(new int[] {x, y, width, tall});

        float open = b.leaving ? 1f - (b.left + partial) / 5f : Mth.clamp((b.age + partial) / UNROLL, 0f, 1f);
        open = 1f - (1f - open) * (1f - open);
        if (open <= 0.02f) {
            return;
        }
        int shown = Math.max(2, Math.round(h * open)), mid = y + h / 2, top = mid - shown / 2, bottom = top + shown;
        g.pose().pushPose();
        g.pose().scale(size, size, 1f);
        int edge = 0xFF000000 | b.voice.edge();
        if (who != null) {
            tail(g, b, x, width, top, bottom, Math.round(hy + head * 0.35f), edge, open);
        }
        paper(g, x, top, width, bottom, edge, b.inner, b.entity);
        if (open > 0.9f) {
            Ui.seal(g, font, x + 9, y + 7, b.voice.seal(), SEAL);
            g.drawString(font, Ui.fit(font, b.name, width - 50), x + 27, y + 10, NAME, false);
            g.fill(x + 9, y + 21, x + width - 9, y + 22, 0x40704A20);
            int left = Math.round(Mth.lerp(partial, b.typedBefore, b.typed)), ly = y + TOP;
            for (FormattedCharSequence line : lines) {
                if (left <= 0) {
                    break;
                }
                int[] count = {0};
                int max = left;
                g.drawString(font, sink -> line.accept((i, style, c) -> count[0]++ >= max || sink.accept(i, style, c)), x + PAD, ly, INK, false);
                int[] all = {0};
                line.accept((i, style, c) -> {
                    all[0]++;
                    return true;
                });
                left -= all[0] + 1;
                ly += LINE;
            }
            if (b.read() && !b.last() && (b.age / 8) % 2 == 0) {
                g.fill(x + width - 15, y + h - 9, x + width - 8, y + h - 8, SEAL);
                g.fill(x + width - 14, y + h - 8, x + width - 9, y + h - 7, SEAL);
                g.fill(x + width - 13, y + h - 7, x + width - 10, y + h - 6, SEAL);
                g.fill(x + width - 12, y + h - 6, x + width - 11, y + h - 5, SEAL);
            }
            if (asks) {
                int ay = y + h + 7;
                for (int i = 0; i < b.answers.size(); i++) {
                    boolean on = i == b.pick;
                    Component a = b.answers.get(i);
                    int aw = Math.min(sw - 16, font.width(a) + 26), ax = Math.max(8, Math.min(x + 8, sw - 6 - aw)); // (a long one hangs further in, off the face)
                    g.fill(ax + 1, ay + 1, ax + 1 + aw, ay + 14, 0x50000000);
                    g.fill(ax, ay, ax + aw, ay + 13, on ? 0xFFF6EDD6 : 0xE8D8CAA8);
                    g.fill(ax, ay, ax + (on ? 2 : 1), ay + 13, on ? SEAL : 0xFF8A6640);
                    g.drawString(font, String.valueOf(i + 1), ax + 6, ay + 3, on ? SEAL : INK_DIM, false);
                    g.drawString(font, Ui.fit(font, a, sw - 42), ax + 17, ay + 3, on ? INK : 0xFF5A4630, false);
                    ay += 15;
                }
            }
        }
        g.pose().popPose();
    }

    /** The paper between its rods, with its fibres; {@code torn}: nobody is there, the ends are ragged and it is darker. */
    private static void paper(GuiGraphics g, int x, int top, int w, int bottom, int edge, boolean torn, int seed) {
        int h = bottom - top, fill = torn ? 0xF0CFC4B4 : PAPER;
        g.fill(x + 2, top + 2, x + w + 2, bottom + 3, 0x55000000);
        g.fill(x, top, x + w, bottom, fill);
        if (h > 12) {
            for (int i = 0; i < w * h / 190; i++) {
                int rx = x + Math.floorMod(i * 37 + seed * 7, w - 6), ry = top + 1 + Math.floorMod(i * 53 + seed, h - 2);
                g.fill(rx, ry, rx + 2 + i % 5, ry + 1, 0x12704A20);
            }
        }
        g.fill(x, top, x + 1, bottom, PAPER_DARK);
        g.fill(x + w - 1, top, x + w, bottom, PAPER_DARK);
        if (torn) {
            for (int i = 0; i < w; i += 3) {
                int cut = Math.floorMod(i * 31 + seed, 4);
                g.fill(x + i, top - cut, x + i + 3, top, fill);
                g.fill(x + i, bottom, x + i + 3, bottom + 3 - cut, fill);
            }
            return;
        }
        int light = lighter(edge);
        for (int at : new int[] {top - 3, bottom - 1}) {
            g.fill(x - 3, at, x + w + 3, at + 4, edge);
            g.fill(x - 3, at, x + w + 3, at + 1, light);
            g.fill(x - 5, at + 1, x - 3, at + 3, SEAL);
            g.fill(x + w + 3, at + 1, x + w + 5, at + 3, SEAL);
        }
    }

    private static int lighter(int c) {
        int r = Math.min(255, (c >> 16 & 255) + 48), gr = Math.min(255, (c >> 8 & 255) + 38), b = Math.min(255, (c & 255) + 24);
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    /** The tail, from the paper to the mouth. */
    private static void tail(GuiGraphics g, Box b, int x, int w, int top, int bottom, int mouth, int edge, float open) {
        if (bottom - top < 22 || open < 0.9f) {
            return;
        }
        int ty = Mth.clamp(mouth, top + 9, bottom - 9);
        for (int i = 0; i < 9; i++) {
            int half = (9 - i) / 2, at = b.side > 0 ? x - 1 - i : x + w + i;
            g.fill(at, ty - half - (i < 8 ? 1 : 0), at + 1, ty + half + 2, edge);
            if (half > 0) {
                g.fill(at, ty - half, at + 1, ty + half + 1, PAPER);
            }
        }
    }

    /** The small dark box of a shout: it jumps up beside the head and is gone. */
    private static void shout(GuiGraphics g, Font font, Box b, Component text, float hx, float hy, float head, int sw, int sh, float size, float partial) {
        int w = Math.min(150, font.width(text) + 14);
        List<FormattedCharSequence> lines = font.split(text, w - 12);
        int h = lines.size() * LINE + 8;
        float t = b.age + partial, pop = t < 3 ? 0.7f + 0.45f * t / 3f : t < 6 ? 1.15f - 0.15f * (t - 3) / 3f : 1f, fade = b.leaving ? Math.max(0, 1f - (b.left + partial) / 5f) : 1f;
        float x = Mth.clamp(hx + head + 8, 6, sw - w - 6), y = Mth.clamp(hy - h - head * 0.3f, 6, sh - h - 50);
        int a = (int) (0xE0 * fade) << 24;
        g.pose().pushPose();
        g.pose().scale(size, size, 1f);
        g.pose().translate(x, y + h / 2f, 0);
        g.pose().scale(pop, pop, 1f);
        g.pose().translate(0, -h / 2f, 0);
        Ui.roundRect(g, 0, 0, w, h, a | 0x17141A);
        for (int i = 0; i < 6; i++) {
            g.fill(-1 - i, h - 8 + i / 2, -i, h - 3 - i / 2 + 1, a | 0x17141A);
        }
        g.fill(0, 2, 1, h - 2, (int) (0xFF * fade) << 24 | b.voice.edge());
        int ly = 4;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, 7, ly, Math.max(8, (int) (0xFF * fade)) << 24 | Theme.TEXT & 0xFFFFFF, false);
            ly += LINE;
        }
        g.pose().popPose();
    }
}
