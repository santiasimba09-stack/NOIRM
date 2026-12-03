package com.noirm.jiraiya;

import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.Apprenticeship;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.summon.ContractScrollItem;
import com.noirm.summon.SummonContracts;
import com.noirm.summon.SummonWorld;
import com.noirm.summon.Summons;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Jiraiya, the Toad Sage (wave "Jiraiya", docs/WAVE_JIRAIYA.md; research and design: docs/masters/jiraiya.md). His
 * apprenticeship is data ({@code data/noirm/masters/jiraiya.json}); this class wires his own scenes into the
 * framework's hooks ({@link Apprentices#talkListeners}, {@code choiceListeners}, {@code giftListeners},
 * {@code arcListeners}, {@code tasteOverrides}, {@code MasterBoss.bossTickListeners}):
 * <ul>
 *   <li>{@link ImpressTest}: his three-act pupil test;</li>
 *   <li>{@link RasenganDrill}: the Rasengan's three stages; he hands you the training aids when a stage is due;</li>
 *   <li>{@link ToadSage}: Myōboku, the elders, toad oil, the elders' whack;</li>
 *   <li>{@link ToadLetters}: the spy network's letters; {@link JiraiyaNovel}: writing his novel with him;</li>
 *   <li>{@link HotSprings}: the hot-springs twist; {@link Disguise}: the transformation charm;</li>
 *   <li>{@link LateArc}: he leaves for the rain village (set-up and choice only); {@link JiraiyaBoss}: his boss phases.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Jiraiya {
    public static final ResourceLocation ID = Noirm.id("jiraiya");
    /** Coded letters for the spy-network chapter: villages at least this far apart count as different contacts. */
    public static final int LETTER_SPACING = 150;
    private static boolean initialised;

    private Jiraiya() {}

    /** Registers his scenes with the framework (once, at mod construction). */
    public static synchronized void init() {
        if (initialised) {
            return;
        }
        initialised = true;
        Apprentices.talkListeners.add(Jiraiya::talk);
        Apprentices.choiceListeners.add(Jiraiya::choose);
        Apprentices.giftListeners.add((player, data, master, rec, taste) -> {
            if (ID.equals(master) && player instanceof ServerPlayer sp) {
                ImpressTest.onGift(sp, data, rec, taste);
            }
        });
        Apprentices.arcListeners.add((player, data, master, rec, arc) -> {
            if (ID.equals(master) && player instanceof ServerPlayer sp) {
                JiraiyaNovel.onArcFinished(sp, data, rec, arc);
                if ("shape".equals(arc)) {
                    teachRasengan(sp, data);
                }
                LateArc.onArcFinished(sp, data, rec, arc);
                if ("spy_network".equals(arc)) {
                    give(sp, new ItemStack(JiraiyaItems.TRANSFORMATION_CHARM.get()));
                    Apprentices.say(sp, ID, Component.translatable("master.noirm.jiraiya.charm"));
                }
            }
        });
        Apprentices.tasteOverrides.add(JiraiyaNovel::taste);
        com.noirm.master.MasterBoss.bossTickListeners.add(JiraiyaBoss::tick);
    }

    public static final ResourceLocation RASENGAN = Noirm.id("universal/rasengan");

    /**
     * The Rasengan comes from the three stages (chapter "shape"), not as a lesson: it stays learnable the old way too
     * (Reserves), and ninjas keep using it, so it isn't marked a master's own jutsu.
     */
    static void teachRasengan(ServerPlayer player, ShinobiData data) {
        if (data.jutsu().learn(RASENGAN, false)) {
            player.sendSystemMessage(Component.translatable("message.noirm.jiraiya.rasengan_learned").withStyle(ChatFormatting.AQUA));
            data.markPowersDirty();
            data.markDirty();
        }
    }

    public static boolean is(MasterNinja master) {
        return master != null && ID.equals(master.masterId());
    }

    /** "Jiraiya:" plus a line. */
    public static void say(Player player, String key, Object... args) {
        Apprentices.say(player, ID, Component.translatable("master.noirm.jiraiya." + key, args));
    }

    /** A clickable answer in chat ({@code /noirm master choose noirm:jiraiya <option>}). */
    public static void offer(Player player, String option, Component text) {
        String run = "/noirm master choose " + ID + " " + option;
        player.sendSystemMessage(Component.literal("  ▸ ").withStyle(ChatFormatting.GOLD)
                .append(text.copy().withStyle(s -> s.withColor(ChatFormatting.YELLOW).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, run))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("apprentice.noirm.choose_hint"))))));
    }

    public static void give(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    private static boolean has(Player player, Item item) {
        for (ItemStack s : player.getInventory().items) {
            if (s.is(item)) {
                return true;
            }
        }
        return player.getOffhandItem().is(item);
    }

    // ================================================================ talking

    /** His own scenes on a talk: the impress test before you're his pupil; handing over what a step needs after. */
    static boolean talk(ServerPlayer player, MasterNinja master, ShinobiData data, ApprenticeRecord rec) {
        if (!is(master)) {
            return false;
        }
        if (!data.masters().passed(ID.toString())) {
            switch (ImpressTest.act(rec)) {
                case 1 -> ImpressTest.offerLines(player, rec);
                case 2 -> say(player, "impress.act2_hint");
                default -> ImpressTest.checkNotebook(player, rec);
            }
            return true;
        }
        MasterDefinition def = MasterData.get(ID);
        Apprenticeship.Step step = Apprentices.currentStep(def, rec);
        if (step == null) {
            return false;
        }
        String event = step.event();
        if (event.startsWith("rasengan_")) {
            Item aid = switch (event) {
                case "rasengan_1" -> JiraiyaItems.WATER_BALLOON.get();
                case "rasengan_2" -> JiraiyaItems.RUBBER_BALL.get();
                default -> JiraiyaItems.PAPER_BALLOON.get();
            };
            if (!has(player, aid)) {
                give(player, new ItemStack(aid));
                say(player, "aid." + event);
            }
        } else if ("deliver_letter".equals(event)) {
            int need = (int) step.amount() - (int) rec.progress;
            int have = 0;
            for (ItemStack s : player.getInventory().items) {
                if (s.is(JiraiyaItems.CODED_LETTER.get())) {
                    have += s.getCount();
                }
            }
            if (have < need) {
                give(player, new ItemStack(JiraiyaItems.CODED_LETTER.get(), need - have));
                say(player, "letters_given", need);
            }
        } else if ("sign_contract".equals(event)) {
            if (!has(player, com.noirm.summon.SummonRegistry.CONTRACT_SCROLL.get())) {
                give(player, ContractScrollItem.of(SummonContracts.TOADS));
            }
        } else if ("myoboku".equals(event)) {
            say(player, "mountain_offer");
            offer(player, "myoboku_now", Component.translatable("master.noirm.jiraiya.choice.myoboku_now"));
            offer(player, "myoboku_walk", Component.translatable("master.noirm.jiraiya.choice.myoboku_walk"));
        }
        return false;
    }

    /** Clickable answers that aren't a choice step: the impress lines, the hot-springs scene, the trip to the mountain. */
    static boolean choose(Player player, ShinobiData data, ResourceLocation master, String option) {
        if (!ID.equals(master) || !(player instanceof ServerPlayer sp)) {
            return false;
        }
        ApprenticeRecord rec = Apprentices.record(data, ID);
        if (option.startsWith("impress_")) {
            return ImpressTest.choose(sp, data, rec, option.substring("impress_".length()));
        }
        if (option.startsWith("peep_")) {
            return HotSprings.choose(sp, data, rec, option);
        }
        if ("myoboku_now".equals(option)) {
            if (!Summons.data(sp).has(SummonContracts.TOADS.toString())) {
                say(sp, "need_contract");
                return true;
            }
            say(sp, "myoboku_send");
            Summons.reverseSummon(sp);
            return true;
        }
        if ("myoboku_walk".equals(option)) {
            BlockPos seat = SummonWorld.of(sp.serverLevel()).known(SummonWorld.MYOBOKU);
            if (seat == null) {
                seat = SummonWorld.home(sp.serverLevel(), SummonWorld.MYOBOKU);
            }
            if (seat != null) {
                say(sp, "myoboku_way", (int) Math.sqrt(seat.distSqr(sp.blockPosition())),
                        com.noirm.master.MasterRoaming.compass(sp.blockPosition(), seat));
            }
            return true;
        }
        return false;
    }

    // ================================================================ ticking

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 0) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        HotSprings.tick(player, data);
        if (player.tickCount % 100 == 0) {
            ToadSage.playerTick(player, data);
            JiraiyaNovel.tick(player);
            Disguise.tick(player);
            ApprenticeRecord rec = data.masters().apprenticeIfAny(ID.toString());
            if (rec != null) {
                ToadLetters.tick(player, data, rec);
                LateArc.tick(player, data, rec);
            }
        }
    }

    // ================================================================ coded letters (the spy network)

    @SubscribeEvent
    public static void onVillagerTalk(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof AbstractVillager villager) || !(event.getEntity() instanceof ServerPlayer player)
                || !event.getItemStack().is(JiraiyaItems.CODED_LETTER.get())) {
            return;
        }
        event.setCanceled(true);
        deliverLetter(player, event.getItemStack(), villager.blockPosition());
    }

    /** Hands a coded letter to a contact at {@code at}: it counts if no letter went to a contact within {@link #LETTER_SPACING}. */
    public static boolean deliverLetter(ServerPlayer player, ItemStack letter, BlockPos at) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return false;
        }
        ApprenticeRecord rec = Apprentices.record(data, ID);
        int n = rec.flagInt("letters");
        for (int i = 0; i < n; i++) {
            String[] xz = rec.flag("letter_" + i).split(",");
            if (xz.length == 2) {
                double dx = at.getX() - Double.parseDouble(xz[0]), dz = at.getZ() - Double.parseDouble(xz[1]);
                if (dx * dx + dz * dz < (double) LETTER_SPACING * LETTER_SPACING) {
                    player.displayClientMessage(Component.translatable("message.noirm.jiraiya.letter_same_town").withStyle(ChatFormatting.GRAY), true);
                    return false;
                }
            }
        }
        rec.setFlag("letter_" + n, at.getX() + "," + at.getZ());
        rec.setFlag("letters", n + 1);
        letter.shrink(1);
        player.sendSystemMessage(Component.translatable("message.noirm.jiraiya.letter_delivered").withStyle(ChatFormatting.GREEN));
        Apprentices.progress(player, "deliver_letter", 1f);
        data.markDirty();
        return true;
    }
}
