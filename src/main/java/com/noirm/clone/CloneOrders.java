package com.noirm.clone;

import com.noirm.Noirm;
import com.noirm.arts.FusionTrial;
import com.noirm.arts.SpiritPaths;
import com.noirm.clan.Nature;
import com.noirm.entity.ShadowClone;
import com.noirm.nature.NatureDrills;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.senjutsu.Meditation;
import com.noirm.senjutsu.Sage;
import com.noirm.training.CloneTraining;
import com.noirm.workout.Gains;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Telling shadow clones what to do, and what comes back when they go (docs/WAVE_CLONES.md). */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class CloneOrders {
    /** Clones further away than this don't hear you. */
    public static final double HEARD = 128;
    /** In {@link CloneJob.Order#about} of a nature job: the two natures you are bringing together. */
    public static final String FUSION = "fusion";
    private static final Map<UUID, Back> BACK = new HashMap<>();

    /** What came back to somebody in this tick, told in one go. */
    private static final class Back {
        int clones;
        float energy, fusion;
        final Map<String, Float> work = new LinkedHashMap<>();
        final Map<ResourceLocation, Integer> practice = new LinkedHashMap<>();
        final Map<Nature, Float> natures = new LinkedHashMap<>();
    }

    private CloneOrders() {}

    /** Your clones, the nearest first made first. */
    public static List<ShadowClone> of(Player owner) {
        List<ShadowClone> all = new ArrayList<>(owner.level().getEntitiesOfClass(ShadowClone.class, owner.getBoundingBox().inflate(HEARD),
                c -> c.isAlive() && c.ownerEntity() == owner && c.takesOrders()));
        all.sort(Comparator.comparingInt(net.minecraft.world.entity.Entity::getId));
        return all;
    }

    /** Can {@code owner} ask this of a clone at all? */
    public static boolean can(ShinobiData data, CloneJob.Order order) {
        return switch (order.job()) {
            case JUTSU -> {
                ResourceLocation id = ResourceLocation.tryParse(order.about());
                yield id != null && practisable(data).contains(order.about());
            }
            case NATURE -> order.about().equals(FUSION) ? data.arts().trialNature() != null : learnable(data).contains(nature(order));
            default -> true;
        };
    }

    /** The jutsu a clone can practise for you: those you know and haven't mastered, done with hands and chakra (not with your eyes, not a mode you enter). */
    public static List<String> practisable(ShinobiData data) {
        return data.jutsu().known().stream().filter(id -> {
            var def = com.noirm.jutsu.JutsuData.get(id);
            return def != null && def.mode().isEmpty() && def.requires().isEmpty() && !com.noirm.jutsu.JutsuBook.DODGES.contains(id)
                    && data.jutsu().masteryLevel(id) < def.maxMastery();
        }).map(ResourceLocation::toString).sorted().toList();
    }

    /** The natures a clone can drill for you: those you haven't got and are ready for. */
    public static List<Nature> learnable(ShinobiData data) {
        return NatureDrills.DRILLABLE.stream().filter(n -> data.identity().affinity(n) <= 0f && SpiritPaths.gate(data, n) == null).toList();
    }

    /** The nature a job is about, or null (it is about two at once, or about nothing of the kind). */
    public static Nature nature(CloneJob.Order order) {
        for (Nature n : Nature.values()) {
            if (order.job() == CloneJob.NATURE && n.getSerializedName().equals(order.about())) {
                return n;
            }
        }
        return null;
    }

    /** These clones do this from now on, in a group before {@code owner}. Returns how many listened. */
    public static int give(Player owner, Collection<ShadowClone> clones, CloneJob.Order order) {
        ShinobiData data = ShinobiCapability.get(owner).orElse(null);
        if (data == null || clones.isEmpty() || !can(data, order)) {
            return 0;
        }
        List<ShadowClone> all = new ArrayList<>(clones);
        // those already at the same thing keep their places: the new ones stand behind them
        List<ShadowClone> there = of(owner).stream().filter(c -> !clones.contains(c) && c.work().order().job() == order.job()).toList();
        int first = order.job().stays() && order.job() != CloneJob.GUARD ? there.size() : 0;
        for (int i = 0; i < all.size(); i++) {
            all.get(i).takeOrder(order, owner.position(), owner.getYRot(), first + i, first + all.size());
        }
        if (order.job() == CloneJob.TAIJUTSU) { // whoever has nobody to spar with yet finds somebody
            for (int i = 0; i + 1 < all.size(); i += 2) {
                all.get(i).work().pair(all.get(i + 1), true);
                all.get(i + 1).work().pair(all.get(i), false);
            }
        }
        return all.size();
    }

    /** The plan for clones not made yet: each new one takes the next of these orders. */
    public static List<CloneJob.Order> plan(ShinobiData data) {
        String plan = data.training().clonePlan();
        return plan.isEmpty() ? List.of() : java.util.Arrays.stream(plan.split(";")).map(CloneJob.Order::of).toList();
    }

    public static void setPlan(ShinobiData data, List<CloneJob.Order> orders) {
        data.training().setClonePlan(String.join(";", orders.stream().limit(ShadowClone.MULTI_MAX).map(CloneJob.Order::code).toList()));
        data.markDirty();
    }

    /** New clones: off to work, if there is a plan for them and nobody to fight. */
    public static void made(Player owner, List<ShadowClone> clones) {
        ShinobiData data = ShinobiCapability.get(owner).orElse(null);
        List<CloneJob.Order> plan = data == null ? List.of() : plan(data);
        if (plan.isEmpty() || Meditation.inFight(owner)) {
            return;
        }
        Map<String, List<ShadowClone>> groups = new LinkedHashMap<>();
        int before = of(owner).size() - clones.size();
        for (int i = 0; i < clones.size(); i++) {
            groups.computeIfAbsent(plan.get((Math.max(0, before) + i) % plan.size()).code(), k -> new ArrayList<>()).add(clones.get(i));
        }
        groups.forEach((code, group) -> {
            CloneJob.Order order = CloneJob.Order.of(code);
            if (order.job().works()) {
                give(owner, group, order);
            }
        });
    }

    // ------------------------------------------------------------------ what comes back

    /** A clone's own work, learnt by its owner now. */
    public static void remember(Player owner, ShinobiData data, CloneTraining.Memories memories, float factor) {
        if (memories.work().isEmpty() && memories.practice().isEmpty() && memories.natures().isEmpty() && memories.fusion() <= 0f && memories.natureEnergy() <= 0f) {
            return;
        }
        Back back = BACK.computeIfAbsent(owner.getUUID(), k -> new Back());
        back.clones++;
        memories.work().forEach((key, xp) -> {
            Gains.give(owner, key, xp * factor);
            back.work.merge(key, xp * factor, Float::sum);
        });
        memories.practice().forEach((id, casts) -> {
            float much = casts * factor;
            int whole = (int) much + (owner.getRandom().nextFloat() < much - (int) much ? 1 : 0);
            if (whole > 0 && data.jutsu().knows(id)) {
                data.jutsu().addXp(id, whole);
                back.practice.merge(id, whole, Integer::sum);
            }
        });
        memories.natures().forEach((nature, seconds) -> {
            if (data.identity().affinity(nature) <= 0f) {
                float now = data.natureTraining().progress(nature) + seconds * factor * com.noirm.traits.Perks.mult(data, com.noirm.traits.Perk.NATURE_XP);
                back.natures.put(nature, Math.min(1f, now / NatureDrills.secondsNeeded(nature)));
                if (now >= NatureDrills.secondsNeeded(nature)) {
                    NatureDrills.complete(owner, data, nature);
                } else {
                    data.natureTraining().setProgress(nature, now);
                }
            }
        });
        back.fusion += FusionTrial.helped(owner, data, memories.fusion() * factor);
        if (memories.natureEnergy() > 0f) { // as much as the body can take: all of it while the Sage Mode burns
            var m = data.senjutsu();
            float cap = m.sage().active() ? Meditation.NATURE_MAX : Sage.meditationCap(data), was = m.natureEnergy();
            if (was < cap) {
                m.setNatureEnergy(Math.min(cap, was + memories.natureEnergy()));
                back.energy += m.natureEnergy() - was;
            }
        }
        data.markPowersDirty();
    }

    /** "3 clones are back. Taijutsu +210, Rasengan practice +12, ..." */
    private static void tell(ServerPlayer owner, Back back) {
        MutableComponent text = Component.translatable(back.clones == 1 ? "message.noirm.clone.back_one" : "message.noirm.clone.back", back.clones).withStyle(ChatFormatting.AQUA);
        List<Component> parts = new ArrayList<>();
        back.practice.forEach((id, n) -> parts.add(Component.translatable("message.noirm.clone.back.practice",
                Component.translatable("jutsu." + id.getNamespace() + "." + id.getPath().replace('/', '.')), n)));
        back.natures.forEach((n, share) -> parts.add(Component.translatable("message.noirm.clone.back.nature", Component.translatable(n.translationKey()), Math.round(share * 100))));
        if (back.fusion >= 0.5f) {
            parts.add(Component.translatable("message.noirm.clone.back.fusion", Math.round(back.fusion)));
        }
        if (back.energy >= 0.5f) {
            parts.add(Component.translatable("message.noirm.clone.back.energy", Math.round(back.energy)));
        }
        back.work.entrySet().stream().filter(e -> e.getValue() >= 1f).sorted((a, b) -> Float.compare(b.getValue(), a.getValue())).limit(5)
                .forEach(e -> parts.add(Component.translatable("message.noirm.clone.back.xp", name(e.getKey()), Math.round(e.getValue()))));
        for (int i = 0; i < parts.size(); i++) {
            text.append(Component.literal(i == 0 ? " " : ", ").withStyle(ChatFormatting.GRAY)).append(parts.get(i).copy().withStyle(ChatFormatting.WHITE));
        }
        owner.sendSystemMessage(text);
    }

    /** The name of something training teaches. */
    public static Component name(String key) {
        for (com.noirm.workout.Exercise.Part part : com.noirm.workout.Exercise.Part.values()) {
            if (part.key().equals(key)) {
                return part.label();
            }
        }
        var skill = com.noirm.training.Skills.Skill.byKey(key);
        return skill != null ? skill.label() : Component.translatable("stat.noirm." + key);
    }

    @SubscribeEvent
    public static void clonesBack(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || BACK.isEmpty()) {
            return;
        }
        BACK.forEach((id, back) -> {
            ServerPlayer owner = event.getServer().getPlayerList().getPlayer(id);
            if (owner != null) {
                tell(owner, back);
                ClonePackets.show(owner, false);
            }
        });
        BACK.clear();
    }

    /** Nobody is there to remember for: what they know comes home before the game is saved. */
    @SubscribeEvent
    public static void ownerLeaves(PlayerEvent.PlayerLoggedOutEvent event) {
        for (ServerLevel level : event.getEntity().level() instanceof ServerLevel l ? l.getServer().getAllLevels() : List.<ServerLevel>of()) {
            for (var e : level.getAllEntities()) {
                if (e instanceof ShadowClone clone && clone.ownerEntity() == event.getEntity()) {
                    GONE.add(clone);
                }
            }
        }
        GONE.forEach(ShadowClone::dispel);
        GONE.clear();
    }

    private static final List<ShadowClone> GONE = new ArrayList<>();
}
