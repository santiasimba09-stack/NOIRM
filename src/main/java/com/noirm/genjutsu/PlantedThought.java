package com.noirm.genjutsu;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.config.NoirmConfig;
import com.noirm.dojutsu.MangekyoAbility;
import com.noirm.dojutsu.Sharingan;
import com.noirm.heart.Asks;
import com.noirm.jutsu.JutsuBook;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Kotoamatsukami on a player (docs/WAVE_BOTH_EYES.md): one thought that isn't theirs, for {@link #DAYS} days. All they see is
 * a single black feather falling. Nothing in the game tells them what happened; the thought explains itself away, now and
 * then another feather falls, and only when the week is over do they learn what it was, whose it was and what it made them do.
 * Kept with the player, also through death. {@code eyes.kotoamatsukamiOnPlayers} turns it off.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class PlantedThought {
    public enum Rule {
        /** They can't hurt whoever planted it. */
        MERCY,
        /** Whoever planted it, and everyone at their side, has always been a friend. */
        KINSHIP,
        /** One jutsu is gone, and there is only the feeling that there used to be four. */
        FORGET,
        /** A place they have to go back to, though they have never been there. */
        LONGING,
        /** A friend nobody else can see. */
        COMPANION;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final int DAYS = 7;
    /** Of the times a thought stops them, how many let another feather fall. */
    static final float FEATHER = 0.2f;
    /** Ticks between two pangs of longing. */
    private static final int PANG = 20 * 60 * 5;
    private static final int EXCUSES = 4;
    private static final String TAG = "NoirmPlantedThought";
    private static final String[] FRIENDS = {"Natsu", "Kaede", "Sora", "Hinano", "Makoto", "Asahi", "Mirai", "Tsubame"};

    private PlantedThought() {}

    private static CompoundTag kept(Player player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) {
            data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    /** What is planted in {@code player}, or null. */
    public static Rule rule(Player player) {
        CompoundTag tag = kept(player).getCompound(TAG);
        return tag.isEmpty() ? null : Rule.values()[Mth.clamp(tag.getInt("Rule"), 0, Rule.values().length - 1)];
    }

    /** Whose thought it is, or null. */
    public static UUID by(Player player) {
        CompoundTag tag = kept(player).getCompound(TAG);
        return tag.hasUUID("By") ? tag.getUUID("By") : null;
    }

    public static int times(Player player) {
        return kept(player).getCompound(TAG).getInt("Times");
    }

    // ================================================================ planting it

    /** {@code caster} looks at {@code victim} and picks the thought; {@code spent} runs once it is planted. */
    public static void choose(ServerPlayer caster, ServerPlayer victim, Runnable spent) {
        List<Component> options = new ArrayList<>();
        for (Rule rule : Rule.values()) {
            options.add(Component.translatable("thought.noirm.pick." + rule.key()));
        }
        options.add(Component.translatable("thought.noirm.pick.none"));
        Asks.ask(caster, Asks.Mood.DARK, Component.translatable("thought.noirm.title", victim.getDisplayName()), List.of(Component.translatable("thought.noirm.ask")), options, answer -> {
            if (answer < 0 || answer >= Rule.values().length || !victim.isAlive() || victim.hasDisconnected()) {
                return;
            }
            Rule rule = Rule.values()[answer];
            if (rule == Rule.FORGET) {
                chooseJutsu(caster, victim, spent);
            } else {
                plant(victim, caster, rule, null);
                spent.run();
            }
        });
    }

    private static void chooseJutsu(ServerPlayer caster, ServerPlayer victim, Runnable spent) {
        List<ResourceLocation> ids = forgettable(victim);
        if (ids.isEmpty()) {
            caster.displayClientMessage(Component.translatable("thought.noirm.nothing_to_forget"), true);
            return;
        }
        List<Component> options = new ArrayList<>();
        ids.forEach(id -> options.add(Sharingan.jutsuName(id)));
        options.add(Component.translatable("thought.noirm.pick.none"));
        Asks.ask(caster, Asks.Mood.DARK, Component.translatable("thought.noirm.title", victim.getDisplayName()), List.of(Component.translatable("thought.noirm.ask_jutsu")), options, answer -> {
            if (answer >= 0 && answer < ids.size() && victim.isAlive()) {
                plant(victim, caster, Rule.FORGET, ids.get(answer));
                spent.run();
            }
        });
    }

    /** What {@code victim} has ready and could forget: not what their eyes themselves give them. */
    public static List<ResourceLocation> forgettable(ServerPlayer victim) {
        List<ResourceLocation> out = new ArrayList<>();
        ShinobiCapability.get(victim).ifPresent(data -> {
            for (int i = 0; i < JutsuBook.SLOTS; i++) {
                ResourceLocation id = data.jutsu().slot(i);
                boolean eyes = false;
                for (MangekyoAbility ability : MangekyoAbility.values()) {
                    eyes |= ability.jutsu().equals(id);
                }
                if (id != null && !eyes) {
                    out.add(id);
                }
            }
        });
        return out;
    }

    /** A thought a ninja (no player) plants: something it gains from. */
    public static void plantedBy(LivingEntity ninja, ServerPlayer victim) {
        Rule[] theirs = {Rule.MERCY, Rule.LONGING, Rule.COMPANION, Rule.COMPANION};
        plant(victim, ninja, theirs[victim.getRandom().nextInt(theirs.length)], null);
    }

    public static boolean open(ServerPlayer victim) {
        return NoirmConfig.KOTO_PLAYERS.get() && rule(victim) == null;
    }

    /** Plants {@code rule} in {@code victim}; one that was there before goes without a word. */
    public static void plant(ServerPlayer victim, LivingEntity by, Rule rule, ResourceLocation jutsu) {
        if (rule(victim) != null) {
            lift(victim, false);
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("Rule", rule.ordinal());
        tag.putUUID("By", by.getUUID());
        tag.putString("Name", by.getDisplayName().getString());
        tag.putLong("Until", victim.level().getDayTime() + DAYS * 24000L);
        tag.putLong("Pos", by.blockPosition().asLong());
        tag.putInt("Seed", victim.getRandom().nextInt());
        tag.putString("Friend", FRIENDS[victim.getRandom().nextInt(FRIENDS.length)]);
        if (rule == Rule.FORGET && jutsu != null) {
            forget(victim, tag, jutsu);
        }
        kept(victim).put(TAG, tag);
        if (by instanceof Mob mob && mob.getTarget() == victim && rule != Rule.MERCY) {
            mob.setTarget(null); // it has what it came for
        }
        NoirmNetwork.sendToPlayer(victim, new GazePackets.Feather(0));
        tell(victim);
    }

    private static void forget(ServerPlayer victim, CompoundTag tag, ResourceLocation id) {
        ShinobiCapability.get(victim).ifPresent(data -> {
            JutsuBook book = data.jutsu();
            CompoundTag lost = new CompoundTag();
            lost.putString("Id", id.toString());
            lost.putInt("Xp", book.xp(id));
            lost.putBoolean("Copied", book.isCopied(id));
            for (int i = 0; i < JutsuBook.SLOTS; i++) {
                if (id.equals(book.slot(i))) {
                    lost.putInt("Slot", i);
                }
            }
            tag.put("Lost", lost);
            book.forget(id);
            data.markPowersDirty();
        });
    }

    /** The thought is gone; with {@code truth} they are told what it was. */
    public static void lift(ServerPlayer victim, boolean truth) {
        CompoundTag tag = kept(victim).getCompound(TAG);
        Rule rule = rule(victim);
        if (rule == null) {
            return;
        }
        kept(victim).remove(TAG);
        String lostName = "";
        if (tag.contains("Lost")) {
            CompoundTag lost = tag.getCompound("Lost");
            ResourceLocation id = new ResourceLocation(lost.getString("Id"));
            lostName = Sharingan.jutsuName(id).getString();
            ShinobiData data = ShinobiCapability.get(victim).orElse(null);
            if (data != null) {
                data.jutsu().learn(id, lost.getBoolean("Copied"));
                data.jutsu().addXp(id, lost.getInt("Xp"));
                int slot = lost.getInt("Slot");
                if (data.jutsu().slot(slot) == null) {
                    data.jutsu().equip(slot, id);
                } else {
                    data.jutsu().equipIfRoom(id);
                }
                data.markPowersDirty();
            }
        }
        tell(victim);
        if (truth) {
            String what = rule == Rule.FORGET ? lostName : rule == Rule.COMPANION ? tag.getString("Friend") : Integer.toString(tag.getInt("Times"));
            NoirmNetwork.sendToPlayer(victim, new GazePackets.Truth(rule.ordinal(), tag.getString("Name"), what));
            Component line = Component.translatable("thought.noirm.truth." + rule.key(), tag.getString("Name"), what);
            victim.sendSystemMessage(Component.translatable("thought.noirm.truth.log", line).withStyle(ChatFormatting.DARK_RED));
        }
    }

    /** What their own client has to act out (never shown anywhere). */
    private static void tell(ServerPlayer victim) {
        CompoundTag tag = kept(victim).getCompound(TAG);
        Rule rule = rule(victim);
        NoirmNetwork.sendToPlayer(victim, rule == null ? GazePackets.Thought.NONE
                : new GazePackets.Thought(rule.ordinal(), tag.getUUID("By"), BlockPos.of(tag.getLong("Pos")), tag.getInt("Seed"), tag.getString("Friend")));
    }

    // ================================================================ living with it

    /** Something they were about to do didn't happen, and they have a reason for it. */
    private static void excuse(ServerPlayer victim, Rule rule) {
        CompoundTag tag = kept(victim).getCompound(TAG);
        long now = victim.level().getGameTime();
        if (now - tag.getLong("Said") < 30) {
            return;
        }
        tag.putLong("Said", now);
        tag.putInt("Times", tag.getInt("Times") + 1);
        RandomSource r = victim.getRandom();
        victim.displayClientMessage(Component.translatable("thought.noirm." + rule.key() + "." + r.nextInt(EXCUSES)).withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY), true);
        if (r.nextFloat() < FEATHER) {
            NoirmNetwork.sendToPlayer(victim, new GazePackets.Feather(0));
        }
    }

    /** Would the thought in {@code attacker} keep them from hurting {@code target}? */
    public static boolean spares(Player attacker, Entity target) {
        Rule rule = rule(attacker);
        if (rule != Rule.MERCY && rule != Rule.KINSHIP) {
            return false;
        }
        UUID by = by(attacker);
        return target.getUUID().equals(by) || rule == Rule.KINSHIP && target instanceof LivingEntity one && Crew.sideOf(one).equals(by);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void thoughtStaysTheHand(LivingAttackEvent event) {
        Entity by = event.getSource().getEntity() instanceof Projectile shot ? shot.getOwner() : event.getSource().getEntity();
        if (by instanceof ServerPlayer attacker && attacker != event.getEntity() && spares(attacker, event.getEntity())) {
            event.setCanceled(true);
            excuse(attacker, rule(attacker));
        }
    }

    /** Nor do their own people raise a hand against them. */
    @SubscribeEvent
    public static void thoughtSpares(LivingChangeTargetEvent event) {
        if (event.getNewTarget() == null || !(event.getEntity() instanceof Mob mob) || !(mob.level().getPlayerByUUID(Crew.sideOf(mob)) instanceof ServerPlayer leader) || leader == event.getNewTarget()) {
            return;
        }
        if (spares(leader, event.getNewTarget())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void thoughtTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer victim) || victim.tickCount % 40 != 21) {
            return;
        }
        Rule rule = rule(victim);
        if (rule == null) {
            return;
        }
        CompoundTag tag = kept(victim).getCompound(TAG);
        if (victim.level().dimension() == net.minecraft.world.level.Level.OVERWORLD && victim.level().getDayTime() >= tag.getLong("Until")) {
            lift(victim, true);
            return;
        }
        long now = victim.level().getGameTime();
        if (rule == Rule.LONGING && now - tag.getLong("Said") > PANG && victim.level().dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            BlockPos place = BlockPos.of(tag.getLong("Pos"));
            boolean there = place.distSqr(victim.blockPosition()) < 16 * 16;
            tag.putLong("Said", now);
            if (there) {
                tag.putInt("Times", tag.getInt("Times") + 1);
            }
            victim.displayClientMessage(Component.translatable("thought.noirm.longing." + (there ? "there" : Integer.toString(victim.getRandom().nextInt(EXCUSES)))).withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY), true);
        } else if (rule == Rule.FORGET && now - tag.getLong("Said") > PANG * 2L) {
            tag.putLong("Said", now);
            victim.displayClientMessage(Component.translatable("thought.noirm.forget." + victim.getRandom().nextInt(EXCUSES)).withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY), true);
        }
    }

    @SubscribeEvent
    public static void thoughtLogsIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && rule(player) != null) {
            tell(player);
        }
    }
}
