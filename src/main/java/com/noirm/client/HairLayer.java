package com.noirm.client;

import com.noirm.client.speed.Early;
import com.noirm.client.speed.Sheet;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.creator.HairShape;
import com.noirm.creator.HairShape.Detail;
import com.noirm.creator.HairShape.Mesh;
import com.noirm.creator.HairStyles;
import com.noirm.creator.HairStyles.Cover;
import com.noirm.creator.HairStyles.Lock;
import com.noirm.creator.PlayerLook;
import com.noirm.entity.NinjaLook;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.BitSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * NOIRM's hair (docs/ART_STYLE.md, "Hair"): the wearer's style and fringe ({@link HairStyles}), built into big tapered locks with an inked
 * outline ({@link HairShape}) and painted in flat tones of the hair colour ({@link HairTextures}). Players get theirs from
 * their look, NPC ninjas and villagers from their look key.
 *
 * <p>Each hairstyle is built once per combination that is really worn (volume, length, fringe, what covers the head, how far away), and a
 * frame only moves its points and writes its faces. Up close it is all there and moves on springs ({@link HairMotion});
 * from {@link #MID_FROM} blocks the outline, the thin locks and half the pieces go, from {@link #FAR_FROM} only the big shapes stay.
 *
 * <p>Head gear: a forehead band lies over the hair and presses it flat, a hat or helmet leaves what hangs out below its brim, a hood shows
 * the fringe in its opening ({@link HairStyles#cover}).
 */
public class HairLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final double MID_FROM = 10;
    private static final double FAR_FROM = 28;
    private static final int MAX_MESHES = 192;

    private static final it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap<Mesh> MESHES = new it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap<>();
    private static final it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap<String> NPC_SPECS = new it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap<>();
    private static final it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap MERCHANT_SPECS = new it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap();
    /** The moved points of the mesh being drawn (the render thread draws one at a time). */
    private static float[] moved = new float[4096];

    static {
        NPC_SPECS.defaultReturnValue(Long.MIN_VALUE);
        MERCHANT_SPECS.defaultReturnValue(Long.MIN_VALUE);
    }

    public HairLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible() || (GoreClient.severed(entity.getId()) & 1) != 0) {
            return;
        }
        long spec = spec(entity);
        PlayerLook look = entity instanceof Player player ? PlayerSkins.lookFor(player) : null;
        Worn wears = look != null ? new Worn(look.id(PlayerLook.Slot.ORNAMENT), look.color(PlayerLook.Tone.ORNAMENT), look.mirrored(PlayerLook.Slot.ORNAMENT)) : worn(entity);
        String ornament = wears.id();
        if (spec == NONE && !ornament.equals("bandage")) {
            return;
        }
        ModelPart head = getParentModel().head;
        if (!head.visible) {
            return;
        }
        Cover cover = cover(entity);
        // a player's dye: the second colour and how it's used (NPCs have plain hair)
        int color = (int) (spec & 0xFFFFFF);
        int color2 = color;
        int dye = 0;
        if (look != null) {
            dye = look.get(PlayerLook.Slot.HAIR_DYE);
            color2 = look.color(PlayerLook.Tone.HAIR2);
        }
        Detail detail = detail(entity);
        Mesh worn = ornament.equals("none") ? HairShape.EMPTY : ornament(spec, ornament, wears.other(), cover, detail);
        Mesh mesh = spec == NONE ? HairShape.EMPTY : mesh(spec, altMode(dye), under(ornament, spec, cover), detail);
        if (mesh.count() == 0 && worn.count() == 0) {
            return;
        }
        HairMotion motion = null;
        if ((mesh.moves() || worn.moves()) && detail.ordinal() < Detail.FAR.ordinal()) {
            motion = HairMotion.of(entity);
            motion.update(entity, partialTick, head.xRot, head.yRot);
        }
        float rise = com.noirm.client.rinnegan.HungerView.rise(entity); // more chakra than a body holds lifts it
        poseStack.pushPose();
        toHead(poseStack, getParentModel());
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0f);
        Sheet.Spot texture = mesh.count() == 0 ? null : HairTextures.get(color, color2, dye);
        if (texture != null) {
            draw(poseStack, buffers, texture, mesh, light, overlay, motion, head.xRot, head.yRot, rise, ageInTicks);
        }
        texture = worn.count() == 0 ? null : OrnamentTextures.get(wears.color());
        if (texture != null) {
            draw(poseStack, buffers, texture, worn, light, overlay, motion, head.xRot, head.yRot, 0f, ageInTicks);
        }
        poseStack.popPose();
    }

    /** What is on their head over the hair. */
    private static Cover cover(LivingEntity entity) {
        net.minecraft.world.item.ItemStack hat = entity.getItemBySlot(EquipmentSlot.HEAD);
        return com.noirm.client.wear.WornBy.hides(entity, "hair") ? Cover.ALL : com.noirm.client.wear.WornBy.hides(entity, "crown") ? Cover.CROWN
                : com.noirm.client.wear.WornBy.hides(entity, "squash") ? Cover.SQUASH : com.noirm.wear.Wearables.look(hat) != null || com.noirm.wear.Wearables.hidden(entity, EquipmentSlot.HEAD)
                ? Cover.NONE : HairStyles.cover(hat);
    }

    /** Starts on somebody's hair before it is drawn ({@link com.noirm.client.speed.Tailor}). */
    public static void prepare(LivingEntity entity, List<CompletableFuture<?>> work) {
        long spec = spec(entity);
        if (spec == NONE) {
            return;
        }
        HairTextures.prepare((int) (spec & 0xFFFFFF), work);
        Cover cover = under(worn(entity).id(), spec, cover(entity));
        Detail detail = detail(entity);
        int key = key(spec, 0, cover, detail);
        if (!MESHES.containsKey(key)) {
            work.add(EARLY.ask(key, () -> build(spec, 0, cover, detail)));
        }
    }

    /** A look's hair for a picture of it: still, uncovered, {@code poseStack} already on the head. */
    static void picture(PoseStack poseStack, MultiBufferSource buffers, PlayerLook look, int light) {
        long spec = spec(look);
        String ornament = look.id(PlayerLook.Slot.ORNAMENT);
        int none = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        if (spec != NONE) {
            int dye = look.get(PlayerLook.Slot.HAIR_DYE);
            Sheet.Spot texture = HairTextures.get(look.color(PlayerLook.Tone.HAIR), look.color(PlayerLook.Tone.HAIR2), dye);
            Mesh mesh = mesh(spec, altMode(dye), under(ornament, spec, Cover.NONE), Detail.NEAR);
            if (texture != null && mesh.count() > 0) {
                draw(poseStack, buffers, texture, mesh, light, none, null, 0f, 0f, 0f, 0f);
            }
        }
        if (!ornament.equals("none") && (spec != NONE || ornament.equals("bandage"))) {
            Mesh worn = ornament(spec, ornament, look.mirrored(PlayerLook.Slot.ORNAMENT), Cover.NONE, Detail.NEAR);
            Sheet.Spot texture = OrnamentTextures.get(look.color(PlayerLook.Tone.ORNAMENT));
            if (texture != null && worn.count() > 0) {
                draw(poseStack, buffers, texture, worn, light, none, null, 0f, 0f, 0f, 0f);
            }
        }
    }

    /**
     * Moves {@code poseStack} onto the model's head. A child's head is drawn smaller and lower than the head part says
     * ({@link BendyModel#childHead}), so what sits on it (hair, eyes) takes the same step first;
     * without it the hair of a village child floats above them at an adult's size.
     */
    static void toHead(PoseStack poseStack, HumanoidModel<?> model) {
        if (model.young) {
            BendyModel.childBody(poseStack);
            BendyModel.childHead(poseStack, model.head);
        }
        model.head.translateAndRotate(poseStack);
    }

    private static Detail detail(LivingEntity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null && entity == mc.player) {
            return Detail.NEAR; // the inventory and the creator
        }
        double d = mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(entity.getX(), entity.getEyeY(), entity.getZ());
        if (com.noirm.client.speed.Drawing.simple()) {
            return Detail.TINY;
        }
        double zoom = (mc.options.fov().get() < 50 ? 1.5 : 1) * Math.max(1, com.noirm.speed.SpeedSettings.level().simple / 40);
        return d < MID_FROM * MID_FROM * zoom ? Detail.NEAR : d < FAR_FROM * FAR_FROM * zoom ? Detail.MID : Detail.FAR;
    }

    // ------------------------------------------------------------ drawing

    private static void draw(PoseStack poseStack, MultiBufferSource buffers, Sheet.Spot texture, Mesh mesh, int light, int overlay, HairMotion motion, float headPitch,
                             float headTurn, float rise, float time) {
        float[] p = mesh.points();
        int points = p.length / HairShape.POINT;
        if (moved.length < points * 3) {
            moved = new float[points * 3 + 1024];
        }
        float[] m = moved;
        Matrix4f pose = poseStack.last().pose();
        float m00 = pose.m00(), m01 = pose.m01(), m02 = pose.m02();
        float m10 = pose.m10(), m11 = pose.m11(), m12 = pose.m12();
        float m20 = pose.m20(), m21 = pose.m21(), m22 = pose.m22();
        float m30 = pose.m30(), m31 = pose.m31(), m32 = pose.m32();
        float forwardMost = Math.min(0f, -headPitch * 0.9f) - 0.12f; // hair on the back can't swing into the neck
        for (int i = 0; i < points; i++) {
            int a = i * HairShape.POINT;
            float x = p[a];
            float y = p[a + 1];
            float z = p[a + 2];
            float free = p[a + 3];
            if (free > 0f && motion != null) {
                float px = p[a + 4];
                float py = p[a + 5];
                float pz = p[a + 6];
                float along = p[a + 7];
                float rx = x - px;
                float ry = y - py;
                float rz = z - pz;
                float hang = ry / Math.max(1e-4f, Mth.sqrt(rx * rx + ry * ry + rz * rz)); // 1 hangs straight down, -1 stands up
                float back = Mth.lerp(along, motion.back, motion.tipBack);
                float side = Mth.lerp(along, motion.side, motion.tipSide);
                if (pz < -0.15f) {
                    back = -Math.abs(back) * 0.3f; // a fringe lifts off the forehead, it can't go through it
                } else if (back < forwardMost) {
                    back = forwardMost;
                }
                if (side * px < 0f && Math.abs(px) > 0.2f) {
                    side *= 0.3f; // nor can the locks beside the face
                }
                back *= free * hang;
                side *= free * hang;
                float c = Mth.cos(back);
                float s = Mth.sin(back);
                float ty = ry * c - rz * s;
                rz = ry * s + rz * c;
                ry = ty;
                c = Mth.cos(side);
                s = Mth.sin(side);
                float tx = rx * c + ry * s;
                ry = -rx * s + ry * c;
                rx = tx;
                if (free > 0.4f && y > 0f) { // long hair stays with the body when the head turns
                    float turn = -headTurn * 0.75f * Math.min(1f, (free - 0.4f) * 3f);
                    c = Mth.cos(turn);
                    s = Mth.sin(turn);
                    tx = rx * c + rz * s;
                    rz = -rx * s + rz * c;
                    rx = tx;
                }
                x = px + rx;
                y = py + ry;
                z = pz + rz;
            }
            if (rise > 0f) { // it stands up, hanging or not
                float along = p[a + 7];
                float tip = along * rise;
                y -= tip * (0.085f + 0.022f * Mth.sin(time * 0.5f + p[a + 4] * 50f + z * 30f)) + Math.max(0f, p[a + 1]) * 1.6f * rise * along;
                x += tip * 0.012f * Mth.sin(time * 0.41f + z * 40f);
            }
            int o = i * 3;
            m[o] = m00 * x + m10 * y + m20 * z + m30;
            m[o + 1] = m01 * x + m11 * y + m21 * z + m31;
            m[o + 2] = m02 * x + m12 * y + m22 * z + m32;
        }
        Matrix3f normal = poseStack.last().normal();
        float n00 = normal.m00(), n01 = normal.m01(), n02 = normal.m02();
        float n10 = normal.m10(), n11 = normal.m11(), n12 = normal.m12();
        float n20 = normal.m20(), n21 = normal.m21(), n22 = normal.m22();
        int[] faces = mesh.faces();
        float[] uv = mesh.uv();
        float[] normals = mesh.normals();
        int count = mesh.count();
        boolean eye = com.noirm.client.speed.Drawing.fromEye();
        // in the world hidden sides are left out here, and hair can go along with the clothes
        VertexConsumer consumer = buffers.getBuffer(eye ? RenderType.entityCutoutNoCull(texture.texture) : RenderType.entityCutout(texture.texture));
        com.noirm.client.speed.Corners.open(consumer, 1f, 1f, 1f, 1f, overlay, light);
        com.noirm.client.speed.Corners.on(texture);
        for (int f = 0; f < count; f++) {
            if (eye && com.noirm.client.speed.Corners.away(m, faces[f * 4] * 3, faces[f * 4 + 1] * 3, faces[f * 4 + 2] * 3, faces[f * 4 + 3] * 3)) {
                continue; // (the graphics card would drop it anyway, after all the work)
            }
            float nx = normals[f * 3];
            float ny = normals[f * 3 + 1];
            float nz = normals[f * 3 + 2];
            float ox = n00 * nx + n10 * ny + n20 * nz;
            float oy = n01 * nx + n11 * ny + n21 * nz;
            float oz = n02 * nx + n12 * ny + n22 * nz;
            int way = com.noirm.client.speed.Corners.way(ox, oy, oz);
            for (int v = 0; v < 4; v++) {
                int o = faces[f * 4 + v] * 3;
                int t = f * 8 + v * 2;
                com.noirm.client.speed.Corners.put(m[o], m[o + 1], m[o + 2], uv[t], uv[t + 1], way);
            }
        }
        com.noirm.client.speed.Corners.close();
    }

    // ------------------------------------------------------------ who wears what

    /** No hair. Specs are packed in a long so a frame allocates nothing: style, fringe, volume, length, colour. */
    static final long NONE = -1L;
    private static final long UNKNOWN = Long.MIN_VALUE;
    /** On a style's number: worn the other way round. */
    private static final int MIRRORED = 128;
    private static final int NONE_STYLE = PlayerLook.Slot.HAIR.indexOf("none");

    static long pack(int style, int fringe, int volume, int length, int color) {
        return ((long) style << 40) | ((long) fringe << 32) | ((long) (volume & 15) << 28) | ((long) (length & 15) << 24) | (color & 0xFFFFFFL);
    }

    /** What somebody wears in their hair, in which colour, and whether on the other side. */
    private record Worn(String id, int color, boolean other) {
        private static final Worn NOTHING = new Worn("none", 0, false);
    }

    private static final java.util.Map<Object, Worn> NPC_WORN = new java.util.HashMap<>();

    /** What a ninja or a villager wears in their hair, by their look key. */
    private static Worn worn(LivingEntity entity) {
        Object who = entity instanceof SparringNinja ninja ? NinjaLook.drawn(ninja) : entity instanceof VillageMerchant ? entity.getUUID() : "";
        if (who.equals("")) {
            return Worn.NOTHING;
        }
        Worn worn = NPC_WORN.get(who);
        if (worn == null) {
            try {
                NinjaLook.Features f = NinjaLook.decode(entity instanceof VillageMerchant merchant ? VillageMerchantRenderer.lookKey(merchant) : (String) who);
                String id = f.or("ornament", "none");
                worn = id.equals("none") ? Worn.NOTHING : new Worn(id, f.color("ornament_color"), (who.hashCode() & 1) == 0);
            } catch (RuntimeException e) {
                worn = Worn.NOTHING;
            }
            if (NPC_WORN.size() > 512) {
                NPC_WORN.clear();
            }
            NPC_WORN.put(who, worn);
        }
        return worn;
    }

    /** The hair this entity is drawn with, or {@link #NONE} (bald, an account skin, no look). */
    static long spec(LivingEntity entity) {
        if (entity instanceof Player player) {
            PlayerLook look = PlayerSkins.lookFor(player);
            return look == null ? NONE : spec(look);
        }
        if (entity instanceof VillageMerchant merchant) {
            long cached = MERCHANT_SPECS.get(entity.getId());
            if (cached == UNKNOWN) {
                cached = decode(VillageMerchantRenderer.lookKey(merchant));
                if (MERCHANT_SPECS.size() > 512) {
                    MERCHANT_SPECS.clear();
                }
                MERCHANT_SPECS.put(entity.getId(), cached);
            }
            return cached;
        }
        if (!(entity instanceof SparringNinja ninja)) {
            return NONE;
        }
        String key = com.noirm.entity.NinjaLook.drawn(ninja);
        if (key.isEmpty()) {
            return NONE;
        }
        long cached = NPC_SPECS.getLong(key);
        if (cached == UNKNOWN) {
            cached = decode(key);
            if (NPC_SPECS.size() > 512) {
                NPC_SPECS.clear();
            }
            NPC_SPECS.put(key, cached);
        }
        return cached;
    }

    private static long spec(PlayerLook look) {
        int style = look.get(PlayerLook.Slot.HAIR);
        return style == NONE_STYLE ? NONE : pack(style | (look.mirrored(PlayerLook.Slot.HAIR) ? MIRRORED : 0), look.get(PlayerLook.Slot.HAIR_FRINGE), look.get(PlayerLook.Slot.HAIR_VOLUME),
                look.dial(PlayerLook.Dial.HAIR_LENGTH) + PlayerLook.Dial.REACH, look.color(PlayerLook.Tone.HAIR));
    }

    private static long decode(String key) {
        try {
            NinjaLook.Features f = NinjaLook.decode(key);
            int style = PlayerLook.Slot.HAIR.indexOf(f.get("hair_style"));
            return style < 0 || style == NONE_STYLE || HairStyles.get(f.get("hair_style")) == null ? NONE
                    : pack(style, Math.max(0, PlayerLook.Slot.HAIR_FRINGE.indexOf(f.or("fringe", "own"))), 1, PlayerLook.Dial.REACH, f.color("hair_color"));
        } catch (RuntimeException e) {
            return NONE;
        }
    }

    // ------------------------------------------------------------ the shapes, built once

    /** Which locks take the second colour, by dye: 0 none, 1 streaks, 2 split, 3 bangs (HAIR_DYE 5, 6, 7). */
    static int altMode(int dye) {
        return dye >= 5 && dye <= 7 ? dye - 4 : 0;
    }

    private static final Early<Integer, Mesh> EARLY = new Early<>(64, m -> {});

    private static int key(long spec, int alt, Cover cover, Detail detail) {
        return (int) ((spec >>> 24) & 0xFFFFFF) | (alt << 24) | (cover.ordinal() << 26) | (detail.ordinal() << 28);
    }

    private static Mesh mesh(long spec, int alt, Cover cover, Detail detail) {
        int key = key(spec, alt, cover, detail);
        Mesh mesh = MESHES.getAndMoveToLast(key);
        if (mesh == null) {
            mesh = EARLY.take(key, () -> build(spec, alt, cover, detail));
            if (MESHES.size() >= MAX_MESHES) {
                MESHES.removeFirst();
            }
            MESHES.put(key, mesh);
        }
        return mesh;
    }

    private static final it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap<Mesh> ORNAMENTS = new it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap<>();

    /** A band around the head presses the hair flat, as a forehead protector does. */
    private static Cover under(String ornament, long spec, Cover cover) {
        return cover == Cover.NONE && com.noirm.creator.HairOrnaments.band(ornament, styleId(spec)) ? Cover.SQUASH : cover;
    }

    private static String styleId(long spec) {
        return spec == NONE ? "none" : PlayerLook.Slot.HAIR.option((int) (spec >>> 40) & 127);
    }

    /** What is worn in this hair ({@code spec} may be {@link #NONE}: a band on a bare head). */
    private static Mesh ornament(long spec, String id, boolean other, Cover cover, Detail detail) {
        boolean hangs = id.equals("feather") || id.equals("beads");
        boolean small = hangs || id.equals("pins") || id.equals("sticks") || id.equals("bells");
        boolean band = com.noirm.creator.HairOrnaments.band(id, styleId(spec));
        if (cover == Cover.ALL || cover == Cover.CROWN && !hangs || cover == Cover.SQUASH && band || detail.ordinal() >= Detail.FAR.ordinal() && small) {
            return HairShape.EMPTY; // in the hat, under the forehead protector, too small to see
        }
        boolean near = detail == Detail.NEAR;
        int index = PlayerLook.Slot.ORNAMENT.indexOf(id);
        int key = (spec == NONE ? 0xFFFFFF : (int) ((spec >>> 24) & 0xFFFFFF)) | (index << 24) | (other ? 1 << 29 : 0) | (near ? 1 << 30 : 0);
        Mesh mesh = ORNAMENTS.getAndMoveToLast(key);
        if (mesh == null) {
            HairStyles.Style style = spec == NONE ? null : HairStyles.get(styleId(spec));
            List<Lock> locks = style == null ? List.of() : HairStyles.dressed(style, PlayerLook.Slot.HAIR_FRINGE.option((int) ((spec >>> 32) & 255)));
            boolean flipped = spec != NONE && ((spec >>> 40) & MIRRORED) != 0;
            mesh = com.noirm.creator.HairOrnaments.build(id, styleId(spec), style == null ? HairShape.EMPTY : build(spec, 0, Cover.NONE, Detail.MID), locks, flipped, other, near);
            if (ORNAMENTS.size() >= 96) {
                ORNAMENTS.removeFirst();
            }
            ORNAMENTS.put(key, mesh);
        }
        return mesh;
    }

    private static Mesh build(long spec, int alt, Cover cover, Detail detail) {
        HairStyles.Style style = HairStyles.get(PlayerLook.Slot.HAIR.option((int) (spec >>> 40) & 127));
        if (style == null) {
            return HairShape.EMPTY;
        }
        List<Lock> locks = HairStyles.dressed(style, PlayerLook.Slot.HAIR_FRINGE.option((int) ((spec >>> 32) & 255)));
        float length = PlayerLook.lengthScale((int) ((spec >>> 24) & 15) - PlayerLook.Dial.REACH);
        BitSet dyed = null;
        if (alt > 0) {
            dyed = new BitSet();
            for (int i = 0; i < locks.size(); i++) {
                dyed.set(i, dyed(locks.get(i), i, alt));
            }
        }
        Mesh mesh = HairShape.build(locks, style.cap(), PlayerLook.volumeScale((int) ((spec >>> 28) & 15)), length, cover, detail, dyed);
        return ((spec >>> 40) & MIRRORED) != 0 ? mesh.mirrored() : mesh;
    }

    /** Forget every built style (resource reload). */
    static void clear() {
        MESHES.clear();
        EARLY.clear();
        ORNAMENTS.clear();
        NPC_WORN.clear();
        com.noirm.creator.HairOrnaments.clear();
        NPC_SPECS.clear();
        MERCHANT_SPECS.clear();
    }

    /** True if this lock takes the second hair colour for an {@link #altMode}. */
    static boolean dyed(Lock lock, int index, int alt) {
        return switch (alt) {
            case 1 -> Math.floorMod((index * 0x9E3779B1) >>> 7, 5) == 0;   // streaks: every few locks
            case 2 -> lock.pts()[lock.pts().length - 3] > 0f;             // split: one side of the head
            case 3 -> lock.front();                                       // bangs: the fringe
            default -> false;
        };
    }

    /** The colour of this one's hair, 0 if they have none to speak of. */
    public static int colour(net.minecraft.world.entity.Entity entity) {
        long spec = entity instanceof LivingEntity living ? spec(living) : NONE;
        return spec == NONE ? 0 : (int) (spec & 0xFFFFFF) | 0xFF000000;
    }
}
