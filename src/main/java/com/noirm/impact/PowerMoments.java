package com.noirm.impact;

import com.noirm.Noirm;
import com.noirm.combat.CombatAnimated;
import com.noirm.network.CombatClientPackets.PlayAnimation;
import com.noirm.network.NoirmNetwork;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * Power moments (docs/WAVE_UNIQUE_RUNS.md, wave 2): a form switching on is an event. A shockwave in the form's
 * colours, the ground kicked up, a boom, the body thrown open ({@code power_up}), the ninjas near flinching back a
 * step; on the clients near, the view punches out, and for the big ones the sky turns (red for the beast's cloak at
 * two tails and the curse mark's second stage, gold for Sage Mode). The first time a character ever takes a form,
 * its name is inked across their screen with an impact frame. Letting a form go costs: steam off the skin, a heavy
 * breath, a knee on the ground ({@code form_exhale}). The Gates never shake the camera (the owner's ask).
 */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class PowerMoments {
    /** Every form that has a moment: its id (lang {@code moment.noirm.<id>}), sky tint, and whether it shakes. */
    public enum Form {
        GATES(0, false), SAGE(0xE0B030, true), CLOAK(0xA01010, true), CURSE_MARK(0x6A0A1E, true), JUGO(0, true),
        KAMA(0, true), LAST_STAND(0, true), LIGHTNING_ARMOR(0, true), LAVA_ARMOR(0, true), AKIMICHI(0, true),
        SURGE(0, true), MONSTER(0x2A0006, true), UNRIVALLED_STRENGTH(0, true);

        private final int sky;
        private final boolean shake;

        Form(int sky, boolean shake) {
            this.sky = sky;
            this.shake = shake;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The sky's tint at {@code stage} (0 = none): the cloak and the mark only turn it red from stage 2. */
        public int skyAt(int stage) {
            return switch (this) {
                case CLOAK, CURSE_MARK, MONSTER -> stage >= 2 ? sky : 0;
                default -> sky;
            };
        }

        public boolean shakes() {
            return shake;
        }

        /**
         * Whether the moment throws its rings on the ground and its flash. Not for the beast cloak (the owner,
         * 2026-12-14: the circle on transforming goes; the cloak's own flames carry it).
         */
        public boolean rings() {
            return this != CLOAK;
        }

        public static Form byId(String id) {
            for (Form f : values()) {
                if (f.id().equals(id)) {
                    return f;
                }
            }
            return null;
        }
    }

    public static final ResourceLocation POWER_UP = Noirm.id("power_up");
    public static final ResourceLocation EXHALE = Noirm.id("form_exhale");
    public static final int POWER_UP_TICKS = 32, EXHALE_TICKS = 36;
    /** Ninjas this close flinch back. */
    public static final double FLINCH_RADIUS = 8;
    /** Players this close see the moment. */
    public static final double SEND_RADIUS = 64;
    /** Persisted NBT (kept through death): the forms this character has taken at least once. */
    public static final String SEEN_TAG = "noirm_power_moments";

    private static int played, exhaled;

    private PowerMoments() {}

    /**
     * A mode switched on (ModeSystem.toggle): a gate is always a moment (its number the stage); other modes when their
     * JSON names one, {@code "moment": "jugo"} or {@code "jugo:2"} for a stage.
     */
    public static void mode(LivingEntity entity, int gate, String moment, Vfx.Palette palette) {
        Parsed p = parse(gate, moment);
        if (p != null) {
            play(entity, p.form(), p.stage(), palette);
        }
    }

    /** A mode let go by its user or its time (not replaced by another): the exhaustion, if it was a form. */
    public static void modeEnded(LivingEntity entity, int gate, String moment, Vfx.Palette palette) {
        Parsed p = parse(gate, moment);
        if (p != null) {
            exhausted(entity, p.form(), palette);
        }
    }

    private record Parsed(Form form, int stage) {}

    private static Parsed parse(int gate, String moment) {
        if (gate > 0) {
            return new Parsed(Form.GATES, gate);
        }
        if (moment == null || moment.isBlank()) {
            return null;
        }
        int colon = moment.indexOf(':');
        Form form = Form.byId(colon < 0 ? moment : moment.substring(0, colon));
        int stage = 1;
        if (colon >= 0) {
            try {
                stage = Integer.parseInt(moment.substring(colon + 1));
            } catch (NumberFormatException ignored) {
                // keep stage 1
            }
        }
        return form == null ? null : new Parsed(form, stage);
    }

    /** The moment itself: {@code entity} takes {@code form} at {@code stage}, in {@code palette}'s colours. */
    public static void play(LivingEntity entity, Form form, int stage, Vfx.Palette palette) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        played++;
        Vec3 feet = entity.position();
        Vec3 chest = feet.add(0, entity.getBbHeight() * 0.6, 0);
        float size = 1f + 0.15f * Math.min(stage, 9);
        if (form.rings()) {
            Vfx.shockwave(level, feet.add(0, 0.1, 0), palette, 3.5f * size);
            Vfx.shockwave(level, feet.add(0, 0.3, 0), palette, 2f * size);
            Vfx.flash(level, chest, palette, 1.8f * size);
        }
        var line = com.noirm.vfx.ink.InkLook.of(palette);
        if (form == Form.LIGHTNING_ARMOR) { // it strikes out of them
            for (int i = 0; i < 6; i++) {
                double g = i * 1.05 + level.random.nextDouble();
                Vec3 out = new Vec3(Math.cos(g) * 1.6, 0.6 + level.random.nextDouble() * 2.4, Math.sin(g) * 1.6);
                com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.BOLT, line).at(chest).to(chest.add(out)).size(0.13).wide(0.9).power(1).life(13).send(level);
            }
            com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.FORKS, line).at(feet).size(4 * size).wide(9).life(14).send(level);
        }
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.LINES_UP, line).at(feet).size(3.4 * size).wide(1.5 * size).edge(palette.mid()).life(26).send(level);
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.SKIRT, com.noirm.vfx.ink.InkLook.SMOKE).at(feet).size(2.6 * size).wide(1).life(32).send(level);
        var ground = level.getBlockState(entity.blockPosition().below());
        if (!ground.isAir()) { // the ground kicked up around the feet
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), feet.x, feet.y + 0.2, feet.z,
                    Math.round(30 * size), 1.6 * size, 0.1, 1.6 * size, 0.35);
        }
        level.playSound(null, feet.x, feet.y, feet.z, NoirmSounds.POWER_BURST.get(), SoundSource.PLAYERS, 1.4f, 1.05f - 0.03f * Math.min(stage, 8));
        flinch(level, entity, size);
        animate(entity, POWER_UP, POWER_UP_TICKS);
        boolean first = entity instanceof Player player && firstTime(player, form);
        if (first) {
            level.playSound(null, feet.x, feet.y, feet.z, NoirmSounds.POWER_RISE.get(), SoundSource.PLAYERS, 1.2f, 1f);
        }
        NoirmNetwork.sendNear(level, chest, SEND_RADIUS, new ImpactPackets.Moment(entity.getId(), form.id(), stage, palette.mid(),
                form.skyAt(stage), first, form.shakes(), false));
    }

    /** The form let go: steam off the skin, a heavy breath out, down on one knee for a moment. */
    public static void exhausted(LivingEntity entity, Form form, Vfx.Palette palette) {
        if (!(entity.level() instanceof ServerLevel level) || !entity.isAlive()) {
            return;
        }
        exhaled++;
        Vec3 feet = entity.position();
        level.playSound(null, feet.x, feet.y, feet.z, NoirmSounds.POWER_EXHALE.get(), SoundSource.PLAYERS, 1f, 1f);
        animate(entity, EXHALE, EXHALE_TICKS);
        NoirmNetwork.sendNear(level, feet, SEND_RADIUS / 2, new ImpactPackets.Moment(entity.getId(), form.id(), 0, palette.mid(), 0,
                false, false, true));
    }

    /** A form's usual colours, for {@code /noirm feel moment} (the real moments pass the user's own). */
    public static Vfx.Palette palette(Form form) {
        return switch (form) {
            case GATES -> new Vfx.Palette(0xE8FFE8, 0x40D070, 0x0A3018, 0xB0FFC0);
            case SAGE -> com.noirm.senjutsu.SageMode.PALETTE;
            case CLOAK -> new Vfx.Palette(0xFFF0B0, 0xFF5A10, 0x7A1A00);
            case CURSE_MARK -> com.noirm.orochimaru.CurseMark.MARK_PALETTE;
            case JUGO, SURGE -> new Vfx.Palette(0xFFF0D0, 0xE07A20, 0x3A1A08, 0x60E0C0);
            case KAMA -> new Vfx.Palette(0xF2E9FF, 0x7A3FB0, 0x1A0A2A, 0xC9A0FF);
            case LAST_STAND -> new Vfx.Palette(0xE8FFFF, 0x40C8E0, 0x0A2A30, 0xFFFFFF);
            case LIGHTNING_ARMOR -> Vfx.palette(com.noirm.clan.Nature.LIGHTNING);
            case LAVA_ARMOR -> Vfx.palette(com.noirm.clan.Nature.LAVA);
            case AKIMICHI -> new Vfx.Palette(0xFFE0D0, 0xE03020, 0x5A1008, 0xFF8060);
            case MONSTER -> com.noirm.combat.GarouStyle.PALETTE;
            case UNRIVALLED_STRENGTH -> com.noirm.vfx.Vfx.palette(com.noirm.clan.Nature.BOIL);
        };
    }

    /** The curse mark's second stage burns out: the exhaustion. */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onEffectExpired(net.minecraftforge.event.entity.living.MobEffectEvent.Expired event) {
        var inst = event.getEffectInstance();
        if (inst != null && inst.getEffect() == com.noirm.orochimaru.OrochimaruRegistry.CURSE_MARK_2.get()) {
            exhausted(event.getEntity(), Form.CURSE_MARK, com.noirm.orochimaru.CurseMark.MARK_PALETTE);
        }
    }

    /** Ninjas (not players) near the moment are pushed back a step and turn to look. */
    private static void flinch(ServerLevel level, LivingEntity center, float size) {
        double r = FLINCH_RADIUS * Math.min(1.5f, size);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, center.getBoundingBox().inflate(r),
                e -> e != center && e.isAlive() && !(e instanceof Player) && e.distanceToSqr(center) <= r * r)) {
            Vec3 away = e.position().subtract(center.position()).multiply(1, 0, 1);
            double d = Math.max(0.5, away.length());
            Vec3 push = away.normalize().scale(0.55 * (1 - d / (r + 1)) + 0.15);
            e.push(push.x, 0.18, push.z);
            e.hurtMarked = true;
            if (e instanceof Mob mob) {
                mob.getLookControl().setLookAt(center, 60f, 60f);
            }
        }
    }

    private static void animate(LivingEntity entity, ResourceLocation animation, int ticks) {
        if (entity instanceof Player) {
            NoirmNetwork.sendToTrackingAndSelf(entity, new PlayAnimation(entity.getId(), animation, ticks));
        } else if (entity instanceof CombatAnimated animated) {
            animated.playCombatAnimation(animation, ticks);
        }
    }

    // ---------------------------------------------------------------- the first time

    /** Marks {@code form} as taken by {@code player}; true if it was the first time ever. */
    public static boolean firstTime(Player player, Form form) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag seen = persisted.getCompound(SEEN_TAG);
        if (seen.getBoolean(form.id())) {
            return false;
        }
        seen.putBoolean(form.id(), true);
        persisted.put(SEEN_TAG, seen);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        return true;
    }

    /** Has {@code player} ever taken {@code form}? */
    public static boolean seen(Player player, Form form) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(SEEN_TAG).getBoolean(form.id());
    }

    /** Forgets every form {@code player} has taken (so the title cards show again: {@code /noirm feel forget}). */
    public static void forget(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.remove(SEEN_TAG);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    /** How many moments and exhalations played since {@link #resetCounts()} (game tests). */
    public static int[] counts() {
        return new int[]{played, exhaled};
    }

    public static void resetCounts() {
        played = 0;
        exhaled = 0;
    }
}
