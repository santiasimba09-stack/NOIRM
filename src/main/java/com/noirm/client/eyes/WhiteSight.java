package com.noirm.client.eyes;

import com.mojang.blaze3d.platform.InputConstants;
import com.noirm.Noirm;
import com.noirm.client.ClientPowers;
import com.noirm.client.ClientShinobiData;
import com.noirm.client.CombatKeys;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.ByakuganSight;
import com.noirm.dojutsu.HyugaPackets;
import com.noirm.dojutsu.SightReport;
import com.noirm.network.NoirmNetwork;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.VfxSettings;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.settings.IKeyConflictContext;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How the local player looks with an open Byakugan (docs/WAVE_BOTH_EYES.md "Byakugan sight"). Open, the world keeps its
 * colours. While the focus key is held it goes dark and chakra shines, and the longer it is held the farther the eye
 * reaches. A trained eye can leave the body: the key tapped twice closes the eyes, they open again in the focused state, and
 * the view flies through walls while the body stands where it was. What it looks like: {@link WhiteSightView}; the strip along
 * the top and the reading of a body: {@link WhiteSightHud}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class WhiteSight {
    /** Shares its key with the Mangekyō's wheel: that one steps back while this one is wanted ({@link #takesKey}). */
    private static final IKeyConflictContext WITH_THE_EYE_OPEN = new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            return KeyConflictContext.IN_GAME.isActive() && ClientPowers.localByakuganActive();
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return false;
        }
    };
    public static final KeyMapping FOCUS = new KeyMapping("key.noirm.byakugan_focus", WITH_THE_EYE_OPEN, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_GRAVE_ACCENT, CombatKeys.CATEGORY);

    /** Held this long (ticks) the eye starts to reach past the free range, this many blocks a tick. */
    static final int PUSH_AFTER = 40;
    static final float PUSH = 2.5f;
    /** Two taps this close together (ticks) leave the body. */
    private static final int TWICE = 7;
    /** Eyes closing, and opening again (ticks). */
    private static final int LIDS = 9;
    private static final float FLY = 0.75f, FLY_FAST = 2.2f;

    private enum Away { NO, CLOSING, OUT, RETURNING }

    /** What the server last read in the bodies around. */
    private static final Map<Integer, SightReport.Body> BODIES = new HashMap<>();
    /** Living things in reach, nearest to the view first. */
    private static List<LivingEntity> targets = List.of();
    private static int sinceTargets;

    /** The dark view, 0-1, eased; and how long the key has been held. */
    private static float dark, darkBefore;
    private static int heldFor, sinceTap = -1;
    private static boolean wasDown;
    private static int told, sinceWheel = 999;
    private static int toldAt;

    private static Away away = Away.NO;
    private static int lidTicks;
    private static Lens lens;
    private static CameraType before;
    private static boolean culled;
    private static float bodyYaw, bodyPitch;
    private static Vec3 speed = Vec3.ZERO;

    private static final class Lens extends Marker {
        Lens(ClientLevel level) {
            super(EntityType.MARKER, level);
        }

        @Override
        protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
            return 0f;
        }
    }

    private WhiteSight() {}

    // ---------------------------------------------------------------- asked by the pictures

    public static void seen(SightReport.Seen packet) {
        BODIES.clear();
        packet.bodies().forEach(b -> BODIES.put(b.id(), b));
    }

    /** What the eye reads in {@code entity}, or null. */
    public static SightReport.Body body(int entity) {
        return BODIES.get(entity);
    }

    static List<LivingEntity> targets() {
        return targets;
    }

    /** The dark view, 0-1. */
    public static float dark(float partial) {
        return Mth.lerp(partial, darkBefore, dark);
    }

    static float heldFor(float partial) {
        return heldFor + partial;
    }

    /** Has the view left the body? */
    public static boolean away() {
        return lens != null;
    }

    /** How far the lids are down, 0-1. */
    static float lids(float partial) {
        return switch (away) {
            case CLOSING, RETURNING -> Mth.clamp((lidTicks + partial) / LIDS, 0f, 1f);
            case OUT -> 1f - Mth.clamp((lidTicks + partial - 3) / LIDS, 0f, 1f);
            case NO -> lidTicks > 0 ? Mth.clamp((lidTicks - partial) / LIDS, 0f, 1f) : 0f;
        };
    }

    /** The Mangekyō's key belongs to the white eye right now. */
    static boolean takesKey() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && ClientPowers.localByakuganActive() && (away != Away.NO || heldFor > 0 || mine(player));
    }

    /** With a Mangekyō behind the same key, sneaking tells the two apart. */
    private static boolean mine(LocalPlayer player) {
        return !ClientEyes.state().mangekyo() || player.isShiftKeyDown() || !FOCUS.same(MangekyoWheel.KEY);
    }

    static float control() {
        var stats = ClientShinobiData.get();
        return stats == null ? 10f : stats.control();
    }

    /** The best this eye can do. */
    static double range() {
        var powers = ClientPowers.get();
        return powers == null ? Byakugan.SIGHT_RANGE : ByakuganSight.range(control(), powers.whiteLevel(), powers.sun());
    }

    /** How far it sees now: for nothing up to a hundred blocks, farther while the focus is held. */
    static double reach() {
        double range = range(), free = Math.min(range, ByakuganSight.FREE_RANGE);
        return away() ? range : Math.min(range, free + Math.max(0, heldFor - PUSH_AFTER) * PUSH);
    }

    /** Where the seeing is done from. */
    static Vec3 eye() {
        Minecraft mc = Minecraft.getInstance();
        return lens != null ? lens.position() : mc.player == null ? Vec3.ZERO : mc.player.getEyePosition();
    }

    /** How far the view has gone from the body, and how far it may. */
    static double gone() {
        Minecraft mc = Minecraft.getInstance();
        return lens == null || mc.player == null ? 0 : lens.position().distanceTo(mc.player.getEyePosition());
    }

    static double leash() {
        Minecraft mc = Minecraft.getInstance();
        var powers = ClientPowers.get();
        double drawn = (mc.options.getEffectiveRenderDistance() - 1) * 16.0;
        return powers == null ? 0 : Math.min(drawn, ByakuganSight.travel(powers.whiteLevel(), powers.sun()));
    }

    // ---------------------------------------------------------------- the key

    @SubscribeEvent
    public static void sightTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (event.phase != TickEvent.Phase.END || player == null || mc.level == null || mc.isPaused()) {
            return;
        }
        darkBefore = dark;
        sinceWheel++;
        boolean open = ClientPowers.localByakuganActive() && player.isAlive();
        boolean down = open && FOCUS.isDown() && (wasDown || mine(player));
        int presses = 0; // (a quick tap can come and go between two ticks; a held key repeats its click, which isn't one)
        while (FOCUS.consumeClick()) {
            presses++;
        }
        presses = !open || wasDown || !mine(player) ? 0 : down ? Math.max(1, presses) : presses;
        if (sinceTap >= 0 && ++sinceTap > TWICE) {
            sinceTap = -1;
        }
        if (presses > 0) {
            if (away == Away.OUT || away == Away.CLOSING) {
                back(false);
                sinceTap = -1;
            } else if (away == Away.NO && (sinceTap >= 0 || presses > 1)) {
                sinceTap = -1;
                leave(player);
            } else if (!down && away == Away.NO) {
                sinceTap = 0;
            }
        } else if (!down && wasDown && heldFor <= TWICE && away == Away.NO) {
            sinceTap = 0;
        }
        wasDown = down;
        heldFor = down && away == Away.NO ? heldFor + 1 : 0;
        boolean focused = down || away == Away.OUT;
        dark = Mth.clamp(dark + (focused ? 0.085f : -0.17f), 0f, 1f);
        fly(mc, player, open);
        look(player, open, focused);
        if (!open) {
            if (!BODIES.isEmpty() || !targets.isEmpty()) {
                BODIES.clear();
                targets = List.of();
            }
        } else if (++sinceTargets >= 4) {
            sinceTargets = 0;
            refresh(mc, player);
        }
    }

    private static void refresh(Minecraft mc, LocalPlayer player) {
        double reach = reach();
        Vec3 eye = eye();
        List<LivingEntity> found = new ArrayList<>(mc.level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(eye, eye).inflate(reach),
                e -> (e != player || away()) && e.isAlive() && !com.noirm.client.ink.InkVeil.hides(e) && e.distanceToSqr(eye) <= reach * reach));
        found.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eye)));
        targets = found;
    }

    /** Tells the server how the eye looks (what it costs, and that it trains). */
    private static void look(LocalPlayer player, boolean open, boolean focused) {
        int look = !open ? 0 : away == Away.OUT ? 2 : !focused ? 0 : reach() > ByakuganSight.FREE_RANGE ? 3 : 1;
        if (look != told || look != 0 && player.tickCount - toldAt >= 15) {
            told = look;
            toldAt = player.tickCount;
            NoirmNetwork.sendToServer(new HyugaPackets.FarSight(look));
        }
    }

    // ---------------------------------------------------------------- out of the body

    private static void leave(LocalPlayer player) {
        var powers = ClientPowers.get();
        if (powers == null || !ByakuganSight.leavesBody(powers.whiteLevel(), powers.sun())) {
            player.displayClientMessage(Component.translatable("message.noirm.byakugan.not_trained", ByakuganSight.LEAVES_BODY_AT), true);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getCameraEntity() != player || player.isSleeping()) {
            return;
        }
        away = Away.CLOSING;
        lidTicks = 0;
        player.playSound(NoirmSounds.EYE_CLOSE.get(), 0.8f * EyeVolume.scale(), 0.8f);
    }

    /** Into the body again: at once when it is hurt, else through closed eyes. */
    private static void back(boolean atOnce) {
        if (away == Away.NO) {
            return;
        }
        if (atOnce || away == Away.CLOSING) {
            release();
            away = Away.NO;
            lidTicks = LIDS;
        } else {
            away = Away.RETURNING;
            lidTicks = 0;
        }
    }

    private static void fly(Minecraft mc, LocalPlayer player, boolean open) {
        if (away == Away.NO) {
            lidTicks = Math.max(0, lidTicks - 1);
            return;
        }
        lidTicks++;
        if (!open || player.hurtTime > 0 || lens != null && lens.level() != mc.level) {
            if (player.hurtTime > 0) {
                player.displayClientMessage(Component.translatable("message.noirm.byakugan.called_back"), true);
            }
            back(true);
            return;
        }
        if (away == Away.CLOSING && lidTicks >= LIDS + 2) {
            enter(mc, player);
        } else if (away == Away.RETURNING && lidTicks >= LIDS + 2) {
            back(true);
        }
        if (lens == null) {
            return;
        }
        lens.setOldPosAndRot();
        Vec3 want = Vec3.ZERO;
        if (away == Away.OUT && mc.screen == null) {
            float ahead = axis(mc.options.keyUp, mc.options.keyDown), side = axis(mc.options.keyLeft, mc.options.keyRight);
            Vec3 forward = Vec3.directionFromRotation(player.getXRot(), player.getYRot());
            Vec3 left = Vec3.directionFromRotation(0, player.getYRot() - 90);
            want = forward.scale(ahead).add(left.scale(side)).add(0, axis(mc.options.keyJump, mc.options.keyShift), 0);
            want = want.lengthSqr() < 1e-4 ? Vec3.ZERO : want.normalize().scale(mc.options.keySprint.isDown() ? FLY_FAST : FLY);
        }
        speed = speed.lerp(want, 0.22);
        Vec3 home = player.getEyePosition(), to = lens.position().add(speed);
        double leash = leash(), off = to.distanceTo(home);
        if (off > leash) {
            to = home.add(to.subtract(home).scale(leash / off));
        }
        lens.setPos(to.x, Mth.clamp(to.y, mc.level.getMinBuildHeight() + 1, mc.level.getMaxBuildHeight() + 40), to.z);
    }

    private static float axis(KeyMapping plus, KeyMapping minus) {
        return (plus.isDown() ? 1 : 0) - (minus.isDown() ? 1 : 0);
    }

    private static void enter(Minecraft mc, LocalPlayer player) {
        away = Away.OUT;
        lidTicks = 0;
        speed = Vec3.ZERO;
        bodyYaw = player.getYRot();
        bodyPitch = player.getXRot();
        lens = new Lens(mc.level);
        Vec3 at = player.getEyePosition();
        lens.setPos(at.x, at.y, at.z);
        lens.setOldPosAndRot();
        before = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(lens);
        culled = mc.smartCull;
        mc.smartCull = false; // from inside a hill, what lies behind it is still drawn
        dark = darkBefore = 1f;
        player.playSound(NoirmSounds.EYE_OPEN.get(), EyeVolume.scale(), 0.75f);
        sinceTargets = 99;
    }

    private static void release() {
        Minecraft mc = Minecraft.getInstance();
        if (lens != null) {
            if (mc.player != null) {
                if (mc.getCameraEntity() == lens) {
                    mc.setCameraEntity(mc.player);
                }
                mc.player.setYRot(bodyYaw);
                mc.player.setXRot(bodyPitch);
                mc.player.yRotO = bodyYaw;
                mc.player.xRotO = bodyPitch;
            }
            mc.options.setCameraType(before);
            mc.smartCull = culled;
        }
        lens = null;
        sinceTargets = 99;
    }

    // ---------------------------------------------------------------- the body stands still meanwhile

    /** (the view turns with the mouse as always; the body only turns again when you are back in it) */
    @SubscribeEvent
    public static void farAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (lens != null && mc.player != null) {
            event.setYaw(mc.player.getViewYRot((float) event.getPartialTick()));
            event.setPitch(mc.player.getViewXRot((float) event.getPartialTick()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void farLegs(MovementInputUpdateEvent event) {
        if (away == Away.NO) {
            return;
        }
        var input = event.getInput();
        input.forwardImpulse = input.leftImpulse = 0f;
        input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
    }

    /** The wheel, while the focus is held or the view is away, sets how dark that view is ({@code /noirm vfx dark_view}). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void farWheel(InputEvent.MouseScrollingEvent event) {
        if (away == Away.OUT || heldFor > TWICE) {
            int now = Mth.clamp(VfxSettings.darkView() + (event.getScrollDelta() > 0 ? 10 : -10), 0, 100);
            VfxSettings.set("dark_view", String.valueOf(now));
            sinceWheel = 0;
            event.setCanceled(true);
        }
    }

    /** Ticks since the wheel was last turned. */
    static int sinceWheel() {
        return sinceWheel;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void farHands(InputEvent.InteractionKeyMappingTriggered event) {
        if (away != Away.NO) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void farArms(RenderHandEvent event) {
        if (lens != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void farLeft(ClientPlayerNetworkEvent.LoggingOut event) {
        release();
        away = Away.NO;
        lidTicks = heldFor = told = 0;
        dark = darkBefore = 0f;
        BODIES.clear();
        targets = List.of();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class WhiteSightKeys {
        private WhiteSightKeys() {}

        @SubscribeEvent
        public static void registerFocusKey(RegisterKeyMappingsEvent event) {
            event.register(FOCUS);
        }
    }
}
