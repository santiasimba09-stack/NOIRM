package com.noirm.talk;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

/** What goes back and forth in a talk (protocol 83). */
public final class TalkPackets {
    private TalkPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Show.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Show::encode).decoder(Show::decode).consumerMainThread(Show::handle).add();
        channel.messageBuilder(Over.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Over::encode).decoder(Over::decode).consumerMainThread(Over::handle).add();
        channel.messageBuilder(Word.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Word::encode).decoder(Word::decode).consumerMainThread(Word::handle).add();
        channel.messageBuilder(Answer.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(Answer::encode).decoder(Answer::decode).consumerMainThread(Answer::handle).add();
        return id;
    }

    /** How somebody sounds and what their box wears. */
    public record Voice(float pitch, float speed, String seal, int edge) {
        public static Voice of(People.Person p) {
            return new Voice(p.pitch(), p.speed(), p.seal(), p.edge());
        }

        void write(FriendlyByteBuf buf) {
            buf.writeFloat(pitch);
            buf.writeFloat(speed);
            buf.writeUtf(seal, 8);
            buf.writeInt(edge);
        }

        static Voice read(FriendlyByteBuf buf) {
            return new Voice(buf.readFloat(), buf.readFloat(), buf.readUtf(8), buf.readInt());
        }
    }

    /** They say this, page after page, and then wait for one of the answers (none: they have said what they had to say). */
    public record Show(int talk, int entity, Voice voice, List<Component> pages, List<Component> answers) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(talk);
            buf.writeVarInt(entity);
            voice.write(buf);
            buf.writeCollection(pages, FriendlyByteBuf::writeComponent);
            buf.writeCollection(answers, FriendlyByteBuf::writeComponent);
        }

        static Show decode(FriendlyByteBuf buf) {
            return new Show(buf.readVarInt(), buf.readVarInt(), Voice.read(buf), buf.readList(FriendlyByteBuf::readComponent), buf.readList(FriendlyByteBuf::readComponent));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.talk.TalkBox.show(this));
            context.get().setPacketHandled(true);
        }
    }

    /** The talk is over. */
    public record Over(int talk) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(talk);
        }

        static Over decode(FriendlyByteBuf buf) {
            return new Over(buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.talk.TalkBox.over(talk));
            context.get().setPacketHandled(true);
        }
    }

    /** Something said in passing, by {@code entity}; {@code loud}: a shout, in the small dark box. */
    public record Word(int entity, Voice voice, Component text, boolean loud) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            voice.write(buf);
            buf.writeComponent(text);
            buf.writeBoolean(loud);
        }

        static Word decode(FriendlyByteBuf buf) {
            return new Word(buf.readVarInt(), Voice.read(buf), buf.readComponent(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.talk.TalkBox.word(this));
            context.get().setPacketHandled(true);
        }
    }

    /** What you answered; -1: you walked away. {@code cut}: they hadn't finished speaking. */
    public record Answer(int talk, int which, boolean cut) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(talk);
            buf.writeByte(which);
            buf.writeBoolean(cut);
        }

        static Answer decode(FriendlyByteBuf buf) {
            return new Answer(buf.readVarInt(), buf.readByte(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            var player = context.get().getSender();
            context.get().setPacketHandled(true);
            if (player != null) {
                Talk.answer(player, talk, which, cut);
            }
        }
    }
}
