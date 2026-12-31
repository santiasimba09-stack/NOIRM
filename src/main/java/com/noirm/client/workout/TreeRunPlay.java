package com.noirm.client.workout;

import com.noirm.Noirm;
import com.noirm.client.ui.HudKit;
import com.noirm.network.NoirmNetwork;
import com.noirm.workout.GymPackets;
import com.noirm.workout.GymWish;
import com.noirm.workout.TreeRun;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Running up a trunk: hold jump and more chakra flows to the feet, let go and it ebbs. The good place wanders and shrinks the higher they are.
 * Below it the feet slip, above it the bark breaks and throws them off.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class TreeRunPlay {
    private static boolean on, held;
    private static float facing, flow, flowBefore, push, good, wide, bad, seed;
    private static double from;
    private static int ticks;
    private static CameraType camera;

    private static final net.minecraft.core.particles.DustParticleOptions CHAKRA = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.35f, 0.72f, 1f), 0.8f);

    private TreeRunPlay() {}

    static void begin() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || on) {
            return;
        }
        float way = TreeRun.trunk(p);
        if (Float.isNaN(way)) {
            return;
        }
        NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.TREE, -1, ""));
        on = true;
        facing = way;
        flow = flowBefore = 0.42f;
        push = 0f;
        bad = 0f;
        ticks = 0;
        from = p.getY();
        seed = p.getRandom().nextFloat() * 100f;
        Minecraft mc = Minecraft.getInstance();
        camera = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        // the trunk before them, dead in the middle of the block they stand in
        p.setYRot(way);
    }

    private static void end(LocalPlayer p, int how) {
        on = false;
        if (camera != null) {
            Minecraft.getInstance().options.setCameraType(camera);
        }
        if (p != null) {
            p.setNoGravity(false);
        }
        NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.TREE, how, ""));
    }

    @SubscribeEvent
    public static void treeTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.START || !on || mc.isPaused()) {
            return;
        }
        LocalPlayer p = mc.player;
        if (p == null || !p.isAlive() || p.hurtTime > 0) {
            end(p, 0);
            return;
        }
        ticks++;
        double high = p.getY() - from;
        Vec3 to = Vec3.directionFromRotation(0, facing);
        // the chakra: it has weight
        push = Mth.lerp(0.22f, push, held ? 0.034f : -0.032f);
        flowBefore = flow;
        flow = Mth.clamp(flow + push, 0f, 1f);
        float fast = 0.035f + (float) Math.min(0.06, high * 0.0011), t = seed + ticks * fast;
        good = 0.5f + 0.24f * (Mth.sin(t) * 0.65f + Mth.sin(t * 2.3f + 1f) * 0.35f) * Math.min(1f, ticks / 40f);
        wide = Math.max(0.055f, 0.17f - (float) high * 0.0022f);
        float off = flow - good;
        boolean slips = off < -wide, breaks = off > wide;
        bad = Mth.clamp(bad + (slips || breaks ? 0.05f + Math.abs(off) * 0.12f : -0.03f), 0f, 1f);
        var level = p.level();
        BlockPos at = BlockPos.containing(p.position().add(to.scale(0.8)).add(0, 0.3, 0)), above = BlockPos.containing(p.position().add(0, 2.05, 0));
        BlockState trunk = level.getBlockState(at);
        boolean crown = !trunk.is(BlockTags.LOGS) || !level.getBlockState(above).getCollisionShape(level, above).isEmpty();
        if (ticks > 4 && crown) {
            p.setDeltaMovement(-to.x * 0.42, 0.42, -to.z * 0.42);
            p.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.3f);
            end(p, high > 3 ? 1 : 0);
            return;
        }
        if (bad >= 1f) { // off
            p.setDeltaMovement(-to.x * (breaks ? 0.5 : 0.2), breaks ? 0.3 : 0.05, -to.z * (breaks ? 0.5 : 0.2));
            p.playSound(breaks ? SoundEvents.WOOD_BREAK : SoundEvents.PLAYER_ATTACK_WEAK, 1f, 0.7f);
            if (breaks) {
                bark(p, to, trunk, 40, 0.3);
            }
            end(p, 0);
            return;
        }
        double up = 0.30 * (1 - 0.55 * bad) * (slips ? 0.35 : 1) * Math.min(1, ticks / 8.0);
        p.setNoGravity(true);
        p.fallDistance = 0;
        // to the middle of their own block, close to the bark
        double side = Math.abs(to.x) > 0.5 ? Mth.clamp(Mth.floor(p.getZ()) + 0.5 - p.getZ(), -0.05, 0.05) : 0, other = Math.abs(to.z) > 0.5 ? Mth.clamp(Mth.floor(p.getX()) + 0.5 - p.getX(), -0.05, 0.05) : 0;
        p.setDeltaMovement(to.x * 0.05 + other, up, to.z * 0.05 + side);
        if (ticks % 5 == 0) {
            p.playSound(slips ? SoundEvents.LADDER_STEP : SoundEvents.WOOD_STEP, 0.7f, 0.9f + 0.3f * (float) Math.min(1, high / 40));
            bark(p, to, trunk, breaks ? 9 : 2, breaks ? 0.16 : 0.05);
        }
        if (!slips && ticks % 2 == 0) {
            level.addParticle(CHAKRA, p.getX() + to.x * 0.28, p.getY() + 0.5, p.getZ() + to.z * 0.28, -to.x * 0.03, -0.05, -to.z * 0.03);
        }
    }

    private static void bark(LocalPlayer p, Vec3 to, BlockState trunk, int n, double wild) {
        var r = p.getRandom();
        for (int i = 0; i < n; i++) {
            p.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, trunk), p.getX() + to.x * 0.3 + (r.nextDouble() - 0.5) * 0.4, p.getY() + 0.4, p.getZ() + to.z * 0.3 + (r.nextDouble() - 0.5) * 0.4,
                    -to.x * wild + (r.nextDouble() - 0.5) * wild, 0.05, -to.z * wild + (r.nextDouble() - 0.5) * wild);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void treeFeet(MovementInputUpdateEvent event) {
        if (!on) {
            return;
        }
        var in = event.getInput();
        held = in.jumping;
        if (in.shiftKeyDown && ticks > 6) {
            Vec3 to = Vec3.directionFromRotation(0, facing);
            event.getEntity().setDeltaMovement(-to.x * 0.4, 0.25, -to.z * 0.4);
            end((LocalPlayer) event.getEntity(), 0);
        }
        in.leftImpulse = in.forwardImpulse = 0f;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void treeMeter(RenderGuiEvent.Post event) {
        if (!on) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        var g = event.getGuiGraphics();
        int w = event.getWindow().getGuiScaledWidth(), h = event.getWindow().getGuiScaledHeight(), x = w / 2 + 62, y0 = h / 2 + 62, tall = 124;
        float in = Mth.clamp(ticks / 8f, 0f, 1f), v = Mth.lerp(event.getPartialTick(), flowBefore, flow);
        int a = (int) (in * 255) << 24;
        g.fill(x - 1, y0 - tall - 1, x + 7, y0 + 1, (int) (in * 200) << 24 | 0x0F0B0A);
        int lo = y0 - Math.round((good - wide) * tall), hi = y0 - Math.round((good + wide) * tall);
        boolean out = Math.abs(v - good) > wide;
        g.fill(x, hi, x + 6, lo, a | (out ? 0x7A6A50 : 0xE9C46A));
        int at = y0 - Math.round(v * tall);
        g.fill(x - 4, at - 1, x + 10, at + 1, a | (out ? 0xC23A2C : 0xF1EADB));
        if (bad > 0f) { // how near they are to falling
            g.fill(x + 9, y0 - Math.round(bad * tall), x + 11, y0, a | 0xC23A2C);
        }
        LocalPlayer p = mc.player;
        if (p != null) {
            GymHud.number(g, (int) Math.max(0, p.getY() - from), x + 34, y0 - tall / 2f, 24, 0xFFF1EADB, in);
        }
        if (ticks < 100) {
            Component how = Component.translatable("hud.noirm.tree.how", mc.options.keyJump.getTranslatedKeyMessage());
            HudKit.text(g, mc.font, how, (w - mc.font.width(how)) / 2, h - 62, 0xFFF1EADB, Mth.clamp((100 - ticks) / 15f, 0f, 1f));
        }
    }
}
