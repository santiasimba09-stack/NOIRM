package com.noirm.client.creator;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.client.ClientCreator;
import com.noirm.client.LookPictures;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.UiSounds;
import com.noirm.creator.ClanMarks;
import com.noirm.creator.CreatorPackets;
import com.noirm.creator.LookCode;
import com.noirm.creator.PlayerLook;
import com.noirm.creator.PlayerLook.Slot;
import com.noirm.creator.PlayerLook.Tone;
import com.noirm.network.NoirmNetwork;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Making yourself (docs/WAVE_CREATOR_SCREEN.md): one room, one person, one page. You stand in a dojo ({@link Dojo}); the page on the
 * right ({@link LookPage} and the pages of the other steps) holds the choices; a lacquer tray below holds what is always at hand. All
 * you change is a draft shown only here until you begin; the server decides what is rolled.
 *
 * <p>The screen keeps its own GUI scale (a window about 640 x 360 wide), so the page looks the same on every monitor.
 */
public final class CreatorScreen extends Screen implements NoirmStyled {
    private static final int UNDO = 60;

    private CreatorPackets.State state;
    private final Pad pad = new Pad();
    private final Dojo dojo = new Dojo();
    private final Wisps wisps = new Wisps();
    private final LookPage lookPage = new LookPage(this);
    private final WorldPage worldPage = new WorldPage(this);
    private final BirthPage birthPage = new BirthPage(this);
    private final ChildhoodPage childhoodPage = new ChildhoodPage(this);
    private final YouPage youPage = new YouPage(this);
    private final DreamPage dreamPage = new DreamPage(this);
    private final QuickPage quickPage = new QuickPage(this);
    private final LifeStrip strip = new LifeStrip(this);
    private final Life life = ClientCreator.life();
    private Step step;
    /** The clan the room wears: the new one only once the scroll has stopped on it. */
    private String clanShown = "";
    private float grown = 1f;
    private float shake;
    /** x, y, their speeds, life left, size, colour. */
    private final List<float[]> sparks = new ArrayList<>();
    private final RandomSource random = RandomSource.create();
    private long last;
    private float fade;
    private boolean leaving;
    private double ownScale;
    /** Begun: the page has gone and the room waits for your card ({@code waited} ticks so far); then the card. */
    private boolean begun;
    private float waited;
    private float gone;
    private float stands;
    private CardShow card;

    // the look
    private final Deque<PlayerLook> undone = new ArrayDeque<>();
    private final Deque<PlayerLook> redone = new ArrayDeque<>();
    private static final Set<Slot> LOCKED = EnumSet.noneOf(Slot.class);

    // the camera
    private Parts.View view = new Parts.View(1f, 0.5f, 20f);
    private float zoom = 1f;
    private float zoomTo = 1f;
    private float at = 0.5f;
    private float yaw = 20f;
    private float yawTo = 20f;
    private boolean turning;
    private float lookX;
    private float lookY;
    private Pose pose = Pose.STAND;
    private int poseTicks;
    private boolean clothes;
    private Component said = Component.empty();
    private float saidFor;

    /** The steps, each with its seal. */
    enum Step {
        WORLD("world"), BIRTH("birth"), CHILDHOOD("childhood"), YOU("you"), LOOK("look"), DREAM("dream");

        final String key;

        Step(String key) {
            this.key = key;
        }
    }

    enum Pose {
        STAND("stand"), RUN("run"), PUNCH("fist"), SEALS("seals"), JUTSU("jutsu");

        final String key;

        Pose(String key) {
            this.key = key;
        }
    }

    public CreatorScreen(CreatorPackets.State state) {
        super(Component.translatable("creator.noirm.title"));
        this.state = state;
        pad.beforeDrag = this::remember;
        boolean genetics = state.modeEnum().genetics();
        if (genetics && life.name.isEmpty()) {
            life.name = state.name();
            life.dream = state.dream();
        }
        birthPage.reel.onLand = t -> landed("birth", t);
        childhoodPage.reel.onLand = t -> landed("origin", t);
        youPage.reel.onLand = t -> landed("clan", t);
        if (hairOnly()) {
            lookPage.section = Parts.Section.HAIR;
            look(lookPage.part().view());
        }
        dojo.set(life.light);
        if (!genetics || told("clan")) {
            wearClan();
        }
        step = !genetics ? Step.LOOK : life.step == null ? Step.WORLD : life.step;
        if (genetics && told("birth")) {
            birthPage.reel.rest(Reel.Cell.sign("birth." + state.birth()), state.run().birthTier());
        }
        if (genetics && told("origin")) {
            childhoodPage.reel.rest(Reel.Cell.sign("origin." + state.origin()), state.run().originTier());
        }
        if (genetics && told("clan") && roll() != null) {
            youPage.reel.rest(Reel.Cell.clan(clan()), 0);
        }
        camera();
        zoom = zoomTo;
        yaw = yawTo;
        at = view.at();
        if (page() != null) {
            page().opened();
        }
    }

    // ------------------------------------------------------------ the steps

    CreatorPackets.State state() {
        return state;
    }

