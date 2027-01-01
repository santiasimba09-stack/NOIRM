package com.noirm.client.ink;

import com.noirm.Noirm;
import com.noirm.vfx.ink.InkKind;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static com.noirm.client.ink.InkPass.*;

/** Somebody under the Bewildering Cover (jutsu/Cover): not drawn at all, only the air shivers when they slip. You still see where you are yourself. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class InkVeil {
    private InkVeil() {}

    /** Nothing may show this one: no eye, no mark, no aura. */
    public static boolean hides(Entity body) {
        InkWorld.Fx fx = body == null || !InkWorld.any(InkKind.VEIL) ? null : InkWorld.on(body.getId(), InkKind.VEIL);
        return fx != null && InkWorld.clock <= fx.until && fx.ask.power < 1;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void veiledBody(RenderLivingEvent.Pre<?, ?> event) {
        if (InkWorld.stage == null && hides(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void veiledHand(RenderHandEvent event) {
        if (hides(Minecraft.getInstance().player) && InkWorld.clock % 16 > 1) { // now and then a flicker of it, so that you know
            event.setCanceled(true);
        }
    }

    static void draw(InkWorld.Fx fx, Vec3 feet, float age, float seed) {
        Entity body = InkWorld.body(fx.ask.on);
        Entity me = Minecraft.getInstance().player;
        if (body == null || fx.ask.power > 1.5f) {
            return;
        }
        boolean mine = InkWorld.stage != null || body == me || me instanceof LivingEntity who && com.noirm.ally.Crew.sameSide(who, (LivingEntity) body);
        float much = mine ? Math.max(0.75f, fx.ask.power) : fx.ask.power;
        if (much < 0.08f) {
            return;
        }
        float h = body.getBbHeight(), w = body.getBbWidth();
        InkTones t = fx.tones;
        body(InkShapes.BALL, LUMP, WIND, t).at(feet.add(0, h * 0.42, 0)).size(w * 0.55f, h * 0.46f, w * 0.5f).p(0.12f, 2.5f, 5, 0).air(much).seed(seed);
        body(InkShapes.BALL, LUMP, WIND, t).at(feet.add(0, h * 0.88, 0)).size(h * 0.16f).p(0.1f, 2.5f, 5, 0).air(much).seed(seed + 3);
        if (mine) { // a few thin strokes round the outline
            body(InkShapes.LINES, LINES, STROKE, t).at(feet).size(1, h, 1).p(w * 0.75f, 1, 0.014f, 0.5f).q(3, 0, 0, 0).life(age / 30f % 1, 0).seed(seed + (int) (age / 30));
        }
    }
}
