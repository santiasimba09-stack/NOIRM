package com.noirm.living.rival;

import com.noirm.Noirm;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.combat.Perception;
import com.noirm.economy.Ryo;
import com.noirm.entity.SparringNinja;
import com.noirm.gametest.TestWorld;
import com.noirm.living.ClanRelicItem;
import com.noirm.living.LivingData;
import com.noirm.living.Lineage;
import com.noirm.living.history.HistoryRoll;
import com.noirm.living.history.WorldHistory;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.living.origin.LifeStory;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterData;
import com.noirm.master.MasterWorld;
import com.noirm.registry.NoirmEntities;
import com.noirm.weapon.MistBladeItem;
import com.noirm.weapon.MistBlades;
import com.noirm.world.Land;
import com.noirm.world.wild.WildSpawner;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The rival (docs/WAVE_UNIQUE.md): your age, their own clan mix, the opposite path. They start at your level and grow
 * every day (faster when far behind), so you stay ahead only by training. Each day they may show up to fight, send a
 * challenge, take a master's attention, beat you to a relic or a blade, or claim a bounty before you.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Rivals {
    public static final String TAG = "NoirmRival";
    public enum Action { SHOW_UP, CHALLENGE, MASTER, ITEM, BOUNTY }

    private static final Map<UUID, SparringNinja> BODIES = new HashMap<>();

    private Rivals() {}

    public static boolean enabled() {
        return LivingData.flag("rival.enabled", true);
    }

    /** The player's power (the scale rivals are measured on). */
    public static float powerOf(ServerPlayer player) {
        return Perception.basePower(player);
    }

    /** {@code player}'s rival, made now if they have none. */
    public static Rival of(ServerPlayer player) {
        RivalBook book = RivalBook.get(player.server);
        Rival r = book.of(player.getUUID());
        if (r == null) {
            r = create(player, player.getRandom());
            book.put(player.getUUID(), r);
        }
        return r;
    }

    static Rival create(ServerPlayer player, RandomSource random) {
        Rival r = new Rival();
        r.name = BingoBook.name(random);
        r.clans.addAll(Lineage.rollMix(player.server, random));
        LifeStory story = LifeStory.of(player);
        boolean rogue = "missing_nin_child".equals(story.origin) || com.noirm.world.hunt.Heat.bounty(player) > 0;
        r.path = rogue ? "loyal" : "rogue";
        r.level = powerOf(player) * LivingData.num("rival.start_factor", 1f);
        r.lastDay = Apprentices.day(player.level());
        return r;
    }

    /** A new day: each rival grows and may act. */
    public static void newDay(ServerLevel level, long day) {
        if (!enabled()) {
            return;
        }
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            Rival r = of(player);
            if (r.lastDay >= day) {
                continue;
            }
            r.lastDay = day;
            grow(player, r, 1);
            if (OldFriend.peaceful(r)) {
                RivalBook.get(level.getServer()).setDirty();
                continue;
            }
            if (r.challenge != null && day > r.challengeUntil) {
                r.challenge = null;
                r.level = Math.min(LivingData.num("rival.max_level", 200f), r.level + 3f);
                player.sendSystemMessage(Component.translatable("living.rival.no_show", r.name).withStyle(ChatFormatting.GRAY));
            }
            if (level.getRandom().nextFloat() < LivingData.num("rival.action_chance", 0.7f)) {
                act(level, player, r, pick(level.getRandom()), level.getRandom());
            }
            RivalBook.get(level.getServer()).setDirty();
        }
    }

    /** Grows {@code r} by {@code days} days. */
    public static void grow(ServerPlayer player, Rival r, int days) {
        float you = powerOf(player);
        for (int i = 0; i < days; i++) {
            float g = LivingData.num("rival.growth_per_day", 1.5f);
            if (r.level < you * (1f - LivingData.num("rival.catch_up_gap", 0.3f))) {
                g *= LivingData.num("rival.catch_up_factor", 2f); // far behind: they push hard
            }
            r.level = Math.min(LivingData.num("rival.max_level", 200f), r.level + g);
        }
        RivalBook.get(player.server).setDirty();
    }

    static Action pick(RandomSource random) {
        int x = random.nextInt(7);
        return x < 3 ? Action.SHOW_UP : Action.values()[x - 2];
    }

    /** Makes the rival do {@code action} now. Returns whether they could. */
    public static boolean act(ServerLevel level, ServerPlayer player, Rival r, Action action, RandomSource random) {
        RivalBook book = RivalBook.get(level.getServer());
        book.setDirty();
        Component name = Component.literal(r.name);
        switch (action) {
            case SHOW_UP -> {
                r.showUp = true;
                return true;
            }
            case CHALLENGE -> {
                double a = random.nextDouble() * Math.PI * 2;
                int d = 80 + random.nextInt(80);
                r.challenge = new BlockPos(player.getBlockX() + (int) (Math.cos(a) * d), player.getBlockY(), player.getBlockZ() + (int) (Math.sin(a) * d));
                r.challengeUntil = Apprentices.day(level) + 2;
                WorldNews.tell(player, NewsTier.LOCAL, "living.news.rival_challenge", name, r.challenge.getX(), r.challenge.getZ());
                return true;
            }
            case MASTER -> {
                MasterWorld masters = MasterWorld.of(level.getServer());
                List<ResourceLocation> free = new ArrayList<>();
                for (ResourceLocation id : MasterData.all().keySet()) {
                    if (com.noirm.master.Apprentices.isCanon(MasterData.get(id)) && !masters.isAway(id)) {
                        free.add(id);
                    }
                }
                if (free.isEmpty()) {
                    return false;
                }
                free.sort(java.util.Comparator.comparing(ResourceLocation::toString));
                ResourceLocation id = free.get(random.nextInt(free.size()));
                masters.setAway(id, HistoryRoll.AWAY_PREFIX + "rival");
                WorldHistory h = WorldHistory.get(level.getServer());
                h.masters.put(id.toString(), "away");
                h.masterReturn.put(id.toString(), Apprentices.day(level) + LivingData.integer("rival.master_away_days", 2));
                h.setDirty();
                r.level = Math.min(LivingData.num("rival.max_level", 200f), r.level + 2f);
                Component master = Component.translatable("master.noirm." + id.getPath());
                r.deed("living.rival.deed.master", master.getString());
                WorldNews.tell(player, NewsTier.LOCAL, "living.news.rival_master", name, master);
                return true;
            }
            case ITEM -> {
                WorldHistory h = WorldHistory.get(level.getServer());
                for (WorldHistory.Cache c : h.caches) {
                    if ("relic".equals(c.kind) && !c.built && !c.taken && Lineage.clans(player).contains(c.what)) {
                        c.taken = true;
                        c.takenBy = "rival:" + player.getUUID();
                        h.setDirty();
                        r.stash.add(ClanRelicItem.of(c.what, null));
                        r.deed("living.rival.deed.relic", Lineage.clanName(level.getServer(), c.what));
                        WorldNews.tell(player, NewsTier.REGIONAL, "living.news.rival_relic", name, Lineage.clanName(level.getServer(), c.what));
                        return true;
                    }
                }
                BingoBook bingo = BingoBook.get(level.getServer());
                for (WorldHistory.Swordsman s : com.noirm.living.history.FamousBlades.all(h)) {
                    BingoEntry e = bingo.find(s.entry);
                    MistBladeItem blade = MistBlades.byId(s.blade);
                    if (!s.fallen && s.holder.isEmpty() && e != null && e.active() && blade != null
                            && com.noirm.bounty.BingoEvents.body(e) == null && r.level >= e.strength * 0.8f) {
                        e.status = BingoEntry.Status.CLAIMED;
                        e.claimedBy = r.name;
                        e.claimedAt = level.getGameTime();
                        s.fallen = true;
                        s.holder = "rival:" + player.getUUID();
                        bingo.setDirty();
                        h.setDirty();
                        r.stash.addAll(MistBlades.whole(blade));
                        r.deed("living.rival.deed.blade", e.given);
                        WorldNews.post(level.getServer(), NewsTier.REGIONAL, "living.news.rival_blade", name, Component.literal(e.given),
                                Component.translatable(blade.getDescriptionId()));
                        return true;
                    }
                }
                return false;
            }
            case BOUNTY -> {
                BingoBook bingo = BingoBook.get(level.getServer());
                for (BingoEntry e : bingo.entries()) {
                    if (e.active() && !e.legendary && e.role.isEmpty() && com.noirm.bounty.BingoEvents.body(e) == null && r.level >= e.strength * 0.8f) {
                        e.status = BingoEntry.Status.CLAIMED;
                        e.claimedBy = r.name;
                        e.claimedAt = level.getGameTime();
                        bingo.setDirty();
                        r.deed("living.rival.deed.bounty", e.given);
                        WorldNews.tell(player, NewsTier.LOCAL, "living.news.rival_bounty", name, e.name());
                        return true;
                    }
                }
                return false;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- the rival in person

    public static SparringNinja body(ServerPlayer player) {
        SparringNinja n = BODIES.get(player.getUUID());
        return n != null && n.isAlive() && !n.isRemoved() ? n : null;
    }

    static void keep(ServerPlayer player, SparringNinja n) {
        BODIES.put(player.getUUID(), n);
    }

    static void forget(ServerPlayer player) {
        RivalTrains.forget(player);
        BODIES.remove(player.getUUID());
    }

    static void drop(ServerPlayer player, SparringNinja n) {
        forget(player);
        n.discard();
    }

    /** The rival appears {@code near} (on the ground) and comes for {@code player}. */
    public static SparringNinja spawn(ServerLevel level, ServerPlayer player, BlockPos near) {
        Rival r = of(player);
        SparringNinja old = body(player);
        if (old != null) {
            return old;
        }
        SparringNinja n = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (n == null) {
            return null;
        }
        BlockPos spot = WildSpawner.standable(level, near) ? near : WildSpawner.findSpot(level, near, level.getRandom(), 0, 6);
        if (spot == null) {
            spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, near);
        }
        float stat = Mth.clamp(r.level, 5f, com.noirm.player.ShinobiData.MAX_STAT);
        n.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, level.getRandom().nextFloat() * 360f, 0f);
        n.setCombatStats(stat, stat);
        n.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null, null);
        OldFriend.dress(n, r); // their own clan mix
        n.setCustomName(Component.translatable(OldFriend.known(r) ? "living.friend.name" : "living.rival.name", r.name));
        n.setCustomNameVisible(true);
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Owner", player.getUUID());
        n.getPersistentData().put(TAG, tag);
        if (!level.addFreshEntity(n)) {
            return null;
        }
        BODIES.put(player.getUUID(), n);
        n.setTarget(player);
        player.sendSystemMessage(OldFriend.known(r) ? OldFriend.arrives(player, r)
                : Component.translatable("living.rival.arrives." + level.getRandom().nextInt(3), r.name).withStyle(ChatFormatting.RED));
        return n;
    }

    /** Once a second per player: the rival shows up, chases, flees when beaten or leaves when you're gone. */
    public static void tick(ServerPlayer player) {
        if (!enabled() || player.isSpectator()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        RivalBook book = RivalBook.get(player.server);
        Rival r = book.of(player.getUUID());
        if (r == null) {
            return;
        }
        if (OldFriend.peaceful(r)) {
            OldFriend.tick(player, r);
            return;
        }
        SparringNinja n = body(player);
        if (n != null) {
            if (n.level() != level || n.distanceTo(player) > 96) {
                BODIES.remove(player.getUUID());
                n.discard();
                return;
            }
            if (n.getHealth() < n.getMaxHealth() * LivingData.num("rival.flee_health", 0.3f) || n.isYielded()) {
                beaten(player, r, n);
                return;
            }
            if (n.getTarget() != player && n.distanceTo(player) < 32 && !player.isCreative()) {
                n.setTarget(player);
            }
            return;
        }
        if (RivalTrains.tick(player, r)) {
            return;
        }
        boolean outside = com.noirm.world.village.VillageAtmosphere.paletteAt(level, player) < 0;
        if (r.showUp && outside && level == player.server.overworld()) {
            double a = player.getRandom().nextDouble() * Math.PI * 2;
            int d = LivingData.integer("rival.show_up_min_distance", 18)
                    + player.getRandom().nextInt(Math.max(1, LivingData.integer("rival.show_up_max_distance", 28) - LivingData.integer("rival.show_up_min_distance", 18)));
            BlockPos at = player.blockPosition().offset((int) (Math.cos(a) * d), 0, (int) (Math.sin(a) * d));
            if (Land.ready(level, at) && spawn(level, player, at) != null) {
                r.showUp = false;
                book.setDirty();
            }
        } else if (r.challenge != null && player.blockPosition().distSqr(new BlockPos(r.challenge.getX(), player.getBlockY(), r.challenge.getZ())) < 24 * 24
                && spawn(level, player, r.challenge) != null) {
            r.challenge = null;
            book.setDirty();
        }
    }

    /** The rival is beaten: they flee, hand back what they took, and you learn from the fight. */
    public static void beaten(ServerPlayer player, Rival r, SparringNinja n) {
        r.losses++;
        for (ItemStack stack : r.stash) {
            if (!player.addItem(stack.copy())) {
                player.drop(stack.copy(), false);
            }
        }
        boolean gave = !r.stash.isEmpty();
        r.stash.clear();
        RivalBook.get(player.server).setDirty();
        ServerLevel level = (ServerLevel) n.level();
        level.sendParticles(ParticleTypes.POOF, n.getX(), n.getY() + 1, n.getZ(), 20, 0.4, 0.7, 0.4, 0.03);
        BODIES.remove(player.getUUID());
        n.discard();
        com.noirm.training.TrainingSystem.grant(player, com.noirm.training.TrainingSystem.Stat.TAIJUTSU, LivingData.num("rival.beaten_xp", 80f));
        if (OldFriend.known(r)) {
            OldFriend.maybeHome(player, r);
        }
        WorldNews.tell(player, NewsTier.LOCAL, gave ? "living.news.rival_beaten_returns" : "living.news.rival_beaten", Component.literal(r.name));
    }

    /** The rival beat you: they take a share of your ryo and grow. */
    @SubscribeEvent
    public static void rivalWins(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getSource().getEntity() instanceof SparringNinja n)
                || !n.getPersistentData().contains(TAG)) {
            return;
        }
        Rival r = RivalBook.get(player.server).of(player.getUUID());
        if (r == null) {
            return;
        }
        r.wins++;
        int take = Math.round(Ryo.balance(player) * LivingData.num("rival.win_ryo_share", 0.1f));
        if (take > 0) {
            Ryo.take(player, take);
        }
        r.level = Math.min(LivingData.num("rival.max_level", 200f), r.level + 2f);
        RivalBook.get(player.server).setDirty();
        BODIES.remove(player.getUUID());
        n.discard();
        player.sendSystemMessage(Component.translatable("living.rival.won", r.name, Ryo.format(take)).withStyle(ChatFormatting.RED));
    }

    @SubscribeEvent
    public static void rivalTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && player.tickCount % 20 == 9
                && !TestWorld.isTestServer(player.server)) {
            tick(player);
        }
    }

    /** A rival left from an earlier session is dropped (they come back on their own). */
    @SubscribeEvent
    public static void rivalJoins(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk() && event.getEntity() instanceof SparringNinja n
                && (n.getPersistentData().contains(TAG) && !BODIES.containsValue(n) || n.getPersistentData().getBoolean(RivalTrains.TAG)
                || n.getPersistentData().getBoolean("NoirmFamous"))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void rivalsStopped(ServerStoppedEvent event) {
        BODIES.clear();
        RivalTrains.clear();
    }
}