    private FatePage page() {
        if (life.quick) {
            return quickPage;
        }
        return switch (step) {
            case WORLD -> worldPage;
            case BIRTH -> birthPage;
            case CHILDHOOD -> childhoodPage;
            case YOU -> youPage;
            case DREAM -> dreamPage;
            case LOOK -> null;
        };
    }

    void go(Step to) {
        if (state.modeEnum().genetics() && (to != step || life.quick)) {
            stopScrolls();
            life.quick = false;
            step = to;
            life.step = to;
            camera();
            FatePage page = page();
            if (page != null) {
                page.opened();
            } else {
                CreatorSounds.page();
            }
        }
    }

    /** Everything on one page. */
    void quick() {
        life.quick = true;
        for (String part : new String[] {"birth", "origin", "clan"}) {
            life.seen.add(part);
        }
        birthPage.reel.rest(Reel.Cell.sign("birth." + state.birth()), state.run().birthTier());
        childhoodPage.reel.rest(Reel.Cell.sign("origin." + state.origin()), state.run().originTier());
        if (roll() != null) {
            youPage.reel.rest(Reel.Cell.clan(roll().clanId()), 0);
        }
        wearClan();
        quickPage.fill();
        quickPage.opened();
        camera();
    }

    /** On: the next leaf, the next step, or into the world. */
    private void onward() {
        if (birthPage.reel.spinning() && step == Step.BIRTH || childhoodPage.reel.spinning() && step == Step.CHILDHOOD || youPage.reel.spinning() && step == Step.YOU) {
            stopScrolls(); // first what fate says, then on
            return;
        }
        if (!state.modeEnum().genetics() || life.quick || step == Step.DREAM) {
            begin();
        } else if (page() == null || !page().next()) {
            go(Step.values()[step.ordinal() + 1]);
        }
    }

    private void backward() {
        if (life.quick) {
            go(Step.WORLD);
        } else if ((page() == null || !page().back()) && step.ordinal() > 0) {
            go(Step.values()[step.ordinal() - 1]);
        }
    }

    private void camera() {
        look(life.quick ? new Parts.View(1f, 0.5f, 22f) : switch (step) {
            case WORLD -> new Parts.View(0.94f, 0.5f, 162f); // looking out at the garden
            case BIRTH -> new Parts.View(1.05f, 0.5f, 30f);
            case CHILDHOOD -> new Parts.View(1f, 0.5f, 24f);
            case YOU -> youPage.view();
            case LOOK -> lookPage.part().view();
            case DREAM -> new Parts.View(1.1f, 0.55f, -148f);
        });
    }

    private void stopScrolls() {
        birthPage.reel.skip();
        childhoodPage.reel.skip();
        youPage.reel.skip();
    }

    /** Fate has said this already: no scroll runs for it again. */
    boolean told(String part) {
        return life.seen.contains(part);
    }

    private void landed(String part, int tier) {
        life.seen.add(part);
        CreatorSounds.land(tier);
        if (part.equals("clan")) {
            wearClan();
        }
        if (tier >= 2) {
            int cx = pageX() + pageW() / 2;
            shake = tier >= 3 ? 2f + tier * 1.4f : 0f;
            int colour = tier >= 4 ? 0xFFD060 : com.noirm.client.run.WorldTableSkin.TIER_INK[tier];
            burst(cx, 92, tier * 16, 1.4f + tier * 0.5f, colour);
        }
    }

    private void burst(int x, int y, int many, float force, int colour) {
        for (int i = 0; i < many; i++) {
            float a = random.nextFloat() * Mth.TWO_PI;
            float v = 1f + random.nextFloat() * force;
            sparks.add(new float[] {x, y, Mth.cos(a) * v * 1.7f, Mth.sin(a) * v - 0.6f, 26 + random.nextInt(34), random.nextFloat() < 0.3f ? 3 : 2, i % 4 == 0 ? 0xFFF4DC : colour});
        }
    }

    /** The room and your body take on the clan the scroll stopped on. */
    private void wearClan() {
        clanShown = clan();
        clanColours();
    }

    String name() {
        return life.name;
    }

    void name(String to) {
        life.name = to;
    }

    String dream() {
        return life.dream;
    }

    void dream(String to) {
        life.dream = to;
    }

    String answer(String moment) {
        return life.answers.get(moment);
    }

    void answer(String moment, String choice) {
        life.answers.put(moment, choice);
    }

    boolean woman() {
        return draft().id(Slot.FRAME).equals("feminine");
    }

    // ------------------------------------------------------------ the look

    PlayerLook draft() {
        return ClientCreator.draft();
    }

    /** Keeps the look as it is now, so it can be had back. */
    void remember() {
        if (undone.isEmpty() || !same(undone.peek(), draft())) {
            undone.push(draft().copy());
            while (undone.size() > UNDO) {
                undone.removeLast();
            }
        }
        redone.clear();
    }

    private static boolean same(PlayerLook a, PlayerLook b) {
        return a.height() == b.height() && a.key().equals(b.key());
    }

    void change(PlayerLook to) {
        ClientCreator.setDraft(to);
    }

