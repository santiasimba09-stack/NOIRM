package com.noirm.client.ink;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.client.PlayerSkins;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.client.wear.WornBy;
import com.noirm.creator.PlayerLook;
import com.noirm.jutsu.JutsuProjectile;
import com.noirm.player.ShinobiCapability;
import com.noirm.registry.NoirmEntities;
import com.noirm.wear.Folk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A little stage on a screen where a jutsu is cast for real: a piece of ground at dusk, you, somebody to aim at, and everything an {@link InkShow} remembers of
 * that jutsu drawn by the same painters as out in the world. It owns its own clock and its own drawings, so it goes on while the game stands still.
 */
public final class InkStage {
    static final float DAY = 0.92f;
    /** Ticks of hand seals before each cast, and how long the stage rests after it. */
    private static final int SEALS = 15, REST = 16;
    private static final int GROUND = 22;
    private static final float WIDE_VIEW = 38f * Mth.DEG_TO_RAD;
    private static int ids = -880_000;

    List<InkWorld.Fx> shown = new ArrayList<>();
    long clock;

    private final AbstractClientPlayer caster, target;
    private final Map<Integer, Entity> others = new HashMap<>();
    private final Map<Integer, InkShow.Track> tracks = new HashMap<>();
    private final Map<BlockPos, BlockState> blocks = new HashMap<>();
    private List<BlockState> states = List.of();
    private InkShow show;
    private ResourceLocation jutsu;
    private Vec3 origin = Vec3.ZERO;
    private int tick;
    private float part;
    private int asked, moved, laid;
    private TextureTarget picture;
    private long drawnAt;

    /** Where it is looked at from: turned round the middle, from above, how far; the reader may turn it with the mouse. */
    public float turn, lift, near = 1;
    private Vec3 middle = Vec3.ZERO;
    private float far = 10;
    /** How far the middle of the picture lies beside and above the middle of the rectangle (-1 to 1): what covers a side of the screen stays clear. */
    public float aside, above;
    /** Draws more of its own each frame, on the stage's ground: x, y, z from the middle of it, and how old the stage is in ticks. */
    public interface More {
        void draw(Vec3 origin, float age);
    }

    public More more;
    /** Nobody to aim at, nothing cast: only you. */
    private boolean alone;
    private float softFar = -1;
    private Vec3 softMiddle;
    private Matrix4f seen;
    private Vec3 seenFrom = Vec3.ZERO;
    private String pose = "";
    /** Without ground and hills, on nothing: for the little pictures. */
    private boolean bare;
    /** With {@link #bare}: whether the two stand in the picture. */
    private boolean people = true;
    /** The part of the picture that is wanted: middle (-1 to 1) and half its size (1: all of it). */
    private float cutX, cutY, cutHalf = 1;

    /** Only what is drawn, on nothing; with or without whoever does it. */
    void bare(boolean people) {
        bare = true;
        this.people = people;
    }

    void cut(float x, float y, float half) {
        cutX = x;
        cutY = y;
        cutHalf = half;
    }

    int length() {
        return show == null ? 0 : show.length;
    }


    public InkStage() {
        caster = actor(true);
        target = actor(false);
    }

