package com.noirm.rinnegan;

import com.noirm.player.ShinobiData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** What the Rinnegan's own screen ({@code client/rinnegan/RinneScreen}) asks and is told: everybody you have beaten, which of them takes which path, and what you did. */
public final class RinneScreens {
    /** So many faces travel in one packet (each is a whole body). */
    private static final int AT_ONCE = 16;
    /** Parts of a body nobody needs to draw it. */
    private static final String[] UNSEEN = {"Brain", "Attributes", "ForgeData", "Inventory", "Route", "StatXp", "JutsuXp", "Taught", "ArmorDropChances", "HandDropChances", "Rotation", "Air", "Pos"};

    private RinneScreens() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Word.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Word::encode).decoder(Word::decode).consumerMainThread(Word::handle).add();
        channel.messageBuilder(Roster.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Roster::encode).decoder(Roster::decode).consumerMainThread(Roster::handle).add();
        channel.messageBuilder(Choose.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Choose::encode).decoder(Choose::decode).consumerMainThread(Choose::handle).add();
        return id;
    }

    /** Something the Rinnegan has to say: small, over the wheel's bar or beside the eyes, never across the picture. */
    public record Word(Component text) {
        void encode(FriendlyByteBuf buf) {
            buf.writeComponent(text);
        }

        static Word decode(FriendlyByteBuf buf) {
            return new Word(buf.readComponent());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            RinnePackets.client(context, () -> () -> com.noirm.client.rinnegan.CentreView.word(this));
        }
    }

    /** One of those {@code player} has beaten. */
    public record Face(UUID id, String name, int day, float worth, CompoundTag body) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUUID(id);
            buf.writeUtf(name);
            buf.writeVarInt(day);
            buf.writeFloat(worth);
            buf.writeNbt(body);
        }

        static Face decode(FriendlyByteBuf buf) {
            return new Face(buf.readUUID(), buf.readUtf(), buf.readVarInt(), buf.readFloat(), buf.readNbt());
        }
    }

    /** A part of them ({@code first}: the page starts anew), who has which place, the deeds, which beast stays, and words: the name they earned (may be empty), then the places named after them. */
    public record Roster(boolean first, List<Face> faces, List<UUID> places, int[] deeds, int stays, List<Component> words) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(first);
            buf.writeCollection(faces, (b, f) -> f.encode(b));
            buf.writeCollection(places, FriendlyByteBuf::writeUUID);
            buf.writeVarIntArray(deeds);
            buf.writeVarInt(stays);
            buf.writeCollection(words, FriendlyByteBuf::writeComponent);
        }

        static Roster decode(FriendlyByteBuf buf) {
            return new Roster(buf.readBoolean(), buf.readList(Face::decode), buf.readList(FriendlyByteBuf::readUUID), buf.readVarIntArray(), buf.readVarInt(), buf.readList(FriendlyByteBuf::readComponent));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            RinnePackets.client(context, () -> () -> com.noirm.client.rinnegan.SixPage.roster(this));
        }
    }

    /** {@code who} takes {@code path} ({@link RinneSix#NOBODY}: whoever is best). */
    public record Choose(int path, UUID who) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(path);
            buf.writeUUID(who);
        }

        static Choose decode(FriendlyByteBuf buf) {
            return new Choose(buf.readByte(), buf.readUUID());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            RinnePackets.server(context, (player, data) -> {
                if (RinneSix.choose(player, data, path, who)) {
                    places(player, data);
                }
            });
        }
    }

    /** Who stands where, and everything else that isn't a face. */
    static void places(ServerPlayer player, ShinobiData data) {
        send(player, data, false, List.of());
    }

    private static void send(ServerPlayer player, ShinobiData data, boolean first, List<Face> faces) {
        RinneData rinne = data.eyes().rinne();
        com.noirm.network.NoirmNetwork.sendToPlayer(player, new Roster(first, faces, Arrays.asList(rinne.places()), rinne.deeds(), rinne.stays(), RinneTales.words(player, rinne)));
    }

    /** Everybody, a few at a time. */
    static void ask(ServerPlayer player, ShinobiData data) {
        List<WheelDead.Dead> dead = WheelDead.of(player.server).beaten(player.getUUID());
        for (int from = 0; from == 0 || from < dead.size(); from += AT_ONCE) {
            List<Face> faces = new ArrayList<>();
            for (WheelDead.Dead one : dead.subList(from, Math.min(dead.size(), from + AT_ONCE))) {
                CompoundTag body = one.body().copy();
                for (String gone : UNSEEN) {
                    body.remove(gone);
                }
                faces.add(new Face(one.id(), one.name(), (int) (one.when() / 24000), one.worth(), body));
            }
            send(player, data, from == 0, faces);
        }
    }
}
