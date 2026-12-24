package com.noirm.dojutsu;

import com.noirm.client.eyes.MangekyoWheel;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.PowerVisuals;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The Mangekyō's own key (docs/WAVE_MANGEKYO.md). A tap shows or hides the pattern (the tomoe stay). Held, it opens a
 * wheel with everything these eyes can do, so none of it needs a loadout slot: the left eye's powers on the left, the
 * right eye's on the right, Susanoo in the middle. Each slice may have more <b>uses</b> on the wheel's outer rim: the first
 * of them is what crouching does when the jutsu is cast from the loadout; Amaterasu's others are the shapes its flames
 * take. Tapped twice, the key repeats the last power used.
 */
public final class EyeWheel {
    /** One more use of a power: what it is called ({@code wheel.noirm.second.<name>}), and whether it is free. */
    private record Use(String name, boolean free) {}

    private static final Map<String, List<Use>> USES = Map.of(
            "amaterasu", List.of(new Use("own_flames_out", true), new Use("spear", false), new Use("thorns", false), new Use("call", false)),
            "telekinesis", List.of(new Use("clear_marks", true)),
            "yatagarasu", List.of(new Use("scatter", false)),
            "ohirume", List.of(new Use("ride", false)),
            "tokoyo", List.of(new Use("still_all", false)),
            "kamui", List.of(new Use("warp_self", false)),
            "kamui_release", List.of(new Use("open_store", true)));

    private record Last(ResourceLocation id, int use) {}

    /** What each player's eyes did last (the key, tapped twice, does it again). */
    private static final Map<LivingEntity, Last> LAST = com.noirm.data.BodyMaps.weak();

    /** Whose use from the wheel's rim is running right now, and which (server thread only). */
    private static LivingEntity seconding;
    private static String using = "";

    /** The giant's own: worn close or let go, and (Eternal) its other weapon. Both free. */
    private static final List<Use> GIANT = List.of(new Use("", true), new Use(Susanoo.CHANGE, true));

    private EyeWheel() {}

    /** Does {@code caster} want a jutsu's second use: crouching, or picked on the wheel's rim? */
    public static boolean second(LivingEntity caster) {
        return seconding == caster || caster.isShiftKeyDown();
    }

    /** Which use was picked on the rim ({@code wheel.noirm.second.<name>}); empty when none was. */
    public static String use(LivingEntity caster) {
        return seconding == caster ? using : "";
    }

    /** Was the second use running now picked on the wheel (rather than by crouching)? */
    public static boolean picked(LivingEntity caster) {
        return seconding == caster;
    }

    // ---------------------------------------------------------------- the key

    /** A tap: lets go of what the wheel started, or else goes on from the rings to the Mangekyō, the plain Sharingan and back to the rings; without rings, shows or hides the Mangekyō. */
    public static void tap(ServerPlayer player) {
        ShinobiCapability.get(player).ifPresent(data -> {
            if (JutsuCaster.letGo(player)) {
                return;
            }
            EyeData eyes = data.eyes();
            if (com.noirm.rinnegan.Rinnegan.flip(player, data) || !usable(player, eyes)) {
                return;
            }
            if (eyes.isMangekyoActive()) {
                shut(player, data);
            } else {
                open(player, data);
            }
        });
    }

    private static boolean usable(ServerPlayer player, EyeData eyes) {
        if (!eyes.hasMangekyo() || eyes.isBlind()) {
            player.displayClientMessage(Component.translatable(eyes.hasMangekyo() ? "message.noirm.mangekyo.blind" : "message.noirm.mangekyo.none"), true);
            return false;
        }
        return true;
    }

