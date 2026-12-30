package com.noirm.client.speed;

import com.noirm.Noirm;
import com.noirm.client.EyesNow;
import com.noirm.speed.Sight;
import com.noirm.speed.SpeedSettings;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Whoever is wholly behind walls isn't drawn: a village has most of its people indoors. A few straight lines go from the eye to
 * the corners of a body through the blocks between; if every one of them meets a whole block, nobody could see it. Asked anew ten times a
 * second for somebody hidden and four times for somebody in sight, so it costs almost nothing.
 * Never while your eyes are open (they look through walls), never for somebody who glows, and never outside the world's own picture.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class Unseen {
    private static final int SEEN_FOR = 250, HIDDEN_FOR = 50;

    private static final class Answer {
        long until;
        boolean hidden;
    }

    private static final Int2ObjectOpenHashMap<Answer> ANSWERS = new Int2ObjectOpenHashMap<>();
    private static boolean world, off;
    private static Level of;
    private static int hidden, hiddenBefore;

    private Unseen() {}

    /** How many weren't drawn in the last frame. */
    public static int count() {
        return hiddenBefore;
    }

    /** Only while the game draws the world's own bodies: other views (an eye that looks through walls, a scene) decide for themselves. */
    @SubscribeEvent
    public static void unseenWindow(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            Minecraft mc = Minecraft.getInstance();
            world = true;
            hiddenBefore = hidden;
            hidden = 0;
            off = !SpeedSettings.hideUnseen() || mc.player == null || mc.player.isSpectator() || EyesNow.open(mc.player);
            if (of != mc.level || ANSWERS.size() > 2000) {
                of = mc.level;
                ANSWERS.clear();
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            world = false;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void unseenBody(RenderLivingEvent.Pre<?, ?> event) {
        if (!world || off || Speed.inShadowPass()) {
            return;
        }
        LivingEntity body = event.getEntity();
        Minecraft mc = Minecraft.getInstance();
        if (body == mc.getCameraEntity() || body == mc.player || mc.shouldEntityAppearGlowing(body)) {
            return;
        }
        Answer answer = ANSWERS.get(body.getId());
        long now = Util.getMillis();
        if (answer == null) {
            ANSWERS.put(body.getId(), answer = new Answer());
        }
        if (now >= answer.until) {
            Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
            answer.hidden = Sight.behindWalls(body.level(), eye, body.getBoundingBoxForCulling());
            answer.until = now + (answer.hidden ? HIDDEN_FOR : SEEN_FOR + (body.getId() & 63)); // (not everybody in the same frame)
        }
        if (answer.hidden) {
            hidden++;
            event.setCanceled(true);
        }
    }
}
