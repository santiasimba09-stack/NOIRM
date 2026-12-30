package com.noirm.clanlife;

import com.noirm.bounty.NinjaClass;
import com.noirm.downed.Downed;
import com.noirm.economy.Ryo;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.heart.Standing;
import com.noirm.living.Lineage;
import com.noirm.vfx.Vfx;
import com.noirm.world.Land;
import com.noirm.world.village.BuiltVillages;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The Uchiha police. The captain has names on a list; bring one down, tie them with the rope and walk them back to the
 * station for ryō. Anybody may help; only an Uchiha rises: officers go with them once they've brought in enough. And the
 * other way round: whoever the village has crimes against and its guards bring down wakes up in the cell, for one night,
 * or for as long as it takes to break out.
 */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class Arrests {
    /** Arrests until an Uchiha wears the badge, and until two officers come along. */
    public static final int BADGE = 3, LEADS = 7;
    /** How far from the station they hide; what one is worth (and per point of strength); somebody who wasn't on the list. */
    public static final int NEAREST = 90, FARTHEST = 190, PAY = 160, OTHERS = 60;
    public static final float PAY_PER_STRENGTH = 5f;
    /** A night in the cell ends at dawn, or after this many ticks. */
    public static final int LONGEST_NIGHT = 20 * 60 * 8;
    static final int STANDING = 6;
    private static final String JOB = "Job", TIED = "NoirmTied", WANTED = "NoirmWanted", JAIL = "Jail", OFFICER = "NoirmOfficer";
    private static final String[] CRIMES = {"thief", "smuggler", "deserter", "firebug", "forger", "spy"};
    private static final String[] NAMES = {"Jinta", "Kurosuke", "Benzō", "Masa", "Okita", "Hebi", "Rōga", "Saburō", "Tamaki", "Yasu", "Izumi", "Kagari"};

    private Arrests() {}

    private static boolean uchiha(ServerPlayer player) {
        return Lineage.clans(player).contains(ClanGrounds.UCHIHA);
    }

    // ================================================================ the captain's desk

    public static void captain(ServerPlayer player, SparringNinja captain, ClanGrounds.Grounds grounds) {
        BuiltVillages.Entry village = BuiltVillages.of(player.serverLevel()).at(grounds.centre);
        if (Standing.of(player.serverLevel()).crimes(player.getUUID(), village) > 0) {
            Asks.ask(player, Asks.Mood.UCHIHA, captain.getDisplayName(), List.of(Component.translatable("clan.noirm.captain.wanted.1"), Component.translatable("clan.noirm.captain.wanted.2")),
                    List.of(Component.translatable("clan.noirm.captain.give_up"), Component.translatable("clan.noirm.captain.walk_out")), answer -> {
                        if (answer == 0) {
                            jail(player, grounds);
                        }
                    });
            return;
        }
        CompoundTag deeds = ClanDeeds.of(player);
        int done = deeds.getInt("Arrests");
        if (deeds.contains(JOB)) {
            CompoundTag job = deeds.getCompound(JOB);
            Asks.ask(player, Asks.Mood.PAPER, captain.getDisplayName(), List.of(Component.translatable("clan.noirm.captain.open", describe(job))),
                    List.of(Component.translatable("clan.noirm.captain.on_it"), Component.translatable("clan.noirm.captain.another")), answer -> {
                        if (answer == 1) {
                            deeds.remove(JOB);
                            ClanPeople.say(player, captain, "clan.noirm.captain.dropped");
                        }
                    });
            return;
        }
        CompoundTag job = draw(player, grounds, done);
        List<Component> text = new ArrayList<>();
        text.add(Component.translatable(done == 0 ? "clan.noirm.captain.hello" : uchiha(player) ? "clan.noirm.captain.again_uchiha" : "clan.noirm.captain.again", done));
        text.add(Component.translatable("clan.noirm.captain.job", describe(job), Component.translatable("clan.noirm.dir." + direction(grounds.centre, job)), distance(grounds.centre, job)));
        text.add(Component.translatable("clan.noirm.captain.pay", Ryo.text(job.getInt("Pay"))));
        if (uchiha(player) && done >= LEADS) {
            text.add(Component.translatable("clan.noirm.captain.officers"));
        }
        Asks.ask(player, Asks.Mood.UCHIHA, captain.getDisplayName(), text, List.of(Component.translatable("clan.noirm.captain.take"), Component.translatable("clan.noirm.not_now")), answer -> {
            if (answer == 0) {
                deeds.put(JOB, job);
                if (!player.getInventory().contains(new ItemStack(ClanRegistry.ARREST_ROPE.get()))) {
                    player.getInventory().placeItemBackInInventory(new ItemStack(ClanRegistry.ARREST_ROPE.get()));
                }
                ClanPeople.say(player, captain, "clan.noirm.captain.rope");
                if (uchiha(player) && done >= LEADS) {
                    officers(player, grounds);
                }
            }
        });
    }

    /** Somebody to look for: who, what for, where they were last seen, and how strong they are next to {@code player}. */
    static CompoundTag draw(ServerPlayer player, ClanGrounds.Grounds grounds, int done) {
        RandomSource r = player.getRandom();
        CompoundTag job = new CompoundTag();
        double angle = r.nextDouble() * Math.PI * 2, far = NEAREST + r.nextInt(FARTHEST - NEAREST);
        job.putInt("X", grounds.centre.getX() + (int) (Math.cos(angle) * far));
        job.putInt("Z", grounds.centre.getZ() + (int) (Math.sin(angle) * far));
        job.putString("Name", NAMES[r.nextInt(NAMES.length)]);
        job.putString("Crime", CRIMES[r.nextInt(CRIMES.length)]);
        float strength = Mth.clamp(NinjaClass.power(player) * (0.7f + 0.3f * r.nextFloat()) + done * 1.5f, 14f, 190f);
        job.putFloat("Strength", strength);
        job.putInt("Pay", Math.round((PAY + strength * PAY_PER_STRENGTH) / 10f) * 10);
        return job;
    }

    private static MutableComponent describe(CompoundTag job) {
        return Component.translatable("clan.noirm.crime." + job.getString("Crime"), job.getString("Name"));
    }

    private static int distance(BlockPos from, CompoundTag job) {
        return (int) Math.round(Math.sqrt(from.distSqr(new BlockPos(job.getInt("X"), from.getY(), job.getInt("Z")))));
    }

    private static int direction(BlockPos from, CompoundTag job) {
        double a = Math.toDegrees(Math.atan2(job.getInt("Z") - from.getZ(), job.getInt("X") - from.getX()));
        return Math.floorMod((int) Math.round(a / 45), 8); // 0 east, clockwise
    }

    /** Two of the police come along until the arrest is made. */
    private static void officers(ServerPlayer player, ClanGrounds.Grounds grounds) {
        ServerLevel level = player.serverLevel();
        for (int i = 0; i < 2; i++) {
            SparringNinja n = ClanPeople.make(level, ClanGrounds.UCHIHA, player.blockPosition(), 45 + level.random.nextInt(20));
            if (n != null) {
                n.setCustomName(Component.translatable("clan.noirm.name.officer"));
                n.getPersistentData().putLong(OFFICER, level.getGameTime() + 24000);
                level.addFreshEntity(n);
                n.joinCrew(player.getUUID());
            }
        }
    }

    private static void sendOfficersHome(ServerPlayer player) {
        for (SparringNinja n : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(64), n -> n.getPersistentData().contains(OFFICER))) {
            Vfx.burst(player.level(), Vfx.smoke(0xC8C8C8, 0.5f, 20), n.position().add(0, 1, 0), 10, 0.4, 0.05);
            n.discard();
        }
    }

    // ================================================================ out looking for them

    @SubscribeEvent
    public static void arrestTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 10 != 4) {
            return;
        }
        CompoundTag deeds = ClanDeeds.of(player);
        if (deeds.contains(JAIL)) {
            serve(player, deeds.getCompound(JAIL));
        }
        if (deeds.contains(JOB)) {
            look(player, deeds.getCompound(JOB));
        }
        deliver(player);
    }

    private static void look(ServerPlayer player, CompoundTag job) {
        ServerLevel level = player.serverLevel();
        BlockPos at = new BlockPos(job.getInt("X"), player.getBlockY(), job.getInt("Z"));
        int far = distance(player.blockPosition(), job);
        SparringNinja body = job.hasUUID("Body") && level.getEntity(job.getUUID("Body")) instanceof SparringNinja n ? n : null;
        if (body == null && !job.getBoolean("Out") && far < 56 && Land.ready(level, at)) {
            BlockPos ground = ClanPeople.surface(level, at);
            SparringNinja n = ground == null ? null : ClanPeople.make(level, null, ground, job.getFloat("Strength"));
            if (n != null) {
                n.setCustomName(describe(job));
                n.setPersistenceRequired();
                n.getPersistentData().putUUID(WANTED, player.getUUID());
                n.restrictTo(ground, 14);
                level.addFreshEntity(n);
                job.putUUID("Body", n.getUUID());
                job.putBoolean("Out", true);
            }
        }
        boolean held = player.isHolding(ClanRegistry.ARREST_ROPE.get());
        if (held && player.tickCount % 20 == 4) {
            double x = body != null ? body.getX() : at.getX(), z = body != null ? body.getZ() : at.getZ();
            float turn = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(z - player.getZ(), x - player.getX())) - 90 - player.getYRot());
            String arrow = "↑↗→↘↓↙←↖".substring(Math.floorMod(Math.round(turn / 45f), 8), Math.floorMod(Math.round(turn / 45f), 8) + 1);
            player.displayClientMessage(body != null && isTied(body) ? Component.translatable("clan.noirm.arrest.lead_home", station(player), arrow(player))
                    : Component.translatable("clan.noirm.arrest.trail", describe(job), body != null ? Math.round(body.distanceTo(player)) : far, arrow), true);
        }
        if (body != null && isTied(body)) {
            return;
        }
        if (job.getBoolean("Out") && body == null && far < 48 && level.isPositionEntityTicking(at)) {
            job.putInt("Gone", job.getInt("Gone") + 1);
            if (job.getInt("Gone") > 20) { // dead: the captain wanted them walking
                ClanDeeds.of(player).remove(JOB);
                sendOfficersHome(player);
                player.sendSystemMessage(Component.translatable("clan.noirm.arrest.dead").withStyle(ChatFormatting.GRAY));
            }
        }
    }

    private static int station(ServerPlayer player) {
        ClanGrounds.Grounds g = ClanGrounds.of(player.serverLevel()).with("station", player.blockPosition(), 600);
        return g == null ? 0 : (int) Math.round(Math.sqrt(g.spot("station").distSqr(player.blockPosition())));
    }

    private static String arrow(ServerPlayer player) {
        ClanGrounds.Grounds g = ClanGrounds.of(player.serverLevel()).with("station", player.blockPosition(), 600);
        if (g == null) {
            return "";
        }
        BlockPos s = g.spot("station");
        float turn = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(s.getZ() - player.getZ(), s.getX() - player.getX())) - 90 - player.getYRot());
        int i = Math.floorMod(Math.round(turn / 45f), 8);
        return "↑↗→↘↓↙←↖".substring(i, i + 1);
    }

    // ================================================================ the rope

    public static boolean isTied(LivingEntity one) {
        return one.getPersistentData().hasUUID(TIED);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void ropeUsed(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof SparringNinja n) || !event.getEntity().getItemInHand(event.getHand()).is(ClanRegistry.ARREST_ROPE.get()) || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player) {
            tie(player, n);
        }
    }

    /** Ties {@code n}'s hands; only somebody who has given up lets that happen. */
    public static boolean tie(ServerPlayer player, SparringNinja n) {
        if (isTied(n)) {
            free(n, false); // changed your mind
            return false;
        }
        if (!n.isYielded() || !player.getUUID().equals(n.yieldedTo())) {
            player.displayClientMessage(Component.translatable("clan.noirm.arrest.standing", n.getDisplayName()).withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        n.recoverFromYield();
        n.stopFighting();
        n.getPersistentData().putUUID(TIED, player.getUUID());
        n.clearRestriction();
        n.setLeashedTo(player, true);
        player.level().playSound(null, n.blockPosition(), SoundEvents.LEASH_KNOT_PLACE, SoundSource.PLAYERS, 1f, 0.7f);
        player.level().playSound(null, n.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 1f, 0.6f);
        player.displayClientMessage(Component.translatable("clan.noirm.arrest.tied", n.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    /** The rope is off: they run, or turn on whoever held it. */
    private static void free(SparringNinja n, boolean angry) {
        UUID by = n.getPersistentData().getUUID(TIED);
        n.getPersistentData().remove(TIED);
        n.dropLeash(true, false);
        if (angry && n.level().getPlayerByUUID(by) instanceof ServerPlayer player) {
            n.setTarget(player);
            player.sendSystemMessage(Component.translatable("clan.noirm.arrest.slipped", n.getDisplayName()).withStyle(ChatFormatting.RED));
        }
    }

    /** Leading someone past the station's door: the desk takes them from there. */
    private static void deliver(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        List<SparringNinja> tied = level.getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(16),
                n -> isTied(n) && player.getUUID().equals(n.getPersistentData().getUUID(TIED)));
        for (SparringNinja n : tied) {
            if (n.getLeashHolder() != player) {
                free(n, true);
                continue;
            }
            n.getNavigation().moveTo(player, 1.15);
            ClanGrounds.Grounds g = ClanGrounds.of(level).with("station", n.blockPosition(), 7);
            if (g != null && !g.gone()) {
                handOver(player, n, g);
            }
        }
    }

    public static void handOver(ServerPlayer player, SparringNinja n, ClanGrounds.Grounds g) {
        ServerLevel level = player.serverLevel();
        CompoundTag deeds = ClanDeeds.of(player);
        CompoundTag job = deeds.getCompound(JOB);
        boolean listed = deeds.contains(JOB) && job.hasUUID("Body") && job.getUUID("Body").equals(n.getUUID());
        int pay = listed ? job.getInt("Pay") : OTHERS;
        n.getPersistentData().remove(TIED);
        n.dropLeash(true, false);
        n.getPersistentData().putBoolean("NoirmInmate", true);
        BlockPos cell = g.spot("cell1") != null ? g.spot("cell1") : g.spot("station");
        n.teleportTo(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5);
        n.makeResident(cell, 1);
        n.getPersistentData().putLong(OFFICER, level.getGameTime() + 24000);
        Ryo.give(player, pay);
        level.playSound(null, cell, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1f, 0.7f);
        level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 0.8f);
        player.sendSystemMessage(Component.translatable("clan.noirm.arrest.paid", n.getDisplayName(), Ryo.text(pay)).withStyle(ChatFormatting.GOLD));
        Standing.of(level).add(player, g.centre, STANDING, null);
        if (listed) {
            deeds.remove(JOB);
            sendOfficersHome(player);
            int done = ClanDeeds.add(player, "Arrests", 1);
            Heart.warm(player, 2f, "arrest");
            if (uchiha(player) && (done == BADGE || done == LEADS)) {
                player.sendSystemMessage(Component.translatable(done == BADGE ? "clan.noirm.arrest.badge" : "clan.noirm.arrest.leads").withStyle(ChatFormatting.RED));
                level.playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7f, 1f);
            }
        }
    }

    // (officers and inmates don't stay in the world for ever)
    @SubscribeEvent
    public static void officerTick(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent event) {
        if (event.getEntity() instanceof SparringNinja n && n.tickCount % 100 == 7 && !n.level().isClientSide()
                && n.getPersistentData().contains(OFFICER) && n.level().getGameTime() > n.getPersistentData().getLong(OFFICER)) {
            n.discard();
        }
    }

    // ================================================================ your turn in the cell

    /** {@code player} went down in a village that has crimes against them, with its guards around: the cell instead of the grave. */
    public static boolean seized(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BuiltVillages.Entry village = BuiltVillages.of(level).at(player.blockPosition());
        if (village == null || Standing.of(level).crimes(player.getUUID(), village) <= 0 || !(player.getLastHurtByMob() instanceof SparringNinja guard) || !guard.isResident()) {
            return false;
        }
        ClanGrounds.Grounds g = ClanGrounds.of(level).with("cell0", player.blockPosition(), 400);
        return g != null && !g.gone() && jail(player, g);
    }

    /** Locks {@code player} up for the night. */
    public static boolean jail(ServerPlayer player, ClanGrounds.Grounds g) {
        BlockPos cell = g.spot("cell0");
        if (cell == null) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        Downed.revive(player, Component.translatable("clan.noirm.jail.wake"));
        player.setHealth(Math.max(player.getHealth(), player.getMaxHealth() * Downed.REVIVE_HEALTH));
        for (SparringNinja n : level.getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(48), n -> n.getTarget() == player)) {
            n.setTarget(null);
            n.setLastHurtByMob(null);
        }
        player.stopRiding();
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0, false, false));
        player.teleportTo(level, cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5, player.getYRot(), 0);
        door(level, cell, false);
        level.playSound(null, cell, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.2f, 0.6f);
        CompoundTag jail = new CompoundTag();
        jail.putLong("Cell", cell.asLong());
        jail.putLong("Until", level.getGameTime() + LONGEST_NIGHT);
        jail.putLong("Day", level.getDayTime() / 24000L);
        jail.putLong("Centre", g.centre.asLong());
        ClanDeeds.of(player).put(JAIL, jail);
        player.sendSystemMessage(Component.translatable("clan.noirm.jail.sentence").withStyle(ChatFormatting.GRAY));
        return true;
    }

    public static boolean jailed(ServerPlayer player) {
        return ClanDeeds.of(player).contains(JAIL);
    }

    private static void serve(ServerPlayer player, CompoundTag jail) {
        ServerLevel level = player.serverLevel();
        BlockPos cell = BlockPos.of(jail.getLong("Cell"));
        long now = level.getGameTime();
        double away = Math.sqrt(cell.distSqr(player.blockPosition()));
        boolean dawn = level.getDayTime() / 24000L > jail.getLong("Day") && level.isDay();
        if (away > 5) { // out, and not by the door
            ClanDeeds.of(player).remove(JAIL);
            Standing.crime(player, BlockPos.of(jail.getLong("Centre")), -12, "standing.noirm.broke_out");
            level.playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2f, 1.4f);
            player.sendSystemMessage(Component.translatable("clan.noirm.jail.broke_out").withStyle(ChatFormatting.RED));
            for (SparringNinja n : level.getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(40), n -> n.isResident() && !n.getPersistentData().getBoolean("NoirmInmate"))) {
                n.setTarget(player);
            }
        } else if (dawn || now > jail.getLong("Until")) {
            ClanDeeds.of(player).remove(JAIL);
            Standing standing = Standing.of(level);
            BuiltVillages.Entry village = BuiltVillages.of(level).at(BlockPos.of(jail.getLong("Centre")));
            standing.setCrimes(player.getUUID(), village, 0);
            if (village != null) {
                standing.set(player.getUUID(), village, Math.max(Standing.SHUT + 5, standing.get(player.getUUID(), village)));
            }
            door(level, cell, true);
            player.sendSystemMessage(Component.translatable("clan.noirm.jail.free").withStyle(ChatFormatting.GOLD));
        }
    }

    /** The mat in the cell: sleep, and the night is over (alone in the world; with others you wait it out). */
    @SubscribeEvent
    public static void cellMat(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getHand() == InteractionHand.MAIN_HAND && player.level().getBlockState(event.getPos()).is(net.minecraft.world.level.block.Blocks.BROWN_CARPET)
                && jailed(player) && player.server.getPlayerCount() <= 1) {
            ServerLevel level = player.serverLevel();
            long day = level.getDayTime() / 24000L;
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, false));
            level.setDayTime((day + 1) * 24000L);
            player.sendSystemMessage(Component.translatable("clan.noirm.jail.slept").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /** Opens or shuts the iron door in the bars nearest {@code cell}. */
    private static void door(ServerLevel level, BlockPos cell, boolean open) {
        for (BlockPos p : BlockPos.betweenClosed(cell.offset(-4, 0, -4), cell.offset(4, 0, 4))) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof DoorBlock door && s.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER && p.distSqr(cell) < 13) {
                door.setOpen(null, level, s, p.immutable(), open);
            }
        }
    }
}
