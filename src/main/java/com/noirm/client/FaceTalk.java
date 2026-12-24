package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.creator.FacePaint.Mouth;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Whoever says a line in the chat ("Name: ...", "&lt;Name&gt; ...") moves their mouth to it, for about as long as it takes to say. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
final class FaceTalk {
    private static final double EARSHOT = 20;

    private FaceTalk() {}

    @SubscribeEvent
    public static void facesHearChat(ClientChatReceivedEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || event instanceof ClientChatReceivedEvent.System system && system.isOverlay()) {
            return;
        }
        String line = event.getMessage().getString();
        LivingEntity speaker = null;
        for (LivingEntity near : mc.level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(EARSHOT))) {
            if ((near instanceof Player || Faces.of(near) != null) && says(line, near.getDisplayName().getString())
                    && (speaker == null || near.distanceToSqr(mc.player) < speaker.distanceToSqr(mc.player))) {
                speaker = near;
            }
        }
        if (speaker != null) {
            int words = line.length() - speaker.getDisplayName().getString().length();
            Faces.say(speaker.getId(), Mouth.TALK, Math.max(12, Math.min(90, words)));
        }
    }

    private static boolean says(String line, String name) {
        return !name.isEmpty() && (line.startsWith(name + ":") || line.startsWith("<" + name + ">"));
    }
}
