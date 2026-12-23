package com.noirm.genjutsu;

import com.noirm.bounty.NinjaClass;
import com.noirm.clan.Nature;
import com.noirm.data.BodyMaps;
import com.noirm.dojutsu.EyeSkill;
import com.noirm.dojutsu.TomoeTree;
import com.noirm.entity.SparringNinja;
import com.noirm.world.hunt.HunterSquads;
import com.noirm.world.village.VillageAtmosphere;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * A thought put into somebody's head through their eyes (docs/WAVE_BOTH_EYES.md): let me pass, forget me, tell me the
 * truth, give me that, sleep, come along. They never know it wasn't theirs. When it doesn't take, only they turn on you; nobody else noticed.
 */
public enum Suggestion {
    PASS(1), FORGET(1), ANSWER(1), GIVE(2), SLEEP(2), COME(2);

    /** Let me pass, forget me: this long (Silver tongue doubles it). */
    static final int PASS_TICKS = 3600, FORGET_TICKS = 24000;
    /** Asleep on their feet, and walking along after you. */
    static final int SLEEP_TICKS = 300, COME_TICKS = 600;
    /** One mind gives things away once a day. */
    private static final String GAVE = "NoirmGaveDay";

    private record Thought(UUID who, long until, boolean forgets) {}

    private static final Map<Mob, Thought> THOUGHTS = BodyMaps.weak();

    private final int tomoe;

    Suggestion(int tomoe) {
        this.tomoe = tomoe;
    }

