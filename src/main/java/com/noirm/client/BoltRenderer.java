package com.noirm.client;

import com.noirm.network.VfxPackets;
import com.noirm.vfx.LightningVfx;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** The older call for a bolt of lightning ({@link VfxPackets.Bolt}), drawn as a drawn bolt ({@code client/ink}). */
public final class BoltRenderer {
    private BoltRenderer() {}

    public static void add(VfxPackets.Bolt packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        int flags = packet.branches() & 0xFF00, forks = packet.branches() & 0xFF;
        boolean lands = (flags & LightningVfx.IMPACT) != 0;
        Vec3 from = new Vec3(packet.x1(), packet.y1(), packet.z1()), to = new Vec3(packet.x2(), packet.y2(), packet.z2());
        float length = (float) from.distanceTo(to);
        InkLook look = look(packet.color());
        Ink.of(InkKind.BOLT, look).edge(look == InkLook.COLOR ? packet.color() : 0).at(from).to(to).size(Math.max(0.03, packet.width() * 0.8))
                .wide((flags & LightningVfx.GROUND) != 0 ? 0.25 : Math.min(2.2, 0.15 + length * 0.09)).life(Math.max(5, packet.life() + 3))
                .power(lands ? 1 : Math.min(0.85, 0.2 + forks * 0.2)).send(minecraft.level);
    }

    static InkLook look(int c) {
        int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
        if (c == Vfx.LIGHTNING || c == LightningVfx.BLUE_WHITE || b > 200 && g > 130 && r < 200) {
            return InkLook.LIGHTNING;
        }
        if (r + g + b < 160) {
            return InkLook.BLACK_LIGHTNING;
        }
        if (b > 180 && r > g + 30) {
            return InkLook.PURPLE_LIGHTNING;
        }
        return r > 180 && g < 110 && b < 110 ? InkLook.RED_LIGHTNING : InkLook.COLOR;
    }
}