    private void undo() {
        while (!undone.isEmpty()) {
            PlayerLook back = undone.pop();
            if (!same(back, draft())) {
                redone.push(draft().copy());
                change(back);
                return;
            }
        }
    }

    private void redo() {
        if (!redone.isEmpty()) {
            undone.push(draft().copy());
            change(redone.pop());
        }
    }

    void tryOn(PlayerLook look) {
        ClientCreator.tryOn(look);
    }

    boolean locked(Slot slot) {
        return LOCKED.contains(slot);
    }

    void lock(Slot slot) {
        if (!LOCKED.remove(slot)) {
            LOCKED.add(slot);
        }
    }

    CreatorPackets.RollView roll() {
        return state.rolls().isEmpty() ? null : state.rolls().get(Mth.clamp(state.chosen(), 0, state.rolls().size() - 1));
    }

    String clan() {
        CreatorPackets.RollView roll = roll();
        return roll == null ? "" : roll.clanId();
    }

    /** Your clan's blood shows at once: its hair, eyes and skin, until you choose your own. */
    private void clanColours() {
        CreatorPackets.RollView roll = roll();
        if (!state.modeEnum().genetics() || roll == null || roll.colourKey().equals(life.colouredFor)) {
            return;
        }
        blood(draft(), roll);
        if (life.colouredFor.isEmpty()) { // another life of somebody who had a clan: its sign goes with it
            life.mark = java.util.Optional.ofNullable(Minecraft.getInstance().player).flatMap(com.noirm.player.ShinobiCapability::get).map(com.noirm.player.ShinobiData::identity)
                    .map(old -> ClanMarks.of(old.clanId(), old.isCanon())).orElse(null);
        }
        ClanMarks.Mark mark = ClanMarks.of(roll.clanId(), roll.canon());
        ClanMarks.wash(draft(), life.mark);
        life.mark = mark;
        if (mark != null && !locked(mark.slot())) {
            ClanMarks.wear(draft(), mark);
        }
        life.colouredFor = roll.colourKey();
    }

    /** Scissors in hand: nothing but the hair. */
    boolean hairOnly() {
        return state.modeEnum() == com.noirm.creator.CreatorData.Mode.HAIR;
    }

    /** How long the hair was when the scissors came out. */
    int grownHair() {
        return state.look().dial(PlayerLook.Dial.HAIR_LENGTH);
    }

    private static void blood(PlayerLook look, CreatorPackets.RollView roll) {
        if (roll.skin() >= 0) {
            look.setColor(Tone.SKIN, roll.skin());
        }
        if (roll.hair() >= 0) {
            look.setColor(Tone.HAIR, roll.hair());
        }
        if (roll.eyes() >= 0) {
            look.setColor(Tone.EYE, roll.eyes());
        }
    }

    /** Rolls a section anew ({@code null} everything), within your clan's colours and leaving what is locked. */
    void randomise(Parts.Section only) {
        remember();
        PlayerLook from = PlayerLook.random(random);
        CreatorPackets.RollView roll = roll();
        if (roll != null && random.nextFloat() < 0.8f) {
            blood(from, roll);
        }
        PlayerLook to = draft().copy();
        for (Parts.Section section : Parts.Section.values()) {
            if (only != null && section != only) {
                continue;
            }
            for (Parts.Part part : section.parts) {
                boolean free = true;
                for (Slot slot : part.slots()) {
                    if (locked(slot)) {
                        free = false;
                    } else if (slot != Slot.FRAME) { // who you are is not for dice
                        to.set(slot, from.get(slot)).setMirrored(slot, from.mirrored(slot));
                    }
                }
                if (free) {
                    for (PlayerLook.Dial dial : part.dials()) {
                        to.setDial(dial, from.dial(dial));
                    }
                    for (Tone tone : part.tones()) {
                        to.setColor(tone, from.color(tone));
                    }
                }
            }
        }
        change(to);
    }

    // ------------------------------------------------------------ the server

    /** New rolls or a new mode from the server; the look stays. */
    public void update(CreatorPackets.State state) {
        CreatorPackets.State was = this.state;
        this.state = state;
        if (!state.modeEnum().genetics()) {
            return;
        }
        boolean birth = !was.birth().equals(state.birth()) || was.birthQuality() != state.birthQuality();
        boolean origin = !was.origin().equals(state.origin());
        boolean another = state.rolls().size() > was.rolls().size();
        if (life.quick) {
            wearClan();
            quickPage.fill();
            birthPage.reel.rest(Reel.Cell.sign("birth." + state.birth()), state.run().birthTier());
            childhoodPage.reel.rest(Reel.Cell.sign("origin." + state.origin()), state.run().originTier());
            youPage.rest();
            return;
        }
        if (birth) {
            life.seen.remove("birth");
            birthPage.spin();
        }
        if (origin) {
            life.seen.remove("origin");
            childhoodPage.spin();
        }
        if (another) {
            life.seen.remove("clan");
            youPage.spin();
        } else if (was.chosen() != state.chosen()) {
            youPage.rest();
            wearClan();
        } else if (roll() != null && was.chosen() < was.rolls().size() && was.rolls().get(was.chosen()).talentSet() != roll().talentSet()) {
            youPage.gifts = 0f;
        }
    }

