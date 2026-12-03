package com.noirm.jiraiya;

import com.noirm.Noirm;
import com.noirm.jutsu.JutsuContext;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.senjutsu.Meditation;
import com.noirm.senjutsu.Sage;
import com.noirm.senjutsu.SageMode;
import com.noirm.summon.SummonRegistry;
import com.noirm.summon.SummonWorld;
import com.noirm.summon.Toad;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Toad Sage Mode, Jiraiya's way (wave "Jiraiya", docs/WAVE_JIRAIYA.md): learned on Mount Myōboku with the two elder
 * toads at the elders' seat. It's the Stone Hermit's nature meter and petrification ({@link Sage}), with three toad
 * touches:
 * <ul>
 *   <li><b>Toad oil</b> (the crutch): drink it for {@link #OIL_ENERGY} nature energy at once and half the
 *       petrification for {@link #OIL_TICKS} ticks.</li>
 *   <li><b>The elders' whack:</b> turned to stone near an elder (as Jiraiya's pupil) or your own toad partner, you're
 *       knocked free: it costs {@link #WHACK_HEALTH} of your health and ends the mode.</li>
 *   <li><b>Imperfect:</b> while training (chapter "stillness") you can draw past your limit, as the hermit's opened
 *       students do; once learned, the meter stops at your limit and Toad Sage Mode works like Sage Mode.</li>
 * </ul>
 * The elders appear at the seat when a player comes near ({@link #ELDER_RANGE}); walking onto the seat (or reverse
 * summoning) counts as arriving at Myōboku ({@code myoboku}).
 */
public final class ToadSage {
    public static final ResourceLocation TOAD_SAGE_MODE = Noirm.id("senjutsu/toad_sage_mode");
    public static final ResourceKey<Biome> MYOBOKU_BIOME = ResourceKey.create(Registries.BIOME, Noirm.id("myoboku"));
    public static final String OIL_TAG = "noirm_toad_oil";
    public static final int OIL_TICKS = 20 * 60 * 5;
    public static final float OIL_ENERGY = 20f;
    public static final float OIL_PETRIFY = 0.5f;
    public static final float WHACK_HEALTH = 0.15f;
    public static final double ELDER_RANGE = 48, ELDER_GUIDE = 16, PARTNER_RESCUE = 16, ELDER_RESCUE = 32;
    public static final String TRAINING_ARC = "stillness";

    private ToadSage() {}

    // ================================================================ the path

    /** Learned Toad Sage Mode (Jiraiya's chapter). */
    public static boolean learned(ShinobiData data) {
        return data.jutsu().knows(TOAD_SAGE_MODE);
    }

    /** In Jiraiya's stillness chapter right now: drawing past the limit is allowed (and dangerous). */
    public static boolean training(ShinobiData data) {
        ApprenticeRecord rec = data.masters().apprenticeIfAny(Jiraiya.ID.toString());
        return rec != null && TRAINING_ARC.equals(rec.arc);
    }

    public static boolean oiled(Player player) {
        return player.getPersistentData().getLong(OIL_TAG) > player.level().getGameTime();
    }

    /** Petrification gain multiplier: halved under the oil. */
    public static float petrifyFactor(Player player) {
        return oiled(player) ? OIL_PETRIFY : 1f;
    }

    public static void drinkOil(ServerPlayer player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        data.senjutsu().setNatureEnergy(Math.min(Meditation.NATURE_MAX, data.senjutsu().natureEnergy() + OIL_ENERGY));
        player.getPersistentData().putLong(OIL_TAG, player.level().getGameTime() + OIL_TICKS);
        player.level().playSound(null, player.blockPosition(), SoundEvents.HONEY_DRINK, SoundSource.PLAYERS, 1f, 0.8f);
        player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1, player.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
        player.displayClientMessage(Component.translatable("message.noirm.toad_oil.drunk", OIL_TICKS / 1200).withStyle(ChatFormatting.GREEN), true);
        Apprentices.progress(player, "toad_oil", 1f);
        data.markDirty();
        Sage.sync(player, data);
    }

    /** The toad_sage_mode jutsu: Sage Mode the toad way (NPCs: the look and the power, from the boss phases). */
    public static void cast(JutsuContext ctx) {
        if (ctx.caster() instanceof Player player) {
            if (!SageMode.isActive(player)) {
                player.displayClientMessage(Component.translatable("message.noirm.toad_sage.imperfect").withStyle(ChatFormatting.GREEN), true);
            }
            SageMode.toggle(player);
        } else {
            ctx.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, ctx.caster().getX(), ctx.caster().getY() + 1, ctx.caster().getZ(), 40, 0.5, 0.8, 0.5, 0.05);
        }
    }

    // ================================================================ rescue from the stone

    /** Who can whack {@code player} free of the stone: an elder (for Jiraiya's pupils) or their own partner. Null if none. */
    public static Toad rescuer(Player player, ShinobiData data) {
        boolean pupil = data.masters().passed(Jiraiya.ID.toString());
        List<Toad> near = player.level().getEntitiesOfClass(Toad.class, player.getBoundingBox().inflate(ELDER_RESCUE), Toad::isAlive);
        for (Toad t : near) {
            if (t.kind().elder() && pupil) {
                return t;
            }
            if (t.kind() == Toad.Kind.PARTNER && t.isOwnedBy(player) && t.distanceTo(player) <= PARTNER_RESCUE) {
                return t;
            }
        }
        return null;
    }

    // ================================================================ Myōboku and the elders

    /** Every few seconds per player: arrival at Myōboku, the elders at the seat, the stillness drill. */
    static void playerTick(ServerPlayer player, ShinobiData data) {
        ServerLevel level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD) {
            return;
        }
        BlockPos seat = SummonWorld.of(level).known(SummonWorld.MYOBOKU);
        if (seat == null && level.getBiome(player.blockPosition()).is(MYOBOKU_BIOME)) {
            seat = seatAt(level, player.blockPosition());
            if (seat != null) {
                SummonWorld.of(level).set(SummonWorld.MYOBOKU, seat);
            }
        }
        if (seat != null && seat.distSqr(player.blockPosition()) <= ELDER_RANGE * ELDER_RANGE) {
            ensureElders(level, seat);
            if (seat.distSqr(player.blockPosition()) <= 24 * 24) {
                Apprentices.progress(player, "myoboku", 1f);
            }
        }
        // stillness: holding your nature energy at the edge of your limit, near an elder
        if (Meditation.isMeditating(player) && data.senjutsu().natureEnergy() >= Sage.safeLimit(data) * 0.9f && nearElder(player, ELDER_GUIDE)) {
            Apprentices.progress(player, "sage_hold", 5f);
        }
        if (Meditation.isMeditating(player)) {
            Apprentices.progress(player, "still", 5f);
        }
    }

    /** The elders' seat whose structure {@code pos} stands in (its centre), or null. */
    public static BlockPos seatAt(ServerLevel level, BlockPos pos) {
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(SummonWorld.ELDERS);
        if (structure == null) {
            return null;
        }
        var start = level.structureManager().getStructureWithPieceAt(pos, structure);
        if (!start.isValid()) {
            return null;
        }
        var box = start.getBoundingBox();
        return new BlockPos(box.getCenter().getX(), box.minY() + 6, box.getCenter().getZ());
    }

    public static boolean nearElder(Player player, double range) {
        return !player.level().getEntitiesOfClass(Toad.class, player.getBoundingBox().inflate(range), t -> t.kind().elder()).isEmpty();
    }

    /** The two elders on the seat (made if they aren't there). */
    public static List<Toad> ensureElders(ServerLevel level, BlockPos seat) {
        List<Toad> elders = level.getEntitiesOfClass(Toad.class, new AABB(seat).inflate(24), t -> t.kind().elder());
        if (elders.size() >= 2) {
            return elders;
        }
        boolean hasM = elders.stream().anyMatch(t -> t.kind() == Toad.Kind.ELDER_M);
        boolean hasF = elders.stream().anyMatch(t -> t.kind() == Toad.Kind.ELDER_F);
        if (!hasM) {
            elders.add(spawnElder(level, seat.offset(-1, 1, -6), Toad.Kind.ELDER_M));
        }
        if (!hasF) {
            elders.add(spawnElder(level, seat.offset(1, 1, -6), Toad.Kind.ELDER_F));
        }
        return elders;
    }

    private static Toad spawnElder(ServerLevel level, BlockPos at, Toad.Kind kind) {
        Toad toad = NoirmEntities.MYOBOKU_TOAD.get().create(level);
        if (toad == null) {
            return null;
        }
        BlockPos ground = at;
        for (int i = 0; i < 6 && !level.getBlockState(ground).isAir(); i++) {
            ground = ground.above();
        }
        toad.moveTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, 180f, 0f);
        toad.setKind(kind);
        toad.setPersistenceRequired();
        toad.setCustomName(Component.translatable("entity.noirm.toad." + kind.id()));
        toad.setCustomNameVisible(true);
        level.addFreshEntity(toad);
        return toad;
    }

    /** A pupil talks to an elder: they explain the training and hand over a bottle of oil a day. */
    public static void talkToElder(ServerPlayer player, Toad elder) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        String who = elder.kind().id();
        Component name = Component.translatable("entity.noirm.toad." + who).withStyle(ChatFormatting.GREEN);
        String line;
        if (!data.masters().passed(Jiraiya.ID.toString())) {
            line = "stranger";
        } else if (training(data)) {
            line = "training";
            ApprenticeRecord rec = Apprentices.record(data, Jiraiya.ID);
            long today = Apprentices.day(player.level());
            if (rec.flagInt("oil_day") != today || !rec.flags.containsKey("oil_day")) {
                rec.setFlag("oil_day", today);
                ItemStack oil = new ItemStack(SummonRegistry.TOAD_OIL.get(), 2);
                if (!player.getInventory().add(oil)) {
                    player.drop(oil, false);
                }
                line = "oil";
            }
        } else if (learned(data)) {
            line = "sage";
        } else {
            line = "pupil";
        }
        player.sendSystemMessage(Component.translatable("apprentice.noirm.says", name,
                Component.translatable("toad.noirm." + who + "." + line)).withStyle(ChatFormatting.WHITE));
        elder.playAction(Toad.ACT_CROAK);
        elder.playSound(SoundEvents.FROG_AMBIENT, 1f, 1.3f);
    }

    /** For tests and the command: a pocket seat with its elders at {@code at}. */
    public static BlockPos buildSeat(ServerLevel level, BlockPos at) {
        BlockPos seat = SummonWorld.buildPocketSeat(level, at);
        SummonWorld.of(level).set(SummonWorld.MYOBOKU, seat);
        ensureElders(level, seat);
        return seat;
    }

    /** Whether {@code pos} is within reach of Myōboku's seat. */
    public static boolean atMyoboku(ServerLevel level, Vec3 pos) {
        BlockPos seat = SummonWorld.of(level).known(SummonWorld.MYOBOKU);
        return seat != null && seat.distToCenterSqr(pos) < 64 * 64;
    }
}
