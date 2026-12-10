package com.noirm.amado;

import com.noirm.Noirm;
import com.noirm.dna.Births;
import com.noirm.dna.Engineered;
import com.noirm.entity.MasterNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Amado, Kara's chief scientist (docs/WAVE_GENETICS.md, G2). The owner chose "a full master, a combination of the three
 * options": he lives in his hidden labs ({@link AmadoLabs}), he trades procedures (his lessons are services paid in ryo,
 * DNA samples and lab notes, the "secrets"), and he is a master with a bond and a short apprenticeship. Access only after
 * trust: his trial ({@code "trial": "amado_trust"}) is passed when the bond reaches {@link #TRUST_BOND} and you take his
 * deal. Orochimaru is independent of him; Akebi is only mentioned.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Amado {
    public static final ResourceLocation ID = Noirm.id("amado");
    public static final String TRIAL = "amado_trust";
    /** The bond he needs before he deals with you (the acquaintance tier). */
    public static final float TRUST_BOND = Apprentices.TIERS[Apprentices.ACQUAINTANCE];
    /** How many lines of small talk he has ({@code master.noirm.amado.line.<n>}). */
    public static final int LINES = 6;
    private static boolean initialised;

    private Amado() {}

    /** Registers his scenes with the master framework (once). */
    public static synchronized void init() {
        if (initialised) {
            return;
        }
        initialised = true;
        Apprentices.talkListeners.add(Amado::talk);
        Apprentices.choiceListeners.add((player, data, master, option) -> ID.equals(master) && choose(player, data, option));
    }

    public static boolean is(MasterNinja master) {
        return master != null && ID.equals(master.masterId());
    }

    /** "Amado: …" in chat. */
    public static void say(Player player, String key, Object... args) {
        Apprentices.say(player, ID, Component.translatable("master.noirm.amado." + key, args).withStyle(ChatFormatting.ITALIC));
    }

    /** A clickable answer ({@code /noirm master choose noirm:amado <option>}). */
    public static void offer(Player player, String option) {
        String run = "/noirm master choose " + ID + " " + option;
        player.sendSystemMessage(Component.literal("  ▸ ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.translatable("master.noirm.amado.choice." + option).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                        .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, run))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("apprentice.noirm.choose_hint"))))));
    }

    /** Whether {@code data} has his trust (his trial passed). */
    public static boolean trusts(ShinobiData data) {
        return data.masters().passed(ID.toString());
    }

    /** The bond with him (0 if none yet). */
    public static float bond(ShinobiData data) {
        ApprenticeRecord rec = data.masters().apprenticeIfAny(ID.toString());
        return rec == null ? 0f : rec.bond;
    }

    // ================================================================ talking

    static boolean talk(ServerPlayer player, MasterNinja master, ShinobiData data, ApprenticeRecord rec) {
        if (!is(master)) {
            return false;
        }
        if (!trusts(data)) {
            if (rec.bond < TRUST_BOND) {
                say(player, "wary", Math.round(rec.bond), Math.round(TRUST_BOND));
            } else {
                say(player, "deal");
                offer(player, "deal");
            }
            return true; // nothing else until you're trusted
        }
        // the switch inside you: he can tell, and he names whose it is
        if (data.dna().killSwitch() && !data.dna().killSwitchUsed()) {
            String maker = Births.maker(data.dna());
            say(player, "amado".equals(maker) ? "switch_mine" : "switch_other",
                    Component.translatable("birth.noirm.maker." + (maker.isEmpty() ? "unknown" : maker)));
        } else if (Births.body(data, Engineered.KIND)) {
            say(player, "body_check", Math.round(data.dna().dial() * 100), Math.round(data.dna().overheat()));
        }
        if (player.getRandom().nextFloat() < 0.5f) {
            say(player, "line." + (1 + player.getRandom().nextInt(LINES)));
        }
        return false;
    }

    /** The master screen's test button: he doesn't spar, he talks (the deal). Always false: nothing starts. */
    public static boolean start(Player player, MasterNinja master) {
        if (player instanceof ServerPlayer sp) {
            ShinobiData data = data(sp);
            if (data != null) {
                talk(sp, master, data, Apprentices.record(data, ID));
            }
        }
        return false;
    }

    static boolean choose(Player player, ShinobiData data, String option) {
        return "deal".equals(option) && grantTrustIfReady(player, data);
    }

    /** Shaking on his deal: only with enough bond, and only once. */
    public static boolean grantTrustIfReady(Player player, ShinobiData data) {
        if (trusts(data) || bond(data) < TRUST_BOND) {
            return false;
        }
        return grantTrust(player, data);
    }

    /** He takes you on: lessons (his procedures) open. Returns false if he already trusted you. */
    public static boolean grantTrust(Player player, ShinobiData data) {
        if (!data.masters().pass(ID.toString())) {
            return false;
        }
        say(player, "deal_done");
        data.markDirty();
        return true;
    }

    // ================================================================ in his labs

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        AmadoLabs.ambience(player);
    }

    /** For commands and tests: the player's data. */
    static ShinobiData data(Player player) {
        return ShinobiCapability.get(player).orElse(null);
    }
}
