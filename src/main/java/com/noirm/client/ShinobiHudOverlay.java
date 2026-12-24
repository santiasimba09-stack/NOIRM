package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.HudLayout;
import com.noirm.client.ui.Smooth;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.network.SyncShinobiDataPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The top-left corner of the HUD: thin chakra and stamina bars (and posture in combat mode) with
 * small labels; their numbers show when they change, then fade. Under them, the status lines from
 * {@link PowerHud#drawStatus}. In combat mode, the enemy you're fighting at the top centre (below
 * any boss bar). Bars ease toward their values and leave a light trail when they drop.
 */
public final class ShinobiHudOverlay {
    private static final int X = HudLayout.MARGIN;
    private static final int Y = HudLayout.MARGIN;
    private static final int BAR_WIDTH = 92;
    private static final int STAMINA_COLOR = 0xFF5CCB6A;
    private static final int TARGET_BAR_WIDTH = 128;

    private static final Smooth HEALTH = new Smooth(Anim.BAR_TAU_MS);
    private static final Smooth CHAKRA = new Smooth(Anim.BAR_TAU_MS);
    private static final Smooth STAMINA = new Smooth(Anim.BAR_TAU_MS);
    private static final Smooth POSTURE = new Smooth(Anim.BAR_TAU_MS);
    private static final Smooth TARGET_HP = new Smooth(Anim.BAR_TAU_MS);
    private static final Smooth TARGET_POSTURE = new Smooth(Anim.BAR_TAU_MS);
    private static int targetId = Integer.MIN_VALUE;

    private ShinobiHudOverlay() {}

