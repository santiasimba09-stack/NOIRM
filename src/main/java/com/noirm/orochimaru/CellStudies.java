package com.noirm.orochimaru;

import com.noirm.Noirm;
import com.noirm.dna.DnaRegistry;
import com.noirm.entity.SparringNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.MasterRoaming;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * His Cell Studies (docs/WAVE_OROCHIMARU.md): at chapters 6 and 8 you pick one of three experiments, each a gift with a
 * matching cost, kept as the choice steps' flags ({@code study_1}, {@code study_2}); a won mind fight adds Snake Sense.
 * After graduation he'll undo any one you ask him to ({@code undone_<id>}). Also the DNA hooks: his Hashirama
 * procedure ({@link #PROCEDURE}: the next implant's rejection ×{@link #PROCEDURE_FACTOR}) and Kabuto in your crew
 * ({@link #KABUTO_FACTOR} on every implant).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class CellStudies {
    public static final String VENOM_BLOOD = "venom_blood", SLIT_PUPILS = "slit_pupils", FLEXIBLE_JOINTS = "flexible_joints",
            COLD_SKIN = "cold_skin", SNAKE_SENSE = "snake_sense", SHED_HEALING = "shed_healing";
    public static final List<String> ALL = List.of(VENOM_BLOOD, SLIT_PUPILS, FLEXIBLE_JOINTS, COLD_SKIN, SNAKE_SENSE, SHED_HEALING);
    public static final String PROCEDURE = "procedure", KABUTO_ALLY = "kabuto_ally", SENSE_GIFT = "snake_sense_gift";
    public static final float PROCEDURE_FACTOR = 0.75f, KABUTO_FACTOR = 0.85f;
    public static final float FIRE_TAKEN = 1.1f, NOON_DAMAGE = 0.9f;
    public static final double SENSE_RANGE = 24;
    private static final UUID JOINTS_SPEED = UUID.fromString("6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f21");
    private static final UUID JOINTS_HEALTH = UUID.fromString("6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f22");

    private CellStudies() {}

    /** The studies {@code rec} carries now. */
    public static List<String> active(ApprenticeRecord rec) {
        List<String> out = new ArrayList<>();
        if (rec == null) {
            return out;
        }
        for (String key : List.of("study_1", "study_2")) {
            String s = rec.flag(key);
            if (ALL.contains(s) && !"1".equals(rec.flag("undone_" + s)) && !out.contains(s)) {
                out.add(s);
            }
        }
        if ("1".equals(rec.flag(SENSE_GIFT)) && !out.contains(SNAKE_SENSE)) {
            out.add(SNAKE_SENSE);
        }
        return out;
    }

    public static boolean has(ApprenticeRecord rec, String study) {
        return active(rec).contains(study);
    }

    static boolean has(net.minecraft.world.entity.player.Player player, String study) {
        return has(Orochimaru.recIfAny(player), study);
    }

    /** A study was picked (the choice step's consequence; the framework stores the flag). */
    static void apply(ServerPlayer player, ApprenticeRecord rec, String study) {
        rec.flags.remove("undone_" + study);
        player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.study." + study).withStyle(ChatFormatting.DARK_PURPLE));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1f, 0.6f);
        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0, false, false));
    }

    /** After graduation: the studies he could undo, as clickable lines. */
    static void offerUndo(ServerPlayer player, ApprenticeRecord rec) {
        Orochimaru.say(player, "undo_offer");
        for (String s : active(rec)) {
            Orochimaru.offer(player, Orochimaru.ID, "undo_" + s, Component.translatable("study.noirm." + s));
        }
    }

    static boolean undo(ServerPlayer player, ApprenticeRecord rec, String study) {
        if (!rec.graduated || !has(rec, study)) {
            return true;
        }
        rec.setFlag("undone_" + study, 1);
        if (SNAKE_SENSE.equals(study)) {
            rec.flags.remove(SENSE_GIFT);
        }
        Orochimaru.say(player, "undo_done");
        Orochimaru.dirty(player);
        return true;
    }

    // ================================================================ the Hashirama experiment and the implant odds

    static void hashiramaChoice(ServerPlayer player, ApprenticeRecord rec, String option) {
        if ("accept".equals(option)) {
            rec.setFlag(PROCEDURE, 1);
            Orochimaru.give(player, new ItemStack(DnaRegistry.HASHIRAMA_CELLS.get()));
            player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.procedure").withStyle(ChatFormatting.DARK_GREEN));
        }
    }

    /** The rejection chance factor for an implant: his procedure (once) and Kabuto in your crew. */
    public static float implantFactor(ShinobiData data) {
        ApprenticeRecord rec = data == null ? null : data.masters().apprenticeIfAny(Orochimaru.ID.toString());
        if (rec == null) {
            return 1f;
        }
        float f = 1f;
        if ("1".equals(rec.flag(PROCEDURE))) {
            f *= PROCEDURE_FACTOR;
        }
        if ("1".equals(rec.flag(KABUTO_ALLY))) {
            f *= KABUTO_FACTOR;
        }
        return f;
    }

    /** An implant was tried: the procedure is spent. */
    public static void procedureUsed(ShinobiData data) {
        ApprenticeRecord rec = data == null ? null : data.masters().apprenticeIfAny(Orochimaru.ID.toString());
        if (rec != null && rec.flags.remove(PROCEDURE) != null) {
            data.markDirty();
        }
    }

    // ================================================================ the effects

    /** Every second: the lasting parts of each study. */
    public static void tick(ServerPlayer player, ApprenticeRecord rec) {
        List<String> studies = active(rec);
        joints(player, studies.contains(FLEXIBLE_JOINTS));
        if (studies.isEmpty()) {
            return;
        }
        if (studies.contains(SLIT_PUPILS) && player.level().getMaxLocalRawBrightness(player.blockPosition()) < 8) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, false, false));
        }
        if (studies.contains(COLD_SKIN)) {
            player.setTicksFrozen(0);
        }
        if (studies.contains(SHED_HEALING) && player.tickCount - player.getLastHurtByMobTimestamp() > 200 && player.tickCount % 60 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 50, 0, false, false));
            player.causeFoodExhaustion(0.6f);
        }
        if (studies.contains(SNAKE_SENSE) && player.tickCount % 100 == 0) {
            sense(player);
        }
    }

    private static void joints(ServerPlayer player, boolean on) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (speed == null || health == null) {
            return;
        }
        boolean have = speed.getModifier(JOINTS_SPEED) != null;
        if (on && !have) {
            speed.addTransientModifier(new AttributeModifier(JOINTS_SPEED, "noirm flexible joints", 0.10, AttributeModifier.Operation.MULTIPLY_TOTAL));
            health.addTransientModifier(new AttributeModifier(JOINTS_HEALTH, "noirm flexible joints", -0.10, AttributeModifier.Operation.MULTIPLY_TOTAL));
            if (player.getHealth() > player.getMaxHealth()) {
                player.setHealth(player.getMaxHealth());
            }
        } else if (!on && have) {
            speed.removeModifier(JOINTS_SPEED);
            health.removeModifier(JOINTS_HEALTH);
        }
    }

    /** Snake Sense: hostile ninjas close by: a hiss, and which way. */
    static void sense(ServerPlayer player) {
        SparringNinja near = null;
        for (SparringNinja n : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(SENSE_RANGE),
                n -> n.isAlive() && !player.getUUID().equals(n.leaderId()) && n.getTarget() == player || n.isAlive() && n.isAggressive()
                        && !player.getUUID().equals(n.leaderId()))) {
            if (near == null || n.distanceTo(player) < near.distanceTo(player)) {
                near = n;
            }
        }
        if (near != null) {
            player.displayClientMessage(Component.translatable("message.noirm.orochimaru.sense", (int) near.distanceTo(player),
                    MasterRoaming.compass(player.blockPosition(), near.blockPosition())).withStyle(ChatFormatting.DARK_GREEN), true);
            player.playNotifySound(SoundEvents.CAT_HISS, SoundSource.PLAYERS, 0.4f, 0.5f);
        } else if (player.getRandom().nextFloat() < 0.05f) {
            player.playNotifySound(SoundEvents.CAT_HISS, SoundSource.AMBIENT, 0.15f, 0.4f); // the faint hiss you live with
        }
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            List<String> studies = active(Orochimaru.recIfAny(player));
            if (studies.isEmpty()) {
                return;
            }
            if (studies.contains(VENOM_BLOOD)) {
                if (event.getSource().is(DamageTypeTags.IS_FIRE)) {
                    event.setAmount(event.getAmount() * FIRE_TAKEN);
                }
                if (event.getSource().getDirectEntity() instanceof LivingEntity attacker && attacker == event.getSource().getEntity()
                        && attacker.distanceTo(player) < 4) {
                    attacker.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
                }
            }
            if (studies.contains(COLD_SKIN) && event.getSource().is(DamageTypeTags.IS_FREEZING)) {
                event.setCanceled(true);
            }
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && has(attacker, SLIT_PUPILS)
                && attacker.level().isDay() && attacker.level().canSeeSky(attacker.blockPosition())) {
            event.setAmount(event.getAmount() * NOON_DAMAGE);
        }
    }
}
