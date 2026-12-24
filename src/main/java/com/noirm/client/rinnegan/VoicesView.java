package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.client.ui.Theme;
import com.noirm.rinnegan.RinnePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What people say, over their heads ({@code rinnegan/Voices}). */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class VoicesView {
    private static final class Said {
        final Component line;
        final int ticks;
        int age;

        Said(Component line, int ticks) {
            this.line = line;
            this.ticks = ticks;
        }
    }

    private static final Map<Integer, Said> SAID = new LinkedHashMap<>();

    private VoicesView() {}

    public static void accept(RinnePackets.Spoken spoken) {
        SAID.put(spoken.who(), new Said(spoken.line(), spoken.ticks()));
    }

    @SubscribeEvent
    public static void voicesTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.END && !SAID.isEmpty() && !mc.isPaused()) {
            SAID.values().removeIf(said -> ++said.age > said.ticks || mc.level == null);
        }
    }

    @SubscribeEvent
    public static void voicesDraw(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || SAID.isEmpty() || mc.level == null || mc.options.hideGui) {
            return;
        }
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 eye = event.getCamera().getPosition();
        Font font = mc.font;
        float partial = event.getPartialTick();
        SAID.forEach((id, said) -> {
            Entity who = mc.level.getEntity(id);
            if (who == null) {
                return;
            }
            Vec3 at = who.getPosition(partial).add(0, who.getBbHeight() + (who instanceof net.minecraft.world.entity.LivingEntity body && body.isBaby() ? 1.05 : 0.62), 0);
            double far = at.distanceTo(eye);
            float age = said.age + partial, alpha = Math.min(1f, age / 4f) * Mth.clamp((said.ticks - age) / 8f, 0f, 1f) * Mth.clamp((44f - (float) far) / 8f, 0f, 1f);
            if (alpha < 0.06f) {
                return;
            }
            List<FormattedCharSequence> lines = font.split(said.line, 150);
            stack.pushPose();
            stack.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
            stack.mulPose(event.getCamera().rotation());
            float s = 0.021f * (float) Mth.clamp(far / 9, 0.75, 2.4); // (never smaller on the screen than can be read)
            stack.scale(-s, -s, s);
            int w = 0;
            for (FormattedCharSequence line : lines) {
                w = Math.max(w, font.width(line));
            }
            int y = -10 * lines.size();
            int back = Theme.alpha(0xFF0A0716, 0.55f * alpha), front = Theme.alpha(0xFFF7F0E4, alpha);
            for (FormattedCharSequence line : lines) {
                font.drawInBatch(line, -font.width(line) / 2f, y, front, false, stack.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, back, LightTexture.FULL_BRIGHT);
                font.drawInBatch(line, -font.width(line) / 2f, y, front, false, stack.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                y += 10;
            }
            stack.popPose();
        });
        buffers.endBatch();
    }
}
