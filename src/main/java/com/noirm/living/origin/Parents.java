package com.noirm.living.origin;

import com.noirm.Noirm;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.entity.SparringNinja;
import com.noirm.living.ClanRelicItem;
import com.noirm.living.LivingData;
import com.noirm.living.Lineage;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.TrainingSystem;
import com.noirm.world.Land;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Parents, one per clan of the child ({@link Lineage#parentClans}; docs/WAVE_UNIQUE.md). By origin: both alive (living
 * ninjas at home who teach clan basics once a day), both dead (a letter and a keepsake), lost (in a far place, found
 * when you get there) or one a wanted rogue (a bingo page: make them yield and they come home). Living parents can be
 * hurt or killed in raids ({@link #raid}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Parents {
    public static final String ROLE = "parent";
    public static final String TAG = "NoirmParent";
    /** Loaded parent bodies: player → parent index → body. */
    private static final Map<UUID, Map<Integer, SparringNinja>> BODIES = new HashMap<>();

    private Parents() {}

    // ---------------------------------------------------------------- making them

    /** Makes {@code player}'s two parents for {@code rule} (alive, dead, lost, rogue) around {@code home}. */
    public static void create(ServerPlayer player, LifeStory story, String rule, BlockPos home, RandomSource r) {
        story.parents.clear();
        List<String> clans = Lineage.parentClans(player, r);
        ServerLevel level = player.server.overworld();
        for (int i = 0; i < 2; i++) {
            LifeStory.Parent p = new LifeStory.Parent();
            p.clan = clans.get(i);
            p.name = given(player, i, r) + " " + Lineage.clanName(player.server, p.clan);
            p.home = home.offset(r.nextInt(9) - 4, 0, r.nextInt(9) - 4);
            switch (rule) {
                case "alive" -> p.state = LifeStory.ParentState.ALIVE;
                case "lost" -> {
                    p.state = LifeStory.ParentState.LOST;
                    if (i == 0) {
                        p.home = BingoBook.pickArea(level, r, 600, 1500);
                    } else {
                        p.home = story.parents.get(0).home.offset(3, 0, 2); // they lost you together
                    }
                }
                case "rogue" -> p.state = i == 0 ? LifeStory.ParentState.ROGUE : LifeStory.ParentState.DEAD;
                default -> p.state = LifeStory.ParentState.DEAD;
            }
            story.parents.add(p);
        }
        if ("rogue".equals(rule)) {
            LifeStory.Parent rogue = story.parents.get(0);
            BingoBook book = BingoBook.get(player.server);
            BingoEntry e = book.add(level, r, false, null, BingoBook.pickArea(level, r, 500, 1400));
            e.role = ROLE;
            e.roleData = player.getUUID().toString();
            e.given = rogue.name.split(" ")[0];
            Lineage.clan(player.server, rogue.clan).ifPresent(c -> {
                e.clanId = c.id();
                e.clanName = c.name();
            });
            book.setDirty();
            rogue.entry = e.id;
            player.sendSystemMessage(Component.translatable("living.parent.rogue_hint", rogue.name).withStyle(ChatFormatting.DARK_RED));
        }
        if ("dead".equals(rule)) {
            LifeStory.Parent keep = story.parents.get(r.nextInt(2));
            give(player, letter(player, story));
            give(player, ClanRelicItem.of(keep.clan, keep.name));
        }
        if ("lost".equals(rule)) {
            BlockPos at = story.parents.get(0).home;
            player.sendSystemMessage(Component.translatable("living.parent.lost_hint", at.getX(), at.getZ()).withStyle(ChatFormatting.YELLOW));
        }
    }

    /** What father (0) or mother (1) is called: as the creator said, or anything. */
    private static String given(ServerPlayer player, int i, RandomSource r) {
        com.noirm.creator.Kin kin = ShinobiCapability.get(player).map(d -> d.creator().kin()).orElse(com.noirm.creator.Kin.NOBODY);
        return kin.known() ? i == 0 ? kin.father() : kin.mother() : BingoBook.name(r);
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.addItem(stack)) {
            player.drop(stack, false);
        }
    }

    /** The parents' letter: a written book in their words (our own text, lang keys). */
    static ItemStack letter(ServerPlayer player, LifeStory story) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", Component.translatable("living.letter.title").getString());
        tag.putString("author", story.parents.get(0).name + " & " + story.parents.get(1).name);
        ListTag pages = new ListTag();
        for (int i = 0; i < 3; i++) {
            pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.translatable("living.letter.page" + i, com.noirm.creator.NinjaNames.first(player)))));
        }
        tag.put("pages", pages);
        tag.putBoolean("resolved", true);
        return book;
    }

    // ---------------------------------------------------------------- once a second, per player

    /** Living parents come to meet you near home; a lost one is found when you reach them. */
    public static void tick(ServerPlayer player) {
        LifeStory story = LifeStory.of(player);
        if (story.parents.isEmpty()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (level != player.server.overworld()) {
            return;
        }
        boolean changed = false;
        double visit = LivingData.num("parents.visit_range", 64f);
        for (int i = 0; i < story.parents.size(); i++) {
            LifeStory.Parent p = story.parents.get(i);
            double d = Math.sqrt(player.blockPosition().distSqr(new BlockPos(p.home.getX(), player.getBlockY(), p.home.getZ())));
            if (p.state == LifeStory.ParentState.LOST && d < LivingData.num("parents.lost_find_range", 24f)) {
                for (LifeStory.Parent q : story.parents) {
                    if (q.state == LifeStory.ParentState.LOST) {
                        q.state = LifeStory.ParentState.ALIVE;
                    }
                }
                changed = true;
                story.save(player);
                WorldNews.tell(player, NewsTier.REGIONAL, "living.news.family_found", p.name);
                Origins.finish(player, "find_family");
                story = LifeStory.of(player);
            }
            SparringNinja body = body(player, i);
            if (p.living() && d < visit && body == null && Land.ready(level, p.home)) {
                spawnBody(level, player, i, p);
            } else if (body != null && (!p.living() || d > visit * 1.5)) {
                BODIES.get(player.getUUID()).remove(i);
                body.discard();
            }
        }
        if (changed) {
            story.save(player);
        }
    }

    public static SparringNinja body(Player player, int index) {
        Map<Integer, SparringNinja> map = BODIES.get(player.getUUID());
        SparringNinja n = map == null ? null : map.get(index);
        return n != null && n.isAlive() && !n.isRemoved() ? n : null;
    }

    /** Parent {@code index} of {@code player} in the world, at home. */
    public static SparringNinja spawnBody(ServerLevel level, ServerPlayer player, int index, LifeStory.Parent p) {
        SparringNinja n = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (n == null) {
            return null;
        }
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.home);
        n.moveTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, level.getRandom().nextFloat() * 360f, 0f);
        n.setCombatStats(45f, 45f);
        n.finalizeSpawn(level, level.getCurrentDifficultyAt(ground), MobSpawnType.EVENT, null, null);
        Lineage.clan(level.getServer(), p.clan).ifPresent(n::joinClan);
        n.makeResident(ground, 10);
        n.setCustomName(Component.translatable("living.parent.name", p.name));
        n.setCustomNameVisible(true);
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Owner", player.getUUID());
        tag.putInt("Index", index);
        n.getPersistentData().put(TAG, tag);
        if (!level.addFreshEntity(n)) {
            return null;
        }
        BODIES.computeIfAbsent(player.getUUID(), u -> new HashMap<>()).put(index, n);
        return n;
    }

    /** Talking to your parent: they teach you clan basics once a day. */
    @SubscribeEvent
    public static void talkToParent(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof SparringNinja n) || !n.getPersistentData().contains(TAG)) {
            return;
        }
        CompoundTag tag = n.getPersistentData().getCompound(TAG);
        if (!event.getEntity().getUUID().equals(tag.getUUID("Owner"))) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player) {
            player.sendSystemMessage(teach(player, tag.getInt("Index")));
        }
    }

    /** Parent {@code index} teaches {@code player} (a clan technique of theirs, or a drill), once a day. */
    public static Component teach(ServerPlayer player, int index) {
        LifeStory story = LifeStory.of(player);
        if (index < 0 || index >= story.parents.size()) {
            return Component.empty();
        }
        LifeStory.Parent p = story.parents.get(index);
        Origins.finish(player, "meet_parents");
        story = LifeStory.of(player);
        p = story.parents.get(index);
        if (p.state == LifeStory.ParentState.HURT) {
            return Component.translatable("living.parent.hurt_talk", p.name).withStyle(ChatFormatting.GRAY);
        }
        Component gift = FamilyHome.gift(player, story, p);
        if (gift != null) {
            player.sendSystemMessage(gift);
        }
        long today = Apprentices.day(player.level());
        if (p.taughtDay >= today - LivingData.integer("parents.teach_cooldown_days", 1) + 1 && p.taughtDay >= 0) {
            return Component.translatable("living.parent.later", p.name).withStyle(ChatFormatting.GRAY);
        }
        p.taughtDay = today;
        story.save(player);
        if (Lineage.clans(player).contains(p.clan) && Lineage.teachHiden(player, p.clan) > 0) {
            return Component.translatable("living.parent.hiden", p.name, Lineage.clanName(player.server, p.clan)).withStyle(ChatFormatting.AQUA);
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data != null && Lineage.clans(player).contains(p.clan)) {
            for (ResourceLocation id : com.noirm.traits.ClanJutsu.of(p.clan)) {
                if (!data.jutsu().knows(id) && data.jutsu().learn(id, false)) {
                    data.markDirty();
                    data.markPowersDirty();
                    return Component.translatable("living.parent.taught", p.name, Component.translatable("jutsu.noirm." + id.getPath()))
                            .withStyle(ChatFormatting.AQUA);
                }
            }
        }
        TrainingSystem.grant(player, TrainingSystem.Stat.TAIJUTSU, LivingData.num("parents.drill_xp", 40f));
        return Component.translatable("living.parent.drilled", p.name).withStyle(ChatFormatting.AQUA);
    }

    // ---------------------------------------------------------------- the world moves on

    /** A new day: hurt parents heal. */
    public static void newDay(ServerLevel level, long day) {
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            LifeStory story = LifeStory.of(player);
            boolean changed = FamilyHome.homeward(story);
            for (LifeStory.Parent p : story.parents) {
                if (p.state == LifeStory.ParentState.HURT && day >= p.hurtUntil) {
                    p.state = LifeStory.ParentState.ALIVE;
                    changed = true;
                    player.sendSystemMessage(Component.translatable("living.parent.healed", p.name).withStyle(ChatFormatting.GREEN));
                }
            }
            if (changed) {
                story.save(player);
            }
        }
    }

    /** A raid somewhere: each player's living parents may be hurt, or (rarely) killed. Returns how many were. */
    public static int raid(ServerLevel level, RandomSource r) {
        int count = 0;
        long today = Apprentices.day(level);
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            LifeStory story = LifeStory.of(player);
            boolean changed = false;
            for (LifeStory.Parent p : story.parents) {
                if (p.state != LifeStory.ParentState.ALIVE) {
                    continue;
                }
                float x = r.nextFloat();
                if (x < LivingData.num("chronicle.parent_killed_chance", 0.06f)) {
                    p.state = LifeStory.ParentState.DEAD;
                    WorldNews.tell(player, NewsTier.REGIONAL, "living.news.parent_killed", p.name);
                    com.noirm.heart.Heart.hate(player, com.noirm.heart.Heart.FAMILY_DIED, "family_died");
                    changed = true;
                    count++;
                } else if (x < LivingData.num("chronicle.parent_hurt_chance", 0.25f)) {
                    hurt(player, p, today);
                    com.noirm.heart.Heart.hate(player, com.noirm.heart.Heart.HOME_ATTACKED, "home_attacked");
                    changed = true;
                    count++;
                }
            }
            if (changed) {
                story.save(player);
            }
        }
        return count;
    }

    /** Parent {@code p} is hurt for a few days (call {@link LifeStory#save} after). */
    public static void hurt(ServerPlayer player, LifeStory.Parent p, long today) {
        p.state = LifeStory.ParentState.HURT;
        p.hurtUntil = today + LivingData.integer("parents.hurt_days", 3);
        WorldNews.tell(player, NewsTier.LOCAL, "living.news.parent_hurt", p.name);
    }

    // ---------------------------------------------------------------- the rogue parent (a bingo page)

    public static void onRogueSpawn(SparringNinja ninja, BingoEntry e) {
        ninja.setCustomName(Component.translatable("living.parent.rogue_name", e.given));
    }

    /** Your rogue parent beaten: yielded, they come home; killed, they're gone. */
    public static void onRogueDefeat(BingoEntry e, Player victor, LivingEntity body, boolean yielded) {
        if (!(victor instanceof ServerPlayer player) || !player.getUUID().toString().equals(e.roleData)) {
            return;
        }
        LifeStory story = LifeStory.of(player);
        for (LifeStory.Parent p : story.parents) {
            if (p.entry == e.id) {
                p.state = yielded ? LifeStory.ParentState.ALIVE : LifeStory.ParentState.DEAD;
                p.home = player.getRespawnPosition() != null ? player.getRespawnPosition() : player.blockPosition();
                p.entry = -1;
                if (yielded && body != null) {
                    ((ServerLevel) body.level()).sendParticles(ParticleTypes.POOF, body.getX(), body.getY() + 1, body.getZ(), 16, 0.3, 0.6, 0.3, 0.02);
                    body.discard(); // they go home
                }
                WorldNews.tell(player, NewsTier.REGIONAL, yielded ? "living.news.rogue_parent_home" : "living.news.rogue_parent_dead", p.name);
            }
        }
        story.save(player);
        Origins.finish(player, "find_rogue_parent");
    }

    // ---------------------------------------------------------------- bookkeeping

    /** Parent bodies left from an earlier session are dropped (they're brought back when you come near). */
    @SubscribeEvent
    public static void parentJoins(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof SparringNinja n) || !n.getPersistentData().contains(TAG)) {
            return;
        }
        CompoundTag tag = n.getPersistentData().getCompound(TAG);
        Map<Integer, SparringNinja> map = BODIES.get(tag.getUUID("Owner"));
        if (map == null || map.get(tag.getInt("Index")) != n) {
            if (event.loadedFromDisk()) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void parentsStopped(ServerStoppedEvent event) {
        BODIES.clear();
    }

    /** The parents of {@code player}, as text lines ({@code /noirm parents}). */
    public static List<Component> describe(ServerPlayer player) {
        LifeStory story = LifeStory.of(player);
        java.util.ArrayList<Component> out = new java.util.ArrayList<>();
        for (LifeStory.Parent p : story.parents) {
            out.add(Component.translatable("living.parent.line", p.name, Lineage.clanName(player.server, p.clan),
                    Component.translatable("living.parent.state." + p.state.name().toLowerCase(java.util.Locale.ROOT)),
                    p.home.getX(), p.home.getZ()));
        }
        return out;
    }
}
