package com.noirm.client;

import com.noirm.client.eyes.AwakeningScene;
import com.noirm.client.eyes.ClientGaze;
import com.noirm.client.eyes.EyeMarks;
import com.noirm.client.rinnegan.RinneOpening;
import com.noirm.creator.FacePaint.Kind;
import com.noirm.entity.SparringNinja;
import com.noirm.rinnegan.Rinnegan;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

/**
 * Which special eyes somebody shows right now.
 *
 * @param stage    the Sharingan's tomoe, 0 when it's off
 * @param mangekyo the Mangekyō look (or the Rinnegan's), 0 for none
 * @param rings    0 none, 1 their left eye, 2 both
 * @param calm     a ninja who isn't fighting: eyes at rest, nothing glows
 */
public record EyesNow(int stage, boolean byakugan, int mangekyo, int rings, boolean calm, boolean held) {

    static EyesNow of(LivingEntity entity) {
        int id = entity.getId();
        SparringNinja ninja = entity instanceof SparringNinja n ? n : null;
        boolean me = entity == Minecraft.getInstance().player;
        if (me && ClientCreator.worn() != null) { // making yourself: your own eyes
            return new EyesNow(0, false, 0, 0, false, false);
        }
        boolean calm = ninja != null && !EyeMarks.awake(ninja);
        int held = ClientGaze.heldStage(id); // a held mind shows its holder's eyes
        int stage = held > 0 ? held : calm ? 0 : ninja != null ? ninja.activeSharinganStage() : ClientPowers.eyeStage(id);
        boolean byakugan = held == 0 && (ninja != null ? ninja.byakuganActive() : ClientPowers.byakugan(id));
        int look = held > 0 ? 0 : ninja != null ? ninja.mangekyoLook() : ClientPowers.mangekyoLook(id);
        int mangekyo = stage > 0 || byakugan || Rinnegan.rings(look) > 0 ? look : 0;
        if (me && AwakeningScene.turning()) {
            stage = Math.max(1, Math.min(3, AwakeningScene.shows()));
            byakugan = ClientPowers.localFused();
            mangekyo = 0;
        }
        int rings = me && RinneOpening.ringsOnFace() ? 2 : Rinnegan.rings(mangekyo);
        return new EyesNow(stage, byakugan, mangekyo, rings, calm, held > 0);
    }

    /** Whether {@code who}'s eyes are open: they see more than the wall in front of them. */
    public static boolean open(LivingEntity who) {
        return of(who).any();
    }

    boolean any() {
        return stage > 0 || byakugan || rings > 0;
    }

    /** A child of both clans: white eyes, the tomoe in them. */
    boolean fused() {
        return stage > 0 && byakugan;
    }

    /** What an eye is painted as. right: their own right one. */
    Kind kind(boolean right, boolean sage) {
        if (rings == 2) {
            return Kind.RINGS;
        }
        if (rings == 1 && !right) {
            return Kind.RINGS_TOMOE;
        }
        if (byakugan) {
            return Kind.WHITE_EYE;
        }
        if (stage > 0) {
            return mangekyo != 0 ? Kind.MANGEKYO : stage == 1 ? Kind.TOMOE_1 : stage == 2 ? Kind.TOMOE_2 : Kind.TOMOE_3;
        }
        return sage ? Kind.SAGE : Kind.OWN;
    }
}
