package com.noirm.client.workout.mind;

import com.noirm.Noirm;
import com.noirm.client.ui.HudKit;
import com.noirm.client.workout.GymHud;
import com.noirm.network.NoirmNetwork;
import com.noirm.workout.GymPackets;
import com.noirm.workout.GymWish;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Eyes covered: somebody creeps closer. Turn to where the steps come from and strike before they reach you. Real sounds from real places, so headphones help. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class ListenGame {
    private static final Random RANDOM = new Random();
    private static boolean on;
    private static int points, lives, ticks, next, told;
    private static double angle, far;
    private static boolean coming;
    private static long markAt;
    private static float struckAt = Float.NaN;
    private static boolean good;

    private ListenGame() {}

    public static void begin() {
        on = true;
        points = 0;
        lives = 3;
        ticks = 0;
        next = 50;
        coming = false;
        NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.MIND, -1, "listen"));
    }

    static void end() {
        if (on) {
            on = false;
            NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.MIND, points, "listen"));
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.translatable("mind.noirm.over", points), true);
            }
        }
    }

    private static Vec3 where(LocalPlayer p) {
        return p.position().add(Math.cos(angle) * far, 0.2, Math.sin(angle) * far);
    }

    @SubscribeEvent
    public static void listenTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || !on || mc.isPaused()) {
            return;
        }
        LocalPlayer p = mc.player;
        if (p == null || !p.isAlive() || p.hurtTime > 0) {
            end();
            return;
        }
        ticks++;
        if (ticks % 40 == 0) {
            NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.MIND, -2, "listen"));
        }
        if (!coming) {
            if (--next <= 0) {
                coming = true;
                angle = RANDOM.nextDouble() * Math.PI * 2;
                far = 9;
                told = 0;
            }
            return;
        }
        far -= 0.06 + 0.006 * Math.min(18, points);
        if (--told <= 0) { // a step
            told = Math.max(4, 11 - points / 3);
            SoundEvent[] steps = {SoundEvents.GRAVEL_STEP, SoundEvents.GRASS_STEP, SoundEvents.WOOD_STEP, SoundEvents.ROOTED_DIRT_STEP};
            Vec3 at = where(p);
            float quiet = Math.max(0.35f, 1.2f - points * 0.045f);
            p.level().playLocalSound(at.x, at.y, at.z, steps[points % steps.length], SoundSource.PLAYERS, quiet, 0.9f + 0.2f * RANDOM.nextFloat(), false);
            if (points > 5 && RANDOM.nextInt(3) == 0) { // the wind tries to fool them
                double other = RANDOM.nextDouble() * Math.PI * 2;
                p.level().playLocalSound(p.getX() + Math.cos(other) * 7, p.getY() + 2, p.getZ() + Math.sin(other) * 7, SoundEvents.AZALEA_LEAVES_STEP, SoundSource.PLAYERS, 0.6f, 0.7f, false);
            }
        }
        if (far < 1.3) {
            p.playSound(SoundEvents.PLAYER_ATTACK_STRONG, 0.9f, 0.8f);
            miss(p);
        }
    }

    private static void miss(LocalPlayer p) {
        good = false;
        markAt = System.currentTimeMillis();
        coming = false;
        next = 26;
        p.playSound(SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 0.6f, 0.6f);
        if (--lives <= 0) {
            end();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void listenStrike(InputEvent.InteractionKeyMappingTriggered event) {
        if (!on) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(event.isAttack());
        LocalPlayer p = Minecraft.getInstance().player;
        if (!event.isAttack() || p == null || !coming) {
            return;
        }
        Vec3 to = where(p).subtract(p.position());
        float want = (float) Math.toDegrees(Math.atan2(-to.x, to.z)), off = Math.abs(Mth.wrapDegrees(want - p.getYRot()));
        struckAt = Mth.wrapDegrees(want - p.getYRot());
        if (off < Math.max(16f, 32f - points)) {
            points++;
            good = true;
            markAt = System.currentTimeMillis();
            coming = false;
            next = 14 + RANDOM.nextInt(24);
            p.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1f, 0.9f);
            p.playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.8f, 0.8f);
        } else {
            miss(p);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void listenFeet(MovementInputUpdateEvent event) {
        if (!on) {
            return;
        }
        var in = event.getInput();
        boolean up = in.shiftKeyDown && ticks > 6;
        in.leftImpulse = in.forwardImpulse = 0f;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        if (up) {
            end();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void listenDark(RenderGuiEvent.Pre event) {
        if (!on) {
            return;
        }
        event.setCanceled(true);
        Minecraft mc = Minecraft.getInstance();
        var g = event.getGuiGraphics();
        int w = event.getWindow().getGuiScaledWidth(), h = event.getWindow().getGuiScaledHeight();
        float in = Mth.clamp(ticks / 14f, 0f, 1f), since = (System.currentTimeMillis() - markAt) / 1000f;
        int a = (int) (in * (good && since < 0.35f ? 205 + 45 * since / 0.35f : 250));
        g.fill(0, 0, w, h, a << 24 | 0x050304);
        // cloth over the eyes: two dark folds, a bit of red light when they got through
        g.fillGradient(0, h / 2 - 34, w, h / 2, 0x00201512, 0x60201512);
        g.fillGradient(0, h / 2, w, h / 2 + 34, 0x60201512, 0x00201512);
        if (since < 0.5f && !Float.isNaN(struckAt)) {
            // where it really was
            float x = w / 2f + Mth.clamp(struckAt / 90f, -1f, 1f) * w * 0.42f;
            int c = good ? 0xFFC94A : 0xC23A2C, glow = (int) (200 * (1f - since / 0.5f)) << 24 | c;
            g.fill(Math.round(x) - 1, h / 2 - 40, Math.round(x) + 1, h / 2 + 40, glow);
        }
        GymHud.number(g, points, w / 2f, 26, 26, good && since < 0.25f ? 0xFFFFC94A : 0xFFF1EADB, in);
        for (int i = 0; i < 3; i++) {
            g.fill(w / 2 - 18 + i * 15, 45, w / 2 - 12 + i * 15, 47, i < lives ? 0xFFF1EADB : 0x70C23A2C);
        }
        if (ticks < 90) {
            Component how = Component.translatable("mind.noirm.listen.how");
            HudKit.text(g, mc.font, how, (w - mc.font.width(how)) / 2, h - 24, 0xFFF1EADB, Mth.clamp((90 - ticks) / 15f, 0f, 1f));
        }
    }
}
