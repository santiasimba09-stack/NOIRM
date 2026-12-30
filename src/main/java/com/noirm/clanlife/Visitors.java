package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.bounty.BingoEvents;
import com.noirm.dojutsu.EyeArtPackets;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.MangekyoNpcs;
import com.noirm.dojutsu.MangekyoPattern;
import com.noirm.entity.SparringNinja;
import com.noirm.living.history.NamedUchiha;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.network.NoirmNetwork;
import com.noirm.world.Land;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * A well known Uchiha who has come to talk to one player and not to fight: they stand where they are put, nothing hurts
 * them, they aren't saved with the world, and they leave the way they came. What each of them wants is in
 * {@link NightVisits}, {@link RiverMeeting} and {@link WithoutTheMask}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Visitors {
    public static final String ITACHI = "itachi", SHISUI = "shisui", OBITO = "obito";
    private static final String TAG = "NoirmVisitor", HOST = "NoirmVisitorHost";

    /** What happens when their host speaks to one, or strikes one ({@code struck}). */
    interface Word {
        void said(ServerPlayer player, SparringNinja who, boolean struck);
    }

    private static final Map<String, Word> WORDS = new HashMap<>();

    static {
        WORDS.put(ITACHI, NightVisits::spoken);
        WORDS.put(SHISUI, RiverMeeting::spoken);
        WORDS.put(OBITO, WithoutTheMask::spoken);
    }

    private Visitors() {}

    /** Their page in the bingo book, or null while nobody has heard of them yet. */
    static BingoEntry page(ServerLevel level, String id) {
        return BingoBook.get(level.getServer()).entries().stream().filter(e -> NamedUchiha.ROLE.equals(e.role) && e.roleData.equals(id)).findFirst().orElse(null);
    }

    /** Is {@code id} alive and at large in this world (or not heard of yet, in a world that has legends)? */
    public static boolean about(ServerLevel level, String id) {
        BingoEntry e = page(level, id);
        return e == null ? BingoBook.legendCount() > 0 : e.active();
    }

    /** Whose page is {@code ninja}'s? One of the ids above, or "". */
    static String who(Entity ninja) {
        if (!(ninja instanceof SparringNinja n) || n.getServer() == null) {
            return "";
        }
        int page = BingoEvents.entryId(n);
        BingoEntry e = page < 0 ? null : BingoBook.get(n.getServer()).find(page);
        return e != null && NamedUchiha.ROLE.equals(e.role) ? e.roleData : "";
    }

    /** {@code id} stands at {@code at} and looks at {@code host}. Null when there is no such body to be had. */
    static SparringNinja come(ServerPlayer host, String id, Vec3 at) {
        ServerLevel level = host.serverLevel();
        BingoEntry page = page(level, id);
        SparringNinja roaming = page == null ? null : BingoEvents.body(page);
        if (roaming != null && roaming.getTarget() == null) {
            roaming.discard(); // they are here now
        }
        SparringNinja n = ClanPeople.make(level, ClanGrounds.UCHIHA, BlockPos.containing(at), 200);
        if (n == null) {
            return null;
        }
        n.setSharinganStage(EyeData.MAX_STAGE);
        MangekyoPattern own = MangekyoPattern.byCanon(id);
        MangekyoNpcs.makeMangekyo(n, level.getRandom(), own == null ? MangekyoPattern.roll(level.getRandom()) : own);
        NamedUchiha.dress(n, id);
        n.moveTo(at.x, at.y, at.z, 0, 0);
        n.getPersistentData().putString(TAG, id);
        n.getPersistentData().putUUID(HOST, host.getUUID());
        still(n, true);
        n.setPersistenceRequired();
        face(n, host.getEyePosition());
        return level.addFreshEntity(n) ? n : null;
    }

    /** {@code still}: a visitor again (nothing hurts them); otherwise they move and fight like anybody. */
    static void still(SparringNinja n, boolean still) {
        n.setNoAi(still);
        n.setInvulnerable(still);
        if (still) {
            n.stopFighting();
            n.setDeltaMovement(Vec3.ZERO);
        }
    }

    public static boolean isVisitor(Entity entity) {
        return entity instanceof SparringNinja && entity.getPersistentData().contains(TAG);
    }

    static boolean here(SparringNinja n) {
        return n != null && n.isAlive() && !n.isRemoved();
    }

    /** Turns {@code n} to look at {@code at}: the body too. */
    static void face(SparringNinja n, Vec3 at) {
        look(n, at);
        n.setYRot(n.getYHeadRot());
        n.setYBodyRot(n.getYHeadRot());
    }

    /** Only the head follows. */
    static void look(SparringNinja n, Vec3 at) {
        Vec3 d = at.subtract(n.getEyePosition());
        n.setYHeadRot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f);
        n.setXRot((float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG));
    }

    /** They come apart into crows, and are gone. */
    static void crowsAway(SparringNinja n) {
        if (here(n) && n.level() instanceof ServerLevel level) {
            crows(level, n.position().add(0, 1, 0), n.position().add(0, 16, 0), 26);
            n.discard();
        }
    }

    static void crows(ServerLevel level, Vec3 from, Vec3 to, int count) {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(from) < 96 * 96) {
                NoirmNetwork.sendToPlayer(p, new EyeArtPackets.Crows(from, to, count));
            }
        }
        level.playSound(null, from.x, from.y, from.z, SoundEvents.PHANTOM_FLAP, SoundSource.NEUTRAL, 1f, 0.7f);
    }

    /**
     * Ground to stand on {@code near}..{@code far} blocks from {@code player}, about level with them and in their sight;
     * {@code ahead}: in front of them first. Null when there is none.
     */
    static Vec3 place(ServerPlayer player, double near, double far, boolean ahead) {
        ServerLevel level = player.serverLevel();
        for (int i = 0; i < 40; i++) {
            double spread = ahead ? 25 + i * 4 : 180;
            double yaw = Math.toRadians(player.getYRot() + (level.random.nextDouble() * 2 - 1) * spread);
            double r = near + level.random.nextDouble() * (far - near);
            Vec3 at = stand(level, player.position().add(-Math.sin(yaw) * r, 0, Math.cos(yaw) * r));
            if (at != null && level.clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(), at.add(0, 1.5, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
                return at;
            }
        }
        return null;
    }

    /** The floor within three blocks up or down of {@code at}, dry and with room for a body; or null. */
    static Vec3 stand(ServerLevel level, Vec3 at) {
        BlockPos base = BlockPos.containing(at);
        for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3}) {
            BlockPos p = base.above(dy);
            if (Land.ready(level, p) && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP) && level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                    && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty() && level.getFluidState(p).isEmpty()) {
                return new Vec3(at.x, p.getY(), at.z);
            }
        }
        return null;
    }

    /** Night enough for quiet talk. */
    static boolean dark(ServerLevel level) {
        long t = level.getDayTime() % 24000;
        return t > 13600 && t < 22400;
    }

    /** They follow {@code player} from now on; nobody hunts them any more. False when there's no room in the crew. */
    static boolean walksWith(ServerPlayer player, SparringNinja n, String id) {
        n.getPersistentData().remove(TAG);
        if (!Crew.recruit(player, n)) {
            n.getPersistentData().putString(TAG, id);
            return false;
        }
        still(n, false);
        BingoBook book = BingoBook.get(player.server);
        BingoEntry page = page(player.serverLevel(), id);
        if (page != null) {
            page.status = BingoEntry.Status.CLAIMED;
            page.claimedBy = com.noirm.creator.NinjaNames.of(player);
            page.claimedAt = player.level().getGameTime();
            page.entity = null;
            book.setDirty();
        }
        n.setRespect(Math.max(n.respect(), 65));
        WorldNews.post(player.server, NewsTier.REGIONAL, "visitor.noirm.news", n.getDisplayName(), player.getDisplayName());
        return true;
    }

    // ================================================================ events

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void visitorSpokenTo(PlayerInteractEvent.EntityInteract event) {
        if (isVisitor(event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (event.getHand() == InteractionHand.MAIN_HAND) {
                word(event.getEntity(), (SparringNinja) event.getTarget(), false);
            }
        }
    }

    @SubscribeEvent
    public static void visitorStruck(AttackEntityEvent event) {
        if (isVisitor(event.getTarget()) && event.getTarget().isInvulnerable()) {
            event.setCanceled(true);
            word(event.getEntity(), (SparringNinja) event.getTarget(), true);
        }
    }

    private static void word(net.minecraft.world.entity.player.Player by, SparringNinja n, boolean struck) {
        if (by instanceof ServerPlayer player && n.getPersistentData().hasUUID(HOST) && player.getUUID().equals(n.getPersistentData().getUUID(HOST))) {
            Word word = WORDS.get(n.getPersistentData().getString(TAG));
            if (word != null) {
                word.said(player, n, struck);
            }
        }
    }

    /** Nobody who was only visiting is still there after the world was closed. */
    @SubscribeEvent
    public static void visitorFromLastTime(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && !event.getLevel().isClientSide() && isVisitor(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** Somebody who teaches you doesn't hunt you when you meet them on the road (unless you start it). */
    @SubscribeEvent
    public static void teacherOnTheRoad(LivingChangeTargetEvent event) {
        if (event.getNewTarget() instanceof ServerPlayer player && event.getEntity() instanceof SparringNinja n && n.getLastHurtByMob() != player && !who(n).isEmpty() && friend(player, who(n))) {
            event.setCanceled(true);
        }
    }

    private static boolean friend(ServerPlayer player, String id) {
        return switch (id) {
            case ITACHI -> NightVisits.stage(player) >= NightVisits.PUPIL;
            case SHISUI -> RiverMeeting.stage(player) >= RiverMeeting.SAVED;
            case OBITO -> WithoutTheMask.stage(player) >= WithoutTheMask.SPOKE;
            default -> false;
        };
    }
}
