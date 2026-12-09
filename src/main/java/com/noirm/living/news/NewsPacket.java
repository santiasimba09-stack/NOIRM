package com.noirm.living.news;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server → client: show a world-news popup of {@code tier} (the client draws it: {@code client/NewsPopups}). */
public record NewsPacket(NewsTier tier, Component title, Component text) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(tier);
        buf.writeComponent(title);
        buf.writeComponent(text);
    }

    public static NewsPacket decode(FriendlyByteBuf buf) {
        return new NewsPacket(buf.readEnum(NewsTier.class), buf.readComponent(), buf.readComponent());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.NewsPopups.show(tier, title, text));
        context.get().setPacketHandled(true);
    }
}
