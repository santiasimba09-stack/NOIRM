package com.noirm.creator;

import com.noirm.clan.Clan;
import com.noirm.clan.ClanIdentity;
import com.noirm.clan.ClanTrait;
import com.noirm.clan.Nature;
import com.noirm.clan.WorldClans;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** The character creation packets: the screen's state, the player's choices, and looks for everyone. */
public final class CreatorPackets {
    private CreatorPackets() {}

    /** Registers the packets after the others ({@code NoirmNetwork.register}); returns the next free id. */
    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(State.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(State::encode).decoder(State::decode).consumerMainThread(State::handle).add();
        channel.messageBuilder(LookSync.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LookSync::encode).decoder(LookSync::decode).consumerMainThread(LookSync::handle).add();
        channel.messageBuilder(Action.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Action::encode).decoder(Action::decode).consumerMainThread(Action::handle).add();
        channel.messageBuilder(Finish.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Finish::encode).decoder(Finish::decode).consumerMainThread(Finish::handle).add();
        channel.messageBuilder(OpenCard.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OpenCard::encode).decoder(OpenCard::decode).consumerMainThread(OpenCard::handle).add();
        channel.messageBuilder(com.noirm.living.origin.Opening.Seen.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(com.noirm.living.origin.Opening.Seen::encode).decoder(com.noirm.living.origin.Opening.Seen::decode)
                .consumerMainThread(com.noirm.living.origin.Opening.Seen::handle).add();
        return id;
    }

    /**
     * What one genetics roll gives, for the screen: the clan's name, natures (ordinal → affinity),
     * traits, kekkei genkai, and the stats (RES, TAI, SPD, CTL, WIL) before and after traits.
     */
    public record RollView(String clanName, boolean canon, String kekkeiGenkai, List<Map.Entry<Integer, Float>> natures,
                           List<Integer> traits, int[] base, float[] stats,
                           String clanId, Map<com.noirm.traits.Perk, Float> perks, List<String> clanJutsu,
                           List<com.noirm.traits.ProfileSync.TalentView> talents, int hair, int eyes,
                           int talentSet, int talentSets,
                           com.noirm.clan.Bloodline blood, String secondName, boolean secondCanon) {
        static RollView of(GeneticRoll roll, Clan clan) {
            return of(roll, clan, null, 0, 1);
        }

        /** A mixed character (docs/WAVE_UNIQUE.md Part A): two clans. */
        public boolean mixed() {
            return blood != null && !blood.second().isEmpty();
        }

        /** The skin colour the blood rolled (-1 none). */
        public int skin() {
            return blood == null ? -1 : blood.skin();
        }

        /** Tells rolls apart for the screen's colour defaults (a new pair or new colours). */
        public String colourKey() {
            return clanId + "|" + (blood == null ? "" : blood.second() + "|" + blood.hair() + "|" + blood.eyes() + "|" + blood.skin());
        }

        /** {@code talentSet} of {@code talentSets}: which of the talent sets seen for this roll it holds. */
        static RollView of(GeneticRoll roll, Clan clan, Clan second, int talentSet, int talentSets) {
            List<Map.Entry<Integer, Float>> natures = new ArrayList<>();
            List<Integer> traits = new ArrayList<>();
            if (roll.hasBlood()) { // a rolled bloodline: its natures, traits, perks and colours
                com.noirm.clan.Bloodline blood = roll.blood();
                blood.natures().entrySet().stream()
                        .sorted(Map.Entry.<Nature, Float>comparingByValue().reversed())
                        .forEach(e -> natures.add(Map.entry(e.getKey().ordinal(), e.getValue())));
                blood.traits().forEach(t -> traits.add(t.ordinal()));
                List<String> jutsu = new ArrayList<>();
                if (clan != null) {
                    clan.clanJutsu().forEach(id -> jutsu.add(id.toString()));
                }
                if (second != null && second.kekkeiGenkai().isEmpty()) {
                    second.clanJutsu().stream().map(Object::toString).filter(id -> !jutsu.contains(id)).forEach(jutsu::add);
                }
                int defHair = clan == null ? -1 : clan.look().map(Clan.Look::defaultHair).orElse(-1);
                int defEyes = clan == null ? -1 : clan.look().map(Clan.Look::defaultEyes).orElse(-1);
                return new RollView(clan == null ? roll.clanId() : clan.name(), clan != null && clan.canon(),
                        clan == null ? "" : clan.kekkeiGenkai().orElse(""), natures, traits, roll.stats(),
                        CharacterCreator.finalStats(roll, clan), roll.clanId(),
                        com.noirm.traits.ProfileSync.perks(blood.perks()), jutsu,
                        com.noirm.traits.ProfileSync.views(roll.talents()),
                        blood.hair() >= 0 ? blood.hair() : defHair, blood.eyes() >= 0 ? blood.eyes() : defEyes,
                        talentSet, Math.max(1, talentSets), blood,
                        second == null ? blood.second() : second.name(), second != null && second.canon());
            }
            if (clan != null) {
                clan.natures().entrySet().stream()
                        .sorted(Map.Entry.<Nature, Float>comparingByValue().reversed())
                        .forEach(e -> natures.add(Map.entry(e.getKey().ordinal(), e.getValue())));
                clan.traits().forEach(t -> traits.add(t.ordinal()));
            }
            return new RollView(clan == null ? roll.clanId() : clan.name(), clan != null && clan.canon(),
                    clan == null ? "" : clan.kekkeiGenkai().orElse(""), natures, traits, roll.stats(),
                    CharacterCreator.finalStats(roll, clan), roll.clanId(),
                    clan == null ? Map.of() : com.noirm.traits.ProfileSync.perks(clan.perks()),
                    clan == null ? List.of() : clan.clanJutsu().stream().map(Object::toString).toList(),
                    com.noirm.traits.ProfileSync.views(roll.talents()),
                    clan == null ? -1 : clan.look().map(Clan.Look::defaultHair).orElse(-1),
                    clan == null ? -1 : clan.look().map(Clan.Look::defaultEyes).orElse(-1),
                    talentSet, Math.max(1, talentSets), com.noirm.clan.Bloodline.NONE, "", false);
        }

        /** The player's current clan and stats (appearance-only mode). */
        static RollView current(ShinobiData data) {
            ClanIdentity identity = data.identity();
            List<Map.Entry<Integer, Float>> natures = new ArrayList<>();
            identity.natures().forEach((n, a) -> natures.add(Map.entry(n.ordinal(), a)));
            List<Integer> traits = new ArrayList<>();
            identity.traits().forEach(t -> traits.add(t.ordinal()));
            String kekkei = identity.kekkeiGenkai();
            float[] stats = {data.getReserves(), data.getTaijutsu(), data.getSpeed(), data.getControl(), data.getWillpower()};
            int[] base = new int[5];
            for (int i = 0; i < 5; i++) {
                base[i] = Math.round(stats[i]);
            }
            return new RollView(identity.clanName(), identity.isCanon(), kekkei, natures, traits, base, stats, identity.clanId(),
                    com.noirm.traits.ProfileSync.perks(identity.perks()), identity.clanJutsu().stream().map(Object::toString).toList(),
                    com.noirm.traits.ProfileSync.views(data.talents().marked()), -1, -1, 0, 1,
                    identity.lineage(), identity.secondClanName(), identity.isSecondCanon());
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(clanName, 64);
            buf.writeBoolean(canon);
            buf.writeUtf(kekkeiGenkai, 32);
            buf.writeVarInt(natures.size());
            natures.forEach(e -> {
                buf.writeVarInt(e.getKey());
                buf.writeFloat(e.getValue());
            });
            buf.writeVarInt(traits.size());
            traits.forEach(buf::writeVarInt);
            for (int i = 0; i < 5; i++) {
                buf.writeVarInt(base[i]);
                buf.writeFloat(stats[i]);
            }
            buf.writeUtf(clanId, 64);
            com.noirm.traits.ProfileSync.writePerks(buf, perks);
            buf.writeCollection(clanJutsu, (b, s) -> b.writeUtf(s, 256));
            com.noirm.traits.ProfileSync.writeTalents(buf, talents);
            buf.writeInt(hair);
            buf.writeInt(eyes);
            buf.writeVarInt(talentSet);
            buf.writeVarInt(talentSets);
            (blood == null ? com.noirm.clan.Bloodline.NONE : blood).encode(buf);
            buf.writeUtf(secondName, 64);
            buf.writeBoolean(secondCanon);
        }

        static RollView decode(FriendlyByteBuf buf) {
            String name = buf.readUtf(64);
            boolean canon = buf.readBoolean();
            String kekkei = buf.readUtf(32);
            int n = Math.min(buf.readVarInt(), 32);
            List<Map.Entry<Integer, Float>> natures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                natures.add(Map.entry(buf.readVarInt(), buf.readFloat()));
            }
            int t = Math.min(buf.readVarInt(), 32);
            List<Integer> traits = new ArrayList<>();
            for (int i = 0; i < t; i++) {
                traits.add(buf.readVarInt());
            }
            int[] base = new int[5];
            float[] stats = new float[5];
            for (int i = 0; i < 5; i++) {
                base[i] = buf.readVarInt();
                stats[i] = buf.readFloat();
            }
            return new RollView(name, canon, kekkei, natures, traits, base, stats, buf.readUtf(64),
                    com.noirm.traits.ProfileSync.readPerks(buf), buf.readList(b -> b.readUtf(256)),
                    com.noirm.traits.ProfileSync.readTalents(buf), buf.readInt(), buf.readInt(), buf.readVarInt(), buf.readVarInt(),
                    com.noirm.clan.Bloodline.decode(buf), buf.readUtf(64), buf.readBoolean());
        }

        public List<Nature> natureList() {
            List<Nature> out = new ArrayList<>();
            natures.forEach(e -> {
                if (e.getKey() >= 0 && e.getKey() < Nature.values().length) {
                    out.add(Nature.values()[e.getKey()]);
                }
            });
            return out;
        }

        public List<ClanTrait> traitList() {
            List<ClanTrait> out = new ArrayList<>();
            traits.forEach(i -> {
                if (i >= 0 && i < ClanTrait.values().length) {
                    out.add(ClanTrait.values()[i]);
                }
            });
            return out;
        }
    }

