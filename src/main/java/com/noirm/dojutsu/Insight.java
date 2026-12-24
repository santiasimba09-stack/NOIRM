package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.chakra.ChakraIdentity;
import com.noirm.clan.Nature;
import com.noirm.combat.HiddenMist;
import com.noirm.data.BodyMaps;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.WoodClone;
import com.noirm.genjutsu.GenjutsuMinds;
import com.noirm.jiraiya.Disguise;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.world.hunt.HunterSquads;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Eye of Insight (docs/WAVE_SHARINGAN.md): what open Sharingan eyes read. The jutsu in someone's hand seals, the
 * colour of every ninja's chakra, what is off about them (an illusion, a disguise, a body hidden in the air), and
 * words from lips too far to hear. Also keeps the client up to date on how the eyes have grown.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Insight {
    /** What is off about someone. */
    public static final int GENJUTSU = 1, DISGUISED = 2, HIDDEN = 4, CLONE = 8, OPENING = 16;
    /** How far chakra is read, and how many bodies at most. */
    public static final double CHAKRA_RANGE = 32, TRUTH_RANGE = 64;
    static final int MAX_READINGS = 24;
    /** Lips: nearer than this you simply hear them; someone speaks about this often. */
    public static final double LIPS_MIN = 14, LIPS_MAX = 40;
    static final int LIPS_EVERY = 160, LIPS_TICKS = 70;
    /** Everyday lines ({@code lips.noirm.idle.0}…). */
    static final int IDLE_LINES = 8;

    private static final Map<Player, EyePackets.Growth> SENT = BodyMaps.weak();
    private static final Map<Player, Boolean> READING = BodyMaps.weak();

    private Insight() {}

    // ---------------------------------------------------------------- hand seals

    /** {@code caster} started weaving seals for {@code ticks}: every open Sharingan near enough reads which jutsu. */
    public static void seals(LivingEntity caster, ResourceLocation id, int ticks) {
        if (caster.level().isClientSide()) {
            return;
        }
        for (ServerPlayer player : caster.level().getEntitiesOfClass(ServerPlayer.class, caster.getBoundingBox().inflate(TomoeTree.SEAL_RANGE_FAR))) {
            if (readsSeals(player, caster)) {
                EyeFight.readSeals(player, id);
                JutsuDefinition def = JutsuData.get(id);
                Nature nature = def == null ? null : def.nature().orElse(null);
                NoirmNetwork.sendToPlayer(player, new EyePackets.Words(caster.getId(), sealText(id, nature),
                        nature == null ? 0xF0E8E8 : nature.color(), Math.max(20, ticks + 10), false));
            }
        }
    }

    static Component sealText(ResourceLocation id, Nature nature) {
        return nature == null ? Sharingan.jutsuName(id) : Component.literal(nature.kanji() + " ").append(Sharingan.jutsuName(id));
    }

    /** Whether {@code reader}'s eyes can follow {@code caster}'s hands right now. */
    public static boolean readsSeals(Player reader, LivingEntity caster) {
        double range = TomoeTree.has(reader, EyeSkill.FAR_HANDS) ? TomoeTree.SEAL_RANGE_FAR : TomoeTree.SEAL_RANGE;
        return reader != caster && Sharingan.activeStage(reader) >= 1 && reader.distanceTo(caster) <= range && Sharingan.isWatching(reader, caster);
    }

    // ---------------------------------------------------------------- chakra

    /** What {@code reader}'s eyes find wrong with {@code body} (flags; needs two tomoe). */
    public static int flags(Player reader, LivingEntity body) {
        if (Sharingan.activeStage(reader) < Sharingan.PRECOGNITION_STAGE) {
            return 0;
        }
        int flags = (GenjutsuMinds.inScene(body) ? GENJUTSU : 0) | (EyeFight.opening(reader, body) ? OPENING : 0);
        if (body instanceof Player && Disguise.disguised(body)) {
            flags |= DISGUISED;
        }
        if (body.isInvisible()) {
            flags |= HIDDEN;
        }
        if (body instanceof WoodClone && ShinobiCapability.get(reader).map(d -> d.eyes().isMangekyoActive()).orElse(false)) {
            flags |= CLONE; // no ordinary Sharingan tells Hashirama's clones apart
        }
        return flags;
    }

    /** How much of its chakra {@code body} has left, 0-20. */
    static int level(LivingEntity body) {
        float share = body instanceof Player player ? ShinobiCapability.get(player).map(d -> d.getChakra() / Math.max(1f, d.getMaxChakra())).orElse(0f)
                : body instanceof SparringNinja ninja ? ninja.chakra() / Math.max(1f, ninja.maxChakra()) : 0f;
        return Math.max(0, Math.min(20, Math.round(share * 20)));
    }

    static List<EyePackets.Reading> read(Player reader) {
        List<LivingEntity> bodies = new ArrayList<>(reader.level().getEntitiesOfClass(LivingEntity.class, reader.getBoundingBox().inflate(TomoeTree.has(reader, EyeSkill.TRUTH) ? TRUTH_RANGE : CHAKRA_RANGE),
                e -> e != reader && e.isAlive() && !e.isSpectator() && (e instanceof SparringNinja one && (one.mangekyoLook() & com.noirm.rinnegan.RinneSix.DRIVEN) == 0 || e instanceof Player)
                        && !HiddenMist.hidden(reader, e))); // the Hidden Mist blinds the Sharingan too (canon: chakra fills it)
        bodies.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(reader)));
        boolean levels = TomoeTree.has(reader, EyeSkill.CHAKRA_LEVEL);
        List<EyePackets.Reading> out = new ArrayList<>();
        for (LivingEntity body : bodies.subList(0, Math.min(MAX_READINGS, bodies.size()))) {
            out.add(new EyePackets.Reading(body.getId(), ChakraIdentity.displayColor(body), flags(reader, body), levels ? level(body) : -1));
        }
        return out;
    }

    // ---------------------------------------------------------------- lips

    /** What {@code ninja} is saying, as {@code reader} reads it. */
    static Component lips(Player reader, SparringNinja ninja) {
        HunterSquads.Hunt hunt = HunterSquads.huntOf(ninja);
        if (hunt != null) {
            Player prey = reader.level().getPlayerByUUID(hunt.player);
            Component name = prey == null ? Component.translatable("lips.noirm.someone") : prey.getDisplayName();
            return hunt.hunters.isEmpty() ? Component.translatable("lips.noirm.scout", name)
                    : Component.translatable("lips.noirm.hunters." + ninja.getRandom().nextInt(2), name, hunt.hunters.size());
        }
        if (ninja.getTarget() != null) {
            return ninja.getTarget() == reader ? Component.translatable("lips.noirm.you")
                    : Component.translatable("lips.noirm.target", ninja.getTarget().getDisplayName());
        }
        return Component.translatable("lips.noirm.idle." + ninja.getRandom().nextInt(IDLE_LINES));
    }

    private static void readLips(ServerPlayer reader) {
        List<SparringNinja> far = reader.level().getEntitiesOfClass(SparringNinja.class, reader.getBoundingBox().inflate(LIPS_MAX),
                n -> n.isAlive() && !(n instanceof com.noirm.entity.ShadowClone) && !com.noirm.rinnegan.RinneNpcs.ownWords(n)
                        && n.distanceTo(reader) >= LIPS_MIN && n.distanceTo(reader) <= LIPS_MAX && Sharingan.isWatching(reader, n));
        if (far.isEmpty()) {
            return;
        }
        // those who hunt you speak first
        SparringNinja speaker = far.stream().filter(HunterSquads::isHuntNinja).findFirst().orElse(far.get(reader.getRandom().nextInt(far.size())));
        NoirmNetwork.sendToPlayer(reader, new EyePackets.Words(speaker.getId(), lips(reader, speaker), 0xE8E0E0, LIPS_TICKS, true));
    }

    // ---------------------------------------------------------------- the client

    static void sendGrowth(ServerPlayer player, ShinobiData data) {
        EyePackets.Growth now = EyePackets.Growth.of(data);
        SENT.put(player, now);
        NoirmNetwork.sendToPlayer(player, now);
    }

    static EyePackets.Ledger ledger(Player player, ShinobiData data) {
        List<EyePackets.Line> lines = new ArrayList<>();
        for (EyeGrowth.Seen s : data.eyes().growth().ledger()) {
            ResourceLocation id = ResourceLocation.tryParse(s.id);
            JutsuDefinition def = s.move || id == null ? null : JutsuData.get(id);
            int needed = def == null ? 1 : CopyLedger.needed(player, CopyLedger.kind(id, def));
            lines.add(new EyePackets.Line(s.id, s.move, s.from, s.day, s.watches, Math.min(needed, 99), s.copied,
                    def != null && !s.copied && !CopyLedger.canMould(data, def)));
        }
        java.util.Collections.reverse(lines); // the newest first
        return new EyePackets.Ledger(lines);
    }

    @SubscribeEvent
    public static void insightTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 10 != 0) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        if (!EyePackets.Growth.of(data).equals(SENT.get(player))) {
            sendGrowth(player, data);
        }
        TomoeTree.tickBody(player);
        EyeFight.study(player);
        boolean open = data.eyes().activeStage() > 0;
        if (open || READING.getOrDefault(player, false)) {
            READING.put(player, open);
            NoirmNetwork.sendToPlayer(player, new EyePackets.Readings(open ? read(player) : List.of()));
        }
        if (open && player.tickCount % LIPS_EVERY == 0) {
            readLips(player);
        }
        if (player.tickCount % 40 == 0 && data.eyes().sharinganStage() > 0) {
            CopyLedger.unlockSeen(player, data);
        }
    }

    @SubscribeEvent
    public static void insightLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ShinobiCapability.get(player).ifPresent(d -> sendGrowth(player, d));
        }
    }
}
