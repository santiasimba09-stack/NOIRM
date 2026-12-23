package com.noirm.chakra;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Chakra identity in play (docs/WAVE_UNIQUE_RUNS.md, wave 5): hatred and peace move the shade, ninjas remember the
 * chakra of those they fought and say so, and a sensor feels a ninja they know come into range.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ChakraEvents {
    /** Shade moves: hatred (negative), peace (positive). */
    public static final float KILL_VILLAGER = -10f, KILL_YIELDED = -8f, CREW_DIED = -10f, MANGEKYO = -25f;
    public static final float SPARE = 5f, RECRUIT = 3f, DARK_SELF_ACCEPTED = 25f;
    /** A ninja speaks of your chakra once in this many ticks at most. */
    public static final long SPEAK_COOLDOWN = 1200L;
    /** How many players a ninja remembers. */
    public static final int NPC_KNOWS_MAX = 8;
    static final String NPC_KNOWS = "NoirmKnowsChakra", NPC_SPOKE = "NoirmChakraSpoke";

    private static final Map<Player, Set<UUID>> SENSED = new WeakHashMap<>();

    private ChakraEvents() {}

    /** Tells a player what their chakra is like (the creator's end, an older character's first login after wave 5). */
    public static void tellIdentity(Player player, ShinobiData data) {
        player.sendSystemMessage(Component.translatable("chakra.noirm.yours", ChakraIdentity.describe(data.chakraIdentity(),
                ChakraIdentity.displayColor(data))).withStyle(ChatFormatting.AQUA));
        MutableComponent natures = strengths(data);
        if (!natures.getString().isEmpty()) {
            player.sendSystemMessage(Component.translatable("chakra.noirm.yours.strengths", natures).withStyle(ChatFormatting.GRAY));
        }
    }

    /** "Fire (strong), Wind (weak)": the strengths of a player's natures. */
    public static MutableComponent strengths(ShinobiData data) {
        MutableComponent out = Component.empty();
        boolean first = true;
        for (Nature n : data.identity().natures().keySet()) {
            if (!first) {
                out.append(", ");
            }
            out.append(Component.translatable(n.translationKey())).append(" (")
                    .append(ChakraIdentity.strengthName(data.chakraIdentity().strength(n))).append(")");
            first = false;
        }
        return out;
    }

    // ---------------------------------------------------------------- the shade

    /** Hatred or peace moves a player's shade; a quality turning is announced. Returns the new shade. */
    public static float shift(Player player, ShinobiData data, float amount) {
        ChakraIdentity id = data.chakraIdentity();
        if (!id.rolled() || amount == 0f) {
            return id.shade();
        }
        int turned = id.setShade(id.shade() + amount);
        data.markDirty();
        data.markPowersDirty();
        if (turned != 0 && player != null) {
            String key = turned < 0 ? "chakra.noirm.shade.darkened" : turned == 1 ? "chakra.noirm.shade.brightened" : "chakra.noirm.shade.returned";
            player.sendSystemMessage(Component.translatable(key, Component.translatable("chakra.noirm.quality." + id.quality()))
                    .withStyle(turned < 0 ? ChatFormatting.DARK_PURPLE : ChatFormatting.AQUA));
        }
        return id.shade();
    }

    /** As {@link #shift(Player, ShinobiData, float)} for any player. */
    public static void shift(Player player, float amount) {
        if (player != null && !(player instanceof FakePlayer)) {
            ShinobiCapability.get(player).ifPresent(d -> shift(player, d, amount));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void died(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || event.isCanceled()) {
            return;
        }
        Entity killer = event.getSource().getEntity();
        if (killer instanceof Player player) {
            if (victim instanceof AbstractVillager) {
                shift(player, KILL_VILLAGER); // blood on your hands
            } else if (victim instanceof SparringNinja ninja && ninja.isYielded()) {
                shift(player, KILL_YIELDED); // a foe who had given up
            }
        }
    }

    // ---------------------------------------------------------------- the signature

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || event.isCanceled()) {
            return;
        }
        Entity source = event.getSource().getEntity();
        if (victim instanceof SparringNinja ninja && source instanceof Player player) {
            meet(player, ninja);
        } else if (victim instanceof Player player && source instanceof SparringNinja ninja) {
            meet(player, ninja);
        }
    }

    /** A player and a ninja fought: each remembers the other's chakra. */
    public static void meet(Player player, SparringNinja ninja) {
        ShinobiCapability.get(player).ifPresent(d -> d.chakraIdentity().meet(ninja.getUUID()));
        ListTag knows = ninja.getPersistentData().getList(NPC_KNOWS, Tag.TAG_STRING);
        String id = player.getUUID().toString();
        for (int i = 0; i < knows.size(); i++) {
            if (knows.getString(i).equals(id)) {
                return;
            }
        }
        knows.add(StringTag.valueOf(id));
        while (knows.size() > NPC_KNOWS_MAX) {
            knows.remove(0);
        }
        ninja.getPersistentData().put(NPC_KNOWS, knows);
    }

    /** Whether a ninja remembers this player's chakra. */
    public static boolean knows(SparringNinja ninja, Player player) {
        ListTag knows = ninja.getPersistentData().getList(NPC_KNOWS, Tag.TAG_STRING);
        String id = player.getUUID().toString();
        for (int i = 0; i < knows.size(); i++) {
            if (knows.getString(i).equals(id)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void targeted(LivingChangeTargetEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof SparringNinja ninja) || !(event.getNewTarget() instanceof ServerPlayer player)
                || ninja.level().isClientSide() || player instanceof FakePlayer) {
            return;
        }
        recognise(ninja, player);
    }

    /**
     * A ninja turns on a player: if it fought them before it names their chakra; a sensor describes a stranger's.
     * Returns the line said (null if nothing). Public for tests.
     */
    public static Component recognise(SparringNinja ninja, Player player) {
        long now = ninja.level().getGameTime();
        long last = ninja.getPersistentData().getLong(NPC_SPOKE);
        if (last > 0 && now - last < SPEAK_COOLDOWN && now >= last) {
            return null;
        }
        MutableComponent chakra = ChakraIdentity.describe(player);
        Component line;
        if (knows(ninja, player)) {
            line = Component.translatable("chakra.noirm.recognise.known", ninja.getDisplayName(), chakra);
        } else if (Perks.get(ninja, Perk.SENSOR) > 0f) {
            line = Component.translatable(com.noirm.heart.Heart.cold(player) ? "chakra.noirm.recognise.cold" : "chakra.noirm.recognise.stranger", ninja.getDisplayName(), chakra);
        } else {
            return null;
        }
        ninja.getPersistentData().putLong(NPC_SPOKE, Math.max(1L, now));
        player.sendSystemMessage(line.copy().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        return line;
    }

    // ---------------------------------------------------------------- a sensor's sense

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player instanceof FakePlayer
                || player.tickCount % 40 != 11) {
            return;
        }
        float radius = Perks.get(player, Perk.SENSOR);
        if (radius <= 0f) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> sense(player, data, radius));
    }

    /** Ninjas you know that just came into your sensing range are announced. Returns how many. Public for tests. */
    public static int sense(Player player, ShinobiData data, float radius) {
        Set<UUID> known = data.chakraIdentity().known();
        if (known.isEmpty()) {
            SENSED.remove(player);
            return 0;
        }
        Set<UUID> now = new HashSet<>();
        int told = 0;
        Set<UUID> before = SENSED.getOrDefault(player, Set.of());
        for (SparringNinja ninja : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(radius),
                n -> n.isAlive() && known.contains(n.getUUID()))) {
            now.add(ninja.getUUID());
            if (!before.contains(ninja.getUUID())) {
                player.sendSystemMessage(Component.translatable("chakra.noirm.sensed", ChakraIdentity.describe(ninja), ninja.getDisplayName())
                        .withStyle(ChatFormatting.DARK_AQUA));
                told++;
            }
        }
        SENSED.put(player, now);
        return told;
    }
}