    /**
     * Server → the player: the creation screen's state. Mode NONE closes the screen. {@code rolls}
     * holds every roll seen (genetics modes) or the current clan (appearance mode).
     */
    public record State(int mode, boolean held, int rerollsLeft, int chosen, List<RollView> rolls, PlayerLook look, int talentRerollsLeft,
                        String origin, int originRerollsLeft, String birth, float birthQuality, String birthRarity, int birthRerollsLeft,
                        RunView run, String name, List<Childhood.View> moments, List<String> childhood, String dream,
                        List<String> clothes, Kin.View kin, List<Childhood.ChoiceView> chakras, float rareChakra) {
        public static State of(ServerPlayer player, ShinobiData data) {
            CreatorData creator = data.creator();
            List<RollView> rolls = new ArrayList<>();
            if (creator.mode().genetics()) {
                List<GeneticRoll> seen = creator.rolls();
                for (int i = 0; i < seen.size(); i++) {
                    GeneticRoll roll = seen.get(i);
                    rolls.add(RollView.of(roll, CharacterCreator.clanOf(player.server, roll).orElse(null),
                            CharacterCreator.secondOf(player.server, roll).orElse(null), creator.talentChoice(i), creator.talentSetCount(i)));
                }
            } else if (creator.mode() != CreatorData.Mode.NONE) {
                rolls.add(RollView.current(data));
            }
            PlayerLook look = creator.hasLook() ? creator.look() : PlayerLook.random(player.getRandom());
            return new State(creator.mode().ordinal(), creator.held(), creator.rerollsLeft(), creator.chosen(), rolls, look,
                    creator.talentRerollsLeft(), creator.origin(), creator.originRerollsLeft(), // origin: docs/WAVE_UNIQUE.md
                    // the birth (docs/WAVE_GENETICS.md G1): a secret one shows as a village birth
                    creator.birthSecret() ? com.noirm.dna.Births.VILLAGE : creator.birth(), creator.birthQuality(),
                    com.noirm.dna.Births.get(creator.birthSecret() ? com.noirm.dna.Births.VILLAGE : creator.birth()).rarity(),
                    creator.birthRerollsLeft(), RunView.of(player, creator),
                    creator.name(), creator.moments().stream().map(Childhood::view).filter(java.util.Objects::nonNull).toList(), creator.childhood(), creator.dream(),
                    com.noirm.living.origin.Origins.clothes(creator.origin()), Kin.View.of(player.server, creator),
                    com.noirm.chakra.ChakraLooks.common(), com.noirm.chakra.ChakraLooks.rareChance());
        }

        public CreatorData.Mode modeEnum() {
            return CreatorData.Mode.byId(mode);
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeByte(mode);
            buf.writeBoolean(held);
            buf.writeByte(rerollsLeft);
            buf.writeByte(chosen);
            buf.writeVarInt(rolls.size());
            rolls.forEach(r -> r.encode(buf));
            look.encode(buf);
            buf.writeByte(talentRerollsLeft);
            buf.writeUtf(origin, 64);
            buf.writeByte(originRerollsLeft);
            buf.writeUtf(birth, 64);
            buf.writeFloat(birthQuality);
            buf.writeUtf(birthRarity, 32);
            buf.writeByte(birthRerollsLeft);
            run.encode(buf);
            buf.writeUtf(name, 64);
            buf.writeCollection(moments, (b, m) -> m.encode(b));
            buf.writeCollection(childhood, (b, c) -> b.writeUtf(c, 128));
            buf.writeUtf(dream, 32);
            buf.writeCollection(clothes, (b, c) -> b.writeUtf(c, 128));
            kin.encode(buf);
            buf.writeCollection(chakras, (b, c) -> c.encode(b));
            buf.writeFloat(rareChakra);
        }

        public static State decode(FriendlyByteBuf buf) {
            int mode = buf.readByte();
            boolean held = buf.readBoolean();
            int left = buf.readByte();
            int chosen = buf.readByte();
            int n = Math.min(buf.readVarInt(), 64);
            List<RollView> rolls = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                rolls.add(RollView.decode(buf));
            }
            PlayerLook look = PlayerLook.decode(buf);
            int talentLeft = buf.readByte();
            return new State(mode, held, left, chosen, rolls, look, talentLeft, buf.readUtf(64), buf.readByte(),
                    buf.readUtf(64), buf.readFloat(), buf.readUtf(32), buf.readByte(), RunView.decode(buf),
                    buf.readUtf(64), buf.readList(Childhood.View::decode), buf.readList(b -> b.readUtf(128)), buf.readUtf(32),
                    buf.readList(b -> b.readUtf(128)), Kin.View.decode(buf),
                    buf.readList(Childhood.ChoiceView::decode), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.ClientCreator.state(this));
            context.get().setPacketHandled(true);
        }
    }

    /**
     * The run's side of the creator (docs/WAVE_UNIQUE_RUNS.md): each part's pool size, the shared pool, pity, and the
     * real odds of what's on screen (each clan roll's dominant clan, the origin, the birth), with their tiers.
     */
    public record RunView(int[] totals, int sharedLeft, int sharedTotal, boolean pity, int[] misses, float[] clanChances,
                          int[] clanTiers, int[] secondTiers, float originChance, int originTier, float birthChance, int birthTier) {
        static RunView of(ServerPlayer player, CreatorData creator) {
            com.noirm.run.RunSettings s = com.noirm.run.RunSettings.current();
            com.noirm.run.RunSettings.Part[] parts = com.noirm.run.RunSettings.Part.values();
            int[] totals = new int[parts.length];
            int[] misses = new int[parts.length];
            for (int i = 0; i < parts.length; i++) {
                totals[i] = s.rolls(parts[i]);
                misses[i] = creator.misses(parts[i]);
            }
            List<GeneticRoll> seen = creator.mode().genetics() ? creator.rolls() : List.of();
            float[] chances = new float[seen.size()];
            int[] tiers = new int[seen.size()];
            int[] seconds = new int[seen.size()];
            WorldClans clans = WorldClans.get(player.server);
            float generated = 1f - com.noirm.run.RunOdds.canonShare(s, com.noirm.clan.ClanOdds.get().canonShare());
            for (int i = 0; i < chances.length; i++) {
                String id = seen.get(i).clanId();
                boolean canon = clans.find(id).map(Clan::canon).orElse(false);
                chances[i] = canon ? com.noirm.run.RunCatalog.chanceNow(com.noirm.run.RunSettings.Category.CLANS, id) : generated;
                tiers[i] = canon ? com.noirm.run.RunCatalog.tierNow(com.noirm.run.RunSettings.Category.CLANS, id).ordinal() : 0;
                String second = seen.get(i).hasBlood() ? seen.get(i).blood().second() : "";
                seconds[i] = !second.isEmpty() && clans.find(second).map(Clan::canon).orElse(false)
                        ? com.noirm.run.RunCatalog.tierNow(com.noirm.run.RunSettings.Category.CLANS, second).ordinal() : 0;
            }
            String origin = creator.origin();
            String birth = creator.birthSecret() ? com.noirm.dna.Births.VILLAGE : creator.birth();
            return new RunView(totals, creator.sharedLeft(), s.shared(), s.pity(), misses, chances, tiers, seconds,
                    origin.isEmpty() ? 0f : com.noirm.run.RunCatalog.chanceNow(com.noirm.run.RunSettings.Category.ORIGINS, origin),
                    origin.isEmpty() ? 0 : com.noirm.run.RunCatalog.tierNow(com.noirm.run.RunSettings.Category.ORIGINS, origin).ordinal(),
                    birth.isEmpty() ? 0f : com.noirm.run.RunCatalog.chanceNow(com.noirm.run.RunSettings.Category.BIRTHS, birth),
                    birth.isEmpty() ? 0 : com.noirm.run.RunCatalog.tierNow(com.noirm.run.RunSettings.Category.BIRTHS, birth).ordinal());
        }

        /** Pool size of a part (CLAN, GIFTS, ORIGIN, BIRTH). */
        public int total(com.noirm.run.RunSettings.Part part) {
            return totals[part.ordinal()];
        }

        public int misses(com.noirm.run.RunSettings.Part part) {
            return misses[part.ordinal()];
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeVarIntArray(totals);
            buf.writeByte(sharedLeft);
            buf.writeByte(sharedTotal);
            buf.writeBoolean(pity);
            buf.writeVarIntArray(misses);
            buf.writeVarInt(clanChances.length);
            for (int i = 0; i < clanChances.length; i++) {
                buf.writeFloat(clanChances[i]);
                buf.writeByte(clanTiers[i]);
                buf.writeByte(secondTiers[i]);
            }
            buf.writeFloat(originChance);
            buf.writeByte(originTier);
            buf.writeFloat(birthChance);
            buf.writeByte(birthTier);
        }

        static RunView decode(FriendlyByteBuf buf) {
            int[] totals = buf.readVarIntArray(8);
            int sharedLeft = buf.readByte();
            int sharedTotal = buf.readByte();
            boolean pity = buf.readBoolean();
            int[] misses = buf.readVarIntArray(8);
            int n = Math.min(buf.readVarInt(), 64);
            float[] chances = new float[n];
            int[] tiers = new int[n];
            int[] seconds = new int[n];
            for (int i = 0; i < n; i++) {
                chances[i] = buf.readFloat();
                tiers[i] = buf.readByte();
                seconds[i] = buf.readByte();
            }
            return new RunView(totals, sharedLeft, sharedTotal, pity, misses, chances, tiers, seconds, buf.readFloat(), buf.readByte(),
                    buf.readFloat(), buf.readByte());
        }
    }

    /** Server → everyone who sees a player: how that player looks ({@code look} null = their own skin). */
    public record LookSync(int entityId, PlayerLook look, String name) {
        public static LookSync of(Player player) {
            PlayerLook look = ShinobiCapability.get(player).map(Stature::seen).orElse(null);
            return new LookSync(player.getId(), look, ShinobiCapability.get(player).map(NinjaNames::full).orElse(""));
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entityId);
            buf.writeBoolean(look != null);
            if (look != null) {
                look.encode(buf);
            }
            buf.writeUtf(name, 96);
        }

        public static LookSync decode(FriendlyByteBuf buf) {
            int id = buf.readVarInt();
            return new LookSync(id, buf.readBoolean() ? PlayerLook.decode(buf) : null, buf.readUtf(96));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.ClientCreator.look(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Client → server: a button on the creation screen. */
    public record Action(Kind kind, int arg) {
        public enum Kind { REROLL, CHOOSE, CANCEL, TALENT_REROLL, CHOOSE_TALENTS, REROLL_ORIGIN, REROLL_BIRTH, TRADE_FOR_BIRTH, REROLL_PARTNER }

        void encode(FriendlyByteBuf buf) {
            buf.writeEnum(kind);
            buf.writeVarInt(arg);
        }

        static Action decode(FriendlyByteBuf buf) {
            return new Action(buf.readEnum(Kind.class), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) {
                ShinobiCapability.get(player).ifPresent(data -> {
                    switch (kind) {
                        case REROLL -> CharacterCreator.reroll(player, data);
                        case CHOOSE -> CharacterCreator.choose(player, data, arg);
                        case CANCEL -> CharacterCreator.cancel(player, data);
                        case TALENT_REROLL -> CharacterCreator.rerollTalents(player, data);
                        case CHOOSE_TALENTS -> CharacterCreator.chooseTalents(player, data, arg);
                        case REROLL_ORIGIN -> CharacterCreator.rerollOrigin(player, data);
                        case REROLL_BIRTH -> CharacterCreator.rerollBirth(player, data);
                        case TRADE_FOR_BIRTH -> CharacterCreator.tradeOriginForBirth(player, data);
                        case REROLL_PARTNER -> CharacterCreator.rerollPartner(player, data, arg == 1);
                    }
                });
            }
            context.get().setPacketHandled(true);
        }
    }

    /** Server → a player: here is a ninja card to look at; {@code reveal} at the end of making a character, when it is new. */
    public record OpenCard(net.minecraft.nbt.CompoundTag card, boolean reveal) {
        void encode(FriendlyByteBuf buf) {
            buf.writeNbt(card);
            buf.writeBoolean(reveal);
        }

        static OpenCard decode(FriendlyByteBuf buf) {
            return new OpenCard(buf.readNbt(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.ClientCreator.card(NinjaCard.load(card), reveal));
            context.get().setPacketHandled(true);
        }
    }

    /**
     * Client → server: "done": the look, and who you are. {@code chakra}: the shape picked for it ("": as it is born). {@code pose} and {@code light}: how your ninja card shows you.
     */
    public record Finish(PlayerLook look, String name, List<String> childhood, String dream, String pose, String light, String chakra) {
        /** Only a look: what the appearance mode changes. */
        public Finish(PlayerLook look) {
            this(look, "", List.of(), "", "", "", "");
        }

        public void encode(FriendlyByteBuf buf) {
            look.encode(buf);
            buf.writeUtf(name, 64);
            buf.writeCollection(childhood, (b, c) -> b.writeUtf(c, 128));
            buf.writeUtf(dream, 32);
            buf.writeUtf(pose, 16);
            buf.writeUtf(light, 16);
            buf.writeUtf(chakra, 32);
        }

        public static Finish decode(FriendlyByteBuf buf) {
            PlayerLook look = PlayerLook.decode(buf);
            String name = buf.readUtf(64);
            int n = Math.min(buf.readVarInt(), 8);
            List<String> childhood = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                childhood.add(buf.readUtf(128));
            }
            return new Finish(look, name, childhood, buf.readUtf(32), buf.readUtf(16), buf.readUtf(16), buf.readUtf(32));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) {
                ShinobiCapability.get(player).ifPresent(data -> CharacterCreator.finish(player, data, this));
            }
            context.get().setPacketHandled(true);
        }
    }
}
