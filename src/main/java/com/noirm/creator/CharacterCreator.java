package com.noirm.creator;

import com.noirm.Noirm;
import com.noirm.biju.BijuSystem;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanSystem;
import com.noirm.clan.ClanTrait;
import com.noirm.clan.WorldClans;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * The rules of character creation (blueprint §6). The server decides everything; the client's
 * screen only shows the state and asks.
 *
 * <ul>
 *   <li><b>First join:</b> a newcomer is held in place (frozen, can't be hurt, can't act) and the
 *       creation screen opens. Their first genetics roll is applied straight away, so they always
 *       have a clan even while the screen is open.</li>
 *   <li><b>Genetics:</b> each roll is a clan from this world's clan list
 *       ({@link WorldClans#rollForNewcomer}, the same one villages and NPCs use) plus a blank
 *       stat spread ({@link #STAT_MIN}–{@link #STAT_MAX} each for RES, TAI, SPD, CTL and WIL) that
 *       the clan's traits then raise. You see up to {@link #MAX_ROLLS} rolls (the first, then
 *       {@link #MAX_REROLLS} rerolls); every roll you've seen stays on the list and you keep whichever
 *       one you pick (so a reroll is never a loss).</li>
 *   <li><b>Talents</b> can be rerolled on their own, {@link #MAX_TALENT_REROLLS} times: the chosen roll
 *       keeps its clan and stats and gets a new set of talents. Every set seen stays, and you can go
 *       back to any of them.</li>
 *   <li><b>Finishing</b> saves the look, applies the chosen roll, sets your height (the hitbox
 *       follows) and lets you go.</li>
 * </ul>
 */
public final class CharacterCreator {
    /** Clan rolls a new character sees in all: the first one plus {@link #MAX_REROLLS} rerolls. */
    public static final int MAX_ROLLS = 5;
    /** Rerolls allowed after the first roll (so up to {@link #MAX_ROLLS} rolls are seen). */
    public static final int MAX_REROLLS = MAX_ROLLS - 1;
    /**
     * Talent rerolls, apart from the clan rolls: each gives the chosen roll a fresh set of talents
     * (same clan, same stats). Five is enough to shake off a bad negative talent most of the time
     * without fishing for a perfect set.
     */
    public static final int MAX_TALENT_REROLLS = 5;
    /** The blank stats are rolled between these (inclusive) before traits. */
    public static final int STAT_MIN = 8;
    public static final int STAT_MAX = 12;
    /** What clan traits add on top of the rolled stats (SWIFT and FIERCE keep their old +3). */
    public static final int TRAIT_STAT_BONUS = 2;
    /** Clan rolls one spin costs while one of the two clans is kept (the owner's number). */
    public static final int LOCKED_SPIN_COST = 2;
    public static final int SWIFT_BONUS = 3;
    public static final int FIERCE_BONUS = 3;
    /** Held players drifting further than this from their spot are put back. */
    private static final double HOLD_SLACK = 0.05;

    public static GameRules.Key<GameRules.BooleanValue> CREATION_RULE;

    private CharacterCreator() {}

    /** Called once while the mod loads. */
    public static void registerGameRules() {
        CREATION_RULE = GameRules.register("noirmCharacterCreation", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));
    }

    /** Whether newcomers get the creation screen (gamerule {@code noirmCharacterCreation}, on by default). */
    public static boolean enabled(MinecraftServer server) {
        return CREATION_RULE == null || server.getGameRules().getBoolean(CREATION_RULE);
    }

    // ------------------------------------------------------------ reading

    public static Optional<CreatorData> data(Player player) {
        return ShinobiCapability.get(player).map(ShinobiData::creator);
    }

    /** Held players can't move, be hurt or act. Safe to call for any entity, on either side. */
    public static boolean isHeld(Entity entity) {
        return entity instanceof Player player && (data(player).map(CreatorData::held).orElse(false)
                || com.noirm.living.origin.Birthplace.onTheWay(player));
    }

    /** The player's height multiplier (1 if they have no look). */
    public static float height(Player player) {
        return data(player).map(CreatorData::height).orElse(1f);
    }

    // ------------------------------------------------------------ the flow

    /**
     * A newcomer arrives: roll their first genetics, apply it, hold them and open the screen.
     * Called instead of the old random clan when the gamerule is on.
     */
    public static void beginFirstJoin(ServerPlayer player, ShinobiData data) {
        CreatorData creator = data.creator();
        creator.clearRolls();
        GeneticRoll first = roll(player);
        creator.addRoll(first);
        creator.setChosen(0);
        apply(player, data, first);
        if (!creator.hasLook()) {
            creator.setLook(PlayerLook.random(player.getRandom()));
        }
        creator.setOrigin(com.noirm.living.origin.Origins.roll(player.getRandom())); // the origin story (docs/WAVE_UNIQUE.md)
        creator.resetOriginRerolls();
        rollBirth(player, creator); // what the body is (docs/WAVE_GENETICS.md G1)
        creator.resetBirthRerolls();
        newLife(player, creator, true);
        creator.setMode(CreatorData.Mode.FIRST_JOIN);
        creator.hold(player.getX(), player.getY(), player.getZ());
        sendState(player, data);
    }

    /** Another life: other moments to grow up through; {@code roots}: a family and a friend too (only somebody new gets those). */
    private static void newLife(ServerPlayer player, CreatorData creator, boolean roots) {
        creator.setMoments(Childhood.roll(player.getRandom(), roots));
        creator.setKin(roots ? Kin.roll(player.server, player.getRandom()) : Kin.NOBODY);
    }

    /** A player logs back in: still creating? Hold them where they are now and reopen. */
    public static void resume(ServerPlayer player, ShinobiData data) {
        CreatorData creator = data.creator();
        creator.fillMissingTalents(r -> talentBias(player.server, r), player.getRandom());
        if (creator.held()) {
            creator.hold(player.getX(), player.getY(), player.getZ());
        }
        if (creator.mode() != CreatorData.Mode.NONE) {
            sendState(player, data);
        }
    }

    /** {@code /noirm creator}: appearance only (or full with fresh rolls, {@code genetics}). Never holds. */
    public static void open(ServerPlayer player, ShinobiData data, boolean genetics) {
        CreatorData creator = data.creator();
        if (creator.mode() == CreatorData.Mode.FIRST_JOIN) {
            sendState(player, data); // already creating: just show it again
            return;
        }
        if (genetics) {
            creator.clearRolls();
            creator.addRoll(roll(player));
            creator.setChosen(0);
            rollBirth(player, creator); // a new body too (docs/WAVE_GENETICS.md G1)
            creator.resetBirthRerolls();
            newLife(player, creator, false);
        }
        creator.setOrigin(""); // origins are rolled only for a new character (docs/WAVE_UNIQUE.md)
        if (!creator.hasLook()) {
            creator.setLook(PlayerLook.random(player.getRandom()));
        }
        creator.setMode(genetics ? CreatorData.Mode.FULL : CreatorData.Mode.APPEARANCE);
        sendState(player, data);
    }

    /** Scissors in hand: only the hair. */
    public static void openHair(ServerPlayer player, ShinobiData data) {
        if (data.creator().mode() != CreatorData.Mode.FIRST_JOIN) {
            data.creator().setMode(CreatorData.Mode.HAIR);
        }
        sendState(player, data);
    }

    /** One more roll, if any are left. Returns whether it happened. */
    public static boolean reroll(ServerPlayer player, ShinobiData data) {
        CreatorData creator = data.creator();
        if (!creator.mode().genetics() || !creator.canReroll(com.noirm.run.RunSettings.Part.CLAN)) {
            return false;
        }
        creator.spend(com.noirm.run.RunSettings.Part.CLAN); // its own pool, then the run's shared pool (docs/WAVE_UNIQUE_RUNS.md)
        GeneticRoll next = com.noirm.run.RunOdds.withPity(com.noirm.run.RunSettings.Category.CLANS,
                creator.misses(com.noirm.run.RunSettings.Part.CLAN), () -> roll(player));
        creator.pityAfter(com.noirm.run.RunSettings.Part.CLAN, com.noirm.run.RunCatalog.tierNow(com.noirm.run.RunSettings.Category.CLANS, next.clanId()).rare());
        creator.addRoll(next);
        creator.setChosen(creator.rolls().size() - 1);
        sendState(player, data);
        return true;
    }

    /**
     * Keeps one of the two clans of the chosen roll and spins the other ({@code keepSecond}: the quieter one stays). The
     * starting numbers, the gifts and the side each clan is on stay; natures, sleeping blood and perks follow the new pair.
     * Costs {@link #LOCKED_SPIN_COST} rolls. Returns whether it happened.
     */
    public static boolean rerollPartner(ServerPlayer player, ShinobiData data, boolean keepSecond) {
        CreatorData creator = data.creator();
        GeneticRoll now = creator.chosenRoll();
        com.noirm.run.RunSettings.Part part = com.noirm.run.RunSettings.Part.CLAN;
        if (!creator.mode().genetics() || now == null || !now.hasBlood() || now.blood().isPure() || !creator.canReroll(part, LOCKED_SPIN_COST)) {
            return false;
        }
        WorldClans clans = WorldClans.get(player.server);
        String keptId = keepSecond ? now.blood().second() : now.blood().dominant();
        String oldId = keepSecond ? now.blood().dominant() : now.blood().second();
        Clan kept = clans.find(keptId).orElse(null);
        if (kept == null) {
            return false;
        }
        RandomSource random = player.getRandom();
        Clan partner = com.noirm.run.RunOdds.withPity(com.noirm.run.RunSettings.Category.CLANS, creator.misses(part),
                () -> com.noirm.clan.Bloodlines.partner(() -> clans.rollForNewcomer(random), kept, oldId, random));
        if (partner == null) {
            return false;
        }
        for (int i = 0; i < LOCKED_SPIN_COST; i++) {
            creator.spend(part);
        }
        creator.pityAfter(part, com.noirm.run.RunCatalog.tierNow(com.noirm.run.RunSettings.Category.CLANS, partner.id()).rare());
        com.noirm.clan.Bloodline blood = com.noirm.clan.Bloodlines.mix(keepSecond ? partner : kept, keepSecond ? kept : partner,
                now.blood().fatherDominant(), random);
        creator.addRoll(new GeneticRoll(blood.dominant(), now.reserves(), now.taijutsu(), now.speed(), now.control(), now.willpower(),
                now.talents(), blood));
        creator.setChosen(creator.rolls().size() - 1);
        sendState(player, data);
        return true;
    }

    /** A new origin story, if any origin rerolls are left (genetics modes only). */
    public static boolean rerollOrigin(ServerPlayer player, ShinobiData data) {
        CreatorData creator = data.creator();
        if (!creator.mode().genetics() || !creator.canReroll(com.noirm.run.RunSettings.Part.ORIGIN)) {
            return false;
        }
        creator.spend(com.noirm.run.RunSettings.Part.ORIGIN);
        String old = creator.origin();
        String next = com.noirm.run.RunOdds.withPity(com.noirm.run.RunSettings.Category.ORIGINS, creator.misses(com.noirm.run.RunSettings.Part.ORIGIN), () -> {
            String n = old;
            for (int i = 0; i < 8 && n.equals(old); i++) {
                n = com.noirm.living.origin.Origins.roll(player.getRandom());
            }
            return n;
        });
        creator.pityAfter(com.noirm.run.RunSettings.Part.ORIGIN, com.noirm.run.RunCatalog.tierNow(com.noirm.run.RunSettings.Category.ORIGINS, next).rare());
        creator.setOrigin(next);
        sendState(player, data);
        return true;
    }

    /**
     * Rolls a birth onto the creator (docs/WAVE_GENETICS.md G1). Always a village birth on the game-test server, so
     * the creator's tests stay steady (BirthGameTests covers births).
     */
    static void rollBirth(ServerPlayer player, CreatorData creator) {
        RandomSource random = player.getRandom();
        String birth = player.server instanceof net.minecraft.gametest.framework.GameTestServer ? com.noirm.dna.Births.VILLAGE
                : com.noirm.dna.Births.roll(random);
        creator.setBirth(birth, com.noirm.dna.Births.rollQuality(random), com.noirm.dna.Births.rollSecret(birth, random));
    }

    /** A new birth, if any birth rerolls are left (genetics modes only). */
    public static boolean rerollBirth(ServerPlayer player, ShinobiData data) {
        CreatorData creator = data.creator();
        if (!creator.mode().genetics() || !creator.canReroll(com.noirm.run.RunSettings.Part.BIRTH)) {
            return false;
        }
        creator.spend(com.noirm.run.RunSettings.Part.BIRTH);
        String old = creator.birth();
        com.noirm.run.RunOdds.withPity(com.noirm.run.RunSettings.Category.BIRTHS, creator.misses(com.noirm.run.RunSettings.Part.BIRTH), () -> {
            for (int i = 0; i < 8 && creator.birth().equals(old); i++) {
                String birth = com.noirm.dna.Births.roll(player.getRandom());
                creator.setBirth(birth, com.noirm.dna.Births.rollQuality(player.getRandom()), com.noirm.dna.Births.rollSecret(birth, player.getRandom()));
            }
            return null;
        });
        creator.pityAfter(com.noirm.run.RunSettings.Part.BIRTH, com.noirm.run.RunCatalog.tierNow(com.noirm.run.RunSettings.Category.BIRTHS, creator.birth()).rare());
        sendState(player, data);
        return true;
    }

    /** Trades one origin reroll for one more birth reroll (genetics modes only). */
    public static boolean tradeOriginForBirth(ServerPlayer player, ShinobiData data) {
        CreatorData creator = data.creator();
        if (!creator.mode().genetics() || !creator.tradeOriginForBirth()) {
            return false;
        }
        sendState(player, data);
        return true;
    }

    /** New talents for the chosen roll (its clan and stats stay), if any talent rerolls are left. */
    public static boolean rerollTalents(ServerPlayer player, ShinobiData data) {
        CreatorData creator = data.creator();
        GeneticRoll roll = creator.chosenRoll();
        if (!creator.mode().genetics() || roll == null || !creator.canReroll(com.noirm.run.RunSettings.Part.GIFTS)) {
            return false;
        }
        java.util.Map<String, Float> bias = talentBias(player.server, roll);
        creator.spend(com.noirm.run.RunSettings.Part.GIFTS);
        java.util.List<String> gifts = com.noirm.run.RunOdds.withPity(com.noirm.run.RunSettings.Category.GIFTS,
                creator.misses(com.noirm.run.RunSettings.Part.GIFTS), () -> com.noirm.traits.Talents.rollBorn(player.getRandom(), bias));
        creator.pityAfter(com.noirm.run.RunSettings.Part.GIFTS, gifts.stream().anyMatch(t -> com.noirm.run.RunCatalog.tierNow(com.noirm.run.RunSettings.Category.GIFTS, com.noirm.traits.Talents.bare(t)).rare()));
        creator.addTalentSet(gifts);
        sendState(player, data);
        return true;
    }

    /** The chosen roll goes back to one of the talent sets it has seen (free). */
    public static boolean chooseTalents(ServerPlayer player, ShinobiData data, int set) {
        CreatorData creator = data.creator();
        if (!creator.mode().genetics() || !creator.selectTalentSet(set)) {
            return false;
        }
        sendState(player, data);
        return true;
    }

    /** Picks one of the rolls already seen. */
    public static boolean choose(ServerPlayer player, ShinobiData data, int index) {
        CreatorData creator = data.creator();
        if (!creator.mode().genetics() || index < 0 || index >= creator.rolls().size()) {
            return false;
        }
        creator.setChosen(index);
        sendState(player, data);
        return true;
    }

    /** Closes the screen without changes (not allowed for a newcomer: they must finish). */
    public static boolean cancel(ServerPlayer player, ShinobiData data) {
        CreatorData creator = data.creator();
        if (creator.mode() == CreatorData.Mode.FIRST_JOIN || creator.mode() == CreatorData.Mode.NONE) {
            return false;
        }
        creator.setMode(CreatorData.Mode.NONE);
        sendState(player, data);
        return true;
    }

    /**
     * Confirms the screen: saves {@code look}, applies the chosen roll (if this mode rolls
     * genetics), releases the hold and tells everyone who can see the player how they look.
     */
    public static boolean finish(ServerPlayer player, ShinobiData data, PlayerLook look) {
        return finish(player, data, new CreatorPackets.Finish(look));
    }

    public static boolean finish(ServerPlayer player, ShinobiData data, CreatorPackets.Finish made) {
        CreatorData creator = data.creator();
        CreatorData.Mode mode = creator.mode();
        if (mode == CreatorData.Mode.NONE) {
            return false;
        }
        PlayerLook look = made.look();
        if (mode == CreatorData.Mode.HAIR && look != null && creator.hasLook()) {
            look = HairGrowth.cut(creator.look(), look);
            if (!look.key().equals(creator.look().key())) {
                HairScissorsItem.used(player);
                player.level().playSound(null, player.blockPosition(), com.noirm.sound.NoirmSounds.CREATOR_SNIP.get(), net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1f);
            }
            creator.setHairDay(player.level().getDayTime() / 24000L);
        }
        if (mode.genetics()) {
            creator.setName(made.name());
            creator.setDream(made.dream());
            creator.setChildhood(made.childhood());
            creator.setPicture(made.pose(), made.light());
            creator.setChakra(com.noirm.chakra.ChakraLooks.isCommon(made.chakra()) ? made.chakra() : "");
        }
        setLook(player, data, look == null ? creator.look() : look);
        if (mode.genetics()) {
            GeneticRoll roll = creator.chosenRoll();
            if (roll != null) {
                apply(player, data, roll);
            }
            grewUp(player, data);
            com.noirm.dna.Births.apply(player, data, creator.birth(), creator.birthQuality(), creator.birthSecret(),
                    player.getRandom()); // the body (docs/WAVE_GENETICS.md G1)
            player.sendSystemMessage(ClanSystem.describe(data.identity()));
            player.sendSystemMessage(com.noirm.dna.Births.describe(data)); // the birth (WAVE_GENETICS G1)
        }
        if (mode == CreatorData.Mode.FIRST_JOIN) {
            // the origin story: where you start, your gear, parents and first quest (docs/WAVE_UNIQUE.md)
            String origin = creator.origin().isEmpty() ? com.noirm.living.origin.Origins.roll(player.getRandom()) : creator.origin();
            creator.release(); // (so the move isn't undone by the hold)
            com.noirm.living.origin.Origins.apply(player, origin, true);
            com.noirm.living.rival.OldFriend.begin(player, creator.kin(), Childhood.answer(creator.childhood(), Childhood.FRIEND));
            com.noirm.living.history.LastOfClan.tellStory(player);
            int tails = BijuSystem.maybeBornJinchuriki(player, data, player.getRandom().nextFloat(), player.getRandom());
            com.noirm.run.RunCards.record(player, data, creator, tails); // the run card (docs/WAVE_UNIQUE_RUNS.md)
            com.noirm.combat.FlowSystem.startUntrained(data); // a new character fights like anyone untaught (the redesign, W1)
            player.sendSystemMessage(Component.translatable("message.noirm.clan.hint"));
            player.sendSystemMessage(Component.translatable("message.noirm.creator.done").withStyle(ChatFormatting.GRAY));
        }
        if (mode == CreatorData.Mode.FULL) {
            com.noirm.run.RunCards.record(player, data, creator, 0); // another life, another card
        }
        creator.release();
        creator.setMode(CreatorData.Mode.NONE);
        creator.clearRolls();
        com.noirm.progress.BeginningsTrigger.created(player); // "Path of the Shinobi"
        data.markDirty();
        data.markPowersDirty();
        broadcastLook(player); // the name too: the clan is only yours now
        player.refreshDisplayName();
        player.refreshTabListName();
        sendState(player, data);
        if (mode.genetics()) { // your ninja card: in your bag, and on the screen
            NoirmNetwork.sendToPlayer(player, new CreatorPackets.OpenCard(NinjaCardItem.issue(player).save(), true));
        }
        return true;
    }

    /** What childhood adds once: starting stats and a little money. The rest of it counts for life ({@code Perks.totals}). */
    private static void grewUp(ServerPlayer player, ShinobiData data) {
        java.util.List<String> answers = data.creator().childhood();
        java.util.Map<com.noirm.traits.Perk, Float> got = com.noirm.traits.ProfileSync.perks(Childhood.perks(answers));
        data.setReserves(data.getReserves() + got.getOrDefault(com.noirm.traits.Perk.START_RESERVES, 0f));
        data.setTaijutsu(data.getTaijutsu() + got.getOrDefault(com.noirm.traits.Perk.START_TAIJUTSU, 0f));
        data.setSpeed(data.getSpeed() + got.getOrDefault(com.noirm.traits.Perk.START_SPEED, 0f));
        data.setControl(data.getControl() + got.getOrDefault(com.noirm.traits.Perk.START_CONTROL, 0f));
        data.setWillpower(data.getWillpower() + got.getOrDefault(com.noirm.traits.Perk.START_WILLPOWER, 0f));
        data.setVitality(data.getVitality() + got.getOrDefault(com.noirm.traits.Perk.START_VITALITY, 0f));
        data.setDurability(data.getDurability() + got.getOrDefault(com.noirm.traits.Perk.START_DURABILITY, 0f));
        int ryo = answers.stream().map(Childhood::choice).filter(java.util.Objects::nonNull).mapToInt(Childhood.Choice::ryo).sum();
        if (ryo > 0 && data.creator().mode() == CreatorData.Mode.FIRST_JOIN) {
            com.noirm.economy.Ryo.give(player, ryo);
        }
    }

    /** {@code /noirm creator skip}: finish now with the look so far (random if none) and the chosen roll. */
    public static boolean skip(ServerPlayer player, ShinobiData data) {
        CreatorData creator = data.creator();
        if (creator.mode() == CreatorData.Mode.NONE) {
            return false;
        }
        return finish(player, data, anyLife(creator, creator.hasLook() ? creator.look() : PlayerLook.random(player.getRandom()), player.getRandom()));
    }

    /** A name, a childhood and a dream picked for you. */
    static CreatorPackets.Finish anyLife(CreatorData creator, PlayerLook look, RandomSource random) {
        java.util.List<String> answers = creator.moments().stream().filter(m -> Childhood.get(m) != null).map(m -> {
            java.util.List<Childhood.Choice> choices = Childhood.get(m).choices();
            return m + "/" + choices.get(random.nextInt(choices.size())).id();
        }).toList();
        boolean woman = look.id(PlayerLook.Slot.FRAME).equals("feminine");
        String name = creator.name().isEmpty() ? NinjaNames.random(random, woman) : creator.name();
        return new CreatorPackets.Finish(look, name, answers, Dreams.ALL.get(random.nextInt(Dreams.ALL.size())), "", "", "");
    }

    /** Saves a look, resizes the player to its height and shows it to everyone near. */
    public static void setLook(Player player, ShinobiData data, PlayerLook look) {
        data.creator().setLook(look);
        player.refreshDimensions();
        if (player instanceof ServerPlayer server) {
            Stature.apply(server);
            broadcastLook(server);
            server.refreshDisplayName();
            server.refreshTabListName();
        }
    }

    // ------------------------------------------------------------ genetics

    /** A fresh roll: a clan from the world's list and a blank stat spread. */
    public static GeneticRoll roll(ServerPlayer player) {
        RandomSource random = player.getRandom();
        // one or two clans, each perk from one parent (docs/WAVE_UNIQUE.md Part A)
        com.noirm.clan.Bloodline blood = com.noirm.clan.Bloodlines.roll(player.server, random);
        WorldClans clans = WorldClans.get(player.server);
        Clan clan = clans.find(blood.dominant()).orElseThrow();
        Clan second = blood.isPure() ? null : clans.find(blood.second()).orElse(null);
        return new GeneticRoll(clan.id(), stat(random), stat(random), stat(random), stat(random), stat(random),
                com.noirm.traits.Talents.rollBorn(random, talentBias(clan, second)), blood); // personal talents, biased by the clans
    }

    /** Both parents' talent leanings (the stronger one where they share a talent). */
    public static java.util.Map<String, Float> talentBias(Clan clan, Clan second) {
        if (second == null) {
            return clan.talentBias();
        }
        java.util.Map<String, Float> out = new java.util.HashMap<>(clan.talentBias());
        second.talentBias().forEach((k, v) -> out.merge(k, v, Math::max));
        return out;
    }

    /** A roll's talent leanings (its clan's, or both parents'). */
    public static java.util.Map<String, Float> talentBias(MinecraftServer server, GeneticRoll roll) {
        Clan clan = clanOf(server, roll).orElse(null);
        return clan == null ? java.util.Map.of() : talentBias(clan, secondOf(server, roll).orElse(null));
    }

    /** The second clan of a mixed roll, if any. */
    public static Optional<Clan> secondOf(MinecraftServer server, GeneticRoll roll) {
        return roll.hasBlood() && !roll.blood().isPure() ? WorldClans.get(server).find(roll.blood().second()) : Optional.empty();
    }

    /** The perks a roll's blood gives (the bloodline's, or the clan's in full). */
    public static java.util.Map<String, Float> bloodPerks(GeneticRoll roll, Clan clan) {
        return roll.hasBlood() ? roll.blood().perks() : clan == null ? java.util.Map.of() : clan.perks();
    }

    private static int stat(RandomSource random) {
        return STAT_MIN + random.nextInt(STAT_MAX - STAT_MIN + 1);
    }

    /** The clan of a roll, if this world still knows it. */
    public static Optional<Clan> clanOf(MinecraftServer server, GeneticRoll roll) {
        return WorldClans.get(server).find(roll.clanId());
    }

    /**
     * The stats a roll gives with its clan: RES, TAI, SPD, CTL, WIL. The rolled base plus the
     * clan's speed/taijutsu bonus and its traits (Deep Reserves → RES, Fierce → TAI, Swift → SPD,
     * Chakra Flow → CTL, Iron Will → WIL).
     */
    public static float[] finalStats(GeneticRoll roll, Clan clan) {
        java.util.List<ClanTrait> traits = roll.hasBlood() ? roll.blood().traits() : clan == null ? java.util.List.of() : clan.traits();
        java.util.Map<com.noirm.traits.Perk, Float> perks = com.noirm.traits.Perks.resolve(
                bloodPerks(roll, clan), roll.talents()); // the blood's and the talents' starting stats
        float[] out = new float[]{
                Math.max(1f, roll.reserves() + (traits.contains(ClanTrait.DEEP_RESERVES) ? TRAIT_STAT_BONUS : 0)
                        + perks.getOrDefault(com.noirm.traits.Perk.START_RESERVES, 0f)),
                Math.max(1f, roll.taijutsu() + (clan == null ? 0 : clan.taijutsuBonus()) + (traits.contains(ClanTrait.FIERCE) ? FIERCE_BONUS : 0)
                        + perks.getOrDefault(com.noirm.traits.Perk.START_TAIJUTSU, 0f)),
                Math.max(1f, roll.speed() + (clan == null ? 0 : clan.speedBonus()) + (traits.contains(ClanTrait.SWIFT) ? SWIFT_BONUS : 0)
                        + perks.getOrDefault(com.noirm.traits.Perk.START_SPEED, 0f)),
                Math.max(1f, roll.control() + (traits.contains(ClanTrait.CHAKRA_FLOW) ? TRAIT_STAT_BONUS : 0)
                        + perks.getOrDefault(com.noirm.traits.Perk.START_CONTROL, 0f)),
                Math.max(1f, roll.willpower() + (traits.contains(ClanTrait.IRON_WILL) ? TRAIT_STAT_BONUS : 0)
                        + perks.getOrDefault(com.noirm.traits.Perk.START_WILLPOWER, 0f))};
        return out;
    }

    /** Joins the roll's clan (natures, starter jutsu, kekkei genkai) and sets the rolled stats. */
    public static void apply(Player player, ShinobiData data, GeneticRoll roll) {
        MinecraftServer server = player.getServer();
        Clan clan = server == null ? null : clanOf(server, roll).orElse(null);
        if (clan == null) {
            Noirm.LOGGER.warn("Character creation: unknown clan {} for {}", roll.clanId(), player.getName().getString());
            return;
        }
        Clan second = secondOf(server, roll).orElse(null);
        ClanSystem.assign(player, data, clan, roll.hasBlood() ? roll.blood() : null, second);
        float[] stats = finalStats(roll, clan);
        data.setReserves(stats[0]);
        data.setTaijutsu(stats[1]);
        data.setSpeed(stats[2]);
        data.setControl(stats[3]);
        data.setWillpower(stats[4]);
        java.util.Map<com.noirm.traits.Perk, Float> perks = com.noirm.traits.Perks.resolve(bloodPerks(roll, clan), roll.talents());
        data.setVitality(ShinobiData.DEFAULT_STAT + perks.getOrDefault(com.noirm.traits.Perk.START_VITALITY, 0f));
        data.setDurability(ShinobiData.DEFAULT_STAT + perks.getOrDefault(com.noirm.traits.Perk.START_DURABILITY, 0f));
        data.talents().set(roll.talents());
        data.talents().setVersion(com.noirm.traits.TalentData.CURRENT);
        com.noirm.chakra.ChakraIdentity.roll(player, data); // texture, quality, nature strengths (wave 5)
        if (!data.creator().chakra().isEmpty() && com.noirm.chakra.ChakraLooks.isCommon(data.chakraIdentity().texture())) {
            data.chakraIdentity().setTexture(data.creator().chakra()); // picked on the screen; a rare one is only ever born, and it stays
        }
        com.noirm.chakra.ChakraEvents.tellIdentity(player, data);
        data.refill();
        data.markDirty();
        data.markPowersDirty();
    }

    // ------------------------------------------------------------ holding

    /** Every server tick for a held player: back to their spot, no falling, no momentum. */
    public static void enforceHold(Player player, CreatorData creator) {
        if (!creator.held()) {
            return;
        }
        player.fallDistance = 0f;
        player.setDeltaMovement(Vec3.ZERO);
        player.clearFire();
        if (player.distanceToSqr(creator.holdX(), creator.holdY(), creator.holdZ()) > HOLD_SLACK * HOLD_SLACK) {
            player.teleportTo(creator.holdX(), creator.holdY(), creator.holdZ());
            if (player.distanceToSqr(creator.holdX(), creator.holdY(), creator.holdZ()) > HOLD_SLACK * HOLD_SLACK) {
                player.setPos(creator.holdX(), creator.holdY(), creator.holdZ()); // fake players ignore teleports
            }
        }
    }

    // ------------------------------------------------------------ network

    public static void sendState(ServerPlayer player, ShinobiData data) {
        NoirmNetwork.sendToPlayer(player, CreatorPackets.State.of(player, data));
    }

    public static void broadcastLook(ServerPlayer player) {
        NoirmNetwork.sendToTrackingAndSelf(player, CreatorPackets.LookSync.of(player));
    }
}
