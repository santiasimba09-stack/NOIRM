package com.noirm.living.rival;

import com.noirm.ally.Crew;
import com.noirm.clanlife.Spar;
import com.noirm.creator.Kin;
import com.noirm.creator.NinjaNames;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.living.LivingData;
import com.noirm.living.Lineage;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.living.origin.LifeStory;
import com.noirm.master.Apprentices;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.TrainingSystem;
import com.noirm.world.Land;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * The friend you grew up with (docs/WAVE_ROOTS.md). For the first days they are near your family's house: you talk, you train, once a
 * day you spar. Then they leave, and from then on they are your rival ({@link Rivals}) with the same name, blood and face. How it was
 * between you (the answer to the childhood question "friend") is in everything they say. Beaten often enough, they can come home.
 */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class OldFriend {
    /** How it was between you. */
    public static final String PROMISE = "promise", QUARREL = "quarrel", SECOND = "second";
    /** Where it stands ({@link Rival#phase}): with you, against you (""), home again, at your side. */
    public static final String FRIEND = "friend", HOME = "home", CREW = "crew";
    private static final double SEEN = 56, TALK = 12;

    private OldFriend() {}

    /** A new life begins: {@code kin}'s friend is this player's rival to be. {@code bond}: the answer, or "" for nobody. */
    public static void begin(ServerPlayer player, Kin kin, String bond) {
        if (!Rivals.enabled() || !kin.known() || bond.isEmpty()) {
            return;
        }
        Rival r = Rivals.create(player, player.getRandom());
        r.name = kin.friend();
        r.clans.clear();
        r.clans.addAll(kin.friendClans());
        r.look = kin.friendLook();
        r.bond = bond;
        r.phase = FRIEND;
        r.leaves = r.lastDay + LivingData.integer("rival.friend_days", 5);
        if (bond.equals(QUARREL)) {
            r.path = "rogue";
        } else if (bond.equals(PROMISE)) {
            r.path = "loyal";
        }
        RivalBook.get(player.server).put(player.getUUID(), r);
    }

    /** What {@code /noirm friend} can do. */
    public static final List<String> STEPS = List.of("meet", "leave", "enough", "home");

    /** Moves the story on by hand: somebody to grow up with, their goodbye, the last fight, coming home. */
    public static boolean step(ServerPlayer player, String what) {
        Rival r = RivalBook.get(player.server).of(player.getUUID());
        switch (what) {
            case "meet" -> {
                SparringNinja old = Rivals.body(player);
                if (old != null) {
                    Rivals.drop(player, old);
                }
                if (r == null || !FRIEND.equals(r.phase)) { // nobody yet, or already gone: somebody new
                    begin(player, Kin.roll(player.server, player.getRandom()), List.of(PROMISE, QUARREL, SECOND).get(player.getRandom().nextInt(3)));
                }
                Rival met = Rivals.of(player);
                return known(met) && appear(player, met, player.blockPosition().relative(player.getDirection(), 4)) != null;
            }
            case "leave" -> {
                if (r == null || !FRIEND.equals(r.phase)) {
                    return false;
                }
                r.leaves = Apprentices.day(player.level());
            }
            case "enough" -> {
                if (r == null || !known(r) || peaceful(r)) {
                    return false;
                }
                r.beaten = 99;
                maybeHome(player, r);
            }
            case "home" -> {
                if (r == null || !known(r)) {
                    return false;
                }
                r.phase = HOME;
            }
            default -> {
                return false;
            }
        }
        RivalBook.get(player.server).setDirty();
        return true;
    }

    /** Whether the rival is somebody you grew up with. */
    static boolean known(Rival r) {
        return !r.bond.isEmpty();
    }

    /** Whether they are on your side now (then nobody sends challenges or takes what is yours). */
    static boolean peaceful(Rival r) {
        return !r.phase.isEmpty();
    }

    // ---------------------------------------------------------------- near home

    /** Once a second while they are not your rival. */
    public static void tick(ServerPlayer player, Rival r) {
        ServerLevel level = player.serverLevel();
        SparringNinja body = Rivals.body(player);
        if (r.phase.equals(CREW) || level != player.server.overworld()) {
            return;
        }
        long today = Apprentices.day(level);
        BlockPos home = home(player);
        double far = Math.sqrt(player.blockPosition().distSqr(new BlockPos(home.getX(), player.getBlockY(), home.getZ())));
        if (body == null && far < SEEN && Land.ready(level, home)) {
            appear(player, r, home);
        } else if (body != null && far > SEEN * 1.5 && !Spar.sparring(body)) {
            Rivals.drop(player, body);
        } else if (body != null && body.getTarget() == player && !Spar.sparring(body)) {
            body.stopFighting(); // whatever happened, it was not meant
        }
        if (r.phase.equals(FRIEND) && today >= r.leaves) {
            if (body != null && body.distanceTo(player) < 9 && body.hasLineOfSight(player) && !Asks.waiting(player) && !Spar.sparring(body)) {
                farewell(player, r, body);
            } else if (today >= r.leaves + 2) { // you were not there
                leave(player, r, false);
                player.sendSystemMessage(says(r, "letter", player).withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
            }
        }
    }

    /** Across from your family's house, or near where you wake up. */
    private static BlockPos home(ServerPlayer player) {
        LifeStory story = LifeStory.of(player);
        BlockPos at = story.house != null ? story.house.relative(story.houseFront, 12) : player.getRespawnPosition();
        return at == null ? player.server.overworld().getSharedSpawnPos() : at.offset(3, 0, 2);
    }

    static SparringNinja appear(ServerPlayer player, Rival r, BlockPos home) {
        ServerLevel level = player.serverLevel();
        SparringNinja n = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (n == null) {
            return null;
        }
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home);
        n.moveTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, level.getRandom().nextFloat() * 360f, 0f);
        float stat = Mth.clamp(r.level * 0.9f, 5f, com.noirm.player.ShinobiData.MAX_STAT);
        n.setCombatStats(stat, stat);
        n.finalizeSpawn(level, level.getCurrentDifficultyAt(ground), MobSpawnType.EVENT, null, null);
        dress(n, r);
        n.makeResident(ground, 9);
        n.setCustomName(Component.literal(r.name));
        n.setCustomNameVisible(true);
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Owner", player.getUUID());
        n.getPersistentData().put(Rivals.TAG, tag);
        if (!level.addFreshEntity(n)) {
            return null;
        }
        Rivals.keep(player, n);
        return n;
    }

    /** Their blood and their own face, on whatever body stands for them. */
    static void dress(SparringNinja n, Rival r) {
        Lineage.joinClans(n, r.clans, RandomSource.create(r.name.hashCode()));
        if (!r.look.isEmpty()) {
            n.changeOutfit(r.look);
        }
    }

    // ---------------------------------------------------------------- talking

    @SubscribeEvent
    public static void talkToOldFriend(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof SparringNinja n) || !n.getPersistentData().contains(Rivals.TAG)
                || !event.getEntity().getUUID().equals(n.getPersistentData().getCompound(Rivals.TAG).getUUID("Owner"))) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            Rival r = RivalBook.get(player.server).of(player.getUUID());
            if (r == null || !peaceful(r) || r.phase.equals(CREW) || Spar.sparring(n)) {
                return;
            }
            if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
                talk(player, r, n);
            }
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    static void talk(ServerPlayer player, Rival r, SparringNinja n) {
        long today = Apprentices.day(player.level());
        List<Component> options = new ArrayList<>();
        List<Runnable> does = new ArrayList<>();
        if (r.sparred < today) {
            options.add(Component.translatable("living.friend.ask.spar"));
            does.add(() -> spar(player, r, n));
        }
        options.add(Component.translatable("living.friend.ask.remember"));
        does.add(() -> player.sendSystemMessage(quote(r, says(r, "memory" + r.told++ % 3, player))));
        if (r.phase.equals(HOME)) {
            options.add(Component.translatable("living.friend.ask.come"));
            does.add(() -> join(player, r, n));
        }
        options.add(Component.translatable("living.friend.ask.leave"));
        String line = r.phase.equals(HOME) ? "home" : "hello" + player.getRandom().nextInt(2);
        Asks.ask(player, Asks.Mood.PAPER, n.getDisplayName(), List.of(says(r, line, player)), options, answer -> {
            if (answer < does.size() && n.isAlive() && n.distanceTo(player) < TALK) {
                does.get(answer).run();
                RivalBook.get(player.server).setDirty();
            }
        });
    }

    private static void spar(ServerPlayer player, Rival r, SparringNinja n) {
        if (!Spar.start(player, n, won -> sparred(player, r, n, won))) {
            return;
        }
        r.sparred = Apprentices.day(player.level());
        RivalBook.get(player.server).setDirty();
    }

    static void sparred(ServerPlayer player, Rival r, SparringNinja n, boolean won) {
        if (won) {
            r.losses++;
        } else {
            r.wins++;
        }
        TrainingSystem.grant(player, TrainingSystem.Stat.TAIJUTSU, LivingData.num("rival.friend_xp", 45f));
        r.level = Math.max(r.level, Rivals.powerOf(player) * 0.95f); // they learn from it too
        RivalBook.get(player.server).setDirty();
        player.sendSystemMessage(quote(r, says(r, won ? "lost" : "won", player)));
    }

    // ---------------------------------------------------------------- leaving, and coming back

    private static void farewell(ServerPlayer player, Rival r, SparringNinja n) {
        n.getNavigation().stop();
        n.getLookControl().setLookAt(player);
        Asks.ask(player, Asks.Mood.PAPER, n.getDisplayName(), List.of(says(r, "goodbye0", player), says(r, "goodbye1", player)),
                List.of(Component.translatable("living.friend." + r.bond + ".answer0"), Component.translatable("living.friend." + r.bond + ".answer1")), answer -> {
                    if (r.phase.equals(FRIEND)) {
                        r.warmth += answer == 0 ? 1 : 0;
                        player.sendSystemMessage(quote(r, says(r, "last" + Mth.clamp(answer, 0, 1), player)));
                        leave(player, r, true);
                    }
                });
    }

    /** From now on they are your rival. */
    static void leave(ServerPlayer player, Rival r, boolean seen) {
        r.phase = "";
        r.lastDay = Apprentices.day(player.level());
        RivalBook.get(player.server).setDirty();
        SparringNinja body = Rivals.body(player);
        if (body != null) {
            if (seen) {
                player.serverLevel().sendParticles(ParticleTypes.CHERRY_LEAVES, body.getX(), body.getY() + 1.4, body.getZ(), 24, 0.5, 0.8, 0.5, 0.02);
                player.serverLevel().sendParticles(ParticleTypes.POOF, body.getX(), body.getY() + 0.9, body.getZ(), 14, 0.3, 0.6, 0.3, 0.02);
            }
            Rivals.drop(player, body);
        }
        WorldNews.tell(player, NewsTier.LOCAL, "living.news.friend_left", r.name);
    }

    /** What they say when they find you, as somebody you know. */
    static Component arrives(ServerPlayer player, Rival r) {
        return quote(r, says(r, "arrives" + player.getRandom().nextInt(3), player));
    }

    /** Beaten as a rival: after enough of that they stop, stand in front of you, and it is yours to say what happens. */
    static boolean maybeHome(ServerPlayer player, Rival r) {
        int needed = LivingData.integer("rival.friend_home_wins", 3) - Math.min(1, r.warmth);
        if (++r.beaten < needed) {
            player.sendSystemMessage(quote(r, says(r, "beaten", player)));
            return false;
        }
        Asks.ask(player, Asks.Mood.PAPER, Component.literal(r.name), List.of(says(r, "enough", player)),
                List.of(Component.translatable("living.friend.answer.home"), Component.translatable("living.friend.answer.go")), answer -> {
                    if (answer == 0 && r.phase.isEmpty()) {
                        r.phase = HOME;
                        r.challenge = null;
                        r.showUp = false;
                        WorldNews.tell(player, NewsTier.LOCAL, "living.news.friend_home", r.name);
                        com.noirm.heart.Heart.love(player, com.noirm.heart.Heart.FRIEND_MADE, "friend");
                    } else {
                        r.beaten = 0;
                    }
                    RivalBook.get(player.server).setDirty();
                });
        return true;
    }

    private static void join(ServerPlayer player, Rival r, SparringNinja n) {
        if (!Crew.recruit(player, n)) {
            return;
        }
        n.getPersistentData().remove(Rivals.TAG);
        Rivals.forget(player);
        r.phase = CREW;
        RivalBook.get(player.server).setDirty();
        player.sendSystemMessage(quote(r, says(r, "joins", player)));
    }

    // ---------------------------------------------------------------- words

    static net.minecraft.network.chat.MutableComponent says(Rival r, String line, ServerPlayer player) {
        return Component.translatable("living.friend." + r.bond + "." + line, NinjaNames.first(player));
    }

    private static Component quote(Rival r, Component line) {
        return Component.translatable("living.friend.says", r.name, line).withStyle(ChatFormatting.GOLD);
    }

    /** A blow outside a spar doesn't land on the one you grew up with. */
    @SubscribeEvent
    public static void noHarmToOldFriend(LivingAttackEvent event) {
        if (event.getEntity() instanceof SparringNinja n && !n.level().isClientSide() && event.getSource().getEntity() instanceof ServerPlayer player
                && Rivals.body(player) == n && !Spar.between(player, n)) {
            Rival r = RivalBook.get(player.server).of(player.getUUID());
            if (r != null && peaceful(r)) {
                event.setCanceled(true);
            }
        }
    }
}
