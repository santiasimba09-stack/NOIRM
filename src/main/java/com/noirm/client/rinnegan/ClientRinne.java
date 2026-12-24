package com.noirm.client.rinnegan;

import com.noirm.Noirm;
import com.noirm.client.ClientPowers;
import com.noirm.client.eyes.EyeVolume;
import com.noirm.impact.FeelSettings;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The local player's own rings: what the server last said of them, what is being held, and what it does to sight and sound. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class ClientRinne {
    /** How long the stirring shakes the world (ticks). */
    private static final int STIR = 110;

    private static RinnePackets.State state = RinnePackets.State.NONE;
    private static long saidAt;
    private static int stirring;
    /** The power being held: path * 2 + key, -1 none; and since when (client ticks). */
    private static int holding = -1;
    private static int held;
    private static float hush, hushBefore;
    private static float loudness = 1f, muffled;
    /** Ticks in which nothing at all is heard. */
    private static int still;
    /** Which camera was left for the one behind the back, and how long that one stays after the moment. */
    private static net.minecraft.client.CameraType steppedFrom;
    private static int stays;

    private ClientRinne() {}

    public static void accept(RinnePackets.State next) {
        state = next;
        saidAt = now();
    }

    private static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    public static RinnePackets.State state() {
        return state;
    }

    /** Has the local player any rings? */
    public static boolean has() {
        return state.which() != RinneData.Eyes.NONE;
    }

    /** They are open right now. */
    public static boolean open() {
        Minecraft mc = Minecraft.getInstance();
        return has() && mc.player != null && com.noirm.rinnegan.Rinnegan.rings(ClientPowers.mangekyoLook(mc.player.getId())) > 0;
    }

    /** Closed rings of {@code path}, 0-5. */
    public static int rings(RinnePath path) {
        return com.noirm.rinnegan.RinneMastery.rings(com.noirm.rinnegan.RinneMastery.grown(state.learnt(path)));
    }

    public static RinnePath path() {
        return RinnePath.byId(state.path());
    }

    /** What is left of a power's rest, 1 just used to 0 ready. */
    public static float rest(RinnePath path, int which) {
        int left = restTicks(path, which);
        return left <= 0 ? 0f : Mth.clamp(left / (float) Math.max(1, state.rests()[path.ordinal() * 4 + which * 2 + 1]), 0f, 1f);
    }

    /** Ticks until the Hollow can be called again. */
    public static int huskTicks() {
        return (int) Math.max(0, state.own()[9] - (now() - saidAt));
    }

    public static int restTicks(RinnePath path, int which) {
        return (int) Math.max(0, state.rests()[path.ordinal() * 4 + which * 2] - (now() - saidAt));
    }

    /** Places the ringed left eye can still trade before it rests. */
    public static int trades() {
        return tradeRest() <= 0 ? state.own()[4] : state.own()[1];
    }

    /** How many there are when it is rested. */
    public static int mostTrades() {
        return Math.max(1, state.own()[4]);
    }

    /** Ticks until all of them are back. */
    public static int tradeRest() {
        return (int) Math.max(0, state.own()[2] - (now() - saidAt));
    }

    /** What is left of that rest, 1 just used to 0 ready. */
    public static float tradeRests() {
        return Mth.clamp(tradeRest() / (float) Math.max(1, state.own()[3]), 0f, 1f);
    }

    /** Two ringed eyes' own powers (0 the shadows, 1 the stars): ticks until they are back. */
    public static int ownRest(int which) {
        int[] own = state.own();
        return own.length < 9 ? 0 : (int) Math.max(0, own[5 + which * 2] - (now() - saidAt));
    }

    /** What is left of that rest, 1 just used to 0 ready. */
    public static float ownRests(int which) {
        int[] own = state.own();
        return own.length < 9 ? 0f : Mth.clamp(ownRest(which) / (float) Math.max(1, own[6 + which * 2]), 0f, 1f);
    }

    // ---------------------------------------------------------------- what the server tells

    public static void omen(RinnePackets.Omen omen) {
        switch (omen.what()) {
            case RinnePackets.Omen.STIR -> stirring = STIR;
            case RinnePackets.Omen.DREAM -> WheelDream.start(omen.number(), omen.name());
            case RinnePackets.Omen.OPEN -> RinneOpening.start(omen.number() == 1);
            case RinnePackets.Omen.HOLD -> {
                holding = omen.number();
                held = 0;
            }
            case RinnePackets.Omen.LET -> holding = -1;
            case RinnePackets.Omen.SILENCE -> still(omen.number());
            case RinnePackets.Omen.HUSH -> DaySigns.hush(omen.number());
            case RinnePackets.Omen.QUIET -> QuietScreen.hush(omen.number());
            case RinnePackets.Omen.VOYAGE -> MoonSky.voyage(omen.number(), omen.name().equals("up"));
            case RinnePackets.Omen.SAGE -> SageScene.open(omen.number() == 1, omen.name().isEmpty() ? 0 : Integer.parseInt(omen.name()));
            case RinnePackets.Omen.LAKE -> LakeSign.accept(omen.number(), omen.name());
            case RinnePackets.Omen.DARK -> RinneSky.dark(omen.number());
            default -> { }
        }
    }

    /** Not a sound for {@code ticks}. */
    static void still(int ticks) {
        still = ticks <= 0 ? 0 : Math.max(still, ticks);
        if (ticks <= 0) {
            quiet(Minecraft.getInstance(), (1f - PowerMusic.under() * hush) * (1f - muffled)); // now, so that nothing of what comes is cut off
        }
    }

    /** Nothing at all is heard right now. */
    static boolean silent() {
        return still > 0;
    }

    /** The power being held down (path * 2 + key), or -1. */
    public static int holding() {
        return holding;
    }

    /** For how many ticks. */
    public static float held(float partial) {
        return holding < 0 ? 0 : held + partial;
    }

    /** How far the world has gone quiet before a great push (0-1). */
    static float hush(float partial) {
        return Mth.lerp(partial, hushBefore, hush);
    }

    /** The world out of focus while something stirs behind the eyes. */
    public static float blur() {
        if (stirring <= 0) {
            return 0f;
        }
        float t = 1f - stirring / (float) STIR;
        return Math.min(1f, t * 8f) * (1f - t) * (0.65f + 0.35f * Mth.sin(t * 34f));
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (mc.level == null) {
            state = RinnePackets.State.NONE;
            holding = -1;
            stirring = 0;
            still = 0;
            hush = hushBefore = 0f;
            quiet(mc, 1f);
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        if (stirring > 0) {
            if (mc.player != null && (stirring == STIR || stirring == STIR - 26 || stirring == STIR - 56)) {
                mc.player.playSound(SoundEvents.WARDEN_HEARTBEAT, EyeVolume.scale() * 1.2f, 0.62f);
            }
            stirring--;
        }
        if (holding >= 0) {
            held++;
        }
        outside(mc);
        if (holding == 0 && held > com.noirm.rinnegan.RinneArts.TAP && mc.player != null) { // off the ground, and there you hang
            float up = held < 150 ? 0.145f * Mth.sin(Mth.PI * held / 150f) : 0.012f * Mth.sin(held * 0.09f);
            Vec3 now = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(now.x * 0.5, up, now.z * 0.5);
            mc.player.fallDistance = 0;
            BlockFlight.hover(mc.player, Math.min(1f, held / 100f));
        }
        boolean push = holding == 0; // the gods' first key: the push
        float want = push ? Mth.clamp((held - 12) / 90f, 0f, 1f) : 0f;
        hushBefore = hush;
        hush += Mth.clamp(want - hush, -0.22f, 0.03f);
        muffled += Mth.clamp((mc.player != null && HungerView.isOpen(mc.player.getId()) ? 0.55f : 0f) - muffled, -0.12f, 0.08f); // a mouth held open swallows sound too
        if (still > 0) {
            still--;
        }
        quiet(mc, still > 0 ? 0f : (1f - PowerMusic.under() * hush) * (1f - muffled));
    }

    /** The camera steps back for a great art, for those who asked for it ({@code /noirm vfx great_outside true}), and forward again after it. */
    private static void outside(Minecraft mc) {
        boolean wants = com.noirm.vfx.VfxSettings.greatFromOutside() && (holding == 0 || holding == 1) && held > 20;
        if (wants && steppedFrom == null && mc.options.getCameraType().isFirstPerson()) {
            steppedFrom = mc.options.getCameraType();
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }
        stays = wants ? 50 : Math.max(0, stays - 1);
        if (stays == 0 && steppedFrom != null) {
            if (mc.options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_BACK) {
                mc.options.setCameraType(steppedFrom);
            }
            steppedFrom = null;
        }
    }

    /** How loud the whole world is; the player's own setting stays what it is. */
    private static void quiet(Minecraft mc, float loud) {
        if (Math.abs(loud - loudness) < 0.004f && (loud < 0.999f || loudness >= 0.999f)) {
            return;
        }
        loudness = loud > 0.999f ? 1f : loud;
        mc.getSoundManager().updateSourceVolume(SoundSource.MASTER, mc.options.getSoundSourceVolume(SoundSource.MASTER) * loudness);
    }

    private static double back;
    private static long backFrame;

    /** Third person steps back on the shoulders of a beast as tall as a house. Eased each frame; asked for by {@link com.noirm.mixin.CameraMixin}. */
    public static double stepBack() {
        net.minecraft.world.entity.Entity seen = Minecraft.getInstance().getCameraEntity();
        double want = seen != null && seen.getVehicle() instanceof com.noirm.rinnegan.RinneBeast beast
                ? Mth.clamp(beast.getBbHeight() * (beast.kind() == com.noirm.rinnegan.BeastKind.BIRD ? 1.7 : 1.1), 2, 15) : 0;
        want = Math.max(want, QuietScreen.back());
        long millis = net.minecraft.Util.getMillis();
        double dt = Math.min(200, millis - backFrame) / 1000.0;
        backFrame = millis;
        back += (want - back) * (1 - Math.exp(-dt * 3));
        return back < 0.02 ? 0 : back;
    }

    /** The stirring shakes the head, and so does what is being held back. */
    @SubscribeEvent
    public static void shake(ViewportEvent.ComputeCameraAngles event) {
        float t = (float) (now() % 10000 + event.getPartialTick());
        float s = 0f;
        if (stirring > 0) {
            float u = 1f - (stirring - (float) event.getPartialTick()) / STIR;
            s = 2.6f * (1 - u) * Math.min(1f, u * 10f);
        }
        s += 0.35f * hush * hush;
        s *= FeelSettings.shake();
        if (s > 0.003f) {
            event.setPitch(event.getPitch() + s * (Mth.sin(t * 2.1f) * 0.6f + Mth.sin(t * 3.7f) * 0.4f));
            event.setYaw(event.getYaw() + s * (Mth.sin(t * 1.7f + 2) * 0.6f + Mth.sin(t * 4.3f) * 0.4f));
            event.setRoll(event.getRoll() + s * 1.4f * Mth.sin(t * 1.13f + 1));
        }
    }
}
