package com.noirm.client.rinnegan;

import com.mojang.blaze3d.platform.InputConstants;
import com.noirm.Noirm;
import com.noirm.client.ClientPowers;
import com.noirm.client.CombatKeys;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.entity.SparringNinja;
import com.noirm.network.NoirmNetwork;
import com.noirm.rinnegan.RinneCentre;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinneMastery;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.client.settings.IKeyConflictContext;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * The Centre as you play it ({@link RinneCentre}): the belt becomes the wheel. 1 to 7 turn to a path, the mouse wheel goes on to the next,
 * 8 and 9 are the eyes' own powers, the left button is the path's first power and the right one its second, tapped or held. Beside the bar
 * stands what they do. The feet never quite touch the ground.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class CentreView {
    private static final IKeyConflictContext WITH_RINGS = new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            return KeyConflictContext.IN_GAME.isActive() && ClientRinne.open();
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return false;
        }
    };
    /** Shares its key with "swap hands": with open rings it is this one's. */
    public static final KeyMapping KEY = new KeyMapping("key.noirm.path_centre", WITH_RINGS, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F, CombatKeys.CATEGORY);
    /** How far over the ground the feet hang. */
    private static final double HANGS = 0.42;

    private static float in, inBefore;
    private static RinnePath shown;
    private static int since;
    private static boolean first, second;
    private static final boolean[] OWN = new boolean[2];
    /** Whether they have found the way here since the game was started. */
    private static boolean found;

    /** What the rings said last, and when (client ticks). */
    private static Component word;
    private static int worded;
    /** The last tick at which there was somewhere of ours to write it. */
    private static int seenAt = -100;

    private CentreView() {}

    public static void word(com.noirm.rinnegan.RinneScreens.Word said) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (mc.player.tickCount - seenAt > 5) { // no eyes in the corner, no bar: where the game writes such things
            mc.player.displayClientMessage(said.text(), true);
            return;
        }
        word = said.text();
        worded = mc.player.tickCount;
    }

    /** What the rings said, small: from {@code x} to the right, or round it. */
    static void word(GuiGraphics g, Font font, float x, float y, boolean middle, float partial) {
        Minecraft mc = Minecraft.getInstance();
        seenAt = mc.player.tickCount;
        float age = mc.player.tickCount - worded + partial;
        if (word == null || age < 0 || age > 90) {
            return;
        }
        float alpha = Math.min(1f, age / 4f) * Mth.clamp((90 - age) / 14f, 0f, 1f), s = Ui.smallScale(), w = font.width(word) * s;
        if (alpha > 0.03f) {
            int left = Math.round(middle ? x - w / 2 : x), at = Math.round(y + (1 - Math.min(1f, age / 4f)) * 3);
            g.fill(left - 4, at - 2, left + Math.round(w) + 4, at + 10, Theme.alpha(0xFF0A0716, 0.62f * alpha));
            g.fill(left - 4, at + 9, left + Math.round(w) + 4, at + 10, Theme.alpha(0xFF000000 | ClientRinne.path().color(), 0.8f * alpha));
            Ui.small(g, font, word, left, at, s, Theme.alpha(0xFFF2ECFF, alpha));
        }
    }

    /** Does {@code body} stand in the Centre? */
    public static boolean in(LivingEntity body) {
        return (look(body) & RinneCentre.LOOK) != 0;
    }

    private static int look(LivingEntity body) {
        return body instanceof SparringNinja ninja ? ninja.mangekyoLook() : body instanceof Player ? ClientPowers.mangekyoLook(body.getId()) : 0;
    }

    static RinnePath path(LivingEntity body) {
        return com.noirm.rinnegan.Rinnegan.ringPath(look(body));
    }

    /** Flying on the Warriors' jets. */
    public static boolean jets(LivingEntity body) {
        return JetsLayer.burn(body) > 0.45f;
    }

    /** The local player does. */
    public static boolean on() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && ClientRinne.open() && in(mc.player);
    }

    /** The bar stands instead of the belt, and instead of the eyes in the corner. */
    public static boolean bar() {
        return in > 0.5f;
    }

    static boolean found() {
        return found;
    }

    /** The left button, the right one, and the keys 8 and 9, as {@link PathWheel} asks them (the eyes' own two are 2 and 3). */
    static boolean down(int which) {
        return which == 0 ? first : which == 1 ? second : OWN[which - 2];
    }

    static void turn(int path) {
        if (path != ClientRinne.path().ordinal()) {
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.TURN, path));
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.RINNE_TURN.get(), RinnePath.byId(path).tone() + 0.35f, 0.35f));
        }
        since = 0;
    }

    // ---------------------------------------------------------------- the keys

    /** Before the game looks at its own keys. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void centreKeys(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.START || mc.player == null) {
            return;
        }
        boolean open = ClientRinne.open(), on = on();
        while (KEY.consumeClick()) {
            if (open && mc.screen == null) {
                NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.CENTRE, on ? 0 : 1));
                found = true;
            }
        }
        if (open && mc.options.keySwapOffhand.same(KEY)) {
            while (mc.options.keySwapOffhand.consumeClick()) {
                continue;
            }
        }
        boolean plays = on && mc.screen == null;
        first = plays && mc.options.keyAttack.isDown();
        second = plays && mc.options.keyUse.isDown();
        for (int slot = 0; slot < 9; slot++) {
            KeyMapping key = mc.options.keyHotbarSlots[slot];
            if (slot >= 7) {
                OWN[slot - 7] = plays && key.isDown();
            }
            while (plays && key.consumeClick()) {
                if (slot < 7) {
                    turn(slot);
                }
            }
        }
        if (on) {
            lift(mc.player);
        }
    }

    /** The game takes flight away from whoever touches the ground, or taps twice: the Centre doesn't. */
    private static void lift(LocalPlayer player) {
        if (!player.getAbilities().mayfly) {
            return; // (knocked out of the air)
        }
        player.getAbilities().flying = true;
        if (player.onGround()) {
            player.setOnGround(false);
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x, Math.max(v.y, 0.09), v.z);
        }
    }

    @SubscribeEvent
    public static void centreTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        inBefore = in;
        in = Mth.clamp(in + (on() ? 0.16f : -0.2f), 0f, 1f);
        since++;
        if (shown != ClientRinne.path()) {
            shown = ClientRinne.path();
            since = 0;
        }
        if (mc.player != null && on()) {
            hang(mc, mc.player);
        }
        if (mc.level != null) {
            for (Player player : mc.level.players()) {
                if (in(player)) {
                    JetsLayer.trail(mc, player);
                }
            }
        }
    }

    private static void hang(Minecraft mc, LocalPlayer player) {
        if (!player.getAbilities().flying) {
            return;
        }
        Vec3 v = player.getDeltaMovement();
        double over = over(player), up = v.y;
        boolean rises = player.input.jumping, sinks = player.input.shiftKeyDown;
        if (over < 1.1 && !rises) { // near the ground they hang over it, and breathe
            double want = (sinks ? 0.2 : HANGS + 0.05 * Mth.sin(player.tickCount * 0.09f)) - over;
            up = sinks && over > 0.5 ? up : Mth.clamp(want * 0.22, -0.12, 0.2);
        }
        if (player.horizontalCollision && !sinks && player.input.getMoveVector().lengthSquared() > 0.01f && step(player)) {
            up = Math.max(up, 0.30); // a step, a fence, a low wall: over it
        }
        if (over > RinneCentre.LOW && up > 0 && ClientRinne.rings(RinnePath.DEVA) < RinneCentre.FREE_RINGS) {
            up = 0.02 * Mth.sin(player.tickCount * 0.09f);
        }
        player.setDeltaMovement(v.x, up, v.z);
        player.fallDistance = 0;
        if (over < 4 && player.tickCount % 3 == 0) {
            BlockFlight.hover(player, 0.12f);
        }
    }

    /** Is there room over what stands in the way? */
    private static boolean step(LocalPlayer player) {
        Vec3 way = Vec3.directionFromRotation(0, player.getYRot()).scale(player.input.forwardImpulse).add(Vec3.directionFromRotation(0, player.getYRot() - 90).scale(player.input.leftImpulse));
        return way.lengthSqr() > 0.01 && player.level().noCollision(player, player.getBoundingBox().move(way.normalize().scale(0.4).add(0, 1.25, 0)));
    }

    private static double over(LocalPlayer player) {
        double least = 60;
        for (int i = 0; i < 5; i++) {
            Vec3 from = player.position().add(i == 0 ? 0 : (i % 2 == 0 ? 0.28 : -0.28), 0.4, i == 0 ? 0 : i < 3 ? 0.28 : -0.28);
            HitResult hit = player.level().clip(new ClipContext(from, from.add(0, -60, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
            least = Math.min(least, player.getY() - hit.getLocation().y);
        }
        return least;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void centreClicks(InputEvent.InteractionKeyMappingTriggered event) {
        if (on()) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void centreScroll(InputEvent.MouseScrollingEvent event) {
        if (on() && Minecraft.getInstance().screen == null && event.getScrollDelta() != 0) {
            event.setCanceled(true);
            turn(Math.floorMod(ClientRinne.path().ordinal() - (int) Math.signum(event.getScrollDelta()), RinnePath.values().length));
        }
    }

    // ---------------------------------------------------------------- the bar

    @SubscribeEvent
    public static void centreBelt(RenderGuiOverlayEvent.Pre event) {
        if (in > 0.5f && (event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id()) || event.getOverlay().id().equals(VanillaGuiOverlay.ITEM_NAME.id()))) {
            event.setCanceled(true);
        }
    }

    static void bar(GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        float come = Mth.lerp(partial, inBefore, in);
        if (come <= 0.01f || mc.player == null || mc.options.hideGui || WheelDream.playing()) {
            return;
        }
        come = come * come * (3 - 2 * come);
        float time = mc.player.tickCount + partial, step = 21.5f, r = 8.6f, whole = step * 8 + 9, x0 = width / 2f - whole / 2f, y = height - 12 + (1 - come) * 26;
        RinnePath now = ClientRinne.path();
        IrisArt.halo(g, width / 2f, y + 4, 0, whole * 0.66f, 0x500A0716, 0x000A0716, come);
        for (int i = 0; i < 9; i++) {
            boolean path = i < 7, on = path && now.ordinal() == i;
            float x = x0 + i * step + (path ? 0 : 9), lift = on ? 2.6f + 0.6f * Mth.sin(time * 0.12f) : 0, size = on ? r * 1.24f : r;
            int tint = path ? 0xFF000000 | RinnePath.byId(i).color() : i == 7 ? 0xFFCDBEFF : 0xFFFFC98A;
            boolean both = ClientRinne.state().which() == RinneData.Eyes.BOTH, one = ClientRinne.state().which() == RinneData.Eyes.ONE, there = path || both || one;
            if (on) {
                IrisArt.halo(g, x, y - lift, size * 0.7f, size * 2.1f, Theme.alpha(tint, 0.55f), Theme.alpha(tint, 0f), come);
            }
            IrisArt.halo(g, x, y - lift, 0, size, on ? 0xFF1C1432 : 0xE6100B1E, on ? 0xFF120C24 : 0xE60A0716, come);
            RinneArt.ring(g, x, y - lift, size, on ? 1.3f : 0.8f, i, on ? time * 0.02f : 0f, on ? Theme.mix(tint, 0xFFFFFFFF, 0.35f) : Theme.mix(tint, 0xFF30283E, 0.45f), come);
            for (int which = 0; which < (path ? 2 : 1); which++) { // what still rests: an arc that comes back
                float rest = path ? ClientRinne.rest(RinnePath.byId(i), which) : both ? ClientRinne.ownRests(i - 7) : i == 7 ? (ClientRinne.trades() > 0 ? 0 : ClientRinne.tradeRests()) : DoorWheel.rest();
                if (rest > 0) {
                    float a0 = path ? Mth.HALF_PI + which * Mth.PI : -Mth.HALF_PI, all = path ? Mth.PI : Mth.TWO_PI;
                    IrisArt.wedge(g, x, y - lift, size + 0.6f, size + 2.4f, a0, a0 + all, 0xA0080510, 0xA0080510, come);
                    IrisArt.wedge(g, x, y - lift, size + 0.6f, size + 2.4f, a0, a0 + all * (1 - rest), 0xFF8C80AC, 0xFF8C80AC, come);
                }
            }
            int sign = path ? i : both ? (i == 7 ? Signs.SHADOWS : Signs.STAR) : i == 7 ? Signs.TRADE : Signs.DOOR;
            Signs.draw(g, sign, x, y - lift, size * 1.5f, Theme.mix(tint, 0xFFFFFFFF, on ? 0.7f : 0.3f), come * (there ? on ? 1f : 0.85f : 0.2f));
            if (path) { // five rings of practice, as five small marks
                int rings = ClientRinne.rings(RinnePath.byId(i));
                for (int k = 0; k < 5; k++) {
                    float a = Mth.HALF_PI + (k - 2) * -0.42f;
                    IrisArt.halo(g, x + Mth.cos(a) * (size - 0.2f), y - lift + Mth.sin(a) * (size - 0.2f), 0, 1.0f, k < rings ? 0xFFFFFFFF : 0xFF2A2338, k < rings ? tint : 0xFF2A2338, come);
                }
            }
            if (path && i == RinnePath.PRETA.ordinal()) {
                RinneHud.hoard(g, mc, x, y - lift, size + 2.6f, partial);
            }
            if (i == 7 && one) { // the places the eye can still trade
                for (int k = 0; k < ClientRinne.mostTrades(); k++) {
                    IrisArt.halo(g, x + (k - (ClientRinne.mostTrades() - 1) / 2f) * 4.4f, y + size + 1.5f, 0, 1.3f, k < ClientRinne.trades() ? 0xFFF1EBFF : 0xFF4A4266, k < ClientRinne.trades() ? 0xFFCDBEFF : 0xFF4A4266, come);
                }
            }
            Component key = mc.options.keyHotbarSlots[i].getTranslatedKeyMessage();
            Ui.small(g, mc.font, key, Math.round(x - size + 0.5f), Math.round(y - lift - size - 1), Ui.smallScale(), Theme.alpha(on ? 0xFFFFFFFF : 0xFFA79CC0, come));
        }
        what(g, mc.font, now, 0, x0 - r - 12, y, come, true);
        what(g, mc.font, now, 1, x0 + whole + r + 12, y, come, false);
        word(g, mc.font, width / 2f, height - 82, true, partial);
        float name = Mth.clamp((70 - since - partial) / 16f, 0f, 1f) * come;
        if (name > 0.03f) { // the path just turned to
            Component title = Component.translatable("path.noirm." + now.key());
            g.drawString(mc.font, title, Math.round(width / 2f - mc.font.width(title) / 2f), height - 66, Theme.alpha(Theme.mix(0xFF000000 | now.color(), 0xFFFFFFFF, 0.4f), name), true);
        }
    }

    /** What one of the two buttons does here: its sign, the word, and what comes of holding it. */
    private static void what(GuiGraphics g, Font font, RinnePath path, int which, float x, float y, float come, boolean left) {
        boolean rests = ClientRinne.restTicks(path, which) > 0, held = ClientRinne.holding() == path.ordinal() * 2 + which;
        int tint = Theme.mix(0xFF000000 | path.color(), 0xFFFFFFFF, held ? 0.9f : 0.45f);
        float s = Ui.smallScale();
        Component tap = Component.translatable("path.noirm." + path.key() + (which == 0 ? ".tap0" : ".tap1")), hold = Component.translatable("path.noirm." + path.key() + (which == 0 ? ".hold0" : ".hold1"));
        int fade = rests ? 0xFF8E86A0 : 0xFFF2ECFF;
        float mx = left ? x - 7 : x;
        mouse(g, mx, y - 5, which, tint, come);
        float tx = left ? mx - 5 : mx + 12;
        Component one = rests ? tap.copy().append(" " + Mth.ceil(ClientRinne.restTicks(path, which) / 20f) + "s") : tap;
        float room = (left ? tx : g.guiWidth() - tx) - 4, fits = Math.min(1f, room / Math.max(1, font.width(one)));
        if (fits < 1) { // a long word on a small screen
            Ui.small(g, font, one, Math.round(left ? tx - font.width(one) * fits : tx), Math.round(y - 8), fits, Theme.alpha(fade, come));
        } else {
            g.drawString(font, one, Math.round(left ? tx - font.width(one) : tx), Math.round(y - 9), Theme.alpha(fade, come), true);
        }
        if (!hold.getString().isEmpty()) {
            int waits = path == RinnePath.OUTER && which == 1 ? ClientRinne.huskTicks() : 0;
            Component two = Component.translatable("hud.noirm.centre.hold", waits > 0 ? hold.copy().append(" " + Mth.ceil(waits / 20f) + "s") : hold);
            s = Math.min(s, room / Math.max(1, font.width(two)));
            Ui.small(g, font, two, Math.round(left ? tx - font.width(two) * s : tx), Math.round(y + 2), s, Theme.alpha(rests ? 0xFF6E6680 : waits > 0 ? 0xFF8E86A0 : 0xFFB9AED2, come));
        }
    }

    /** A little mouse with one of its two buttons lit. */
    static void mouse(GuiGraphics g, float x, float y, int which, int tint, float alpha) {
        int x0 = Math.round(x), y0 = Math.round(y), line = Theme.alpha(0xFFD8CFEA, alpha), dark = Theme.alpha(0xFF120C22, 0.9f * alpha), lit = Theme.alpha(tint, alpha);
        g.fill(x0 + 1, y0, x0 + 6, y0 + 1, line);
        g.fill(x0 + 1, y0 + 9, x0 + 6, y0 + 10, line);
        g.fill(x0, y0 + 1, x0 + 1, y0 + 9, line);
        g.fill(x0 + 6, y0 + 1, x0 + 7, y0 + 9, line);
        g.fill(x0 + 1, y0 + 1, x0 + 6, y0 + 9, dark);
        g.fill(which == 0 ? x0 + 1 : x0 + 4, y0 + 1, which == 0 ? x0 + 3 : x0 + 6, y0 + 4, lit);
        g.fill(x0 + 1, y0 + 4, x0 + 6, y0 + 5, line);
        g.fill(x0 + 3, y0 + 1, x0 + 4, y0 + 4, line);
    }

    /** The hand and what it holds are out of the picture while nothing is done with them. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void centreHand(net.minecraftforge.client.event.RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (in > 0.5f && mc.player != null && !com.noirm.client.anim.HumanoidAnimator.inRinneGesture(mc.player)) {
            event.setCanceled(true);
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class CentreRegistration {
        private CentreRegistration() {}

        @SubscribeEvent
        public static void registerCentreKey(RegisterKeyMappingsEvent event) {
            event.register(KEY);
        }

        @SubscribeEvent
        public static void registerCentreBar(RegisterGuiOverlaysEvent event) {
            event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "centre_bar", (gui, g, partial, width, height) -> bar(g, partial, width, height));
        }
    }
}
