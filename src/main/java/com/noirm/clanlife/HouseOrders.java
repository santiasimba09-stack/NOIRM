package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.bounty.NinjaClass;
import com.noirm.economy.Ryo;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * What the main house wants of its own. For the branch about once a week a paper bird brings an order: thieves who are
 * after eyes, a letter, a night at the child's door, an hour of being the child's opponent. Whoever refuses, or lets the days
 * run out, is reminded of what is on their forehead. An heir gets duties too; nobody hurts an heir for leaving them undone.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class HouseOrders {
    public enum Kind { THIEVES, LETTER, WATCH, HEIR }

    /** Days between two orders for the branch and for the main house (one more or less), and days to carry one out. */
    public static final int BRANCH_EVERY = 7, MAIN_EVERY = 10, DAYS = 3;
    /** Respect for doing it, for letting it lie and for saying no; ryō on top. */
    public static final int DONE = 10, LATE = -10, REFUSED = -14, MAIN_LATE = -5, PAY = 140;
    /** Ticks at the child's door until morning seems near, and blows the child has to land on you. */
    public static final int WATCH = 2400, BLOWS = 6;
    private static final int NEAREST = 90, FARTHEST = 190;
    private static final String ORDER = "Order", NEXT = "NextOrder", PAIN = "PainDue", FOE = "NoirmErrand", WAITS = "NoirmWaits";

    private HouseOrders() {}

    public static CompoundTag order(ServerPlayer player) {
        CompoundTag deeds = ClanDeeds.of(player);
        return deeds.contains(ORDER) ? deeds.getCompound(ORDER) : null;
    }

    private static Kind kind(CompoundTag order) {
        return Kind.values()[Mth.clamp(order.getInt("Kind"), 0, Kind.values().length - 1)];
    }

    /** Someone of the house, with a head to answer to (freed ones and the officially dead get no birds). */
    private static boolean serves(ServerPlayer player) {
        return CagedSeal.hyuga(player) && !CagedSeal.freed(player) && ClanDeeds.of(player).getLong("DeadUntil") <= ClanDeeds.day(player);
    }

    private static ClanGrounds.Grounds home(ServerPlayer player) {
        ClanGrounds.Grounds g = ClanGrounds.of(player.serverLevel()).nearest(ClanGrounds.HYUGA, player.blockPosition(), 3000);
        return g == null || g.gone() || g.spot("head") == null ? null : g;
    }

    public static boolean calm(ServerPlayer player) {
        return player.isAlive() && player.onGround() && !player.isSleeping() && !player.isPassenger() && player.tickCount - player.getLastHurtByMobTimestamp() > 200
                && player.tickCount - player.getLastHurtMobTimestamp() > 200 && !Spar.sparring(player) && !Asks.waiting(player);
    }

    // ================================================================ the bird

    @SubscribeEvent
    public static void ordersTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 16 || player.tickCount < 200 || player.isSpectator()) {
            return;
        }
        CompoundTag deeds = ClanDeeds.of(player);
        if (!deeds.contains(ORDER) && !deeds.contains(PAIN) && player.tickCount % 200 != 16 || !serves(player)) {
            return;
        }
        if (deeds.contains(PAIN)) {
            if (calm(player)) {
                pain(player);
            }
            return;
        }
        long day = ClanDeeds.day(player);
        CompoundTag order = order(player);
        if (order != null) {
            if (day > order.getLong("Due")) {
                failed(player, false);
            } else if (player.level() == player.server.overworld()) {
                work(player, order);
            }
            return;
        }
        ClanGrounds.Grounds g = home(player);
        if (g == null) {
            return;
        }
        if (!deeds.contains(NEXT)) {
            deeds.putLong(NEXT, day + 2);
        } else if (day >= deeds.getLong(NEXT) && calm(player) && !com.noirm.gametest.TestWorld.isTestServer(player.server)) {
            bird(player, g);
        }
    }

    /** A paper bird lands on your hand and unfolds. */
    public static void bird(ServerPlayer player, ClanGrounds.Grounds g) {
        boolean sealed = CagedSeal.sealed(player);
        CompoundTag order = draw(player, g, Kind.values()[player.getRandom().nextInt(Kind.values().length)]);
        ClanDeeds.of(player).putLong(NEXT, ClanDeeds.day(player) + (sealed ? BRANCH_EVERY : MAIN_EVERY) - 1 + player.getRandom().nextInt(3));
        player.level().playSound(null, player.blockPosition(), SoundEvents.PARROT_FLY, SoundSource.PLAYERS, 1f, 1.5f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1.2f);
        boolean later = !ClanDeeds.of(player).getBoolean("PutOff"); // once, a bird may be put away: it's back tomorrow
        String no = sealed ? "clan.noirm.hyuga_order.refuse" : "clan.noirm.hyuga_order.leave";
        Asks.ask(player, Asks.Mood.HYUGA, HyugaPeople.text("clan.noirm.order_bird"), List.of(HyugaPeople.text(sealed ? "clan.noirm.hyuga_order.to_branch" : "clan.noirm.hyuga_order.to_main"), describe(order, g),
                        HyugaPeople.text(sealed ? "clan.noirm.hyuga_order.or_else" : "clan.noirm.hyuga_order.or_not", DAYS)),
                later ? List.of(HyugaPeople.text("clan.noirm.hyuga_order.obey"), HyugaPeople.text(no), HyugaPeople.text("clan.noirm.hyuga_order.later"))
                        : List.of(HyugaPeople.text(no), HyugaPeople.text("clan.noirm.hyuga_order.obey")), answer -> {
                    if (later && answer == 2) {
                        ClanDeeds.of(player).putBoolean("PutOff", true);
                        ClanDeeds.of(player).putLong(NEXT, ClanDeeds.day(player) + 1);
                        return;
                    }
                    ClanDeeds.of(player).remove("PutOff");
                    if (answer == (later ? 0 : 1)) {
                        take(player, order);
                    } else {
                        failed(player, true);
                    }
                });
    }

    static void take(ServerPlayer player, CompoundTag order) {
        ClanDeeds.of(player).put(ORDER, order);
        ClanGrounds.Grounds g = home(player);
        if (g != null) {
            player.sendSystemMessage(describe(order, g).copy().withStyle(ChatFormatting.AQUA));
        }
    }

    public static CompoundTag draw(ServerPlayer player, ClanGrounds.Grounds g, Kind kind) {
        RandomSource r = player.getRandom();
        CompoundTag order = new CompoundTag();
        double angle = r.nextDouble() * Math.PI * 2, far = NEAREST + r.nextInt(FARTHEST - NEAREST);
        order.putInt("Kind", kind.ordinal());
        order.putInt("X", g.centre.getX() + (int) (Math.cos(angle) * far));
        order.putInt("Z", g.centre.getZ() + (int) (Math.sin(angle) * far));
        order.putLong("Due", ClanDeeds.day(player) + DAYS);
        return order;
    }

    static Component describe(CompoundTag order, ClanGrounds.Grounds g) {
        return Component.translatable("clan.noirm.hyuga_order." + kind(order).name().toLowerCase(java.util.Locale.ROOT), order.getInt("X"), order.getInt("Z"),
                Component.translatable("clan.noirm.dir." + direction(g.centre, order.getInt("X"), order.getInt("Z"))));
    }

    static int direction(BlockPos from, int x, int z) {
        return Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(z - from.getZ(), x - from.getX())) / 45), 8);
    }

    /** Asking the head for something to do, or being reminded. */
    static void offer(HyugaPeople.Menu menu, ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        CompoundTag order = order(player);
        if (order != null) {
            menu.add("clan.noirm.hyuga.remind", () -> player.sendSystemMessage(describe(order, g).copy().withStyle(ChatFormatting.AQUA)));
        } else if (!CagedSeal.freed(player)) {
            CompoundTag deeds = ClanDeeds.of(player);
            if (!deeds.contains("AskedWork") || deeds.getLong("AskedWork") != ClanDeeds.day(player)) {
                menu.add("clan.noirm.hyuga.what_need", () -> {
                    deeds.putLong("AskedWork", ClanDeeds.day(player));
                    take(player, draw(player, g, Kind.values()[player.getRandom().nextInt(Kind.values().length)]));
                });
            }
        }
    }

    // ================================================================ doing it

    private static void work(ServerPlayer player, CompoundTag order) {
        ServerLevel level = player.serverLevel();
        BlockPos at = new BlockPos(order.getInt("X"), player.getBlockY(), order.getInt("Z"));
        boolean here = Math.sqrt(at.distSqr(player.blockPosition())) < 48;
        switch (kind(order)) {
            case THIEVES -> {
                if (here && !order.getBoolean("Out")) {
                    send(player, order, at, 3, 0.62f, "clan.noirm.name.eye_thief");
                }
            }
            case LETTER -> {
                if (here && !order.getBoolean("Out")) {
                    BlockPos ground = ClanPeople.surface(level, at);
                    SparringNinja n = ground == null ? null : ClanPeople.make(level, null, ground, 40);
                    if (n != null) {
                        n.setCustomName(Component.translatable("clan.noirm.name.lantern"));
                        n.setCustomNameVisible(true);
                        n.setPersistenceRequired();
                        n.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.LANTERN));
                        n.makeResident(ground, 2);
                        n.getPersistentData().putUUID(WAITS, player.getUUID());
                        order.putBoolean("Out", level.addFreshEntity(n));
                    }
                } else if (!order.getBoolean("Met") && !order.getBoolean("Out") && player.getRandom().nextInt(90) == 0 && far(player) && calm(player)) {
                    order.putBoolean("Met", true); // somebody wants to read it first
                    send(player, order, player.blockPosition().offset(player.getRandom().nextInt(17) - 8, 0, 12), 2, 0.5f, "clan.noirm.name.letter_thief");
                    order.putBoolean("Out", false);
                    player.sendSystemMessage(HyugaPeople.text("clan.noirm.hyuga_order.ambush").copy().withStyle(ChatFormatting.RED));
                }
            }
            case WATCH -> {
                ClanGrounds.Grounds g = home(player);
                BlockPos door = g == null ? null : g.spot("child");
                if (door == null || !level.isNight() || door.distSqr(player.blockPosition()) > 196) {
                    return;
                }
                int stood = order.getInt("Stood") + 20;
                order.putInt("Stood", stood);
                if (stood % 200 == 0) {
                    player.displayClientMessage(HyugaPeople.text("clan.noirm.hyuga_order.watching", stood * 100 / WATCH).copy().withStyle(ChatFormatting.DARK_AQUA), true);
                }
                if (stood >= WATCH / 2 && !order.getBoolean("Out")) {
                    BlockPos gate = g.spot("gate") == null ? door : g.spot("inner_gate") == null ? g.spot("gate") : g.spot("inner_gate");
                    send(player, order, gate, 2, 0.75f, "clan.noirm.name.night_guest");
                    player.sendSystemMessage(HyugaPeople.text("clan.noirm.hyuga_order.wall").copy().withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
                }
                if (stood >= WATCH && order.getInt("Left") <= 0) {
                    done(player);
                }
            }
            default -> {}
        }
    }

    private static boolean far(ServerPlayer player) {
        ClanGrounds.Grounds g = home(player);
        return g == null || !g.near(player.blockPosition(), 60);
    }

    /** {@code count} strangers round {@code at}, after {@code player}; {@code order} counts them down. */
    static void send(ServerPlayer player, CompoundTag order, BlockPos at, int count, float share, String name) {
        ServerLevel level = player.serverLevel();
        float strength = Mth.clamp(NinjaClass.power(player) * share, 18f, 170f);
        int out = 0;
        for (int i = 0; i < count; i++) {
            BlockPos spot = ClanPeople.surface(level, at.offset(i * 2 - count + 1, 0, i % 2));
            SparringNinja n = spot == null ? null : ClanPeople.make(level, null, spot, i == 0 ? strength * 1.2f : strength);
            if (n != null) {
                n.setCustomName(Component.translatable(name));
                n.setPersistenceRequired();
                n.getPersistentData().putUUID(FOE, player.getUUID());
                if (level.addFreshEntity(n)) {
                    n.setTarget(player);
                    out++;
                }
            }
        }
        if (out > 0) {
            order.putBoolean("Out", true);
            order.putInt("Left", out);
        }
    }

    @SubscribeEvent
    public static void errandFoeFalls(LivingDeathEvent event) {
        if (event.getEntity() instanceof SparringNinja n && !n.level().isClientSide()) {
            beaten(n);
        }
    }

    /** One of them is dead or has given up. */
    public static void beaten(SparringNinja n) {
        if (!n.getPersistentData().hasUUID(FOE)) {
            return;
        }
        UUID whose = n.getPersistentData().getUUID(FOE);
        n.getPersistentData().remove(FOE);
        ServerPlayer player = n.getServer() == null ? null : n.getServer().getPlayerList().getPlayer(whose);
        if (player == null) {
            return;
        }
        CompoundTag order = order(player);
        if (order != null) {
            order.putInt("Left", order.getInt("Left") - 1);
            if (kind(order) == Kind.THIEVES && order.getInt("Left") <= 0) {
                done(player);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void handLetter(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player) || !(event.getTarget() instanceof SparringNinja n)
                || !n.getPersistentData().hasUUID(WAITS) || !n.getPersistentData().getUUID(WAITS).equals(player.getUUID())) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        n.getPersistentData().remove(WAITS);
        ClanPeople.say(player, n, "clan.noirm.hyuga_order.letter_given");
        n.getPersistentData().putLong("NoirmOfficer", n.level().getGameTime() + 400); // (Arrests lets those go home)
        CompoundTag order = order(player);
        if (order != null && kind(order) == Kind.LETTER) {
            done(player);
        }
    }

    // ---------------------------------------------------------------- the child's opponent

    /** The child wants its hour. Returns whether there was something to say. */
    static boolean heir(ServerPlayer player, SparringNinja child, ClanGrounds.Grounds g) {
        CompoundTag order = order(player);
        if (order == null || kind(order) != Kind.HEIR) {
            return false;
        }
        Asks.ask(player, Asks.Mood.PAPER, child.getDisplayName(), List.of(HyugaPeople.text("clan.noirm.heir.train.1"), HyugaPeople.text("clan.noirm.heir.train.2", BLOWS)),
                List.of(HyugaPeople.text("clan.noirm.heir.train.yes"), HyugaPeople.text("clan.noirm.not_now")), answer -> {
                    if (answer == 0) {
                        order.putInt("Blows", 0);
                        order.putBoolean("Hour", Spar.start(player, child, won -> {
                            CompoundTag now = order(player);
                            if (now != null && now.getBoolean("Hour")) {
                                now.putBoolean("Hour", false);
                                ClanPeople.say(player, child, "clan.noirm.heir.train.stopped");
                            }
                        }));
                    }
                });
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void heirsHour(LivingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player && ClanPeople.partOf(event.getSource().getEntity()) == ClanPeople.Part.HEIR) {
            CompoundTag order = order(player);
            if (order != null && order.getBoolean("Hour")) {
                event.setAmount(0.01f); // (it tickles)
                int blows = order.getInt("Blows") + 1;
                order.putInt("Blows", blows);
                player.displayClientMessage(HyugaPeople.text("clan.noirm.heir.train.bar", blows, BLOWS).copy().withStyle(ChatFormatting.AQUA), true);
                if (blows >= BLOWS) {
                    order.putBoolean("Hour", false);
                    player.server.tell(new net.minecraft.server.TickTask(player.server.getTickCount(), () -> {
                        Spar.finish(player, false);
                        Heart.love(player, 3f, "heirs_hour");
                        done(player);
                    }));
                }
            }
        } else if (ClanPeople.partOf(event.getEntity()) == ClanPeople.Part.HEIR && event.getSource().getEntity() instanceof ServerPlayer player) {
            CompoundTag order = order(player);
            if (order != null && order.getBoolean("Hour")) { // you hit back
                event.setAmount(0f);
                order.putBoolean("Hour", false);
                player.server.tell(new net.minecraft.server.TickTask(player.server.getTickCount(), () -> {
                    Spar.finish(player, false);
                    player.sendSystemMessage(HyugaPeople.text("clan.noirm.heir.train.cried").copy().withStyle(ChatFormatting.RED));
                    HouseRespect.add(player, -5);
                }));
            }
        }
    }

    // ================================================================ how it ends

    public static void done(ServerPlayer player) {
        CompoundTag deeds = ClanDeeds.of(player);
        deeds.remove(ORDER);
        ClanDeeds.add(player, "OrdersDone", 1);
        int pay = PAY + Math.round(NinjaClass.power(player) * 2) / 10 * 10;
        Ryo.give(player, pay);
        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 0.9f);
        player.sendSystemMessage(HyugaPeople.text(CagedSeal.sealed(player) ? "clan.noirm.hyuga_order.done_branch" : "clan.noirm.hyuga_order.done_main", Ryo.text(pay)).copy().withStyle(ChatFormatting.GOLD));
        HouseRespect.add(player, DONE);
    }

    /** It wasn't done: said no to ({@code refused}), or let lie. */
    public static void failed(ServerPlayer player, boolean refused) {
        CompoundTag deeds = ClanDeeds.of(player);
        deeds.remove(ORDER);
        if (!CagedSeal.sealed(player)) {
            player.sendSystemMessage(HyugaPeople.text("clan.noirm.hyuga_order.undone_main").copy().withStyle(ChatFormatting.GRAY));
            HouseRespect.add(player, MAIN_LATE);
            return;
        }
        HouseRespect.add(player, refused ? REFUSED : LATE);
        deeds.putString(PAIN, refused ? "refused" : "late");
    }

    /** The answer to a no: from the head's own hand when he is near, or out of a clear sky. */
    static void pain(ServerPlayer player) {
        CompoundTag deeds = ClanDeeds.of(player);
        String why = deeds.getString(PAIN);
        deeds.remove(PAIN);
        ClanGrounds.Grounds g = home(player);
        SparringNinja head = g == null ? null : ClanPeople.body(g, ClanPeople.Part.HEAD_HYUGA);
        if (head != null && (head.level() != player.level() || head.distanceTo(player) > 16)) {
            head = null;
        }
        CagedSeal.close(head, player, true, 1f, HyugaPeople.text("clan.noirm.seal." + why + ".1"), HyugaPeople.text("clan.noirm.seal." + why + ".2"));
    }

    /** For stories that end the same way: the mark will close as soon as {@code player} has a quiet moment. */
    static void painDue(ServerPlayer player, String why) {
        if (CagedSeal.sealed(player)) {
            ClanDeeds.of(player).putString(PAIN, why);
        }
    }
}
