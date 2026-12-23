package com.noirm.client.eyes;

import com.noirm.client.ClientPowers;
import com.noirm.Noirm;
import com.noirm.client.ui.Theme;
import com.noirm.dojutsu.EyePackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.time.TimeFlow;
import com.noirm.impact.FeelSettings;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The moment your Sharingan opens (questions 38 and 39): a second and a half. The view cuts to your face, eyes shut,
 * the world grey; on the heartbeat they open, the tomoe spin up, and you are back behind your own eyes with a red
 * ring running out from the middle, the world sharp behind it. A new tomoe is a shorter cut to your open eyes: the
 * tomoe spin and the new one grows out of the pupil. When a Mangekyō opens for the first time everything stops: the
 * tomoe spin, melt together and set as the new pattern; then the world comes slowly back to speed, and the eyes use their
 * first power by themselves ({@link com.noirm.dojutsu.FirstLight}). {@code /noirm feel camera false} keeps your own view.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class AwakeningScene {
    /**
     * How long each cut is, in ms: the eyes open (or start to turn) at {@code open}, the great iris covers the face from
     * {@code bloom}, the view comes back at {@code back}, the scene ends at {@code length}, its title at {@code title}.
     */
    private enum Cut {
        FIRST(480, 710, 1130, 1500, 3800), TOMOE(120, 420, 1350, 1750, 3900), PATTERN(700, 1500, 4300, 4900, 7600),
        /** The Rinnegan ({@link com.noirm.client.rinnegan.RinneOpening} draws it). */
        RINGS(200, 700, 7600, 8600, 12200);

        final int open, bloom, back, length, title;

        Cut(int open, int bloom, int back, int length, int title) {
            this.open = open;
            this.bloom = bloom;
            this.back = back;
            this.length = length;
            this.title = title;
        }
    }

    /** A new pattern: the tomoe melt from {@link #MELT} and it stands at {@link #SET}; the power fires at {@link #FIRES}. */
    private static final int MELT = 2100, SET = 3300, FIRES = 4900, FULL_SPEED = 6600;
    private static final float EYE = 1.62f;

    private static EyePackets.Opened scene;
    private static Cut cut = Cut.FIRST;
    private static boolean set, fired;
    private static long startedAt;
    private static Lens lens;
    private static CameraType before;
    private static boolean struck;
    /** Where the face was last drawn (between the eyes) and which way it looked: a stance bends the body, so it is measured. */
    private static Vec3 faceAt, faceLook;

    private static final class Lens extends Marker {
        Lens(ClientLevel level) {
            super(EntityType.MARKER, level);
        }

        @Override
        protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
            return EYE;
        }
    }

    private AwakeningScene() {}

    public static void start(EyePackets.Opened packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        release();
        scene = packet;
        cut = packet.pattern() >= 0 ? Cut.PATTERN : packet.stage() <= 1 ? Cut.FIRST : Cut.TOMOE;
        startedAt = System.currentTimeMillis();
        struck = set = fired = false;
        faceAt = faceLook = null;
        if (FeelSettings.sceneCamera() && mc.getCameraEntity() == mc.player && !mc.player.isSleeping()) {
            lens = new Lens(mc.level);
            before = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            aim(mc, 1f);
            mc.setCameraEntity(lens);
        }
        if (!packet.why().isEmpty()) {
            mc.player.playSound(SoundEvents.WARDEN_HEARTBEAT, (1f) * com.noirm.client.eyes.EyeVolume.scale(), 0.7f);
        }
    }

    /** The Rinnegan's dawn: the same cut to the face, and what happens in the eye is {@link com.noirm.client.rinnegan.RinneOpening}'s. */
    public static void startRings() {
        start(new EyePackets.Opened(3, ""));
        if (scene != null) {
            cut = Cut.RINGS;
        }
    }

    /** How long the Rinnegan's scene has run (ms), -1 while it doesn't. */
    public static long rings() {
        return scene == null || cut != Cut.RINGS ? -1 : age();
    }

    private static long age() {
        return scene == null ? Long.MAX_VALUE : System.currentTimeMillis() - startedAt;
    }

    /** Whether the moment itself is running (not only its title). */
    public static boolean playing() {
        return age() < cut.length;
    }

    /** The pattern forming on the local player's own eyes: -1 none does, below 0.5 still tomoe, 1 it stands. */
    public static float forming() {
        return !playing() || cut != Cut.PATTERN ? -1f : Mth.clamp((age() - MELT) / (float) (SET - MELT), 0f, 1f);
    }

    /** How far the tomoe on the face have turned (degrees), faster and faster; and how many there are. */
    public static float turned() {
        float t = Mth.clamp((age() - cut.open) / (float) ((cut == Cut.PATTERN ? SET : cut.back) - cut.open), 0f, 1f);
        return cut == Cut.PATTERN ? 2600f * t * t : 900f * (1 - (1 - t) * (1 - t));
    }

    /** A cut to open eyes whose tomoe turn (a new one is growing, or a pattern is forming). */
    public static boolean turning() {
        return lens != null && playing() && cut != Cut.FIRST && cut != Cut.RINGS;
    }

    /** The pattern that is forming. */
    public static int formsInto() {
        return scene == null ? 0 : Math.max(0, scene.pattern());
    }

    /** How many tomoe the turning eyes show: the newest appears when the iris has bloomed. */
    public static int shows() {
        return cut == Cut.PATTERN ? 3 : age() < cut.bloom ? scene.stage() - 1 : scene.stage();
    }

    /** The local player's own eyes, held shut for the first part. */
    public static boolean eyesShut() {
        return cut == Cut.FIRST && age() < cut.open;
    }

    /** Whether the view is on the local player's face. */
    public static boolean closeUp() {
        return lens != null;
    }

    /** The head's own space, as it is being drawn: keeps the shot on the eyes. */
    public static void face(Matrix4f head) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 eyes = world(camera, head, 0, -3.5f / 16, -4f / 16), ahead = world(camera, head, 0, -3.5f / 16, -20f / 16);
        faceAt = faceAt == null ? eyes : faceAt.lerp(eyes, 0.5);
        faceLook = ahead.subtract(eyes).normalize();
    }

    private static Vec3 world(Camera camera, Matrix4f m, float x, float y, float z) {
        Vector3f v = m.transformPosition(x, y, z, new Vector3f()); // view space: right, up, towards you
        v.set(-v.x, v.y, -v.z).rotate(camera.rotation());
        return camera.getPosition().add(v.x, v.y, v.z);
    }

    /** Whether the title is still up (the key card waits for it). */
    static boolean titled() {
        return age() < cut.title;
    }

    static float blur() {
        if (cut == Cut.RINGS) {
            return 0f;
        }
        long t = age();
        return t < cut.open ? 0.5f : t < cut.back ? 0.5f * Math.max(0f, 1 - (t - cut.open) / 90f) : 0.85f;
    }

    static float grey() {
        return playing() && cut != Cut.RINGS ? 1f : 0f;
    }

    static float beat() {
        if (cut == Cut.RINGS) {
            return 0f;
        }
        long t = age();
        if (cut == Cut.PATTERN && t >= SET) {
            return Mth.clamp(1 - (t - SET) / 420f, 0f, 1f);
        }
        return t < cut.open ? Mth.clamp(1 - Math.abs(t - 120) / 160f, 0f, 1f) : Mth.clamp(1 - (t - cut.open) / 260f, 0f, 1f);
    }

    /** The red ring's radius in screen heights; below 0 before it starts. */
    static float ring() {
        long t = age();
        return t < cut.back || cut == Cut.RINGS ? -1f : (t - cut.back) / (float) (cut.length - cut.back) * 1.35f;
    }

    private static void release() {
        Minecraft mc = Minecraft.getInstance();
        if (lens != null) {
            if (mc.getCameraEntity() == lens && mc.player != null) {
                mc.setCameraEntity(mc.player);
            }
            if (before != null) {
                mc.options.setCameraType(before);
            }
        }
        lens = null;
        before = null;
    }

    /** In front of the face, coming closer. */
    private static void aim(Minecraft mc, float partial) {
        LocalPlayer me = mc.player;
        float t = Mth.clamp(age() / (float) cut.back, 0f, 1f);
        float ease = 1 - (1 - t) * (1 - t);
        Vec3 face = faceAt != null ? faceAt : me.getPosition(partial).add(0, me.getEyeHeight() + 0.02, 0);
        float yaw = Mth.rotLerp(partial, me.yHeadRotO, me.getYHeadRot());
        float pitch = Mth.lerp(partial, me.xRotO, me.getXRot());
        Vec3 look = (faceLook != null ? faceLook : Vec3.directionFromRotation(pitch, yaw)).yRot(0.24f * (1 - ease));
        double far = 1.05 - 0.55 * ease;
        var wall = mc.level.clip(new ClipContext(face, face.add(look.scale(far + 0.1)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, me));
        if (wall.getType() != HitResult.Type.MISS) {
            far = Math.max(0.45, wall.getLocation().distanceTo(face) - 0.12);
        }
        Vec3 at = face.add(look.scale(far));
        Vec3 back = face.subtract(at);
        lens.setPos(at.x, at.y - EYE, at.z);
        lens.xo = lens.xOld = lens.getX();
        lens.yo = lens.yOld = lens.getY();
        lens.zo = lens.zOld = lens.getZ();
        lens.setYRot((float) Math.toDegrees(Math.atan2(-back.x, back.z)));
        lens.setXRot((float) -Math.toDegrees(Math.atan2(back.y, back.horizontalDistance())));
        lens.yRotO = lens.getYRot();
        lens.xRotO = lens.getXRot();
    }

    @SubscribeEvent
    public static void awakeningFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || scene == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || lens != null && lens.level() != mc.level) {
            release();
            scene = null;
            return;
        }
        long t = age();
        if ((cut == Cut.PATTERN || cut == Cut.RINGS) && canStop(mc)) { // everything stops, then slowly finds its speed again
            float back = Mth.clamp((t - cut.back) / (float) (cut == Cut.RINGS ? 2600 : FULL_SPEED - cut.back), 0f, 1f);
            if (t < cut.back) {
                TimeFlow.set(0f);
            } else if (back < 1f) {
                TimeFlow.set(0.04f + 0.96f * back * back * back);
            }
        }
        if (cut == Cut.PATTERN && t >= SET && !set) {
            set = true;
            mc.player.playSound(com.noirm.sound.NoirmSounds.EYE_MANGEKYO.get(), 1.4f, 0.9f);
            mc.player.playSound(SoundEvents.WARDEN_HEARTBEAT, com.noirm.client.eyes.EyeVolume.scale(), 0.55f);
        }
        if (cut == Cut.PATTERN && t >= FIRES && !fired) {
            fired = true;
            NoirmNetwork.sendToServer(new EyePackets.Ask(EyePackets.Ask.FIRST_POWER));
        }
        if (t >= cut.open && !struck && cut != Cut.RINGS) {
            struck = true;
            mc.player.playSound(SoundEvents.WARDEN_HEARTBEAT, (1f) * com.noirm.client.eyes.EyeVolume.scale(), 1.1f);
            mc.player.playSound(com.noirm.sound.NoirmSounds.SHARINGAN.get(), 1f, 1f);
        }
        if (lens != null) {
            if (t >= cut.back) {
                release();
            } else if (mc.getCameraEntity() == lens) {
                aim(mc, event.renderTickTime);
            }
        }
        if (t >= cut.title) {
            scene = null;
        }
    }

    @SubscribeEvent
    public static void awakeningHud(RenderGuiOverlayEvent.Pre event) {
        if (playing()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void awakeningHand(RenderHandEvent event) {
        if (lens != null) {
            event.setCanceled(true);
        }
    }

    /** The bars, the great iris that opens over the face, and the title after it. */
    @SubscribeEvent
    public static void awakeningDraw(RenderGuiEvent.Post event) {
        if (scene == null) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        Minecraft mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        long t = age();
        if (lens != null) {
            int bar = Math.round(h * 0.11f * Mth.clamp(t / 140f, 0f, 1f));
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
        if (cut == Cut.RINGS) {
            com.noirm.client.rinnegan.RinneOpening.draw(g, w, h, t, cut.bloom, cut.back, cut.length, cut.title);
            return;
        }
        int bloom = cut.bloom; // first the eyes themselves, then the great iris
        if (cut == Cut.PATTERN && t >= bloom && t < cut.length) {
            pattern(g, w, h, t);
        } else if (t >= bloom && t < cut.length) {
            float in = Mth.clamp((t - bloom) / 170f, 0f, 1f);
            float u = (t - bloom) / (float) (cut.length - bloom);
            float out = t < cut.back ? 0f : (t - cut.back) / (float) (cut.length - cut.back);
            float r = h * (0.13f + 0.12f * (1 - (1 - in) * (1 - in)) + 0.9f * out * out);
            // the tomoe turn fast, then slow into place; the newest one grows in as they do
            float spin = 9.5f * (1 - (1 - u) * (1 - u) * (1 - u));
            float tomoe = scene.stage() - 1 + Mth.clamp((t - bloom - 60) / 240f, 0f, 1f);
            float alpha = in * (1 - out);
            IrisArt.halo(g, w / 2f, h / 2f, r * 0.9f, r * 1.9f, ClientPowers.localFused() ? 0x90FFDCE8 : 0x90E01018, ClientPowers.localFused() ? 0x00FFDCE8 : 0x00E01018, alpha);
            IrisArt.mine(g, w / 2f, h / 2f, r, Math.max(0.01f, tomoe), spin, alpha * 0.93f);
        }
        long flash = t - (cut == Cut.PATTERN ? SET : cut.open);
        if (FeelSettings.flashes() && cut != Cut.TOMOE && flash >= 0 && flash < 150) {
            g.fill(0, 0, w, h, (int) (170 * (1 - flash / 150f)) << 24 | 0xFF3030);
        }
        if (t >= cut.back && t < cut.title) {
            float a = Mth.clamp(Math.min((t - cut.back) / 250f, (cut.title - t) / 700f), 0f, 1f);
            if (a > 0.05f) {
                Component title = cut == Cut.PATTERN ? Component.translatable("title.noirm.mangekyo") : scene.stage() <= 1 ? Component.translatable("title.noirm.awakening.sharingan")
                        : Component.translatable("title.noirm.sharingan.tomoe", scene.stage());
                g.pose().pushPose();
                g.pose().translate(w / 2f, h * 0.24f, 0);
                g.pose().scale(2.4f, 2.4f, 1f);
                title = title.copy().withStyle(ChatFormatting.BOLD);
                g.drawString(mc.font, title, -mc.font.width(title) / 2, 0, (int) (a * 255) << 24 | 0xF03028, true);
                g.pose().popPose();
                Component why = Component.translatable(scene.why());
                g.drawString(mc.font, why, (w - mc.font.width(why)) / 2, Math.round(h * 0.24f) + 26, (int) (a * 255) << 24 | 0xEADAD4, true);
            }
        }
    }

    /**
     * The great iris over the face: three tomoe turning ever faster, drawn out into black ribbons that run together, until
     * nothing but a black whirl is left; out of it the new pattern stamps itself, bigger than the eye, and settles.
     */
    private static void pattern(GuiGraphics g, int w, int h, long t) {
        float in = Mth.clamp((t - cut.bloom) / 400f, 0f, 1f), out = t < cut.back ? 0f : (t - cut.back) / (float) (cut.length - cut.back);
        float melt = Mth.clamp((t - MELT) / (float) (SET - MELT), 0f, 1f), stands = Mth.clamp((t - SET) / 260f, 0f, 1f);
        float r = h * (0.16f + 0.12f * (1 - (1 - in) * (1 - in)) + 0.03f * melt + 1.1f * out * out), alpha = in * (1 - out);
        float cx = w / 2f, cy = h / 2f, spin = turned() * Mth.DEG_TO_RAD * 0.5f;
        IrisArt.halo(g, cx, cy, r * 0.9f, r * (1.9f + 0.5f * melt), Theme.alpha(0xFFE01018, 0.55f), 0x00E01018, alpha);
        if (stands < 1f) {
            IrisArt.mine(g, cx, cy, r, 3, spin, alpha * 0.95f);
            for (int i = 0; i < 9 && melt > 0; i++) { // the ribbons the tomoe leave, longer and wider as they melt
                float at = -spin + i * Mth.TWO_PI / 9 + (i % 3) * 0.12f, ring = 0.30f + 0.17f * (i % 3 + 0.5f), wide = 0.03f + 0.14f * melt;
                float tail = melt * (1.2f + 1.7f * (i % 2));
                IrisArt.wedge(g, cx, cy, r * (ring - wide * 0.5f), r * (ring + wide * 0.5f), at, at + tail, 0xFF050002, 0xFF050002, alpha * Math.min(1f, melt * 1.6f));
            }
            IrisArt.wedge(g, cx, cy, 0, r * 0.97f * melt * melt, 0, Mth.TWO_PI, 0xFF050002, 0xFF1A0004, alpha * melt);
        }
        if (stands > 0f) {
            float settle = 1f + 0.55f * (1 - stands) * (1 - stands);
            com.noirm.client.MangekyoEffects.drawPattern(g, cx, cy, Math.round(r * 2 * settle), scene.pattern(), 40f * (1 - stands) + (t - SET) * 0.02f, alpha * stands);
            float ring = Mth.clamp((t - SET) / 700f, 0f, 1f);
            IrisArt.wedge(g, cx, cy, r * (1 + 2.2f * ring), r * (1.05f + 2.3f * ring), 0, Mth.TWO_PI, 0xFFE02028, 0xFF600008, alpha * (1 - ring));
        }
    }

    private static boolean canStop(Minecraft mc) {
        return mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null && !mc.getSingleplayerServer().isPublished();
    }

    @SubscribeEvent
    public static void awakeningLeft(ClientPlayerNetworkEvent.LoggingOut event) {
        release();
        scene = null;
        ClientGrowth.reset();
        InsightView.reset();
    }
}
