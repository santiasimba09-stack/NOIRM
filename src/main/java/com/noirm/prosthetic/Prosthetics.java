package com.noirm.prosthetic;

import com.noirm.Noirm;
import com.noirm.dna.DnaPackets;
import com.noirm.gore.Gore;
import com.noirm.gore.SeveredLimb;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.prosthetic.ProstheticData.Arm;
import com.noirm.prosthetic.ProstheticData.Side;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;
import java.util.function.BiConsumer;

/**
 * Prosthetic arms (docs/WAVE_GENETICS.md, G2 part 2). The owner's answers: allowed, from scientists; many modules;
 * better than a real arm; paid in ryo plus scientific parts; they break and can be repaired; war veterans and Kara wear
 * them; you need to have <b>really lost</b> the arm, which is rare and only in deadly fights.
 * <ul>
 *   <li><b>Losing an arm:</b> a blade, blast or heavy hit that leaves you below {@link #LOSS_HEALTH} of your health
 *   may take an arm ({@link #LOSS_CHANCE}, times the gore intensity; only with gore on). A bare stump hits weaker and
 *   makes one-handed seals clumsy ({@link #STUMP_MELEE}, {@link #STUMP_JUTSU_COST}). Hashirama cells grow it back.</li>
 *   <li><b>Fitting:</b> a scientist's service ({@code masters/*.json}): the medical ninja fits the veteran's arm,
 *   Amado the combat and scientific arms. Each {@link Kind} is stronger than a real arm and has module slots.</li>
 *   <li><b>Modules</b> ({@link Module}): made at the tool bench, installed by using them; each but the absorber is a
 *   jutsu under {@code jutsu/prosthetic/} known while it's installed, usable while the arm is whole.</li>
 *   <li><b>Wear:</b> hits wear the arm down ({@link #WEAR_PER_DAMAGE}), so does using a module; at 0 it's broken (it
 *   counts as a stump, its modules are dead) until repaired with scientific parts ({@link #REPAIR_PER_PART}).</li>
 * </ul>
 * Commands: {@code /noirm prosthetic}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Prosthetics {
    /** A bare stump (or a broken arm): melee damage and jutsu chakra cost, per arm. */
    public static final float STUMP_MELEE = -0.2f, STUMP_JUTSU_COST = 0.25f;
    /** A deadly hit takes an arm with this chance (× gore intensity) when it leaves you below this share of health. */
    public static final float LOSS_CHANCE = 0.04f, LOSS_HEALTH = 0.3f;
    /** A hit this big counts as heavy enough to take an arm (blades and blasts always do). */
    public static final float LOSS_HEAVY = 8f;
    /** Integrity lost per point of damage taken (each fitted arm, times its kind's wear). */
    public static final float WEAR_PER_DAMAGE = 0.6f;
    /** Integrity lost each time a module is used. */
    public static final float MODULE_WEAR = 2f;
    /** The absorber: chance to drink an elemental jutsu's hit, chakra gained per point of damage, its wear. */
    public static final float ABSORB_CHANCE = 0.4f, ABSORB_CHAKRA = 2f, ABSORB_WEAR = 4f;
    /** Iron ingots every module takes at the tool bench. */
    public static final int MODULE_IRON = 2;
    /** Integrity one scientific part restores. */
    public static final float REPAIR_PER_PART = 25f;

    /** The arms a scientist can fit. Strength is per arm, on top of a real arm's. */
    public enum Kind {
        /** Plain and sturdy, the arm a war veteran gets from the medical corps. */
        VETERAN(0.05f, 0f, 1, 1f, 4),
        /** Built for fighting. */
        COMBAT(0.15f, -0.03f, 2, 0.7f, 8),
        /** Amado's own work, the kind Kara's inner circle wears. */
        SCIENTIFIC(0.25f, -0.05f, 3, 0.5f, 16);

        /** Melee damage and damage taken (per arm), module slots, how fast it wears, scientific parts to build it. */
        public final float melee, taken, wear;
        public final int slots, parts;

        Kind(float melee, float taken, int slots, float wear, int parts) {
            this.parts = parts;
            this.melee = melee;
            this.taken = taken;
            this.slots = slots;
            this.wear = wear;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** 1–3 on the wire. */
        public int code() {
            return ordinal() + 1;
        }

        public static Kind byKey(String key) {
            for (Kind k : values()) {
                if (k.key().equals(key)) {
                    return k;
                }
            }
            return null;
        }
    }

    /** What goes into an arm's slots. All but the absorber are jutsu ({@code jutsu/prosthetic/<path>}). */
    public enum Module {
        /** A blade folds out of the forearm: a mode, harder cuts. */
        BLADE("prosthetic/arm_blade", 3),
        /** A chakra cannon in the palm. */
        CANNON("prosthetic/arm_cannon", 4),
        /** A line shot from the wrist that pulls you after it. */
        GRAPPLE("prosthetic/grapple_line", 3),
        /** Plates that fan out over the arm: a mode, less damage. */
        SHIELD("prosthetic/arm_shield", 3),
        /** A seal in the palm that drinks elemental jutsu (passive: {@link #ABSORB_CHANCE}). */
        ABSORB(null, 6);

        private final String jutsu;
        /** Scientific parts it takes at the tool bench (plus {@link #MODULE_IRON} iron). */
        public final int parts;

        Module(String jutsu, int parts) {
            this.jutsu = jutsu;
            this.parts = parts;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The module's jutsu, or null (the absorber is passive). */
        public ResourceLocation jutsu() {
            return jutsu == null ? null : Noirm.id(jutsu);
        }

        public static Module byKey(String key) {
            for (Module m : values()) {
                if (m.key().equals(key)) {
                    return m;
                }
            }
            return null;
        }

        /** The module whose jutsu is {@code id}, or null. */
        public static Module byJutsu(ResourceLocation id) {
            for (Module m : values()) {
                if (id.equals(m.jutsu())) {
                    return m;
                }
            }
            return null;
        }
    }

    /** How a fitting, an install or a repair went. */
    public enum Result { OK, NO_LOST_ARM, ALREADY_BETTER, NO_ARM, NO_ROOM, HAS_IT, BROKEN, WHOLE }

    private Prosthetics() {}

    // ================================================================ perks and the wire

    /** The arms' perks (Births.contribute → Genome): stumps and broken arms weaken, fitted ones strengthen. */
    public static void contribute(BiConsumer<String, Float> sink, ProstheticData d) {
        for (Side side : Side.values()) {
            if (!d.lost(side)) {
                continue;
            }
            Arm arm = d.arm(side);
            Kind kind = arm == null ? null : Kind.byKey(arm.kind);
            if (kind == null || arm.broken()) {
                sink.accept("melee_damage", STUMP_MELEE);
                sink.accept("jutsu_cost", STUMP_JUTSU_COST);
            } else {
                sink.accept("melee_damage", kind.melee);
                if (kind.taken != 0f) {
                    sink.accept("damage_taken", kind.taken);
                }
            }
        }
    }

    /**
     * The arms in one int for the client (DnaPackets.Visuals): bits 0–1 lost (right, left), 2–3 and 4–5 the right and
     * left arm's kind code (0 none), bits 6 and 7 a broken right and left arm.
     */
    public static int packArms(ProstheticData d) {
        int packed = d.lost();
        for (Side side : Side.values()) {
            Arm arm = d.arm(side);
            Kind kind = arm == null ? null : Kind.byKey(arm.kind);
            if (kind != null) {
                packed |= kind.code() << (2 + 2 * side.ordinal());
                if (arm.broken()) {
                    packed |= 1 << (6 + side.ordinal());
                }
            }
        }
        return packed;
    }

    /** The kind code (0 none, 1–3) of {@code side} in packed arms. */
    public static int kindCode(int packed, Side side) {
        return (packed >> (2 + 2 * side.ordinal())) & 3;
    }

    public static boolean brokenIn(int packed, Side side) {
        return (packed & (1 << (6 + side.ordinal()))) != 0;
    }

    /** Lost arms with nothing in their place, as gore part bits ({@link SeveredLimb.Part#bit}). */
    public static int stumpParts(int packed) {
        int parts = 0;
        if ((packed & 1) != 0 && kindCode(packed, Side.RIGHT) == 0) {
            parts |= SeveredLimb.Part.RIGHT_ARM.bit();
        }
        if ((packed & 2) != 0 && kindCode(packed, Side.LEFT) == 0) {
            parts |= SeveredLimb.Part.LEFT_ARM.bit();
        }
        return parts;
    }

    private static SeveredLimb.Part part(Side side) {
        return side == Side.RIGHT ? SeveredLimb.Part.RIGHT_ARM : SeveredLimb.Part.LEFT_ARM;
    }

    /** After every change: perks rebuilt, the module jutsu matched to the arms, saved, everyone sees it. */
    public static void changed(Player player, ShinobiData data) {
        syncModuleJutsu(data);
        data.dna().changed();
        data.markPowersDirty();
        data.markDirty();
        if (player instanceof ServerPlayer server) {
            DnaPackets.broadcast(server, data);
        }
    }

    /** Knows exactly the module jutsu its arms carry (whole or broken: a broken one is blocked, not forgotten). */
    static void syncModuleJutsu(ShinobiData data) {
        ProstheticData d = data.dna().prosthetics();
        for (Module m : Module.values()) {
            ResourceLocation id = m.jutsu();
            if (id == null) {
                continue;
            }
            boolean carried = carries(d, m, false);
            if (carried && com.noirm.jutsu.JutsuData.get(id) != null && data.jutsu().learn(id, false)) {
                data.jutsu().equipIfRoom(id);
            } else if (!carried && data.jutsu().knows(id)) {
                data.jutsu().forget(id);
            }
        }
    }

    /** Whether an arm carries {@code module} ({@code whole}: only an unbroken one). */
    public static boolean carries(ProstheticData d, Module module, boolean whole) {
        for (Side side : Side.values()) {
            Arm arm = d.arm(side);
            if (arm != null && arm.modules().contains(module.key()) && (!whole || !arm.broken())) {
                return true;
            }
        }
        return false;
    }

    /** A module jutsu {@code caster} can't use now: no whole arm carries it (JutsuCaster.checkRequirements). */
    public static boolean moduleBlocked(LivingEntity caster, ResourceLocation id) {
        Module m = Module.byJutsu(id);
        if (m == null || !(caster instanceof Player player)) {
            return false; // (ninjas who know a module jutsu use it freely)
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        return data != null && !carries(data.dna().prosthetics(), m, true);
    }

    // ================================================================ losing and regrowing

    /** Takes an arm for good (a deadly fight, a command). Returns false if it was already gone. */
    public static boolean loseArm(Player player, ShinobiData data, Side side) {
        ProstheticData d = data.dna().prosthetics();
        if (d.lost(side)) {
            return false;
        }
        d.setLost(side, true);
        d.setArm(side, null);
        if (player.level() instanceof ServerLevel level) {
            Gore.sever(level, player, part(side), null); // the arm falls, the blood (only with gore on)...
            Gore.regrow(player, part(side)); // ...but the stump is ours to draw from now on
        }
        player.sendSystemMessage(Component.translatable("message.noirm.prosthetic.lost." + side.key()).withStyle(ChatFormatting.DARK_RED));
        changed(player, data);
        return true;
    }

    /** Grows a lost arm back (Hashirama cells, a command): a prosthetic there comes off. Returns false if it wasn't lost. */
    public static boolean regrow(Player player, ShinobiData data, Side side) {
        ProstheticData d = data.dna().prosthetics();
        if (!d.lost(side)) {
            return false;
        }
        d.setLost(side, false);
        changed(player, data);
        return true;
    }

    /** A bare stump (lost, nothing fitted), right first; null if none. For Hashirama cells. */
    public static Side bareStump(ShinobiData data) {
        ProstheticData d = data.dna().prosthetics();
        for (Side side : Side.values()) {
            if (d.lost(side) && d.arm(side) == null) {
                return side;
            }
        }
        return null;
    }

    /** Whether this hit could take an arm: a blade, a blast, or a heavy blow. */
    static boolean maiming(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_EXPLOSION) || amount >= LOSS_HEAVY) {
            return true;
        }
        return source.getEntity() instanceof LivingEntity attacker && Gore.isBlade(attacker.getMainHandItem());
    }

    // ================================================================ fitting, modules, repair

    /**
     * Fits a {@code kind} arm on {@code side} (null: the first lost arm without one, else the weakest fitted one).
     * A better arm replaces a worse one (its modules move over as far as there's room).
     */
    public static Result fit(Player player, ShinobiData data, Kind kind, Side side) {
        ProstheticData d = data.dna().prosthetics();
        if (!d.any()) {
            return Result.NO_LOST_ARM;
        }
        if (side == null) {
            side = target(d, kind);
            if (side == null) {
                return Result.ALREADY_BETTER;
            }
        } else if (!d.lost(side)) {
            return Result.NO_LOST_ARM;
        }
        Arm old = d.arm(side);
        Kind oldKind = old == null ? null : Kind.byKey(old.kind);
        if (oldKind != null && oldKind.ordinal() >= kind.ordinal()) {
            return Result.ALREADY_BETTER;
        }
        Arm arm = new Arm(kind.key(), 100f);
        if (old != null) {
            for (String m : old.modules()) {
                if (arm.modules().size() < kind.slots) {
                    arm.addModule(m);
                }
            }
        }
        d.setArm(side, arm);
        player.sendSystemMessage(Component.translatable("message.noirm.prosthetic.fitted",
                Component.translatable("prosthetic.noirm.kind." + kind.key()),
                Component.translatable("prosthetic.noirm.side." + side.key())).withStyle(ChatFormatting.AQUA));
        player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6f, 1.4f);
        changed(player, data);
        return Result.OK;
    }

    /** Where a {@code kind} arm would go: a bare stump first, else the weakest weaker arm; null if nowhere. */
    static Side target(ProstheticData d, Kind kind) {
        Side best = null;
        int bestRank = Integer.MAX_VALUE;
        for (Side side : Side.values()) {
            if (!d.lost(side)) {
                continue;
            }
            Arm arm = d.arm(side);
            Kind k = arm == null ? null : Kind.byKey(arm.kind);
            int rank = k == null ? -1 : k.ordinal();
            if (rank < kind.ordinal() && rank < bestRank) {
                best = side;
                bestRank = rank;
            }
        }
        return best;
    }

    /** Why a scientist can't fit {@code kind} now (null if they can): no lost arm, a better arm, too few parts. */
    public static Component fitBlocker(Player player, ShinobiData data, Kind kind) {
        ProstheticData d = data.dna().prosthetics();
        if (!d.any()) {
            return Component.translatable("screen.noirm.master.why.no_lost_arm");
        }
        if (target(d, kind) == null) {
            return Component.translatable("screen.noirm.master.why.arm_better");
        }
        int have = BodyTech.count(player, BodyTech.SCIENTIFIC_PARTS.get());
        return have < kind.parts && !player.getAbilities().instabuild
                ? Component.translatable("screen.noirm.master.why.parts", kind.parts, have) : null;
    }

    /** A scientist's fitting (a master's service): takes the parts, fits the arm. */
    public static boolean fitByScientist(Player player, ShinobiData data, Kind kind) {
        if (fitBlocker(player, data, kind) != null) {
            return false;
        }
        if (!player.getAbilities().instabuild) {
            BodyTech.take(player, BodyTech.SCIENTIFIC_PARTS.get(), kind.parts);
        }
        return fit(player, data, kind, null) == Result.OK;
    }

    /** Whether any fitted arm is worn (a repair service has something to do). */
    public static boolean worn(ShinobiData data) {
        ProstheticData d = data.dna().prosthetics();
        for (Side s : Side.values()) {
            if (d.arm(s) != null && d.arm(s).integrity() < 100f) {
                return true;
            }
        }
        return false;
    }

    /** Puts {@code module} into an arm ({@code side} null: the first whole arm with room). */
    public static Result install(Player player, ShinobiData data, Module module, Side side) {
        ProstheticData d = data.dna().prosthetics();
        if (carries(d, module, false)) {
            return Result.HAS_IT;
        }
        Side into = null;
        Result why = Result.NO_ARM;
        for (Side s : Side.values()) {
            if (side != null && s != side) {
                continue;
            }
            Arm arm = d.arm(s);
            Kind kind = arm == null ? null : Kind.byKey(arm.kind);
            if (kind == null) {
                continue;
            }
            if (arm.broken()) {
                why = Result.BROKEN;
            } else if (arm.modules().size() >= kind.slots) {
                why = why == Result.BROKEN ? why : Result.NO_ROOM;
            } else {
                into = s;
                break;
            }
        }
        if (into == null) {
            return why;
        }
        d.arm(into).addModule(module.key());
        player.sendSystemMessage(Component.translatable("message.noirm.prosthetic.installed",
                Component.translatable("prosthetic.noirm.module." + module.key()),
                Component.translatable("prosthetic.noirm.side." + into.key())).withStyle(ChatFormatting.AQUA));
        player.level().playSound(null, player.blockPosition(), SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.7f, 1.6f);
        changed(player, data);
        return Result.OK;
    }

    /** Takes {@code module} out of whichever arm has it. */
    public static boolean uninstall(Player player, ShinobiData data, Module module) {
        ProstheticData d = data.dna().prosthetics();
        for (Side s : Side.values()) {
            Arm arm = d.arm(s);
            if (arm != null && arm.removeModule(module.key())) {
                changed(player, data);
                return true;
            }
        }
        return false;
    }

    /** Restores {@code amount} integrity to every fitted arm. Returns false if they were all whole. */
    public static boolean repair(Player player, ShinobiData data, float amount) {
        ProstheticData d = data.dna().prosthetics();
        boolean any = false;
        for (Side s : Side.values()) {
            Arm arm = d.arm(s);
            if (arm != null && arm.integrity() < 100f) {
                arm.setIntegrity(arm.integrity() + amount);
                any = true;
            }
        }
        if (any) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 0.7f, 1.2f);
            changed(player, data);
        }
        return any;
    }

    /** Sets every fitted arm's integrity (commands). */
    public static void setIntegrity(Player player, ShinobiData data, float value) {
        ProstheticData d = data.dna().prosthetics();
        for (Side s : Side.values()) {
            if (d.arm(s) != null) {
                d.arm(s).setIntegrity(value);
            }
        }
        changed(player, data);
    }

    /** Wears every fitted arm by {@code amount} (times its kind's wear); an arm that hits 0 breaks. */
    public static void wear(Player player, ShinobiData data, float amount) {
        ProstheticData d = data.dna().prosthetics();
        boolean broke = false, any = false;
        for (Side s : Side.values()) {
            Arm arm = d.arm(s);
            Kind kind = arm == null ? null : Kind.byKey(arm.kind);
            if (kind == null || arm.broken()) {
                continue;
            }
            arm.setIntegrity(arm.integrity() - amount * kind.wear);
            any = true;
            if (arm.broken()) {
                broke = true;
                player.sendSystemMessage(Component.translatable("message.noirm.prosthetic.broke",
                        Component.translatable("prosthetic.noirm.side." + s.key())).withStyle(ChatFormatting.RED));
            }
        }
        if (broke) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1f, 0.6f);
            changed(player, data); // perks drop to a stump's, the client sees it
        } else if (any) {
            data.markDirty();
        }
    }

    /** A module jutsu went off: it wears the arm a little (JutsuCaster.afterCast). */
    public static void onJutsuCast(Player player, ResourceLocation id) {
        if (Module.byJutsu(id) != null) {
            ShinobiCapability.get(player).ifPresent(data -> wear(player, data, MODULE_WEAR));
        }
    }

    /** Amado's lab child (births/amado_lab_child.json): born without the right arm, his best one in its place. */
    public static void bornWith(Player player, ShinobiData data) {
        ProstheticData d = data.dna().prosthetics();
        d.setLost(Side.RIGHT, true);
        Arm arm = new Arm(Kind.SCIENTIFIC.key(), 100f);
        arm.addModule(Module.BLADE.key());
        d.setArm(Side.RIGHT, arm);
        changed(player, data);
    }

    // ================================================================ events

    /** Before armor: the absorber drinks an elemental jutsu. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide() || event.getAmount() <= 0f) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !carries(data.dna().prosthetics(), Module.ABSORB, true)
                || com.noirm.traits.HitNature.of(event.getSource()) == null || player.getRandom().nextFloat() >= ABSORB_CHANCE) {
            return;
        }
        float amount = event.getAmount();
        event.setCanceled(true);
        data.setChakra(Math.min(data.getMaxChakra(), data.getChakra() + amount * ABSORB_CHAKRA));
        player.displayClientMessage(Component.translatable("message.noirm.prosthetic.absorbed").withStyle(ChatFormatting.AQUA), true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.6f, 1.8f);
        if (player.level() instanceof ServerLevel level) {
            com.noirm.vfx.Vfx.burst(level, com.noirm.vfx.Vfx.smoke(0x6FD3FF, 0.3f, 12), player.position().add(0, 1.2, 0), 8, 0.25, 0.02);
        }
        wear(player, data, ABSORB_WEAR);
        data.markPowersDirty();
    }

    /** After armor: wear on fitted arms, and a deadly hit may take an arm. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void damaged(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !(player.level() instanceof ServerLevel level) || event.getAmount() <= 0f) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        float amount = event.getAmount();
        if (data.dna().prosthetics().any()) {
            wear(player, data, amount * WEAR_PER_DAMAGE);
        }
        float after = player.getHealth() - amount;
        if (after <= 0f || after > player.getMaxHealth() * LOSS_HEALTH || !Gore.enabled(level) || !maiming(event.getSource(), amount)
                || player.getAbilities().invulnerable || com.noirm.mission.Exams.inExam(player)) {
            return; // (an exam fight never maims)
        }
        if (player.getRandom().nextFloat() < LOSS_CHANCE * Gore.intensity()) {
            ProstheticData d = data.dna().prosthetics();
            Side side = player.getRandom().nextBoolean() ? Side.LEFT : Side.RIGHT;
            if (d.lost(side)) {
                side = side == Side.LEFT ? Side.RIGHT : Side.LEFT;
            }
            if (!d.lost(side)) {
                loseArm(player, data, side);
            }
        }
    }
}
