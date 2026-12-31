package com.noirm.client.workout;

import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Theme;
import com.noirm.workout.Exercise;
import com.noirm.workout.GymPackets;
import com.noirm.workout.Load;
import com.noirm.workout.Montage;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Days that go by while somebody trains: twenty-five seconds of cuts, each another movement from another side, under suns that race over the sky, through rain and through
 * snow, to drums that grow. The day is painted big in the corner.
 */
public final class MontageScreen extends Screen {
    /** Ticks of one cut at the beginning; they get shorter. */
    private static final int CUT = 58;
    private final GymPackets.Scene scene;
    private final String[] shows;
    private int age, cut = -1, cutFrom, cutLength = CUT;
    private CameraType before;
    private boolean hidden;
    private float yaw, pitch, turn, rainBefore;
    private long clock;
    private boolean ended;

    private MontageScreen(GymPackets.Scene scene) {
        super(Component.empty());
        this.scene = scene;
        shows = scene.shows().split(",");
    }

    public static void open(GymPackets.Scene scene) {
        Minecraft.getInstance().setScreen(new MontageScreen(scene));
    }

    @Override
    protected void init() {
        if (before == null && minecraft.player != null && minecraft.level != null) {
            before = minecraft.options.getCameraType();
            hidden = minecraft.options.hideGui;
            minecraft.options.hideGui = true;
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            yaw = minecraft.player.getYRot();
            pitch = minecraft.player.getXRot();
            clock = minecraft.level.getDayTime();
            rainBefore = minecraft.level.getRainLevel(1f);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private float part() {
        return Mth.clamp(age / (float) Montage.TICKS, 0f, 1f);
    }

    @Override
    public void tick() {
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            return;
        }
        if (++age > Montage.TICKS + 4 || !player.isAlive()) {
            end();
            return;
        }
        if (cut < 0 || age - cutFrom >= cutLength) { // the next one: another movement, another side
            cut++;
            cutFrom = age;
            cutLength = Math.max(24, CUT - cut * 5);
            Exercise e = Exercise.get(shows[cut % shows.length]);
            if (e != null) {
                boolean stone = e.group().equals("weight");
                GymView.Shown s = GymView.begin(player.getId(), e, stone ? "stone" : "", stone ? Math.round(Load.most(player, e) * (0.5f + 0.5f * part())) : 0f);
                s.facing = yaw;
                s.rate = (0.75f + 0.5f * part()) / e.pace();
                s.effort = 0.35f + 0.6f * ((cut * 37) % 10) / 10f;
            }
            float[] sides = {128, -118, 62, 205, -70, 150, -150, 88};
            turn = yaw + sides[cut % sides.length];
            player.setXRot(new float[] {6, 14, 24, -4, 10, 32, 3, 18}[cut % 8]);
            player.xRotO = player.getXRot();
            player.setYRot(turn);
            player.yRotO = turn;
            player.playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.4f, 0.55f);
        } else { // the view drifts
            player.setYRot(player.getYRot() + (cut % 2 == 0 ? 0.35f : -0.35f));
        }
        drums(player);
        sky(level, player);
    }

    /** They build with every cut and stop at the end. */
    private void drums(LocalPlayer player) {
        int in = age - cutFrom, step = age > 380 ? 4 : age > 200 ? 6 : 10;
        if (in > 0 && in % step == 0 && age < Montage.TICKS - 14) {
            boolean strong = in % (step * 4) == 0;
            player.playSound(strong ? SoundEvents.NOTE_BLOCK_BASEDRUM.value() : SoundEvents.NOTE_BLOCK_SNARE.value(), (strong ? 1f : 0.22f) * (0.45f + 0.55f * part()), strong ? 0.7f : 0.6f);
        }
        if (age == Montage.TICKS - 10) {
            player.playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.6f, 0.5f);
        }
    }

    private void sky(ClientLevel level, LocalPlayer player) {
        float p = part(), suns = p * Math.min(6f, scene.days()), f = suns % 1f;
        // the nights go by faster than the days
        level.setDayTime((long) ((Math.floor(suns) + (f < 0.87f ? f / 0.87f * 0.54f : 0.54f + (f - 0.87f) / 0.13f * 0.46f)) * 24000) + clock / 24000 * 24000);
        boolean rain = p > 0.36f && p < 0.62f, snow = p >= 0.66f && p < 0.94f;
        level.setRainLevel(Mth.approach(level.getRainLevel(1f), rain ? 1f : 0f, 0.09f));
        RandomSource r = level.random;
        if (snow) {
            var eye = minecraft.gameRenderer.getMainCamera().getPosition();
            for (int i = 0; i < 46; i++) {
                double x = player.getX() + (r.nextFloat() - 0.5) * 18, y = player.getY() + 1 + r.nextFloat() * 7, z = player.getZ() + (r.nextFloat() - 0.5) * 18;
                if (eye.distanceToSqr(x, y, z) > 14) { // none right on the lens
                    level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, -0.03, -0.12, 0.02);
                }
            }
            if (age % 5 == 0) { // breath
                level.addParticle(ParticleTypes.CLOUD, player.getX(), player.getY() + 1.4, player.getZ(), 0, 0.02, 0);
            }
        } else if (!rain && age % 3 == 0) {
            level.addParticle(ParticleTypes.FALLING_WATER, player.getX() + (r.nextFloat() - 0.5) * 0.6, player.getY() + 0.6 + r.nextFloat(), player.getZ() + (r.nextFloat() - 0.5) * 0.6, 0, 0, 0);
        }
    }

    private void end() {
        if (ended) {
            return;
        }
        ended = true;
        if (minecraft.player != null) {
            GymView.end(minecraft.player.getId());
            minecraft.player.setYRot(yaw);
            minecraft.player.yRotO = yaw;
            minecraft.player.setXRot(pitch);
        }
        if (minecraft.level != null) {
            minecraft.level.setRainLevel(rainBefore);
        }
        if (before != null) {
            minecraft.options.hideGui = hidden;
            minecraft.options.setCameraType(before);
        }
        minecraft.setScreen(null);
    }

    @Override
    public void removed() {
        end();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        float t = age + partial, since = t - cutFrom;
        int bar = Math.round(height * 0.115f * Mth.clamp(t / 14f, 0f, 1f));
        g.fill(0, 0, width, bar, 0xFF000000);
        g.fill(0, height - bar, width, height, 0xFF000000);
        if (since < 3f && cut > 0) { // a cut
            g.fill(0, 0, width, height, Theme.alpha(0xFF000000, 1f - since / 3f));
        }
        float in = Mth.clamp(t / 20f, 0f, 1f), out = Mth.clamp((t - Montage.TICKS + 24) / 22f, 0f, 1f);
        int day = scene.from() + Mth.clamp(1 + (int) (part() * scene.days()), 1, scene.days());
        float pop = Mth.clamp(1f - since / 8f, 0f, 1f);
        int x = width - 58, y = height - bar - 34;
        GymHud.number(g, day, x, y, 34f * (1f + 0.12f * pop), 0xF4F1EADB, in);
        Component word = Component.translatable("programme.noirm.day"), of = Component.translatable("programme.noirm.of", scene.of());
        HudKit.text(g, font, word, x - font.width(word) / 2, y - 30, Theme.TEXT, in);
        HudKit.text(g, font, of, x - font.width(of) / 2, y + 22, Theme.TEXT_DIM, in);
        if (out > 0f) {
            g.fill(0, 0, width, height, Theme.alpha(0xFF000000, out));
        }
    }
}
