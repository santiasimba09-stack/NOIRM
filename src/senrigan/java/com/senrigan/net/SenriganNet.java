package com.senrigan.net;

import com.senrigan.Senrigan;
import com.senrigan.horizon.Sight;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Senrigan's own packets. */
public final class SenriganNet {
    private static final String VERSION = "2";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(Senrigan.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);

    /** You walked into a region (its kind of country, its word, its land), or found a wonder (its name; word -1). */
    public record Place(String what, int word, String land) {}

    /** How the water under your boat runs (blocks a tick, squared). */
    public record Current(float x, float z) {}

    /** The season and how far it is (0 to 4, whole numbers are the middles of spring, summer, autumn, winter); -1: the world has none. */
    public record Season(float at) {}

    private SenriganNet() {}

    public static void register() {
        CHANNEL.messageBuilder(Place.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> b.writeUtf(m.what).writeVarInt(m.word + 1).writeUtf(m.land))
                .decoder(b -> new Place(b.readUtf(), b.readVarInt() - 1, b.readUtf()))
                .consumerMainThread((m, c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.senrigan.client.life.PlaceCard.show(m))).add();
        CHANNEL.messageBuilder(Current.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> {
                    b.writeFloat(m.x);
                    b.writeFloat(m.z);
                })
                .decoder(b -> new Current(b.readFloat(), b.readFloat()))
                .consumerMainThread((m, c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.senrigan.client.life.Drift.now(m))).add();
        CHANNEL.messageBuilder(Season.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> b.writeFloat(m.at))
                .decoder(b -> new Season(b.readFloat()))
                .consumerMainThread((m, c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.senrigan.client.life.SeasonColours.now(m.at))).add();
        CHANNEL.messageBuilder(Sight.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Sight::write)
                .decoder(Sight::read)
                .consumerMainThread((m, c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.senrigan.client.far.Sights.show(m))).add();
    }

    public static void send(ServerPlayer to, Object packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), packet);
    }
}
