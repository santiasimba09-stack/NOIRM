package com.noirm.orochimaru;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.genjutsu.GenjutsuMinds;
import com.noirm.player.ShinobiCapability;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.TrainingSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The Sound Four, his lab guards (docs/WAVE_OROCHIMARU.md), each a mini-boss with a gimmick and a curse mark of their
 * own (level 1 under {@link #MARK_1}, level 2 under {@link #MARK_2} health):
 * <ul>
 *   <li><b>Tayuya</b>: her flute: a genjutsu scene and slowness on her target every {@link #GIMMICK_TICKS};</li>
 *   <li><b>Kidōmaru</b>: webs at his target's feet (cobwebs that melt away after {@link #WEB_TICKS});</li>
 *   <li><b>Sakon</b>: under half health his brother Ukon splits off him;</li>
 *   <li><b>Jirōbō</b>: big and tough; his hits drain {@link #DRAIN} chakra.</li>
 * </ul>
 * To Orochimaru's pupils they're neutral (use one to start a test duel); to everyone else, they're the dungeon.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class SoundFour {
    public static final String TAG = "noirm_sound_four";
    public static final List<String> ROLES = List.of("tayuya", "kidomaru", "sakon", "jirobo");
    public static final int GIMMICK_TICKS = 300, WEB_TICKS = 120;
    public static final float MARK_1 = 0.5f, MARK_2 = 0.2f, DRAIN = 12f;
    public static final double AGGRO = 16;

    private static final Set<SparringNinja> LIVE = java.util.Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<SparringNinja, Long> NEXT = new WeakHashMap<>();
    private static final Map<SparringNinja, Integer> MARKED = new WeakHashMap<>();
    private static final Map<BlockPos, Long> WEBS = new HashMap<>();

    private SoundFour() {}

    public static boolean is(net.minecraft.world.entity.Entity e) {
        return e instanceof SparringNinja && e.getTags().contains(TAG);
    }

    public static String role(SparringNinja n) {
        for (String r : ROLES) {
            if (n.getTags().contains(TAG + "_" + r)) {
                return r;
            }
        }
        return n.getTags().contains(TAG + "_ukon") ? "ukon" : "";
    }

    /** The four, standing guard round {@code at}. */
    public static List<SparringNinja> spawn(ServerLevel level, Vec3 at) {
        List<SparringNinja> out = new ArrayList<>();
        for (int i = 0; i < ROLES.size(); i++) {
            double a = Math.PI * 2 * i / ROLES.size();
            SparringNinja n = make(level, at.add(Math.cos(a) * 3, 0, Math.sin(a) * 3), ROLES.get(i));
            if (n != null) {
                out.add(n);
            }
        }
        return out;
    }

    static SparringNinja make(ServerLevel level, Vec3 at, String role) {
        SparringNinja n = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (n == null) {
            return null;
        }
        n.moveTo(at.x, at.y, at.z, level.getRandom().nextFloat() * 360f, 0f);
        n.finalizeSpawn(level, level.getCurrentDifficultyAt(n.blockPosition()), MobSpawnType.STRUCTURE, null, null);
        n.addTag(TAG);
        n.addTag(TAG + "_" + role);
        n.setPersistenceRequired();
        n.setCustomName(Component.translatable("entity.noirm.sound_four." + role).withStyle(ChatFormatting.DARK_PURPLE));
        n.setCustomNameVisible(true);
        boolean brute = "jirobo".equals(role);
        n.setStat(TrainingSystem.Stat.SPEED, brute ? 45f : 70f);
        n.setStat(TrainingSystem.Stat.TAIJUTSU, brute ? 80f : 60f);
        n.setStat(TrainingSystem.Stat.VITALITY, brute ? 120f : 70f);
        n.setStat(TrainingSystem.Stat.DURABILITY, brute ? 90f : 40f);
        n.setHealth(n.getMaxHealth());
        n.restrictTo(BlockPos.containing(at), 12);
        level.addFreshEntity(n);
        LIVE.add(n);
        NEXT.put(n, level.getGameTime() + 100 + level.getRandom().nextInt(100));
        return n;
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || LIVE.isEmpty() || event.getServer().overworld().getGameTime() % 10 != 0) {
            return;
        }
        for (SparringNinja n : new ArrayList<>(LIVE)) {
            if (!n.isAlive() || n.isRemoved()) {
                LIVE.remove(n);
                continue;
            }
            tick(n);
        }
        long now = event.getServer().overworld().getGameTime();
        WEBS.entrySet().removeIf(e -> {
            if (now >= e.getValue()) {
                ServerLevel level = event.getServer().overworld();
                if (level.getBlockState(e.getKey()).is(Blocks.COBWEB)) {
                    level.removeBlock(e.getKey(), false);
                }
                return true;
            }
            return false;
        });
    }

    /** Every half second: hostility (not to his pupils), the marks, the gimmicks. */
    public static void tick(SparringNinja n) {
        ServerLevel level = (ServerLevel) n.level();
        long now = level.getGameTime();
        LivingEntity target = n.getTarget();
        if (target == null && !n.getTags().contains(TAG + "_duel")) {
            Player near = level.getNearestPlayer(n, AGGRO);
            if (near != null && !near.isCreative() && !near.isSpectator() && !Orochimaru.pupil(near) && n.hasLineOfSight(near)) {
                n.setTarget(near);
            }
        } else if (target instanceof Player p && Orochimaru.pupil(p) && !n.getTags().contains(TAG + "_duel")) {
            n.setTarget(null);
        }
        float health = n.getHealth() / n.getMaxHealth();
        int marked = MARKED.getOrDefault(n, 0);
        if (marked < 1 && health < MARK_1) {
            MARKED.put(n, 1);
            CurseMark.activate(n, 1);
            shout(n, "mark1");
        } else if (marked < 2 && health < MARK_2) {
            MARKED.put(n, 2);
            CurseMark.activate(n, 2);
            shout(n, "mark2");
        }
        target = n.getTarget();
        String role = role(n);
        if ("sakon".equals(role) && health < 0.5f && !n.getTags().contains(TAG + "_split")) {
            n.addTag(TAG + "_split");
            SparringNinja ukon = make(level, n.position().add(1, 0, 0), "sakon");
            if (ukon != null) {
                ukon.removeTag(TAG + "_sakon");
                ukon.addTag(TAG + "_ukon");
                ukon.setCustomName(Component.translatable("entity.noirm.sound_four.ukon").withStyle(ChatFormatting.DARK_PURPLE));
                ukon.addTag(TAG + "_split");
                ukon.setTarget(target);
                level.playSound(null, n.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.4f, 0.6f);
                shout(n, "split");
            }
        }
        if (target == null || !target.isAlive() || now < NEXT.getOrDefault(n, 0L) || n.distanceTo(target) > 14) {
            return;
        }
        NEXT.put(n, now + GIMMICK_TICKS);
        switch (role) {
            case "tayuya" -> {
                level.playSound(null, n.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.HOSTILE, 2f, 0.6f);
                level.playSound(null, n.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.HOSTILE, 2f, 0.8f);
                GenjutsuMinds.enterScene(n, target, Noirm.id("demonic_illusion"), 60, null);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            }
            case "kidomaru" -> {
                BlockPos feet = target.blockPosition();
                for (BlockPos p : new BlockPos[]{feet, feet.above(), feet.east(), feet.west(), feet.north(), feet.south()}) {
                    if (level.getBlockState(p).isAir()) {
                        level.setBlockAndUpdate(p, Blocks.COBWEB.defaultBlockState());
                        WEBS.put(p.immutable(), now + WEB_TICKS);
                    }
                }
                level.playSound(null, n.blockPosition(), SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 1.5f, 0.8f);
            }
            default -> { }
        }
    }

    private static void shout(SparringNinja n, String key) {
        Player near = n.level().getNearestPlayer(n, 24);
        if (near != null) {
            near.sendSystemMessage(Component.translatable("apprentice.noirm.says", n.getName(),
                    Component.translatable("sound_four.noirm." + role(n) + "." + key)));
        }
    }

    /** Jirōbō's hits drain chakra. */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof SparringNinja n && "jirobo".equals(role(n)) && event.getEntity() instanceof Player p) {
            ShinobiCapability.get(p).ifPresent(d -> d.setChakra(Math.max(0f, d.getChakra() - DRAIN)));
        }
    }

    /** His pupil uses one: a test duel (they yield when beaten). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!is(event.getTarget()) || !(event.getEntity() instanceof ServerPlayer player) || !Orochimaru.pupil(player)
                || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return;
        }
        SparringNinja n = (SparringNinja) event.getTarget();
        if (n.isYielded()) {
            return;
        }
        event.setCanceled(true);
        n.addTag(TAG + "_duel");
        n.setTarget(player);
        shout(n, "duel");
    }
}
