package com.noirm.network;

import com.noirm.client.ClientShinobiData;
import com.noirm.player.ShinobiData;
import com.noirm.training.Supplementary;
import com.noirm.training.TrainingSystem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server → client: the player's chakra, stamina and the seven trained stats (the core four plus CTL, WIL and DUR, with progress toward the
 * next point, 0..1), for the HUD; and, for a jinchūriki, the beast's chakra on your bar ({@link Beast}).
 */
public record SyncShinobiDataPacket(float chakra, float maxChakra, float stamina, float maxStamina,
                                    float taijutsu, float taijutsuProgress, float speed, float speedProgress,
                                    float vitality, float vitalityProgress, float reserves, float reservesProgress,
                                    float control, float controlProgress, float willpower, float willpowerProgress, String style,
                                    float durability, float durabilityProgress, Beast beast) {

    /**
     * The beast's side of the bar (com.noirm.biju.BeastChakra): {@code lent} on your bar now of {@code lentMax} opened,
     * {@code left} still inside the beast, its {@code mood} (BeastMood ordinal) and whether it told you its name.
     */
    public record Beast(float lent, float lentMax, float left, int mood, boolean knowsName) {
        public static final Beast NONE = new Beast(0f, 0f, 0f, 0, false);

        public static Beast of(com.noirm.biju.BijuData biju) {
            return biju.isJinchuriki() ? new Beast(biju.lent(), biju.lentMax(), biju.beastChakra(), biju.mood().ordinal(), biju.knowsName()) : NONE;
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeFloat(lent);
            buf.writeFloat(lentMax);
            buf.writeFloat(left);
            buf.writeByte(mood);
            buf.writeBoolean(knowsName);
        }

        static Beast decode(FriendlyByteBuf buf) {
            return new Beast(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readByte(), buf.readBoolean());
        }
    }

    public static SyncShinobiDataPacket of(ShinobiData data) {
        return new SyncShinobiDataPacket(data.getChakra(), data.getMaxChakra(), data.getStamina(), data.getMaxStamina(),
                data.getTaijutsu(), TrainingSystem.progress(data, TrainingSystem.Stat.TAIJUTSU),
                data.getSpeed(), TrainingSystem.progress(data, TrainingSystem.Stat.SPEED),
                data.getVitality(), TrainingSystem.progress(data, TrainingSystem.Stat.VITALITY),
                data.getReserves(), TrainingSystem.progress(data, TrainingSystem.Stat.RESERVES),
                data.getControl(), Supplementary.progress(data, Supplementary.Stat.CONTROL),
                data.getWillpower(), Supplementary.progress(data, Supplementary.Stat.WILLPOWER),
                com.noirm.combat.StyleSystem.styleOf(data).getPath(),
                data.getDurability(), TrainingSystem.progress(data, TrainingSystem.Stat.DURABILITY), Beast.of(data.biju()));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeFloat(chakra);
        buf.writeFloat(maxChakra);
        buf.writeFloat(stamina);
        buf.writeFloat(maxStamina);
        buf.writeFloat(taijutsu);
        buf.writeFloat(taijutsuProgress);
        buf.writeFloat(speed);
        buf.writeFloat(speedProgress);
        buf.writeFloat(vitality);
        buf.writeFloat(vitalityProgress);
        buf.writeFloat(reserves);
        buf.writeFloat(reservesProgress);
        buf.writeFloat(control);
        buf.writeFloat(controlProgress);
        buf.writeFloat(willpower);
        buf.writeFloat(willpowerProgress);
        buf.writeUtf(style, 64);
        buf.writeFloat(durability);
        buf.writeFloat(durabilityProgress);
        beast.encode(buf);
    }

    public static SyncShinobiDataPacket decode(FriendlyByteBuf buf) {
        return new SyncShinobiDataPacket(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readUtf(64),
                buf.readFloat(), buf.readFloat(), Beast.decode(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ClientShinobiData.update(this);
        context.get().setPacketHandled(true);
    }
}
