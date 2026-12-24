package com.noirm.client.rinnegan;

import com.mojang.blaze3d.platform.Lighting;
import com.noirm.network.NoirmNetwork;
import com.noirm.rinnegan.BeastKind;
import com.noirm.rinnegan.RinneBeast;
import com.noirm.rinnegan.RinneBeasts;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** The eight animals, alive, each in a window of the ring: let go on one and it comes, or goes if it is out. */
public final class BeastWheel extends EyeRing {
    public BeastWheel() {
        super(Component.translatable("screen.noirm.beast_wheel"), PathWheel.FIRST, RinnePath.ANIMAL.color());
    }

    private static RinneBeast out(int i) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return null;
        }
        return mc.player.level().getEntitiesOfClass(RinneBeast.class, mc.player.getBoundingBox().inflate(160), b -> b.kind().ordinal() == i && b.isAlive() && b.act() != RinneBeast.SINK
                && mc.player.getUUID().equals(b.caller())).stream().max(java.util.Comparator.comparingDouble(RinneBeast::size)).orElse(null);
    }

    @Override
    int count() {
        return BeastKind.values().length;
    }

    @Override
    void inside(GuiGraphics g, int i, float x, float y, float r, float h, float time, float come) {
        boolean out = out(i) != null;
        g.flush();
        g.pose().pushPose();
        g.pose().translate(x, y + r * 0.10f, 160);
        Lighting.setupForEntityInInventory();
        WheelBeastRenderer.still(BeastKind.byId(i), g.pose(), g.bufferSource(), r * (1.05f + 0.22f * h) * come, 0.65f + 0.35f * Mth.sin(time * 0.5f + i) + h * 0.5f, time + i * 4.1f, (out ? 1f : 0.62f) + 0.30f * h * (out ? 0 : 1));
        g.flush();
        Lighting.setupFor3DItems();
        g.pose().popPose();
    }

    @Override
    Component name(int i) {
        return Component.translatable("beast.noirm.wheel." + BeastKind.byId(i).key());
    }

    @Override
    Component line(int i) {
        return Component.translatable("beast.noirm.wheel." + BeastKind.byId(i).key() + ".trick");
    }

    @Override
    Component more(int i) {
        return out(i) != null ? Component.translatable("screen.noirm.beast_wheel.out") : Component.translatable("screen.noirm.beast_wheel.call", RinneBeasts.COST);
    }

    @Override
    float life(int i) {
        RinneBeast beast = out(i);
        return beast == null ? -1 : beast.getHealth() / Math.max(1, beast.getMaxHealth());
    }

    @Override
    Component hint() {
        return Component.translatable("screen.noirm.beast_wheel.hint", PathWheel.FIRST.getTranslatedKeyMessage());
    }

    @Override
    void chosen(int i) {
        NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.BEAST, i));
    }
}