    public int tomoe() {
        return tomoe;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Can this be asked of {@code target} at all? */
    public boolean fits(Mob target) {
        return switch (this) {
            case PASS, FORGET, SLEEP, COME -> true;
            case ANSWER -> target instanceof SparringNinja || target instanceof AbstractVillager;
            case GIVE -> target instanceof AbstractVillager v && !v.getOffers().isEmpty() || target instanceof SparringNinja && !gift(target).isEmpty();
        };
    }

    /** It took: what happens. */
    void apply(ServerPlayer player, Mob target) {
        int longer = TomoeTree.has(player, EyeSkill.SILVER_TONGUE) ? 2 : 1;
        long now = target.level().getGameTime();
        switch (this) {
            case PASS -> {
                THOUGHTS.put(target, new Thought(player.getUUID(), now + (long) PASS_TICKS * longer, false));
                calm(target, player);
                say(player, target, "pass");
            }
            case FORGET -> {
                THOUGHTS.put(target, new Thought(player.getUUID(), now + (long) FORGET_TICKS * longer, true));
                calm(target, player);
                say(player, target, "forget");
            }
            case ANSWER -> answer(player, target);
            case GIVE -> give(player, target);
            case SLEEP -> {
                calm(target, player);
                ASLEEP.put(target, now + (long) SLEEP_TICKS * longer);
                say(player, target, "sleep");
            }
            case COME -> {
                MindControl.take(player, target, (long) COME_TICKS * longer, GazePower.ratio(player, target), MindControl.Order.FOLLOW);
                say(player, target, "come");
            }
        }
    }

    private static final Map<Mob, Long> ASLEEP = BodyMaps.weak();

    public static boolean isAsleep(LivingEntity entity) {
        return !ASLEEP.isEmpty() && entity instanceof Mob && ASLEEP.containsKey(entity);
    }

    /** Sleepers stand with their head down until their time is up or a blow wakes them. */
    static void sleepers() {
        ASLEEP.forEach((mob, until) -> {
            if (!mob.isAlive() || mob.isRemoved() || mob.level().getGameTime() >= until) {
                ASLEEP.remove(mob);
                return;
            }
            com.noirm.combat.CombatSystem.stun(mob, 5);
            mob.setTarget(null);
            mob.getNavigation().stop();
            mob.setXRot(55f);
            if (mob.tickCount % 24 == 0 && mob.level() instanceof ServerLevel level) {
                com.noirm.vfx.Vfx.burst(level, com.noirm.vfx.Vfx.glow(0xFF6A5A, 0x400008, 0.18f, 0.02f, 22), mob.getEyePosition().add(0, 0.35, 0), 1, 0.05, 0.01);
            }
        });
    }

    /** It didn't: the eyes were noticed, by this one alone. */
    static void noticed(ServerPlayer player, Mob target) {
        player.displayClientMessage(Component.translatable("message.noirm.gaze.noticed", target.getDisplayName()), true);
        THOUGHTS.remove(target);
        if (!player.isCreative() && !player.isSpectator()) {
            if (target instanceof AbstractVillager villager) {
                villager.setLastHurtByMob(player); // it runs
                villager.getNavigation().moveTo(villager.getX() * 2 - player.getX(), villager.getY(), villager.getZ() * 2 - player.getZ(), 1.0);
            } else {
                target.setLastHurtByMob(player);
                target.setTarget(player);
            }
        }
    }

    private static void calm(Mob target, Player player) {
        target.setTarget(null);
        target.setLastHurtByMob(null);
        target.getNavigation().stop();
        if (target instanceof SparringNinja ninja) {
            com.noirm.combat.CombatSystem.setGuard(ninja, false);
        }
    }

    /** Doesn't {@code mob} see {@code who} as anyone to fight, because the eyes told it so? */
    static boolean blindTo(Mob mob, LivingEntity who) {
        Thought thought = THOUGHTS.get(mob);
        if (thought == null) {
            return false;
        }
        if (mob.level().getGameTime() > thought.until()) {
            THOUGHTS.remove(mob);
            return false;
        }
        return thought.who().equals(who.getUUID());
    }

    /** Pain clears the head: whoever struck {@code mob} is remembered. */
    static void struck(Mob mob, LivingEntity attacker) {
        ASLEEP.remove(mob);
        Thought thought = THOUGHTS.get(mob);
        if (thought != null && thought.who().equals(attacker.getUUID())) {
            THOUGHTS.remove(mob);
        }
    }

    // ---------------------------------------------------------------- tell me the truth

    private static void answer(ServerPlayer player, Mob target) {
        List<Component> lines = truths(player, target);
        player.sendSystemMessage(Component.translatable("message.noirm.gaze.answers", target.getDisplayName()).withStyle(net.minecraft.ChatFormatting.DARK_RED));
        for (Component line : lines) {
            player.sendSystemMessage(Component.literal("  ").append(line.copy().withStyle(net.minecraft.ChatFormatting.GRAY)));
        }
    }

    /** Everything {@code target} knows that is worth asking. */
    public static List<Component> truths(ServerPlayer player, Mob target) {
        List<Component> out = new ArrayList<>();
        ServerLevel level = player.serverLevel();
        if (target instanceof SparringNinja ninja) {
            out.add(Component.translatable("truth.noirm.strength", NinjaClass.of(ninja).name(), Math.round(ninja.chakra()), Math.round(ninja.maxChakra())));
            MutableComponent natures = Component.empty();
            boolean more = false;
            for (Nature nature : ninja.natures().keySet()) {
                natures.append(more ? ", " : "").append(Component.translatable(nature.translationKey()));
                more = true;
            }
            out.add(more ? Component.translatable("truth.noirm.natures", natures) : Component.translatable("truth.noirm.no_nature"));
            HunterSquads.Hunt hunt = HunterSquads.huntOf(ninja);
            if (hunt != null) {
                out.add(Component.translatable(hunt.player.equals(player.getUUID()) ? "truth.noirm.hunting_you" : "truth.noirm.hunting", hunt.hunters.size()));
            }
        } else {
            out.add(Component.translatable("truth.noirm.villager"));
        }
        SparringNinja other = level.getEntitiesOfClass(SparringNinja.class, target.getBoundingBox().inflate(96, 48, 96),
                        n -> n != target && n.isAlive() && n.distanceTo(player) > 12 && !com.noirm.ally.Crew.sameSide(player, n))
                .stream().min(java.util.Comparator.comparingDouble(n -> n.distanceToSqr(target))).orElse(null);
        if (other != null) {
            out.add(Component.translatable("truth.noirm.other", other.getDisplayName(), Math.round(other.distanceTo(player)), way(player.blockPosition(), other.blockPosition())));
        }
        BlockPos village = level.findNearestMapStructure(VillageAtmosphere.VILLAGES, target.blockPosition(), 32, false);
        if (village != null) {
            out.add(Component.translatable("truth.noirm.village", Math.round(Math.sqrt(village.distToLowCornerSqr(player.getX(), village.getY(), player.getZ()))),
                    way(player.blockPosition(), village)));
        }
        return out;
    }

    private static final String[] WAYS = {"south", "south_west", "west", "north_west", "north", "north_east", "east", "south_east"};

    /** The way from {@code from} to {@code to}, as a word. */
    public static Component way(BlockPos from, BlockPos to) {
        double angle = Mth.atan2(-(to.getX() - from.getX()), to.getZ() - from.getZ()) * Mth.RAD_TO_DEG;
        return Component.translatable("way.noirm." + WAYS[Math.floorMod(Math.round((float) angle / 45f), 8)]);
    }

    // ---------------------------------------------------------------- give me that

    private static ItemStack gift(Mob target) {
        return target.getMainHandItem().isEmpty() ? target.getOffhandItem() : target.getMainHandItem();
    }

    private static void give(ServerPlayer player, Mob target) {
        long day = target.level().getDayTime() / 24000L;
        if (target.getPersistentData().contains(GAVE) && target.getPersistentData().getLong(GAVE) == day) {
            say(player, target, "gave_already");
            return;
        }
        ItemStack given;
        if (target instanceof AbstractVillager villager) {
            List<MerchantOffer> open = villager.getOffers().stream().filter(o -> !o.isOutOfStock()).toList();
            if (open.isEmpty()) {
                say(player, target, "gave_already");
                return;
            }
            MerchantOffer offer = open.get(target.getRandom().nextInt(open.size()));
            offer.increaseUses();
            given = offer.getResult().copy();
        } else {
            boolean main = !target.getMainHandItem().isEmpty();
            given = gift(target).copy();
            target.setItemSlot(main ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        target.getPersistentData().putLong(GAVE, day);
        Component name = given.getDisplayName();
        if (!player.getInventory().add(given)) {
            player.drop(given, false);
        }
        target.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        player.displayClientMessage(Component.translatable("message.noirm.gaze.gave", target.getDisplayName(), name), true);
    }

    private static void say(ServerPlayer player, Mob target, String key) {
        player.displayClientMessage(Component.translatable("message.noirm.gaze." + key, target.getDisplayName()), true);
    }
}
