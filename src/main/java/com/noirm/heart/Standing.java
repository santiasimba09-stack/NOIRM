package com.noirm.heart;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import com.noirm.world.village.BuiltVillages;
import com.noirm.world.village.VillageResidents;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * What each village thinks of each player, from -100 (they fight you on sight) to 100, and what the player is wanted for
 * there. Crimes: hurting or killing its people, burning it with black fire. Below {@link #SHUT} the shops refuse, below
 * {@link #HOSTILE} the gates are shut to you.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Standing extends SavedData {
    private static final String NAME = "noirm_standing";
    public static final int MAX = 100, SHUT = -30, HOSTILE = -60;
    public static final int KILLED = -30, HURT = -3, BURNED = -35;
    /** It mends by this much a day when it is bad. */
    static final int MENDS = 2;

    private final Map<UUID, Map<Long, Integer>> standing = new HashMap<>();
    /** What they are wanted for, by village: crimes not paid for yet. */
    private final Map<UUID, Map<Long, Integer>> crimes = new HashMap<>();
    private final Set<UUID> outcasts = new HashSet<>();
    private long day = -1;

    public static Standing of(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(Standing::load, Standing::new, NAME);
    }

    private static long key(BuiltVillages.Entry village) {
        return village.centre().asLong();
    }

    public int get(UUID player, BuiltVillages.Entry village) {
        return village == null ? 0 : standing.getOrDefault(player, Map.of()).getOrDefault(key(village), outcasts.contains(player) ? HOSTILE - 10 : 0);
    }

    public void set(UUID player, BuiltVillages.Entry village, int value) {
        if (village != null) {
            standing.computeIfAbsent(player, k -> new HashMap<>()).put(key(village), Mth.clamp(value, -MAX, MAX));
            setDirty();
        }
    }

    /** An outcast is unwelcome in every village, also the ones not found yet. */
    public void setOutcast(UUID player, boolean outcast) {
        if (outcast ? outcasts.add(player) : outcasts.remove(player)) {
            setDirty();
        }
    }

    /** Changes it in the village at {@code pos} (nothing outside one); {@code why}: a message key, or null to say nothing. */
    public void add(ServerPlayer player, BlockPos pos, int amount, String why) {
        BuiltVillages.Entry village = BuiltVillages.of(player.serverLevel()).at(pos);
        if (village == null || amount == 0) {
            return;
        }
        int before = get(player.getUUID(), village), now = Mth.clamp(before + amount, -MAX, MAX);
        set(player.getUUID(), village, now);
        if (why != null) {
            player.sendSystemMessage(Component.translatable(why).withStyle(amount < 0 ? ChatFormatting.RED : ChatFormatting.GREEN));
        }
        if (before > HOSTILE && now <= HOSTILE) {
            player.sendSystemMessage(Component.translatable("standing.noirm.hostile").withStyle(ChatFormatting.DARK_RED));
        } else if (before > SHUT && now <= SHUT) {
            player.sendSystemMessage(Component.translatable("standing.noirm.shut").withStyle(ChatFormatting.RED));
        }
    }

    public int crimes(UUID player, BuiltVillages.Entry village) {
        return village == null ? 0 : crimes.getOrDefault(player, Map.of()).getOrDefault(key(village), 0);
    }

    public void setCrimes(UUID player, BuiltVillages.Entry village, int count) {
        if (village != null) {
            crimes.computeIfAbsent(player, k -> new HashMap<>()).put(key(village), Math.max(0, count));
            setDirty();
        }
    }

    // ---------------------------------------------------------------- questions by place

    /** What the village at the player's feet thinks of them; 0 outside one. */
    public static int here(ServerPlayer player) {
        return of(player.serverLevel()).get(player.getUUID(), BuiltVillages.of(player.serverLevel()).at(player.blockPosition()));
    }

    public static boolean shopsShut(ServerPlayer player) {
        return !player.getAbilities().instabuild && here(player) <= SHUT;
    }

    // ---------------------------------------------------------------- crimes

    /** {@code player} did something the village at {@code pos} won't forget. */
    public static void crime(ServerPlayer player, BlockPos pos, int amount, String why) {
        if (player.getAbilities().instabuild) {
            return;
        }
        Standing all = of(player.serverLevel());
        BuiltVillages.Entry village = BuiltVillages.of(player.serverLevel()).at(pos);
        if (village != null) {
            all.setCrimes(player.getUUID(), village, all.crimes(player.getUUID(), village) + 1);
            all.add(player, pos, amount, why);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void standingDeath(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getSource().getEntity() instanceof ServerPlayer player && VillageResidents.isResident(event.getEntity())
                && !fairFight(player, event.getEntity())) {
            crime(player, event.getEntity().blockPosition(), KILLED, "standing.noirm.killed");
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void standingHurt(LivingHurtEvent event) {
        if (!event.isCanceled() && event.getAmount() > 0 && event.getSource().getEntity() instanceof ServerPlayer player
                && event.getEntity() instanceof VillageMerchant victim) {
            of(player.serverLevel()).add(player, victim.blockPosition(), HURT, null);
        }
    }

    /** A guard who came for you first is no crime (an outcast has no such right). */
    private static boolean fairFight(ServerPlayer player, LivingEntity dead) {
        return com.noirm.clanlife.Spar.between(player, dead) || dead instanceof SparringNinja && player.getLastHurtByMob() == dead && here(player) > HOSTILE
                && player.tickCount - player.getLastHurtByMobTimestamp() < 400 && of(player.serverLevel()).crimes(player.getUUID(),
                BuiltVillages.of(player.serverLevel()).at(dead.blockPosition())) == 0;
    }

    /** The black fire of {@code owner} took hold in a village: they know whose it is. */
    public static void burned(ServerLevel level, UUID owner, BlockPos pos) {
        BuiltVillages.Entry village = BuiltVillages.of(level).at(pos);
        if (village != null && level.getPlayerByUUID(owner) instanceof ServerPlayer player && !player.getAbilities().instabuild) {
            Standing all = of(level);
            Long last = all.burnedAt.get(owner);
            if (last == null || level.getGameTime() - last > 6000) {
                all.burnedAt.put(owner, level.getGameTime());
                crime(player, pos, BURNED, "standing.noirm.burned");
            }
        }
    }

    private final Map<UUID, Long> burnedAt = new HashMap<>();

    // ---------------------------------------------------------------- the gates are shut

    @SubscribeEvent
    public static void standingTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 40 != 21
                || player.getAbilities().instabuild || player.isSpectator()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        Standing all = of(level);
        all.newDay(level.getDayTime() / 24000L);
        if (here(player) > HOSTILE) {
            return;
        }
        for (SparringNinja guard : level.getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(22, 10, 22),
                n -> n.isResident() && n.isAlive() && n.getTarget() == null && !n.isYielded() && !com.noirm.genjutsu.MindControl.isHeld(n))) {
            if (guard.hasLineOfSight(player)) {
                guard.setTarget(player);
            }
        }
    }

    private void newDay(long today) {
        if (today == day) {
            return;
        }
        long passed = day < 0 ? 0 : Math.max(0, today - day);
        day = today;
        setDirty();
        if (passed > 0) {
            standing.forEach((player, map) -> {
                if (!outcasts.contains(player)) {
                    map.replaceAll((village, value) -> value < 0 ? (int) Math.min(0, value + MENDS * passed) : value);
                }
            });
        }
    }

    // ---------------------------------------------------------------- saving

    public static Standing load(CompoundTag tag) {
        Standing out = new Standing();
        read(tag.getList("Standing", Tag.TAG_COMPOUND), out.standing);
        read(tag.getList("Crimes", Tag.TAG_COMPOUND), out.crimes);
        for (Tag t : tag.getList("Outcasts", Tag.TAG_COMPOUND)) {
            out.outcasts.add(((CompoundTag) t).getUUID("Player"));
        }
        out.day = tag.contains("Day") ? tag.getLong("Day") : -1;
        return out;
    }

    private static void read(ListTag list, Map<UUID, Map<Long, Integer>> into) {
        for (Tag t : list) {
            CompoundTag c = (CompoundTag) t;
            into.computeIfAbsent(c.getUUID("Player"), k -> new HashMap<>()).put(c.getLong("Village"), c.getInt("Value"));
        }
    }

    private static ListTag write(Map<UUID, Map<Long, Integer>> from) {
        ListTag list = new ListTag();
        from.forEach((player, map) -> map.forEach((village, value) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("Player", player);
            c.putLong("Village", village);
            c.putInt("Value", value);
            list.add(c);
        }));
        return list;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.put("Standing", write(standing));
        tag.put("Crimes", write(crimes));
        ListTag list = new ListTag();
        for (UUID id : outcasts) {
            CompoundTag c = new CompoundTag();
            c.putUUID("Player", id);
            list.add(c);
        }
        tag.put("Outcasts", list);
        tag.putLong("Day", day);
        return tag;
    }

    /** Is {@code entity} someone the village at their feet would arrest? */
    public static boolean wanted(Entity entity) {
        return entity instanceof ServerPlayer player && of(player.serverLevel()).crimes(player.getUUID(), BuiltVillages.of(player.serverLevel()).at(player.blockPosition())) > 0;
    }
}
