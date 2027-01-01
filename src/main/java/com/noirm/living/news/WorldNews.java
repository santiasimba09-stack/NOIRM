package com.noirm.living.news;

import com.noirm.living.history.WorldHistory;
import com.noirm.network.NoirmNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * World news: a chat line plus a popup sized by its {@link NewsTier}. Every post is also written in the world's
 * chronicle ({@link WorldHistory#record}), so {@code /noirm history} can show what happened while you were away.
 */
public final class WorldNews {
    /** The last posts sent to each player this session (tests read it: fake players have no connection). */
    private static final java.util.Map<java.util.UUID, List<NewsPacket>> SENT = new java.util.HashMap<>();

    private WorldNews() {}

    /** News for everyone on the server. */
    public static void post(MinecraftServer server, NewsTier tier, String key, Object... args) {
        post(server, server.getPlayerList().getPlayers(), tier, key, args);
    }

    /** News for one player (their parents, their rival, their clan). */
    public static void tell(ServerPlayer player, NewsTier tier, String key, Object... args) {
        post(player.server, List.of(player), tier, key, args);
    }

    /**
     * Sends news {@code key} (the title is {@code key + ".title"}) to {@code players} and records it in the
     * chronicle once.
     */
    public static void post(MinecraftServer server, List<ServerPlayer> players, NewsTier tier, String key, Object... args) {
        Component title = Component.translatable(key + ".title");
        MutableComponent text = Component.translatable(key, args);
        ChatFormatting colour = switch (tier) {
            case LOCAL -> ChatFormatting.GRAY;
            case REGIONAL -> ChatFormatting.GOLD;
            case WORLD -> ChatFormatting.RED;
        };
        if (server != null) {
            WorldHistory.get(server).record(tier, key, args);
        }
        NewsPacket packet = new NewsPacket(tier, title, text);
        for (ServerPlayer p : new ArrayList<>(players)) {
            if (tier == NewsTier.REGIONAL) {
                LetterPost.send(p, title, text);
            } else {
                say(p, title, text, colour);
                NoirmNetwork.sendToPlayer(p, packet);
            }
            List<NewsPacket> list = SENT.computeIfAbsent(p.getUUID(), u -> new ArrayList<>());
            list.add(packet);
            if (list.size() > 20) {
                list.remove(0);
            }
        }
    }

    static void say(ServerPlayer player, Component title, Component text, ChatFormatting colour) {
        player.sendSystemMessage(Component.literal("✦ ").append(title.copy()).append(": ").append(text.copy()).withStyle(colour));
    }

    /** The posts sent to {@code player} this session, oldest first (tests). */
    public static List<NewsPacket> sentTo(ServerPlayer player) {
        return SENT.getOrDefault(player.getUUID(), List.of());
    }

    public static void clear() {
        SENT.clear();
    }
}
