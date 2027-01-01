package com.noirm.living.news;

import com.noirm.Noirm;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.Supplementary;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * News from the land comes on paper: a messenger hawk ({@link LetterHawk}) brings it to you. It waits for open sky and for the end of
 * a fight; letters that pile up come together. Where no hawk can reach you for long (deep underground, another dimension) you hear it
 * the plain way, in the chat.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class LetterPost {
    /** Letters one hawk carries; ticks without open sky before the news is told in the chat; ticks of calm before one comes. */
    public static final int MOST = 3, PATIENCE = 20 * 60 * 3, CALM = 60;

    private static final class Box {
        final List<ItemStack> letters = new ArrayList<>();
        int waited, calm;
        LetterHawk hawk;
    }

    private static final Map<UUID, Box> BOXES = new HashMap<>();

    private LetterPost() {}

    public static void send(ServerPlayer player, Component title, Component text) {
        Box box = BOXES.computeIfAbsent(player.getUUID(), u -> new Box());
        box.letters.add(LetterItem.write(title, text, player.level().getDayTime() / 24000 + 1));
        while (box.letters.size() > MOST) {
            tell(player, box.letters.remove(0));
        }
    }

    /** Letters still on their way to {@code player} and not yet on a hawk. */
    public static int waiting(ServerPlayer player) {
        Box box = BOXES.get(player.getUUID());
        return box == null ? 0 : box.letters.size();
    }

    private static void tell(ServerPlayer player, ItemStack letter) {
        WorldNews.say(player, LetterItem.title(letter), LetterItem.text(letter), ChatFormatting.GOLD);
    }

    @SubscribeEvent
    public static void onLetterTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && player.tickCount % 10 == 0) {
            tick(player, 10);
        }
    }

    public static void tick(ServerPlayer player, int ticks) {
        Box box = BOXES.get(player.getUUID());
        if (box == null || box.letters.isEmpty() || !player.isAlive() || box.hawk != null && !box.hawk.isRemoved()) {
            return;
        }
        if (!player.serverLevel().canSeeSky(player.blockPosition().above())) {
            box.calm = 0;
            box.waited += ticks;
            if (box.waited > PATIENCE) {
                box.letters.forEach(l -> tell(player, l));
                BOXES.remove(player.getUUID());
            }
            return;
        }
        box.calm = Supplementary.fighting(player) || player.isSpectator() ? 0 : box.calm + ticks;
        if (box.calm >= CALM) {
            box.hawk = fly(player, new ArrayList<>(box.letters));
            box.letters.clear();
            box.waited = box.calm = 0;
        }
    }

    /** One comes out of the sky with {@code letters} for {@code player}. */
    public static LetterHawk fly(ServerPlayer player, List<ItemStack> letters) {
        ServerLevel level = player.serverLevel();
        LetterHawk hawk = NoirmEntities.LETTER_HAWK.get().create(level);
        if (hawk == null) {
            letters.forEach(l -> player.getInventory().placeItemBackInInventory(l));
            return null;
        }
        hawk.carry(player, letters);
        level.addFreshEntity(hawk);
        return hawk;
    }

    static void burn(Player player, InteractionHand hand) {
        if (player.level() instanceof ServerLevel level) {
            float side = (hand == InteractionHand.MAIN_HAND ? 1 : -1) * 0.34f, yaw = (float) Math.toRadians(player.getYRot());
            Vec3 at = player.position().add(-Math.sin(yaw) * 0.6 - Math.cos(yaw) * side, 0.95, Math.cos(yaw) * 0.6 - Math.sin(yaw) * side);
            Ink.of(InkKind.FLAMES, InkLook.FIRE).at(at).size(0.45f).life(22).send(level);
        }
    }

    @SubscribeEvent
    public static void onLetterLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Box box = BOXES.remove(event.getEntity().getUUID());
        if (box != null && box.hawk != null && !box.hawk.isRemoved() && event.getEntity() instanceof ServerPlayer player) {
            box.hawk.handOver(player); // they have it when they come back
        }
    }

    @SubscribeEvent
    public static void onLettersStop(ServerStoppedEvent event) {
        BOXES.clear();
    }
}
