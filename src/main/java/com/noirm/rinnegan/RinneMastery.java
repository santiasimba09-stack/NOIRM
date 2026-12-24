package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.bounty.NinjaClass;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.training.KillXp;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * How well somebody turns the wheel (the owner: "make mastery much more important", "dependent on the enemy threat level you kill, a zombie
 * gives almost nothing and a legend such as madara gives a bunch"). Every path has five rings. Using a path teaches nearly nothing; whoever
 * falls to it teaches by how dangerous they were, and paths used together in one fight teach more than one alone. Kept in
 * {@link RinneData} in tenths of a point.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneMastery {
    /** Points at which each of the five rings is whole. */
    public static final int[] RINGS = {25, 75, 160, 300, 500};
    /** How strong a path comes out: untaught, whole, and once all seven are whole. */
    public static final float RAW = 0.7f, WHOLE = 2.2f, ALL = 1.25f;
    /** Ticks after its last use in which a path has still had a hand in it, and what each further path adds. */
    private static final int LATELY = 500;
    private static final float TOGETHER = 0.3f;
    /** The eyes' own power, among the paths used lately. */
    private static final int OWN = RinnePath.values().length;

    private static final Map<UUID, long[]> USED = new HashMap<>();

    private RinneMastery() {}

    /** 0 nothing learnt, 1 all five rings, from {@code tenths} of a point. */
    public static float grown(int tenths) {
        float points = tenths / 10f, before = 0;
        for (int i = 0; i < RINGS.length; i++) {
            if (points < RINGS[i]) {
                return (i + (points - before) / (RINGS[i] - before)) / RINGS.length;
            }
            before = RINGS[i];
        }
        return 1f;
    }

    /** What {@link #grown} looked like before there were rings: worlds from 0.57 keep what was learnt. */
    static int fromUses(int uses) {
        return tenths(uses / (uses + 40f));
    }

    /** The points (in tenths) that make {@code grown}. */
    public static int tenths(float grown) {
        float at = Mth.clamp(grown, 0f, 1f) * RINGS.length;
        int whole = Math.min(RINGS.length - 1, (int) at);
        float before = whole == 0 ? 0 : RINGS[whole - 1];
        return Mth.ceil((before + (at - whole) * (RINGS[whole] - before)) * 10);
    }

    /** Whole rings of {@code path}, 0-5. */
    public static int rings(RinneData rinne, RinnePath path) {
        return rings(Rinnegan.grown(rinne, path));
    }

    public static int rings(float grown) {
        return (int) (grown * RINGS.length + 1e-3f);
    }

    /** Has {@code body} that many rings of {@code path}? Whoever isn't a player and has the eyes knows them well enough for three. */
    public static boolean has(LivingEntity body, RinnePath path, int rings) {
        if (!(body instanceof Player player)) {
            return rings <= 3;
        }
        RinneData rinne = Rinnegan.data(player);
        return rinne != null && rings(rinne, path) >= rings;
    }

    /** All seven are whole. */
    public static boolean all(RinneData rinne) {
        for (RinnePath path : RinnePath.values()) {
            if (rings(rinne, path) < RINGS.length) {
                return false;
            }
        }
        return true;
    }

    public static boolean all(LivingEntity body) {
        RinneData rinne = body instanceof Player player ? Rinnegan.data(player) : null;
        return rinne != null && all(rinne);
    }

    /** How strong a path that far grown comes out. */
    public static float strength(float grown) {
        return Mth.lerp((float) Math.pow(grown, 1.15), RAW, WHOLE);
    }

    // ---------------------------------------------------------------- learning

    /** A power of {@code path} was used just now. */
    static void used(ServerPlayer player, RinnePath path) {
        USED.computeIfAbsent(player.getUUID(), id -> new long[OWN + 1])[path.ordinal()] = player.level().getGameTime();
        RinneData rinne = Rinnegan.data(player);
        if (rinne != null) {
            rinne.note("Shown." + path.key(), Math.min(60, rinne.note("Shown." + path.key()) + 1)); // people talk
        }
    }

    /** Has {@code player} turned that path within so many ticks? */
    static boolean lately(ServerPlayer player, RinnePath path, int ticks) {
        long[] used = USED.get(player.getUUID());
        return used != null && used[path.ordinal()] > 0 && player.level().getGameTime() - used[path.ordinal()] <= ticks;
    }

    static void usedOwn(ServerPlayer player) {
        USED.computeIfAbsent(player.getUUID(), id -> new long[OWN + 1])[OWN] = player.level().getGameTime();
    }

    /** Points for beating {@code foe}: a zombie nearly nothing, somebody of the A class two rings' worth of a beginner's, a legend a great deal. */
    public static float worth(LivingEntity foe) {
        if (foe instanceof com.noirm.entity.TailedBeast) {
            return 220f;
        }
        if (KillXp.isNinja(foe) || foe instanceof Player) {
            return 0.16f * (float) Math.pow(NinjaClass.worth(foe), 1.25);
        }
        float size = foe.getMaxHealth() / 20f;
        return 0.3f * (float) Math.pow(size, 1.5) * (foe.canChangeDimensions() ? 1f : 6f);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void fell(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide() || dead.getServer() == null || event.getSource().getEntity() == null || dead.getPersistentData().getBoolean(WheelDead.NOBODY)) {
            return;
        }
        ServerPlayer player = dead.getServer().getPlayerList().getPlayer(Kin.head(event.getSource().getEntity()));
        if (player != null) {
            beaten(player, dead);
        }
    }

    private static final String TAUGHT = "noirm_rinne_taught";

    /** {@code foe} fell, or gave up: every path that had a hand in it learns. Returns the points each got. */
    public static float beaten(ServerPlayer player, LivingEntity foe) {
        long[] used = USED.get(player.getUUID());
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (used == null || data == null || !data.eyes().rinne().has() || foe == player || Crew.sameSide(player, foe) || foe.getPersistentData().getBoolean(TAUGHT)) {
            return 0f;
        }
        long now = player.level().getGameTime();
        List<Integer> hands = new ArrayList<>();
        for (int i = 0; i <= OWN; i++) {
            if (used[i] > 0 && now - used[i] <= LATELY) {
                hands.add(i);
            }
        }
        if (hands.isEmpty()) {
            return 0f;
        }
        foe.getPersistentData().putBoolean(TAUGHT, true);
        if (Rinnegan.isOpen(foe)) {
            data.eyes().rinne().did(RinneDeed.EYES, 1);
        }
        float each = worth(foe) * (1f + TOGETHER * (hands.size() - 1)) / hands.size();
        RinneData rinne = data.eyes().rinne();
        for (int i : hands) {
            if (i == OWN) {
                rinne.useOwn(Math.max(1, Math.round(each * 10)));
            } else {
                learn(player, rinne, RinnePath.byId(i), Math.max(1, Math.round(each * 10)));
            }
        }
        Rinnegan.changed(player, data);
        return each;
    }

    /** {@code tenths} of a point more; a ring that closes is heard and told. */
    static void learn(ServerPlayer player, RinneData rinne, RinnePath path, int tenths) {
        int before = rings(rinne, path);
        boolean all = all(rinne);
        rinne.use(path, tenths);
        int now = rings(rinne, path);
        if (now <= before) {
            return;
        }
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.ring", Component.translatable("path.noirm." + path.key()).withStyle(s -> s.withColor(path.color())), now,
                Component.translatable("path.noirm." + path.key() + ".ring" + now)).withStyle(ChatFormatting.GRAY));
        Rinnegan.ripple(player.serverLevel(), player.getEyePosition(), 0.3f, 6f + 3f * now, 26, 0.9f, 0.7f, path.color(), 0);
        for (int i = 0; i < now; i++) {
            RinneClock.later(player.serverLevel(), 1 + i * 6, () -> player.level().playSound(null, player.blockPosition(), NoirmSounds.RINNE_BOWL.get(), SoundSource.PLAYERS, 0.8f, path.tone() + 0.35f));
        }
        if (!all && all(rinne)) {
            player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.all_rings").withStyle(ChatFormatting.LIGHT_PURPLE));
            Rinnegan.ripple(player.serverLevel(), player.getEyePosition(), 0.5f, 90f, 60, 1.2f, 4f, 0xE8E0FF, RinnePackets.Ripple.COLOUR);
        }
    }

    /** Exactly so well known: one path, or all of them and the eyes' own powers too. */
    public static void set(ServerPlayer player, ShinobiData data, float grown, RinnePath only) {
        for (RinnePath path : RinnePath.values()) {
            if (only == null || only == path) {
                data.eyes().rinne().learnt(path, tenths(grown));
            }
        }
        if (only == null) {
            data.eyes().rinne().learntOwn(tenths(grown));
        }
        Rinnegan.changed(player, data);
    }

    static void forget(ServerPlayer player) {
        USED.remove(player.getUUID());
    }
}
