package com.noirm.client.ink;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * A tool for the makers of the mod: takes the little picture of every jutsu from its own {@link InkShow}. It plays the show on a bare {@link InkStage},
 * looks for the moment with the most to see, and cuts that out: {@code <name>.a.png} only what is drawn, {@code <name>.b.png} with whoever does it.
 * {@code tools/ink/icons.py} makes the icons out of them.
 */
public final class InkIcons {
    private static final int LOOK = 96, CUT = 256;
    private static final Deque<ResourceLocation> TODO = new ArrayDeque<>();
    private static File folder;

    private InkIcons() {}

    public static void start(List<ResourceLocation> ids, File to) {
        folder = to;
        TODO.addAll(ids);
    }

    public static boolean busy() {
        return !TODO.isEmpty();
    }

    /** One of them each frame. */
    static void tick() {
        ResourceLocation id = TODO.poll();
        if (id == null) {
            return;
        }
        String said = "";
        for (int people = 0; people < 2; people++) {
            InkStage stage = new InkStage();
            try {
                stage.bare(people == 1);
                if (stage.play(id)) {
                    said += " " + (people == 0 ? "a" : "b") + take(stage, new File(folder, id.getPath() + (people == 0 ? ".a.png" : ".b.png")), people == 1);
                }
            } catch (IOException | RuntimeException e) {
                Noirm.LOGGER.error("No picture of {}", id, e);
            } finally {
                stage.close();
            }
        }
        Noirm.LOGGER.info("PICTURE {}{}", id, said);
        if (TODO.isEmpty()) {
            Noirm.LOGGER.info("PICTURES done");
        }
    }

    private static String take(InkStage stage, File to, boolean people) throws IOException {
        int length = Math.min(stage.length(), 110), every = Math.max(1, length / 24), best = -1;
        float most = 0;
        int[] box = null;
        long began = System.nanoTime();
        for (int t = 2; t <= length; t += every) {
            if (System.nanoTime() - began > 1_500_000_000L && every < length / 8) { // a heavy one: fewer looks
                every = Math.max(every, length / 8);
            }
            stage.runTo(t);
            NativeImage image = read(stage.paint(LOOK, LOOK));
            int n = 0, x0 = LOOK, x1 = 0, y0 = LOOK, y1 = 0;
            float bright = 0;
            for (int y = 0; y < LOOK; y++) {
                for (int x = 0; x < LOOK; x++) {
                    int c = image.getPixelRGBA(x, y);
                    if ((c >>> 24) > 90) {
                        n++;
                        x0 = Math.min(x0, x);
                        x1 = Math.max(x1, x);
                        y0 = Math.min(y0, y);
                        y1 = Math.max(y1, y);
                        bright += Math.max(c & 255, Math.max(c >> 8 & 255, c >> 16 & 255)) / 255f;
                    }
                }
            }
            image.close();
            float much = (float) n / LOOK / LOOK, worth = Math.min(much, 0.45f) * (0.55f + 0.45f * bright / Math.max(1, n));
            if (worth > most * 1.04f) {
                most = worth;
                best = t;
                box = new int[]{x0, x1, y0, y1};
            }
        }
        if (box == null) {
            return "-";
        }
        stage.again();
        stage.runTo(best);
        float half = Math.max(0.05f, Math.max(box[1] - box[0] + 1, box[3] - box[2] + 1) / (float) LOOK * 1.06f);
        stage.cut((box[0] + box[1] + 1f) / LOOK - 1, 1 - (box[2] + box[3] + 1f) / LOOK, Math.min(1, half));
        NativeImage image = read(stage.paint(CUT, CUT));
        to.getParentFile().mkdirs();
        image.writeToFile(to);
        image.close();
        return best + "/" + Math.round(most * 100);
    }

    private static NativeImage read(TextureTarget picture) {
        NativeImage image = new NativeImage(picture.width, picture.height, false);
        picture.bindRead();
        image.downloadTexture(0, false);
        image.flipY();
        picture.unbindRead();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        return image;
    }
}
