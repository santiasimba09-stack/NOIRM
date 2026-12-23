package com.noirm.client.eyes;

import com.mojang.blaze3d.platform.InputConstants;
import com.noirm.Noirm;
import com.noirm.client.ClientPowers;
import com.noirm.client.CombatKeys;
import com.noirm.client.MangekyoEffects;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.dojutsu.EyeSync;
import com.noirm.dojutsu.EyeWheel;
import com.noirm.dojutsu.Sharingan;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.Input;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Mangekyō's key ({@code `} by default) and its wheel ({@link EyeWheel}). Tap: the pattern shows or hides. Hold: the
 * wheel opens, the left eye's powers on the left, the right eye's on the right, Susanoo at the top; point at one and let
 * go to use it, or point past it, at the rim, for its other uses. Tapped twice, it repeats the last power. You keep walking while it's open. A power that charges
 * does so by itself, with a ring round the crosshair; a tap lets it go early.
 */
public final class MangekyoWheel extends Screen implements NoirmStyled {
    public static final KeyMapping KEY = new KeyMapping("key.noirm.mangekyo", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_GRAVE_ACCENT, CombatKeys.CATEGORY);
    /** Held this many ticks, the key opens the wheel. */
    private static final int HOLD = 4;
    /** Two taps this close together (ticks) are one double tap: the last power again. */
    private static final int TWICE = 5;
    private static final float GAP = 0.022f;
    private static final int RED = 0xFFD0202A;
    /** One character for each power and each second use, written large on its slice. */
    private static final Map<String, String> GLYPHS = Map.ofEntries(Map.entry("amaterasu", "照"), Map.entry("tsukuyomi", "月"),
            Map.entry("kamui", "威"), Map.entry("kamui_phase", "透"), Map.entry("kamui_warp", "渦"), Map.entry("kamui_release", "放"),
            Map.entry("kotoamatsukami", "別"), Map.entry("izanagi", "那"), Map.entry("kagutsuchi", "炎"), Map.entry("telekinesis", "掌"),
            Map.entry("ohirume", "日"), Map.entry("yatagarasu", "烏"), Map.entry("tokoyo", "常"), Map.entry("yasakani", "珠"),
            Map.entry("susanoo", "須"), Map.entry("own_flames_out", "消"), Map.entry("flames_out", "消"), Map.entry("clear_marks", "解"),
            Map.entry("ride", "乗"), Map.entry("still_all", "皆"), Map.entry("warp_self", "己"), Map.entry("open_store", "蔵"),
            Map.entry("wear", "纏"), Map.entry("arms", "替"), Map.entry("let_go", "解"), Map.entry("spear", "槍"), Map.entry("thorns", "棘"), Map.entry("call", "召"), Map.entry("scatter", "散"));

    private record Place(EyeWheel.Slice slice, float from, float to) {}

    private static int held;
    private static boolean opened;
    /** Ticks since a tap that may still become a double tap; -1: none. */
    private static int sinceTap = -1;

    private List<Place> places = List.of();
    private int color = 0xFF000000 | RED;
    private final long born = Anim.now();
    private final HoverTracker hover = new HoverTracker();
    private int picked = -1;
    /** Which use on the rim is pointed at; -1 is the power itself. */
    private int rim = -1;
    private boolean ready;
    private float spin;

    private MangekyoWheel() {
        super(Component.translatable("screen.noirm.mangekyo_wheel"));
        NoirmNetwork.sendToServer(new EyeWheel.Press(EyeWheel.Press.HELD));
    }

