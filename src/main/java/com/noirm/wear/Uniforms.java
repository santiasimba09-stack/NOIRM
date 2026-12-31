package com.noirm.wear;

import com.noirm.Noirm;
import com.noirm.combat.CombatEffects;
import com.noirm.combat.CombatStates;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import com.noirm.gear.NoirmGear;
import com.noirm.rinnegan.VillageAwe;
import com.noirm.world.village.VillagePalette;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;

/**
 * What people read in your clothes. In a village: another village's colours make the guards draw (and watch; draw too, and it is a fight),
 * a rogue's or a dawn cloak empties the space round you and starts the whispers, a Kage's robe makes people bow. Out there, whoever wears the
 * same colours as you takes you for one of theirs until they stand close.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Uniforms {
    public enum Sign { NONE, VILLAGE, ANBU, ROGUE, DAWN, KAGE }

    /** What somebody's clothes say, and of which village ({@code null}: none in particular). */
    public record Colours(Sign sign, VillagePalette village) {
        static final Colours PLAIN = new Colours(Sign.NONE, null);
    }

    /** How far the guards make out a vest, how long they stand with it drawn after they lost sight of it (ticks). */
    private static final double GUARDS = 16, STARES = 90;
    /** Your own weapon out this near to a guard who has drawn: they come. */
    private static final double TOO_NEAR = 9;
    private static final double CROWD = 10;
    /** The same people don't bow or whisper again before this (ticks). */
    private static final int AGAIN = 2400;
    /** Your own see through a disguise this near, or this near behind a mask. */
    public static final double KNOWN = 9, KNOWN_MASKED = 4;

    /** When a guard puts the weapon away again; when somebody last bowed or whispered; who stands bent now. */
    private static final Map<LivingEntity, Long> DRAWN = com.noirm.data.BodyMaps.weak(), DID = com.noirm.data.BodyMaps.weak(), BENT = com.noirm.data.BodyMaps.weak();
    private static final Map<LivingEntity, Long> TOLD = com.noirm.data.BodyMaps.weak();

    private Uniforms() {}

    private static Map<Item, Colours> signs;

    private static Map<Item, Colours> signs() {
        if (signs == null) {
            Map<Item, Colours> s = new java.util.HashMap<>();
            for (VillagePalette p : VillagePalette.values()) {
                Item vest = com.noirm.gear.ClanOutfits.villageVest(p), band = com.noirm.gear.ClanOutfits.villageHeadband(p);
                s.putIfAbsent(vest, new Colours(Sign.VILLAGE, p));
                if (band != null) {
                    s.put(band, new Colours(Sign.VILLAGE, p));
                }
                s.put(com.noirm.gear.ClanOutfits.kageHat(p), new Colours(Sign.KAGE, p));
            }
            for (Item i : List.of(NoirmGear.KAGE_ROBE.get(), NoirmGear.KAGE_CAPE.get())) {
                s.put(i, new Colours(Sign.KAGE, null));
            }
            for (Item i : List.of(NoirmGear.ANBU_ARMOR.get(), NoirmGear.ANBU_UNIFORM.get())) {
                s.put(i, new Colours(Sign.ANBU, null));
            }
            for (String id : List.of("rogue_cloak", "rogue_cape", "forehead_protector_slashed")) {
                s.put(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(Noirm.id(id)), new Colours(Sign.ROGUE, null));
            }
            s.put(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(Noirm.id("cloud_cloak")), new Colours(Sign.DAWN, null));
            signs = s;
        }
        return signs;
    }

    /** What {@code who}'s clothes say: the loudest of them. */
    public static Colours of(LivingEntity who) {
        Colours out = Colours.PLAIN;
        WardrobeData data = who instanceof Player player ? Wearables.of(player) : null;
        for (ItemStack stack : Wearables.all(who)) {
            Colours one = signs().get(stack.getItem());
            WearSlot at = one == null ? null : Wearables.place(stack);
            if (one != null && (data == null || at == null || !data.hidden(at)) && one.sign().compareTo(out.sign()) > 0) {
                out = one;
            } else if (one != null && one.sign() == out.sign() && out.village() == null) {
                out = one; // a robe says Kage, the hat says of what
            }
        }
        return out;
    }

    /** Does {@code who} take {@code other} for one of their own from where they stand? A drawn weapon gives you away. */
    public static boolean fooled(LivingEntity who, LivingEntity other) {
        Colours theirs = of(other);
        if (theirs.sign() == Sign.NONE || theirs.sign() == Sign.KAGE || who.getLastHurtByMob() == other) {
            return false;
        }
        var state = CombatStates.getIfPresent(other);
        double known = Wearables.masked(other) ? KNOWN_MASKED : KNOWN;
        return (state == null || !state.isCombatMode()) && who.distanceToSqr(other) > known * known && theirs.equals(of(who));
    }

    @SubscribeEvent
    public static void uniformFools(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof SparringNinja ninja && event.getNewTarget() instanceof ServerPlayer player && ninja.getTarget() != player
                && !player.getUUID().equals(ninja.leaderId()) && fooled(ninja, player)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------ in a village

    @SubscribeEvent
    public static void uniformTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 3 || player.isSpectator() || player.isInvisible()) {
            return;
        }
        Colours colours = of(player);
        if (colours.sign() == Sign.NONE) {
            return;
        }
        VillageAwe.Village village = VillageAwe.at(player.serverLevel(), player.blockPosition());
        if (village != null) {
            read(player, colours, village.palette());
        }
    }

    /** The people round {@code player} read their clothes, in a village of this palette. */
    public static void read(ServerPlayer player, Colours colours, VillagePalette here) {
        ServerLevel level = player.serverLevel();
        switch (colours.sign()) {
            case VILLAGE -> {
                if (colours.village() != here) {
                    guards(level, player, colours);
                }
            }
            case KAGE -> bow(level, player, here);
            case DAWN, ROGUE, ANBU -> whisper(level, player, colours.sign());
            default -> { }
        }
    }

    private static void guards(ServerLevel level, ServerPlayer player, Colours colours) {
        long now = level.getGameTime();
        var state = CombatStates.getIfPresent(player);
        boolean armed = state != null && state.isCombatMode() && !player.isCreative();
        for (SparringNinja guard : level.getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(GUARDS, 6, GUARDS),
                n -> n.isResident() && n.isAlive() && !n.isYielded() && n.getTarget() == null && !n.isNoAi() && n.hasLineOfSight(player))) {
            Long until = DRAWN.put(guard, now + (long) STARES);
            guard.setAggressive(true);
            guard.getNavigation().stop();
            guard.getLookControl().setLookAt(player, 40, 40);
            if (now - TOLD.getOrDefault(player, -99999L) > AGAIN) {
                TOLD.put(player, now);
                says(player, guard, Component.translatable("uniform.noirm.guard." + level.random.nextInt(3), Component.translatable("village.noirm.colours." + colours.village().name().toLowerCase(java.util.Locale.ROOT))));
            }
            if (armed && until != null && until > now && guard.distanceTo(player) < TOO_NEAR) { // they gave you a moment
                guard.setTarget(player);
            }
        }
    }

    private static void bow(ServerLevel level, ServerPlayer player, VillagePalette here) {
        boolean said = false;
        for (Mob one : crowd(level, player)) {
            if (one instanceof SparringNinja ninja) {
                CombatEffects.play(ninja, Noirm.id("rinne_bow"), 40);
            } else {
                one.setPose(Pose.CROUCHING);
                BENT.put(one, level.getGameTime() + 34);
                if (!said && one instanceof VillageMerchant villager) {
                    villager.say(Component.translatable("uniform.noirm.kage." + level.random.nextInt(3), Component.translatable(here.kageTitle)), 60);
                    said = true;
                }
            }
        }
    }

    private static void whisper(ServerLevel level, ServerPlayer player, Sign sign) {
        int said = 0;
        for (Mob one : crowd(level, player)) {
            if (one instanceof VillageMerchant villager) {
                if (said++ < 2) {
                    villager.say(Component.translatable("uniform.noirm." + sign.name().toLowerCase(java.util.Locale.ROOT) + "." + level.random.nextInt(4)).withStyle(ChatFormatting.ITALIC), 70);
                }
                Vec3 away = sign == Sign.ANBU || villager.distanceTo(player) > 6 ? null : DefaultRandomPos.getPosAway(villager, 8, 3, player.position());
                if (away != null) {
                    villager.getNavigation().moveTo(away.x, away.y, away.z, 0.6);
                }
            }
        }
    }

    /** Who stands round {@code player}, sees them and hasn't done this lately; from now on they have. */
    private static List<Mob> crowd(ServerLevel level, ServerPlayer player) {
        long now = level.getGameTime();
        List<Mob> out = level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(CROWD, 4, CROWD), m -> (m instanceof VillageMerchant v && v.getTradingPlayer() == null
                || m instanceof SparringNinja n && n.isResident() && !n.isYielded() && n.getTarget() == null) && m.isAlive() && !m.isSleeping() && !m.isPassenger()
                && now - DID.getOrDefault(m, -99999L) > AGAIN && m.hasLineOfSight(player));
        for (Mob one : out) {
            DID.put(one, now);
            one.getNavigation().stop();
            one.getLookControl().setLookAt(player, 60, 40);
            Vec3 to = player.position().subtract(one.position());
            one.setYBodyRot((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f);
        }
        return out;
    }

    static void says(ServerPlayer player, LivingEntity who, Component what) {
        player.sendSystemMessage(Component.translatable("villager.noirm.says", who.getDisplayName(), what).withStyle(ChatFormatting.GRAY));
    }

    /** Weapons go back, backs straighten. */
    @SubscribeEvent
    public static void uniformCalm(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.getGameTime() % 10 != 4) {
            return;
        }
        long now = level.getGameTime();
        for (var e : List.copyOf(DRAWN.entrySet())) {
            if (e.getKey().level() == level && e.getValue() < now) {
                if (e.getKey() instanceof Mob guard && guard.getTarget() == null) {
                    guard.setAggressive(false);
                }
                DRAWN.remove(e.getKey());
            }
        }
        for (var e : List.copyOf(BENT.entrySet())) {
            if (e.getKey().level() == level && e.getValue() < now) {
                if (e.getKey().getPose() == Pose.CROUCHING) {
                    e.getKey().setPose(Pose.STANDING);
                }
                BENT.remove(e.getKey());
            }
        }
    }
}
