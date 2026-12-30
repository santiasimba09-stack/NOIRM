package com.noirm.living.origin;

import com.noirm.Noirm;
import com.noirm.creator.CreatorData;
import com.noirm.data.BodyMaps;
import com.noirm.living.LivingData;
import com.noirm.network.NoirmNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.Map;

/**
 * Where a new character wakes up, made ready while they are still in the creator. The land there used to be made on the
 * spot when the creator closed, with the whole game waiting for it (4 to 7 seconds). Now the place is chosen as soon as the
 * origin is known, its land is made in the background, and the move waits for it (seldom: the creator takes minutes).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Birthplace {
    private static final TicketType<ChunkPos> TICKET = TicketType.create("noirm_birthplace", Comparator.comparingLong(ChunkPos::toLong));
    /** Chunks round the place that are made ready; ticks an origin must stay chosen first; the longest wait for the land, and for all of a view. */
    private static final int AROUND = 3, SETTLED = 30, PATIENCE = 1200, VIEW_PATIENCE = 400;

    private static final class Plan {
        final String origin;
        BlockPos spot;
        int ticks;
        /** The creator is closed: go as soon as the land is there. */
        boolean go;
        /** A land with great views looks for one near the spot; then the view is where they wake up. */
        java.util.concurrent.CompletableFuture<Opening.View> looking;
        Opening.View view;
        /** Only to see it again: home stays where it is. */
        boolean again;

        Plan(String origin) {
            this.origin = origin;
        }
    }

    private static final Map<Player, Plan> PLANS = BodyMaps.weak();

    private Birthplace() {}

    /** The creator is open for a newcomer: get the land of their origin ready. */
    private static void prepare(ServerPlayer player, String origin) {
        Plan plan = PLANS.get(player);
        if (plan == null || !plan.origin.equals(origin)) { // (another origin: another place)
            drop(player);
            PLANS.put(player, plan = new Plan(origin));
        }
        if (++plan.ticks == SETTLED) {
            choose(player, plan);
        }
        look(player, plan);
    }

    private static void choose(ServerPlayer player, Plan plan) {
        ServerLevel level = player.server.overworld();
        String kind = LivingData.str(LivingData.origins().get(plan.origin), "start", "village");
        plan.spot = Places.start(level, kind, level.getSharedSpawnPos(), player.getRandom());
        plan.looking = Opening.finder == null ? null : Opening.finder.find(level, plan.spot, player.getRandom().nextLong());
        if (plan.looking == null) {
            hold(level, plan);
        }
    }

    private static void hold(ServerLevel level, Plan plan) {
        ChunkPos chunk = new ChunkPos(plan.spot);
        level.getChunkSource().addRegionTicket(TICKET, chunk, AROUND, chunk);
    }

    /** The view was found (or none was): its land is the land to make. */
    private static void look(ServerPlayer player, Plan plan) {
        if (plan.looking == null || !plan.looking.isDone()) {
            return;
        }
        Opening.View view = plan.looking.isCompletedExceptionally() ? null : plan.looking.join();
        plan.looking = null;
        if (view != null) {
            plan.view = view;
            plan.spot = view.spot();
            Opening.announce(player, view);
        }
        hold(player.server.overworld(), plan);
    }

    /** Sends {@code player} to the place of {@code origin}, now or as soon as its land is there. Returns about where that is. */
    static BlockPos send(ServerPlayer player, String origin) {
        Plan plan = PLANS.get(player);
        if (plan == null || !plan.origin.equals(origin)) {
            drop(player);
            PLANS.put(player, plan = new Plan(origin));
        }
        if (plan.spot == null) {
            choose(player, plan);
        }
        plan.go = true;
        plan.ticks = 0;
        look(player, plan);
        if (ready(player.server.overworld(), plan)) {
            return arrive(player, plan);
        }
        return plan.spot;
    }

    /** Wakes {@code player} up once more, before {@code view} (Senrigan's command). */
    public static void again(ServerPlayer player, Opening.View view) {
        drop(player);
        Plan plan = new Plan("");
        plan.view = view;
        plan.spot = view.spot();
        plan.go = plan.again = true;
        PLANS.put(player, plan);
        hold(player.server.overworld(), plan);
        Opening.announce(player, view);
    }

    /** Whether {@code entity} is on the way: nothing can touch them, and they stay where they are. */
    public static boolean onTheWay(Entity entity) {
        if (!(entity instanceof ServerPlayer player)) {
            return false;
        }
        Plan plan = PLANS.get(player);
        return plan != null && plan.go;
    }

    /** Every tick of a player (from the creator's own player tick). */
    public static void tick(ServerPlayer player, CreatorData creator) {
        if (creator.mode() == CreatorData.Mode.FIRST_JOIN && !creator.origin().isEmpty() && LivingData.origins().containsKey(creator.origin())) {
            prepare(player, creator.origin());
            return;
        }
        Plan plan = PLANS.get(player);
        if (plan == null) {
            return;
        }
        if (!plan.go) {
            drop(player); // the creator closed without a new life
            return;
        }
        look(player, plan);
        if (++plan.ticks > PATIENCE || ready(player.server.overworld(), plan)) {
            arrive(player, plan);
            return;
        }
        player.setDeltaMovement(0, 0, 0);
        player.fallDistance = 0;
        if (plan.ticks % 20 == 1 && plan.view == null) {
            player.displayClientMessage(Component.translatable("living.origin.waking").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
    }

    private static boolean ready(ServerLevel level, Plan plan) {
        if (plan.looking != null || plan.view != null && plan.ticks < VIEW_PATIENCE && !plan.view.ready().getAsBoolean()) {
            return false;
        }
        BlockPos spot = plan.spot;
        int cx = spot.getX() >> 4, cz = spot.getZ() >> 4;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (level.getChunkSource().getChunkNow(cx + x, cz + z) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private static BlockPos arrive(ServerPlayer player, Plan plan) {
        ServerLevel level = player.server.overworld();
        if (plan.view != null) {
            Opening.Seen seen = Opening.settle(level, player, plan.view);
            player.teleportTo(level, seen.x(), seen.y() + 0.02, seen.z(), seen.yaw(), 0f);
            BlockPos here = BlockPos.containing(seen.x(), seen.y() + 0.1, seen.z());
            if (!plan.again) {
                player.setRespawnPosition(level.dimension(), here, seen.yaw(), true, false);
            }
            NoirmNetwork.sendToPlayer(player, seen);
            drop(player);
            return here;
        }
        BlockPos spot = Places.standing(level, plan.spot);
        player.teleportTo(level, spot.getX() + 0.5, spot.getY() + 0.1, spot.getZ() + 0.5, player.getYRot(), 0f);
        player.setRespawnPosition(level.dimension(), spot, 0f, true, false);
        drop(player);
        return spot;
    }

    private static void drop(ServerPlayer player) {
        Plan plan = PLANS.remove(player);
        if (plan != null && plan.spot != null) {
            ChunkPos chunk = new ChunkPos(plan.spot);
            player.server.overworld().getChunkSource().removeRegionTicket(TICKET, chunk, AROUND, chunk);
        }
    }

    /** Leaving while on the way: they arrive first, or they would wake up at the world's spawn. */
    @SubscribeEvent
    public static void birthplaceLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Plan plan = PLANS.get(player);
            if (plan != null && plan.go) {
                arrive(player, plan);
            }
            drop(player);
        }
    }
}
