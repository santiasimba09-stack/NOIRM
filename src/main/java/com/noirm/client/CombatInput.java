package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.client.flow.FlowHud;
import com.noirm.combat.AttackInput;
import com.noirm.network.CombatInputPackets;
import com.noirm.network.NoirmNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Turns key presses into combat requests. With combat mode off, nothing changes; with it on:
 * left click = light attack, right click (empty hand, sword, kunai or staff) = heavy, crouch +
 * right click = launcher, back + right click with a kunai = throw it, and mining is disabled.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class CombatInput {
    private static boolean guardSent;
    private static boolean useWasDown;

    /** How long S has been held (ticks). */
    private static int backHeldTicks;

    private CombatInput() {}

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        ClientCombat.tick();
        backHeldTicks = player.input.forwardImpulse < 0 ? backHeldTicks + 1 : 0; // holding back, not a tap (a backflip)
        while (CombatKeys.COMBAT_MODE.consumeClick()) {
            setCombatMode(player, !ClientCombat.isCombatMode());
        }
        while (CombatKeys.STYLE.consumeClick()) {
            NoirmNetwork.sendToServer(new CombatInputPackets.CycleStyle());
        }
        while (CombatKeys.STYLE_PICKER.consumeClick()) {
            if (minecraft.screen == null) {
                NoirmNetwork.sendToServer(new com.noirm.combat.StylePackets.Open());
            }
        }
        if (!ClientCombat.isCombatMode()) {
            while (CombatKeys.DODGE.consumeClick()) { }
            while (CombatKeys.GRAB.consumeClick()) { }
            while (CombatKeys.LOCK_ON.consumeClick()) { }
            sendGuard(false);
        } else {
            while (CombatKeys.DODGE.consumeClick()) {
                NoirmNetwork.sendToServer(new CombatInputPackets.Dodge(player.input.forwardImpulse, player.input.leftImpulse,
                        backHeldTicks >= com.noirm.combat.Evasions.BACK_HELD_TICKS));
                com.noirm.movement.MovementFeel.noteDodge(player); // the roll: no landing recovery
            }
            while (CombatKeys.LOCK_ON.consumeClick()) {
                LockOn.toggle(minecraft);
            }
            while (CombatKeys.GRAB.consumeClick()) {
                if (!SealLockInput.refuse(player)) { // no grabs while forming seals
                    NoirmNetwork.sendToServer(new CombatInputPackets.Attack(AttackInput.GRAB));
                }
            }
            sendGuard(CombatKeys.GUARD.isDown() && minecraft.screen == null);
            LockOn.tick(minecraft);
        }
        useWasDown = minecraft.options.keyUse.isDown();
    }

    /** Whether the server says we fight in a flow style (one with a deck), so sneak + left click means the third slot. */
    private static boolean inFlowStyle() {
        var flow = FlowHud.state();
        return flow != null && !flow.style().isEmpty();
    }

    /** In combat mode, mouse buttons become attacks instead of vanilla actions. */
    @SubscribeEvent
    public static void interaction(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!ClientCombat.isCombatMode() || player == null) {
            return;
        }
        if (event.isUseItem() && Minecraft.getInstance().hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                && (hit.getEntity() instanceof com.noirm.entity.MasterNinja m && !m.isFighting() || hit.getEntity() instanceof com.noirm.entity.VillageMerchant)) {
            return; // somebody who isn't fighting: you lower your hands and talk
        }
        if (event.isAttack()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            // Sneak + left click: the third deck slot, in a flow style only (the old styles keep their back attack).
            NoirmNetwork.sendToServer(new CombatInputPackets.Attack(player.isShiftKeyDown() && !player.isSprinting() && inFlowStyle()
                    ? AttackInput.THIRD : directional(player, AttackInput.LIGHT)));
        } else if (event.isUseItem() && event.getHand() == InteractionHand.MAIN_HAND && isCombatHand(player.getMainHandItem())
                && !throwsInstead(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (!useWasDown && !SealLockInput.refuse(player)) { // holding right click repeats; only a fresh press attacks
                NoirmNetwork.sendToServer(new CombatInputPackets.Attack(player.isShiftKeyDown() ? AttackInput.LAUNCHER : directional(player, AttackInput.HEAVY)));
            }
        }
    }

    /**
     * Sprinting turns an attack into a dash attack; holding back (and not forward) into a back
     * attack. Plain walking forward doesn't count, since you hold W through most of a fight.
     */
    private static AttackInput directional(LocalPlayer player, AttackInput input) {
        boolean heavy = input == AttackInput.HEAVY;
        if (player.isSprinting()) {
            return heavy ? AttackInput.FORWARD_HEAVY : AttackInput.FORWARD_LIGHT;
        }
        if (player.input.forwardImpulse < 0) {
            return heavy ? AttackInput.BACK_HEAVY : AttackInput.BACK_LIGHT;
        }
        return input;
    }

    /** No mining in combat mode. */
    @SubscribeEvent
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getLevel().isClientSide() && ClientCombat.isCombatMode()) {
            event.setCanceled(true);
        }
    }

    /**
     * Respawned after a death: the fight is over. Combat mode, the guard and the last moves start clean (the server
     * gives the new body a fresh combat state and says so too). A trip through a portal also makes a new client
     * body, but the old one is alive then, and the fight goes on.
     */
    @SubscribeEvent
    public static void respawned(ClientPlayerNetworkEvent.Clone event) {
        if (event.getOldPlayer().isDeadOrDying()) {
            guardSent = false;
            ClientCombat.reset();
            com.noirm.client.anim.HumanoidAnimator.forgetPlayer(event.getOldPlayer().getId());
        }
    }

    /**
     * Another player died and left: forget the moves the server started on their body, or their respawned body (same
     * entity id) would show the dead one's stance for a few seconds, or rejoin a long move.
     */
    @SubscribeEvent
    public static void playerLeft(net.minecraftforge.event.entity.EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof net.minecraft.world.entity.player.Player player
                && player.isDeadOrDying()) {
            com.noirm.client.anim.HumanoidAnimator.forgetPlayer(player.getId());
        }
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        guardSent = false;
        ClientCombat.reset();
    }

    private static void setCombatMode(LocalPlayer player, boolean enabled) {
        ClientCombat.setLocalCombatMode(enabled);
        NoirmNetwork.sendToServer(new CombatInputPackets.SetCombatMode(enabled));
        player.displayClientMessage(Component.translatable(enabled ? "message.noirm.combat_mode.on" : "message.noirm.combat_mode.off"), true);
        if (!enabled) {
            LockOn.clear();
            sendGuard(false);
        }
    }

    private static void sendGuard(boolean raised) {
        if (raised != guardSent) {
            guardSent = raised;
            NoirmNetwork.sendToServer(new CombatInputPackets.Guard(raised));
        }
    }

    /**
     * Right click becomes a heavy attack only with an empty hand, a sword or a weapon with a
     * moveset (kunai, staff, chakra blades), so eating and placing blocks still work.
     */
    private static boolean isCombatHand(ItemStack stack) {
        return stack.isEmpty() || stack.getItem() instanceof SwordItem || com.noirm.weapon.WeaponMoves.isMeleeWeapon(stack);
    }

    /** Holding back (S) with a kunai: right click throws it instead of a back heavy. */
    private static boolean throwsInstead(LocalPlayer player) {
        return com.noirm.weapon.WeaponMoves.throwsOnUse(player.getMainHandItem()) && !player.isShiftKeyDown()
                && directional(player, AttackInput.HEAVY) == AttackInput.BACK_HEAVY;
    }
}
