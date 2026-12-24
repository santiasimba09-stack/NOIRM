package com.noirm.client.rinnegan;

import com.mojang.blaze3d.platform.Lighting;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.network.NoirmNetwork;
import com.noirm.rinnegan.BeastKind;
import com.noirm.rinnegan.RinneBeast;
import com.noirm.rinnegan.RinneBeasts;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneScreens;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** The eight beasts: one large and turning, with how tall it stands and what it does; the others beside it. From here one of them can be told to stay. */
public final class BeastPage implements RinnePage {
    private static final int GREEN = 0xFF000000 | RinnePath.ANIMAL.color();
    private static int stays = -1;
    private int chosen;

    static void told(RinneScreens.Roster roster) {
        stays = roster.stays();
    }

    @Override
    public void render(RinneScreen s, GuiGraphics g, int x, int y, int w, int h, int mx, int my, float time) {
        Font font = s.font();
        int cell = Math.min((h - 4) / 4, 62), gx = x, gw = cell * 2 + 4;
        for (int i = 0; i < BeastKind.values().length; i++) {
            BeastKind kind = BeastKind.byId(i);
            int px = gx + i % 2 * (cell + 4), py = y + i / 2 * ((h - 2) / 4), ch = (h - 2) / 4 - 4, id = i;
            float hv = s.hover.get(HoverTracker.key(5, i), mx, my, px, py, cell, ch);
            boolean out = BeastWheel.out(i) != null;
            RinneScreen.plate(g, px, py, cell, ch, 0xFF000000 | kind.color, chosen == i ? 1f : hv * 0.7f);
            beast(g, kind, px + cell / 2f, py + ch * 0.68f, ch * 0.92f, 0.7f + 0.3f * Mth.sin(time * 0.5f + i), time + i * 4, 0.85f + 0.15f * hv);
            if (stays == i) {
                Signs.draw(g, Signs.STAYS, px + cell - 8, py + 8, 13, 0xFFFFFFFF, 1f);
            }
            if (out) {
                IrisArt.halo(g, px + 6, py + 6, 0, 2.6f, 0xFFFFFFFF, GREEN, 1f);
            }
            s.hits.add(new RinneScreen.Hit(px, py, cell, ch, () -> chosen = id, null, Component.translatable("beast.noirm.wheel." + kind.key())));
        }
        BeastKind kind = BeastKind.byId(chosen);
        int bx = gx + gw + 8, bw = x + w - bx, stage = Math.max(70, Math.round(h * 0.56f));
        int tint = 0xFF000000 | kind.color;
        RinneScreen.plate(g, bx, y, bw, stage, tint, 0.3f);
        g.flush();
        g.enableScissor(bx + 1, y + 1, bx + bw - 1, y + stage - 1);
        float floor = y + stage * 0.84f, mid = bx + bw * 0.5f, tall = RinneBeast.tall(kind, ClientRinne.state().used()[RinnePath.ANIMAL.ordinal()] / 100f), grown = tall / kind.height, block = stage * 1.12f * WheelBeastRenderer.fills(kind), px = block / (kind.scale * grown);
        for (int i = 0; i < 3; i++) { // it stands on water
            float at = Mth.frac(time * 0.12f + i / 3f);
            g.flush();
            g.pose().pushPose();
            g.pose().translate(mid, floor, 0);
            g.pose().scale(1f, 0.24f, 1f);
            RinneArt.ring(g, 0, 0, bw * (0.10f + 0.34f * at), 1.6f, i, time * 0.05f, tint, 0.55f * (1 - at));
            g.pose().popPose();
        }
        g.flush();
        g.pose().pushPose();
        g.pose().translate(mid + 10, floor, 200);
        Lighting.setupForEntityInInventory();
        WheelBeastRenderer.still(kind, g.pose(), g.bufferSource(), block, time * 0.35f, time, 1f, 0, 9);
        g.flush();
        Lighting.setupFor3DItems();
        g.pose().popPose();
        // somebody beside it, to see how tall it is
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null) {
            float me = 1.8f * px;
            int scale = Math.max(3, Math.round(me / 1.9f));
            float yb = player.yBodyRot, yr = player.getYRot(), xr = player.getXRot(), yh = player.yHeadRot, yo = player.yHeadRotO;
            player.yBodyRot = 200;
            player.setYRot(200);
            player.setXRot(-12);
            player.yHeadRot = player.yHeadRotO = 200;
            net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventory(g, bx + Math.round(bw * 0.13f), Math.round(floor), scale, new org.joml.Quaternionf().rotateZ(Mth.PI), null, player);
            player.yBodyRot = yb;
            player.setYRot(yr);
            player.setXRot(xr);
            player.yHeadRot = yh;
            player.yHeadRotO = yo;
        }
        g.flush();
        g.disableScissor();
        g.drawString(font, Component.translatable("beast.noirm.wheel." + kind.key()), bx + 8, y + 7, Theme.mix(tint, 0xFFFFFFFF, 0.45f), true);
        Component size = Component.translatable("screen.noirm.rinne.beasts.tall", String.format(java.util.Locale.ROOT, "%.1f", tall));
        Ui.small(g, font, size, bx + bw - 8 - Math.round(font.width(size) * Ui.smallScale()), y + 7, Ui.smallScale(), 0xFFB9AED2);
        int ty = y + stage + 5, foot = y + h - 19;
        ty = RinneScreen.small(g, font, Component.translatable("beast.noirm.wheel." + kind.key() + ".trick"), bx, ty, bw, foot - 4, 0xFFF0EAFB) + 2;
        ty = RinneScreen.small(g, font, Component.translatable("beast.noirm.wheel." + kind.key() + ".more"), bx, ty, bw, foot - 4, 0xFFB9AED2) + 2;
        boolean out = BeastWheel.out(chosen) != null, open = ClientRinne.open();
        int half = (bw - 6) / 2, id = chosen;
        s.button(g, 11, bx, foot, half, 16, Component.translatable(out ? "screen.noirm.rinne.beasts.away" : "screen.noirm.rinne.beasts.call"), tint, open, mx, my, () -> {
            if (ClientRinne.path() != RinnePath.ANIMAL) {
                NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.TURN, RinnePath.ANIMAL.ordinal()));
            }
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.BEAST, id));
        }, open ? Component.translatable("screen.noirm.beast_wheel.call", RinneBeasts.COST) : Component.translatable("screen.noirm.rinne.six.closed"));
        s.button(g, 12, bx + half + 6, foot, bw - half - 6, 16, Component.translatable(stays == chosen ? "screen.noirm.rinne.beasts.leaves" : "screen.noirm.rinne.beasts.stays"), GREEN, true, mx, my,
                () -> NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.STAYS, id)), Component.translatable("screen.noirm.rinne.beasts.stays.tip"));
    }

    private static void beast(GuiGraphics g, BeastKind kind, float x, float y, float size, float turn, float time, float lit) {
        g.flush();
        g.pose().pushPose();
        g.pose().translate(x, y, 140);
        Lighting.setupForEntityInInventory();
        WheelBeastRenderer.still(kind, g.pose(), g.bufferSource(), size, turn, time, lit);
        g.flush();
        Lighting.setupFor3DItems();
        g.pose().popPose();
    }
}
