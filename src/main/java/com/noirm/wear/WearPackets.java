package com.noirm.wear;

import com.noirm.client.wear.WornBy;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** What the wardrobe sends (protocol 79). */
public final class WearPackets {
    private WearPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Sync.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Sync::encode).decoder(Sync::decode).consumerMainThread(Sync::handle).add();
        channel.messageBuilder(Hide.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Hide::encode).decoder(Hide::decode).consumerMainThread(Hide::handle).add();
        channel.messageBuilder(CreativeWear.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CreativeWear::encode).decoder(CreativeWear::decode).consumerMainThread(CreativeWear::handle).add();
        channel.messageBuilder(Adjust.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Adjust::encode).decoder(Adjust::decode).consumerMainThread(Adjust::handle).add();
        return id;
    }

    /** Everything a player wears, for whoever sees them. */
    public record Sync(int player, CompoundTag wear) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(player);
            buf.writeNbt(wear);
        }

        static Sync decode(FriendlyByteBuf buf) {
            return new Sync(buf.readVarInt(), buf.readNbt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> WornBy.receive(player, wear));
            context.get().setPacketHandled(true);
        }
    }

    /** The eye button beside a worn thing: worn, but not shown. */
    public record Hide(int slot, boolean hide) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(slot);
            buf.writeBoolean(hide);
        }

        static Hide decode(FriendlyByteBuf buf) {
            return new Hide(buf.readByte(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            WardrobeData data = player == null ? null : Wearables.of(player);
            if (data != null && slot >= 0 && slot < WearSlot.values().length) {
                data.setHidden(WearSlot.values()[slot], hide);
            }
            context.get().setPacketHandled(true);
        }
    }

    /** In creative the client owns the inventory; the game only lets it speak for its own slots, so ours need this. */
    public record CreativeWear(int slot, ItemStack stack) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(slot);
            buf.writeItem(stack);
        }

        static CreativeWear decode(FriendlyByteBuf buf) {
            return new CreativeWear(buf.readByte(), buf.readItem());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            WardrobeData data = player == null ? null : Wearables.of(player);
            if (data != null && player.isCreative() && slot >= 0 && slot < WearSlot.OURS.size()
                    && (stack.isEmpty() || Wearables.fits(stack, WearSlot.OURS.get(slot)))) {
                data.set(WearSlot.OURS.get(slot), stack.copyWithCount(Math.min(1, stack.getCount())));
            }
            context.get().setPacketHandled(true);
        }
    }

    /** Rolling sleeves or legs up (length 0 to 1), or, with a length below 0, wearing it the next way (a headband's places, a mask aside, a hood down). */
    public record Adjust(int slot, float length) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(slot);
            buf.writeFloat(length);
        }

        static Adjust decode(FriendlyByteBuf buf) {
            return new Adjust(buf.readByte(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null && slot >= 0 && slot < WearSlot.values().length && !Float.isNaN(length)) {
                Wearables.adjust(player, WearSlot.values()[slot], length);
            }
            context.get().setPacketHandled(true);
        }
    }
}
