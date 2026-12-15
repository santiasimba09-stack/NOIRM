package com.noirm.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.biju.CloakLooks;
import com.noirm.vfx.AuraDrive;
import com.noirm.vfx.VfxSettings;
import com.noirm.vfx.fx.CloakDef;
import com.noirm.vfx.fx.EffectDef;
import com.noirm.vfx.fx.Tones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The chakra cloak on the body (docs/WAVE_UNIQUE_RUNS.md wave 4), for players and NPC ninjas:
 * <ul>
 *   <li><b>Version 1</b>: a liquid shell around every body part that heaves and boils, flame tongues licking up off it,
 *       the beast's ears, horns, spikes or wings ({@link CloakDef#features()}); the tails are drawn by {@link VfxWorld}.</li>
 *   <li><b>Version 2</b>: a darker, thicker shell with the white skeleton glowing inside (an overlay texture), and the
 *       burns it leaves on the skin ({@code burn_<1-3>}), which stay after the cloak and fade.</li>
 *   <li><b>Full mode</b>: the body glows gold under black seal marks, wrapped in a thin coat of flame.</li>
 *   <li><b>The seal</b>: the spiral on the belly glows through clothes and armour when the beast stirs.</li>
 * </ul>
 * Also draws the shells and flames of effect files playing on the entity ({@link VfxClient}). Detail follows
 * {@link VfxSettings} (yours up close, Low far away). Overlay textures come from {@code tools/skingen/gen_cloak.py}.
 */
