package com.noirm.science;

import com.noirm.network.NoirmNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Science packets (docs/WAVE_SCIENCE.md, protocol 53): the gauge's and the scan's holograms, the simulator's menu, its
 * HUD state and its results, and the two machine HUDs (reflex trainer, chakra press). Client → server: start a
 * simulation, pin or forget a record.
 */
public final class SciencePackets {
    private SciencePackets() {}

    /** Registers the packets after the others ({@code NoirmNetwork.register}); returns the next free id. */
    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Gauge.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Gauge::encode).decoder(Gauge::decode).consumerMainThread(Gauge::handle).add();
        channel.messageBuilder(Scan.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Scan::encode).decoder(Scan::decode).consumerMainThread(Scan::handle).add();
        channel.messageBuilder(SimMenu.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SimMenu::encode).decoder(SimMenu::decode).consumerMainThread(SimMenu::handle).add();
        channel.messageBuilder(SimState.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SimState::encode).decoder(SimState::decode).consumerMainThread(SimState::handle).add();
        channel.messageBuilder(SimResult.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SimResult::encode).decoder(SimResult::decode).consumerMainThread(SimResult::handle).add();
        channel.messageBuilder(ReflexState.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ReflexState::encode).decoder(ReflexState::decode).consumerMainThread(ReflexState::handle).add();
        channel.messageBuilder(PressState.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PressState::encode).decoder(PressState::decode).consumerMainThread(PressState::handle).add();
        channel.messageBuilder(SimStart.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SimStart::encode).decoder(SimStart::decode).consumerMainThread(SimStart::handle).add();
        channel.messageBuilder(SimRecordAction.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SimRecordAction::encode).decoder(SimRecordAction::decode).consumerMainThread(SimRecordAction::handle).add();
        return id;
    }

    // ================================================================ the gauge

    public record Gauge(ChakraGauge.Reading reading) {
        public void encode(FriendlyByteBuf buf) {
            ChakraGauge.Reading r = reading;
            buf.writeComponent(r.name());
            buf.writeBoolean(r.self());
            buf.writeByte(r.classCode());
            buf.writeFloat(r.power());
            buf.writeFloat(r.ratio());
            buf.writeVarInt(r.rows().size());
            for (ChakraGauge.Row row : r.rows()) {
                buf.writeUtf(row.key(), 32);
                buf.writeFloat(row.value());
                buf.writeFloat(row.xp());
                buf.writeFloat(row.toNext());
                buf.writeFloat(row.growth());
                buf.writeFloat(row.boost());
                buf.writeByte(row.cap());
                buf.writeBoolean(row.known());
            }
            buf.writeFloat(r.chakra());
            buf.writeFloat(r.maxChakra());
            buf.writeFloat(r.regen());
            buf.writeFloat(r.costCut());
            buf.writeFloat(r.strainCut());
            buf.writeVarInt(r.boosts().size());
            r.boosts().forEach(buf::writeComponent);
            buf.writeBoolean(r.modern());
        }

        public static Gauge decode(FriendlyByteBuf buf) {
            Component name = buf.readComponent();
            boolean self = buf.readBoolean();
            int code = buf.readByte();
            float power = buf.readFloat(), ratio = buf.readFloat();
            int n = Math.min(16, buf.readVarInt());
            List<ChakraGauge.Row> rows = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                rows.add(new ChakraGauge.Row(buf.readUtf(32), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                        buf.readFloat(), buf.readByte(), buf.readBoolean()));
            }
            float chakra = buf.readFloat(), max = buf.readFloat(), regen = buf.readFloat(), cost = buf.readFloat(), strain = buf.readFloat();
            int b = Math.min(32, buf.readVarInt());
            List<Component> boosts = new ArrayList<>();
            for (int i = 0; i < b; i++) {
                boosts.add(buf.readComponent());
            }
            return new Gauge(new ChakraGauge.Reading(name, self, code, power, ratio, rows, chakra, max, regen, cost, strain, boosts,
                    buf.readBoolean()));
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.science.ScienceClient.gauge(reading));
            context.get().setPacketHandled(true);
        }
    }

    public static void sendGauge(ServerPlayer player, ChakraGauge.Reading reading) {
        NoirmNetwork.sendToPlayer(player, new Gauge(reading));
    }

    // ================================================================ the scan

    public record Scan(PotentialScan.Result result) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(result.growth().length);
            for (float g : result.growth()) {
                buf.writeFloat(g);
            }
            buf.writeUtf(result.grade(), 4);
            buf.writeVarInt(result.lines().size());
            for (PotentialScan.Line line : result.lines()) {
                buf.writeUtf(line.section(), 16);
                buf.writeComponent(line.text());
                buf.writeInt(line.color());
            }
        }

        public static Scan decode(FriendlyByteBuf buf) {
            int n = Math.min(16, buf.readVarInt());
            float[] growth = new float[n];
            for (int i = 0; i < n; i++) {
                growth[i] = buf.readFloat();
            }
            String grade = buf.readUtf(4);
            int m = Math.min(64, buf.readVarInt());
            List<PotentialScan.Line> lines = new ArrayList<>();
            for (int i = 0; i < m; i++) {
                lines.add(new PotentialScan.Line(buf.readUtf(16), buf.readComponent(), buf.readInt()));
            }
            return new Scan(new PotentialScan.Result(growth, grade, lines));
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.science.ScienceClient.scan(result));
            context.get().setPacketHandled(true);
        }
    }

    public static void sendScan(ServerPlayer player, PotentialScan.Result result) {
        NoirmNetwork.sendToPlayer(player, new Scan(result));
    }

    // ================================================================ the simulator's menu

    /** One record as the menu shows it; {@code preview} holds what the hologram needs (skin, eyes, gear). */
    public record Entry(String id, Component name, int classCode, String clan, float power, int wins, int losses, int bestTicks,
                        boolean pinned, String source, CompoundTag preview) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(id, 64);
            buf.writeComponent(name);
            buf.writeByte(classCode);
            buf.writeUtf(clan, 64);
            buf.writeFloat(power);
            buf.writeVarInt(wins);
            buf.writeVarInt(losses);
            buf.writeVarInt(bestTicks);
            buf.writeBoolean(pinned);
            buf.writeUtf(source, 32);
            buf.writeNbt(preview);
        }

        static Entry decode(FriendlyByteBuf buf) {
            return new Entry(buf.readUtf(64), buf.readComponent(), buf.readByte(), buf.readUtf(64), buf.readFloat(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readUtf(32), buf.readNbt());
        }
    }

    /** The pod's menu: the records (newest first), the pod, whether the world is modern, the best scores. */
    public record SimMenu(BlockPos pod, boolean modern, List<Entry> entries, int reflexBest, int pressBest, int wins, int losses) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(pod);
            buf.writeBoolean(modern);
            buf.writeVarInt(entries.size());
            entries.forEach(e -> e.encode(buf));
            buf.writeVarInt(reflexBest);
            buf.writeVarInt(pressBest);
            buf.writeVarInt(wins);
            buf.writeVarInt(losses);
        }

        public static SimMenu decode(FriendlyByteBuf buf) {
            BlockPos pod = buf.readBlockPos();
            boolean modern = buf.readBoolean();
            int n = Math.min(SimRecords.MAX + 4, buf.readVarInt());
            List<Entry> entries = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                entries.add(Entry.decode(buf));
            }
            return new SimMenu(pod, modern, entries, buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.science.ScienceClient.simMenu(this));
            context.get().setPacketHandled(true);
        }
    }

    /** What a record's hologram needs: skin, eyes, tails, style, armour and held items. */
    static CompoundTag preview(SimRecords.Record r) {
        CompoundTag body = r.body();
        CompoundTag t = new CompoundTag();
        t.putString("Skin", body.getString("Skin"));
        t.putByte("Sharingan", body.getByte("Sharingan"));
        t.putInt("Tails", body.getInt("Tails"));
        t.putString("Style", body.getString("Style"));
        t.putFloat("Speed", body.getFloat("Speed"));
        t.putFloat("Taijutsu", body.getFloat("Taijutsu"));
        if (body.contains("ArmorItems", Tag.TAG_LIST)) {
            t.put("ArmorItems", body.getList("ArmorItems", Tag.TAG_COMPOUND).copy());
        }
        if (body.contains("HandItems", Tag.TAG_LIST)) {
            t.put("HandItems", body.getList("HandItems", Tag.TAG_COMPOUND).copy());
        }
        return t;
    }

    public static SimMenu menu(ServerPlayer player, BlockPos pod) {
        List<SimRecords.Record> records = SimRecords.list(player);
        List<Entry> entries = new ArrayList<>();
        for (int i = records.size() - 1; i >= 0; i--) {
            SimRecords.Record r = records.get(i);
            entries.add(new Entry(r.id(), r.name(), r.classCode(), r.clan(), r.power(), r.wins(), r.losses(), r.bestTicks(), r.pinned(),
                    r.source(), preview(r)));
        }
        return new SimMenu(pod, TechAge.modern(player.level()), entries, ScienceData.best(player, "Reflex"), ScienceData.best(player, "Press"),
                ScienceData.count(player, "SimWins"), ScienceData.count(player, "SimLosses"));
    }

    /** Opens the pod's menu for {@code player} (or says why not). */
    public static void openSimMenu(ServerPlayer player, BlockPos pod) {
        if (Simulator.inSession(player) || InnerWorlds.inner(player.level())) {
            player.displayClientMessage(Component.translatable("sim.noirm.busy").withStyle(net.minecraft.ChatFormatting.AQUA), true);
            return;
        }
        NoirmNetwork.sendToPlayer(player, menu(player, pod));
    }

    // ================================================================ the simulator's HUD

    /**
     * A running simulation as the HUD shows it ({@code active} false: none). {@code countdown}: ticks until the copies
     * appear; {@code left}: fight ticks left; {@code eject}: ticks sneak has been held.
     */
    public record SimState(boolean active, Component name, int count, int copiesLeft, int countdown, int left, boolean over, boolean won,
                           String why, int eject, int strength, String arena) {
        public static final SimState NONE = new SimState(false, Component.empty(), 0, 0, 0, 0, false, false, "", 0, 0, "");

        public void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(active);
            if (!active) {
                return;
            }
            buf.writeComponent(name);
            buf.writeByte(count);
            buf.writeByte(copiesLeft);
            buf.writeVarInt(countdown);
            buf.writeVarInt(left);
            buf.writeBoolean(over);
            buf.writeBoolean(won);
            buf.writeUtf(why, 16);
            buf.writeVarInt(eject);
            buf.writeVarInt(strength);
            buf.writeUtf(arena, 16);
        }

        public static SimState decode(FriendlyByteBuf buf) {
            if (!buf.readBoolean()) {
                return NONE;
            }
            return new SimState(true, buf.readComponent(), buf.readByte(), buf.readByte(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(),
                    buf.readBoolean(), buf.readUtf(16), buf.readVarInt(), buf.readVarInt(), buf.readUtf(16));
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.science.ScienceClient.simState(this));
            context.get().setPacketHandled(true);
        }
    }

    public static SimState state(Simulator.Session s) {
        if (s == null) {
            return SimState.NONE;
        }
        long now = s.level.getGameTime();
        int countdown = s.spawned ? 0 : (int) Math.max(0, s.spawnAt - now);
        int left = s.spawned ? (int) Math.max(0, Simulator.MAX_TICKS - (now - s.fightStart)) : Simulator.MAX_TICKS;
        return new SimState(true, s.record.name(), s.count, s.copies.size(), countdown, left, s.over, s.won, s.why, s.sneakTicks,
                Math.round(s.strength * 100), s.arena.key());
    }

    public static void sendSimState(ServerPlayer player, Simulator.Session s) {
        NoirmNetwork.sendToPlayer(player, state(s));
    }

    // ================================================================ the results card

    /** What a fight taught one stat: XP, points gained, and whether it's at the sim cap. */
    public record Gain(String key, float xp, int points, boolean capped) {}

    public record SimResult(Component name, boolean won, String why, int ticks, int beaten, int count, boolean best, int bestTicks,
                            List<Gain> gains) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeComponent(name);
            buf.writeBoolean(won);
            buf.writeUtf(why, 16);
            buf.writeVarInt(ticks);
            buf.writeByte(beaten);
            buf.writeByte(count);
            buf.writeBoolean(best);
            buf.writeVarInt(bestTicks);
            buf.writeVarInt(gains.size());
            for (Gain g : gains) {
                buf.writeUtf(g.key(), 32);
                buf.writeFloat(g.xp());
                buf.writeVarInt(g.points());
                buf.writeBoolean(g.capped());
            }
        }

        public static SimResult decode(FriendlyByteBuf buf) {
            Component name = buf.readComponent();
            boolean won = buf.readBoolean();
            String why = buf.readUtf(16);
            int ticks = buf.readVarInt(), beaten = buf.readByte(), count = buf.readByte();
            boolean best = buf.readBoolean();
            int bestTicks = buf.readVarInt();
            int n = Math.min(16, buf.readVarInt());
            List<Gain> gains = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                gains.add(new Gain(buf.readUtf(32), buf.readFloat(), buf.readVarInt(), buf.readBoolean()));
            }
            return new SimResult(name, won, why, ticks, beaten, count, best, bestTicks, gains);
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.science.ScienceClient.simResult(this));
            context.get().setPacketHandled(true);
        }
    }

    public static void sendSimResult(ServerPlayer player, Simulator.Session s, int ticks, List<Gain> gains, boolean best) {
        SimRecords.Record now = null;
        int index = SimRecords.indexOf(player, s.record.id());
        if (index >= 0) {
            now = SimRecords.get(player, index);
        }
        NoirmNetwork.sendToPlayer(player, new SimResult(s.record.name(), s.won, s.why, ticks, s.beaten, s.count, best,
                now == null ? 0 : now.bestTicks(), gains));
    }

    // ================================================================ the machines' HUDs

    /** The reflex trainer's round: ticks left, score, darts fired, hits, streak. */
    public record ReflexState(boolean running, int left, int score, int fired, int dodged, int hit, int streak, int best) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(running);
            buf.writeVarInt(left);
            buf.writeVarInt(score);
            buf.writeVarInt(fired);
            buf.writeVarInt(dodged);
            buf.writeVarInt(hit);
            buf.writeVarInt(streak);
            buf.writeVarInt(best);
        }

        public static ReflexState decode(FriendlyByteBuf buf) {
            return new ReflexState(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.science.ScienceClient.reflex(this));
            context.get().setPacketHandled(true);
        }
    }

    static void sendReflex(ServerPlayer player, Machines.Reflex r, boolean running, int left) {
        NoirmNetwork.sendToPlayer(player, new ReflexState(running, left, r.score(), r.fired, r.dodged + r.perfect + r.slipped, r.hit, r.streak,
                ScienceData.best(player, "Reflex")));
    }

    /**
     * The chakra press's dial: the needle (0–1), which way and how fast it moves, the band, the streak. {@code result}: 1
     * a hit just now, -1 a miss, 0 nothing new.
     */
    public record PressState(boolean running, float needle, float dir, float speed, float centre, float width, int streak, int best,
                             int hits, int misses, int result) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(running);
            buf.writeFloat(needle);
            buf.writeFloat(dir);
            buf.writeFloat(speed);
            buf.writeFloat(centre);
            buf.writeFloat(width);
            buf.writeVarInt(streak);
            buf.writeVarInt(best);
            buf.writeVarInt(hits);
            buf.writeVarInt(misses);
            buf.writeByte(result);
        }

        public static PressState decode(FriendlyByteBuf buf) {
            return new PressState(buf.readBoolean(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readByte());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.science.ScienceClient.press(this));
            context.get().setPacketHandled(true);
        }
    }

    static void sendPress(ServerPlayer player, Machines.Press p, boolean running, int result) {
        NoirmNetwork.sendToPlayer(player, new PressState(running, (float) p.needle, (float) p.dir, (float) p.speed, (float) p.centre,
                (float) p.width, p.streak, Math.max(p.bestStreak, ScienceData.best(player, "Press")), p.hits, p.misses, result));
    }

    // ================================================================ client → server

    /** Start a simulation from the pod's menu. */
    public record SimStart(BlockPos pod, String recordId, String arena, int count, int level, boolean crew) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(pod);
            buf.writeUtf(recordId, 64);
            buf.writeUtf(arena, 16);
            buf.writeByte(count);
            buf.writeByte(level);
            buf.writeBoolean(crew);
        }

        public static SimStart decode(FriendlyByteBuf buf) {
            return new SimStart(buf.readBlockPos(), buf.readUtf(64), buf.readUtf(16), buf.readByte(), buf.readByte(), buf.readBoolean());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            context.get().setPacketHandled(true);
            if (player == null) {
                return;
            }
            if (!podInReach(player, pod)) {
                player.displayClientMessage(Component.translatable("sim.noirm.no_pod").withStyle(net.minecraft.ChatFormatting.RED), true);
                return;
            }
            int index = SimRecords.indexOf(player, recordId);
            Simulator.Result result = Simulator.start(player, index, Simulator.Arena.byKey(arena), count, level, crew);
            if (result != Simulator.Result.OK) {
                player.displayClientMessage(Component.translatable("sim.noirm.result." + result.name().toLowerCase(java.util.Locale.ROOT))
                        .withStyle(net.minecraft.ChatFormatting.RED), true);
            }
        }
    }

    /** Pin, unpin or forget a record from the pod's menu (then the menu is sent again). */
    public record SimRecordAction(BlockPos pod, String recordId, String action) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(pod);
            buf.writeUtf(recordId, 64);
            buf.writeUtf(action, 16);
        }

        public static SimRecordAction decode(FriendlyByteBuf buf) {
            return new SimRecordAction(buf.readBlockPos(), buf.readUtf(64), buf.readUtf(16));
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            context.get().setPacketHandled(true);
            if (player == null || !podInReach(player, pod)) {
                return;
            }
            int index = SimRecords.indexOf(player, recordId);
            if (index < 0) {
                return;
            }
            switch (action) {
                case "pin" -> SimRecords.pin(player, index, true);
                case "unpin" -> SimRecords.pin(player, index, false);
                case "forget" -> SimRecords.forget(player, index);
                default -> {
                    return;
                }
            }
            NoirmNetwork.sendToPlayer(player, menu(player, pod));
        }
    }

    /** {@code player} stands within {@link Simulator#POD_REACH} of a simulator pod at {@code pod}. */
    static boolean podInReach(ServerPlayer player, BlockPos pod) {
        return player.level().getBlockState(pod).is(Science.SIMULATOR_POD.get())
                && player.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(pod)) <= Simulator.POD_REACH;
    }
}
