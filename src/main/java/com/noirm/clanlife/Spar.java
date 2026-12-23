package com.noirm.clanlife;

import com.noirm.combat.CombatSystem;
import com.noirm.entity.SparringNinja;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** A friendly fight with someone of a village: it ends before anybody falls, nobody calls the guards, and no one holds a grudge. */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class Spar {
    /** Who falls this low has lost. */
    public static final float YOU_LOSE = 0.2f, THEY_LOSE = 0.25f;
    private static final int LONGEST = 20 * 240, FAR = 40;

    private record Match(UUID player, SparringNinja ninja, Consumer<Boolean> end, long until) {}

    private static final Map<UUID, Match> MATCHES = new HashMap<>();

    private Spar() {}

    public static boolean sparring(LivingEntity one) {
        return one instanceof ServerPlayer p ? MATCHES.containsKey(p.getUUID()) : MATCHES.values().stream().anyMatch(m -> m.ninja == one);
    }

    /** Are these two in a friendly fight with each other? */
    public static boolean between(Entity a, Entity b) {
        for (Match m : MATCHES.values()) {
            if (m.ninja == a && b != null && m.player.equals(b.getUUID()) || m.ninja == b && a != null && m.player.equals(a.getUUID())) {
                return true;
            }
        }
        return false;
    }

    /** Starts one; {@code end} hears whether the player won. False when one of them is fighting already. */
    public static boolean start(ServerPlayer player, SparringNinja ninja, Consumer<Boolean> end) {
        if (sparring(player) || sparring(ninja) || !ninja.isAlive()) {
            return false;
        }
        MATCHES.put(player.getUUID(), new Match(player.getUUID(), ninja, end, player.level().getGameTime() + LONGEST));
        ninja.setHealth(ninja.getMaxHealth());
        ninja.setTarget(player);
        CombatSystem.setCombatMode(ninja, true);
        player.sendSystemMessage(Component.translatable("clan.noirm.spar.begin", ninja.getDisplayName()).withStyle(ChatFormatting.GOLD));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1f, 1.2f);
        return true;
    }

    /** Ends {@code player}'s match (tests, commands). */
    public static void finish(ServerPlayer player, boolean won) {
        Match m = MATCHES.remove(player.getUUID());
        if (m == null) {
            return;
        }
        m.ninja.stopFighting();
        m.ninja.setLastHurtByMob(null);
        player.setLastHurtByMob(null);
        m.ninja.setHealth(Math.max(m.ninja.getHealth(), m.ninja.getMaxHealth() * 0.6f));
        player.setHealth(Math.max(player.getHealth(), player.getMaxHealth() * 0.5f));
        player.sendSystemMessage(Component.translatable(won ? "clan.noirm.spar.won" : "clan.noirm.spar.lost", m.ninja.getDisplayName()).withStyle(won ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1f, won ? 1.6f : 0.8f);
        m.end.accept(won);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void sparBlow(LivingDamageEvent event) {
        if (MATCHES.isEmpty() || event.getEntity().level().isClientSide()) {
            return;
        }
        Entity by = event.getSource().getEntity() instanceof Projectile p ? p.getOwner() : event.getSource().getEntity();
        LivingEntity hit = event.getEntity();
        Match m = null;
        for (Match each : MATCHES.values()) {
            m = each.ninja == hit || each.player.equals(hit.getUUID()) ? each : m;
        }
        if (m == null || by != null && !between(hit, by)) {
            return;
        }
        boolean player = hit instanceof ServerPlayer;
        if (hit.getHealth() - event.getAmount() > hit.getMaxHealth() * (player ? YOU_LOSE : THEY_LOSE)) {
            return;
        }
        event.setAmount(0);
        ServerPlayer who = player ? (ServerPlayer) hit : hit.getServer() == null ? null : hit.getServer().getPlayerList().getPlayer(m.player);
        if (who != null) {
            hit.getServer().tell(new net.minecraft.server.TickTask(hit.getServer().getTickCount(), () -> finish(who, !player)));
        }
    }

    @SubscribeEvent
    public static void sparTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || MATCHES.isEmpty() || event.getServer().getTickCount() % 10 != 0) {
            return;
        }
        for (Match m : new ArrayList<>(MATCHES.values())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(m.player);
            if (player == null || !player.isAlive() || !m.ninja.isAlive() || m.ninja.isRemoved()) {
                MATCHES.remove(m.player);
            } else if (player.level() != m.ninja.level() || player.distanceTo(m.ninja) > FAR || player.level().getGameTime() > m.until) {
                finish(player, false);
            } else if (m.ninja.getTarget() != player) {
                m.ninja.setTarget(player);
            }
        }
    }

    static List<SparringNinja> fighters() {
        return MATCHES.values().stream().map(Match::ninja).toList();
    }

    @SubscribeEvent
    public static void sparsStopped(ServerStoppedEvent event) {
        MATCHES.clear();
    }
}
