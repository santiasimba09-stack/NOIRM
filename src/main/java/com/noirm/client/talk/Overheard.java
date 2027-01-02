package com.noirm.client.talk;

import com.noirm.Noirm;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Everybody else in the mod who says something does it in the chat ("Name: ..."). Here it is caught on its way there and written on paper beside whoever said it, so every line
 * anybody ever wrote for them, and every one to come, is spoken. The answers that were lines to click become answers of the box.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class Overheard {
    private static final double EARSHOT = 32;
    /** What begins with these is never speech: lists, numbers, results. */
    private static final List<String> NOT = List.of("command.", "hud.", "screen.", "scan.", "item.", "creator.", "journal.", "block.", "commands.", "chat.");

    private Overheard() {}

    /** Somebody's words, taken out of a line of the chat. */
    public record Speech(Component name, Component words) {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void overhear(ClientChatReceivedEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || event instanceof ClientChatReceivedEvent.System system && system.isOverlay()
                || event instanceof ClientChatReceivedEvent.Player) {
            return;
        }
        String command = command(event.getMessage());
        if (command != null && event.getMessage().getString().strip().startsWith("\u25b8") && TalkBox.answer(Component.literal(event.getMessage().getString().strip().substring(1).strip()),
                command)) {
            event.setCanceled(true);
            return;
        }
        Speech s = speech(event.getMessage());
        if (s == null) {
            return;
        }
        LivingEntity who = near(mc, s.name().getString());
        TalkBox.pass(who, s.name(), voice(who), s.words(), false);
        event.setCanceled(true);
    }

    /** The command a clickable line runs, or null. */
    private static String command(Component c) {
        ClickEvent click = c.getStyle().getClickEvent();
        if (click != null && click.getAction() == ClickEvent.Action.RUN_COMMAND) {
            return click.getValue();
        }
        for (Component s : c.getSiblings()) {
            String found = command(s);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** A master's own paper and seal, where this side of the world knows them. */
    private static com.noirm.talk.TalkPackets.Voice voice(LivingEntity who) {
        if (who instanceof com.noirm.entity.MasterNinja master) {
            com.noirm.talk.People.Person p = com.noirm.master.MasterTalk.person(master);
            return p.id().equals("nobody") ? null : com.noirm.talk.TalkPackets.Voice.of(p);
        }
        return null;
    }

    private static LivingEntity near(Minecraft mc, String name) {
        LivingEntity best = null;
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(EARSHOT), e -> !(e instanceof Player) && e.isAlive())) {
            if ((e.getName().getString().equals(name) || e.getDisplayName().getString().equals(name)) && (best == null || e.distanceToSqr(mc.player) < best.distanceToSqr(mc.player))) {
                best = e;
            }
        }
        return best;
    }

    /** Is this line somebody speaking? */
    public static Speech speech(Component line) {
        if (!(line.getContents() instanceof TranslatableContents t) || t.getArgs().length == 0) {
            return null;
        }
        String key = t.getKey();
        for (String no : NOT) {
            if (key.startsWith(no)) {
                return null;
            }
        }
        String form = Language.getInstance().getOrDefault(key);
        String rest = form.startsWith("%s: ") ? form.substring(4) : form.startsWith("%1$s: ") ? form.substring(6) : form.startsWith("<%s> ") ? form.substring(5) : null;
        if (rest == null || t.getArgs()[0] instanceof Number) {
            return null;
        }
        boolean said = key.endsWith(".says") || key.endsWith("recognise.known") || key.endsWith("recognise.stranger");
        if (!said && !rest.startsWith("\"") && !rest.startsWith("\u00ab") && !rest.startsWith("\u201c") && !SPOKEN.stream().anyMatch(key::startsWith)) {
            return null;
        }
        Component name = t.getArgs()[0] instanceof Component c ? c : Component.literal(String.valueOf(t.getArgs()[0]));
        if (said && t.getArgs().length == 2 && t.getArgs()[1] instanceof Component words && rest.replace("\"", "").equals("%s")) {
            return new Speech(name, words.copy().withStyle(s -> s.withColor((net.minecraft.network.chat.TextColor) null)));
        }
        String all = line.getString(), who = name.getString();
        String words = all.startsWith(who + ": ") ? all.substring(who.length() + 2) : all;
        if (words.length() > 1 && (words.startsWith("\"") && words.endsWith("\"") || words.startsWith("\u201c") && words.endsWith("\u201d"))) {
            words = words.substring(1, words.length() - 1);
        }
        return new Speech(name, Component.literal(words));
    }

    /** Speech that isn't in quotes, by how its key begins. */
    private static final List<String> SPOKEN = List.of("living.", "message.noirm.partner.more", "message.noirm.void_fist.legs_taunt");
}
