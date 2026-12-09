package com.noirm.orochimaru;

import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.Apprenticeship;
import com.noirm.master.MasterBoss;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.master.MasterRoaming;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.summon.ContractScrollItem;
import com.noirm.summon.SummonContracts;
import com.noirm.summon.Summons;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Orochimaru, the Snake Sannin (wave "Orochimaru", docs/WAVE_OROCHIMARU.md; research and design:
 * docs/masters/orochimaru.md). His apprenticeship is data ({@code data/noirm/masters/orochimaru.json}); this class wires
 * his scenes into the framework's hooks:
 * <ul>
 *   <li>{@link DarkBargain}: the interview and his two doors (the Mark's fever, the snake trial and the sealed scroll);</li>
 *   <li>{@link CurseMark}: the Mark's stages, hatred, takeovers, sealing, and his voice when he lives in it;</li>
 *   <li>{@link CellStudies}, {@link Subject} (hand over a subject), {@link EdoTensei}, {@link Kabuto}, {@link MindFight};</li>
 *   <li>{@link SnakeArts}: his techniques; {@link OrochimaruBoss}: the White Snake; {@link SoundFour}; {@link Hideouts}.</li>
 * </ul>
 * Everything he remembers about you is kept in his apprentice record's flags (saved with your data, through death).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Orochimaru {
    public static final ResourceLocation ID = Noirm.id("orochimaru");
    public static final ResourceLocation KAKASHI = Noirm.id("kakashi");
    public static final ResourceLocation JIRAIYA = Noirm.id("jiraiya");
    /** His creepy lines (lang {@code master.noirm.orochimaru.line.<n>}). */
    public static final int LINES = 24;
    /** How close you must be for him to murmur at you, and how often (ticks, on average). */
    public static final double MURMUR_RANGE = 8;
    public static final int MURMUR_TICKS = 700;
    /** Days without a visit before his interest wanes and Kabuto brings a "dose". */
    public static final int BORED_DAYS = 5;
    public static final float BORED_BOND = -2f;
    /** His pupils' prices in Leaf villages, and the heat of being Sound-marked. */
    public static final float LEAF_PRICE = 1.2f;
    public static final float SOUND_HEAT = 10f;
    private static boolean initialised;

    private Orochimaru() {}

    /** Registers his scenes with the framework (once, at mod construction). */
    public static synchronized void init() {
        if (initialised) {
            return;
        }
        initialised = true;
        Apprentices.talkListeners.add(Orochimaru::talk);
        Apprentices.choiceListeners.add(Orochimaru::choose);
        Apprentices.arcListeners.add((player, data, master, rec, arc) -> {
            if (ID.equals(master) && player instanceof ServerPlayer sp) {
                onArcFinished(sp, data, rec, arc);
            }
        });
        MasterBoss.bossTickListeners.add(OrochimaruBoss::tick);
    }

    // ================================================================ helpers

    public static boolean is(MasterNinja master) {
        return master != null && ID.equals(master.masterId());
    }

    /** "Orochimaru: …" in chat. */
    public static void say(Player player, String key, Object... args) {
        Apprentices.say(player, ID, Component.translatable("master.noirm.orochimaru." + key, args).withStyle(ChatFormatting.ITALIC));
    }

    /** A clickable answer ({@code /noirm master choose <master> <option>}). */
    public static void offer(Player player, ResourceLocation master, String option, Component text) {
        String run = "/noirm master choose " + master + " " + option;
        player.sendSystemMessage(Component.literal("  ▸ ").withStyle(ChatFormatting.DARK_PURPLE)
                .append(text.copy().withStyle(s -> s.withColor(ChatFormatting.LIGHT_PURPLE).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, run))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("apprentice.noirm.choose_hint"))))));
    }

    public static void offer(Player player, String option) {
        offer(player, ID, option, Component.translatable("master.noirm.orochimaru.choice." + option));
    }

    public static void give(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /** His record for {@code player} (made if new). */
    public static ApprenticeRecord rec(Player player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        return data == null ? null : Apprentices.record(data, ID);
    }

    /** His record only if one exists (doesn't make one). */
    public static ApprenticeRecord recIfAny(Player player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        return data == null ? null : data.masters().apprenticeIfAny(ID.toString());
    }

    /** Whether {@code player} passed his Dark Bargain (his pupil). */
    public static boolean pupil(Player player) {
        return ShinobiCapability.get(player).map(d -> d.masters().passed(ID.toString())).orElse(false);
    }

    static void dirty(Player player) {
        ShinobiCapability.get(player).ifPresent(ShinobiData::markDirty);
    }

    // ================================================================ talking

    static boolean talk(ServerPlayer player, MasterNinja master, ShinobiData data, ApprenticeRecord rec) {
        if (KAKASHI.equals(master.masterId()) || JIRAIYA.equals(master.masterId())) {
            CurseMark.offerSeal(player, master.masterId());
            return false;
        }
        if (!is(master)) {
            return false;
        }
        if (!data.masters().passed(ID.toString())) {
            DarkBargain.talk(player, master, data, rec);
            return true;
        }
        rec.flags.remove("bored_day");
        MasterDefinition def = MasterData.get(ID);
        Apprenticeship.Step step = Apprentices.currentStep(def, rec);
        if (step != null) {
            switch (step.event()) {
                case "sign_contract" -> {
                    if (Summons.data(player) != null && Summons.data(player).has(SummonContracts.SNAKES.toString())) {
                        Apprentices.progress(player, "sign_contract", 1f); // already signed (door B): counted
                    } else if (!hasContractScroll(player)) {
                        give(player, ContractScrollItem.of(SummonContracts.SNAKES));
                        say(player, "contract_given");
                    }
                }
                case "subject" -> Subject.talk(player, master, rec);
                case "mind_fight" -> MindFight.offer(player, rec);
                case "edo_tensei" -> say(player, "edo_hint");
                case "five_prong" -> say(player, "five_prong_hint");
                default -> { }
            }
        }
        if (rec.flag(CurseMark.VARIANT).isEmpty() && "forest".equals(rec.flag(DarkBargain.DOOR))) {
            offer(player, "mark_later");
        }
        if (rec.graduated && !CellStudies.active(rec).isEmpty()) {
            offer(player, "undo_study");
        }
        if (player.getRandom().nextFloat() < 0.5f) {
            traitLine(player, rec);
        }
        return false;
    }

    private static boolean hasContractScroll(Player player) {
        for (ItemStack s : player.getInventory().items) {
            if (SummonContracts.SNAKES.equals(ContractScrollItem.contract(s))) {
                return true;
            }
        }
        return false;
    }

    /** One of his lines that uses what you told him in the interview (or your friend's name). */
    public static void traitLine(Player player, ApprenticeRecord rec) {
        String fear = rec.flag(DarkBargain.FEAR), want = rec.flag(DarkBargain.WANT), price = rec.flag(DarkBargain.PRICE);
        String friend = rec.flag(DarkBargain.FRIEND);
        int pick = player.getRandom().nextInt(4);
        if (pick == 0 && !fear.isEmpty()) {
            say(player, "trait.fear." + fear);
        } else if (pick == 1 && !want.isEmpty()) {
            say(player, "trait.want." + want);
        } else if (pick == 2 && !price.isEmpty()) {
            say(player, "trait.price." + price);
        } else if (pick == 3 && !friend.isEmpty()) {
            say(player, "trait.friend", friend);
        }
    }

    /** Clickable answers outside choice steps (the bargain, the Mark, the mind fight, studies, sealing). */
    static boolean choose(Player player, ShinobiData data, ResourceLocation master, String option) {
        if (!(player instanceof ServerPlayer sp)) {
            return false;
        }
        if ((KAKASHI.equals(master) || JIRAIYA.equals(master)) && "oro_seal".equals(option)) {
            return CurseMark.sealBy(sp, master);
        }
        if (!ID.equals(master)) {
            return false;
        }
        ApprenticeRecord rec = Apprentices.record(data, ID);
        if (option.startsWith("kabuto_")) {
            return Kabuto.choose(sp, rec, option);
        }
        if (DarkBargain.choose(sp, data, rec, option)) {
            return true;
        }
        if ("mind_ready".equals(option)) {
            return MindFight.start(sp, rec);
        }
        if ("undo_study".equals(option)) {
            CellStudies.offerUndo(sp, rec);
            return true;
        }
        if (option.startsWith("undo_")) {
            return CellStudies.undo(sp, rec, option.substring("undo_".length()));
        }
        // choice steps the framework records: their consequences happen here first (return false so it goes on)
        Apprenticeship.Step step = Apprentices.currentStep(MasterData.get(ID), rec);
        if (step != null && Apprenticeship.Step.CHOICE.equals(step.type()) && step.option(option).isPresent()) {
            switch (step.flag()) {
                case "subject" -> Subject.decide(sp, data, rec, option);
                case "implant" -> CellStudies.hashiramaChoice(sp, rec, option);
                case "study_1", "study_2" -> CellStudies.apply(sp, rec, option);
                default -> { }
            }
        }
        return false;
    }

    static void onArcFinished(ServerPlayer player, ShinobiData data, ApprenticeRecord rec, String arc) {
        switch (arc) {
            case "sword_in_throat" -> {
                say(player, "kusanagi_given");
                give(player, new ItemStack(com.noirm.weapon.NinjaBlades.KUSANAGI.get()));
            }
            case "fear" -> {
                if (!rec.flag(CurseMark.VARIANT).isEmpty() && rec.flagInt(CurseMark.LEVEL) < 2) {
                    rec.setFlag(CurseMark.LEVEL, 2);
                    say(player, "mark_level2");
                }
            }
            case "the_result" -> say(player, "note");
            default -> { }
        }
        data.markDirty();
    }

    // ================================================================ ticking

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        DarkBargain.playerTick(player);
        CurseMark.everyTick(player);
        if (player.tickCount % 20 != 0) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        ApprenticeRecord rec = data.masters().apprenticeIfAny(ID.toString());
        if (rec != null) {
            CurseMark.tick(player, data, rec);
            CellStudies.tick(player, rec);
            if (player.tickCount % 100 == 0) {
                EdoTensei.applyCost(player, rec);
            }
            if (player.tickCount % 200 == 0) {
                boredom(player, data, rec);
            }
        }
        Hideouts.ambience(player);
        if (player.tickCount % 200 == 0) {
            leafWatch(player, com.noirm.world.village.VillageAtmosphere.paletteAt(player.serverLevel(), player)
                    == com.noirm.world.village.VillagePalette.LEAF.ordinal());
        }
        murmur(player, rec);
    }

    /** Near him: now and then a slow line, sometimes too close (you can't step back). */
    static void murmur(ServerPlayer player, ApprenticeRecord rec) {
        if (player.getRandom().nextInt(MURMUR_TICKS / 20) != 0) {
            return;
        }
        MasterNinja master = MasterRoaming.body(player.serverLevel(), ID);
        if (master == null || master.level() != player.level() || master.distanceTo(player) > MURMUR_RANGE
                || master.mode() != MasterNinja.Mode.CALM || master.isSparring()) {
            return;
        }
        master.getLookControl().setLookAt(player, 30f, 30f);
        if (rec != null && player.getRandom().nextFloat() < 0.3f) {
            traitLine(player, rec);
            return;
        }
        if (master.distanceTo(player) < 3.5 && player.getRandom().nextFloat() < 0.25f) {
            say(player, "collar");
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 6, false, false));
            return;
        }
        say(player, "line." + (1 + player.getRandom().nextInt(LINES)));
    }

    /** A pupil left alone for days: his interest wanes, and Kabuto brings an unasked-for "dose". */
    static void boredom(ServerPlayer player, ShinobiData data, ApprenticeRecord rec) {
        if (!data.masters().passed(ID.toString()) || rec.graduated) {
            return;
        }
        long today = Apprentices.day(player.level());
        if (rec.lastTalkDay < 0 || today - rec.lastTalkDay < BORED_DAYS || rec.flagInt("bored_day") == today && rec.flags.containsKey("bored_day")) {
            return;
        }
        rec.setFlag("bored_day", today);
        Apprentices.addBond(player, data, ID, BORED_BOND);
        boolean kind = player.getRandom().nextBoolean();
        player.addEffect(new MobEffectInstance(kind ? MobEffects.DAMAGE_BOOST : MobEffects.CONFUSION, kind ? 24000 : 200, 0));
        if (!kind) {
            player.addEffect(new MobEffectInstance(MobEffects.HUNGER, 2400, 0));
        }
        player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.dose." + (kind ? "good" : "bad"))
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.8f, 0.6f);
        data.markDirty();
    }

    // ================================================================ the price of joining

    /** A merchant's price factor for {@code player} in a Leaf village (his pupils pay more; Cold Skin a little more anywhere). */
    public static float priceFactor(Player player, boolean leafVillage) {
        float f = 1f;
        ApprenticeRecord rec = recIfAny(player);
        if (rec == null) {
            return f;
        }
        if (leafVillage && pupil(player)) {
            f *= LEAF_PRICE;
        }
        if (CellStudies.has(rec, CellStudies.COLD_SKIN)) {
            f *= 1.05f;
        }
        return f;
    }

    /** Heat from walking with him: Sound-marked pupils, and the dead you raised (fading). */
    public static float heat(Player player) {
        ApprenticeRecord rec = recIfAny(player);
        if (rec == null) {
            return 0f;
        }
        float heat = pupil(player) ? SOUND_HEAT : 0f;
        return heat + EdoTensei.heat(player, rec) + Subject.heat(player, rec);
    }

    /** Once a day in a Leaf village, a pupil is told the guards are watching. */
    public static void leafWatch(ServerPlayer player, boolean leafVillage) {
        ApprenticeRecord rec = recIfAny(player);
        if (!leafVillage || rec == null || !pupil(player)) {
            return;
        }
        long today = Apprentices.day(player.level());
        if (rec.flags.containsKey("leaf_watch") && rec.flagInt("leaf_watch") == today) {
            return;
        }
        rec.setFlag("leaf_watch", today);
        player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.leaf_watch").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    /** The masters who'll seal his Mark (and the Uzumaki who know the method themselves). */
    public static List<ResourceLocation> sealers() {
        return List.of(KAKASHI, JIRAIYA);
    }

    static ServerLevel level(Player player) {
        return (ServerLevel) player.level();
    }
}