public class CloakLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    static final ResourceLocation SKELETON = Noirm.id("textures/entity/cloak/skeleton.png");
    static final ResourceLocation SEAL = Noirm.id("textures/entity/cloak/seal.png");
    static final ResourceLocation MARKS = Noirm.id("textures/entity/cloak/marks.png");
    static final ResourceLocation WHITE = Noirm.id("textures/entity/cloak/white.png");
    private static final RenderType[] BURN = new RenderType[3];
    private static final RenderType SKELETON_TYPE = RenderType.eyes(SKELETON);
    private static final RenderType SEAL_TYPE = RenderType.eyes(SEAL);
    private static final RenderType COAT_TYPE = RenderType.entityTranslucentEmissive(WHITE);
    private static final RenderType MARKS_TYPE = RenderType.entityTranslucentEmissive(MARKS);
    /*
     * Since 0.47.1 (the owner: "remove the other layer of the beast cloak... I love the inner part, make it more flammy,
     * with the things you did before") there is no outer shell: the cloak is a coat on the body itself (version 1 in the
     * beast's colour, version 2 dark with the skeleton, full mode gold with the marks), flames licking up off the skin,
     * and the old particle aura (ClientCloaks.boil).
     */
    /** Version 2's coat is much less see-through. Version 1's is the cloak file's {@code shell.alpha}. */
    static final float V2_ALPHA = 0.88f;
    /** Full mode's gold. */
    static final float FULL_ALPHA = 0.85f;
    /** The coat breathes: its opacity swings by this share. */
    static final float BREATH = 0.08f;
    /** The shroud's tops stand up off the head and shoulders by this share of its reach (sharp flames more). */
    static final float RISE = 0.8f, RISE_FLAME = 1.3f;
    /** A runner's flames stream back this far (blocks) at sprint speed, times the stage's {@code trail}. */
    static final float TRAIL = 0.35f;
    /** Sprinting, blocks per tick. */
    static final float SPRINT = 0.28f;
    /** Ears, horns and wings grow from just off the head and back. */
    static final float FEATURE_INFLATE = 0.06f;

    static {
        for (int i = 0; i < 3; i++) {
            BURN[i] = RenderType.entityTranslucent(Noirm.id("textures/entity/cloak/burn_" + (i + 1) + ".png"));
        }
    }

    /** The body's cubes this frame (one per part segment) and the pose each sits in. */
    private final List<ModelPart.Cube> cubes = new ArrayList<>();
    private final List<PoseStack.Pose> poses = new ArrayList<>();
    private final List<String> paths = new ArrayList<>();
    private final float[] point = new float[3];
    private final Vector3f v = new Vector3f();

    public CloakLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible()) {
            return;
        }
        int id = entity.getId();
        CloakLooks.Look look = ClientCloaks.of(id);
        boolean effects = hasBodyEffects(id);
        if (!look.visible() && !effects) {
            return;
        }
        M model = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0f);
        Minecraft mc = Minecraft.getInstance();
        VfxSettings.Intensity level = VfxSettings.at(entity.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()));
        float time = ((entity.level().getGameTime() % 24000L) + partialTick) / 20f;
        int seed = ClientCloaks.seed(id);
        float scale = entity.getBbHeight() / 1.8f;

        if (look.burn() > 0) {
            model.renderToBuffer(poseStack, buffers.getBuffer(BURN[look.burn() - 1]), light, overlay, 1f, 1f, 1f, 1f);
        }
        collect(poseStack, model);
        if (look.cloaked()) {
            CloakDef def = VfxDefs.cloak(look.beast());
            Tones tones = def.tones(look.version(), look.full());
            int row = Chakra.row(tones);
            float pop = VfxClient.pop(id, entity.level().getGameTime() + partialTick); // a burst makes the flames flare
            CloakDef.Shell shell = def.shell();
            int ink = level.ink ? Chakra.INK : 0;
            float breath = 1f - BREATH + BREATH * Mth.sin(time * 3.1f + seed * 0.37f);
            AuraDrive.Drive drive = AuraDrive.of(entity, look, ClientCloaks.battle(id));
            boolean v2 = look.version() >= 2;
            if (look.full()) {
                // the body glows in the beast's full-mode colour (Kurama: gold) with the seal marks
                coat(poseStack, buffers, model, def.full().mid(), FULL_ALPHA * breath);
                model.renderToBuffer(poseStack, buffers.getBuffer(MARKS_TYPE), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
            } else {
                coat(poseStack, buffers, model, tones.mid(), (v2 ? V2_ALPHA : shell.alpha()) * breath);
                features(buffers, def, level, FEATURE_INFLATE, time, seed, row, v2 ? V2_ALPHA : Math.min(0.92f, shell.alpha() + 0.15f), ink);
                if (v2) {
                    model.renderToBuffer(poseStack, buffers.getBuffer(SKELETON_TYPE), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                            1f, 1f, 1f, 1f);
                }
            }
            shroud(buffers, poseStack, entity, partialTick, def.flame(look.version(), look.full()), drive, level, scale, pop, row, ink,
                    seed);
        }
        if (effects) {
            effectShells(buffers, poseStack, id, level, entity.level().getGameTime() + partialTick, time, seed, scale);
        }
        if (look.stir() > 0 && look.beast() > 0) {
            seal(buffers, model, look.stir(), time);
        }
        cubes.clear();
        poses.clear();
        paths.clear();
    }

    /** The cloak's coat: the body itself drawn glowing in {@code rgb}, see-through by {@code alpha}. */
    private static void coat(PoseStack poseStack, MultiBufferSource buffers, HumanoidModel<?> model, int rgb, float alpha) {
        model.renderToBuffer(poseStack, buffers.getBuffer(COAT_TYPE), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                (rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f, alpha);
    }

    /**
     * The flame shroud (the owner's 2026-12-14 pass, after the show's Nine-Tails Chakra Mode): every body part wrapped a
     * little way out, see-through over the body, its outline torn into flames that rise, flicker harder in a fight and
     * stream back behind a runner. The stage's {@link CloakDef.Flame} picks the style; {@link AuraDrive} says how strong.
     */
    private void shroud(MultiBufferSource buffers, PoseStack poseStack, T entity, float partialTick, CloakDef.Flame flame,
                        AuraDrive.Drive drive, VfxSettings.Intensity level, float scale, float pop, int row, int ink, int seed) {
        if (cubes.isEmpty() || drive.power() <= 0f) {
            return;
        }
        Matrix3f root = poseStack.last().normal();
        Vector3f up = root.transform(new Vector3f(0, -1, 0)).normalize();
        Vector3f feet = poseStack.last().pose().transformPosition(new Vector3f(0, 1.5f, 0));
        // which way it moves, in view space: world -> model (undo the body's turn and the renderer's flip) -> view
        double dx = entity.getX() - entity.xo, dz = entity.getZ() - entity.zo;
        float speed = (float) Math.sqrt(dx * dx + dz * dz);
        Vector3f back = new Vector3f(0, 0, 1);
        float trail = 0f;
        if (speed > 0.02f) {
            float yaw = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
            Vector3f d = new Vector3f((float) -dx, 0f, (float) -dz).normalize();
            float ang = (float) Math.toRadians(yaw - 180f), c = Mth.cos(ang), sn = Mth.sin(ang);
            float mx = d.x * c + d.z * sn, mz = -d.x * sn + d.z * c; // turn about y (as Axis.YP does)
            d.set(-mx, -d.y, mz);                                    // the renderer's flip (scale -1, -1, 1)
            back = d;
            trail = TRAIL * flame.trail() * Math.min(1f, speed / SPRINT) * scale;
        }
        back = root.transform(back).normalize();
        float reach = AuraDrive.reach(flame, drive) * scale * pop;
        float rise = reach * (flame.style().equals("flame") ? RISE_FLAME : RISE);
        float energy = AuraDrive.flicker(flame, drive);
        float alpha = AuraDrive.alpha(flame, drive);
        int mode = Chakra.SHROUD + flame.styleIndex();
        VertexConsumer vc = buffers.getBuffer(Chakra.SHELL);
        for (int i = 0; i < cubes.size(); i++) {
            boolean head = paths.get(i).startsWith("head");
            ShroudMesh.draw(vc, poses.get(i), cubes.get(i), level.rings, level.stacks, reach * (head ? 1.1f : 1f), up, feet, back,
                    rise, trail, mode, row, energy, alpha, ink, seed + i * 17);
        }
    }

    /** The cubes of the body's parts (head, torso, arms, legs and their segments), one per segment, with their poses. */
    private void collect(PoseStack poseStack, M model) {
        cubes.clear();
        poses.clear();
        paths.clear();
        ModelPart[] parts = {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
        String[] names = {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"};
        for (int p = 0; p < parts.length; p++) {
            ModelPart part = parts[p];
            if (!part.visible) {
                continue;
            }
            String name = names[p];
            List<String> seen = new ArrayList<>();
            part.visit(poseStack, (pose, path, index, cube) -> {
                if (seen.contains(path) || cube.maxX - cube.minX < 0.5f || cube.maxY - cube.minY < 0.5f || cube.maxZ - cube.minZ < 0.5f) {
                    return;
                }
                seen.add(path);
                cubes.add(cube);
                poses.add(pose);
                paths.add(name + path);
            });
        }
    }

    private void shells(MultiBufferSource buffers, VfxSettings.Intensity level, float inflate, float wobble, float time, int seed, int row,
                        float bubble, float alpha, int ink) {
        VertexConsumer vc = buffers.getBuffer(Chakra.SHELL);
        for (int i = 0; i < cubes.size(); i++) {
            boolean head = paths.get(i).startsWith("head");
            ShellMesh.draw(vc, poses.get(i), cubes.get(i), level.rings, level.stacks, inflate * (head ? 1.1f : 1f), wobble, time,
                    seed + i * 17, row, bubble, alpha, ink);
        }
    }

    /**
     * {@code count} flame tongues (scaled by the intensity) standing on the shell and licking straight up, each living its
     * own short loop: it grows, drifts up, shrinks.
     */
    private void flames(MultiBufferSource buffers, PoseStack poseStack, VfxSettings.Intensity level, int count, float height, float time,
                        int seed, int row, float alpha, float inflate, int ink) {
        int n = Math.round(count * level.flames);
        if (n <= 0 || cubes.isEmpty()) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(Chakra.SHEET);
        Matrix3f root = poseStack.last().normal();
        Vector3f up = root.transform(new Vector3f(0, -1, 0)).normalize();
        Vector3f a = root.transform(new Vector3f(1, 0, 0)).normalize();
        Vector3f b = root.transform(new Vector3f(0, 0, 1)).normalize();
        for (int f = 0; f < n; f++) {
            float h1 = hash(seed, f, 1), h2 = hash(seed, f, 2), h3 = hash(seed, f, 3);
            int c = pickCube(h1);
            float phase = frac(time * (0.9f + 0.6f * h3) + h2 * 7.3f);
            float life = Mth.sin((float) Math.PI * phase);
            if (life <= 0.05f) {
                continue;
            }
            // somewhere on the upper two thirds of that part's shell (model y points down, so -up is toward the top)
            ShellMesh.point(cubes.get(c), inflate, frac(h2 * 13.1f + f * 0.618f), -(0.1f + 0.75f * h3), point);
            v.set(point[0], point[1], point[2]);
            poses.get(c).pose().transformPosition(v);
            float hgt = height * (0.6f + 0.6f * h1) * (float) Math.pow(life, 0.6);
            float w = hgt * 0.32f + 0.05f;
            float lift = hgt * 0.25f * phase;
            float bx = v.x + up.x * lift, by = v.y + up.y * lift, bz = v.z + up.z * lift;
            int fs = seed + f * 13;
            flameQuad(vc, bx, by, bz, a, up, w, hgt, row, alpha * Math.min(1f, life * 1.4f), ink, fs);
            flameQuad(vc, bx, by, bz, b, up, w, hgt, row, alpha * Math.min(1f, life * 1.4f), ink, fs + 5);
        }
    }

    private static void flameQuad(VertexConsumer vc, float x, float y, float z, Vector3f side, Vector3f up, float w, float h, int row,
                                  float alpha, int ink, int seed) {
        float sx = side.x * w / 2, sy = side.y * w / 2, sz = side.z * w / 2;
        float ux = up.x * h, uy = up.y * h, uz = up.z * h;
        float bx = x - up.x * h * 0.12f, by = y - up.y * h * 0.12f, bz = z - up.z * h * 0.12f; // rooted a little inside
        Chakra.vertex(vc, null, null, bx - sx, by - sy, bz - sz, 0, 0, up.x, up.y, up.z, row, Chakra.FLAME, 0f, alpha, ink, seed);
        Chakra.vertex(vc, null, null, bx + sx, by + sy, bz + sz, 1, 0, up.x, up.y, up.z, row, Chakra.FLAME, 0f, alpha, ink, seed);
        Chakra.vertex(vc, null, null, bx + sx + ux, by + sy + uy, bz + sz + uz, 1, 1, up.x, up.y, up.z, row, Chakra.FLAME, 0f, alpha, ink, seed);
        Chakra.vertex(vc, null, null, bx - sx + ux, by - sy + uy, bz - sz + uz, 0, 1, up.x, up.y, up.z, row, Chakra.FLAME, 0f, alpha, ink, seed);
    }

    /** Flames favour the torso and the head, then the arms, then the legs. */
    private int pickCube(float h) {
        float total = 0f;
        for (String path : paths) {
            total += weight(path);
        }
        float pick = h * total;
        for (int i = 0; i < paths.size(); i++) {
            pick -= weight(paths.get(i));
            if (pick <= 0f) {
                return i;
            }
        }
        return paths.size() - 1;
    }

    private static float weight(String path) {
        return path.startsWith("body") ? 2f : path.startsWith("head") ? 1.3f : path.contains("arm") ? 1f : 0.6f;
    }

    // ---------------------------------------------------------------- what grows out of the shell

    private final float[] fx = new float[8], fy = new float[8], fz = new float[8], fr = new float[8];

    private void features(MultiBufferSource buffers, CloakDef def, VfxSettings.Intensity level, float inflate, float time, int seed, int row,
                          float alpha, int ink) {
        if (def.features().isEmpty()) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(Chakra.SHELL);
        int sides = level == VfxSettings.Intensity.LOW ? 5 : 7;
        for (int i = 0; i < cubes.size(); i++) {
            String path = paths.get(i);
            ModelPart.Cube cube = cubes.get(i);
            PoseStack.Pose pose = poses.get(i);
            float px = 1f / 16f;
            if (path.equals("head")) {
                float top = cube.minY / 16f - inflate * 0.8f;
                float cz = (cube.minZ + cube.maxZ) / 32f;
                for (int side = -1; side <= 1; side += 2) {
                    if (def.has("fox_ears")) {
                        horn(vc, pose, side * 2.4f * px, top, cz + 0.4f * px, side * 0.35f, -1f, 0.18f, 6.5f * px, 1.9f * px, 0.0f, sides, row, alpha, ink, seed + side);
                    }
                    if (def.has("cat_ears")) {
                        horn(vc, pose, side * 2.6f * px, top, cz, side * 0.55f, -1f, 0.05f, 4.2f * px, 2.2f * px, 0.0f, sides, row, alpha, ink, seed + side);
                    }
                    if (def.has("round_ears")) {
                        horn(vc, pose, side * 2.8f * px, top + 0.5f * px, cz, side * 0.6f, -1f, 0.1f, 2.8f * px, 2.1f * px, 0.0f, sides, row, alpha, ink, seed + side);
                    }
                    if (def.has("horns")) {
                        horn(vc, pose, side * 2.2f * px, top + 1.5f * px, cz - 2.5f * px, side * 0.25f, -1f, -0.45f, 5.5f * px, 1.2f * px, 0.5f, sides, row, alpha, ink, seed + side);
                    }
                    if (def.has("ox_horns")) {
                        horn(vc, pose, side * 3.4f * px, top + 2f * px, cz - 0.5f * px, side * 1f, -0.25f, -0.1f, 7.5f * px, 1.5f * px, 1.2f, sides, row, alpha, ink, seed + side);
                    }
                }
                if (def.has("crest")) {
                    horn(vc, pose, 0f, top, cz - 1f * px, 0f, -1f, 0.6f, 5f * px, 1.4f * px, 0.6f, sides, row, alpha, ink, seed + 7);
                }
            } else if (path.equals("body/upper") || path.equals("body") && !paths.contains("body/upper")) {
                float back = cube.maxZ / 16f + inflate * 0.8f;
                float midY = (cube.minY + cube.maxY) / 32f;
                if (def.has("shell_spikes")) {
                    for (int k = 0; k < 5; k++) {
                        float sx = (k - 2) * 1.7f * px;
                        float sy = midY + (k % 2 == 0 ? -1.5f : 1.5f) * px;
                        horn(vc, pose, sx, sy, back - 0.5f * px, sx * 3f, -0.5f, 1f, (3.5f - Math.abs(k - 2) * 0.6f) * px, 1.5f * px, 0f, sides, row, alpha, ink, seed + k);
                    }
                }
                if (def.has("wings")) {
                    wings(buffers, pose, back, midY - 1.5f * px, time, row, alpha * 0.7f, ink, seed);
                }
            }
        }
    }

    /**
     * A horn, ear or spike: a cone from {@code x/y/z} (part space, blocks) along {@code dx/dy/dz}, {@code length} long,
     * {@code base} wide, bending by {@code bend} (positive: its tip curls toward +y of the part, i.e. down-and-back for
     * sideways horns, giving an ox's sweep).
     */
    private void horn(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float dx, float dy, float dz, float length,
                      float base, float bend, int sides, int row, float alpha, int ink, int seed) {
        float l = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= l;
        dy /= l;
        dz /= l;
        int n = 6;
        float seg = length / (n - 1);
        float cx = x, cy = y, cz = z;
        for (int s = 0; s < n; s++) {
            float u = s / (float) (n - 1);
            fx[s] = cx;
            fy[s] = cy;
            fz[s] = cz;
            fr[s] = Math.max(0.004f, base * (1f - u) * (1f - u * 0.15f));
            // bend: the direction turns toward -y (up in model space) and back as it goes
            float bdy = dy - bend * 0.35f * u, bdx = dx * (1f + bend * 0.2f * u), bdz = dz;
            float bl = Mth.sqrt(bdx * bdx + bdy * bdy + bdz * bdz);
            cx += bdx / bl * seg;
            cy += bdy / bl * seg;
            cz += bdz / bl * seg;
        }
        Tubes.draw(vc, pose.pose(), pose.normal(), fx, fy, fz, fr, n, sides, row, Chakra.TUBE, 0.4f, alpha, ink, seed);
    }

    /** Chōmei's wings: three pairs of thin chakra sheets on the upper back, beating fast. */
    private void wings(MultiBufferSource buffers, PoseStack.Pose pose, float back, float y, float time, int row, float alpha, int ink, int seed) {
        VertexConsumer vc = buffers.getBuffer(Chakra.SHEET);
        Matrix4f m = pose.pose();
        Matrix3f nm = pose.normal();
        float beat = Mth.sin(time * 22f) * 0.35f;
        for (int pair = 0; pair < 3; pair++) {
            float len = (9f - pair * 1.5f) / 16f, wid = (3.2f - pair * 0.5f) / 16f;
            float tilt = -0.5f + pair * 0.55f;
            for (int side = -1; side <= 1; side += 2) {
                float ang = side * (0.5f + beat);
                float ox = side * 0.5f / 16f, oy = y + pair * 1.5f / 16f;
                // tip of the wing out to the side and back, a little up or down by pair
                float tx = ox + side * len * Mth.cos(ang) * 0.9f, ty = oy + tilt * len * 0.5f, tz = back + len * Mth.sin(Math.abs(ang)) * 0.6f + 0.05f;
                float mx = (ox + tx) / 2, my = (oy + ty) / 2, mz = (back + tz) / 2;
                // a leaf: root, one edge, tip, the other edge
                Chakra.vertex(vc, m, nm, ox, oy, back, 0, 0.5f, 0, 0, 1, row, Chakra.FLAT, 0.3f, alpha, ink, seed);
                Chakra.vertex(vc, m, nm, mx, my - wid, mz, 0.5f, 0f, 0, 0, 1, row, Chakra.FLAT, 0.3f, alpha, ink, seed);
                Chakra.vertex(vc, m, nm, tx, ty, tz, 1f, 0.5f, 0, 0, 1, row, Chakra.FLAT, 0.3f, alpha, ink, seed);
                Chakra.vertex(vc, m, nm, mx, my + wid, mz, 0.5f, 1f, 0, 0, 1, row, Chakra.FLAT, 0.3f, alpha, ink, seed);
            }
        }
    }

    // ---------------------------------------------------------------- the seal

    /** The spiral seal on the belly, drawn just outside clothes and armour, glowing with the beast's stir. */
    private void seal(MultiBufferSource buffers, M model, int stir, float time) {
        int body = -1;
        boolean bendy = paths.contains("body/upper");
        for (int i = 0; i < paths.size(); i++) {
            if (paths.get(i).equals("body")) {
                body = i;
                break;
            }
        }
        if (body < 0) {
            return;
        }
        ModelPart.Cube cube = cubes.get(body);
        PoseStack.Pose pose = poses.get(body);
        float cx = (cube.minX + cube.maxX) / 32f;
        float cy = (cube.minY + (cube.maxY - cube.minY) * (bendy ? 0.35f : 0.62f)) / 16f;
        float z = cube.minZ / 16f - 1.25f / 16f;
        float h = 3.4f / 16f;
        float pulse = 0.75f + 0.25f * Mth.sin(time * (3f + stir * 2f));
        float glow = Math.min(1f, (0.25f + 0.25f * stir) * pulse);
        VertexConsumer vc = buffers.getBuffer(SEAL_TYPE);
        Matrix4f m = pose.pose();
        Matrix3f nm = pose.normal();
        int light = LightTexture.FULL_BRIGHT;
        vc.vertex(m, cx - h, cy - h, z).color(glow, glow * 0.85f, glow * 0.6f, 1f).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, 0, 0, -1).endVertex();
        vc.vertex(m, cx - h, cy + h, z).color(glow, glow * 0.85f, glow * 0.6f, 1f).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, 0, 0, -1).endVertex();
        vc.vertex(m, cx + h, cy + h, z).color(glow, glow * 0.85f, glow * 0.6f, 1f).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, 0, 0, -1).endVertex();
        vc.vertex(m, cx + h, cy - h, z).color(glow, glow * 0.85f, glow * 0.6f, 1f).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, 0, 0, -1).endVertex();
    }

    // ---------------------------------------------------------------- effect files on the body

    private static boolean hasBodyEffects(int id) {
        for (VfxClient.Active a : VfxClient.ACTIVE) {
            if (a.entity == id) {
                for (EffectDef.Layer layer : a.def.layers()) {
                    if (layer.type().equals("shell") || layer.type().equals("flames")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void effectShells(MultiBufferSource buffers, PoseStack poseStack, int id, VfxSettings.Intensity level, float now, float time,
                              int seed, float scale) {
        if (cubes.isEmpty()) {
            return;
        }
        for (VfxClient.Active a : VfxClient.ACTIVE) {
            if (a.entity != id) {
                continue;
            }
            float age = now - a.start;
            for (EffectDef.Layer layer : a.def.layers()) {
                float p = a.progress(layer, age);
                if (p < 0) {
                    continue;
                }
                float fade = Math.min(1f, Math.min(p * 6f, (1f - p) * 4f));
                int row = Chakra.row(a.tones(layer));
                int ink = layer.ink() && level.ink ? Chakra.INK : 0;
                if (layer.type().equals("shell")) {
                    shells(buffers, level, layer.inflate() * VfxClient.pop(id, now), layer.wobble(), time * layer.speed(), seed + 91, row,
                            layer.bubble(), layer.alpha() * fade, ink);
                } else if (layer.type().equals("flames")) {
                    flames(buffers, poseStack, level, layer.count(), layer.height() * scale, time * layer.speed(), seed + 57, row,
                            layer.alpha() * fade, layer.inflate(), ink);
                }
            }
        }
    }

    private static float hash(int seed, int i, int salt) {
        int h = seed * 73856093 ^ i * 19349663 ^ salt * 83492791;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    private static float frac(float x) {
        return x - (float) Math.floor(x);
    }
}
