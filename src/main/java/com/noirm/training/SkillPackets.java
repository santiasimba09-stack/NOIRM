package com.noirm.training;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Server to client: your {@link Skills}, for the screens (protocol 79). */
public final class SkillPackets {
    private SkillPackets() {}

    /** What the client knows of its own player's skills (plain numbers: safe on both sides). */
    public static volatile Sync mine = new Sync(filled(10f), new float[Skills.Skill.values().length]);

    private static float[] filled(float value) {
        float[] out = new float[Skills.Skill.values().length];
        java.util.Arrays.fill(out, value);
        return out;
    }

    public record Sync(float[] value, float[] progress) {
        public static Sync of(SkillData data) {
            Skills.Skill[] all = Skills.Skill.values();
            float[] v = new float[all.length], p = new float[all.length];
            for (Skills.Skill s : all) {
                v[s.ordinal()] = data.get(s);
                p[s.ordinal()] = data.progress(s);
            }
            return new Sync(v, p);
        }

        public float of(Skills.Skill skill) {
            return value[skill.ordinal()];
        }

        public void encode(FriendlyByteBuf buf) {
            for (int i = 0; i < value.length; i++) {
                buf.writeFloat(value[i]);
                buf.writeFloat(progress[i]);
            }
        }

        public static Sync decode(FriendlyByteBuf buf) {
            int n = Skills.Skill.values().length;
            float[] v = new float[n], p = new float[n];
            for (int i = 0; i < n; i++) {
                v[i] = buf.readFloat();
                p[i] = buf.readFloat();
            }
            return new Sync(v, p);
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            mine = this;
            context.get().setPacketHandled(true);
        }
    }

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Sync.class, id++, net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Sync::encode).decoder(Sync::decode).consumerMainThread(Sync::handle).add();
        return id;
    }
}