    private static AbstractClientPlayer actor(boolean you) {
        Minecraft mc = Minecraft.getInstance();
        GameProfile name = you ? mc.player.getGameProfile() : new GameProfile(new UUID(7L, 11L), "stage");
        AbstractClientPlayer body = new RemotePlayer(mc.level, name) {
            @Override
            public boolean isVehicle() {
                return true; // the game writes no name over those who carry somebody
            }
        };
        body.setId(ids--);
        body.setOnGround(true);
        if (you) {
            PlayerLook look = PlayerSkins.lookFor(mc.player);
            ShinobiCapability.get(body).ifPresent(d -> d.creator().setLook(look));
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                if (slot.isArmor()) {
                    body.setItemSlot(slot, mc.player.getItemBySlot(slot).copy());
                }
            }
            if (mc.player.getEntityData().getNonDefaultValues() != null) {
                body.getEntityData().assignValues(mc.player.getEntityData().getNonDefaultValues()); // both layers of the account's own skin
                body.setPose(net.minecraft.world.entity.Pose.STANDING);
                body.setInvisible(false);
            }
            WornBy.show(body, WornBy.of(mc.player), Map.of());
        } else {
            PlayerLook look = PlayerLook.random(RandomSource.create(41));
            ShinobiCapability.get(body).ifPresent(d -> d.creator().setLook(look));
            WornBy.show(body, Folk.read("shirt_neck#23262e;pants_ninja#23262e;vest_stone;gloves_plate;leg_wraps;sandals;band_stone"), Map.of());
        }
        HumanoidAnimator.show(body.getId(), "stance");
        return body;
    }

    /** Plays the show of {@code jutsu} from its start, over and over. False: it has none. */
    public boolean play(ResourceLocation jutsu) {
        if (jutsu.equals(this.jutsu) && !alone) {
            return show != null;
        }
        if (alone) {
            alone = false;
            HumanoidAnimator.forgetPlayer(caster.getId());
            HumanoidAnimator.show(caster.getId(), "stance");
            softFar = -1;
        }
        more = null;
        front = false;
        this.jutsu = jutsu;
        show = InkShow.of(jutsu);
        turn = lift = 0;
        near = 1;
        states = show == null ? List.of() : show.states.stream().map(t -> NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), t)).toList();
        if (show != null) {
            frame();
        }
        begin(SEALS);
        return show != null;
    }

    /** You alone, doing {@code pose} (an animation held on, or "" to stand), looked at from the front. */
    public void alone(String pose, Vec3 middle, float far, float lift) {
        boolean was = alone;
        alone = true;
        front = true;
        jutsu = null;
        show = null;
        more = null;
        this.middle = middle;
        this.far = far;
        turn = 0;
        this.lift = lift;
        near = 1;
        if (!was) {
            softFar = -1;
        }
        if (!pose.equals(this.pose) || !was) {
            HumanoidAnimator.forgetPlayer(caster.getId());
            HumanoidAnimator.show(caster.getId(), pose.equals("stance") ? "stance" : "");
        }
        this.pose = pose;
        begin(0);
        held = 0;
    }

    private boolean front;
    private int held;

    /** Where a place on the stage is in the rectangle (0-1 from its left and top), and how many of its heights a block there is tall. */
    public float[] on(double x, double y, double z) {
        if (seen == null) {
            return new float[]{-9, -9, 0};
        }
        Vec3 p = origin.add(x, y, z).subtract(seenFrom);
        org.joml.Vector4f v = seen.transform(new org.joml.Vector4f((float) p.x, (float) p.y, (float) p.z, 1));
        return new float[]{v.x / v.w * 0.5f + 0.5f, 0.5f - v.y / v.w * 0.5f, (float) (0.5 / Math.tan(WIDE_VIEW / 2) / v.w)};
    }

    /** Chakra round you, in this colour. */
    public void aura(double size, double power, int colour) {
        InkWorld.enter(this);
        try {
            com.noirm.vfx.ink.Ink ask = com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.AURA, com.noirm.vfx.ink.InkLook.COLOR).at(Vec3.ZERO).size(size).wide(1).power(power).life(12).edge(colour).seed(77).key(77 + (colour & 0xFFFFF));
            ask.on = InkShow.CASTER; // bodies on a stage have no number the drawings could use
            InkWorld.start(ask);
        } finally {
            InkWorld.leave();
        }
    }

    public ResourceLocation playing() {
        return jutsu;
    }

    public void again() {
        begin(4);
    }

    private void begin(int before) {
        Minecraft mc = Minecraft.getInstance();
        origin = mc.player == null ? Vec3.ZERO : Vec3.atBottomCenterOf(mc.player.blockPosition()).add(0, 0.0, 0);
        tick = -before;
        asked = moved = laid = 0;
        shown.clear();
        others.clear();
        tracks.clear();
        blocks.clear();
        if (jutsu != null && before >= SEALS) {
            HumanoidAnimator.playOnPlayer(caster.getId(), new ResourceLocation(jutsu.getNamespace(), "seals_" + jutsu.getPath().replace('/', '_')), before + 2, caster.level().getGameTime());
        }
        place(caster, show == null ? null : show.caster, 0, front ? 0 : -90);
        place(target, show == null ? null : show.target, 0, 90);
        caster.setOldPosAndRot();
        target.setOldPosAndRot();
    }

    /** Lets {@code ticks} go by. */
    public void live(float ticks) {
        part += Math.min(ticks, 5);
        while (part >= 1) {
            part--;
            step();
        }
    }

    /** Runs straight on to tick {@code to} of the show. */
    public void runTo(int to) {
        while (tick < to) {
            step();
        }
        part = 0;
    }

    private void step() {
        caster.tickCount++;
        target.tickCount++;
        if (show == null) {
            InkWorld.enter(this);
            try {
                InkWorld.step();
                place(caster, null, 0, front ? 0 : -90);
                place(target, null, 0, 90);
            } finally {
                InkWorld.leave();
            }
            if (alone && !pose.isEmpty() && !pose.equals("stance") && --held < 0) {
                held = 1100;
                HumanoidAnimator.playOnPlayer(caster.getId(), Noirm.id(pose), 1200, caster.level().getGameTime());
            }
            return;
        }
        tick++;
        if (tick > show.length + REST) {
            begin(SEALS);
            return;
        }
        InkWorld.enter(this);
        try {
            InkWorld.step();
            place(caster, show.caster, tick, -90);
            place(target, show.target, tick, 90);
            for (InkShow.Track t : show.others) {
                if (t.from == tick) {
                    tracks.put(t.id, t);
                    Entity e = arrive(t);
                    if (e != null) {
                        others.put(t.id, e);
                    }
                } else if (others.containsKey(t.id) && !t.there(tick)) {
                    others.remove(t.id);
                }
            }
            others.forEach((id, e) -> {
                InkShow.Track t = tracks.get(id);
                if (e instanceof JutsuProjectile ball) {
                    ball.past.addFirst(ball.position());
                    if (ball.past.size() > 26) {
                        ball.past.removeLast();
                    }
                }
                e.tickCount++;
                place(e, t, tick, 0);
                e.setDeltaMovement(t.at(tick + 1).subtract(t.at(tick)));
            });
            while (moved < show.moved.size() && show.moved.get(moved).t() <= tick) {
                InkShow.Moved m = show.moved.get(moved++);
                Entity who = body(m.who());
                if (who != null && !m.animation().isEmpty()) {
                    HumanoidAnimator.playOnPlayer(who.getId(), new ResourceLocation(m.animation()), m.ticks(), who.level().getGameTime());
                }
            }
            while (laid < show.laid.size() && show.laid.get(laid).t() <= tick) {
                InkShow.Laid l = show.laid.get(laid++);
                blocks.put(new BlockPos(l.x(), l.y(), l.z()), states.get(l.state()));
            }
            while (asked < show.asked.size() && show.asked.get(asked).t() <= tick) {
                InkShow.Asked a = show.asked.get(asked++);
                Entity on = a.on() > 0 ? body(a.on()) : null;
                if (a.on() > 0 && on == null) {
                    continue;
                }
                InkWorld.start(a.ask(origin, on == null ? -1 : on.getId()));
            }
        } finally {
            InkWorld.leave();
        }
    }

    private Entity arrive(InkShow.Track t) {
        Minecraft mc = Minecraft.getInstance();
        Entity e;
        if (t.ball != null) {
            JutsuProjectile ball = NoirmEntities.JUTSU_PROJECTILE.get().create(mc.level);
            String nature = t.ball.getString("Nature");
            Nature of = null;
            for (Nature n : Nature.values()) {
                of = n.name().equals(nature) ? n : of;
            }
            ball.configure(of, t.ball.getFloat("Size"), 0, 0, 0, 0, 0);
            ball.setLook(JutsuProjectile.Look.of(t.ball.getString("Look")));
            if (t.ball.getBoolean("Beast")) {
                ball.setBeastChakra();
            }
            e = ball;
        } else {
            var type = BuiltInRegistries.ENTITY_TYPE.get(new ResourceLocation(t.type));
            e = type.create(mc.level);
            if (e == null) {
                return null;
            }
            try {
                CompoundTag saved = t.saved == null ? new CompoundTag() : t.saved.copy();
                e.load(saved);
            } catch (RuntimeException broken) {
                Noirm.LOGGER.debug("The stage can't show a {}", t.type, broken);
                return null;
            }
        }
        e.setId(ids--);
        e.setCustomNameVisible(false);
        place(e, t, tick, 0);
        e.setOldPosAndRot();
        return e;
    }

    private void place(Entity e, InkShow.Track t, int at, float otherwise) {
        Vec3 was = e.position();
        e.xo = e.xOld = was.x;
        e.yo = e.yOld = was.y;
        e.zo = e.zOld = was.z;
        e.yRotO = e.getYRot();
        e.xRotO = e.getXRot();
        boolean known = t != null && t.ticks() > 0;
        Vec3 now = (known ? t.at(at) : e == target ? new Vec3(7, 0, 0) : Vec3.ZERO).add(origin);
        e.setPos(now);
        float yaw = known ? t.turn(at, 0) : otherwise;
        e.setYRot(yaw);
        e.setXRot(known ? t.turn(at, 2) : 0);
        if (e instanceof LivingEntity body) {
            body.yBodyRotO = body.yBodyRot;
            body.yHeadRotO = body.yHeadRot;
            body.yBodyRot = yaw;
            body.yHeadRot = known ? t.turn(at, 1) : yaw;
            body.hurtTime = known ? (int) t.turn(at, 3) : 0;
            body.hurtDuration = 10;
            float went = (float) now.subtract(was).horizontalDistance();
            body.walkAnimation.update(went > 3 ? 0 : Math.min(1, went * 4), 0.4f);
            body.setOnGround(now.y - origin.y < 0.05);
        }
        if (Math.abs(now.x - was.x) + Math.abs(now.z - was.z) > 6) { // was somewhere else at once
            e.setOldPosAndRot();
        }
    }

    /** Who {@code id} is: 1 you, 2 the other, or a number they have on the stage. */
    Entity body(int id) {
        if (id == InkShow.CASTER || id == caster.getId()) {
            return caster;
        }
        if (id == InkShow.TARGET || id == target.getId()) {
            return target;
        }
        Entity there = others.get(id);
        if (there == null) {
            for (Entity e : others.values()) {
                if (e.getId() == id) {
                    return e;
                }
            }
        }
        return there;
    }

    double floor() {
        return origin.y;
    }

    // ------------------------------------------------------------------ the picture

    /** Finds a place to look from that has all of it in the picture. */
    private void frame() {
        double x0 = -0.6, x1 = 0.6, y1 = 2, z0 = -0.8, z1 = 0.8;
        Vec3 other = show.target.ticks() > 0 ? show.target.at(show.target.from) : new Vec3(6, 0, 0);
        x1 = Math.max(x1, other.x + 0.8);
        for (InkShow.Asked a : show.asked) {
            float[] n = a.n();
            double s = Math.min(6, n[6] * 0.7);
            for (int end = 0; end < 2; end++) {
                double x = n[0] + n[3] * end, y = n[1] + n[4] * end, z = n[2] + n[5] * end;
                if (a.on() > 0) {
                    if (a.on() == InkShow.TARGET) {
                        x += other.x;
                    } else if (a.on() != InkShow.CASTER) {
                        continue;
                    }
                }
                x0 = Math.min(x0, Math.max(-5, x - s));
                x1 = Math.max(x1, Math.min(15, x + s));
                y1 = Math.max(y1, Math.min(11, y + s));
                z0 = Math.min(z0, Math.max(-7, z - s));
                z1 = Math.max(z1, Math.min(7, z + s));
            }
        }
        for (InkShow.Laid l : show.laid) {
            if (Math.abs(l.x()) < 14 && Math.abs(l.z()) < 9 && l.y() >= 0) {
                y1 = Math.max(y1, Math.min(9, l.y() + 1));
            }
        }
        middle = new Vec3((x0 + x1) / 2, Math.max(1, y1 * 0.42), (z0 + z1) / 2);
        double wide = Math.max((x1 - x0) * 0.62, y1 * 0.95);
        far = (float) Mth.clamp(wide / 2 / Math.tan(WIDE_VIEW / 2) * 1.12 + (z1 - z0) * 0.3, 5.5, 30);
    }

    /** Draws it into a rectangle of the screen. */
    public void draw(GuiGraphics g, int x, int y, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        double k = mc.getWindow().getGuiScale();
        g.flush();
        paint((int) Math.max(8, w * k), (int) Math.max(8, h * k));
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, picture.getColorTextureId());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.vertex(m, x, y + h, 0).uv(0, 0).endVertex();
        b.vertex(m, x + w, y + h, 0).uv(1, 0).endVertex();
        b.vertex(m, x + w, y, 0).uv(1, 1).endVertex();
        b.vertex(m, x, y, 0).uv(0, 1).endVertex();
        BufferUploader.drawWithShader(b.end());
    }

    /** Draws it into its own picture. */
    TextureTarget paint(int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (picture == null) {
            picture = new TextureTarget(w, h, true, Minecraft.ON_OSX);
        } else if (picture.width != w || picture.height != h) {
            picture.resize(w, h, Minecraft.ON_OSX);
        }
        boolean cut = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        if (cut) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
        picture.setClearColor(bare ? 0 : 0.055f, bare ? 0 : 0.075f, bare ? 0 : 0.13f, bare ? 0 : 1);
        picture.clear(Minecraft.ON_OSX);
        picture.bindWrite(true);

        float partial = part, age = caster.tickCount + partial;
        if (softFar < 0 || bare) {
            softFar = far;
            softMiddle = middle;
        } else { // the camera glides from one to the next
            float k = 1 - (float) Math.exp(-(System.nanoTime() - drawnAt) / 1.6e8);
            softFar += (far - softFar) * k;
            softMiddle = softMiddle.lerp(middle, k);
        }
        drawnAt = System.nanoTime();
        float a = ((front ? 0 : 32) + turn + (front ? 1.5f : 4f) * Mth.sin(age * 0.012f)) * Mth.DEG_TO_RAD, up = Mth.clamp(9 + lift, 1, 80) * Mth.DEG_TO_RAD, d = softFar * near;
        float room = (float) w / h * (1 - Math.abs(aside)); // what is left of the rectangle beside what covers it
        float want = front ? 1.35f : 1.75f;
        if (room < want) {
            d *= Math.min(2.2f, want / room);
        }
        Vec3 dir = new Vec3(Mth.sin(a) * Mth.cos(up), -Mth.sin(up), -Mth.cos(a) * Mth.cos(up));
        Vec3 eye = origin.add(softMiddle).subtract(dir.scale(d));
        if (eye.y < origin.y + 0.4) {
            eye = new Vec3(eye.x, origin.y + 0.4, eye.z);
        }
        Matrix4f view = new Matrix4f().lookAlong((float) dir.x, (float) dir.y, (float) dir.z, 0, 1, 0);
        Matrix4f proj = new Matrix4f().perspective(WIDE_VIEW, (float) w / h, 0.1f, 220f);
        proj.m20(-aside).m21(-above);
        if (cutHalf != 1) {
            proj = new Matrix4f().scale(1 / cutHalf, 1 / cutHalf, 1).translate(-cutX, -cutY, 0).mul(proj);
        }
        seen = new Matrix4f(proj).mul(view);
        seenFrom = eye;

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(proj, VertexSorting.DISTANCE_TO_ORIGIN);
        PoseStack model = RenderSystem.getModelViewStack();
        model.pushPose();
        model.setIdentity();
        RenderSystem.applyModelViewMatrix();
        float fogFrom = RenderSystem.getShaderFogStart(), fogTo = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(1000);
        RenderSystem.setShaderFogEnd(2000);
        InkWorld.enter(this);
        InkPass.canvas = picture;
        PoseStack pose = new PoseStack();
        pose.mulPoseMatrix(view);
        pose.last().normal().mul(new Matrix3f(view));
        try {
            if (!bare) {
                sky(view);
                ground(view, eye);
            }
            Lighting.setupLevel(view);
            MultiBufferSource.BufferSource out = mc.renderBuffers().bufferSource();
            blocks(mc, pose, out, eye);
            EntityRenderDispatcher painter = mc.getEntityRenderDispatcher();
            painter.overrideCameraOrientation(new Quaternionf().setFromNormalized(view).conjugate());
            painter.setRenderShadow(false);
            Vec3 from = eye;
            InkPass.stage(mc, view, proj, eye, partial, () -> {
                if (people) {
                    one(painter, caster, from, partial, pose, out);
                }
                if (!alone && !bare) {
                    one(painter, target, from, partial, pose, out);
                }
                if (more != null) {
                    more.draw(origin, age);
                }
                others.values().forEach(e -> one(painter, e, from, partial, pose, out));
                out.endBatch();
            });
            painter.setRenderShadow(true);
        } finally {
            InkPass.canvas = null;
            RenderSystem.setShaderFogStart(fogFrom);
            RenderSystem.setShaderFogEnd(fogTo);
            InkWorld.leave();
            model.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            mc.getMainRenderTarget().bindWrite(true);
            if (cut) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }
            Lighting.setupFor3DItems();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
        return picture;
    }

    private static void one(EntityRenderDispatcher painter, Entity e, Vec3 eye, float partial, PoseStack pose, MultiBufferSource out) {
        Vec3 at = e.getPosition(partial).subtract(eye);
        try {
            painter.render(e, at.x, at.y, at.z, Mth.rotLerp(partial, e.yRotO, e.getYRot()), partial, pose, out, LightTexture.FULL_BRIGHT);
        } catch (RuntimeException broken) {
            Noirm.LOGGER.debug("The stage can't draw {}", e, broken);
        }
    }

    // sky and hills at dusk, in flat steps like the rest
    private static final int[] SKY = {0x0B1020, 0x121A30, 0x1C2844, 0x2B3C5C, 0x425874, 0x64788A};
    private static final int HILLS_FAR = 0x26344C, HILLS_NEAR = 0x141C2C;

    private void sky(Matrix4f view) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float[] steps = {130, 62, 42, 27, 15, 6, -60};
        int sides = 24;
        for (int i = 0; i < 6; i++) {
            band(b, view, 100, sides, steps[i + 1], steps[i], SKY[i]);
        }
        for (int layer = 0; layer < 2; layer++) {
            int colour = layer == 0 ? HILLS_FAR : HILLS_NEAR, n = layer == 0 ? 90 : 60;
            float r = 96 - layer * 6, tall = layer == 0 ? 10 : 4.5f;
            for (int i = 0; i < n; i++) {
                float p = i * Mth.TWO_PI / n, q = (i + 1) * Mth.TWO_PI / n;
                float h = tall * (0.35f + 0.65f * InkKinds.hash(i / 3 * 7.3f + layer * 31)) + 2.2f * InkKinds.hash(i * 3.1f + layer);
                float hs = Math.round(h * 1.4f) / 1.4f;
                quad(b, view, r * Mth.cos(p), -40, r * Mth.sin(p), r * Mth.cos(q), hs, r * Mth.sin(q), colour);
            }
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }

    private static void band(BufferBuilder b, Matrix4f view, float r, int sides, float low, float high, int colour) {
        for (int i = 0; i < sides; i++) {
            float p = i * Mth.TWO_PI / sides, q = (i + 1) * Mth.TWO_PI / sides;
            quad(b, view, r * Mth.cos(p), low, r * Mth.sin(p), r * Mth.cos(q), high, r * Mth.sin(q), colour);
        }
    }

    private static void quad(BufferBuilder b, Matrix4f view, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        int red = c >> 16 & 255, green = c >> 8 & 255, blue = c & 255;
        b.vertex(view, x0, y0, z0).color(red, green, blue, 255).endVertex();
        b.vertex(view, x1, y0, z1).color(red, green, blue, 255).endVertex();
        b.vertex(view, x1, y1, z1).color(red, green, blue, 255).endVertex();
        b.vertex(view, x0, y1, z0).color(red, green, blue, 255).endVertex();
    }

    private static final int EARTH_DEEP = 5;

    /** How deep the ground is dug here (0: whole). */
    private int dug(int x, int z) {
        for (int y = 1; y <= EARTH_DEEP; y++) {
            BlockState s = blocks.get(new BlockPos(x, -y, z));
            if (s == null || !s.isAir()) {
                return y - 1;
            }
        }
        return EARTH_DEEP;
    }

    private void ground(Matrix4f view, Vec3 eye) {
        Minecraft mc = Minecraft.getInstance();
        var atlas = mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite grass = atlas.apply(new ResourceLocation("block/grass_block_top")), dirt = atlas.apply(new ResourceLocation("block/dirt"));
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableCull();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float ox = (float) (origin.x - 0.5 - eye.x), oy = (float) (origin.y - eye.y), oz = (float) (origin.z - 0.5 - eye.z);
        int mx = (int) Math.round(softMiddle.x);
        boolean holes = blocks.keySet().stream().anyMatch(p -> p.getY() < 0);
        for (int x = mx - GROUND; x <= mx + GROUND; x++) {
            for (int z = -GROUND; z <= GROUND; z++) {
                float out = Mth.sqrt((x - mx) * (x - mx) + z * z) / GROUND;
                if (out > 1) {
                    continue;
                }
                float fade = Mth.clamp((1 - out) * 1.6f, 0, 1), shade = 0.86f + 0.1f * InkKinds.hash(x * 3.7f + z * 11.3f);
                int deep = holes ? dug(x, z) : 0;
                BlockState top = blocks.get(new BlockPos(x, -1 - deep, z));
                if (top != null && !top.is(Blocks.GRASS_BLOCK) && !top.is(Blocks.DIRT) && !top.isAir()) {
                    continue; // drawn as a block
                }
                boolean green = deep == 0 && (top == null || top.is(Blocks.GRASS_BLOCK));
                int c = tint(green ? 0x7FA356 : 0xC8B8A4, shade * (1 - deep * 0.1f), fade);
                TextureAtlasSprite t = green ? grass : dirt;
                float y = oy - deep;
                flat(b, view, t, ox + x, y, oz + z, c);
                if (holes && deep > 0) {
                    for (Direction side : Direction.Plane.HORIZONTAL) {
                        int by = dug(x + side.getStepX(), z + side.getStepZ());
                        for (int step = by; step < deep; step++) {
                            wall(b, view, dirt, ox + x, oy - step - 1, oz + z, side, tint(0xC8B8A4, (side.getAxis() == Direction.Axis.X ? 0.62f : 0.76f) * (1 - step * 0.1f), fade));
                        }
                    }
                }
            }
        }
        BufferUploader.drawWithShader(b.end());
        // what everybody stands on in shade
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        shade(b, view, caster, eye);
        if (!alone) {
            shade(b, view, target, eye);
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    private void shade(BufferBuilder b, Matrix4f view, Entity body, Vec3 eye) {
        Vec3 at = body.getPosition(part);
        float up = (float) (at.y - origin.y), r = 0.42f * Math.max(0, 1 - up / 5);
        if (up < -0.2 || r <= 0) {
            return;
        }
        float x = (float) (at.x - eye.x), y = (float) (origin.y + 0.02 - eye.y), z = (float) (at.z - eye.z);
        for (int i = 0; i < 10; i++) {
            float p = i * Mth.TWO_PI / 10, q = (i + 1) * Mth.TWO_PI / 10;
            b.vertex(view, x, y, z).color(6, 8, 14, 150).endVertex();
            b.vertex(view, x + r * Mth.cos(q), y, z + r * Mth.sin(q)).color(6, 8, 14, 120).endVertex();
            b.vertex(view, x + r * Mth.cos(p), y, z + r * Mth.sin(p)).color(6, 8, 14, 120).endVertex();
        }
    }

    private static int tint(int c, float light, float fade) {
        int red = Math.round(Mth.lerp(fade, HILLS_NEAR >> 16 & 255, (c >> 16 & 255) * light)), green = Math.round(Mth.lerp(fade, HILLS_NEAR >> 8 & 255, (c >> 8 & 255) * light)),
                blue = Math.round(Mth.lerp(fade, HILLS_NEAR & 255, (c & 255) * light));
        return red << 16 | green << 8 | blue;
    }

    private static void corner(BufferBuilder b, Matrix4f view, float x, float y, float z, float u, float v, int c) {
        b.vertex(view, x, y, z).uv(u, v).color(c >> 16 & 255, c >> 8 & 255, c & 255, 255).endVertex();
    }

    private static void flat(BufferBuilder b, Matrix4f view, TextureAtlasSprite t, float x, float y, float z, int c) {
        corner(b, view, x, y, z, t.getU0(), t.getV0(), c);
        corner(b, view, x, y, z + 1, t.getU0(), t.getV1(), c);
        corner(b, view, x + 1, y, z + 1, t.getU1(), t.getV1(), c);
        corner(b, view, x + 1, y, z, t.getU1(), t.getV0(), c);
    }

    private static void wall(BufferBuilder b, Matrix4f view, TextureAtlasSprite t, float x, float y, float z, Direction side, int c) {
        float x0 = side == Direction.EAST ? x + 1 : x, x1 = side == Direction.WEST ? x : x + 1, z0 = side == Direction.SOUTH ? z + 1 : z, z1 = side == Direction.NORTH ? z : z + 1;
        corner(b, view, x0, y, z0, t.getU0(), t.getV1(), c);
        corner(b, view, x1, y, z1, t.getU1(), t.getV1(), c);
        corner(b, view, x1, y + 1, z1, t.getU1(), t.getV0(), c);
        corner(b, view, x0, y + 1, z0, t.getU0(), t.getV0(), c);
    }

    private void blocks(Minecraft mc, PoseStack pose, MultiBufferSource.BufferSource out, Vec3 eye) {
        int drawn = 0;
        for (var e : blocks.entrySet()) {
            BlockPos p = e.getKey();
            BlockState s = e.getValue();
            if (s.isAir() || s.getRenderShape() != RenderShape.MODEL && s.getFluidState().isEmpty() || p.getY() < 0 && (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT)) || drawn > 2400) {
                continue;
            }
            boolean hidden = true;
            for (Direction side : Direction.values()) {
                BlockState by = blocks.get(p.relative(side));
                hidden &= by == null ? p.getY() < 0 && side != Direction.UP : by.canOcclude();
            }
            if (hidden) {
                continue;
            }
            drawn++;
            pose.pushPose();
            pose.translate(origin.x - 0.5 + p.getX() - eye.x, origin.y + p.getY() - eye.y, origin.z - 0.5 + p.getZ() - eye.z);
            if (s.getRenderShape() == RenderShape.MODEL) {
                mc.getBlockRenderer().renderSingleBlock(s, pose, out, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
        }
        out.endBatch();
    }

    /** Gives its picture back; what the animator remembers of its people too. */
    public void close() {
        if (picture != null) {
            picture.destroyBuffers();
            picture = null;
        }
        HumanoidAnimator.forgetPlayer(caster.getId());
        HumanoidAnimator.forgetPlayer(target.getId());
    }
}