    void send(CreatorPackets.Action.Kind kind, int arg) {
        NoirmNetwork.sendToServer(new CreatorPackets.Action(kind, arg));
    }

    private void begin() {
        quickPage.fill(); // what you left open, fate answers
        List<String> answers = new ArrayList<>();
        state.moments().forEach(m -> answers.add(m.id() + "/" + life.answers.get(m.id())));
        NoirmNetwork.sendToServer(state.modeEnum().genetics()
                ? new CreatorPackets.Finish(draft().copy(), life.name.strip(), answers, life.dream, life.pose.key, dojo.light().key, life.chakra)
                : new CreatorPackets.Finish(draft().copy()));
        ClientCreator.closed();
        if (state.modeEnum().genetics()) {
            begun = true;
            wearClan();
            look(new Parts.View(1f, 0.5f, 14f));
            pose = Pose.STAND;
            strike(Pose.SEALS);
        } else {
            leave();
        }
    }

    /** The server has written your card: it comes flying out of the seals. */
    public void reveal(com.noirm.creator.NinjaCard made) {
        if (!begun) {
            Minecraft.getInstance().setScreen(new NinjaCardScreen(made, true));
            return;
        }
        if (card != null) {
            card.release();
        }
        card = new CardShow(made, true);
        card.onStamp = () -> {
            shake = 7f;
            burst(cardX(), height / 2, 90, 4.4f, 0xF0C868);
        };
    }

    /** Is the ninja card out? */
    boolean showing() {
        return card != null;
    }

    private void cancel() {
        if (!state.held()) {
            send(CreatorPackets.Action.Kind.CANCEL, 0);
            ClientCreator.closed();
            leave();
        }
    }

    public void closeFromServer() {
        if (!begun) {
            leave();
        }
    }

    private void leave() {
        if (begun && !leaving) {
            if (!FirstSight.begin()) {
                Waking.begin();
            }
        }
        leaving = true;
    }

    // ------------------------------------------------------------ the window

    @Override
    protected void init() {
        // our own scale: about 640 x 360 whatever the monitor and the player's setting
        Window window = Minecraft.getInstance().getWindow();
        double fit = Math.min(window.getWidth() / 600.0, window.getHeight() / 338.0);
        double scale = fit >= 2 ? Math.floor(fit) : Math.max(1, fit);
        if (window.getGuiScale() != scale) {
            window.setGuiScale(scale);
        }
        ownScale = scale;
        width = window.getGuiScaledWidth();
        height = window.getGuiScaledHeight();
        stands = standsAt();
    }

