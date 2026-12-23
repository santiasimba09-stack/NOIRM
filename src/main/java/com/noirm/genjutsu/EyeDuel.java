package com.noirm.genjutsu;

import com.noirm.Noirm;
import com.noirm.bounty.NinjaClass;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.network.NoirmNetwork;
import com.noirm.sound.NoirmSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;

/**
 * Two open Sharingan meet (docs/WAVE_BOTH_EYES.md): neither can look away. Rings close on the foe's iris and you answer
 * each one as it lands; the stronger eyes and mind start ahead. The loser falls into the winner's scene. A ninja of class
 * A or above has practised far longer than you: some of its rings are lies that must be left alone, and it may let you
 * believe you have won.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class EyeDuel {
    public static final int BEATS = 6, ELITE_BEATS = 9;
    /** The first ring lands this many ticks in; then one about every so often. */
    static final int LEAD = 24, STEP = 13;
    /** How far off still counts, in milliseconds, at an even match. */
    public static final int WINDOW = 150;
    /** How much a class above B believes in letting you win first. */
    static final float FALSE_WIN = 0.45f;
    /** What an even match needs: this share of the beats. */
    static final float NEEDED = 0.55f;
    /** After a duel these two can't start another for a while. */
    static final int REST = 200;
    static final int CAUGHT = 120;
    /** The beat index that means "I looked away", and how long it is still possible (with a little room for the way here). */
    public static final int EYES_AWAY = 255, REFUSE = 18;

    private static final class Bout {
        final Mob foe;
        final boolean mine;
        final ResourceLocation jutsu;
        int[] beats;
        boolean[] answered;
        int lies;
        int hits;
        float edge;
        int window;
        long start;
        boolean second;

        Bout(Mob foe, boolean mine, ResourceLocation jutsu) {
            this.foe = foe;
            this.mine = mine;
            this.jutsu = jutsu;
        }
    }

    private static final Map<ServerPlayer, Bout> BOUTS = BodyMaps.weak();
    private static final Map<ServerPlayer, Long> READY = BodyMaps.weak();

    private EyeDuel() {}

    public static boolean isDuelling(LivingEntity entity) {
        return !BOUTS.isEmpty() && (entity instanceof ServerPlayer && BOUTS.containsKey(entity) || BOUTS.values().stream().anyMatch(b -> b.foe == entity));
    }

    /** Would these two lock eyes instead of one simply catching the other? */
    public static boolean would(LivingEntity caster, LivingEntity target) {
        ServerPlayer player = caster instanceof ServerPlayer p ? p : target instanceof ServerPlayer p ? p : null;
        LivingEntity other = player == caster ? target : caster;
        return player != null && other instanceof Mob && Sharingan.activeStage(player) >= 2 && Sharingan.activeStage(other) >= 2 && !isDuelling(player) && !isDuelling(other)
                && READY.getOrDefault(player, 0L) <= player.level().getGameTime() && !GenjutsuMinds.inScene(player);
    }

    /** {@code caster} and {@code target} lock eyes; one of them is a player. */
    public static void begin(LivingEntity caster, LivingEntity target, ResourceLocation jutsu) {
        ServerPlayer player = caster instanceof ServerPlayer p ? p : (ServerPlayer) target;
        Bout bout = new Bout((Mob) (player == caster ? target : caster), player == caster, jutsu);
        BOUTS.put(player, bout);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), NoirmSounds.EYE_MANGEKYO.get(), SoundSource.PLAYERS, 0.8f, 0.8f);
        lay(player, bout);
    }

    /** A ninja of class A or above. */
    public static boolean elite(LivingEntity foe) {
        return foe instanceof SparringNinja ninja && NinjaClass.of(ninja).ordinal() >= NinjaClass.A.ordinal();
    }

    private static void lay(ServerPlayer player, Bout bout) {
        RandomSource random = player.getRandom();
        boolean elite = elite(bout.foe);
        // your eyes and mind over theirs: above 1 you start ahead and the window opens wider
        float even = GazePower.ratio(player, bout.foe) / Math.max(0.15f, GazePower.ratio(bout.foe, player));
        bout.edge = Mth.clamp((float) Math.log(Math.max(0.05f, even)) * 0.18f, -0.3f, 0.3f);
        bout.window = Math.round(WINDOW * Mth.clamp(1f + bout.edge, 0.65f, 1.35f) * (elite ? 0.85f : 1f));
        bout.beats = new int[elite ? ELITE_BEATS : BEATS];
        bout.answered = new boolean[bout.beats.length];
        bout.hits = 0;
        bout.lies = 0;
        int at = LEAD;
        for (int i = 0; i < bout.beats.length; i++) {
            bout.beats[i] = at;
            at += Math.max(6, STEP - i / 2 + random.nextInt(5) - 2 - (elite ? 2 : 0));
            if (elite && i > 0 && random.nextFloat() < 0.3f) {
                bout.lies |= 1 << i;
            }
        }
        bout.start = player.level().getGameTime();
        int hold = at + 20;
        CombatSystem.stun(player, hold);
        CombatSystem.stun(bout.foe, hold);
        bout.foe.getNavigation().stop();
        int look = bout.foe instanceof SparringNinja ninja && ninja.mangekyoLook() != 0 ? ninja.mangekyoLook() : -Sharingan.activeStage(bout.foe);
        NoirmNetwork.sendToPlayer(player, new GazePackets.Duel(bout.foe.getId(), look, bout.beats, bout.lies, bout.window, bout.edge, bout.second));
    }

    /** The player answered beat {@code index} (public for tests). */
    public static void beat(ServerPlayer player, int index, int off) {
        Bout bout = BOUTS.get(player);
        if (bout != null && index == EYES_AWAY && !bout.second && player.level().getGameTime() - bout.start <= REFUSE) {
            BOUTS.remove(player); // looked away in time: nobody is caught, but these two won't meet again for a while
            READY.put(player, player.level().getGameTime() + REST);
            CombatSystem.clearStun(player);
            CombatSystem.clearStun(bout.foe);
            NoirmNetwork.sendToPlayer(player, new GazePackets.DuelOver(true));
            player.displayClientMessage(Component.translatable("message.noirm.duel.away"), true);
            return;
        }
        if (bout == null || index < 0 || index >= bout.beats.length || bout.answered[index]
                || player.level().getGameTime() - bout.start < bout.beats[index] - 20) {
            return;
        }
        bout.answered[index] = true;
        boolean pressed = off != GazePackets.Beat.PASSED && Math.abs(off) <= bout.window;
        boolean lie = (bout.lies & 1 << index) != 0;
        if (lie ? off == GazePackets.Beat.PASSED : pressed) {
            bout.hits++;
        }
    }

    /** How the bout stands: at 0 or more you win it. */
    static float score(Bout bout) {
        return bout.hits / (float) bout.beats.length + bout.edge - NEEDED;
    }

    private static void settle(ServerPlayer player, Bout bout) {
        boolean won = score(bout) >= 0;
        if (won && !bout.second && elite(bout.foe) && player.getRandom().nextFloat() < FALSE_WIN) {
            bout.second = true; // you believed that
            NoirmNetwork.sendToPlayer(player, new GazePackets.DuelOver(true));
            lay(player, bout);
            return;
        }
        BOUTS.remove(player);
        READY.put(player, player.level().getGameTime() + REST);
        NoirmNetwork.sendToPlayer(player, new GazePackets.DuelOver(won));
        CombatSystem.clearStun(player);
        CombatSystem.clearStun(bout.foe);
        LivingEntity winner = won ? player : bout.foe, loser = won ? bout.foe : player;
        float ratio = Math.max(0.6f, GazePower.ratio(winner, loser));
        int ticks = Math.round(CAUGHT * Mth.clamp(ratio, 0.7f, 2.5f));
        GenjutsuMinds.enter(winner, loser, bout.jutsu, ticks, null);
        if (won) {
            CombatSystem.stun(loser, 30);
            com.noirm.player.ShinobiCapability.get(player).ifPresent(data -> Sharingan.addXp(player, data, 25));
        }
        player.displayClientMessage(Component.translatable(won ? "message.noirm.duel.won" : "message.noirm.duel.lost", bout.foe.getDisplayName()), true);
    }

    @SubscribeEvent
    public static void duelTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || BOUTS.isEmpty()) {
            return;
        }
        for (Map.Entry<ServerPlayer, Bout> entry : List.copyOf(BOUTS.entrySet())) {
            ServerPlayer player = entry.getKey();
            Bout bout = entry.getValue();
            if (player.isRemoved() || !player.isAlive() || !bout.foe.isAlive() || bout.foe.level() != player.level()) {
                BOUTS.remove(player);
                CombatSystem.clearStun(player);
                NoirmNetwork.sendToPlayer(player, new GazePackets.DuelOver(true));
            } else if (player.level().getGameTime() - bout.start > bout.beats[bout.beats.length - 1] + 16) {
                settle(player, bout);
            }
        }
    }

    /** While the eyes are locked nobody else's blow lands on the player: the fight is in here. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void duelHurt(LivingAttackEvent event) {
        if (!BOUTS.isEmpty() && event.getSource().getEntity() != null && event.getEntity() instanceof ServerPlayer player && BOUTS.containsKey(player)) {
            event.setCanceled(true);
        }
    }
}