    static void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft minecraft = gui.getMinecraft();
        SyncShinobiDataPacket data = ClientShinobiData.get();
        // Hidden with F1 (hideGui), with F3 (it would overlap the debug text), and in spectator mode.
        if (data == null || minecraft.options.hideGui || minecraft.options.renderDebug
                || minecraft.player == null || minecraft.player.isSpectator()) {
            return;
        }
        Font font = minecraft.font;
        boolean combat = ClientCombat.isCombatMode();
        int y = Y;
        if (com.noirm.gore.GoreSettings.healthBar() && minecraft.gameMode != null && minecraft.gameMode.canHurtPlayer()) {
            // The NOIRM health bar (wave "feel"): hundreds of health don't fit in hearts. Numbers always show.
            float hp = minecraft.player.getHealth() + minecraft.player.getAbsorptionAmount();
            float max = minecraft.player.getMaxHealth();
            HEALTH.update(fraction(hp, max));
            String value = com.noirm.player.BigNumbers.compact((float) Math.ceil(hp)) + "/" + com.noirm.player.BigNumbers.compact(max);
            y = HudKit.barRow(graphics, font, X, y, BAR_WIDTH, HudLabels.get("hud.noirm.ui.health"), value, 1f, HEALTH,
                    minecraft.player.getAbsorptionAmount() > 0 ? Theme.GOLD : Theme.HEALTH);
        }
        // In the cloak the beast's chakra stacks on top of yours, in its colour, and goes first (biju.BeastChakra): the
        // bar's whole length is your own plus what the beast opened, so it rises by the beast's chakra.
        com.noirm.network.SyncShinobiDataPacket.Beast beast = data.beast();
        float lentMax = beast == null ? 0f : beast.lentMax();
        float lent = beast == null ? 0f : beast.lent();
        CHAKRA.update(fraction(data.chakra() + lent, data.maxChakra() + lentMax));
        int chakraY = y;
        y = HudKit.barRow(graphics, font, X, y, BAR_WIDTH, HudLabels.get("hud.noirm.ui.chakra"),
                numbers(CHAKRA, data.chakra() + lent, data.maxChakra() + lentMax, combat), valueAlpha(CHAKRA, combat), CHAKRA,
                lentMax > 0f ? beastColour() : chakraColour());
        if (lentMax > 0f) { // your own share, at the start of the bar in your own colour
            int own = Math.round(BAR_WIDTH * fraction(Math.min(data.chakra(), data.maxChakra()), data.maxChakra() + lentMax));
            com.noirm.client.ui.Ui.roundRect(graphics, X, chakraY + font.lineHeight + 1, Math.max(own, data.chakra() > 0f ? 1 : 0),
                    HudKit.BAR_H, chakraColour());
        }
        float over = com.noirm.client.rinnegan.HungerView.over(minecraft.player.getId()); // eaten past the brim: over the whole bar, and past its end
        if (over > 0f) {
            float beat = 0.5f + 0.5f * net.minecraft.util.Mth.sin((minecraft.player.tickCount + minecraft.getFrameTime()) * (over < 0.3f ? 0.9f : 0.35f));
            int color = com.noirm.rinnegan.RinnePath.PRETA.color(), barY = chakraY + font.lineHeight + 1, wide = Math.round((BAR_WIDTH + 10) * Math.min(1f, over));
            com.noirm.client.ui.Ui.roundRect(graphics, X - 1, barY - 1, wide + 2, HudKit.BAR_H + 2, (int) (70 + 60 * beat) << 24 | color);
            com.noirm.client.ui.Ui.roundRect(graphics, X, barY, wide, HudKit.BAR_H, 0xFF000000 | com.noirm.client.vfx.Chakra.lerp(color, 0xFFFFFF, 0.35f + 0.4f * beat));
            graphics.drawString(font, "+" + Math.round(over * data.maxChakra() * com.noirm.rinnegan.RinneHunger.BEYOND), X + BAR_WIDTH + 14, barY - 2, 0xFF000000 | color, true);
        }
        boolean flash = ClientCombat.staminaFlashing() && (minecraft.player.tickCount / 2) % 2 == 0;
        STAMINA.update(fraction(data.stamina(), data.maxStamina()));
        y = HudKit.barRow(graphics, font, X, y, BAR_WIDTH, HudLabels.get("hud.noirm.ui.stamina"),
                numbers(STAMINA, data.stamina(), data.maxStamina(), combat), valueAlpha(STAMINA, combat), STAMINA,
                flash ? Theme.RED : STAMINA_COLOR);
        y = com.noirm.client.aburame.ColonyHud.draw(graphics, font, X, y, BAR_WIDTH, combat); // the Aburame's colony line
        if (combat) {
            POSTURE.update(fraction(ClientCombat.posture(), ClientCombat.maxPosture()));
            y = HudKit.barRow(graphics, font, X, y, BAR_WIDTH, HudLabels.get("hud.noirm.ui.posture"),
                    numbers(POSTURE, ClientCombat.posture(), ClientCombat.maxPosture(), true), valueAlpha(POSTURE, true), POSTURE, Theme.AMBER);
            y = com.noirm.client.flow.FlowHud.draw(graphics, font, X, y, BAR_WIDTH, true); // the flow style's resource and position
            y = com.noirm.client.flow.DuelHud.draw(graphics, font, X, y, BAR_WIDTH); // heat, vanish pips, the finisher's prompt
            Component state = Component.translatable(ClientCombat.isGuarding() ? "hud.noirm.guarding" : "hud.noirm.combat_mode");
            HudKit.text(graphics, font, state, X, y, ClientCombat.isGuarding() ? Theme.TEXT : Theme.GOLD, 1f);
            drawStance(graphics, font, X + font.width(state) + Theme.S4, y);
            y += Theme.LINE + 2;
            y = drawReinforcement(graphics, font, minecraft, data, X, y);
            drawTarget(graphics, font, minecraft, screenWidth);
        } else {
            POSTURE.snap(fraction(ClientCombat.posture(), ClientCombat.maxPosture()));
        }
        y = PowerHud.drawStatus(graphics, font, minecraft, y + 2, combat);
        y = PillHud.draw(graphics, font, X, y + 2, combat); // pills and foods at work, their crashes and cooldowns
        com.noirm.client.hound.HoundHud.draw(graphics, font, X, y + 2, combat); // your ninja hound, when it matters
    }

    /**
     * The sub-stance the server picked (neutral, aggressive, defensive, low, air), after the combat
     * line: a small "·" and its name in its colour, bright for a moment when it changes.
     */
    private static void drawStance(GuiGraphics graphics, Font font, int x, int y) {
        com.noirm.combat.SubStance sub = ClientCombat.subStance();
        int color = switch (sub) {
            case AGGRESSIVE -> Theme.SEAL;
            case DEFENSIVE -> Theme.CHAKRA_LIGHT;
            case LOW -> Theme.AMBER;
            case AIR -> Theme.TEXT;
            default -> Theme.TEXT_DIM;
        };
        long since = ClientCombat.sinceSubStanceChange();
        float alpha = since < STANCE_FLASH_MS ? 1f : 0.75f;
        String label = "· " + HudLabels.get(sub.translationKey());
        HudKit.text(graphics, font, label, x, y, color, alpha);
    }

    /**
     * Chakra reinforcement (combat.ChakraReinforcement), in combat mode: "◇ Chakra armour +26%" in chakra
     * blue while you have the chakra to reinforce a hit, faint when you don't; then the chakra durability
     * your worn armour holds ("+312"). Nothing at all for a beginner (no reinforcement yet).
     */
    private static int drawReinforcement(GuiGraphics graphics, Font font, Minecraft minecraft, SyncShinobiDataPacket data, int x, int y) {
        float stat = (data.reserves() + data.control()) / 2f;
        float bonus = com.noirm.combat.ChakraReinforcement.damageBonus(stat);
        if (bonus <= 0.005f) {
            return y;
        }
        float cost = com.noirm.combat.ChakraReinforcement.STRIKE_COST * com.noirm.combat.ChakraReinforcement.costFactor(data.control());
        boolean ready = data.chakra() >= cost;
        String label = HudLabels.get("hud.noirm.reinforcement") + " +" + Math.round(bonus * 100f) + "%";
        int pool = com.noirm.combat.ChakraArmour.totalPool(minecraft.player);
        if (pool > 0) {
            label += "  ·  +" + pool;
        }
        HudKit.text(graphics, font, label, x, y, ready ? Theme.CHAKRA_LIGHT : Theme.TEXT_FAINT, ready ? 0.85f : 0.5f);
        return y + Theme.LINE + 2;
    }

    /** How long the stance label stays bright after a change (ms). */
    private static final long STANCE_FLASH_MS = 450;

    private static float fraction(float value, float max) {
        return max > 0 ? Math.min(1f, Math.max(0f, value / max)) : 0f;
    }

    /** The number shows while it changes (and always in combat mode). */
    private static float valueAlpha(Smooth smooth, boolean combat) {
        float recent = smooth.recency();
        return combat ? 1f : recent;
    }

    private static String numbers(Smooth smooth, float value, float max, boolean combat) {
        if (!combat && smooth.recency() < 0.03f) {
            return null;
        }
        // Big pools (an Uzumaki's tens of thousands) read as "12.4k/20k".
        return com.noirm.player.BigNumbers.compact(value) + "/" + com.noirm.player.BigNumbers.compact(max);
    }

    /** Top centre (below boss bars): the locked-on enemy, or the last one you hit, with its posture. */
    private static void drawTarget(GuiGraphics graphics, Font font, Minecraft minecraft, int screenWidth) {
        LivingEntity target = LockOn.target();
        boolean locked = target != null;
        if (target == null && ClientCombat.lastTargetId() != -1 && minecraft.level != null
                && minecraft.level.getEntity(ClientCombat.lastTargetId()) instanceof LivingEntity hit && hit.isAlive()) {
            target = hit;
        }
        if (target == null) {
            targetId = Integer.MIN_VALUE;
            return;
        }
        float hp = Math.min(target.getHealth() / target.getMaxHealth(), 1f);
        float posture = ClientCombat.lastTargetMaxPosture() > 0
                ? Math.min(ClientCombat.lastTargetPosture() / ClientCombat.lastTargetMaxPosture(), 1f) : 0f;
        if (target.getId() != targetId) {
            targetId = target.getId();
            TARGET_HP.snap(hp);
            TARGET_POSTURE.snap(posture);
        }
        TARGET_HP.update(hp);
        TARGET_POSTURE.update(posture);
        Component name = locked ? Component.translatable("hud.noirm.locked_on", target.getDisplayName()) : target.getDisplayName();
        name = Ui.fit(font, name, TARGET_BAR_WIDTH + 40);
        int x = (screenWidth - TARGET_BAR_WIDTH) / 2;
        int y = HudLayout.topCenter();
        HudKit.text(graphics, font, name, screenWidth / 2 - font.width(name) / 2, y, locked ? Theme.TEXT : Theme.TEXT_DIM, 1f);
        int barY = y + font.lineHeight + 1;
        Ui.bar(graphics, x, barY, TARGET_BAR_WIDTH, 3, TARGET_HP.value(), TARGET_HP.ghost(), Theme.HEALTH, HudKit.TRACK);
        if (target.getId() == ClientCombat.lastTargetId() && ClientCombat.lastTargetMaxPosture() > 0) {
            Ui.bar(graphics, x, barY + 4, TARGET_BAR_WIDTH, 1, TARGET_POSTURE.value(), TARGET_POSTURE.ghost(), Theme.AMBER, HudKit.TRACK);
        }
    }

    /** Registers the overlay while the game loads. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("shinobi_bars", ShinobiHudOverlay::render);
        }
    }

    /** Hides vanilla's hearts while the NOIRM health bar is on. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class HeartsHider {
        private HeartsHider() {}

        @SubscribeEvent
        public static void hideHearts(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre event) {
            if (com.noirm.gore.GoreSettings.healthBar()
                    && event.getOverlay().id().equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.PLAYER_HEALTH.id())) {
                event.setCanceled(true);
            }
        }
    }

    /** Clears the bars when leaving a world, so stale values never show on the next one. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class ForgeBus {
        private ForgeBus() {}

        @SubscribeEvent
        public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientShinobiData.reset();
        }
    }

    /** The bar in the player's own chakra colour (docs/WAVE_UNIQUE.md A.8), the theme's blue before it syncs. */
    /** The colour of the beast's chakra on your bar: its cloak's middle tone (assets/noirm/vfx/cloak/<n>.json). */
    private static int beastColour() {
        com.noirm.network.PowerPackets.SyncPowers powers = ClientPowers.get();
        int tails = powers == null ? 9 : powers.tails();
        return 0xFF000000 | com.noirm.client.vfx.VfxDefs.cloak(tails).v1().mid();
    }

    private static int chakraColour() {
        com.noirm.network.PowerPackets.SyncPowers powers = ClientPowers.get();
        int c = powers == null || powers.profile() == null ? 0 : powers.profile().chakraColor();
        return c == 0 ? Theme.CHAKRA : 0xFF000000 | c;
    }
}