    @Override
    public void removed() {
        Minecraft mc = Minecraft.getInstance();
        mc.getWindow().setGuiScale(mc.getWindow().calculateScale(mc.options.guiScale().get(), mc.isEnforceUnicode()));
        LookPictures.clear();
        if (card != null) {
            card.release();
            card = null;
        }
        ClientCreator.tryOn(null);
        lookPage.leave();
        if (mc.player != null) {
            HumanoidAnimator.forgetPlayer(mc.player.getId());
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

    @Override
    public void tick() {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        String part = !begun && step == Step.LOOK && !life.quick && pose == Pose.STAND ? lookPage.part().key() : "";
        boolean runs = pose == Pose.RUN || part.equals("run");
        HumanoidAnimator.show(player.getId(), runs ? "run" : part.equals("stance") ? "stance" : "");
        if (runs) {
            player.walkAnimation.update(1f, 1f);
        }
        if (poseTicks > 0 && --poseTicks == 0) {
            pose = Pose.STAND;
        }
    }

    private void strike(Pose to) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        pose = to == pose ? Pose.STAND : to;
        String move = switch (pose) {
            case PUNCH -> "counter_strike";
            case SEALS -> "cast_seals";
            case JUTSU -> "cast_release";
            default -> null;
        };
        if (move == null) {
            HumanoidAnimator.forgetPlayer(player.getId());
            poseTicks = 0;
        } else {
            poseTicks = pose == Pose.SEALS ? 40 : 24;
            HumanoidAnimator.playOnPlayer(player.getId(), Noirm.id(move), poseTicks, player.level().getGameTime());
        }
    }

    // ------------------------------------------------------------ drawing

    private int pageX() {
        return width - pageW() - 8;
    }

    private int pageW() {
        return Mth.clamp(Math.round(width * 0.39f), 236, 270);
    }

    private int trayY() {
        return height - 32;
    }

    /** Where you stand: left of the page, then in the middle of the room, then beside your card. */
    private int middle() {
        return Math.round(stands);
    }

    private float standsAt() {
        return card != null ? width * 0.27f : begun ? width * 0.5f : (68 + pageX()) / 2f;
    }

    private int cardX() {
        return Math.round(width * 0.63f);
    }

    private int floor() {
        return trayY() - 20;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        float dt = last == 0 ? 0f : Math.min(100f, now - last) / 16.667f;
        last = now;
        fade = Mth.clamp(fade + (leaving ? -dt : dt) / 16f, 0f, 1f);
        if (leaving && fade <= 0f) {
            Minecraft.getInstance().setScreen(null);
            return;
        }
        float ease = Math.min(1f, 0.13f * dt);
        zoom += (zoomTo - zoom) * ease;
        at += (view.at() - at) * ease;
        if (!turning) {
            yaw += Mth.wrapDegrees(yawTo - yaw) * ease;
        }
        pad.begin(g, font, mouseX, mouseY, dt);
        if (begun) {
            gone = Math.min(1f, gone + dt / 26f);
            waited += dt;
            if (card == null && waited > 60 * 8 && !leaving) { // the server never answered: into the world all the same
                leave();
            }
        }
        stands += (standsAt() - stands) * Math.min(1f, 0.07f * dt);

        int cx = middle();
        int floor = floor();
        float near = Mth.clamp((zoom - 1f) / 2.3f, 0f, 1f);
        g.pose().pushPose();
        if (shake > 0.05f) {
            g.pose().translate((random.nextFloat() - 0.5f) * shake, (random.nextFloat() - 0.5f) * shake, 0);
            shake *= (float) Math.pow(0.88, dt);
        }
        dojo.draw(g, width, height, cx, floor, Mth.sin(yaw * Mth.DEG_TO_RAD), near, clanShown, dt);
        dojo.air(g, cx, floor, Dojo.scale(width, height, cx), dt, false);
        String chakra = card == null && !begun && page() == youPage ? youPage.chakra() : null;
        CreatorPackets.RollView blood = roll();
        wisps.live(chakra, blood == null || blood.blood() == null ? 0 : blood.blood().chakraColor(), dt);
        wisps.draw(g, cx, floor, floor * 0.36f * zoom, false);
        person(g, cx, floor, partialTick);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        wisps.draw(g, cx, floor, floor * 0.36f * zoom, true);
        dojo.air(g, cx, floor, Dojo.scale(width, height, cx), dt, true);

        if (card != null) {
            shown(g, mouseX, mouseY, dt);
        }
        if (gone >= 1f) {
            sparks(g, dt);
            g.pose().popPose();
            veil(g);
            pad.tips();
            return;
        }
        g.flush();
        g.fill(0, 0, width, 34, 0xD0100908);
        g.fillGradient(0, 34, width, 66, 0xD0100908, 0x00100908);

        // the page and what lies around it come in from the side
        float in = 1f - (1f - fade) * (1f - fade);
        float off = gone * gone * (3f - 2f * gone);
        g.pose().pushPose();
        g.pose().translate((1f - in) * 40 + off * (pageW() + 20), 0, 0);
        int px = pageX();
        int py = 8;
        int ph = trayY() - 14;
        Desk.nine(g, "page", px, py, pageW(), ph, 20, 1f);
        if (!clanShown.isEmpty()) {
            Crests.draw(g, clanShown, px + pageW() - 96, py + ph - 96, 84, 0x12401C08);
        }
        FatePage page = page();
        if (page == null) {
            lookPage.draw(pad, px, py, pageW(), ph);
        } else {
            ClientCreator.tryOn(null);
            page.draw(pad, px + 12, py, pageW() - 24, ph);
        }
        g.pose().popPose();
        g.pose().pushPose();
        g.pose().translate((in - 1f) * 40 - off * 90, 0, 0);
        if (page == null) {
            lookPage.rack(pad, 6, 50, floor - 34);
        } else if (!life.quick) {
            strip.draw(pad, 7, 50, floor - 36);
        }
        g.pose().popPose();
        g.pose().pushPose();
        g.pose().translate(0, -off * 60, 0);
        steps(g);
        g.pose().translate(0, off * 110, 0);
        tray(g);
        saying(g, dt);
        g.pose().popPose();
        sparks(g, dt);
        g.pose().popPose();
        veil(g);
        pad.tips();
    }

    private void veil(GuiGraphics g) {
        if (fade < 1f) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 500);
            g.fill(0, 0, width, height, Desk.alpha(0x0C0706, 1f - fade));
            g.pose().popPose();
        }
    }

    /** Your card, and what you can do with it before the world begins. */
    private void shown(GuiGraphics g, int mx, int my, float dt) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 350);
        g.fillGradient(0, 0, width, height, 0x50100806, 0xA0100806);
        int cy = (height - 28) / 2;
        float in = Mth.clamp(waited / 40f, 0f, 1f);
        Reel.rays(g, cardX(), cy, Math.round(520 * in), waited * 0.12f, Desk.alpha(0xF0C868, card.landed() ? 0.5f : 0.3f));
        card.draw(g, cardX(), cy, Math.min(1.25f, (height - 42f) / CardPainter.H), mx, my, dt / 3f, 1f);
        if (card.landed() && !leaving) {
            NinjaCardScreen.buttons(pad, card, width / 2, height - 24, Component.translatable("card.noirm.begin"), "next", this::leave);
        }
        g.pose().popPose();
    }

    private void sparks(GuiGraphics g, float dt) {
        if (sparks.isEmpty()) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        for (float[] s : sparks) {
            s[0] += s[2] * dt;
            s[1] += s[3] * dt;
            s[2] *= (float) Math.pow(0.95, dt);
            s[3] = s[3] * (float) Math.pow(0.95, dt) + 0.05f * dt;
            s[4] -= dt;
            int size = (int) s[5];
            g.fill((int) s[0], (int) s[1], (int) s[0] + size, (int) s[1] + size, Desk.alpha((int) s[6], Math.min(1f, s[4] / 14f)));
        }
        sparks.removeIf(s -> s[4] <= 0f);
        g.pose().popPose();
    }

    /** The six seals on a stroke of ink. */
    private void steps(GuiGraphics g) {
        Step[] all = state.modeEnum().genetics() ? Step.values() : new Step[] {Step.LOOK};
        int room = pageX() - 76;
        int gap = Math.min(54, room / all.length);
        int x = middle() - gap * (all.length - 1) / 2;
        if (all.length > 1) {
            Desk.draw(g, "brush", x - 16, 13, gap * (all.length - 1) + 32, 10, 0xD06A4A30);
        }
        for (int i = 0; i < all.length; i++) {
            Step s = all[i];
            int sx = x + i * gap;
            boolean on = s == step && !life.quick;
            float a = pad.glow("step" + i, on || pad.over(sx - 13, 4, 26, 34));
            int px = Math.round(22 + 4 * a);
            Desk.draw(g, "seal_on", sx - px / 2, 18 - px / 2, px, px, on ? Desk.RED : Desk.alpha(0x1A1210, 0.75f + 0.25f * a));
            Desk.draw(g, "seal", sx - px / 2, 18 - px / 2, px, px, on ? 0xFFFFD9A8 : Theme.mix(0xFF9C8059, Desk.BONE, a));
            Signs.draw(g, "step." + s.key, sx - 7, 11, 14, on ? 0xFFFFF2DC : Theme.mix(0xFF8A7A66, Desk.BONE, a));
            Desk.centred(g, font, Component.translatable("creator.noirm.step." + s.key).getString(), sx, 33, Theme.mix(Desk.BONE_DIM, 0xFFFFF4DC, on ? 1f : a), true);
            pad.area(sx - 13, 4, 26, 38, () -> go(s));
        }
    }

    // ---- the tray

    private void tray(GuiGraphics g) {
        int y = trayY();
        Desk.nine(g, "tray", 4, y, width - 8, 28, 10, 1f);
        int x = 13;
        boolean look = page() == null || life.quick;
        if (look) {
            x = tool("undo", !undone.isEmpty(), false, x, this::undo) + 1;
            x = tool("redo", !redone.isEmpty(), false, x, this::redo) + 7;
            x = tool("dice", true, false, x, () -> randomise(hairOnly() ? Parts.Section.HAIR : null)) + 7;
        }
        x = tool(dojo.light().icon, true, false, x, () -> {
            dojo.next();
            life.light = dojo.light();
        }) + 1;
        x = tool(CreatorMusic.on() ? "note" : "music_off", true, false, x, CreatorMusic::toggle) + 7;
        for (Pose p : Pose.values()) {
            x = tool(p.key, true, pose == p, x, () -> strike(p)) + 1;
        }
        x += 6;
        if (look) {
            pad.button("tool_shirt", "shirt", null, x, trayY() + 5, 20, 18, clothes, true, () -> clothes = !clothes,
                    Component.translatable(wardrobe() == null ? "creator.noirm.tool.shirt_own" : "creator.noirm.tool.shirt"));
            x += 21;
            if (!hairOnly()) {
                x = tool("code", true, false, x + 6, this::copyCode) + 1;
                pad.button("tool_paste", "paste", null, x, trayY() + 5, 20, 18, false, true, this::pasteCode, Component.translatable("creator.noirm.tool.paste"));
            }
        }
        // on and back
        boolean genetics = state.modeEnum().genetics();
        boolean last = life.quick || step == Step.DREAM;
        Component go = Component.translatable(hairOnly() ? "creator.noirm.hair.cut" : !genetics ? "creator.noirm.confirm.save" : last ? "creator.noirm.confirm" : "creator.noirm.next");
        pad.button("go", last || !genetics ? "tick" : "next", go, width - 98, y + 5, 86, 18, true, true, this::onward);
        if (genetics && (life.quick || step != Step.WORLD)) {
            pad.button("back", "back", null, width - 120, y + 5, 20, 18, false, true, this::backward, Component.translatable("creator.noirm.back"));
        }
        if (!state.held()) {
            pad.button("cancel", null, Component.translatable("creator.noirm.cancel"), width - 180, y + 5, 56, 18, false, true, this::cancel);
        }
    }

    private int tool(String icon, boolean on, boolean lit, int x, Runnable click) {
        pad.button("tool_" + icon, icon, null, x, trayY() + 5, 20, 18, lit, on, click, Component.translatable("creator.noirm.tool." + icon));
        return x + 20;
    }

    private void copyCode() {
        Minecraft.getInstance().keyboardHandler.setClipboard(LookCode.of(draft()));
        say("creator.noirm.code.copied");
    }

    private void pasteCode() {
        PlayerLook look = LookCode.read(Minecraft.getInstance().keyboardHandler.getClipboard());
        if (look == null) {
            say("creator.noirm.code.bad");
            return;
        }
        remember();
        change(look);
        say("creator.noirm.code.pasted");
    }

    /** A line above the tray, for a moment. */
    private void say(String key) {
        said = Component.translatable(key);
        saidFor = 200f;
    }

    private void saying(GuiGraphics g, float dt) {
        if (saidFor <= 0f) {
            return;
        }
        saidFor -= dt;
        float a = Mth.clamp(saidFor / 20f, 0.05f, 1f);
        int w = font.width(said) + 20;
        int x = middle() - w / 2;
        g.fill(x, trayY() - 18, x + w, trayY() - 4, Desk.alpha(0x140C0A, 0.75f * a));
        Desk.centred(g, font, said.getString(), middle(), trayY() - 15, Desk.alpha(Desk.BONE, a), true);
    }

    /** What you wear on the screen when the shirt is lit: what you will start with, or what you have on. */
    private List<ItemStack> wardrobe() {
        return state.modeEnum().genetics() ? wardrobe(draft()) : null;
    }

    private final java.util.Map<String, List<ItemStack>> wardrobes = new java.util.HashMap<>();

    /** What somebody who looks like this starts in. */
    List<ItemStack> wardrobe(PlayerLook look) {
        CreatorPackets.RollView roll = roll();
        String clan = roll != null && told("clan") ? roll.clanId() : "";
        return wardrobes.computeIfAbsent(look.id(PlayerLook.Slot.OUTFIT) + "/" + look.id(PlayerLook.Slot.NECKLACE) + "/" + clan + state.clothes(),
                k -> com.noirm.gear.StartingClothes.worn(com.noirm.gear.StartingClothes.outfit(clan, state.clothes(), look)));
    }

    boolean dressing() {
        return state.modeEnum().genetics();
    }

    /** The clothes the figure has on now: none while the shirt is off. */
    List<ItemStack> worn() {
        var start = clothes ? wardrobe() : null;
        return start == null ? List.of() : start;
    }

    String chakra() {
        return life.chakra;
    }

    void chakra(String texture) {
        life.chakra = texture;
        CreatorSounds.brush();
    }

    // ---- you

    void look(Parts.View to) {
        view = to;
        zoomTo = to.zoom();
        yawTo = to.yaw();
    }

    private void person(GuiGraphics g, int cx, int floor, float partial) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        PlayerLook look = ClientCreator.shown();
        grown += ((page() == childhoodPage ? childhoodPage.grown() : 1f) - grown) * Math.min(1f, 0.07f * pad.dt);
        float tall = 1.85f * look.height(); // blocks, hair not counted
        float unit = floor * 0.36f; // GUI pixels to a block at zoom 1
        float scale = unit * zoom * grown;
        // at zoom 1 the soles are on the floor; closer, the part being changed comes to the middle
        float centre = floor * 0.56f;
        float k = Mth.clamp((zoom - 1f) / 0.8f, 0f, 1f);
        k = k * k * (3f - 2f * k);
        float feet = Mth.lerp(k, floor, centre + at * tall * scale);
        float shadow = 46 * zoom * grown;
        if (feet < floor + 40) {
            Desk.draw(g, "ground", Math.round(cx - shadow), Math.round(feet - shadow * 0.15f), Math.round(shadow * 2), Math.round(shadow * 0.3f), Desk.alpha(0x1A0A06, 0.55f));
        }
        // the head follows the mouse a little
        float wantX = Mth.clamp((pad.mx - cx) / (float) width * 60f, -26f, 26f);
        float wantY = Mth.clamp((pad.my - floor * 0.3f) / (float) height * 34f, -12f, 14f);
        boolean still = pose != Pose.STAND || turning;
        float ease = Math.min(1f, 0.08f * pad.dt);
        lookX += ((still ? 0f : wantX) - lookX) * ease;
        lookY += ((still ? 0f : wantY) - lookY) * ease;

        int light = dojo.onYou();
        RenderSystem.setShaderColor((light >> 16 & 255) / 255f, (light >> 8 & 255) / 255f, (light & 255) / 255f, 1f);
        g.pose().pushPose();
        g.pose().translate(0, 0, 80);
        draw(g, cx, feet, scale, player);
        g.pose().popPose();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /** As the inventory draws you, but turned by our own angle. */
    private void draw(GuiGraphics g, int x, float y, float scale, Player player) {
        Quaternionf up = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camera = new Quaternionf().rotateX(-4f * Mth.DEG_TO_RAD);
        up.mul(camera);
        float[] kept = {player.yBodyRot, player.yBodyRotO, player.getYRot(), player.yRotO, player.getXRot(), player.xRotO, player.yHeadRotO, player.yHeadRot};
        float facing = 180f + yaw;
        player.yBodyRot = facing;
        player.yBodyRotO = facing;
        float head = facing - (Math.abs(Mth.wrapDegrees(yaw)) < 100 ? lookX : 0f);
        player.setYRot(head);
        player.yRotO = head;
        player.setXRot(lookY);
        player.xRotO = lookY;
        player.yHeadRot = head;
        player.yHeadRotO = head;
        // no armour, nothing in your hands (only for this picture: the lists are put back below)
        var bag = player.getInventory();
        List<ItemStack> armour = new ArrayList<>(bag.armor);
        ItemStack held = bag.items.get(bag.selected);
        ItemStack other = bag.offhand.get(0);
        boolean trying = !begun && step == Step.LOOK && !life.quick && Parts.dresses(lookPage.part());
        var start = begun && card != null ? null : !clothes && !begun && !trying ? List.<ItemStack>of() : wardrobe();
        if (start != null) {
            for (int i = 0; i < 4; i++) {
                bag.armor.set(i, ItemStack.EMPTY);
            }
            com.noirm.client.wear.WornBy.dress(player, start);
        }
        bag.items.set(bag.selected, ItemStack.EMPTY);
        bag.offhand.set(0, ItemStack.EMPTY);
        com.noirm.client.wear.WornBy.unarmed = player;
        try {
            g.pose().pushPose();
            g.pose().translate(x, y, 50);
            g.pose().mulPoseMatrix(new Matrix4f().scaling(scale, scale, -scale));
            g.pose().mulPose(up);
            LookPictures.light();
            EntityRenderDispatcher painter = Minecraft.getInstance().getEntityRenderDispatcher();
            painter.overrideCameraOrientation(camera.conjugate(new Quaternionf()));
            painter.setRenderShadow(false);
            RenderSystem.runAsFancy(() -> painter.render(player, 0, 0, 0, 0f, 1f, g.pose(), g.bufferSource(), LightTexture.FULL_BRIGHT));
            g.flush();
            painter.setRenderShadow(true);
            g.pose().popPose();
            Lighting.setupFor3DItems();
        } finally {
            for (int i = 0; i < 4; i++) {
                bag.armor.set(i, armour.get(i));
            }
            if (start != null) {
                com.noirm.client.wear.WornBy.forget(player);
            }
            bag.items.set(bag.selected, held);
            bag.offhand.set(0, other);
            com.noirm.client.wear.WornBy.unarmed = null;
            player.yBodyRot = kept[0];
            player.yBodyRotO = kept[1];
            player.setYRot(kept[2]);
            player.yRotO = kept[3];
            player.setXRot(kept[4]);
            player.xRotO = kept[5];
            player.yHeadRotO = kept[6];
            player.yHeadRot = kept[7];
        }
    }

    // ------------------------------------------------------------ the mouse and the keys

    private boolean onYou(double x, double y) {
        return x > 68 && x < pageX() && y > 44 && y < trayY();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (leaving) {
            return true;
        }
        if (begun) {
            if (card != null && gone >= 1f && !pad.click(x, y)) {
                if (!card.landed()) {
                    card.hurry();
                } else if (card.over(x, y)) {
                    card.flip();
                }
            }
            return true;
        }
        if (button == 0 && pad.click(x, y)) {
            return true;
        }
        if (onYou(x, y)) {
            turning = true;
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (begun || pad.drag(x)) {
            return true;
        }
        if (turning) {
            yaw = Mth.wrapDegrees(yaw - (float) dx * 1.6f);
            yawTo = yaw;
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        pad.release();
        turning = false;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        if (begun) {
            return true;
        }
        if (onYou(x, y)) {
            zoomTo = Mth.clamp(zoomTo + (float) delta * 0.3f, 0.8f, 4.2f);
            return true;
        }
        if (x >= pageX()) {
            return page() == null ? lookPage.scrolled(delta) : page().scrolled(delta);
        }
        if (x < 68 && page() == null) {
            lookPage.next(delta > 0 ? -1 : 1);
            UiSounds.click();
            return true;
        }
        return super.mouseScrolled(x, y, delta);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (begun) {
            if (card != null && !leaving) {
                switch (key) {
                    case GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> leave();
                    case GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_F -> card.flip();
                    default -> { }
                }
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (state.held()) {
                Minecraft.getInstance().pauseGame(false); // a newcomer can leave the game, not the creator
            } else {
                cancel();
            }
            return true;
        }
        if (page() != null && page().key(key)) {
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (state.modeEnum().genetics() && !life.quick && step != Step.DREAM) { // never begins by accident
                onward();
            }
            return true;
        }
        if (hasControlDown() && key == GLFW.GLFW_KEY_Z) {
            if (hasShiftDown()) {
                redo();
            } else {
                undo();
            }
            return true;
        }
        if (hasControlDown() && key == GLFW.GLFW_KEY_Y) {
            redo();
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
            yawTo = Mth.wrapDegrees(yawTo + (key == GLFW.GLFW_KEY_LEFT ? -30f : 30f));
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB && page() == null) {
            lookPage.next(hasShiftDown() ? -1 : 1);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (begun) {
            return true;
        }
        if (page() != null && page().typed(c)) {
            return true;
        }
        if (c == ' ') {
            stopScrolls();
        }
        return super.charTyped(c, modifiers);
    }

    @Override
    public void onClose() {
        if (!leaving) {
            cancel();
        }
    }
}
