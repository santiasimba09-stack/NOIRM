package com.noirm.client.rinnegan;

import com.noirm.client.eyes.MangekyoWheel;
import com.noirm.client.ui.Theme;
import com.noirm.network.NoirmNetwork;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneSix;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;

/** The faces of your six, alive in their windows: let go on one and you are that one; in the middle, and all of them go where you look. */
public final class SixWheel extends EyeRing {
    private static RinnePackets.Bodies now = RinnePackets.Bodies.NONE;

    public SixWheel() {
        super(Component.translatable("screen.noirm.six_wheel"), PathWheel.shown(0), RinnePath.OUTER.color());
    }

    public static void bodies(RinnePackets.Bodies bodies) {
        now = bodies;
    }

    /** Is any of them up? */
    static boolean any() {
        for (int id : now.ids()) {
            if (id > 0) {
                return true;
            }
        }
        return false;
    }

    private static LivingEntity body(int i) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && i < now.ids().length && now.ids()[i] > 0 && mc.level.getEntity(now.ids()[i]) instanceof LivingEntity living && living.isAlive() ? living : null;
    }

    @Override
    int count() {
        return RinneSix.COUNT;
    }

    @Override
    void inside(GuiGraphics g, int i, float x, float y, float r, float h, float time, float come) {
        LivingEntity body = body(i);
        if (body == null) {
            MangekyoWheel.glyph(g, font, RinnePath.byId(i).glyph(), x, y - 1, Math.max(1.5f, r / 16f), Theme.mix(0xFF000000 | RinnePath.byId(i).color(), 0xFF2A2436, 0.6f), come);
            return;
        }
        int half = Math.round(r * 0.72f), scale = Math.round(r * 1.35f / Math.max(1f, body.getBbHeight() / 1.8f));
        g.flush();
        g.enableScissor(Math.round(x) - half, Math.round(y) - half, Math.round(x) + half, Math.round(y) + Math.round(r * 0.80f));
        float turn = 0.35f * Mth.sin(time * 0.6f + i * 1.3f) * (1 - h);
        float yBody = body.yBodyRot, yHead = body.yHeadRot, yHeadO = body.yHeadRotO, xRot = body.getXRot(), yRot = body.getYRot();
        body.yBodyRot = 180 + turn * 40;
        body.setYRot(180 + turn * 55);
        body.setXRot(0);
        body.yHeadRot = body.getYRot();
        body.yHeadRotO = body.getYRot();
        com.noirm.client.anim.HumanoidAnimator.portrait(body, () -> InventoryScreen.renderEntityInInventory(g, Math.round(x), Math.round(y + scale * 1.62f * body.getBbHeight() / 1.8f), scale, new Quaternionf().rotateZ(Mth.PI), null, body));
        body.yBodyRot = yBody;
        body.setYRot(yRot);
        body.setXRot(xRot);
        body.yHeadRot = yHead;
        body.yHeadRotO = yHeadO;
        g.flush();
        g.disableScissor();
    }

    @Override
    Component name(int i) {
        return i < now.names().size() && !now.names().get(i).getString().isEmpty() ? now.names().get(i) : Component.translatable("path.noirm." + RinnePath.byId(i).key());
    }

    @Override
    Component line(int i) {
        return Component.translatable("path.noirm." + RinnePath.byId(i).key()).append(": ").append(Component.translatable("screen.noirm.six_wheel." + RinnePath.byId(i).key()));
    }

    @Override
    Component more(int i) {
        int id = i < now.ids().length ? now.ids()[i] : -1;
        return Component.translatable(body(i) != null ? "screen.noirm.six_wheel.be" : id > 0 ? "screen.noirm.six_wheel.far" : id == 0 ? "screen.noirm.six_wheel.fallen" : "screen.noirm.six_wheel.none");
    }

    @Override
    float life(int i) {
        LivingEntity body = body(i);
        return body == null ? -1 : body.getHealth() / Math.max(1, body.getMaxHealth());
    }

    @Override
    Component hint() {
        return Component.translatable("screen.noirm.six_wheel.hint", key.getTranslatedKeyMessage());
    }

    @Override
    void chosen(int i) {
        NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.SIX, i));
    }

    @Override
    void middle() {
        NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.SIX, -1));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) { // they lie down again
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.SIX, -2));
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
