package com.noirm.client.impact;

import com.noirm.Noirm;
import com.noirm.client.ClientCombat;
import com.noirm.impact.FeelSettings;
import com.noirm.impact.Impact;
import com.noirm.impact.ImpactPackets;
import com.noirm.sound.NoirmSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Hits that land, on the client (docs/WAVE_UNIQUE_RUNS.md wave 2): the shake for those in the fight and those
 * watching within {@link Impact#SHAKE_RADIUS} blocks (scaled by the player's {@code shakeStrength}), the echo three
 * ticks after a heavy blow, the cracks under it, the impact frame on a finisher, and {@code /noirm feel}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class ImpactClient {
    /** Ticks between the blow and its echo. */
    public static final int ECHO_DELAY = 3;

    private record Echo(double x, double y, double z, float weight, long at) {}

    private static final List<Echo> ECHOES = new ArrayList<>();

    private static final float OTHERS_WEIGHT = 0.7f, OTHERS_NEAR = 6;

    private ImpactClient() {}

    public static void hit(ImpactPackets.Hit p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        float w = p.weight();
        double d = mc.player.position().distanceTo(new Vec3(p.x(), p.y(), p.z()));
        float shake;
        if (p.target() == mc.player.getId()) {
            shake = 0.2f + 0.6f * w;
        } else if (p.attacker() == mc.player.getId()) {
            shake = 0.1f + 0.4f * w;
        } else {
            shake = w >= OTHERS_WEIGHT && d < OTHERS_NEAR ? w * 0.35f * (float) (1 - d / OTHERS_NEAR) : 0f; // other people's fights: only a hard blow right beside you
        }
        if (shake > 0.02f) {
            ClientCombat.addShake(shake);
        }
        if (w >= Impact.ECHO_WEIGHT) {
            ECHOES.add(new Echo(p.x(), p.y(), p.z(), w, mc.level.getGameTime() + ECHO_DELAY));
            if ((p.flags() & (ImpactPackets.Hit.GROUNDED | ImpactPackets.Hit.CLASH)) != 0) {
                CrackDecals.add(mc.level, p.x(), p.y(), p.z(), w);
            }
        }
    }

    public static void frame(ImpactPackets.Frame p) {
        if (FeelSettings.director() == FeelSettings.DirectorLevel.OFF) {
            return;
        }
        ImpactFrame.trigger(new Vec3(p.x(), p.y(), p.z()), p.colour());
    }

    /** {@code /noirm feel ...}: show or change this client's own settings, or play a test effect. */
    public static void feel(String option, String value) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        switch (option) {
            case "show" -> {
                mc.player.displayClientMessage(Component.translatable("message.noirm.feel.show",
                        Math.round(FeelSettings.shake() * 100), onOff(FeelSettings.flashes()),
                        Component.translatable("message.noirm.feel.moments." + FeelSettings.moments().name().toLowerCase(java.util.Locale.ROOT)),
                        onOff(FeelSettings.speedLines())).withStyle(ChatFormatting.GOLD), false);
                mc.player.displayClientMessage(Component.translatable("message.noirm.feel.show_fight",
                        Component.translatable("message.noirm.feel.director." + FeelSettings.director().name().toLowerCase(java.util.Locale.ROOT)),
                        Math.round(FeelSettings.drum() * 100), onOff(FeelSettings.sceneCamera())).withStyle(ChatFormatting.GOLD), false);
                return;
            }
            case "test_frame" -> {
                Entity cam = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
                Vec3 at = cam.getEyePosition().add(cam.getLookAngle().scale(4));
                ImpactFrame.trigger(at, value.isEmpty() ? 0xFF3020 : Integer.parseInt(value));
                return;
            }
            case "speed" -> {
                com.noirm.client.speed.SpeedHints.told(value);
                return;
            }
            case "test_lines" -> {
                SpeedLinesTest.until = mc.level == null ? 0 : mc.level.getGameTime() + 40;
                return;
            }
            default -> {
            }
        }
        if (FeelSettings.set(option, value)) {
            mc.player.displayClientMessage(Component.translatable("message.noirm.feel.set", option, value).withStyle(ChatFormatting.GREEN), false);
        } else {
            mc.player.displayClientMessage(Component.translatable("message.noirm.feel.bad", option, value).withStyle(ChatFormatting.RED), false);
        }
    }

    private static Component onOff(boolean on) {
        return Component.translatable(on ? "message.noirm.feel.on" : "message.noirm.feel.off");
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        SpeedLines.tick(mc);
        PowerMomentClient.tick(mc);
        if (mc.level == null) {
            ECHOES.clear();
            return;
        }
        long now = mc.level.getGameTime();
        for (Iterator<Echo> it = ECHOES.iterator(); it.hasNext(); ) {
            Echo e = it.next();
            if (now >= e.at()) {
                it.remove();
                mc.level.playLocalSound(e.x(), e.y(), e.z(), NoirmSounds.IMPACT_ECHO.get(), SoundSource.PLAYERS,
                        0.5f + 0.7f * e.weight(), 0.85f + 0.2f * mc.level.random.nextFloat(), false);
            }
        }
    }

    @SubscribeEvent
    public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ECHOES.clear();
        PowerMomentClient.reset();
    }

    /** {@code /noirm feel lines}: two seconds of speed lines without moving (a check). */
    static final class SpeedLinesTest {
        static long until;

        private SpeedLinesTest() {}
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ImpactOverlayRegistration {
        private ImpactOverlayRegistration() {}

        @SubscribeEvent
        public static void registerImpactOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("impact_frame_fallback", ImpactFrame::renderFallback);
            event.registerBelowAll("speed_lines", SpeedLines::render);
            event.registerBelowAll("power_moment", PowerMomentClient::render);
        }
    }
}
