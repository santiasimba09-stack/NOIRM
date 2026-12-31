package com.noirm.client.workout;

import com.noirm.Noirm;
import com.noirm.impact.FeelSettings;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * A night passes: the eyes close, and from over the roof you see the whole sky turn, stars, moon and the first light, while the view climbs. Only a picture: the
 * server's clock goes on as always and jumps to the morning at the end of it, which is where this ends too. {@code /noirm feel camera false} keeps your own eyes.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class NightView {
    /** Ticks in bed: eyes closed by {@link #SHUT}, opened again outside by {@link #OPEN}, closed for the waking at {@link #LAST}. */
    private static final int SHUT = 12, OPEN = 22, LAST = 90, END = 100;

    private static Lens lens;
    private static CameraType before;
    private static long from, to;
    private static Vec3 bed = Vec3.ZERO;
    private static float yaw;
    private static double high;

    /** What the game looks through. */
    private static final class Lens extends Marker {
        Lens(ClientLevel level) {
            super(EntityType.MARKER, level);
        }

        @Override
        protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
            return 0f;
        }
    }

    private NightView() {}

    /** Is the night being shown? */
    public static boolean on() {
        return lens != null;
    }

    @SubscribeEvent
    public static void nightTicks(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            lens = null;
            return;
        }
        boolean sleeps = player.isSleeping() && player.getSleepTimer() < END + 40;
        if (lens == null) {
            if (sleeps && player.getSleepTimer() >= SHUT && player.getSleepTimer() < LAST && FeelSettings.sceneCamera() && mc.getCameraEntity() == player
                    && mc.level.dimensionType().natural() && mc.level.players().stream().allMatch(p -> p.isSleeping() || p.isSpectator())) {
                begin(mc, player);
            }
        } else if (!sleeps || lens.level() != mc.level) {
            end(mc);
        } else {
            lens.setOldPosAndRot();
        }
    }

    private static void begin(Minecraft mc, LocalPlayer player) {
        from = mc.level.getDayTime();
        to = from + 24000L - from % 24000L;
        bed = player.position();
        yaw = -90f + (player.getRandom().nextBoolean() ? 24f : -24f); // towards where the sun comes up
        Vec3 back = Vec3.directionFromRotation(0f, yaw).scale(-15);
        double roof = Math.max(mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(bed.x), Mth.floor(bed.z)),
                mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(bed.x + back.x), Mth.floor(bed.z + back.z)));
        high = Math.max(bed.y, roof) + 3;
        lens = new Lens(mc.level);
        before = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        aim(player, 0f);
        lens.setOldPosAndRot();
        mc.setCameraEntity(lens);
    }

    private static void end(Minecraft mc) {
        if (mc.player != null && mc.getCameraEntity() == lens) {
            mc.setCameraEntity(mc.player);
        }
        if (before != null) {
            mc.options.setCameraType(before);
        }
        lens = null;
        before = null;
    }

    private static void aim(LocalPlayer player, float partial) {
        float t = Mth.clamp((player.getSleepTimer() + partial - SHUT) / (END - SHUT), 0f, 1f), slow = t * t * (3 - 2 * t);
        Vec3 at = bed.add(Vec3.directionFromRotation(0f, yaw + 14f * t).scale(-15 + 4 * t));
        lens.moveTo(at.x, high + 13 * slow, at.z, yaw + 14f * t, Mth.lerp(slow, 14f, -13f));
        lens.setOldPosAndRot();
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void nightDrawn(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.START || lens == null || mc.player == null || mc.level == null) {
            return;
        }
        float t = Mth.clamp((mc.player.getSleepTimer() + event.renderTickTime - SHUT) / (END - SHUT), 0f, 1f);
        // the sky leaves slowly and slows down again as the sun comes
        float turn = t < 0.5f ? 2 * t * t : 1 - 2 * (1 - t) * (1 - t);
        mc.level.setDayTime(from + (long) ((to + 150 - from) * (double) Mth.lerp(0.45f, t, turn)));
        aim(mc.player, event.renderTickTime);
    }

    @SubscribeEvent
    public static void nightAlone(RenderGuiOverlayEvent.Pre event) {
        if (lens != null && event.getOverlay() != VanillaGuiOverlay.CHAT_PANEL.type()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void nightHands(RenderHandEvent event) {
        if (lens != null) {
            event.setCanceled(true);
        }
    }

    /** The lids. */
    @SubscribeEvent
    public static void nightLids(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (lens == null || mc.player == null) {
            return;
        }
        float at = mc.player.getSleepTimer() + event.getPartialTick();
        float dark = at < OPEN ? 1f - (at - SHUT) / (OPEN - SHUT) : at > LAST ? (at - LAST) / (END - LAST) : 0f;
        int a = Math.round(255 * Mth.clamp(dark, 0f, 1f));
        if (a > 2) {
            event.getGuiGraphics().fill(0, 0, event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight(), a << 24 | 0x05030A);
        }
    }

    @SubscribeEvent
    public static void nightGone(ClientPlayerNetworkEvent.LoggingOut event) {
        lens = null;
        before = null;
    }
}
