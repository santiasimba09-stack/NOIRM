package com.noirm.client.wear;

import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.network.NoirmNetwork;
import com.noirm.vfx.VfxSettings;
import com.noirm.wear.WardrobeData;
import com.noirm.wear.WardrobeSlots;
import com.noirm.wear.WearPackets;
import com.noirm.wear.WearSlot;
import com.noirm.wear.Wearables;
import com.noirm.wear.Worn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.joml.Quaternionf;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The clothes part of the inventory (docs/WAVE_WARDROBE.md): a window of Minecraft's own kind on the left of it with our places, a shirt button
 * that opens and closes it, an eye on every worn thing, a line to roll sleeves up, and the picture of you, which can be turned and enlarged and
 * tries on whatever you point at.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class WardrobePanel {
    private static final int W = 68, H = 166, LEFT = WardrobeSlots.LEFT + 1;
    private static final int LINE_Y = 147, LINE_X = LEFT + 6, LINE_W = W - 26;
    private static float turn, zoom = 1f;
    private static boolean turning, rolling;
    /** The worn thing whose sleeves the line below speaks of. */
    private static WearSlot chosen;
    private static ItemStack[] creativeWas;
    private static Field slotX, slotY;

    private WardrobePanel() {}

    // ------------------------------------------------------------ where things are

    private static boolean ours(Screen screen) {
        return screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen c && c.isInventoryOpen();
    }

    /** The window's place on the screen, if it is open (for {@link com.noirm.client.JeiSide}). */
    public static List<net.minecraft.client.renderer.Rect2i> area(AbstractContainerScreen<?> screen) {
        return open(screen) ? List.of(new net.minecraft.client.renderer.Rect2i(screen.getGuiLeft() + LEFT, screen.getGuiTop(), W, H)) : List.of();
    }

    private static boolean open(Screen screen) {
        return ours(screen) && VfxSettings.clothesPanel() && !(screen instanceof InventoryScreen i && i.getRecipeBookComponent().isVisible());
    }

    /** x, y, wide and high of the picture of yourself, from the window's corner. */
    private static int[] picture(Screen screen) {
        return screen instanceof InventoryScreen ? new int[]{26, 8, 49, 70} : new int[]{73, 6, 32, 43};
    }

    private static int[] button(Screen screen) {
        return screen instanceof InventoryScreen ? new int[]{127, 61, 18, 18} : new int[]{127, 30, 18, 18};
    }

    private static boolean in(int[] box, double x, double y) {
        return x >= box[0] && y >= box[1] && x < box[0] + box[2] && y < box[1] + box[3];
    }

    /** The place a slot of the window stands for: one of ours, or one of Minecraft's four of armour.
     *  {@code getSlotIndex}, never {@code getContainerSlot}: the creative window wraps every slot, and a wrapper's own number is its place in the window (the 0.66.0 crash). */
    private static WearSlot place(AbstractContainerScreen<?> screen, Slot slot) {
        if (slot.container instanceof WardrobeSlots.Rack) {
            return WearSlot.OURS.get(slot.getSlotIndex());
        }
        if (slot.container == Minecraft.getInstance().player.getInventory() && slot.getSlotIndex() >= 36 && slot.getSlotIndex() < 40) {
            return Wearables.armour(EquipmentSlot.byTypeAndIndex(EquipmentSlot.Type.ARMOR, slot.getSlotIndex() - 36));
        }
        return null;
    }

    private static WardrobeData data() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? null : Wearables.of(player);
    }

    // ------------------------------------------------------------ drawing

    @SubscribeEvent
    public static void panelReady(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        WardrobeSlots.shown = open(screen);
        if (screen instanceof CreativeModeInventoryScreen) {
            for (Slot slot : screen.getMenu().slots) { // the creative window lays every slot out itself, ours among the hotbar
                if (slot.container instanceof WardrobeSlots.Rack) {
                    WearSlot at = place(screen, slot);
                    move(slot, WardrobeSlots.x(at), WardrobeSlots.y(at));
                }
            }
        }
    }

    private static void move(Slot slot, int x, int y) {
        if (slot.x == x && slot.y == y) {
            return;
        }
        try {
            if (slotX == null) {
                slotX = ObfuscationReflectionHelper.findField(Slot.class, "f_40220_");
                slotY = ObfuscationReflectionHelper.findField(Slot.class, "f_40221_");
            }
            slotX.setInt(slot, x);
            slotY.setInt(slot, y);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SubscribeEvent
    public static void panelBack(ContainerScreenEvent.Render.Background event) {
        AbstractContainerScreen<?> screen = event.getContainerScreen();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !ours(screen)) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int left = screen.getGuiLeft(), top = screen.getGuiTop();
        g.pose().pushPose();
        g.pose().translate(left, top, 0);
        int[] b = button(screen);
        boolean over = in(b, event.getMouseX() - left, event.getMouseY() - top);
        raised(g, b[0], b[1], b[2], b[3], over ? 0xFF8892C8 : 0xFF8B8B8B);
        shirt(g, b[0] + 3, b[1] + 3, open(screen));
        if (open(screen)) {
            window(g, LEFT, 0, W, H);
            g.drawString(Minecraft.getInstance().font, Component.translatable("screen.noirm.clothes"), LEFT + 6, 7, 0xFF404040, false);
            for (WearSlot slot : WearSlot.OURS) {
                well(g, WardrobeSlots.x(slot) - 1, WardrobeSlots.y(slot) - 1, 18, 18);
            }
            line(g, player, event.getMouseX() - left, event.getMouseY() - top);
        }
        g.pose().popPose();
        picture(g, screen, player, left, top, event.getMouseX(), event.getMouseY());
    }

    /** The strip at the bottom: how long the chosen piece's sleeves are, and a button to wear it another way. */
    private static void line(GuiGraphics g, LocalPlayer player, double mx, double my) {
        ItemStack stack = chosen == null ? ItemStack.EMPTY : Wearables.worn(player, chosen);
        if (stack.isEmpty()) {
            return;
        }
        if (Wearables.rolls(stack)) {
            float t = length(stack);
            well(g, LINE_X, LINE_Y + 4, LINE_W, 4);
            g.fill(LINE_X + 1, LINE_Y + 5, LINE_X + 1 + Math.round((LINE_W - 2) * t), LINE_Y + 7, 0xFF5A6A9C);
            int x = LINE_X + Math.round((LINE_W - 5) * t);
            raised(g, x, LINE_Y, 5, 12, in(new int[]{LINE_X, LINE_Y, LINE_W, 12}, mx, my) || rolling ? 0xFFDFE3F5 : 0xFFC6C6C6);
        }
        if (Wearables.turns(stack)) {
            int[] t = turnButton();
            raised(g, t[0], t[1], t[2], t[3], in(t, mx, my) ? 0xFF8892C8 : 0xFF8B8B8B);
            g.fill(t[0] + 3, t[1] + 3, t[0] + 9, t[1] + 4, 0xFFFFFFFF);
            g.fill(t[0] + 8, t[1] + 4, t[0] + 9, t[1] + 7, 0xFFFFFFFF);
            g.fill(t[0] + 3, t[1] + 8, t[0] + 9, t[1] + 9, 0xFFFFFFFF);
            g.fill(t[0] + 3, t[1] + 5, t[0] + 4, t[1] + 8, 0xFFFFFFFF);
        }
    }

    private static int[] turnButton() {
        return new int[]{LEFT + W - 18, LINE_Y, 12, 12};
    }

    private static float length(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains(Worn.TAG) && stack.getTagElement(Worn.TAG).contains("L") ? stack.getTagElement(Worn.TAG).getFloat("L") : 1f;
    }

    /** You, turned and as close as you like, and wearing what you point at. Minecraft's own picture stays until one of these is wanted. */
    private static void picture(GuiGraphics g, AbstractContainerScreen<?> screen, LocalPlayer player, int left, int top, int mx, int my) {
        Slot under = screen.getSlotUnderMouse();
        ItemStack tried = under == null || place(screen, under) != null ? ItemStack.EMPTY : under.getItem();
        boolean trying = !tried.isEmpty() && Wearables.look(tried) != null;
        if (!trying && turn == 0f && zoom == 1f) {
            return;
        }
        int[] p = picture(screen);
        int x = left + p[0], y = top + p[1];
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        g.enableScissor(x, y, x + p[2], y + p[3]);
        g.fill(x, y, x + p[2], y + p[3], 0xFF000000);
        float yBody = player.yBodyRot, yRot = player.getYRot(), xRot = player.getXRot(), head = player.yHeadRot, headO = player.yHeadRotO;
        float look = (float) Math.atan((y + p[3] * .3f - my) / 40f);
        float side = turning ? 0f : (float) Math.atan((x + p[2] / 2f - mx) / 40f);
        player.yBodyRot = 180f + turn + side * 20f;
        player.setYRot(180f + turn + side * 40f);
        player.setXRot(-look * 20f);
        player.yHeadRot = player.getYRot();
        player.yHeadRotO = player.getYRot();
        if (trying) {
            WornBy.tryOn(player, tried);
        }
        int scale = Math.round((screen instanceof InventoryScreen ? 30 : 20) * zoom);
        int feet = Math.round(y + p[3] - 3 + (zoom - 1f) * scale * 1.1f);
        InventoryScreen.renderEntityInInventory(g, x + p[2] / 2, feet, scale, new Quaternionf().rotateZ((float) Math.PI), Axis.XP.rotation(look * .35f), player);
        if (trying) {
            WornBy.forget(player);
        }
        player.yBodyRot = yBody;
        player.setYRot(yRot);
        player.setXRot(xRot);
        player.yHeadRot = head;
        player.yHeadRotO = headO;
        g.disableScissor();
        g.pose().popPose();
    }

    /** The eyes: over the slots, so that a hidden thing says so. */
    @SubscribeEvent
    public static void panelFront(ContainerScreenEvent.Render.Foreground event) {
        AbstractContainerScreen<?> screen = event.getContainerScreen();
        WardrobeData data = data();
        if (data == null || !ours(screen)) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        double mx = event.getMouseX() - screen.getGuiLeft(), my = event.getMouseY() - screen.getGuiTop();
        g.pose().pushPose();
        g.pose().translate(0, 0, 210);
        for (Slot slot : screen.getMenu().slots) {
            WearSlot at = slot.isActive() && slot.hasItem() ? place(screen, slot) : null;
            if (at != null) {
                boolean hidden = data.hidden(at);
                if (hidden || in(new int[]{slot.x - 1, slot.y - 1, 18, 18}, mx, my)) {
                    eye(g, slot.x + 9, slot.y - 1, hidden, in(eyeBox(slot), mx, my));
                }
            }
        }
        g.pose().popPose();
    }

    private static int[] eyeBox(Slot slot) {
        return new int[]{slot.x + 9, slot.y - 1, 8, 6};
    }

    private static void eye(GuiGraphics g, int x, int y, boolean closed, boolean over) {
        g.fill(x, y, x + 8, y + 6, 0xE0202028);
        int c = over ? 0xFFFFE58A : 0xFFF2F2F2;
        if (closed) {
            g.fill(x + 1, y + 2, x + 2, y + 3, c);
            g.fill(x + 2, y + 3, x + 6, y + 4, c);
            g.fill(x + 6, y + 2, x + 7, y + 3, c);
        } else {
            g.fill(x + 2, y + 1, x + 6, y + 2, c);
            g.fill(x + 1, y + 2, x + 7, y + 4, c);
            g.fill(x + 2, y + 4, x + 6, y + 5, c);
            g.fill(x + 3, y + 2, x + 5, y + 4, 0xFF202028);
        }
    }

    // ------------------------------------------------------------ Minecraft's grey window, by hand (any texture pack keeps its own slots)

    private static void window(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h, 0xFF000000);
        g.fill(x, y + 1, x + w, y + h - 1, 0xFF000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFC6C6C6);
        g.fill(x + 1, y + 1, x + w - 2, y + 3, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + 3, y + h - 2, 0xFFFFFFFF);
        g.fill(x + 2, y + h - 3, x + w - 1, y + h - 1, 0xFF555555);
        g.fill(x + w - 3, y + 2, x + w - 1, y + h - 1, 0xFF555555);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xFFC6C6C6);
    }

    private static void well(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF8B8B8B);
        g.fill(x, y, x + w - 1, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + h - 1, 0xFF373737);
        g.fill(x + 1, y + h - 1, x + w, y + h, 0xFFFFFFFF);
        g.fill(x + w - 1, y + 1, x + w, y + h, 0xFFFFFFFF);
    }

    private static void raised(GuiGraphics g, int x, int y, int w, int h, int colour) {
        g.fill(x, y, x + w, y + h, 0xFF000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, colour);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x80FFFFFF);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, 0x80FFFFFF);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x60000000);
        g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, 0x60000000);
    }

    private static void shirt(GuiGraphics g, int x, int y, boolean on) {
        int c = on ? 0xFFFFFFFF : 0xFFD0D0D0;
        g.fill(x + 1, y + 1, x + 4, y + 2, c);
        g.fill(x + 8, y + 1, x + 11, y + 2, c);
        g.fill(x, y + 2, x + 12, y + 5, c);
        g.fill(x + 5, y + 2, x + 7, y + 3, 0xFF5B5B5B);
        g.fill(x + 3, y + 5, x + 9, y + 11, c);
        g.fill(x, y + 5, x + 2, y + 6, c);
        g.fill(x + 10, y + 5, x + 12, y + 6, c);
    }

    // ------------------------------------------------------------ the mouse

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void panelPressed(ScreenEvent.MouseButtonPressed.Pre event) {
        LocalPlayer player = Minecraft.getInstance().player;
        WardrobeData data = data();
        if (data == null || !ours(event.getScreen()) || !(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        double x = event.getMouseX() - screen.getGuiLeft(), y = event.getMouseY() - screen.getGuiTop();
        boolean empty = screen.getMenu().getCarried().isEmpty();
        if (in(button(screen), x, y)) {
            click();
            if (screen instanceof InventoryScreen i && i.getRecipeBookComponent().isVisible()) {
                VfxSettings.setClothesPanel(true); // the book lies where the clothes would: close it (its own button does that)
                i.getRecipeBookComponent().toggleVisibility();
                Minecraft.getInstance().setScreen(new InventoryScreen(player));
            } else {
                VfxSettings.setClothesPanel(!VfxSettings.clothesPanel());
            }
            event.setCanceled(true);
            return;
        }
        for (Slot slot : screen.getMenu().slots) {
            WearSlot at = slot.isActive() && slot.hasItem() ? place(screen, slot) : null;
            if (at != null && in(eyeBox(slot), x, y) && empty) {
                click();
                data.setHidden(at, !data.hidden(at));
                NoirmNetwork.sendToServer(new WearPackets.Hide(at.ordinal(), data.hidden(at)));
                event.setCanceled(true);
                return;
            }
            if (at != null && event.getButton() == 1 && empty && in(new int[]{slot.x - 1, slot.y - 1, 18, 18}, x, y)
                    && (Wearables.rolls(slot.getItem()) || Wearables.turns(slot.getItem()))) {
                click();
                chosen = at;
                event.setCanceled(true);
                return;
            }
        }
        if (open(screen) && in(new int[]{LEFT, 0, W, H}, x, y)) {
            ItemStack stack = chosen == null ? ItemStack.EMPTY : Wearables.worn(player, chosen);
            if (!stack.isEmpty() && Wearables.rolls(stack) && in(new int[]{LINE_X - 2, LINE_Y - 1, LINE_W + 4, 14}, x, y)) {
                rolling = true;
                roll(player, x);
                event.setCanceled(true);
            } else if (!stack.isEmpty() && Wearables.turns(stack) && in(turnButton(), x, y)) {
                click();
                Wearables.adjust(player, chosen, -1f);
                NoirmNetwork.sendToServer(new WearPackets.Adjust(chosen.ordinal(), -1f));
                event.setCanceled(true);
            } else if (overNoSlot(screen, x, y)) {
                event.setCanceled(true); // the panel isn't "outside": nothing is thrown away here
            }
            return;
        }
        if (in(picture(screen), x, y) && empty) {
            if (event.getButton() == 1) {
                turn = 0f;
                zoom = 1f;
            } else {
                turning = true;
            }
            event.setCanceled(true);
        }
    }

    private static boolean overNoSlot(AbstractContainerScreen<?> screen, double x, double y) {
        for (Slot slot : screen.getMenu().slots) {
            if (slot.isActive() && in(new int[]{slot.x - 1, slot.y - 1, 18, 18}, x, y)) {
                return false;
            }
        }
        return true;
    }

    private static void roll(LocalPlayer player, double x) {
        float t = (float) Math.max(0, Math.min(1, (x - LINE_X - 2) / (LINE_W - 5)));
        Wearables.adjust(player, chosen, t);
    }

    @SubscribeEvent
    public static void panelDragged(ScreenEvent.MouseDragged.Pre event) {
        if (turning) {
            turn = (float) ((turn - event.getDragX() * 3.2) % 360);
            event.setCanceled(true);
        } else if (rolling && event.getScreen() instanceof AbstractContainerScreen<?> screen && chosen != null) {
            roll(Minecraft.getInstance().player, event.getMouseX() - screen.getGuiLeft());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void panelReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        if (rolling && chosen != null && Minecraft.getInstance().player != null) {
            NoirmNetwork.sendToServer(new WearPackets.Adjust(chosen.ordinal(), length(Wearables.worn(Minecraft.getInstance().player, chosen))));
        }
        if (turning || rolling) {
            event.setCanceled(true);
        }
        turning = rolling = false;
    }

    @SubscribeEvent
    public static void panelScrolled(ScreenEvent.MouseScrolled.Pre event) {
        if (ours(event.getScreen()) && event.getScreen() instanceof AbstractContainerScreen<?> screen
                && in(picture(screen), event.getMouseX() - screen.getGuiLeft(), event.getMouseY() - screen.getGuiTop())) {
            zoom = Math.max(1f, Math.min(2.6f, zoom + (float) event.getScrollDelta() * .15f));
            event.setCanceled(true);
        }
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    /** What a button or a worn thing does, said beside the mouse. */
    @SubscribeEvent
    public static void panelTips(ScreenEvent.Render.Post event) {
        if (!ours(event.getScreen()) || !(event.getScreen() instanceof AbstractContainerScreen<?> screen) || !screen.getMenu().getCarried().isEmpty()) {
            return;
        }
        double x = event.getMouseX() - screen.getGuiLeft(), y = event.getMouseY() - screen.getGuiTop();
        List<Component> tip = new ArrayList<>();
        if (in(button(screen), x, y)) {
            tip.add(Component.translatable("screen.noirm.clothes"));
        } else if (open(screen) && !rolling) {
            for (Slot slot : screen.getMenu().slots) {
                if (slot.container instanceof WardrobeSlots.Rack && slot.isActive() && !slot.hasItem() && in(new int[]{slot.x - 1, slot.y - 1, 18, 18}, x, y)) {
                    tip.add(Component.translatable("wear.noirm.slot." + place(screen, slot).key()));
                }
            }
            LocalPlayer player = Minecraft.getInstance().player;
            ItemStack stack = chosen == null ? ItemStack.EMPTY : Wearables.worn(player, chosen);
            if (!stack.isEmpty() && Wearables.rolls(stack) && in(new int[]{LINE_X, LINE_Y, LINE_W, 12}, x, y)) {
                tip.add(Component.translatable("screen.noirm.clothes.roll", stack.getHoverName()));
            } else if (!stack.isEmpty() && Wearables.turns(stack) && in(turnButton(), x, y)) {
                tip.add(Component.translatable("screen.noirm.clothes.turn", stack.getHoverName()));
            }
        }
        if (!tip.isEmpty()) {
            event.getGuiGraphics().renderComponentTooltip(Minecraft.getInstance().font, tip, event.getMouseX(), event.getMouseY());
        }
    }

    // ------------------------------------------------------------ creative

    /** In creative this computer owns the inventory: it tells the world what changed in our places. */
    @SubscribeEvent
    public static void panelTick(TickEvent.ClientTickEvent event) {
        WardrobeData data = data();
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (data == null || !(Minecraft.getInstance().screen instanceof CreativeModeInventoryScreen)) {
            creativeWas = null;
            return;
        }
        ItemStack[] now = WearSlot.OURS.stream().map(s -> data.get(s).copy()).toArray(ItemStack[]::new);
        if (creativeWas != null) {
            for (int i = 0; i < now.length; i++) {
                if (!ItemStack.matches(now[i], creativeWas[i])) {
                    NoirmNetwork.sendToServer(new WearPackets.CreativeWear(i, now[i]));
                }
            }
        }
        creativeWas = Arrays.copyOf(now, now.length);
    }
}
