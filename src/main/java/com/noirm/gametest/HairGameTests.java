package com.noirm.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import com.noirm.creator.CreatorPackets;
import com.noirm.creator.HairStyles;
import com.noirm.creator.HairStyles.Cover;
import com.noirm.creator.PlayerLook;
import com.noirm.creator.PlayerLook.Slot;
import com.noirm.creator.PlayerLook.Tone;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * The hair, eyes and bodies rework (docs/ART_STYLE.md): every 3D hair style is valid data, looks with the
 * new parts save, load and sync, random looks are valid, clans keep their own hair, head gear covers the
 * hair the right way, and every new texture is there at the right size.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HairGameTests {
    private HairGameTests() {}

    /** Every hair style id has a JSON file that reads, names itself, and passes HairStyles.problems. */
    @GameTest(template = "empty", batch = "noirm_hair")
    public static void everyHairStyleIsValid(GameTestHelper helper) {
        List<String> ids = HairStyles.ids();
        helper.assertTrue(ids.size() >= 20, "about 20 styles, got " + ids.size());
        for (String id : ids) {
            HairStyles.Style style = HairStyles.read(id);
            helper.assertTrue(style.id().equals(id), id + " names itself");
            List<String> problems = HairStyles.problems(style);
            helper.assertTrue(problems.isEmpty(), id + ": " + problems);
        }
        helper.assertTrue(HairStyles.get("none") == null && HairStyles.get("no_such_style") == null, "no style for none/unknown");
        // long styles really hang; short ones don't
        helper.assertTrue(HairStyles.get("long").hangs() && !HairStyles.get("spiky").hangs(), "long hair hangs, spikes don't");
        int[] icons = png("/assets/noirm/textures/gui/hair_styles.png");
        helper.assertTrue(icons != null && icons[0] == 48 * 8 && icons[1] >= 48 * ((ids.size() + 1 + 7) / 8), "a picker icon per style");
        int[] paint = png("/assets/noirm/textures/entity/hair/locks.png");
        helper.assertTrue(paint != null && paint[0] == HairStyles.atlasSize()[0] && paint[1] == HairStyles.atlasSize()[1], "the paint and its list agree");
        helper.succeed();
    }

    /** Every fringe reads and can be worn with any style; the retired styles still draw and are no longer offered. */
    @GameTest(template = "empty", batch = "noirm_hair")
    public static void everyFringeFitsEveryStyle(GameTestHelper helper) {
        int listed = 0;
        for (String id : HairStyles.ids()) {
            listed += HairStyles.listed(id) ? 1 : 0;
        }
        helper.assertTrue(listed >= 40, "about 45 styles to pick from, got " + listed);
        helper.assertTrue(!HairStyles.listed("veil_bangs") && HairStyles.get("veil_bangs") != null, "a retired style still loads");
        for (int i = 1; i < Slot.HAIR_FRINGE.size(); i++) {
            String fringe = Slot.HAIR_FRINGE.option(i);
            List<HairStyles.Lock> locks = HairStyles.readFringe(fringe);
            helper.assertTrue(fringe.equals("none") == locks.isEmpty(), "fringe " + fringe + " has locks");
            helper.assertTrue(HairStyles.problems(fringe, locks).isEmpty(), "fringe " + HairStyles.problems(fringe, locks));
            helper.assertTrue(locks.stream().allMatch(HairStyles.Lock::front), "all of " + fringe + " is fringe");
            List<HairStyles.Lock> worn = HairStyles.dressed(HairStyles.get("hime"), fringe);
            helper.assertTrue(worn.stream().filter(HairStyles.Lock::front).count() == locks.size(), "the fringe is swapped, not added");
        }
        helper.succeed();
    }

    /** The calm styles stay calm: offered, and nothing in them stands up from the head (it ends at 8 px; a hair's thickness over it is fine). */
    @GameTest(template = "empty", batch = "noirm_hair")
    public static void calmHairLiesFlat(GameTestHelper helper) {
        for (String id : HairStyles.CALM) {
            HairStyles.Style style = HairStyles.get(id);
            helper.assertTrue(style != null && HairStyles.listed(id) && Slot.HAIR.indexOf(id) >= 0, id + " is offered");
            var mesh = com.noirm.creator.HairShape.build(style.locks(), style.cap(), 1f, 1f, Cover.NONE, com.noirm.creator.HairShape.Detail.NEAR, null);
            float top = 0;
            for (int a = 1; a < mesh.points().length; a += com.noirm.creator.HairShape.POINT) {
                top = Math.max(top, -mesh.points()[a] * 16);
            }
            helper.assertTrue(top > 8 && top < 10.4f, id + " reaches " + top + " px, the head 8");
        }
        helper.succeed();
    }

    /** Every style builds into sound shapes: bare headed and under every kind of head gear, and much less of it far away. */
    @GameTest(template = "empty", batch = "noirm_hair")
    public static void hairShapesAreSound(GameTestHelper helper) {
        int near = 0;
        int mid = 0;
        String most = "";
        for (String id : HairStyles.ids()) {
            HairStyles.Style style = HairStyles.get(id);
            for (Cover cover : Cover.values()) {
                for (com.noirm.creator.HairShape.Detail detail : com.noirm.creator.HairShape.Detail.values()) {
                    var mesh = com.noirm.creator.HairShape.build(style.locks(), style.cap(), 1.24f, 1.2f, cover, detail, null);
                    int points = mesh.points().length / com.noirm.creator.HairShape.POINT;
                    for (float v : mesh.points()) {
                        helper.assertTrue(Float.isFinite(v) && Math.abs(v) < 2.5f, id + " " + cover + ": a point at " + v);
                    }
                    for (int p : mesh.faces()) {
                        helper.assertTrue(p >= 0 && p < points, id + ": a face without its point");
                    }
                    for (float v : mesh.uv()) {
                        helper.assertTrue(v >= 0 && v <= 1, id + ": paint outside the atlas");
                    }
                    if (cover == Cover.NONE && detail == com.noirm.creator.HairShape.Detail.NEAR) {
                        near = Math.max(near, mesh.count());
                    }
                    if (cover == Cover.NONE && detail == com.noirm.creator.HairShape.Detail.MID) {
                        most = mesh.count() > mid ? id : most;
                        mid = Math.max(mid, mesh.count());
                    }
                    if (cover == Cover.CROWN) { // nothing may stick out of a hat
                        for (int i = 0; i < points; i++) {
                            int a = i * com.noirm.creator.HairShape.POINT;
                            float y = mesh.points()[a + 1] * 16;
                            float out = Math.max(Math.abs(mesh.points()[a]), Math.abs(mesh.points()[a + 2])) * 16;
                            helper.assertTrue(y > -5.01f || out < 3.8f, id + ": hair through the hat at " + y);
                        }
                    }
                }
            }
        }
        helper.assertTrue(near < 4200 && mid < 900, "cheap enough to draw: " + near + " faces up close, " + mid + " further away (" + most + ")");
        helper.succeed();
    }

    /** Looks with the new hair, build and frame survive saving, loading and the network. */
    @GameTest(template = "empty", batch = "noirm_hair")
    public static void looksWithNewPartsSaveLoadAndSync(GameTestHelper helper) {
        PlayerLook look = new PlayerLook().set(Slot.HAIR, Slot.HAIR.indexOf("twin_tails")).set(Slot.BODY, Slot.BODY.indexOf("broad"))
                .set(Slot.FRAME, Slot.FRAME.indexOf("feminine")).set(Slot.HAIR_LENGTH, 2).set(Slot.HAIR_VOLUME, 3).set(Slot.HAIR_FRINGE, Slot.HAIR_FRINGE.indexOf("one_eye"))
                .setColor(Tone.HAIR, Tone.HAIR.palette()[33]);
        PlayerLook loaded = PlayerLook.load(look.save());
        helper.assertTrue(loaded.equals(look), "NBT round trip " + loaded);
        helper.assertTrue(loaded.id(Slot.HAIR).equals("twin_tails") && loaded.id(Slot.BODY).equals("broad")
                && loaded.id(Slot.FRAME).equals("feminine"), "the new parts are kept by name");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        look.encode(buf);
        helper.assertTrue(PlayerLook.decode(buf).equals(look), "packet round trip");
        // what the server sends everyone else
        buf = new FriendlyByteBuf(Unpooled.buffer());
        new CreatorPackets.LookSync(42, look, "Nara Haru").encode(buf);
        CreatorPackets.LookSync sync = CreatorPackets.LookSync.decode(buf);
        helper.assertTrue(sync.entityId() == 42 && look.equals(sync.look()), "look sync round trip");
        // a save from before the rework: no body or frame, an old hair id
        net.minecraft.nbt.CompoundTag old = look.save();
        old.remove("body");
        old.remove("frame");
        old.putString("hair", "hime");
        PlayerLook fromOld = PlayerLook.load(old);
        helper.assertTrue(fromOld.id(Slot.BODY).equals("average") && fromOld.id(Slot.FRAME).equals("masculine")
                && fromOld.id(Slot.HAIR).equals("hime"), "old saves load with the defaults");
        helper.succeed();
    }

    /** Random looks (creator rolls, newcomers) are always drawable: a real style or bald, valid build and frame. */
    @GameTest(template = "empty", batch = "noirm_hair")
    public static void randomLooksAreValid(GameTestHelper helper) {
        RandomSource random = RandomSource.create(11);
        int vivid = 0;
        java.util.Set<String> styles = new java.util.HashSet<>();
        for (int i = 0; i < 400; i++) {
            PlayerLook look = PlayerLook.random(random);
            String hair = look.id(Slot.HAIR);
            styles.add(hair);
            helper.assertTrue(hair.equals("none") || HairStyles.get(hair) != null, "a drawable style: " + hair);
            helper.assertTrue(Slot.BODY.indexOf(look.id(Slot.BODY)) >= 0 && Slot.FRAME.indexOf(look.id(Slot.FRAME)) >= 0, "build and frame");
            helper.assertTrue(look.hairVolumeScale() >= 0.85f && look.hairVolumeScale() <= 1.3f, "volume in range");
            int[] palette = Tone.HAIR.palette();
            boolean natural = false;
            for (int k = 0; k < PlayerLook.NATURAL_HAIR; k++) {
                natural |= palette[k] == look.color(Tone.HAIR);
            }
            vivid += natural ? 0 : 1;
        }
        helper.assertTrue(styles.size() >= 18, "random looks use most styles: " + styles.size());
        helper.assertTrue(vivid < 200, "vivid hair is the exception: " + vivid + "/400");
        helper.assertTrue(Tone.HAIR.palette().length >= 36, "about 40 hair swatches");
        helper.succeed();
    }

    /** Clans keep their own hair: every NPC table names real styles; Uchiha dark, Uzumaki red, Hyuga long and straight. */
    @GameTest(template = "empty", batch = "noirm_hair")
    public static void clansKeepTheirHair(GameTestHelper helper) {
        JsonObject clans;
        try (InputStream in = HairGameTests.class.getResourceAsStream("/assets/noirm/ninja/looks.json")) {
            clans = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("clans");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        for (String clan : clans.keySet()) {
            for (JsonElement e : clans.getAsJsonObject(clan).getAsJsonArray("hair_style")) {
                String style = e.getAsJsonArray().get(0).getAsString();
                helper.assertTrue(HairStyles.get(style) != null, clan + " names a real hair style: " + style);
            }
        }
        for (JsonElement e : clans.getAsJsonObject("uchiha").getAsJsonArray("hair_color")) {
            int rgb = Integer.parseInt(e.getAsJsonArray().get(0).getAsString().substring(1), 16);
            helper.assertTrue(luma(rgb) < 50, "Uchiha hair is dark");
        }
        for (JsonElement e : clans.getAsJsonObject("uzumaki").getAsJsonArray("hair_color")) {
            int rgb = Integer.parseInt(e.getAsJsonArray().get(0).getAsString().substring(1), 16);
            helper.assertTrue(((rgb >> 16) & 0xFF) > 2 * ((rgb >> 8) & 0xFF) || weight(e) <= 2, "Uzumaki hair is mostly red");
        }
        helper.assertTrue(top(clans.getAsJsonObject("hyuga").getAsJsonArray("hair_style")).equals("long"), "Hyuga hair is long and straight");
        helper.assertTrue(top(clans.getAsJsonObject("uchiha").getAsJsonArray("hair_style")).equals("duck"), "Uchiha hair spikes at the back");
        helper.assertTrue(top(clans.getAsJsonObject("senju").getAsJsonArray("hair_style")).equals("long"), "Senju hair is long");
        helper.succeed();
    }

    /** Hats and helmets leave only the hanging hair, hoods hide it, bands press it in, masks leave it alone. */
    @GameTest(template = "empty", batch = "noirm_hair")
    public static void headGearCoversTheHair(GameTestHelper helper) {
        helper.assertTrue(HairStyles.cover(new ResourceLocation("noirm", "forehead_protector_navy")) == Cover.SQUASH, "band squashes");
        helper.assertTrue(HairStyles.cover(new ResourceLocation("noirm", "kage_hat_red")) == Cover.CROWN, "Kage hat covers the crown");
        helper.assertTrue(HairStyles.cover(new ResourceLocation("noirm", "straw_hat")) == Cover.CROWN, "straw hat covers the crown");
        helper.assertTrue(HairStyles.cover(new ResourceLocation("noirm", "tattered_hood")) == Cover.ALL, "a hood hides it all");
        helper.assertTrue(HairStyles.cover(new ResourceLocation("noirm", "anbu_mask")) == Cover.NONE, "a mask leaves the hair");
        helper.assertTrue(HairStyles.cover(new ResourceLocation("noirm", "mask_wolf")) == Cover.NONE, "a mask leaves the hair");
        helper.assertTrue(HairStyles.cover(new ResourceLocation("minecraft", "iron_helmet")) == Cover.CROWN, "vanilla helmets cover the crown");
        helper.assertTrue(HairStyles.cover(net.minecraft.world.item.ItemStack.EMPTY) == Cover.NONE, "nothing worn, nothing covered");
        helper.succeed();
    }

    private static String top(JsonArray table) {
        String best = "";
        int weight = -1;
        for (JsonElement e : table) {
            if (weight(e) > weight) {
                weight = weight(e);
                best = e.getAsJsonArray().get(0).getAsString();
            }
        }
        return best;
    }

    private static int weight(JsonElement e) {
        return e.getAsJsonArray().get(1).getAsInt();
    }

    private static int luma(int rgb) {
        return (((rgb >> 16) & 0xFF) * 3 + ((rgb >> 8) & 0xFF) * 6 + (rgb & 0xFF)) / 10;
    }

    private static int[] png(String resource) {
        try (InputStream in = HairGameTests.class.getResourceAsStream(resource)) {
            if (in == null) {
                return null;
            }
            java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(in.readNBytes(24));
            return new int[]{b.getInt(16), b.getInt(20)};
        } catch (java.io.IOException e) {
            return null;
        }
    }
}