    /** Turned to from the wheel of paths ({@link com.noirm.client.rinnegan.PathWheel}); Tab turns back. */
    public static void show() {
        Minecraft.getInstance().setScreen(new MangekyoWheel());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_TAB && com.noirm.client.rinnegan.ClientRinne.has()) {
            Minecraft.getInstance().setScreen(new com.noirm.client.rinnegan.PathWheel());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** The server's answer: what is on the wheel now. */
    public static void receive(EyeWheel.Shown shown) {
        if (Minecraft.getInstance().screen instanceof MangekyoWheel wheel) {
            wheel.lay(shown);
        }
    }

    /** Susanoo takes the top; each eye's powers share its own side. */
    private void lay(EyeWheel.Shown shown) {
        List<Place> out = new ArrayList<>();
        List<EyeWheel.Slice> left = shown.slices().stream().filter(s -> s.eye() == 0).toList();
        List<EyeWheel.Slice> right = shown.slices().stream().filter(s -> s.eye() == 1).toList();
        EyeWheel.Slice both = shown.slices().stream().filter(s -> s.eye() == 2).findFirst().orElse(null);
        float half = both == null ? 0 : Mth.PI / 6;
        if (both != null) {
            out.add(new Place(both, -Mth.HALF_PI - half, -Mth.HALF_PI + half));
        }
        share(out, right, -Mth.HALF_PI + half, Mth.HALF_PI);
        share(out, left, 1.5f * Mth.PI - half, Mth.HALF_PI);
        places = out;
        color = 0xFF000000 | shown.color();
        ready = true;
    }

    private static void share(List<Place> out, List<EyeWheel.Slice> slices, float from, float to) {
        for (int i = 0; i < slices.size(); i++) {
            float a = from + (to - from) * i / slices.size(), b = from + (to - from) * (i + 1) / slices.size();
            out.add(new Place(slices.get(i), Math.min(a, b), Math.max(a, b)));
        }
    }

    // ---------------------------------------------------------------- the shape

    private float outer() {
        return Math.min(Math.min(width * 0.3f, height * 0.33f), 150);
    }

    private float cx() {
        return width / 2f;
    }

    private float cy() {
        return height * 0.38f;
    }

    private void point(double mouseX, double mouseY) {
        float dx = (float) mouseX - cx(), dy = (float) mouseY - cy();
        float d = Mth.sqrt(dx * dx + dy * dy), r = outer();
        picked = -1;
        rim = -1;
        if (d < r * 0.33f) {
            return;
        }
        float at = (float) Mth.atan2(dy, dx);
        for (int i = 0; i < places.size(); i++) {
            Place p = places.get(i);
            if (inside(at, p) || inside(at + Mth.TWO_PI, p) || inside(at - Mth.TWO_PI, p)) {
                picked = i;
                int uses = p.slice().rims().size();
                if (d > r * 0.86f && uses > 0) {
                    float[] band = band(p, uses);
                    float a = inside(at, p) ? at : inside(at + Mth.TWO_PI, p) ? at + Mth.TWO_PI : at - Mth.TWO_PI;
                    rim = Mth.clamp((int) ((a - band[0]) / (band[1] - band[0]) * uses), 0, uses - 1);
                }
                return;
            }
        }
    }

    /** From where to where a slice's uses lie along the rim: one sits in the middle, several share the slice. */
    private static float[] band(Place p, int uses) {
        float mid = (p.from() + p.to()) / 2, half = Math.min((p.to() - p.from()) / 2 - GAP, 0.34f * uses);
        return new float[] {mid - half, mid + half};
    }

    private static boolean inside(float at, Place p) {
        return at >= p.from() && at < p.to();
    }

    private static String key(ResourceLocation id) {
        return id.getPath().substring(id.getPath().lastIndexOf('/') + 1);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        com.noirm.time.TimeFlow.set(0.5f); // playing alone, the world waits a little while you choose
        point(mouseX, mouseY);
        float t = Anim.clamp01((Anim.now() - born) / 190f);
        float grow = 0.55f + 0.45f * Anim.easeOutBack(t), alpha = Anim.easeOutCubic(t);
        g.fill(0, 0, width, height, Theme.alpha(0xFF0A0204, 0.42f * alpha));
        float cx = cx(), cy = cy(), r = outer() * grow;
        IrisArt.halo(g, cx, cy, r * 0.9f, r * 1.4f, Theme.alpha(color, 0.20f), color & 0xFFFFFF, alpha);
        for (int i = 0; i < places.size(); i++) {
            slice(g, cx, cy, r, i, alpha);
        }
        eye(g, cx, cy, r, alpha, partialTick);
        if (picked >= 0) {
            details(g, places.get(picked).slice(), alpha);
        } else {
            Component hint = Component.translatable(ready && places.isEmpty() ? "screen.noirm.mangekyo_wheel.empty" : "screen.noirm.mangekyo_wheel.hint",
                    KEY.getTranslatedKeyMessage());
            g.drawString(font, hint, Math.round(cx - font.width(hint) / 2f), Math.round(cy() + outer() + 10), Theme.alpha(Theme.TEXT_DIM, alpha), true);
        }
    }

    private void slice(GuiGraphics g, float cx, float cy, float r, int i, float alpha) {
        Place p = places.get(i);
        EyeWheel.Slice s = p.slice();
        boolean usable = s.why().isEmpty() && s.cooldown() <= 0;
        boolean on = picked == i && rim < 0;
        float hv = hover.get(i, on);
        int tint = s.eye() == 2 ? color : RED;
        float a0 = p.from() + GAP, a1 = p.to() - GAP;
        float push = r * 0.03f * hv;
        float in = r * 0.36f, out = r * (s.rims().isEmpty() ? 0.98f : 0.84f) + push;
        int dark = usable ? 0xFF160A0E : 0xFF121013;
        IrisArt.wedge(g, cx, cy, in, out, a0, a1, Theme.alpha(Theme.mix(dark, tint, usable ? 0.22f + 0.4f * hv : 0.05f + 0.08f * hv), 0.90f),
                Theme.alpha(Theme.mix(dark, tint, usable ? 0.06f + 0.30f * hv : 0.03f), 0.90f), alpha);
        IrisArt.wedge(g, cx, cy, out - r * 0.018f, out, a0, a1, Theme.mix(usable ? tint : 0xFF4A4448, 0xFFFFFFFF, 0.35f * hv),
                Theme.mix(usable ? tint : 0xFF4A4448, 0xFFFFFFFF, 0.35f * hv), alpha * (usable ? 0.95f : 0.6f));
        if (s.cooldown() > 0) { // what's left of its rest, filling back from the eye outwards
            float left = Mth.clamp((s.cooldown() - (Anim.now() - born) / 50f) / s.maxCooldown(), 0f, 1f);
            IrisArt.wedge(g, cx, cy, in, in + (out - in) * left, a0, a1, 0xB0000000, 0xB0000000, alpha);
        }
        float mid = (p.from() + p.to()) / 2;
        float mx = cx + Mth.cos(mid) * (in + out) / 2, my = cy + Mth.sin(mid) * (in + out) / 2;
        int ink = usable ? Theme.mix(0xFFE8D8D0, 0xFFFFFFFF, hv) : 0xFF80767A;
        float scale = Math.max(1f, Math.round(r / 42f * 2) / 2f);
        glyph(g, font, GLYPHS.getOrDefault(key(s.id()), "眼"), mx, my - 5, scale * (1 + 0.12f * hv), ink, alpha);
        Component name = Sharingan.jutsuName(s.id());
        float small = Ui.smallScale();
        float room = Math.min(r * 0.56f, (p.to() - p.from()) * r * 0.6f + 6);
        int colon = name.getString().indexOf(": ");
        if (colon > 0 && font.width(name) * small > room) {
            name = Component.literal(name.getString().substring(colon + 2)); // "Kamui: Release" is "Release" in a narrow slice
        }
        name = Ui.fit(font, name, Math.round(room / small));
        Ui.small(g, font, name, Math.round(mx - font.width(name) * small / 2), Math.round(my + 4 * scale - 1), small, Theme.alpha(ink, alpha));
        float[] band = band(p, s.rims().size());
        for (int u = 0; u < s.rims().size(); u++) {
            EyeWheel.Slice.Rim use = s.rims().get(u);
            float hr = hover.get(100 + i * 10 + u, picked == i && rim == u);
            float rimIn = r * 0.865f + push, rimOut = r + r * 0.04f * hr + push;
            float w = (band[1] - band[0]) / s.rims().size(), w0 = band[0] + w * u + (u > 0 ? GAP / 2 : 0), w1 = band[0] + w * (u + 1) - (u < s.rims().size() - 1 ? GAP / 2 : 0);
            boolean can = use.why().isEmpty();
            IrisArt.wedge(g, cx, cy, rimIn, rimOut, w0, w1, Theme.alpha(Theme.mix(0xFF1A1014, tint, can ? 0.25f + 0.5f * hr : 0.05f), 0.92f),
                    Theme.alpha(Theme.mix(0xFF1A1014, tint, can ? 0.10f + 0.5f * hr : 0.05f), 0.92f), alpha);
            float at = (w0 + w1) / 2;
            glyph(g, font, GLYPHS.getOrDefault(use.name(), "二"), cx + Mth.cos(at) * (rimIn + rimOut) / 2, cy + Mth.sin(at) * (rimIn + rimOut) / 2,
                    Math.max(1f, small), can ? Theme.mix(0xFFC8B4AC, 0xFFFFFFFF, hr) : 0xFF6A6266, alpha);
        }
    }

    public static void glyph(GuiGraphics g, Font font, String text, float x, float y, float scale, int color, float alpha) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1f);
        g.pose().translate(-font.width(text) / 2f, -4f, 0);
        g.drawString(font, text, 0, 0, Theme.alpha(color, Math.max(0.05f, alpha)), true);
        g.pose().popPose();
    }

    /** The user's own pattern in the middle, turning faster while something is picked; it darkens as the eyes wear out. */
    private void eye(GuiGraphics g, float cx, float cy, float r, float alpha, float partialTick) {
        EyeSync.EyeState eyes = ClientEyes.state();
        spin += (picked >= 0 ? 4.2f : 1.1f) * Minecraft.getInstance().getDeltaFrameTime();
        float size = r * 0.29f;
        IrisArt.halo(g, cx, cy, size * 0.8f, size * 1.18f, 0xFF050203, 0x00050203, alpha);
        MangekyoEffects.drawPattern(g, cx, cy, Math.round(size * 2), eyes.pattern(), spin, alpha);
        PowerPackets.SyncPowers powers = ClientPowers.get();
        if (powers != null && !powers.eternal()) { // the strain, as a ring round it
            float strain = Mth.clamp(powers.mangekyoStrain() / 100f, 0f, 1f);
            IrisArt.wedge(g, cx, cy, size * 1.06f, size * 1.12f, -Mth.HALF_PI, -Mth.HALF_PI + Mth.TWO_PI, 0x60000000, 0x60000000, alpha);
            if (strain > 0.01f) {
                int c = strain < 0.6f ? 0xFFB08048 : strain < 0.85f ? 0xFFE08030 : 0xFFE03030;
                IrisArt.wedge(g, cx, cy, size * 1.06f, size * 1.12f, -Mth.HALF_PI, -Mth.HALF_PI + Mth.TWO_PI * strain, c, c, alpha);
            }
        }
    }

    /** Below the wheel: its name, what the name means, what it does and what it costs. */
    private void details(GuiGraphics g, EyeWheel.Slice s, float alpha) {
        String key = key(s.id());
        MutableComponent title = Sharingan.jutsuName(s.id()).copy();
        EyeWheel.Slice.Rim use = rim < 0 || rim >= s.rims().size() ? null : s.rims().get(rim);
        Component gloss = Component.translatable(use != null ? "wheel.noirm.second." + use.name() : "wheel.noirm.gloss." + key);
        List<net.minecraft.util.FormattedCharSequence> lines = use != null ? List.of()
                : font.split(Component.translatable("wheel.noirm.desc." + key), Math.min(300, width - 32));
        Component state;
        int ink = Theme.TEXT_DIM;
        if (use != null && !use.why().isEmpty()) {
            state = Component.translatable(use.why());
            ink = 0xFFE05048;
        } else if (!s.why().isEmpty()) {
            state = Component.translatable(s.why(), s.rest());
            ink = 0xFFE05048;
        } else if (s.cooldown() > 0 && use == null) {
            state = Component.translatable("wheel.noirm.why.cooldown", Math.max(1, Mth.ceil((s.cooldown() - (Anim.now() - born) / 50f) / 20f)));
            ink = 0xFFE0A048;
        } else {
            state = Component.translatable(s.strain() > 0 ? "wheel.noirm.cost" : "wheel.noirm.cost_eternal", s.cost(), Math.round(s.strain()));
        }
        int tw = font.width(title) + 7 + font.width(gloss);
        int w = Math.max(tw, font.width(state));
        for (var line : lines) {
            w = Math.max(w, font.width(line));
        }
        int h = 12 + lines.size() * 10 + 10, left = Math.round(cx() - w / 2f);
        // over the hotbar, never on it: the panel keeps the text readable whatever is behind
        int y = Math.min(Math.round(cy() + outer() + 12), height - h - 8);
        IrisArt.plate(g, left - 9, y - 7, w + 18, h + 12, s.eye() == 2 ? color : RED, alpha);
        int tx = Math.round(cx() - tw / 2f);
        g.drawString(font, title, tx, y, Theme.alpha(0xFFFFFFFF, alpha), true);
        g.drawString(font, gloss, tx + font.width(title) + 7, y, Theme.alpha(Theme.mix(s.eye() == 2 ? color : RED, 0xFFFFFFFF, 0.4f), alpha), true);
        y += 12;
        for (var line : lines) {
            g.drawString(font, line, Math.round(cx() - font.width(line) / 2f), y, Theme.alpha(0xFFD8CCC8, alpha), true);
            y += 10;
        }
        g.drawString(font, state, Math.round(cx() - font.width(state) / 2f), y + 1, Theme.alpha(ink, alpha), true);
    }

    // ---------------------------------------------------------------- picking

    private void choose() {
        if (picked >= 0 && picked < places.size()) {
            NoirmNetwork.sendToServer(new EyeWheel.Pick(places.get(picked).slice().id(), rim));
            UiSounds.click();
        }
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (KEY.matches(keyCode, scanCode)) {
            choose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (KEY.matchesMouse(button)) {
            choose();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        point(mouseX, mouseY);
        if (picked >= 0) {
            choose();
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------------------------------------------------------------- the key, the legs, the charge

    /** Something the wheel started is still charging: how far along (0–1), else -1. */
    private static float charging(float partialTick) {
        PowerPackets.SyncPowers powers = ClientPowers.get();
        if (powers == null || powers.castingSlot() != JutsuCaster.WHEEL_SLOT || powers.castingMax() <= 0) {
            return -1;
        }
        return Mth.clamp((powers.castingTicks() + ClientPowers.ticksSinceSync() + partialTick) / powers.castingMax(), 0f, 1f);
    }

    static void drawCharge(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        float at = charging(partialTick);
        if (at < 0 || Minecraft.getInstance().options.hideGui) {
            return;
        }
        float cx = width / 2f, cy = height / 2f;
        IrisArt.wedge(g, cx, cy, 11, 13.5f, 0, Mth.TWO_PI, 0x70000000, 0x70000000, 1);
        IrisArt.wedge(g, cx, cy, 11, 13.5f, -Mth.HALF_PI, -Mth.HALF_PI + Mth.TWO_PI * at, RED, 0xFFFF6A5A, 1);
        Component hint = Component.translatable("hud.noirm.mangekyo_wheel.let_go", KEY.getTranslatedKeyMessage());
        Font font = Minecraft.getInstance().font;
        g.drawString(font, hint, Math.round(cx - font.width(hint) / 2f), Math.round(cy + 18), 0xC0FFFFFF, true);
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class MangekyoWheelKeys {
        private MangekyoWheelKeys() {}

        @SubscribeEvent
        public static void wheelTick(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.phase != TickEvent.Phase.END || mc.player == null) {
                return;
            }
            boolean pressed = false;
            if (WhiteSight.takesKey()) { // sneaking with an open Byakugan too: the key is its focus
                while (KEY.consumeClick()) {
                    continue;
                }
                held = 0;
                sinceTap = -1;
                opened = false;
                return;
            }
            while (KEY.consumeClick()) {
                pressed = true;
            }
            if (mc.screen != null) {
                held = 0;
                return;
            }
            if (KEY.isDown()) {
                boolean rings = com.noirm.client.rinnegan.ClientRinne.has() || com.noirm.client.rinnegan.ClientRinne.state().choosing();
                if (++held == HOLD && (rings || ClientEyes.state().mangekyo()) && charging(0) < 0) {
                    opened = true;
                    mc.setScreen(com.noirm.client.rinnegan.ClientRinne.has() ? new com.noirm.client.rinnegan.PathWheel()
                            : rings ? new com.noirm.client.rinnegan.RinneChoice() : new MangekyoWheel());
                }
                return;
            }
            if ((held > 0 || pressed) && !opened) {
                if (charging(0) >= 0) { // letting a charge go can't wait to see whether a second tap follows
                    NoirmNetwork.sendToServer(new EyeWheel.Press(EyeWheel.Press.TAP));
                } else if (sinceTap >= 0) {
                    sinceTap = -1;
                    NoirmNetwork.sendToServer(new EyeWheel.Press(EyeWheel.Press.TWICE));
                } else {
                    sinceTap = 0;
                }
            } else if (sinceTap >= 0 && ++sinceTap > TWICE) {
                sinceTap = -1;
                NoirmNetwork.sendToServer(new EyeWheel.Press(EyeWheel.Press.TAP));
            }
            held = 0;
            opened = false;
        }

        /** The wheel doesn't stop your legs: the movement keys are read past the screen. */
        @SubscribeEvent
        public static void wheelLegs(MovementInputUpdateEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (!(mc.screen instanceof MangekyoWheel || mc.screen instanceof com.noirm.client.rinnegan.PathWheel)) {
                return;
            }
            Input in = event.getInput();
            in.up = down(mc, mc.options.keyUp);
            in.down = down(mc, mc.options.keyDown);
            in.left = down(mc, mc.options.keyLeft);
            in.right = down(mc, mc.options.keyRight);
            in.jumping = down(mc, mc.options.keyJump);
            in.shiftKeyDown = down(mc, mc.options.keyShift);
            in.forwardImpulse = in.up == in.down ? 0 : in.up ? 1 : -1;
            in.leftImpulse = in.left == in.right ? 0 : in.left ? 1 : -1;
            if (in.shiftKeyDown) {
                in.forwardImpulse *= 0.3f;
                in.leftImpulse *= 0.3f;
            }
        }

        private static boolean down(Minecraft mc, KeyMapping key) {
            InputConstants.Key bound = key.getKey();
            return bound.getType() == InputConstants.Type.KEYSYM && bound.getValue() != InputConstants.UNKNOWN.getValue()
                    && InputConstants.isKeyDown(mc.getWindow().getWindow(), bound.getValue());
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MangekyoWheelRegistration {
        private MangekyoWheelRegistration() {}

        @SubscribeEvent
        public static void registerWheelKey(RegisterKeyMappingsEvent event) {
            event.register(KEY);
        }

        @SubscribeEvent
        public static void registerWheelOverlay(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("mangekyo_charge", MangekyoWheel::drawCharge);
        }
    }
}