    /** Opens the eyes, if they're closed, and the Mangekyō in them. */
    public static void open(ServerPlayer player, ShinobiData data) {
        EyeData eyes = data.eyes();
        if (eyes.isMangekyoActive()) {
            return;
        }
        eyes.arts().setShut(false);
        eyes.growth().setKnowsKey(true);
        if (eyes.isCovered()) {
            Sharingan.cover(player, data, false);
        }
        if (eyes.isActive()) { // (opened from shut, setActive makes the sound)
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), com.noirm.sound.NoirmSounds.EYE_MANGEKYO.get(),
                    SoundSource.PLAYERS, 1f, 1f);
            MangekyoAbilities.glint(player);
        }
        Sharingan.setActive(player, data, true);
        changed(player, data);
    }

    /** Back to plain tomoe; a Susanoo can't stand without the Mangekyō. */
    public static void shut(ServerPlayer player, ShinobiData data) {
        data.eyes().arts().setShut(true);
        Susanoo.dismiss(player);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), com.noirm.sound.NoirmSounds.EYE_CLOSE.get(), SoundSource.PLAYERS, 0.8f, 0.9f);
        changed(player, data);
    }

    private static void changed(ServerPlayer player, ShinobiData data) {
        data.markPowersDirty();
        PowerVisuals.broadcast(player);
        EyeSync.send(player);
    }

    // ---------------------------------------------------------------- the wheel

    /** What the wheel shows for one jutsu. {@code eye}: 0 left, 1 right, 2 both. {@code why}: a language key, empty when it's ready. */
    public record Slice(ResourceLocation id, int eye, int cooldown, int maxCooldown, int cost, float strain, boolean charge, String why, int rest,
                        List<Rim> rims) {
        /** One of the uses on the rim; {@code why}: a language key, empty when it can be used. */
        public record Rim(String name, String why) {}

        void encode(FriendlyByteBuf buf) {
            buf.writeResourceLocation(id);
            buf.writeByte(eye);
            buf.writeVarInt(cooldown);
            buf.writeVarInt(maxCooldown);
            buf.writeVarInt(cost);
            buf.writeFloat(strain);
            buf.writeBoolean(charge);
            buf.writeUtf(why);
            buf.writeVarInt(rest);
            buf.writeCollection(rims, (b, r) -> {
                b.writeUtf(r.name());
                b.writeUtf(r.why());
            });
        }

        static Slice decode(FriendlyByteBuf buf) {
            return new Slice(buf.readResourceLocation(), buf.readByte(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readFloat(),
                    buf.readBoolean(), buf.readUtf(), buf.readVarInt(), buf.readList(b -> new Rim(b.readUtf(), b.readUtf())));
        }
    }

    /** Everything these eyes can do, left eye first. */
    public static List<Slice> slices(Player player, ShinobiData data) {
        EyeData eyes = data.eyes();
        List<Slice> out = new ArrayList<>();
        Set<ResourceLocation> seen = new LinkedHashSet<>();
        for (EyeSide side : EyeSide.values()) {
            for (MangekyoAbility ability : new MangekyoAbility[] {eyes.ability(side), eyes.arts().donor(side)}) {
                if (ability == null || !eyes.carries(ability, side)) {
                    continue;
                }
                for (ResourceLocation id : ability.jutsu(side)) {
                    if (seen.add(id)) {
                        add(out, player, data, id, side.ordinal(), ability.strain());
                    }
                }
            }
        }
        if (!eyes.isTransplanted()) {
            add(out, player, data, Mangekyo.SUSANOO, 2, Susanoo.SUMMON_STRAIN);
        }
        return out;
    }

    private static void add(List<Slice> out, Player player, ShinobiData data, ResourceLocation id, int eye, float strain) {
        JutsuDefinition def = JutsuData.get(id);
        if (def == null || !data.jutsu().knows(id)) {
            return;
        }
        String key = key(id);
        EyeData eyes = data.eyes();
        String why = "";
        int rest = 0;
        if (eye < 2 && eyes.isBlind(EyeSide.values()[eye]) || eye == 2 && eyes.workingEyes() < 2 && !Susanoo.blindly(eyes)) {
            why = "wheel.noirm.why.blind";
        } else if (key.equals("kotoamatsukami") && !player.getAbilities().instabuild && (rest = (int) MangekyoAbilities.kotoRest(eyes, player.level())) > 0) {
            why = "wheel.noirm.why.rests";
        } else if (!player.getAbilities().instabuild && data.getChakra() < JutsuCaster.cost(player, id, def)) {
            why = "wheel.noirm.why.chakra";
        }
        List<Slice.Rim> rims = new ArrayList<>();
        for (Use use : USES.getOrDefault(key, List.of())) {
            rims.add(new Slice.Rim(use.name(), why.endsWith("blind") ? why : lacks(player, data, use)));
        }
        if (id.equals(Mangekyo.SUSANOO) && Susanoo.isActive(player)) {
            rims.add(new Slice.Rim(Susanoo.stage(player) >= Susanoo.WARRIOR && !Susanoo.isWorn(player) ? "wear" : "let_go", ""));
            if (Susanoo.otherArms(player) != null) {
                rims.add(new Slice.Rim(Susanoo.CHANGE, ""));
            }
        }
        out.add(new Slice(id, eye, data.jutsu().cooldown(id), Math.max(1, JutsuCaster.cooldown(player, id, def)),
                Math.round(JutsuCaster.cost(player, id, def)), eyes.isEternal() ? 0 : strain, def.cast() == com.noirm.jutsu.CastType.CHARGE, why, rest, rims));
    }

    /** What still keeps {@code player} from this use of the black fire: its shapes are learned by burning. */
    private static String lacks(Player player, ShinobiData data, Use use) {
        FlameShape shape = FlameShape.of(use.name());
        return shape == null || shape.known(data) || player.getAbilities().instabuild ? "" : "wheel.noirm.why.flames_" + shape.name().toLowerCase(java.util.Locale.ROOT);
    }

    private static String key(ResourceLocation id) {
        return id.getPath().substring(id.getPath().lastIndexOf('/') + 1);
    }

    /** The second use of {@code id} ({@link #pick(ServerPlayer, ResourceLocation, int)}). */
    public static JutsuCaster.Result pick(ServerPlayer player, ResourceLocation id, boolean second) {
        return pick(player, id, second ? 0 : -1);
    }

    /**
     * A slice was picked: {@code use} -1 is the power itself, 0 and up its uses along the rim. Opens the eyes first if
     * they're closed. Returns what came of it (public for tests).
     */
    public static JutsuCaster.Result pick(ServerPlayer player, ResourceLocation id, int use) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        boolean giant = id.equals(Mangekyo.SUSANOO);
        if (data == null || !Mangekyo.isMangekyoJutsu(id) || !data.jutsu().knows(id) || !(giant && Susanoo.blindly(data.eyes())) && !usable(player, data.eyes())) {
            return JutsuCaster.Result.UNKNOWN;
        }
        if (!data.eyes().isBlind()) {
            open(player, data);
        }
        JutsuCaster.Result result = JutsuCaster.Result.OK;
        if (use >= 0) {
            List<Use> uses = giant ? GIANT : USES.getOrDefault(key(id), List.of());
            if (use >= Math.max(1, uses.size())) {
                return JutsuCaster.Result.UNKNOWN;
            }
            Use known = uses.isEmpty() ? new Use("", true) : uses.get(use);
            String lacks = lacks(player, data, known);
            if (!lacks.isEmpty()) {
                player.displayClientMessage(Component.translatable(lacks), true);
                return JutsuCaster.Result.UNKNOWN;
            }
            JutsuDefinition def = JutsuData.get(id);
            float cost = known.free() || player.getAbilities().instabuild ? 0 : JutsuCaster.cost(player, id, def);
            if (!known.free() && data.jutsu().cooldown(id) > 0) {
                result = JutsuCaster.Result.COOLDOWN;
            } else {
                result = JutsuCaster.checkRequirements(player, id, def);
                if (result == JutsuCaster.Result.OK && cost > 0 && !data.tryConsumeChakra(cost)) {
                    result = JutsuCaster.Result.NO_CHAKRA;
                }
            }
            if (result == JutsuCaster.Result.OK) {
                com.noirm.rinnegan.Rinnegan.makeWay(player, data, id);
                seconding = player;
                using = known.name();
                try {
                    JutsuCaster.executeNow(player, id, def, !known.free());
                } finally {
                    seconding = null;
                    using = "";
                }
            }
        } else {
            result = JutsuCaster.fromWheel(player, data, id);
        }
        if (result != JutsuCaster.Result.OK) {
            player.displayClientMessage(Component.translatable("message.noirm.jutsu." + result.name().toLowerCase(java.util.Locale.ROOT)), true);
        } else {
            LAST.put(player, new Last(id, use));
        }
        data.markPowersDirty();
        return result;
    }

    /** The key tapped twice: what these eyes did last, again. False if they did nothing yet. */
    public static boolean repeat(ServerPlayer player) {
        Last last = LAST.get(player);
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (last == null || data == null || !data.jutsu().knows(last.id())) {
            player.displayClientMessage(Component.translatable("message.noirm.mangekyo.nothing_yet"), true);
            return false;
        }
        pick(player, last.id(), last.use());
        return true;
    }

    // ---------------------------------------------------------------- packets

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Press.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Press::encode).decoder(Press::decode).consumerMainThread(Press::handle).add();
        channel.messageBuilder(Pick.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Pick::encode).decoder(Pick::decode).consumerMainThread(Pick::handle).add();
        channel.messageBuilder(Shown.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Shown::encode).decoder(Shown::decode).consumerMainThread(Shown::handle).add();
        return id;
    }

    /** Client → server: the key was tapped, tapped twice, or held (the wheel opened and wants to know what's on it). */
    public record Press(int how) {
        public static final int TAP = 0, HELD = 1, TWICE = 2;

        void encode(FriendlyByteBuf buf) {
            buf.writeByte(how);
        }

        static Press decode(FriendlyByteBuf buf) {
            return new Press(buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null && player.isAlive()) {
                if (how == TWICE) {
                    repeat(player);
                } else if (how == HELD) {
                    ShinobiCapability.get(player).ifPresent(data -> NoirmNetwork.sendToPlayer(player,
                            new Shown(data.eyes().hasMangekyo() ? slices(player, data) : List.of(), data.eyes().susanooColor())));
                } else {
                    tap(player);
                }
            }
            context.get().setPacketHandled(true);
        }
    }

    public record Pick(ResourceLocation id, int use) {
        void encode(FriendlyByteBuf buf) {
            buf.writeResourceLocation(id);
            buf.writeByte(use);
        }

        static Pick decode(FriendlyByteBuf buf) {
            return new Pick(buf.readResourceLocation(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null && player.isAlive()) {
                pick(player, id, use);
            }
            context.get().setPacketHandled(true);
        }
    }

    /** Server → client: what the wheel shows. */
    public record Shown(List<Slice> slices, int color) {
        void encode(FriendlyByteBuf buf) {
            buf.writeCollection(slices, (b, s) -> s.encode(b));
            buf.writeInt(color);
        }

        static Shown decode(FriendlyByteBuf buf) {
            return new Shown(buf.readList(Slice::decode), buf.readInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> MangekyoWheel.receive(this));
            context.get().setPacketHandled(true);
        }
    }
}
