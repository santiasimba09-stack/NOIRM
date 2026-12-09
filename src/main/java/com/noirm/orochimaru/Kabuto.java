package com.noirm.orochimaru;

import com.noirm.Noirm;
import com.noirm.ally.Occupation;
import com.noirm.entity.SparringNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.TrainingSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Kabuto, the medic-spy at the lab's hatch (docs/WAVE_OROCHIMARU.md). A ninja tagged {@link #TAG} with a fixed look
 * ({@code medic_spy:1}) and a name: talk to him (use) and he "examines" you, politely naming your strongest and weakest
 * stats. He refuses Jiraiya's and Tsunade's pupils (and fights them if they come in). His trust, kept in Orochimaru's
 * record ({@link #TRUST}): freeing the subject, asking about <i>him</i> (from chapter 7), a book as a gift, telling him
 * he isn't a copy (from chapter 10). At {@link #JOIN_AT} he offers to leave with you: a medic crew mate who raises your
 * implant odds ({@link CellStudies#KABUTO_FACTOR}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Kabuto {
    public static final String TAG = "noirm_kabuto";
    public static final String TRUST = "kabuto", MET = "kabuto_met";
    public static final int JOIN_AT = 3;

    private Kabuto() {}

    public static boolean is(net.minecraft.world.entity.Entity e) {
        return e instanceof SparringNinja && e.getTags().contains(TAG);
    }

    /** Spawns Kabuto at {@code at} (the hatch). */
    public static SparringNinja spawn(ServerLevel level, Vec3 at) {
        SparringNinja kabuto = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (kabuto == null) {
            return null;
        }
        kabuto.moveTo(at.x, at.y, at.z, 0f, 0f);
        kabuto.finalizeSpawn(level, level.getCurrentDifficultyAt(kabuto.blockPosition()), MobSpawnType.STRUCTURE, null, null);
        kabuto.changeOutfit("medic_spy:1");
        kabuto.setCustomName(Component.translatable("entity.noirm.kabuto").withStyle(ChatFormatting.DARK_PURPLE));
        kabuto.setCustomNameVisible(true);
        kabuto.addTag(TAG);
        kabuto.setPersistenceRequired();
        kabuto.setStat(TrainingSystem.Stat.SPEED, 90f);
        kabuto.setStat(TrainingSystem.Stat.TAIJUTSU, 70f);
        kabuto.setStat(TrainingSystem.Stat.VITALITY, 80f);
        kabuto.restrictTo(kabuto.blockPosition(), 4);
        level.addFreshEntity(kabuto);
        return kabuto;
    }

    static boolean rivalPupil(Player player) {
        return ShinobiCapability.get(player).map(d -> d.masters().passed(Orochimaru.JIRAIYA.toString())
                || d.masters().passed("noirm:tsunade")).orElse(false);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!is(event.getTarget()) || !(event.getEntity() instanceof ServerPlayer player) || ((SparringNinja) event.getTarget()).inCrew()) {
            return;
        }
        event.setCanceled(true);
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return;
        }
        talk(player, (SparringNinja) event.getTarget(), event.getItemStack().is(Items.BOOK) || event.getItemStack().is(Items.WRITTEN_BOOK));
    }

    /** A talk with Kabuto ({@code book}: you hold out a book for him). */
    public static void talk(ServerPlayer player, SparringNinja kabuto, boolean book) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        kabuto.getLookControl().setLookAt(player);
        if (rivalPupil(player)) {
            say(player, "refuse");
            return;
        }
        ApprenticeRecord rec = Orochimaru.rec(player);
        if (!"1".equals(rec.flag(MET))) {
            rec.setFlag(MET, 1);
            say(player, "exam", strongest(data), weakest(data));
            Orochimaru.dirty(player);
            return;
        }
        if (book && !"1".equals(rec.flag("kabuto_book"))) {
            rec.setFlag("kabuto_book", 1);
            player.getMainHandItem().shrink(1);
            say(player, "book");
            addTrust(player, rec, "book");
        }
        say(player, "chat." + (1 + player.getRandom().nextInt(4)));
        if (rec.arcsDone.contains("five_prongs") && !"1".equals(rec.flag("kabuto_ask"))) {
            Orochimaru.offer(player, "kabuto_ask");
        }
        if (rec.arcsDone.contains("the_dead") && !"1".equals(rec.flag("kabuto_copy"))) {
            Orochimaru.offer(player, "kabuto_copy");
        }
        if (rec.flagInt(TRUST) >= JOIN_AT && !"1".equals(rec.flag(CellStudies.KABUTO_ALLY))) {
            say(player, "offer");
            Orochimaru.offer(player, "kabuto_join");
        }
    }

    static boolean choose(ServerPlayer player, ApprenticeRecord rec, String option) {
        switch (option) {
            case "kabuto_ask" -> {
                if (!"1".equals(rec.flag("kabuto_ask"))) {
                    rec.setFlag("kabuto_ask", 1);
                    say(player, "mirror");
                    addTrust(player, rec, "ask");
                }
            }
            case "kabuto_copy" -> {
                if (!"1".equals(rec.flag("kabuto_copy"))) {
                    rec.setFlag("kabuto_copy", 1);
                    say(player, "not_a_copy");
                    addTrust(player, rec, "copy");
                }
            }
            case "kabuto_join" -> join(player, rec);
            default -> {
                return false;
            }
        }
        return true;
    }

    public static void addTrust(Player player, ApprenticeRecord rec, String why) {
        rec.setFlag(TRUST, rec.flagInt(TRUST) + 1);
        player.sendSystemMessage(Component.translatable("message.noirm.kabuto.trust." + why).withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        Orochimaru.dirty(player);
    }

    /** He leaves with you: a medic crew mate (the implant odds come with him). */
    public static boolean join(ServerPlayer player, ApprenticeRecord rec) {
        if (rec.flagInt(TRUST) < JOIN_AT || "1".equals(rec.flag(CellStudies.KABUTO_ALLY))) {
            return false;
        }
        SparringNinja kabuto = player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(16), Kabuto::is)
                .stream().findFirst().orElse(null);
        if (kabuto == null) {
            kabuto = spawn(player.serverLevel(), player.position().add(1.5, 0, 0));
        }
        if (kabuto == null) {
            return false;
        }
        kabuto.clearRestriction();
        kabuto.joinCrew(player.getUUID());
        kabuto.allyState().setOccupation(Occupation.MEDIC);
        final java.util.UUID id = kabuto.getUUID();
        ShinobiCapability.get(player).ifPresent(d -> d.crew().add(id));
        rec.setFlag(CellStudies.KABUTO_ALLY, 1);
        BlockPos lab = Hideouts.labAt(player.serverLevel(), kabuto.blockPosition());
        if (lab != null) {
            Hideouts.Registry.of(player.serverLevel()).setKabutoGone(lab);
        }
        say(player, "joined");
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 0.8f);
        Orochimaru.dirty(player);
        return true;
    }

    static void say(Player player, String key, Object... args) {
        player.sendSystemMessage(Component.translatable("apprentice.noirm.says",
                Component.translatable("entity.noirm.kabuto").withStyle(ChatFormatting.DARK_PURPLE),
                Component.translatable("kabuto.noirm." + key, args).withStyle(ChatFormatting.ITALIC)));
    }

    /** His "examination": your strongest and weakest stat names. */
    static Component strongest(ShinobiData data) {
        TrainingSystem.Stat best = null;
        for (TrainingSystem.Stat s : TrainingSystem.Stat.values()) {
            if (best == null || TrainingSystem.stat(data, s) > TrainingSystem.stat(data, best)) {
                best = s;
            }
        }
        return Component.translatable("stat.noirm." + best.name().toLowerCase(java.util.Locale.ROOT));
    }

    static Component weakest(ShinobiData data) {
        TrainingSystem.Stat worst = null;
        for (TrainingSystem.Stat s : TrainingSystem.Stat.values()) {
            if (worst == null || TrainingSystem.stat(data, s) < TrainingSystem.stat(data, worst)) {
                worst = s;
            }
        }
        return Component.translatable("stat.noirm." + worst.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** Every few seconds in a lab: a rival's pupil inside gets Kabuto's attention. */
    static void guard(ServerPlayer player) {
        if (!rivalPupil(player)) {
            return;
        }
        for (SparringNinja k : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(10), Kabuto::is)) {
            if (!k.inCrew() && k.getTarget() == null) {
                k.setTarget(player);
                say(player, "attack");
            }
        }
    }
}
