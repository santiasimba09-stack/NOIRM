package com.noirm.client.eyes;

import com.noirm.Noirm;
import com.noirm.genjutsu.GazePackets;
import com.noirm.network.NoirmNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/** The client's side of a held mind: whose eyes show a Sharingan that isn't theirs, and walking in a borrowed body. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class ClientGaze {
    private static final Map<Integer, Integer> HELD = new HashMap<>();
    private static int body = -1;
    private static int since;
    private static boolean struck, heavy, left;

    private ClientGaze() {}

    public static void held(GazePackets.HeldMind packet) {
        if (packet.stage() <= 0) {
            HELD.remove(packet.entity());
        } else {
            HELD.put(packet.entity(), packet.stage());
        }
    }

    /** The tomoe that show in {@code entity}'s eyes because someone holds its mind (0: nobody). */
    public static int heldStage(int entity) {
        return HELD.getOrDefault(entity, 0);
    }

    // ---------------------------------------------------------------- the borrowed body

    public static boolean inBody() {
        return body >= 0;
    }

    public static void body(int entity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            body = -1;
            return;
        }
        Entity mob = entity < 0 ? null : mc.level.getEntity(entity);
        body = mob == null ? -1 : entity;
        since = 0;
        if (mob != null) {
            mc.player.setYRot(mob.getYRot());
            mc.player.setXRot(mob.getXRot());
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        }
        mc.setCameraEntity(mob == null ? mc.player : mob);
    }

    /** Through somebody else's eyes you don't see your own arms. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void borrowedHand(net.minecraftforge.client.event.RenderHandEvent event) {
        if (body >= 0) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void bodyTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || body < 0 || mc.player == null || mc.level == null) {
            return;
        }
        since++;
        Entity mob = mc.level.getEntity(body);
        if (mob == null) {
            NoirmNetwork.sendToServer(new GazePackets.Drive(0, 0, false, 0, 0, (byte) 3));
            body(-1);
            return;
        }
        if (mc.getCameraEntity() != mob) {
            mc.setCameraEntity(mob);
        }
        boolean free = mc.screen == null;
        float forward = !free ? 0 : (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
        float strafe = !free ? 0 : (mc.options.keyLeft.isDown() ? 1 : 0) - (mc.options.keyRight.isDown() ? 1 : 0);
        boolean leave = free && mc.options.keyShift.isDown();
        byte act = (byte) (leave && !left ? 3 : heavy ? 2 : struck ? 1 : 0);
        left = leave;
        struck = heavy = false;
        NoirmNetwork.sendToServer(new GazePackets.Drive(forward, strafe, free && mc.options.keyJump.isDown(), mc.player.getYRot(), mc.player.getXRot(), act));
    }

    /** Your own hands stay still; the borrowed ones strike. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hands(InputEvent.InteractionKeyMappingTriggered event) {
        if (body >= 0) {
            if (event.isAttack()) {
                struck = true;
            } else if (event.isUseItem()) {
                heavy = true;
            }
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (body >= 0 && mc.player != null) {
            float partial = (float) event.getPartialTick();
            event.setYaw(mc.player.getViewYRot(partial));
            event.setPitch(mc.player.getViewXRot(partial));
        }
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        HELD.clear();
        body = -1;
    }

    // ---------------------------------------------------------------- who is looked at

    /** The mob nearest the crosshair within {@code reach}, or null. */
    static Mob looked(double reach) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return null;
        }
        Vec3 eye = mc.player.getEyePosition(), look = mc.player.getViewVector(1f);
        Mob best = null;
        double most = 0.965;
        for (Mob mob : mc.level.getEntitiesOfClass(Mob.class, mc.player.getBoundingBox().inflate(reach + 40))) {
            Vec3 to = mob.getEyePosition().subtract(eye);
            Vec3 middle = mob.getBoundingBox().getCenter().subtract(eye);
            double dot = Math.max(look.dot(to.normalize()), look.dot(middle.normalize()));
            // (a giant's eyes are far up, and seen over any tree)
            boolean giant = mob.getBbHeight() > 8;
            if (dot > most && (giant ? middle.length() <= reach + mob.getBbHeight() : to.length() <= reach + mob.getBbWidth()) && mob.isAlive()
                    && (giant || mc.player.hasLineOfSight(mob))) {
                best = mob;
                most = dot;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- through someone else's eyes

    static void overlay(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (body < 0 || mc.level == null || !(mc.level.getEntity(body) instanceof LivingEntity mob)) {
            return;
        }
        float in = Mth.clamp((since + partial) / 10f, 0f, 1f);
        boolean six = mob instanceof com.noirm.entity.SparringNinja ninja && (ninja.mangekyoLook() & com.noirm.rinnegan.RinneSix.DRIVEN) != 0;
        boolean rings = six || mob instanceof com.noirm.genjutsu.BorrowedBody.Lent; // eyes the Rinnegan has given it
        // the red iris you look out through, closing in from the corners
        float cx = width / 2f, cy = height / 2f, far = Mth.sqrt(cx * cx + cy * cy);
        IrisArt.halo(g, cx, cy, far * (0.60f + 0.4f * (1 - in)), far * 1.05f, rings ? 0x00140A2C : 0x00300004, rings ? 0xE0140A2C : 0xE0300004, in);
        for (int i = 0; rings && i < 3; i++) {
            IrisArt.halo(g, cx, cy, far * (0.70f + 0.11f * i), far * (0.706f + 0.11f * i), 0x60B9A4FF, 0x30B9A4FF, in);
        }
        if (rings) {
            if (since < 8) {
                com.noirm.client.rinnegan.RinneArt.eye(g, cx, cy, far * (0.2f + 1.6f * in), 5f, 1f, since * 0.4f, com.noirm.client.rinnegan.ClientRinne.path(), since, 1 - in);
            }
        } else {
            IrisArt.halo(g, cx, cy, far * 0.80f, far * 0.81f, 0x50E02020, 0x20E02020, in);
        }
        if (since < 8 && !rings) {
            IrisArt.sharingan(g, cx, cy, far * (0.2f + 1.6f * in), 3, since * 0.5f, 1 - in);
        }
        Component name = Component.translatable("hud.noirm.gaze.body", mob.getDisplayName());
        g.drawString(mc.font, name, Math.round(cx - mc.font.width(name) / 2f), height - 58, rings ? 0xE0E4D8FF : 0xE0FFC8C0, true);
        int w = 90, x = Math.round(cx) - w / 2, y = height - 46;
        g.fill(x - 1, y - 1, x + w + 1, y + 5, 0xB0100204);
        g.fill(x, y, x + Math.round(w * mob.getHealth() / Math.max(1f, mob.getMaxHealth())), y + 4, rings ? 0xFF9C86DC : 0xFFD02028);
        Component how = rings ? Component.translatable(six ? "hud.noirm.gaze.body.six" : "hud.noirm.gaze.body.rings", com.noirm.client.rinnegan.PathWheel.shown(1).getTranslatedKeyMessage(), mc.options.keyShift.getTranslatedKeyMessage())
                : Component.translatable("hud.noirm.gaze.body.how", mc.options.keyShift.getTranslatedKeyMessage());
        g.drawString(mc.font, how, Math.round(cx - mc.font.width(how) / 2f), height - 38, 0xA0FFFFFF, true);
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientGazeRegistration {
        private ClientGazeRegistration() {}

        @SubscribeEvent
        public static void registerGaze(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("borrowed_body", ClientGaze::overlay);
            event.registerAboveAll("future_sight", FutureSight::overlay);
        }
    }
}
