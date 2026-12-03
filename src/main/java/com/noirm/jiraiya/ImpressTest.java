package com.noirm.jiraiya;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.MasterNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterSystem;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.summon.Toad;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Jiraiya's pupil test, "Impress me" ({@code "trial": "impress"}; docs/WAVE_JIRAIYA.md). Three acts, kept in his record's
 * flag {@code impress} (0/1 = act 1, 2 = act 2, 3 = act 3); failing an act means trying again tomorrow.
 * <ol>
 *   <li><b>Be amusing:</b> talk to him: he waits for you to say something. Three lines are offered (clickable); the
 *       most absurd one makes him laugh. A gift he likes also does.</li>
 *   <li><b>Take a hit:</b> the spar button: he sits and reads while his tadpole toads pester you for
 *       {@link #SECONDS} s. Drop below {@link #FLOOR} of your health and it's over.</li>
 *   <li><b>Research favours:</b> he hands you a notebook: villagers each tell you one story (a chance per villager,
 *       one per villager); bring him all {@link #KINDS} kinds.</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ImpressTest {
    public static final String TRIAL = "impress";
    public static final String FLAG = "impress", FAIL_DAY = "impress_fail_day";
    public static final int SECONDS = 90;
    public static final float FLOOR = 0.3f;
    public static final int TOADS = 3;
    /** The act-1 lines: the ones in {@link #FUNNY} make him laugh. */
    public static final List<String> LINES = List.of("weather", "frog_king", "honest", "tax", "upside_down", "fan");
    public static final List<String> FUNNY = List.of("frog_king", "upside_down");
    public static final List<String> KINDS = List.of("elder", "baker", "hunter", "ninja", "love");
    public static final float STORY_CHANCE = 0.6f;
    public static final float ACT1_BOND = 8f;

    private static final Map<MasterNinja, Trial> TRIALS = new WeakHashMap<>();

    /** Act 2 in progress. */
    public static class Trial {
        final UUID student;
        final long ends;
        final List<Toad> toads = new ArrayList<>();

        Trial(UUID student, long ends) {
            this.student = student;
            this.ends = ends;
        }
    }

    private ImpressTest() {}

    public static int act(ApprenticeRecord rec) {
        return Math.max(1, rec.flagInt(FLAG));
    }

    public static Trial trial(MasterNinja master) {
        return TRIALS.get(master);
    }

    // ================================================================ act 1

    /** Act 1 on a talk: three lines to pick from (not twice the same day after a flop). */
    static void offerLines(ServerPlayer player, ApprenticeRecord rec) {
        long today = Apprentices.day(player.level());
        if (rec.flagInt(FAIL_DAY) == today && rec.flags.containsKey(FAIL_DAY)) {
            Apprentices.say(player, Jiraiya.ID, Component.translatable("master.noirm.jiraiya.impress.tomorrow"));
            return;
        }
        Apprentices.say(player, Jiraiya.ID, Component.translatable("master.noirm.jiraiya.impress.act1"));
        List<String> pool = new ArrayList<>(LINES);
        java.util.Collections.shuffle(pool, new java.util.Random(player.getUUID().getLeastSignificantBits() ^ today * 31));
        List<String> offered = new ArrayList<>(pool.subList(0, 3));
        if (offered.stream().noneMatch(FUNNY::contains)) {
            offered.set(player.getRandom().nextInt(3), FUNNY.get(player.getRandom().nextInt(FUNNY.size())));
        }
        for (String line : offered) {
            Jiraiya.offer(player, "impress_" + line, Component.translatable("master.noirm.jiraiya.impress.line." + line));
        }
    }

    /** The player picked an act-1 line. */
    static boolean choose(ServerPlayer player, ShinobiData data, ApprenticeRecord rec, String line) {
        if (data.masters().passed(Jiraiya.ID.toString()) || act(rec) != 1) {
            return false;
        }
        long today = Apprentices.day(player.level());
        if (rec.flags.containsKey(FAIL_DAY) && rec.flagInt(FAIL_DAY) == today) {
            return true;
        }
        Apprentices.say(player, Jiraiya.ID, Component.translatable("master.noirm.jiraiya.impress.line." + line + ".reply"));
        if (FUNNY.contains(line)) {
            passAct1(player, data, rec);
        } else {
            rec.setFlag(FAIL_DAY, today);
            rec.setFlag("attempts", rec.flagInt("attempts") + 1);
            data.markDirty();
        }
        return true;
    }

    /** A gift he likes counts as amusing him too. */
    static void onGift(ServerPlayer player, ShinobiData data, ApprenticeRecord rec, int taste) {
        if (taste > 0 && !data.masters().passed(Jiraiya.ID.toString()) && act(rec) == 1) {
            passAct1(player, data, rec);
        }
    }

    private static void passAct1(ServerPlayer player, ShinobiData data, ApprenticeRecord rec) {
        rec.setFlag(FLAG, 2);
        rec.flags.remove(FAIL_DAY);
        Apprentices.addBond(player, data, Jiraiya.ID, ACT1_BOND);
        player.level().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1f, 0.7f);
        Apprentices.say(player, Jiraiya.ID, Component.translatable("master.noirm.jiraiya.impress.act2"));
        data.markDirty();
    }

    // ================================================================ act 2

    /** Whether the spar button with him means act 2. */
    public static boolean wants(Player player, MasterNinja master) {
        if (!Jiraiya.ID.equals(master.masterId())) {
            return false;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || data.masters().passed(Jiraiya.ID.toString())) {
            return false;
        }
        return act(Apprentices.record(data, Jiraiya.ID)) == 2;
    }

    public static boolean start(Player player, MasterNinja master) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !(master.level() instanceof ServerLevel level)) {
            return false;
        }
        ApprenticeRecord rec = Apprentices.record(data, Jiraiya.ID);
        long today = Apprentices.day(level);
        if (rec.flags.containsKey(FAIL_DAY) && rec.flagInt(FAIL_DAY) == today) {
            Apprentices.say(player, Jiraiya.ID, Component.translatable("master.noirm.jiraiya.impress.tomorrow"));
            return false;
        }
        CombatSystem.setCombatMode(player, true);
        Trial trial = new Trial(player.getUUID(), level.getGameTime() + SECONDS * 20L);
        for (int i = 0; i < TOADS; i++) {
            Toad toad = NoirmEntities.MYOBOKU_TOAD.get().create(level);
            if (toad == null) {
                continue;
            }
            double angle = Math.PI * 2 * i / TOADS;
            Vec3 at = player.position().add(Math.cos(angle) * 4, 0.2, Math.sin(angle) * 4);
            toad.moveTo(at.x, at.y, at.z, 0f, 0f);
            toad.setKind(Toad.Kind.MESSENGER);
            toad.bindTo(player, SECONDS * 20 + 40);
            level.addFreshEntity(toad);
            com.noirm.summon.Summons.smoke(level, toad);
            trial.toads.add(toad);
        }
        TRIALS.put(master, trial);
        master.getNavigation().stop();
        Apprentices.say(player, Jiraiya.ID, Component.translatable("master.noirm.jiraiya.impress.act2_start", SECONDS));
        level.playSound(null, master.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.NEUTRAL, 1f, 1f);
        return true;
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || TRIALS.isEmpty()) {
            return;
        }
        for (var entry : new ArrayList<>(TRIALS.entrySet())) {
            tickTrial(entry.getKey(), entry.getValue(), event.getServer());
        }
    }

    private static void tickTrial(MasterNinja master, Trial trial, net.minecraft.server.MinecraftServer server) {
        tickTrial(master, trial, server.getPlayerList().getPlayer(trial.student));
    }

    /** One tick of act 2 for {@code player} (tests drive it directly: their player isn't on the server's list). */
    public static void tickFor(MasterNinja master, ServerPlayer player) {
        Trial trial = TRIALS.get(master);
        if (trial != null) {
            tickTrial(master, trial, player);
        }
    }

    /** Act 2 runs out now (tests). */
    public static void endNow(MasterNinja master) {
        Trial trial = TRIALS.get(master);
        if (trial != null) {
            TRIALS.put(master, new Trial(trial.student, 0) {
                {
                    toads.addAll(trial.toads);
                }
            });
        }
    }

    public static List<Toad> toads(MasterNinja master) {
        Trial trial = TRIALS.get(master);
        return trial == null ? List.of() : trial.toads;
    }

    private static void tickTrial(MasterNinja master, Trial trial, ServerPlayer player) {
        if (player == null || !master.isAlive() || !player.isAlive() || player.level() != master.level() || player.distanceTo(master) > 40) {
            end(master, trial, player, false);
            return;
        }
        long now = master.level().getGameTime();
        master.setTarget(null);
        master.getNavigation().stop();
        if (player.getHealth() < player.getMaxHealth() * FLOOR) {
            end(master, trial, player, false);
            return;
        }
        if (now >= trial.ends) {
            end(master, trial, player, true);
            return;
        }
        for (Toad toad : trial.toads) {
            if (toad.isAlive() && toad.getTarget() != player) {
                toad.setTarget(player);
            }
        }
        if (now % 10 == 0) {
            player.displayClientMessage(Component.translatable("message.noirm.impress.progress", (trial.ends - now) / 20)
                    .withStyle(ChatFormatting.GOLD), true);
        }
    }

    /** Act 2 ends: the toads go home; a pass hands over the notebook (act 3), a failure means tomorrow. */
    public static void end(MasterNinja master, Trial trial, ServerPlayer player, boolean passed) {
        TRIALS.remove(master);
        for (Toad toad : trial.toads) {
            if (toad.isAlive()) {
                toad.poof();
            }
        }
        if (player == null) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        ApprenticeRecord rec = Apprentices.record(data, Jiraiya.ID);
        if (passed) {
            rec.setFlag(FLAG, 3);
            Apprentices.say(player, Jiraiya.ID, Component.translatable("master.noirm.jiraiya.impress.act3"));
            ItemStack book = new ItemStack(JiraiyaItems.RESEARCH_NOTEBOOK.get());
            if (!player.getInventory().add(book)) {
                player.drop(book, false);
            }
        } else {
            rec.setFlag(FAIL_DAY, Apprentices.day(player.level()));
            rec.setFlag("attempts", rec.flagInt("attempts") + 1);
            Apprentices.say(player, Jiraiya.ID, Component.translatable("master.noirm.jiraiya.impress.act2_fail"));
        }
        data.markDirty();
    }

    /** Called by the spar's end hooks so a busy check sees him reading. */
    public static boolean busy(MasterNinja master) {
        return TRIALS.containsKey(master);
    }

    // ================================================================ act 3

    /** The stories in a notebook. */
    public static List<String> stories(ItemStack book) {
        List<String> out = new ArrayList<>();
        CompoundTag tag = book.getTag();
        if (tag != null) {
            tag.getList("Stories", Tag.TAG_STRING).forEach(t -> out.add(t.getAsString()));
        }
        return out;
    }

    public static ItemStack notebook(Player player) {
        for (ItemStack s : player.getInventory().items) {
            if (s.is(JiraiyaItems.RESEARCH_NOTEBOOK.get())) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    /** A villager may tell you a story for the notebook (each villager once). */
    @SubscribeEvent
    public static void onVillagerTalk(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof AbstractVillager villager) || !(event.getEntity() instanceof ServerPlayer player)
                || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return;
        }
        ItemStack book = notebook(player);
        if (book.isEmpty()) {
            return;
        }
        if (tellStory(player, book, villager.getUUID(), player.getRandom().nextFloat())) {
            event.setCanceled(true); // no trade screen over the story
        }
    }

    /** One villager's go at the notebook: a story with {@code roll < STORY_CHANCE}. Returns whether they said anything. */
    public static boolean tellStory(ServerPlayer player, ItemStack book, UUID villager, float roll) {
        CompoundTag tag = book.getOrCreateTag();
        ListTag told = tag.getList("Told", Tag.TAG_STRING);
        for (Tag t : told) {
            if (t.getAsString().equals(villager.toString())) {
                return false;
            }
        }
        told.add(StringTag.valueOf(villager.toString()));
        tag.put("Told", told);
        List<String> have = stories(book);
        List<String> missing = new ArrayList<>(KINDS);
        missing.removeAll(have);
        if (missing.isEmpty() || roll >= STORY_CHANCE) {
            player.displayClientMessage(Component.translatable("message.noirm.impress.no_story").withStyle(ChatFormatting.GRAY), true);
            return true;
        }
        String kind = missing.get(Math.floorMod(villager.hashCode(), missing.size()));
        ListTag list = tag.getList("Stories", Tag.TAG_STRING);
        list.add(StringTag.valueOf(kind));
        tag.put("Stories", list);
        player.sendSystemMessage(Component.translatable("master.noirm.jiraiya.tale." + kind).withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
        player.sendSystemMessage(Component.translatable("message.noirm.impress.story_noted", have.size() + 1, KINDS.size())
                .withStyle(ChatFormatting.GREEN));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1.1f);
        return true;
    }

    /** Act 3 on a talk: a full notebook passes the test. */
    static void checkNotebook(ServerPlayer player, ApprenticeRecord rec) {
        ItemStack book = notebook(player);
        int have = book.isEmpty() ? 0 : stories(book).size();
        if (book.isEmpty()) {
            ItemStack fresh = new ItemStack(JiraiyaItems.RESEARCH_NOTEBOOK.get());
            if (!player.getInventory().add(fresh)) {
                player.drop(fresh, false);
            }
        }
        if (have < KINDS.size()) {
            Apprentices.say(player, Jiraiya.ID, Component.translatable("master.noirm.jiraiya.impress.act3_more", have, KINDS.size()));
            return;
        }
        book.shrink(1);
        Apprentices.say(player, Jiraiya.ID, Component.translatable("master.noirm.jiraiya.impress.passed"));
        MasterSystem.passTest(player, Jiraiya.ID);
    }

    /** The research notebook: shows how many stories it holds. */
    public static class NotebookItem extends Item {
        public NotebookItem(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tips, TooltipFlag flag) {
            tips.add(Component.translatable("item.noirm.research_notebook.desc").withStyle(ChatFormatting.GRAY));
            List<String> have = stories(stack);
            tips.add(Component.translatable("item.noirm.research_notebook.count", have.size(), KINDS.size()).withStyle(ChatFormatting.GOLD));
            for (String kind : have) {
                tips.add(Component.literal(" - ").append(Component.translatable("master.noirm.jiraiya.tale_kind." + kind)).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }
}
