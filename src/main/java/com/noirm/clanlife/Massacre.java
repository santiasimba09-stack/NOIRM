package com.noirm.clanlife;

import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.bounty.BingoEvents;
import com.noirm.bounty.NinjaClass;
import com.noirm.config.NoirmConfig;
import com.noirm.dojutsu.EyeArtPackets;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.kamui.KamuiVortex;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.heart.Standing;
import com.noirm.living.Lineage;
import com.noirm.living.history.ClanPower;
import com.noirm.living.history.NamedUchiha;
import com.noirm.living.history.WorldHistory;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.world.Land;
import com.noirm.world.village.BuiltVillages;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The night the Uchiha end. From day 60 on it may be decided any day; five days of signs follow (talk that stops when you
 * come in, crows on the roofs, lamps nobody lights again). Then two come: the clan's best, and a man in a mask. Or the
 * village asks an Uchiha it thinks strong enough to do it. It's never shown: a rush of crows, a lamp goes out, someone
 * isn't there any more. Whoever is there may try to stop them. If nobody does, the houses stay empty for good, with
 * everything still lying where it was put down, and one child is left at the shrine.
 */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class Massacre {
    /** Not before this day; the chance each day after it; days of signs before the night. */
    public static final int FIRST_DAY = 60, SIGNS = 5;
    public static final float CHANCE = 0.03f;
    /** What it takes for the village to ask. */
    public static final float STRONG_ENOUGH = 90f;
    /** Ticks between two lamps going out on the night itself. */
    public static final int BETWEEN = 70;
    static final int WIDE = 34;
    private static final long DUSK = 14000, LATE = 22000;
    private static final String TAG = "NoirmNight", CLAN_CHILD = "NoirmSurvivor";

    private static final class Night {
        SparringNinja kin, mask;
        long next;
        int taken;
        boolean over;
    }

    private static final Map<Long, Night> NIGHTS = new HashMap<>();
    private static long lastDay = Long.MIN_VALUE;

    private Massacre() {}

    // ================================================================ the days before

    @SubscribeEvent
    public static void massacreTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.getGameTime() % 20 != 11 || level != level.getServer().overworld()) {
            return;
        }
        long day = level.getDayTime() / 24000L;
        if (day != lastDay) {
            boolean first = lastDay == Long.MIN_VALUE;
            lastDay = day;
            if (!first && !com.noirm.gametest.TestWorld.isTestServer(level.getServer())) {
                newDay(level, day, level.random);
            }
        }
        for (ClanGrounds.Grounds g : List.copyOf(ClanGrounds.of(level).all())) {
            if (g.clan.equals(ClanGrounds.UCHIHA)) {
                if (g.gone()) {
                    empty(level, g);
                } else if (g.has("signs")) {
                    night(level, g, day);
                }
            }
        }
    }

    /** The day of {@code g}'s night, or -1. */
    public static long nightOf(ClanGrounds.Grounds g) {
        BlockPos at = g.spot("night");
        return at == null || !g.has("signs") ? -1 : at.getX();
    }

    public static void newDay(ServerLevel level, long day, RandomSource random) {
        ClanGrounds all = ClanGrounds.of(level);
        for (ClanGrounds.Grounds g : List.copyOf(all.all())) {
            if (!g.clan.equals(ClanGrounds.UCHIHA) || g.gone() || g.has("saved")) {
                continue;
            }
            if (!g.has("signs")) {
                if (NoirmConfig.MASSACRE.get() && day >= FIRST_DAY && random.nextFloat() < CHANCE) {
                    decide(level, g, day);
                }
                continue;
            }
            long left = nightOf(g) - day;
            if (left >= 0 && left <= SIGNS) {
                sign(level, g, (int) left);
            }
        }
    }

    /** It's decided: {@link #SIGNS} days from {@code day}. */
    public static void decide(ServerLevel level, ClanGrounds.Grounds g, long day) {
        ClanGrounds all = ClanGrounds.of(level);
        all.put(g.clan, g.centre, "night", new BlockPos((int) (day + SIGNS), 0, 0));
        all.mark(g, "signs");
        sign(level, g, SIGNS);
    }

    /** For the command: "signs" (it's decided), "tonight" (this evening it comes), "over" (it has happened) or "undo". */
    public static void force(ServerLevel level, ClanGrounds.Grounds g, String what) {
        ClanGrounds all = ClanGrounds.of(level);
        long day = level.getDayTime() / 24000L;
        for (String mark : new String[] {"signs", "gone", "saved", "emptied", "masked", "asked", "warned"}) {
            if (!what.equals("tonight") || !mark.equals("warned")) {
                all.unmark(g, mark);
            }
        }
        NIGHTS.remove(g.centre.asLong());
        switch (what) {
            case "signs" -> decide(level, g, day);
            case "tonight" -> {
                all.put(g.clan, g.centre, "night", new BlockPos((int) day, 0, 0));
                all.mark(g, "signs");
            }
            case "over" -> end(level, g, null);
            default -> {}
        }
    }

    private static void sign(ServerLevel level, ClanGrounds.Grounds g, int left) {
        for (ServerPlayer p : level.players()) {
            if (!g.near(p.blockPosition(), 160)) {
                continue;
            }
            p.sendSystemMessage(Component.translatable("clan.noirm.signs." + left).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            if (left == 2 && !g.has("asked") && strong(p, g)) {
                ask(p, g);
            }
        }
        if (left < SIGNS && g.spot("centre") != null && Land.ready(level, g.centre)) {
            snuff(level, g, 0.16f, null);
        }
    }

    private static boolean strong(ServerPlayer p, ClanGrounds.Grounds g) {
        ShinobiData data = ShinobiCapability.get(p).orElse(null);
        BuiltVillages.Entry village = BuiltVillages.of(p.serverLevel()).at(g.centre);
        return data != null && Lineage.clans(p).contains(ClanGrounds.UCHIHA) && data.eyes().sharinganStage() >= 3 && NinjaClass.power(p) >= STRONG_ENOUGH
                && Standing.of(p.serverLevel()).get(p.getUUID(), village) >= 0;
    }

    /** The village asks one of the clan's own. */
    public static void ask(ServerPlayer player, ClanGrounds.Grounds g) {
        ClanGrounds all = ClanGrounds.of(player.serverLevel());
        all.mark(g, "asked");
        Asks.ask(player, Asks.Mood.DARK, Component.translatable("clan.noirm.order.title"),
                List.of(Component.translatable("clan.noirm.order.1"), Component.translatable("clan.noirm.order.2"), Component.translatable("clan.noirm.order.3")),
                List.of(Component.translatable("clan.noirm.order.do"), Component.translatable("clan.noirm.order.warn"), Component.translatable("clan.noirm.order.refuse")), answer -> {
                    if (answer == 0) {
                        all.mark(g, "hand:" + player.getUUID());
                        player.sendSystemMessage(Component.translatable("clan.noirm.order.done").withStyle(ChatFormatting.RED));
                    } else if (answer == 1) {
                        all.mark(g, "warned");
                        Heart.love(player, 8f, "warned_clan");
                        player.sendSystemMessage(Component.translatable("clan.noirm.order.warned").withStyle(ChatFormatting.GOLD));
                    } else {
                        player.sendSystemMessage(Component.translatable("clan.noirm.order.refused").withStyle(ChatFormatting.GRAY));
                    }
                });
    }

    // ================================================================ the night

    private static void night(ServerLevel level, ClanGrounds.Grounds g, long day) {
        long on = nightOf(g), time = level.getDayTime() % 24000L;
        if (on < 0 || day < on || day == on && time < DUSK) {
            return;
        }
        List<ServerPlayer> near = level.players().stream().filter(p -> g.near(p.blockPosition(), 90) && !p.isSpectator()).toList();
        Night n = NIGHTS.get(g.centre.asLong());
        if (day > on || time > LATE) {
            if (n == null) {
                end(level, g, null); // nobody was there to see it
            }
            return;
        }
        ServerPlayer hand = near.stream().filter(p -> g.has("hand:" + p.getUUID())).findFirst().orElse(null);
        if (hand != null && n == null) {
            if (g.near(hand.blockPosition(), WIDE)) {
                byYourHand(hand, g);
            }
            return;
        }
        if (near.isEmpty() || !level.isPositionEntityTicking(g.centre)) {
            return;
        }
        if (n == null) {
            NIGHTS.put(g.centre.asLong(), begin(level, g, near));
            return;
        }
        run(level, g, n, near);
    }

    private static Night begin(ServerLevel level, ClanGrounds.Grounds g, List<ServerPlayer> near) {
        Night n = new Night();
        BlockPos gate = g.spot("gate") == null ? g.centre : g.spot("gate");
        n.kin = one(level, gate, "itachi", "clan.noirm.name.kin");
        n.mask = one(level, gate.offset(2, 0, 1), "obito", "clan.noirm.name.mask");
        n.next = level.getGameTime() + 160;
        for (ServerPlayer p : near) {
            p.sendSystemMessage(Component.translatable("clan.noirm.night.begins").withStyle(ChatFormatting.RED, ChatFormatting.ITALIC));
            p.playNotifySound(SoundEvents.WARDEN_NEARBY_CLOSE, SoundSource.AMBIENT, 1f, 0.6f);
        }
        if (g.has("warned")) { // they were told: they come out armed
            for (SparringNinja kin : clan(level, g)) {
                kin.setTarget(n.kin == null ? n.mask : n.kin);
            }
        }
        snuff(level, g, 0.5f, null);
        return n;
    }

    /** One of the two, as the world's bingo book knows them; someone nameless if that one is dead or not of this world. */
    static SparringNinja one(ServerLevel level, BlockPos spot, String id, String name) {
        BingoBook book = BingoBook.get(level.getServer());
        BingoEntry page = book.entries().stream().filter(e -> NamedUchiha.ROLE.equals(e.role) && e.roleData.equals(id)).findFirst().orElse(null);
        boolean seen = page != null;
        if (!seen && BingoBook.legendCount() > 0) {
            page = NamedUchiha.appear(level, level.random, id);
        }
        SparringNinja n = page != null && page.active() ? BingoEvents.spawn(level, book, page, spot) : null;
        if (n == null) {
            n = ClanPeople.make(level, ClanGrounds.UCHIHA, spot, 185);
            if (n == null) {
                return null;
            }
            n.setCustomName(Component.translatable(name));
            level.addFreshEntity(n);
        } else {
            n.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
        }
        n.setHealth(n.getMaxHealth());
        n.getPersistentData().putBoolean(TAG, true);
        n.setTarget(null);
        return n;
    }

    private static List<SparringNinja> clan(ServerLevel level, ClanGrounds.Grounds g) {
        return level.getEntitiesOfClass(SparringNinja.class, new AABB(g.centre).inflate(WIDE, 16, WIDE),
                n -> n.isAlive() && n.isResident() && n.clanId().equals(ClanGrounds.UCHIHA) && !n.getPersistentData().getBoolean(TAG) && !n.isBaby() && !n.getPersistentData().getBoolean(CLAN_CHILD));
    }

    private static void run(ServerLevel level, ClanGrounds.Grounds g, Night n, List<ServerPlayer> near) {
        if (n.over) {
            return;
        }
        if (!alive(n.kin) || !alive(n.mask)) {
            saved(level, g, n, near);
            return;
        }
        if (level.getGameTime() < n.next) {
            return;
        }
        n.next = level.getGameTime() + (g.has("warned") ? BETWEEN * 2 : BETWEEN);
        boolean busy = n.kin.getTarget() != null && n.mask.getTarget() != null;
        if (busy) {
            return; // held up: nobody else goes while you keep them both
        }
        SparringNinja who = n.kin.getTarget() == null ? n.kin : n.mask;
        List<SparringNinja> left = clan(level, g);
        if (!left.isEmpty()) {
            SparringNinja next = left.get(level.random.nextInt(left.size()));
            Vec3 at = next.position();
            crows(level, who.position(), at);
            Vec3 behind = at.subtract(next.getLookAngle().multiply(1.2, 0, 1.2));
            who.teleportTo(behind.x, at.y, behind.z);
            fell(next);
            n.taken++;
            snuff(level, g, 0, at);
            level.playSound(null, who.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 1f, 0.6f);
            return;
        }
        for (ServerPlayer p : near) { // your own who sleep here aren't left out of it
            for (SparringNinja mate : level.getEntitiesOfClass(SparringNinja.class, new AABB(g.centre).inflate(WIDE, 8, WIDE), m -> p.getUUID().equals(m.leaderId()) && m.isWaiting())) {
                if (who.getTarget() == null && NakaHall.hallAt(level, mate.blockPosition()) == null) {
                    who.setTarget(mate);
                    p.sendSystemMessage(Component.translatable("clan.noirm.night.yours", mate.getDisplayName()).withStyle(ChatFormatting.RED));
                    return;
                }
            }
        }
        if (who.getTarget() == null) {
            n.over = true;
            for (SparringNinja each : new SparringNinja[] {n.kin, n.mask}) {
                crows(level, each.position(), each.position().add(0, 14, 0));
                each.getPersistentData().remove(TAG);
                if (each == n.mask) {
                    KamuiVortex.flash(level, each);
                }
                each.discard();
            }
            near.stream().filter(net.minecraft.world.entity.LivingEntity::isAlive).forEach(p -> NightVisits.mark(p, "night")); // he saw who was still standing
            end(level, g, null);
        }
    }

    private static boolean alive(SparringNinja n) {
        return n != null && n.isAlive() && !n.isRemoved() && !n.isYielded();
    }

    private static void crows(ServerLevel level, Vec3 from, Vec3 to) {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(from) < 96 * 96) {
                NoirmNetwork.sendToPlayer(p, new EyeArtPackets.Crows(from.add(0, 1, 0), to.add(0, 1, 0), 26));
            }
        }
    }

    /** Somebody stood in the way, and it was enough. */
    private static void saved(ServerLevel level, ClanGrounds.Grounds g, Night n, List<ServerPlayer> near) {
        n.over = true;
        for (SparringNinja each : new SparringNinja[] {n.kin, n.mask}) {
            if (alive(each)) {
                crows(level, each.position(), each.position().add(0, 14, 0));
                each.discard();
            }
        }
        ClanGrounds all = ClanGrounds.of(level);
        all.unmark(g, "signs");
        all.mark(g, "saved");
        NIGHTS.remove(g.centre.asLong());
        for (ServerPlayer p : near) {
            Heart.love(p, 14f, "clan_saved");
            NightVisits.mark(p, "night");
            Standing.of(level).add(p, g.centre, 25, null);
        }
        WorldNews.post(level.getServer(), NewsTier.WORLD, "clan.noirm.news.saved", near.isEmpty() ? Component.translatable("clan.noirm.somebody") : near.get(0).getDisplayName());
    }

    /** The order was given to you, and you came. Nothing of it is shown. */
    private static void byYourHand(ServerPlayer player, ClanGrounds.Grounds g) {
        ServerLevel level = player.serverLevel();
        ClanGrounds all = ClanGrounds.of(level);
        all.unmark(g, "hand:" + player.getUUID());
        Asks.ask(player, Asks.Mood.DARK, Component.translatable("clan.noirm.hand.title"), List.of(Component.translatable("clan.noirm.hand.1"), Component.translatable("clan.noirm.hand.2")),
                List.of(Component.translatable("clan.noirm.hand.go"), Component.translatable("clan.noirm.hand.turn")), answer -> {
                    if (answer != 0) {
                        Heart.love(player, 6f, "held_on");
                        player.sendSystemMessage(Component.translatable("clan.noirm.hand.turned").withStyle(ChatFormatting.GRAY));
                        return;
                    }
                    player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200, 0, false, false));
                    player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 260, 0, false, false));
                    player.playNotifySound(NoirmSounds.SHARINGAN.get(), SoundSource.PLAYERS, 1f, 0.5f);
                    player.sendSystemMessage(Component.translatable("clan.noirm.hand.3").withStyle(ChatFormatting.RED, ChatFormatting.ITALIC));
                    clan(level, g).forEach(Massacre::fell);
                    end(level, g, player);
                    level.setDayTime((level.getDayTime() / 24000L) * 24000L + 23000L);
                    Standing.of(level).add(player, g.centre, 40, null);
                    ShinobiCapability.get(player).ifPresent(data -> {
                        if (!data.eyes().hasMangekyo() && data.eyes().sharinganStage() >= 3) {
                            Mangekyo.awaken(player, data, Mangekyo.Route.BOND);
                        }
                    });
                });
    }

    // ================================================================ after it

    /** The clan is gone from {@code g} for good; {@code by}: whose hand it was, if a player's. */
    public static void end(ServerLevel level, ClanGrounds.Grounds g, ServerPlayer by) {
        ClanGrounds all = ClanGrounds.of(level);
        all.unmark(g, "signs");
        all.mark(g, "gone");
        NIGHTS.remove(g.centre.asLong());
        if (level.random.nextFloat() < 0.4f) {
            all.mark(g, "masked");
        }
        WorldHistory history = WorldHistory.get(level.getServer());
        if (all.all().stream().noneMatch(o -> o.clan.equals(ClanGrounds.UCHIHA) && !o.gone())) {
            history.power.put(ClanGrounds.UCHIHA, ClanPower.NEARLY_EXTINCT);
            history.setDirty();
        }
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            if (Lineage.clans(p).contains(ClanGrounds.UCHIHA)) {
                Heart.hate(p, Heart.CLAN_GONE, "clan_gone");
            }
        }
        WorldNews.post(level.getServer(), NewsTier.WORLD, by == null ? "clan.noirm.news.gone" : "clan.noirm.news.gone_by_order");
    }

    /** Gone, without a fight; but the wheel remembers who it was. */
    private static void fell(SparringNinja who) {
        if (who.level() instanceof ServerLevel level) {
            com.noirm.rinnegan.WheelDead.of(level.getServer()).remember(level, who, null);
        }
        who.discard();
    }

    /** Has somebody with the great eyes given them their life back? Then the quarters have people again. */
    private static boolean back(SparringNinja who) {
        return who.getPersistentData().getBoolean(com.noirm.rinnegan.RinneReturn.BACK);
    }

    /** The empty quarters, once somebody comes near: lamps out, nobody home, everything where it was put down, and one child. */
    private static void empty(ServerLevel level, ClanGrounds.Grounds g) {
        if (level.players().stream().noneMatch(p -> g.near(p.blockPosition(), 80)) || !level.isPositionEntityTicking(g.centre)) {
            return;
        }
        ClanGrounds all = ClanGrounds.of(level);
        clan(level, g).stream().filter(n -> !back(n)).forEach(Massacre::fell);
        for (ClanPeople.Part part : new ClanPeople.Part[] {ClanPeople.Part.HEAD_UCHIHA, ClanPeople.Part.CAPTAIN, ClanPeople.Part.CHILD_UCHIHA}) {
            SparringNinja body = ClanPeople.body(g, part);
            if (body != null && !back(body)) {
                fell(body);
            }
        }
        if (g.has("emptied")) {
            return;
        }
        all.mark(g, "emptied");
        snuff(level, g, 1, null);
        ItemStack[] things = {new ItemStack(Items.BOWL), new ItemStack(Items.WOODEN_SWORD), new ItemStack(Items.BOOK), new ItemStack(Items.WHITE_WOOL), new ItemStack(Items.POPPY),
                new ItemStack(Items.LEATHER_BOOTS), new ItemStack(Items.PAPER), new ItemStack(Items.RED_DYE), new ItemStack(Items.BREAD), new ItemStack(Items.INK_SAC)};
        List<BlockPos> rooms = new ArrayList<>();
        for (String name : new String[] {"head", "home0", "home1", "captain", "jetty", "station"}) {
            if (g.spot(name) != null) {
                rooms.add(g.spot(name));
            }
        }
        for (int i = 0; i < things.length && !rooms.isEmpty(); i++) {
            BlockPos at = rooms.get(i % rooms.size());
            ItemEntity it = new ItemEntity(level, at.getX() + 0.5 + level.random.nextGaussian(), at.getY() + 0.3, at.getZ() + 0.5 + level.random.nextGaussian(), things[i], 0, 0, 0);
            it.setUnlimitedLifetime();
            level.addFreshEntity(it);
        }
        BlockPos shrine = g.spot("shrine");
        if (shrine != null) {
            SparringNinja child = ClanPeople.make(level, ClanGrounds.UCHIHA, shrine, 16);
            if (child != null) {
                child.setChild(true);
                child.setCustomName(ClanPeople.nameOf(g, ClanPeople.Part.CHILD_UCHIHA));
                child.setCustomNameVisible(true);
                child.makeResident(shrine, 5);
                child.getPersistentData().putBoolean(CLAN_CHILD, true);
                level.addFreshEntity(child);
            }
        }
    }

    /** Puts out a {@code share} of the quarters' lamps, or the ones round {@code at}. */
    private static void snuff(ServerLevel level, ClanGrounds.Grounds g, float share, Vec3 at) {
        BlockPos c = at == null ? g.centre.atY(g.spot("centre") == null ? g.centre.getY() : g.spot("centre").getY()) : BlockPos.containing(at);
        int r = at == null ? WIDE : 7;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -2, -r), c.offset(r, 9, r))) {
            if (!Land.ready(level, p)) {
                continue;
            }
            BlockState s = level.getBlockState(p);
            boolean lamp = s.getBlock() instanceof LanternBlock, candle = s.getBlock() instanceof CandleBlock && s.getValue(CandleBlock.LIT);
            if ((lamp || candle) && (at != null || level.random.nextFloat() < share)) {
                level.setBlock(p, candle ? s.setValue(CandleBlock.LIT, false) : s.getValue(LanternBlock.HANGING) ? Blocks.CHAIN.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4, 0.1, 0.1, 0.1, 0.01);
            }
        }
    }

    /** Nobody of the clan moves back into empty quarters. */
    @SubscribeEvent
    public static void nobodyComesBack(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof SparringNinja n && n.isResident()
                && n.clanId().equals(ClanGrounds.UCHIHA) && !n.getPersistentData().getBoolean(CLAN_CHILD) && !back(n)) {
            ClanGrounds.Grounds g = ClanGrounds.of(level).nearest(ClanGrounds.UCHIHA, n.blockPosition(), WIDE);
            if (g != null && g.gone()) {
                event.setCanceled(true);
            }
        }
    }

    // ================================================================ the one who is left

    @SubscribeEvent
    public static void talkToTheChild(net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof SparringNinja child) || !child.getPersistentData().getBoolean(CLAN_CHILD) || child.inCrew()
                || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        Asks.ask(player, Asks.Mood.PAPER, child.getDisplayName(), List.of(Component.translatable("clan.noirm.child.1"), Component.translatable("clan.noirm.child.2")),
                List.of(Component.translatable("clan.noirm.child.come"), Component.translatable("clan.noirm.child.stay")), answer -> {
                    if (answer == 0 && com.noirm.ally.Crew.recruit(player, child)) {
                        child.getPersistentData().putLong("NoirmGrowsUp", player.level().getDayTime() / 24000L + 20);
                        Heart.love(player, 10f, "child_taken_in");
                        ClanPeople.say(player, child, "clan.noirm.child.coming");
                    }
                });
    }

    /** A child who came with you grows up: twenty days, a little stronger every one of them. */
    @SubscribeEvent
    public static void childGrows(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent event) {
        if (event.getEntity() instanceof SparringNinja child && child.tickCount % 200 == 17 && child.isBaby() && !child.level().isClientSide() && child.getPersistentData().contains("NoirmGrowsUp")
                && child.level().getDayTime() / 24000L >= child.getPersistentData().getLong("NoirmGrowsUp")) {
            child.setChild(false);
            child.getPersistentData().remove("NoirmGrowsUp");
            child.setCombatStats(Math.max(55, child.combatSpeed()), Math.max(55, child.combatSpeed()));
            if (child.level().getPlayerByUUID(child.leaderId() == null ? new UUID(0, 0) : child.leaderId()) instanceof ServerPlayer player) {
                player.sendSystemMessage(Component.translatable("clan.noirm.child.grown", child.getDisplayName()).withStyle(ChatFormatting.GOLD));
            }
        }
    }

    // ================================================================ the man in the hall

    /** Somebody walks down into the hall of a clan that's gone: now and then a man in a mask is already there. */
    @SubscribeEvent
    public static void maskedInTheHall(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 3) {
            return;
        }
        ServerLevel level = player.serverLevel();
        ClanGrounds.Grounds g = NakaHall.hallAt(level, player.blockPosition());
        if (g == null || !g.has("masked") || g.spot("tablet") == null || !level.isPositionEntityTicking(g.spot("tablet"))) {
            return;
        }
        ClanGrounds.of(level).unmark(g, "masked");
        BlockPos at = g.spot("tablet").relative(g.shrineFront(), 2);
        SparringNinja mask = ClanPeople.make(level, ClanGrounds.UCHIHA, at, 190);
        if (mask == null) {
            return;
        }
        mask.setCustomName(Component.translatable("clan.noirm.name.mask"));
        mask.getPersistentData().putBoolean("NoirmMasked", true);
        mask.makeResident(at, 2);
        mask.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(com.noirm.gear.NoirmGear.ANBU_MASK.get()));
        level.addFreshEntity(mask);
        player.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1f, 0.7f);
    }

    @SubscribeEvent
    public static void talkToTheMask(net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof SparringNinja mask) || !mask.getPersistentData().getBoolean("NoirmMasked") || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof ServerPlayer player) || mask.getTarget() != null) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        Asks.ask(player, Asks.Mood.DARK, mask.getDisplayName(), List.of(Component.translatable("clan.noirm.mask.1"), Component.translatable("clan.noirm.mask.2"), Component.translatable("clan.noirm.mask.3")),
                List.of(Component.translatable("clan.noirm.mask.listen"), Component.translatable("clan.noirm.mask.fight"), Component.translatable("clan.noirm.mask.leave")), answer -> {
                    if (answer == 1) {
                        mask.getPersistentData().remove("NoirmMasked");
                        mask.setTarget(player);
                        return;
                    }
                    if (answer == 0) {
                        Heart.hate(player, 14f, "mask_truth");
                        ClanPeople.say(player, mask, "clan.noirm.mask.truth");
                    }
                    KamuiVortex.flash(player.serverLevel(), mask);
                    mask.discard();
                });
    }

    @SubscribeEvent
    public static void massacreStopped(ServerStoppedEvent event) {
        NIGHTS.clear();
        lastDay = Long.MIN_VALUE;
    }
}
