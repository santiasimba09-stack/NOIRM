package com.noirm.jiraiya;

import com.noirm.Noirm;
import com.noirm.master.Apprentices;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Rasengan in three stages, as minigames (wave "Jiraiya"; canon: rotation, power, shape). Hold a training aid and
 * use it: a meter appears on the action bar, its marker swinging back and forth. Use it again while the marker is
 * inside the bright window: a good beat ({@code rasengan_<stage>} for the lesson step). Miss and the aid "pops":
 * your streak resets.
 * <ol>
 *   <li><b>Rotation</b> (water balloon): a wide window in the middle, a steady swing.</li>
 *   <li><b>Power</b> (rubber ball): a narrow window at the top end, a faster swing: you have to push.</li>
 *   <li><b>Shape</b> (paper balloon, nothing inside to hold the shape): the narrowest window, and it drifts.
 *       Your shadow clones beside you hold the shape with you: each one widens the window (canon).</li>
 * </ol>
 * Every third good beat in a row counts double. Nothing here needs a packet: the meter is text.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RasenganDrill {
    /** Per stage (1..3): swing speed (radians per tick), window width (0..1 of the bar), window centre. */
    public static final float[] SPEED = {0f, 0.16f, 0.24f, 0.27f};
    public static final float[] WIDTH = {0f, 0.30f, 0.18f, 0.13f};
    public static final float[] CENTRE = {0f, 0.5f, 0.82f, 0.5f};
    /** Each helping shadow clone widens the shape window by this much (at most {@link #CLONE_MAX}). */
    public static final float CLONE_WIDEN = 0.035f;
    public static final int CLONE_MAX = 4;
    /** A session ends after this long without a press. */
    public static final int IDLE_TICKS = 20 * 8;
    public static final int BAR = 25;
    private static final DustParticleOptions CHAKRA = new DustParticleOptions(new Vector3f(0.45f, 0.75f, 1f), 0.8f);

    /** One player's drill in progress. */
    public static final class Session {
        public final int stage;
        public long started;
        public long lastPress;
        public int streak;
        public int good;
        public int missed;

        Session(int stage, long now) {
            this.stage = stage;
            this.started = now;
            this.lastPress = now;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private RasenganDrill() {}

    public static Session session(Player player) {
        return SESSIONS.get(player.getUUID());
    }

    /** Where the marker is (0..1) for a session at game time {@code now}. */
    public static float marker(Session s, long now) {
        return 0.5f + 0.5f * Mth.sin((now - s.started) * SPEED[s.stage]);
    }

    /** The window's centre: fixed for stages 1–2; it drifts slowly in stage 3. */
    public static float centre(Session s, long now) {
        if (s.stage < 3) {
            return CENTRE[s.stage];
        }
        return 0.5f + 0.28f * Mth.sin((now - s.started) * 0.045f);
    }

    public static float width(Session s, Player player) {
        float w = WIDTH[s.stage];
        if (s.stage == 3) {
            w += CLONE_WIDEN * Math.min(CLONE_MAX, Apprentices.helpingClones(player));
        }
        return w;
    }

    /** Whether the marker is in the window right now. */
    public static boolean inWindow(Session s, Player player, long now) {
        return Math.abs(marker(s, now) - centre(s, now)) <= width(s, player) / 2f;
    }

    /** The aid was used: start a session, or judge the press. Returns whether it was a good beat. */
    public static boolean press(ServerPlayer player, int stage) {
        long now = player.level().getGameTime();
        Session s = SESSIONS.get(player.getUUID());
        if (s == null || s.stage != stage) {
            SESSIONS.put(player.getUUID(), new Session(stage, now));
            player.sendSystemMessage(Component.translatable("message.noirm.rasengan_drill.start." + stage).withStyle(ChatFormatting.AQUA));
            return false;
        }
        s.lastPress = now;
        boolean good = inWindow(s, player, now);
        ServerLevel level = player.serverLevel();
        if (good) {
            s.streak++;
            s.good++;
            float amount = s.streak % 3 == 0 ? 2f : 1f;
            Apprentices.progress(player, "rasengan_" + stage, amount);
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 0.8f + 0.1f * Math.min(8, s.streak));
            level.sendParticles(CHAKRA, player.getX(), player.getY() + 1.1, player.getZ(), 6 + 2 * stage, 0.2, 0.2, 0.2, 0.02);
        } else {
            s.streak = 0;
            s.missed++;
            level.playSound(null, player.blockPosition(), stage == 1 ? SoundEvents.GENERIC_SPLASH : SoundEvents.SLIME_SQUISH_SMALL,
                    SoundSource.PLAYERS, 0.8f, 1.2f);
            level.sendParticles(stage == 1 ? ParticleTypes.SPLASH : ParticleTypes.POOF, player.getX(), player.getY() + 1.1, player.getZ(),
                    10, 0.2, 0.2, 0.2, 0.05);
        }
        return good;
    }

    /** The meter as text: the bar, the window in colour, the marker. */
    public static MutableComponent meter(Session s, Player player, long now) {
        int mark = Math.round(marker(s, now) * (BAR - 1));
        float c = centre(s, now), w = width(s, player);
        MutableComponent text = Component.translatable("message.noirm.rasengan_drill.stage." + s.stage).withStyle(ChatFormatting.GRAY)
                .append(Component.literal("  [").withStyle(ChatFormatting.DARK_GRAY));
        for (int i = 0; i < BAR; i++) {
            float at = i / (BAR - 1f);
            boolean window = Math.abs(at - c) <= w / 2f;
            if (i == mark) {
                text.append(Component.literal("◆").withStyle(window ? ChatFormatting.AQUA : ChatFormatting.WHITE));
            } else {
                text.append(Component.literal("│").withStyle(window ? ChatFormatting.DARK_AQUA : ChatFormatting.DARK_GRAY));
            }
        }
        return text.append(Component.literal("]  ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable("message.noirm.rasengan_drill.streak", s.streak).withStyle(ChatFormatting.GOLD));
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SESSIONS.isEmpty()) {
            return;
        }
        var server = event.getServer();
        SESSIONS.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Session s = entry.getValue();
            if (player == null) {
                return true;
            }
            long now = player.level().getGameTime();
            if (now - s.lastPress > IDLE_TICKS) {
                player.displayClientMessage(Component.translatable("message.noirm.rasengan_drill.rest", s.good).withStyle(ChatFormatting.GRAY), true);
                return true;
            }
            if (now % 2 == 0) {
                player.displayClientMessage(meter(s, player, now), true);
            }
            return false;
        });
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        SESSIONS.clear();
    }

    /** A training aid: the water balloon (1), the rubber ball (2) or the paper balloon (3). */
    public static class DrillItem extends Item {
        public final int stage;

        public DrillItem(Properties properties, int stage) {
            super(properties);
            this.stage = stage;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide() && player instanceof ServerPlayer sp) {
                press(sp, stage);
                player.getCooldowns().addCooldown(this, 4);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tips, TooltipFlag flag) {
            tips.add(Component.translatable("item.noirm.rasengan_aid.desc." + stage).withStyle(ChatFormatting.GRAY));
            tips.add(Component.translatable("item.noirm.rasengan_aid.how").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
