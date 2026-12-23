package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.dojutsu.kamui.Kamui;
import com.noirm.dojutsu.kamui.KamuiData;
import com.noirm.dojutsu.kamui.KamuiSpace;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkEvent;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * Server → client: the state of each eye and of the Kamui, for the two eye icons ({@code client/eyes/EyeHud}).
 * A packet of its own (not part of the powers sync) so the eye HUD can change without touching that packet.
 * Sent whenever it changes (checked twice a second) and at once after a big change (an eye going blind, a cover).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class EyeSync {
    private static final Map<ServerPlayer, EyeState> SENT = new WeakHashMap<>();

    private EyeSync() {}

    /** One eye: whether it's there, blind, its strain (0–100) and its Mangekyō ability (-1: none). */
    public record Eye(boolean present, boolean blind, float strain, int ability) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(present);
            buf.writeBoolean(blind);
            buf.writeFloat(strain);
            buf.writeByte(ability);
        }

        static Eye decode(FriendlyByteBuf buf) {
            return new Eye(buf.readBoolean(), buf.readBoolean(), buf.readFloat(), buf.readByte());
        }

        public MangekyoAbility mangekyo() {
            MangekyoAbility[] all = MangekyoAbility.values();
            return ability >= 0 && ability < all.length ? all[ability] : null;
        }
    }

    /**
     * Everything the eye HUD shows. {@code stage}: tomoe 0–3; {@code pattern}: the Mangekyō pattern; {@code stored}:
     * items in the Kamui; {@code captives}: creatures held there; {@code phaseTicks}: ticks of intangibility left
     * (0 = solid); {@code inside}: in the Kamui dimension; {@code safety}: seconds until a held player is let out;
     * {@code shut}: the Mangekyō is held back, so the eyes show plain tomoe.
     */
    public record EyeState(Eye left, Eye right, int stage, int pattern, boolean mangekyo, boolean eternal, boolean active,
                           boolean covered, boolean transplanted, int stored, int captives, int phaseTicks, boolean inside,
                           int safety, boolean shut) {
        public static final EyeState NONE = new EyeState(new Eye(false, false, 0, -1), new Eye(false, false, 0, -1),
                0, 0, false, false, false, false, false, 0, 0, 0, false, -1, false);

        public Eye eye(EyeSide side) {
            return side == EyeSide.LEFT ? left : right;
        }

        public void encode(FriendlyByteBuf buf) {
            left.encode(buf);
            right.encode(buf);
            buf.writeByte(stage);
            buf.writeVarInt(pattern);
            int flags = (mangekyo ? 1 : 0) | (eternal ? 2 : 0) | (active ? 4 : 0) | (covered ? 8 : 0) | (transplanted ? 16 : 0)
                    | (inside ? 32 : 0) | (shut ? 64 : 0);
            buf.writeByte(flags);
            buf.writeVarInt(stored);
            buf.writeVarInt(captives);
            buf.writeVarInt(phaseTicks);
            buf.writeVarInt(safety + 1);
        }

        public static EyeState decode(FriendlyByteBuf buf) {
            Eye left = Eye.decode(buf);
            Eye right = Eye.decode(buf);
            int stage = buf.readByte();
            int pattern = buf.readVarInt();
            int flags = buf.readByte();
            return new EyeState(left, right, stage, pattern, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0,
                    (flags & 8) != 0, (flags & 16) != 0, buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), (flags & 32) != 0,
                    buf.readVarInt() - 1, (flags & 64) != 0);
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.eyes.ClientEyes.accept(this));
            context.get().setPacketHandled(true);
        }
    }

    /** The player's eye state now. */
    public static EyeState state(ServerPlayer player) {
        EyeData eyes = ShinobiCapability.get(player).map(d -> d.eyes()).orElse(null);
        if (eyes == null || !eyes.hasEyes() && !eyes.hasMangekyo()) {
            // No Sharingan, but someone else's Kamui may hold them: they still see the time left.
            return KamuiSpace.inside(player) ? new EyeState(EyeState.NONE.left(), EyeState.NONE.right(), 0, 0, false, false,
                    false, false, false, 0, 0, 0, true, KamuiSpace.safetyLeft(player), false) : EyeState.NONE;
        }
        Eye[] each = new Eye[2];
        for (EyeSide side : EyeSide.values()) {
            boolean present = eyes.hasEye(side);
            MangekyoAbility ability = eyes.hasMangekyo() && present ? eyes.ability(side) : null;
            each[side.ordinal()] = new Eye(present, present && eyes.isBlind(side), present ? eyes.strain(side) : 0,
                    ability == null ? -1 : ability.ordinal());
        }
        boolean kamui = eyes.hasAbility(MangekyoAbility.KAMUI);
        KamuiData data = kamui ? KamuiData.get(player.server) : null;
        int stored = 0;
        int captives = 0;
        if (data != null) {
            java.util.UUID origin = KamuiSpace.origin(player);
            stored = countStored(data, origin);
            captives = data.captivesOf(origin).size();
        }
        return new EyeState(each[0], each[1], eyes.sharinganStage(), eyes.pattern(), eyes.hasMangekyo(), eyes.isEternal(),
                eyes.isActive(), eyes.isCovered(), eyes.isTransplanted(), stored, captives, wholeSeconds(Kamui.phaseTicksLeft(player)),
                KamuiSpace.inside(player), KamuiSpace.safetyLeft(player), eyes.arts().isShut());
    }

    /** Phase time rounded up to whole seconds, so a phased player's state changes once a second, not every check. */
    static int wholeSeconds(int ticks) {
        return ticks <= 0 ? 0 : (ticks + 19) / 20 * 20;
    }

    private static int countStored(KamuiData data, java.util.UUID origin) {
        int n = 0;
        var box = data.storage(origin);
        for (int i = 0; i < box.getContainerSize(); i++) {
            n += box.getItem(i).getCount();
        }
        return n;
    }

    /** Sends the state now (after a big change). */
    public static void send(ServerPlayer player) {
        EyeState state = state(player);
        SENT.put(player, state);
        NoirmNetwork.sendToPlayer(player, state);
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 10 != 0) {
            return;
        }
        EyeState now = state(player);
        EyeState was = SENT.get(player);
        if (!now.equals(was)) {
            SENT.put(player, now);
            NoirmNetwork.sendToPlayer(player, now);
        }
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player);
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player);
        }
    }

}
