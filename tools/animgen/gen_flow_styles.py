#!/usr/bin/env python3
"""The combat redesign's flow styles (docs/COMBAT_DESIGN.md "Flow styles"): styles built on positions, each
with a stance and a small deck of moves on the three attack buttons (left click, right click, Sneak + left
click) and a finisher that the string's last press throws. Writes, for each style:

  * data/noirm/combat/moves/<style>/*.json   (timing, hit, and the "flow" block: from / to / weight)
  * data/noirm/combat/styles/<style>.json    (openers, stances, counter, identity, learning, and "flow")
  * assets/noirm/player_animation/*.json     (a stance per position and every move)

Styles here: Untrained (the starter style, two positions), Garou (four positions, Hunger, Monster Mode) and
Water Stream (four positions, Flow, the Redirect). Suiryu's Void Fist, Silent Killing and Strong Fist follow, in that
order (Santi's T3).

Run from the repo root, then check:

    python3 tools/animgen/gen_flow_styles.py && python3 tools/animgen/check_moves.py

The rules every move follows (N3, N28), so the styles read like an anime fight:
  * damage follows weight: a jab is the base, a break is x1.5, a finisher x2;
  * jabs wind up in 3-5 ticks; breaks and finishers in 8-14, and HOLD their wind-up pose for 2 ticks
    (antic_hold) so the other fighter, and the camera, can read what's coming;
  * recoveries are about 20% shorter than the old styles', so strings keep moving.
check_moves.py checks the holds and that every deck, finisher and position exists.
All numbers are here (and so in the JSON): tune them here and re-run. Poses are our own (motion.py).
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from motion import P, full, hands_at, mix, reach_for, stance_set  # noqa: E402
from stylekit import (H, N, Style, ROOT, punch, sgn, other, double_palm, hook, uppercut, elbow, shoulder, knee,  # noqa: E402
                      front_kick, roundhouse, low_sweep, spin_strike, leap_strike, grab)

ANTIC_HOLD = 2.0     # N28: ticks a break or finisher holds its wind-up pose
OVERSHOOT = 1.12     # a break or finisher carries through 12% past the strike pose the tick after its hold
MIMIC_BLEND_IN = 3.0  # ticks Mimic's moves blend in over (its stance copies whoever he fights, so the start pose varies)
WEIGHT_DAMAGE = {"jab": 1.0, "break": 1.5, "finisher": 2.0}


class FlowStyle(Style):
    """A Style with positions: every move names where it starts and where it leaves you."""

    def __init__(self, key, base, period, breathe, base_damage, poses=None, mode=None, **kw):
        """`poses`: position id -> its stance pose, so every move ends in the stance of the position it leaves you in
        (no pop when the stance loop takes over). `mode`: (name, pose, period, breathe) of the mode's own stance
        (Garou's Monster Mode), shared by every position while the mode is on."""
        super().__init__(key, base, period, breathe, ("air",), **kw)
        self.base_damage = base_damage
        self.positions = []      # (id, pose, period, breathe, deck, finisher, mode_deck, mode_finisher)
        self.poses = poses or {}
        self.mode = mode

    def move(self, name, timing, hit, *args, **kw):
        """A move, as Style.move, with its follow-through pulled inside the chain window (see follow_by_cancel)."""
        result = super().move(name, timing, hit, *args, **kw)
        w, a, r, c = timing
        if self.anims and name not in HELD_POSES:
            follow_by_cancel(self.anims[-1], w, a, c)
        return result

    def fmove(self, name, weight, frm, to, timing, hit, poses=None, anim=None, start=None, sink=True, mode=False,
              palms=1, pull=0.0, last_gather=0, **kw):
        """A flow move. `hit` is H(...) without the damage: the damage comes from the weight (N3). It ends in the
        stance of its `to` position (or its own, or the mode's stance for a `mode` move). `palms`: how many times it
        hits in its active frames (each palm is a full hit, so `dmg` is per palm); `pull`: blocks a clean hit drags
        the target in; `last_gather`: ticks the last palm waits past its even beat (all go in the move's flow block,
        combat.MoveFlow; palm_flurry must be given the same gather so its keys land on the game's beats)."""
        end = self.mode[1] if mode and self.mode else self.poses.get(to or frm)
        if anim is not None and end is not None:
            anim = ending(anim, end)
        elif end is not None:
            kw["end"] = end
        hit = dict(hit)
        hit["damage"] = round(self.base_damage * WEIGHT_DAMAGE[weight] * hit.pop("dmg", 1.0), 2)
        flow = {"from": frm, "weight": weight}
        if to and to != frm:
            flow["to"] = to
        if palms > 1:
            flow["palms"] = palms
        if pull:
            flow["pull"] = pull
        if last_gather:
            flow["last_gather"] = last_gather
        hold = ANTIC_HOLD if weight != "jab" else 0.0
        custom = anim is not None
        if custom and hold:
            anim = held(anim, hold)
        path = self.move(name, timing, hit, poses=poses, anim=anim, start=start, antic_hold=hold, flow=flow, weight=sink, **kw)
        made = self.anims[-1]
        if not custom and weight != "jab":
            overshoot(made)
            if name not in HELD_POSES:
                follow_by_cancel(made, timing[0], timing[1], timing[3])  # the overshoot's key too
        if frm == "mimic" and not mode:
            made.blend_in = MIMIC_BLEND_IN
        return path

    def position(self, pid, pose, deck, finisher, mode_deck=None, mode_finisher=None, period=None, breathe=None):
        self.positions.append((pid, pose, period or self.period, breathe or self.breathe, deck, finisher, mode_deck, mode_finisher))

    def stance_anims(self, stance_set_fn):
        """A position's `breathe` is a dict (a two-key sway, motion._loop) or a function (name, pose, period) -> Anim
        that builds its own idle loop (Water Stream's circling hands)."""
        out = stance_set_fn(self.key, self.base, self.period, self.breathe, self.kinds, self.lead)
        for pid, pose, period, breathe, *_ in self.positions:
            name = "%s_%s" % (self.key, pid)
            if callable(breathe):
                out.append(breathe("stance_" + name, pose, period))
            else:
                out += stance_set_fn(name, pose, period, breathe, (), self.lead)
        if self.mode:
            mname, mpose, mperiod, mbreathe = self.mode
            out += stance_set_fn("%s_%s" % (self.key, mname), mpose, mperiod, mbreathe, (), self.lead)
        return out

    def flow_block(self, string_length, beats, trail, resource="", untrained=False):
        def path(m):
            return N(m if "/" in m else "%s/%s" % (self.key, m))
        positions = []
        for pid, _pose, _p, _b, deck, finisher, mode_deck, mode_finisher in self.positions:
            p = {"id": pid, "stance": N("stance_%s_%s" % (self.key, pid)),
                 "deck": {k: path(v) for k, v in deck.items()}, "finisher": path(finisher)}
            if mode_deck:
                mode_stance = "stance_%s_%s" % (self.key, self.mode[0] if self.mode else pid)
                p["mode"] = {"stance": N(mode_stance),
                             "deck": {k: path(v) for k, v in mode_deck.items()}, "finisher": path(mode_finisher or finisher)}
            positions.append(p)
        f = {"positions": positions, "string_length": string_length, "trail": trail}
        if beats:
            f["beats"] = N(beats)
        if resource:
            f["resource"] = resource
        if untrained:
            f["untrained"] = True
        return {"flow": f}


# Moves whose recovery is a held pose rather than a follow-through (Stone in the Stream's laid palm stays in the line
# of attack), so they keep their own timing past the chain cut. check_moves.py exempts the same names (HELD_POSES).
HELD_POSES = {"stone_in_stream"}


def follow_by_cancel(anim, w, a, c):
    """A chained move cuts this one `c` ticks into its recovery (timing cancel_after), so a follow-through posed later
    than that (the palm's circle closing, the redirect flowing back) is never seen in a string. When the last pose
    before the final key falls past the cut, the recovery keys are spread over the whole window up to the cut: the
    follow-through lands exactly on the cut (cancel_after ticks after the release, so two for a quick jab) and
    the keys before it keep their spacing; the move's own length and its last key (the stance) stay where they were.
    Idempotent, so it is safe to run again after `overshoot` adds its key.
    check_moves.py fails any flow-style move whose follow-through lands after its cut, or less than
    MIN_FOLLOW_TICKS (a tick and a half) after the strike is released."""
    start = float(w + a)
    cut = start + c
    inner = [k for k in anim.keys if start < k[0] < anim.ticks - 1e-6]
    if c <= 0 or not inner or max(k[0] for k in inner) <= cut + 1e-6:
        return
    last = max(k[0] for k in inner)
    scale = (cut - start) / (last - start)
    anim.keys = [(round(start + (k[0] - start) * scale, 3), k[1], k[2], k[3]) if start < k[0] < anim.ticks - 1e-6 else k
                 for k in anim.keys]


def ending(build, end):
    """Wraps a custom animation builder (a leap, a spin) so its last key is `end` (the next position's stance),
    keeping the body's own turn so a spin doesn't unwind."""
    def wrapped(name, t):
        anim = build(name, t)
        tick, last, ease, hold = anim.keys[-1]
        pose = full(end, last)
        turn = last.bones.get("body", {}).get("rot")
        if turn is not None:
            pose.bones.setdefault("body", {})["rot"] = turn
        anim.keys[-1] = (tick, pose, ease, hold)
        return anim
    return wrapped


def held(build, hold):
    """Wraps a custom animation builder (a leap, a spin) so its wind-up key holds `hold` ticks (N28): the
    last key before the strike moves early enough that the hold ends a tick before the hit."""
    def wrapped(name, t):
        anim = build(name, t)
        w = float(t[0])
        before = [n for n, k in enumerate(anim.keys) if 0 < k[0] < w]
        if before:
            n = before[-1]
            tick, pose, ease, _ = anim.keys[n]
            anim.keys[n] = (max(0.6, min(tick, w - hold - 1.0)), pose, ease, float(hold))
        return anim
    return wrapped


def overshoot(anim):
    """Follow-through (N28): a key the tick after the strike's hold that carries the blow on past its strike pose
    (OVERSHOOT of the way from the wind-up to the strike), so a heavy blow doesn't stop dead on contact. Only where
    the recovery leaves room for it."""
    keys = sorted(anim.keys, key=lambda k: k[0])
    hit = next((n for n, k in enumerate(keys) if k[0] == anim.strike), None)
    if hit is None or hit == 0:
        return
    wind, strike = keys[hit - 1][1], keys[hit][1]
    t = anim.strike + anim.strike_hold + 1.0
    nxt = keys[hit + 1][0] if hit + 1 < len(keys) else anim.ticks
    if t < nxt - 0.5:
        anim.key(t, full(mix(wind, strike, OVERSHOOT), strike), "easeOutQuad")


STYLES = []


def legs(front, back):
    fx, fz, fb = front
    bx, bz, bb = back
    return dict(left_leg=(fx, 0, -fz, fb), right_leg=(bx, 0, bz, bb))


# ====================================================================== Untrained (W1)
# Someone who has never been taught: square to the target, hands up but loose, everything thrown with the
# arms. Two positions: Squared up (jab, cross, shove) and Scrappy (wild swings once it gets messy).
# Strings are short (4) and nothing is mastered: it's the style you leave.
SQUARE = P(torso=(6, 6, 0, 4), left_arm=(-84, 14, -10, 118), right_arm=(-78, -18, 10, 124),
           body=dict(pos=(0, -0.8, 0), rot=(0, 0, 0)), **legs((-8, 10, 18), (8, 10, 18)))
SCRAPPY = P(torso=(12, 18, 6, 6), head=(4, 0, -4), left_arm=(-60, 24, -18, 96), right_arm=(-50, -30, 22, 110),
            body=dict(pos=(0, -1.4, 0), rot=(0, 0, 0)), **legs((-14, 14, 26), (12, 12, 24)))
BREATHE = dict(torso=(2, 0, 0, 2), left_arm=(-3, 0, 0, 4), body=dict(pos=(0, -0.4, 0)))

u = FlowStyle("untrained", SQUARE, 46, BREATHE, base_damage=2.5, poses={"squared": SQUARE, "scrappy": SCRAPPY})
STYLES.append(u)
u.fmove("jab", "jab", "squared", "squared", (3, 2, 4, 2), H(0, 8, 2.4, 90, 0.2, 8, 1, 0.25), punch(SQUARE, "left", twist=26, lean=8))
u.fmove("cross", "break", "squared", "scrappy", (9, 2, 6, 3), H(0, 16, 2.5, 90, 0.5, 10, 3, 0.55, lunge=0.3),
        punch(SQUARE, "right", twist=44, lean=18, drive=-4))
u.fmove("shove", "jab", "squared", "squared", (4, 2, 5, 2), H(0, 10, 2.2, 100, 0.9, 8, 2, 0.3, dmg=0.6),
        (SQUARE(left_arm=(-50, 10, -10, 110), right_arm=(-50, -10, 10, 110)).add(body=dict(pos=(0, -0.5, 1))),
         SQUARE(torso=(16, 0, 0, 4), left_arm=(-92, -6, -6, 10), right_arm=(-92, 6, 6, 10)).add(body=dict(pos=(0, -1, -3)))))
u.fmove("haymaker", "finisher", "squared", "squared", (12, 3, 8, 5), H(0, 22, 2.6, 110, 1.0, 14, 4, 0.8, lunge=0.4, ender="splat"),
        hook(SQUARE, "right", twist=60, lean=22))
u.fmove("wild_hook", "jab", "scrappy", "scrappy", (4, 2, 5, 2), H(0, 9, 2.4, 130, 0.3, 8, 2, 0.3), hook(SCRAPPY, "left", twist=46, lean=10),
        start=SCRAPPY)
u.fmove("scrappy_kick", "break", "scrappy", "squared", (10, 2, 7, 4), H(0, 16, 2.8, 90, 0.8, 10, 3, 0.5),
        front_kick(SCRAPPY, "right", height=80, lean=-20), start=SCRAPPY)
u.fmove("headbutt", "jab", "scrappy", "scrappy", (4, 2, 5, 2), H(0, 12, 1.9, 80, 0.3, 9, 2, 0.35),
        (SCRAPPY(torso=(-14, 0, 0, -4), head=(-20, 0, 0)), SCRAPPY(torso=(30, 0, 0, 8), head=(24, 0, 0)).add(body=dict(pos=(0, -1, -2)))),
        start=SCRAPPY)
u.fmove("tackle", "finisher", "scrappy", "squared", (12, 3, 8, 5), H(0, 22, 2.6, 100, 1.2, 14, 4, 0.8, lunge=0.9, knockdown=True, ender="knockdown"),
        shoulder(SCRAPPY, "left", lean=40, drive=-8), start=SCRAPPY)
u.fmove("lunge_jab", "jab", "squared", "squared", (4, 2, 5, 2), H(0, 9, 2.8, 90, 0.3, 8, 2, 0.3, lunge=0.6),
        punch(SQUARE, "left", twist=34, lean=20, drive=-5))
u.fmove("running_swing", "break", "squared", "scrappy", (9, 2, 7, 4), H(0, 16, 2.8, 120, 0.8, 10, 3, 0.5, lunge=0.8),
        hook(SQUARE, "right", twist=56, lean=24))
u.move("push_off", (2, 2, 5, 2), H(2, 12, 2.2, 120, 1.0, 10, 2, 0.4),
       (SQUARE(left_arm=(-60, 10, -10, 110), right_arm=(-60, -10, 10, 110)),
        SQUARE(torso=(10, 0, 0, 4), left_arm=(-90, -4, -6, 10), right_arm=(-90, 4, 6, 10)).add(body=dict(pos=(0, -1, -2)))))
u.position("squared", SQUARE, {"light": "jab", "heavy": "cross", "third": "shove"}, "haymaker")
u.position("scrappy", SCRAPPY, {"light": "wild_hook", "heavy": "scrappy_kick", "third": "headbutt"}, "tackle", period=40)


# ====================================================================== Garou (part3_styles.md 6.3)
# The Hero Hunter's style: no form, all instinct. Hunched, claws out, always reading. Four positions:
#   Prowl    the start: circling low, quick rakes and dirty footwork
#   Mimic    upright, copying: its moves are the ones it learned from you (GarouStyle, 3 slots)
#   Feral    a coiled, low crouch (a brawler's, not a beast's): hooks from the floor, a leaping knee, sweeps
#   Remnant  beaten, swaying, one arm hanging: Garou fights *better* hurt (the break moves land heavier)
# Monster Mode (Hunger 100) swaps every position's deck for bigger, slower, uglier moves (GA3); in the mode a move
# that ends where it starts leaves him in whatever position he is in (FlowSystem.onStart). Awakened has its own stance.
PROWL = P(torso=(22, 12, 0, 10), head=(-16, 0, 0), left_arm=(-62, 22, -20, 70), right_arm=(-38, -22, 18, 92),
          body=dict(pos=(0, -2.6, 0), rot=(0, 0, 0)), **legs((-18, 20, 40), (16, 18, 38)))
MIMIC = P(torso=(6, 14, 0, 4), head=(0, 0, 0), left_arm=(-90, 18, -10, 112), right_arm=(-84, -22, 10, 120),
          body=dict(pos=(0, -1.2, 0), rot=(0, 0, 0)), **legs((-12, 14, 24), (12, 14, 24)))
FERAL = P(torso=(32, 8, 0, 12), head=(-26, 0, 0), left_arm=(-64, 16, -18, 84), right_arm=(-46, -16, 20, 96),
          body=dict(pos=(0, -4.6, -0.4), rot=(0, 0, 0)), **legs((-30, 22, 66), (8, 22, 60)))
REMNANT = P(torso=(14, -16, 14, 6), head=(6, 0, -12), left_arm=(-12, 0, -10, 14), right_arm=(-82, -24, 12, 108),
            body=dict(pos=(0.6, -1.8, 0), rot=(0, 0, 0)), **legs((-10, 14, 26), (14, 12, 22)))
MONSTER = P(torso=(30, 0, 0, 14), head=(-24, 0, 0), left_arm=(-70, 40, -34, 60), right_arm=(-70, -40, 34, 60),
            body=dict(pos=(0, -3.6, 0), rot=(0, 0, 0)), **legs((-22, 26, 50), (18, 26, 48)))


# Awakened (the mode's second stage): upright out of the hunch, head low, one open hand held out, the other loose.
AWAKENED = P(torso=(6, 10, 0, 3), head=(12, 0, 0), left_arm=(-96, 12, -6, 18), right_arm=(-24, -18, 16, 40),
             body=dict(pos=(0, -1.0, 0), rot=(0, 0, 0)), **legs((-10, 14, 18), (10, 12, 16)))
AWAKENED_BREATHE = dict(torso=(3, 0, 0, 2), head=(2, 0, 0), left_arm=(-2, 0, 0, 2), body=dict(pos=(0, -0.4, 0)))


# The Redirect's hand paths in model pixels (x to his left, y down from the neck, z forward is negative), by key: the
# lead (left) hand out wide and high, up over the line, then right across it; the rear (right) hand drawn back from
# the guard to the chamber low beside him and held there, calm, for the drive (five ticks are too few for two loops:
# the hands' circles are the lead hand's and the follow-through's). And the torso (pitch, yaw, roll, waist bend) at each, turning after the lead hand.
REDIRECT_LEAD = {"catch": (7.0, -2.0, -7.0), "over": (2.0, -3.0, -9.5), "deflect": (-5.0, 1.0, -8.0)}
REDIRECT_REAR = {"catch": (-5.0, 7.0, -5.0), "over": (-5.5, 7.0, -5.0), "deflect": (-5.0, 7.0, -6.0)}
REDIRECT_TORSO = {"catch": (3, 30, 0, 2), "over": (5, 26, 0, 3), "deflect": (8, 22, 0, 4)}
# The drive: the rear palm out at his right, where the Redirect carried the attacker (WaterStreamStyle.redirect: their
# left, his right), the hips turned into it, and the lead hand closing its circle low in front.
REDIRECT_DRIVE_TORSO = (22, 0, 0, 9)
REDIRECT_PALM = (-10.0, 6.0, -12.0)
REDIRECT_LEAD_CLOSE = (-1.0, 8.0, -9.0)
# the server carries the attacker out to his right (model -x): the sweep must go that way, and the drive (the palm's
# travel from the chamber, not just where it ends) must head out to his right, at least 25 degrees off straight ahead
_drive = [REDIRECT_PALM[i] - REDIRECT_REAR["deflect"][i] for i in range(3)]
assert REDIRECT_LEAD["deflect"][0] < 0 < REDIRECT_LEAD["catch"][0], \
    "the Redirect's sweep must carry the blow to his right, where WaterStreamStyle.redirect stumbles them"
assert _drive[0] < 0 and _drive[2] < 0 and math.degrees(math.atan2(-_drive[0], -_drive[2])) >= 25, \
    "the Redirect Palm's drive must head out to his right, where the attacker was carried: travel %s" % _drive


def stream_redirect(stance, guard=None):
    """Water Stream Rock Smashing Fist's redirect: the lead hand sweeps the blow aside in a flowing arc, then the rear
    palm drives through on the hit tick, and he flows back into stance. `guard`: the guard it always starts from (every
    Redirect is a parry): the move begins in that pose and takes over from it in half a tick, so the catch and the
    sweep across play as written rather than under the guard's fade."""
    from motion import Anim, hold_for

    def build(name, t):
        w, a, r = t
        total = w + a + r
        h = hold_for(a)
        anim = Anim(name, total, timing=t)
        # the lead hand meets the blow out wide and high to his left (catch), rides up and over the line (over) and
        # carries it right across to his right (deflect), twelve pixels across the centre line, then closes its circle
        # low in front as the palm drives (one arc, not a jump to a block). The rear hand draws back from the guard to
        # the chamber and waits there for the drive, which goes out at his right where the attacker was carried. The
        # waist unwinds in one turn (the guard's side-on 34 down to -15 at the drive), and the head holds the line
        # against it (HumanoidAnimator steadies 0.7 of a torso turn; the key gives the rest back). Each key's arms reach
        # for those places with the whole rig (motion.reach_for), so the path is real.
        keys = {}
        for which, torso in REDIRECT_TORSO.items():
            arms = {}
            for side, places, roll in (("left_arm", REDIRECT_LEAD, -24.0), ("right_arm", REDIRECT_REAR, 16.0)):
                pitch, yaw, bend, miss = reach_for(torso[:3], torso[3], side, places[which], roll=roll)
                assert miss < 1.0, "the Redirect's %s can't reach %s at the %s: %.2f px" % (side, places[which], which, miss)
                arms[side] = (pitch, yaw, roll, bend)
            keys[which] = full(stance(torso=torso, head=(0, -0.3 * torso[1], 0), **arms), stance)
        catch, over, deflect = keys["catch"], keys["over"], keys["deflect"]
        drive = REDIRECT_DRIVE_TORSO
        arms = {}
        for side, place, roll in (("right_arm", REDIRECT_PALM, 6.0), ("left_arm", REDIRECT_LEAD_CLOSE, -20.0)):
            pitch, yaw, bend, miss = reach_for(drive[:3], drive[3], side, place, roll=roll)
            assert miss < 1.0, "the Redirect Palm's %s can't reach %s: %.2f px" % (side, place, miss)
            arms[side] = (pitch, yaw, roll, bend)
        palm = full(stance(torso=drive, head=(0, -0.3 * drive[1], 0), **arms).add(body=dict(pos=(0, -2.2, -2.5))), stance)
        anim.key(0, full(guard if guard is not None else stance, palm))
        if guard is not None:
            anim.blend_in = 1.0  # a tick: enough to cover the guard loop's own circling, never a pop
        # the deflect reads as an arc: the catch out wide, the sweep across over the rest of the wind-up (held when
        # there is time), then the palm snaps through the opening while the lead hand carries on round
        # (the catch comes early so the sweep across takes a tick and a half or more, and holds when there is time)
        # the catch takes a tick and a half (no pop into it), the sweep across at least as long again
        catch_at = min(1.5, w * 0.3)
        at = max(catch_at + 1.5, w - 1.5)
        anim.key(catch_at, catch, "easeInOutSine")
        anim.key((catch_at + at) / 2, over, "easeInOutSine")
        rest = w - 1.0 - at
        anim.key(at, deflect, "easeInOutSine", hold=rest if rest >= 0.5 else 0.0)  # (a shorter hold would only pop)
        anim.snapkey(w, palm, hold=h)
        anim.key(w + h + 1.0, full(mix(deflect, palm, OVERSHOOT), palm), "easeOutQuad")
        anim.key(w + h + 1.0 + max(1.0, (total - w - h - 1.0) * 0.5),
                 full(stance(torso=(16, 10, 0, 6), head=(0, -3, 0), left_arm=(-80, 30, -10, 60)), palm), "easeOutQuad")
        anim.key(total, full(stance, palm), "easeInOutSine")
        return anim
    return build


def cross_fang(stance):
    """Cross Fang Dragon Slayer Fist (canon: the joint art of Bang and Bomb, Water Stream Rock Smashing Fist and
    Whirlwind Iron Cutting Fist as one, which Garou takes for his own): the flowing deflect and the cutting drive at
    once. The lead hand sweeps the line aside, both arms cross high over his head, then snap apart and down through
    the target in an X, and he lands low with the arms flung wide."""
    from motion import Anim, hold_for

    def build(name, t):
        w, a, r = t
        total = w + a + r
        h = hold_for(a)
        anim = Anim(name, total, timing=t)
        sweep = full(stance(torso=(6, 34, 0, 4), left_arm=(-110, -46, -20, 30), right_arm=(-60, -20, 20, 90)), stance)
        crossed = full(stance(torso=(-18, -6, 0, -6), head=(-10, 0, 0), left_arm=(-158, -38, 28, 36),
                              right_arm=(-158, 38, -28, 36)).add(body=dict(pos=(0, 0.6, 1.5))), stance)
        cut = full(stance(torso=(52, 4, 0, 16), head=(-30, 0, 0), left_arm=(-36, 56, -44, 8),
                          right_arm=(-36, -56, 44, 8)).add(body=dict(pos=(0, -4.2, -5.5))), stance)
        anim.key(0, full(stance, cut))
        anim.key(max(1.0, w * 0.3), sweep, "easeOutCubic")
        anim.key(max(2.0, w - 3.0), crossed, "easeInOutSine")
        anim.snapkey(w, cut, hold=h)
        anim.key(w + h + 1.5, full(mix(crossed, cut, OVERSHOOT), cut), "easeOutQuad")  # 1.5: check_moves MIN_FOLLOW_TICKS
        anim.key(total, full(stance, cut), "easeInOutSine")
        return anim
    return build


# Monster Mode's own stance: lower, arms wide, panting fast (shared by every position while the mode is on).
MONSTER_BREATHE = dict(torso=(8, -6, 0, 5), head=(8, 0, 0), left_arm=(-6, 4, 0, 6), right_arm=(-6, -4, 0, 6),
                       body=dict(pos=(0.5, -1.2, 0)))
g = FlowStyle("garou", PROWL, 30, dict(torso=(4, -6, 0, 3), head=(4, 0, 0), right_arm=(6, 0, 0, -8),
                                         body=dict(pos=(0.4, -0.5, 0))), base_damage=3.0,
              poses={"prowl": PROWL, "mimic": MIMIC, "feral": FERAL, "remnant": REMNANT},
              mode=("monster", MONSTER, 18, MONSTER_BREATHE))
STYLES.append(g)
# --- Prowl
g.fmove("fang_rake", "jab", "prowl", "prowl", (3, 2, 4, 2), H(0, 8, 2.6, 120, 0.2, 8, 1, 0.3, lunge=0.25),
        hook(PROWL, "left", twist=40, lean=18))
g.fmove("dirty_step", "break", "prowl", "feral", (9, 2, 6, 3), H(0, 18, 2.4, 100, 0.4, 12, 3, 0.6, lunge=0.45),
        (PROWL(torso=(10, -20, 0, 6), right_leg=(-40, 0, 10, 70)).add(body=dict(pos=(0, -1, 1))),
         PROWL(torso=(30, 24, 0, 10), right_leg=(-70, 0, 4, 10), left_arm=(-90, -10, -10, 40)).add(body=dict(pos=(0, -2, -3)))))
g.fmove("throat_feint", "jab", "prowl", "mimic", (4, 2, 4, 2), H(0, 0, 2.5, 90, 0.0, 10, 1, 0.15, dmg=0.5),
        punch(PROWL, "right", twist=30, lean=14, height=-104, drive=-1))
g.fmove("prowl_rend", "finisher", "prowl", "prowl", (12, 3, 8, 5), H(0, 25, 2.7, 140, 0.9, 14, 4, 0.9, lunge=0.5, ender="splat"),
        (PROWL(torso=(-10, -40, 0, -4), left_arm=(-150, 40, -30, 60), right_arm=(-150, -40, 30, 60)).add(body=dict(pos=(0, 0.5, 1.5))),
         PROWL(torso=(40, 10, 0, 12), left_arm=(-40, -30, -10, 20), right_arm=(-40, 30, 10, 20)).add(body=dict(pos=(0, -3, -4)))))
# --- Mimic (the deck is a fallback: learned moves take these slots, GarouStyle.mimicSlot)
g.fmove("mirror_jab", "jab", "mimic", "mimic", (3, 2, 4, 2), H(0, 8, 2.5, 90, 0.2, 8, 1, 0.25), punch(MIMIC, "left", twist=30, lean=10),
        start=MIMIC)
g.fmove("mirror_step", "break", "mimic", "prowl", (8, 2, 6, 3), H(0, 18, 2.6, 100, 0.6, 12, 3, 0.6, lunge=0.5),
        roundhouse(MIMIC, "right", height=84, turn=80), start=MIMIC)
g.fmove("mirror_slip", "jab", "mimic", "remnant", (3, 2, 4, 2), H(0, 9, 2.4, 110, 0.3, 8, 2, 0.3),
        elbow(MIMIC.add(torso=(0, 0, -16, 0)), "right", twist=40, lean=16), start=MIMIC)
g.fmove("mirror_break", "finisher", "mimic", "prowl", (11, 3, 8, 5), H(0, 25, 2.6, 100, 0.6, 16, 4, 0.9, lift=0.6, ender="launch"),
        uppercut(MIMIC, "right", twist=30), start=MIMIC)
# --- Feral (martial, not animal: Crouching Hook, Leaping Knee, Ground Sweep, Leg Reap; the ids are older than the names)
g.fmove("rolling_fang", "jab", "feral", "feral", (4, 2, 4, 2), H(0, 10, 2.5, 140, 0.3, 9, 2, 0.35, lunge=0.3),
        hook(FERAL, "right", twist=40, lean=10, height=-60), start=FERAL)
g.fmove("pounce", "break", "feral", "prowl", (9, 3, 7, 4), H(0, 20, 3.2, 100, 0.8, 12, 3, 0.7, lunge=2.6),
        anim=leap_strike(FERAL, FERAL(torso=(46, 0, 0, 18)),
                         FERAL(torso=(-8, 0, 0, 2), head=(-6, 0, 0), left_arm=(-30, 20, -30, 70), right_arm=(-40, -24, 30, 90),
                               right_leg=(-104, 0, 6, 110), left_leg=(16, 0, -8, 30)), rise=5.0, drive=-12.0))
g.fmove("low_claw", "jab", "feral", "remnant", (3, 2, 4, 2), H(0, 9, 2.3, 140, 0.2, 9, 2, 0.3),
        low_sweep(FERAL, "left", depth=3.0), start=FERAL, sink=False)
g.fmove("ankle_bite", "finisher", "feral", "prowl", (10, 3, 8, 5), H(0, 25, 2.5, 150, 0.3, 18, 4, 0.9, knockdown=True, ender="knockdown"),
        low_sweep(FERAL, "right", depth=5.0), start=FERAL, sink=False)
# --- Remnant
g.fmove("stagger_claw", "jab", "remnant", "remnant", (3, 2, 4, 2), H(0, 9, 2.5, 120, 0.3, 8, 2, 0.3),
        hook(REMNANT, "right", twist=44, lean=14), start=REMNANT)
g.fmove("skull_crack", "break", "remnant", "prowl", (10, 2, 7, 4), H(0, 22, 2.0, 80, 0.5, 14, 3, 0.7),
        (REMNANT(torso=(-20, 0, 0, -6), head=(-24, 0, 0)), REMNANT(torso=(36, 0, 0, 10), head=(28, 0, 0)).add(body=dict(pos=(0, -1.5, -3)))),
        start=REMNANT)
g.fmove("dragging_hook", "jab", "remnant", "feral", (4, 2, 4, 2), H(0, 10, 2.5, 140, 0.4, 9, 2, 0.35),
        hook(REMNANT, "left", twist=50, lean=20, height=-70), start=REMNANT)
g.fmove("last_bite", "finisher", "remnant", "prowl", (13, 3, 8, 5), H(0, 26, 2.4, 100, 1.1, 16, 5, 1.0, lunge=0.6, ender="splat"),
        knee(REMNANT, "right", height=-118), start=REMNANT)
# --- Monster Mode (GA3: different and bigger; slower wind-ups, more posture, wider arcs)
g.fmove("monster_rake", "jab", "prowl", "", (4, 2, 4, 2), H(0, 14, 3.0, 160, 0.6, 10, 3, 0.6, dmg=1.3, lunge=0.5),
        hook(MONSTER, "left", twist=60, lean=28), start=MONSTER, mode=True)
g.fmove("monster_crash", "break", "prowl", "feral", (10, 3, 7, 4), H(0, 30, 2.8, 120, 1.5, 14, 5, 1.0, dmg=1.3, lunge=1.0, guard_break=True),
        (MONSTER(torso=(-20, 0, 0, -8), left_arm=(-160, 30, -20, 40), right_arm=(-160, -30, 20, 40)).add(body=dict(pos=(0, 1, 2))),
         MONSTER(torso=(50, 0, 0, 16), left_arm=(-50, -20, -10, 10), right_arm=(-50, 20, 10, 10)).add(body=dict(pos=(0, -4, -5)))),
        start=MONSTER, mode=True)
# a wide two-arm sweep across the body, not a spin: it has to read in 5 ticks
g.fmove("monster_shred", "jab", "prowl", "", (4, 3, 4, 2), H(0, 14, 2.8, 180, 0.4, 11, 3, 0.6, dmg=1.3),
        (MONSTER(torso=(16, 46, 0, 8), left_arm=(-80, 70, -10, 30), right_arm=(-60, 80, 20, 40)),
         MONSTER(torso=(34, -44, 0, 12), left_arm=(-92, -60, 0, 14), right_arm=(-96, -40, 0, 20)).add(body=dict(pos=(0, -1, -2)))),
        start=MONSTER, mode=True)
g.fmove("monster_pounce", "break", "feral", "prowl", (10, 3, 7, 4), H(0, 30, 3.4, 120, 1.4, 14, 5, 1.0, dmg=1.3, lunge=3.0),
        anim=leap_strike(MONSTER, FERAL(torso=(60, 0, 0, 22)), MONSTER(torso=(16, 0, 0, 6), left_arm=(-130, 30, -20, 10),
                                                                       right_arm=(-130, -30, 20, 10)), rise=7.0, drive=-14.0), mode=True)
# The mode's finisher is the Cross Fang Dragon Slayer Fist (canon: Bang and Bomb's two arts as one, Water Stream and Whirlwind Iron Cutting).
g.fmove("cross_fang", "finisher", "prowl", "prowl", (14, 3, 8, 5), H(0, 40, 3.0, 170, 1.6, 18, 5, 1.3, dmg=1.4, lunge=0.8, ender="splat"),
        anim=cross_fang(MONSTER), start=MONSTER, mode=True)
# --- Openers outside a string (C16: running gives a dash attack) and the counter
g.fmove("hunting_lunge", "jab", "prowl", "prowl", (4, 2, 5, 2), H(0, 10, 3.0, 100, 0.4, 9, 2, 0.4, lunge=1.0),
        punch(PROWL, "left", twist=36, lean=30, drive=-7))
g.fmove("running_fang", "break", "prowl", "feral", (9, 3, 7, 4), H(0, 20, 3.0, 110, 0.9, 12, 3, 0.7, lunge=1.4),
        hook(PROWL, "right", twist=60, lean=32))
# The counter is Water Stream Rock Smashing Fist, the art Bang taught him (canon): his open lead hand turns the blow
# aside like water round a rock, and the rear palm drives through the opening and floors them.
g.move("stream_redirect", (4, 3, 6, 2), H(4.5, 20, 2.4, 120, 0.9, 14, 4, 0.7, knockdown=True, ender="knockdown"),
       anim=stream_redirect(PROWL))

MODE = {"light": "monster_rake", "heavy": "monster_crash", "third": "monster_shred"}
g.position("prowl", PROWL, {"light": "fang_rake", "heavy": "dirty_step", "third": "throat_feint"}, "prowl_rend",
           MODE, "cross_fang")
g.position("mimic", MIMIC, {"light": "mirror_jab", "heavy": "mirror_step", "third": "mirror_slip"}, "mirror_break",
           MODE, "cross_fang", period=44)
g.position("feral", FERAL, {"light": "rolling_fang", "heavy": "pounce", "third": "low_claw"}, "ankle_bite",
           dict(MODE, heavy="monster_pounce"), "cross_fang", period=22)
g.position("remnant", REMNANT, {"light": "stagger_claw", "heavy": "skull_crack", "third": "dragging_hook"}, "last_bite",
           MODE, "cross_fang", period=52)


# ====================================================================== Water Stream (part3_styles.md 6.2, WS1-WS20)
# Silver Fang's Water Stream Rock Smashing Fist: open hands that turn a blow aside like water round a rock, then a
# flood of palms. A counter style: every parry is a Redirect (WaterStreamStyle) that sends the attacker stumbling past
# and leaves him in Eddy, side-on, where the counter palm waits. Four positions:
#   Still Water  the start: upright, calm, the lead palm held out like a question
#   Stream       hands circling: Flowing Palms (five palms in one move), the Silver Hook that drags them in
#   Torrent      low and pressing: the heavy hands, and Rock Smash (twelve palms, 50 Flow) once Silver Fang teaches it
#   Eddy         side-on after a Redirect: quick side palms, a backflow hook, and the Whirlpool Palm
# Flow fills while you stand in Still Water and with every Redirect; 100 Flow and the third lesson make the next
# finisher the Rock Smashing Fist itself.
STILL = P(torso=(4, 16, 0, 2), head=(0, -8, 0), left_arm=(-94, 8, -6, 18), right_arm=(-58, -22, 14, 104),
          body=dict(pos=(0, -0.8, 0), rot=(0, 0, 0)), **legs((-10, 12, 16), (10, 10, 14)))
STREAM = P(torso=(10, 8, 0, 4), left_arm=(-108, 30, -24, 68), right_arm=(-72, -36, 24, 82),
           body=dict(pos=(0, -1.4, 0), rot=(0, 0, 0)), **legs((-14, 14, 22), (12, 12, 20)))
TORRENT = P(torso=(26, 6, 0, 10), head=(-18, 0, 0), left_arm=(-80, 14, -12, 40), right_arm=(-74, -14, 12, 52),
            body=dict(pos=(0, -3.4, -0.4), rot=(0, 0, 0)), **legs((-24, 20, 52), (10, 18, 46)))
EDDY = P(torso=(6, 40, 0, 3), head=(0, -12, 0), left_arm=(-90, -20, -10, 30), right_arm=(-50, -30, 20, 110),
         body=dict(pos=(0, -1.2, 0), rot=(0, 0, 0)), **legs((-10, 16, 20), (14, 14, 22)))
WATER_BREATHE = dict(torso=(1, 0, 0, 1), left_arm=(-2, 0, 0, 2), right_arm=(-2, 0, 0, 2), body=dict(pos=(0, -0.3, 0)))


def circling_hands(pitch, yaw, bend=6.0, sway=3.0):
    """Water Stream's idle (WS2, Silver Fang's hands never stop): each open hand traces a slow circle in front of the
    chest, the two a half turn apart, like water turning round a stone, while the torso sways with the lead hand.
    `pitch`/`yaw`: the circle's size in degrees; `bend`: the elbow opening and closing with it. Eight keys a loop, so the
    circle reads as round, not as a back-and-forth."""
    import math
    from motion import Anim

    def build(name, pose, period):
        anim = Anim(name, period, loop=True)
        steps = 8
        for i in range(steps + 1):
            a = 2 * math.pi * i / steps
            lp, ly = pitch * math.sin(a), yaw * math.cos(a)
            rp, ry = pitch * math.sin(a + math.pi), yaw * math.cos(a + math.pi)
            key = pose.add(left_arm=(lp, ly, 0, bend * math.sin(a)), right_arm=(rp, -ry, 0, bend * math.sin(a + math.pi)),
                           torso=(0.8 * math.sin(2 * a), sway * math.cos(a), 0, 0.6 * math.sin(2 * a)),
                           body=dict(pos=(0, -0.25 * (1 - math.cos(2 * a)) / 2, 0)))
            anim.key(period * i / steps, full(key, pose), "catmullrom")
        return anim
    return build


# Water Stream's own guard (the generic one is two forearms up like a boxer's shell): the lead palm open and raised in
# the line, ready to meet the blow and turn it, the rear palm open low in front across the body (compact, not a wing out to the side), the waist turned side-on and
# the knees soft. Its hands keep circling, as Bang's never stop (HumanoidAnimator uses guard_<style> when the style has one).
WS_GUARD_REAR = (-4.0, 6.0, -6.0)  # the rear palm, open, low in front of him and a little across (model px; reached for)
_rear = reach_for((6, 34, 0), 3, "right_arm", WS_GUARD_REAR, roll=18)
assert _rear[3] < 0.5, "Water Stream's guard can't reach its rear palm: %.2f px" % _rear[3]
WS_GUARD = STILL(torso=(6, 34, 0, 3), head=(2, -10, 0), left_arm=(-114, 14, -18, 36),
                 right_arm=(_rear[0], _rear[1], 18, _rear[2])).add(body=dict(pos=(0, -0.9, 0)))


WHIRLPOOL_STEPS = 6  # keys round the Whirlpool Palm's circle (7+ with the gather, so it reads as round)
# The Whirlpool's ring in model pixels (x to his left, y down from the neck, z forward is negative): its centre and
# its half width and half depth (depth two thirds of the width: a ring, not a wipe), and how far apart the two hands
# ride on it. Found to be within both arms' reach with the waist turning after them (motion.reach_for).
WHIRLPOOL_RING = (0.0, 6.0, -11.5, 4.0, 2.6)
WHIRLPOOL_HANDS_APART = 3.0
WHIRLPOOL_GATHER = {"left_arm": (6.5, 9.0, -4.5), "right_arm": (3.5, 9.0, -5.5)}  # low beside his left hip


def whirlpool_sweep(stance):
    """The Whirlpool Palm (Eddy's finisher): both open hands gather low on one side and sweep round in one wide level
    circle, carrying the stumbling attacker round like a whirlpool, then drive out together at the end of the turn. A
    circle of the arms and the waist, not a spin: the feet stay planted (Bang's art is the hands)."""
    import math
    from motion import Anim, hold_for

    def build(name, t):
        w, a, r = t
        total = w + a + r
        h = hold_for(a)
        anim = Anim(name, total, timing=t)
        # the gather: both open hands drawn low beside his left hip, the waist turned to them (reached for, like the ring)
        gathered = {}
        for side, place in WHIRLPOOL_GATHER.items():
            pitch, yaw, bend, miss = reach_for((12, -36, 0), 5, side, place)
            assert miss < 0.6, "the Whirlpool's gather can't reach %s: %.2f px" % (place, miss)
            gathered[side] = (pitch, yaw, 0, bend)
        gather = full(stance(torso=(12, -36, 0, 5), head=(0, 10, 0), **gathered).add(body=dict(pos=(0, -1.8, 0.4))), stance)
        drive = full(stance(torso=(18, 30, 0, 7), head=(0, -24, 0), left_arm=(-92, 0, -4, 6),
                            right_arm=(-94, -12, 4, 8)).add(body=dict(pos=(0, -2.1, -2.6))), stance)
        carry = full(stance(torso=(12, 50, 0, 4), head=(0, -36, 0), left_arm=(-82, 30, -10, 30),
                            right_arm=(-86, 26, 0, 36)).add(body=dict(pos=(0, -1.9, -1.0))), stance)
        anim.key(0, full(stance, drive))
        anim.key(w * 0.2, gather, "easeOutCubic")
        # the circle itself: both open hands ride one ring round the front of the body at belly height, side by side,
        # as if stirring a great pot: out to his left, far out in front, round to his right and back in close, a ring
        # as deep as it is wide (about two thirds). The waist turns after the hands. Each key's arms are found by
        # reaching for the ring with the whole rig (motion.reach_for), so the hands really trace it; the keys are
        # spread evenly up to the wind-up's held pose (N28), so none is squeezed against it.
        steps = WHIRLPOOL_STEPS
        start, end = w * 0.2, w - ANTIC_HOLD - 1.0
        cx, cy, cz, rx, rz = WHIRLPOOL_RING
        for i in range(1, steps + 1):
            f = i / (steps + 1.0)
            th = 2.0 * math.pi * f
            torso = (30 - 4 * f, -20 * math.cos(th), 0)  # leaning well in over the ring, the waist turning after the hands
            waist = 5 - 2 * f
            arms = {}
            for side, off in (("right_arm", -WHIRLPOOL_HANDS_APART / 2), ("left_arm", WHIRLPOOL_HANDS_APART / 2)):
                target = [cx + off + rx * math.cos(th), cy, cz + rz * math.sin(th)]
                pitch, yaw, bend, miss = reach_for(torso, waist, side, target)
                assert miss < 0.9, "the Whirlpool's ring is out of reach at %s: %.2f px" % (target, miss)
                arms[side] = (pitch, yaw, 0, bend)
            key = stance(torso=torso + (waist,), head=(0, 10 - 26 * f, 0), **arms).add(
                body=dict(pos=(0, -1.8 - 0.2 * f, 0.4 - 1.2 * f)))
            anim.key(start + (end - start) * i / steps, full(key, stance), "catmullrom")
        # the played ring, both hands, read back through the whole rig: level, and at least 0.6 as deep as it is wide
        bones = next(iter(anim.to_json()["animations"].values()))["bones"]
        for side in ("right_arm", "left_arm"):
            first = start + (end - start) / steps  # from the first key on the ring (the gather leads into it)
            path = [hands_at(bones, first + (end - first) * k / 40.0)[side] for k in range(41)]
            wide = max(p[0] for p in path) - min(p[0] for p in path)
            deep = max(p[2] for p in path) - min(p[2] for p in path)
            high = max(p[1] for p in path) - min(p[1] for p in path)
            assert deep >= 0.6 * wide and high <= 1.5, \
                "the Whirlpool's %s ring: %.1f wide, %.1f deep, %.1f high" % (side, wide, deep, high)
        anim.snapkey(w, drive, hold=h)
        anim.key(w + h + 1.5, carry, "easeOutQuad")
        anim.key(total, full(stance, drive), "easeInOutSine")
        return anim
    return build


def water_step(side, phase, reach=1.0):
    """Water Stream's feet (0.52.0: the owner's playtest build had the legs standing still under the palms). Bang walks
    into every palm: the foot on the palm's side lifts as the hand circles (`lift`), then plants a stride ahead on the hit
    while the rear leg drives straight behind it (`plant`), and the weight rocks back over the rear knee as the circle
    closes (`rock`). The game's foot planting (HumanoidAnimator.plantFeet) leaves a foot alone only when it is clearly off
    the ground, so the lift is a real one. `reach` scales the stride. Returns the two leg entries of a pose."""
    s = 1 if side == "left" else -1
    lead, rear = side + "_leg", ("right" if side == "left" else "left") + "_leg"
    if phase == "lift":
        return {lead: (-46 * reach, 0, -s * 8, 78), rear: (10, 0, s * 10, 30)}
    if phase == "plant":
        return {lead: (-42 * reach, 0, -s * 8, 38), rear: (36 * reach, 0, s * 12, 6)}
    return {lead: (-26 * reach, 0, -s * 10, 14), rear: (12, 0, s * 12, 40)}  # rock


def stepping(poses, side="left"):
    """A (wind-up, strike) pair with Water Stream's step under it: the foot lifts with the gather and plants on the hit."""
    wind, hit = poses
    return wind(**water_step(side, "lift")), hit(**water_step(side, "plant"))


def circle_palm(stance, side, height=-92, twist=30, lean=14, drive=-2.5, low=0.0, sweep=False, wide=False, follow=None):
    """Water Stream's own palm (Bang's hands never punch, hook or kick): the striking hand circles in under the line
    and up its outside, as water turns round a stone, and lands open with the wrist turned and the body's weight
    behind it, while the other hand stays out guarding the line and draws in as the palm lands.
    `low`: the body sinks this many pixels (a palm to the knee); `sweep`: the palm comes across flat at knee height
    (Undertow, Riverbed: the legs are taken by the current, not a kick); `wide`: a big round palm that turns them
    (River Turn, Silver Hook, Backflow), the hand landing across the line instead of along it. `follow`: the hand
    rounds on out and back to the guard after the hit, closing the circle in the recovery (default: for a wind-up
    under 6 ticks, where the circle before the hit is too quick to read on its own)."""
    from motion import Anim, hold_for
    from stylekit import bone
    s = 1 if side == "left" else -1
    arm = side + "_arm"
    guard = ("right" if side == "left" else "left") + "_arm"

    def build(name, t):
        w, a, r = t
        total = w + a + r
        h = hold_for(a)
        anim = Anim(name, total, timing=t)
        t0 = bone(stance, "torso")[0]
        sink = dict(pos=(0, -low * 0.5, 0.4))
        stride = 0.8 if sweep else 1.0
        lift, plant, rock = (water_step(side, k, stride) for k in ("lift", "plant", "rock"))
        coil = full(stance(**{"torso": (t0 + 4, -s * twist * 0.7, 0, 6), arm: (-34, -s * 34, -s * 22, 118),
                              guard: (-98, s * 18, s * 6, 28)}, **lift).add(body=sink), stance)
        outside = full(stance(**{"torso": (t0 + 2, -s * twist * 0.3, 0, 4),
                                 arm: ((-26 if sweep else -74), s * (52 if wide else 40), s * 22, 66),
                                 guard: (-92, s * 14, s * 6, 40)}, **lift).add(body=dict(pos=(0, -low * 0.8, 0.2))), stance)
        if sweep:
            strike = stance(**{"torso": (lean + 16, s * twist, 0, 10), arm: (-36, -s * 52, 0, 6),
                               guard: (-62, s * 26, s * 14, 108)})
        elif wide:
            strike = stance(**{"torso": (lean, s * twist, 0, 6), arm: (height, -s * 46, s * 8, 14),
                               guard: (-62, s * 26, s * 14, 108)})
        else:
            strike = stance(**{"torso": (lean, s * twist, 0, 6), arm: (height, -s * twist * 0.45, s * 10, 0),
                               guard: (-62, s * 26, s * 14, 108)})
        strike = full(strike(**plant).add(body=dict(pos=(0, -low, drive))), stance)
        anim.key(0, full(stance, strike))
        # in under the line, round its outside, then the open palm snaps in on the hit tick
        anim.key(max(1.0, w * 0.4), coil, "easeOutCubic")
        anim.key(max(1.5, w * 0.8), outside, "easeInOutSine")
        anim.snapkey(w, strike, hold=h)
        anim.key(w + h + 1.0, full(mix(outside, strike, OVERSHOOT), strike), "easeOutQuad")
        rest = w + h + 1.0 + max(1.0, (total - w - h - 1.0) * 0.5)
        if follow if follow is not None else w < 6:
            # the circle closes after the hit: the hand rounds on down and out, then back up to the guard
            round_off = full(stance(**{"torso": (t0 + 3, -s * twist * 0.35, 0, 5), arm: (-44, s * 44, s * 24, 80),
                                      guard: (-90, s * 14, s * 6, 36)}, **rock).add(body=dict(pos=(0, -low * 0.6, 0.2))), stance)
            anim.key(rest, round_off, "easeInOutSine")
        else:
            anim.key(rest, full(mix(stance, strike, 0.35), strike), "easeOutQuad")
        anim.key(total, full(stance, strike), "easeInOutSine")
        return anim
    return build


def cascade_palms(stance, low=4.0, drive=-4.0):
    """Waterfall: both open hands rise round the outside of the body, high over the head, and come down together on
    the line like falling water (Water Stream's circle, made vertical), the body sinking under the drop."""
    from motion import Anim, hold_for

    def build(name, t):
        w, a, r = t
        total = w + a + r
        h = hold_for(a)
        anim = Anim(name, total, timing=t)
        gather = full(stance(torso=(6, 0, 0, 2), left_arm=(-30, 52, -30, 40), right_arm=(-30, -52, 30, 40)), stance)
        rise = full(stance(torso=(-16, 0, 0, -6), left_arm=(-165, 38, -12, 30), right_arm=(-165, -38, 12, 30),
                           **water_step("left", "lift")).add(
            body=dict(pos=(0, 1.0, 1.0))), stance)
        strike = full(stance(torso=(44, 0, 0, 14), left_arm=(-50, -6, -6, 6), right_arm=(-50, 6, 6, 6),
                             **water_step("left", "plant")).add(
            body=dict(pos=(0, -low, drive))), stance)
        anim.key(0, full(stance, strike))
        anim.key(max(1.0, w * 0.35), gather, "easeOutCubic")
        anim.key(max(1.5, w * 0.75), rise, "easeInOutSine")
        anim.snapkey(w, strike, hold=h)
        anim.key(w + h + 1.0, full(mix(rise, strike, OVERSHOOT), strike), "easeOutQuad")
        anim.key(w + h + 1.0 + max(1.0, (total - w - h - 1.0) * 0.5), full(mix(stance, strike, 0.35), strike), "easeOutQuad")
        anim.key(total, full(stance, strike), "easeInOutSine")
        return anim
    return build


def palm_beats(active, palms, gather):
    """When each palm lands, in ticks from the start of the active frames: an even beat apart, the last `gather` ticks
    later (combat.MoveFlow.beatAt is the same rule, in the game)."""
    gather = min(gather, max(0.0, active - palms))
    beat = (active - gather) / float(palms)
    times = [i * beat for i in range(palms)]
    times[-1] += gather
    return times, beat


# The flood's chamber swings round the outside (degrees added to the arm that struck): out, up, a little rolled.
CHAMBER_ARC_YAW, CHAMBER_ARC_LIFT, CHAMBER_ARC_ROLL = 24, 14, 10


def palm_flurry(stance, palms, ribbon=False, last_double=False, gather=0, circle=False):
    """Many palms in one move (MoveFlow.palms): both hands drawn back, then a palm a beat, left and right in turn,
    each one snapped out on its beat of the active frames and drawn half back (chambered) before the next, so the arms
    pump like pistons instead of sliding between poses. The first palm is the strike marker (the first hit), held a
    full tick. The flood builds: each palm reaches a little further and leans a little deeper than the one before.
    `ribbon`: the Rock Smashing Fist's flood, the palms fanning high, level and low so the hands trace a ribbon of light.
    `last_double`: the last beat is the one that matters (WaterStreamStyle's last palm: the hitstop, the push): the
    hands gather at the hip in the `gather` ticks it waits (MoveFlow.lastGather), then drive out together and carry
    through past the pose.
    `circle`: the Rock Smashing Fist's own opening, Bang's: both hands rise high, sweep out wide and round low in one
    slow circle, then settle open at the chest for a held breath (the calm before the flood) before the draw back."""
    from motion import Anim

    def build(name, t):
        w, a, r = t
        total = w + a + r
        anim = Anim(name, total, timing=t)
        times, beat = palm_beats(a, palms, gather if last_double else 0)

        def lunge(p):
            # the flood builds: from a short step to a deep drive over the palms
            return dict(pos=(0, -0.8 - 0.6 * p, -1.5 - 1.1 * p))

        def deeper(torso, p):
            return (torso[0] + 8 * p,) + tuple(torso[1:])

        shapes = [((14, -20, 0, 6), dict(left_arm=(-92, 12, -6, 4), right_arm=(-62, -26, 16, 106))),
                  ((14, 20, 0, 6), dict(right_arm=(-92, -12, 6, 4), left_arm=(-62, 26, -16, 106)))]
        if ribbon:
            shapes += [((8, -26, 0, 4), dict(left_arm=(-122, 24, -10, 6), right_arm=(-60, -30, 18, 106))),
                       ((22, 26, 0, 8), dict(right_arm=(-64, -18, 6, 6), left_arm=(-58, 30, -16, 108)))]

        # he walks through the flood: a stride a palm (every second palm in a long one, or the legs would blur)
        stride_every = 1 if palms <= 6 else 2

        def feet(i, phase):
            return water_step("left" if (i // stride_every) % 2 == 0 else "right", phase, 0.85)

        def palm(i):
            p = i / float(max(1, palms - 1))
            torso, arms = shapes[i % len(shapes)]
            return full(stance(torso=deeper(torso, p), **arms, **feet(i, "plant")).add(body=lunge(p)), stance)

        left = palm(0)
        wind = full(stance(torso=(-4, 0, 0, -2), left_arm=(-58, 38, -24, 120), right_arm=(-58, -38, 24, 120)).add(
            body=dict(pos=(0, 0.2, 1.0))), stance)
        gather_pose = full(stance(torso=(-8, 0, 0, -4), left_arm=(-36, 26, -22, 114), right_arm=(-36, -26, 22, 114),
                                  **water_step("left", "lift")).add(
            body=dict(pos=(0, 0.1, 0.8))), stance)
        drive = full(stance(torso=(26, 0, 0, 12), left_arm=(-90, 8, -4, 0), right_arm=(-90, -8, 4, 0),
                            **water_step("left", "plant")).add(
            body=dict(pos=(0, -1.8, -3.0))), stance)
        carry = full(stance(torso=(32, 0, 0, 14), left_arm=(-84, 4, -2, 0), right_arm=(-84, -4, 2, 0),
                            **water_step("left", "plant")).add(
            body=dict(pos=(0, -2.2, -3.6))), stance)
        last = palms - 1 if last_double else palms
        strike_hold = 1.0  # every strike pose is held a full tick (CombatRebuildGameTests.strikePosesLandOnTheHitTick)
        anim.key(0, full(stance, left))
        if circle and w >= 8:
            # the circle: up, out wide, round low; then the held breath, palms open at the chest
            high = full(stance(torso=(-6, 0, 0, -3), left_arm=(-150, 18, -10, 24), right_arm=(-150, -18, 10, 24)), stance)
            wide = full(stance(torso=(-4, 0, 0, -2), left_arm=(-96, 62, -34, 30), right_arm=(-96, -62, 34, 30)), stance)
            low = full(stance(torso=(2, 0, 0, 1), left_arm=(-34, 30, -22, 58), right_arm=(-34, -30, 22, 58)).add(
                body=dict(pos=(0, -0.4, 0))), stance)
            calm = full(stance(torso=(-2, 0, 0, -1), left_arm=(-78, 22, -8, 72), right_arm=(-78, -22, 8, 72)).add(
                body=dict(pos=(0, -0.3, 0.3))), stance)
            anim.key(w * 0.2, high, "easeOutSine")
            anim.key(w * 0.38, wide, "easeInOutSine")
            anim.key(w * 0.54, low, "easeInOutSine")
            anim.key(w * 0.68, calm, "easeOutCubic")
            anim.key(w - 1.6, calm, "linear")  # the held breath (about a quarter second at the ultimate's wind-up)
        anim.key(max(1.0, w - 1.0), wind, "easeOutCubic")
        anim.snapkey(w, left, hold=strike_hold)
        for i in range(1, palms):
            at = w + times[i]
            prev_at = w + times[i - 1]
            prev = palm(i - 1)
            if i == last:
                # the hands gather through the wait (pulled back past the chamber, the body sinking), then drive
                anim.key(prev_at + max(1.0, beat * 0.7), gather_pose, "easeInOutSine")  # (no flung start: a gather)
                anim.key(at - 0.5, mix(gather_pose, wind, 0.4), "easeInOutSine")
                anim.key(at, drive, "snap", hold=min(1.0, beat * 0.5))
                anim.key(at + max(1.0, beat), carry, "easeOutQuad")  # and carry through past the pose
                continue
            # chamber: half back before the next (the second palm only once the first pose is released), and round the
            # outside rather than straight back: the hand that struck swings out and up as it draws in, so every palm
            # travels a circle (Water Stream never pulls a hand back the way it came)
            chamber = max(at - beat * 0.45, w + strike_hold + 0.05) if i == 1 else at - beat * 0.45
            struck = "left_arm" if (i - 1) % 2 == 0 else "right_arm"
            out = 1 if struck == "left_arm" else -1
            arc = {struck: (-CHAMBER_ARC_LIFT, out * CHAMBER_ARC_YAW, -out * CHAMBER_ARC_ROLL, 0)}
            if chamber - (prev_at + (strike_hold if i == 1 else 0.0)) >= 0.5 and at - chamber >= 0.5:
                passing = mix(prev, wind, 0.45).add(**arc)
                if i % stride_every == 0:
                    passing = passing(**feet(i, "lift"))  # the next foot comes through as the hand draws in
                anim.key(chamber, passing, "easeInOutSine")
            # (no room for a chamber after the first palm's held tick: the hand goes straight on to the next palm)
            anim.key(at, palm(i), "snap")
        anim.key(w + a + max(1.0, r * 0.4), full(stance(torso=(8, 0, 0, 3)), left), "easeOutQuad")
        anim.key(total, full(stance, left), "easeInOutSine")
        return anim
    return build


ws = FlowStyle("water_stream", STILL, 60, WATER_BREATHE, base_damage=2.8,
               poses={"still": STILL, "stream": STREAM, "torrent": TORRENT, "eddy": EDDY})
STYLES.append(ws)
# --- Still Water
ws.fmove("ripple_palm", "jab", "still", "still", (4, 2, 4, 2), H(0, 12, 2.5, 90, 0.6, 8, 1, 0.25),
         anim=circle_palm(STILL, "left", twist=24, lean=12))
ws.fmove("river_turn", "break", "still", "eddy", (8, 2, 6, 3), H(0, 15, 2.5, 120, 0.4, 12, 3, 0.5),
         anim=circle_palm(STILL, "right", twist=50, lean=14, wide=True))
# Stone in the Stream (WS9): no blow at all, the lead palm laid flat in the line of attack; the next jab slips off it
# (a held pose, HELD_POSES: the laid palm stays out through the recovery, settle, while the Stone holds)
ws.fmove("stone_in_stream", "jab", "still", "still", (2, 2, 6, 2), H(0, 0, 2.2, 100, 0.0, 0, 0, 0.1, dmg=0.0),
         (STILL(left_arm=(-124, 0, -6, 30)), STILL(torso=(2, 30, 0, 2), left_arm=(-100, -30, -10, 10))),
         settle=STILL(torso=(2, 30, 0, 2), left_arm=(-100, -30, -10, 10)))
ws.fmove("riverstone", "finisher", "still", "still", (12, 3, 8, 5),
         H(0, 25, 2.6, 110, 1.0, 16, 4, 0.9, lunge=0.4, knockdown=True, ender="knockdown"), stepping(double_palm(STILL)))
# --- Stream
ws.fmove("flowing_palms", "jab", "stream", "stream", (4, 10, 4, 2), H(0, 8, 2.6, 100, 0.05, 8, 1, 0.2, dmg=0.3),
         anim=palm_flurry(STREAM, 5), palms=5)
ws.fmove("undertow", "break", "stream", "torrent", (9, 2, 7, 4), H(0, 18, 2.4, 140, 0.3, 12, 3, 0.6, knockdown=True, ender="knockdown"),
         anim=circle_palm(STREAM, "right", twist=34, lean=10, low=4.0, sweep=True), start=STREAM, sink=False)
ws.fmove("silver_hook", "break", "stream", "still", (7, 2, 6, 3), H(0, 16, 2.8, 110, 0.0, 12, 3, 0.5),
         anim=circle_palm(STREAM, "left", twist=46, lean=16, wide=True), start=STREAM, pull=1.5)
ws.fmove("current_pin", "finisher", "stream", "still", (12, 3, 8, 5), H(0, 25, 2.6, 90, 1.8, 16, 4, 1.0, lunge=0.5, ender="splat"),
         stepping(double_palm(STREAM, drive=-6)), start=STREAM)
# --- Torrent
ws.fmove("torrent_palm", "jab", "torrent", "torrent", (3, 2, 4, 2), H(0, 9, 2.4, 90, 0.2, 8, 1, 0.25),
         anim=circle_palm(TORRENT, "left", twist=30, lean=16, height=-80, low=1.0), start=TORRENT)
ws.fmove("waterfall", "break", "torrent", "stream", (10, 2, 7, 4), H(0, 20, 2.5, 90, 0.6, 12, 3, 0.7, knockdown=True, ender="knockdown"),
         anim=cascade_palms(TORRENT), start=TORRENT)
# Rock Smash (WS4): twelve palms in a flood, a string extender (it doesn't use up a hit of the string); 50 Flow and
# Silver Fang's second lesson, else the slot throws Torrent Palm (WaterStreamStyle.deckOverride)
ws.fmove("rock_smash", "break", "torrent", "torrent", (10, 21, 6, 4), H(0, 4, 2.6, 110, 0.04, 8, 0, 0.15, dmg=0.14),
         anim=palm_flurry(TORRENT, 12, ribbon=True, last_double=True, gather=3), palms=12, last_gather=3)
ws.fmove("riverbed", "finisher", "torrent", "still", (12, 3, 8, 5), H(0, 26, 2.4, 150, 0.4, 18, 4, 1.0, knockdown=True, ender="knockdown"),
         anim=circle_palm(TORRENT, "right", twist=40, lean=14, low=5.0, sweep=True), start=TORRENT, sink=False)
# Torrent's finisher before the Rock Smash lesson (WaterStreamStyle.finisherOverride)
ws.fmove("crashing_current", "finisher", "torrent", "still", (12, 3, 8, 5), H(0, 24, 2.6, 90, 1.6, 16, 4, 0.9, lunge=0.4, ender="splat"),
         stepping(double_palm(TORRENT, height=-80)), start=TORRENT)
# --- Eddy (after a Redirect: side-on, the attacker stumbling past)
ws.fmove("side_palm", "jab", "eddy", "eddy", (3, 2, 4, 2), H(0, 9, 2.4, 100, 0.3, 8, 1, 0.25),
         anim=circle_palm(EDDY, "right", twist=40, lean=10), start=EDDY)
ws.fmove("backflow", "break", "eddy", "still", (8, 2, 6, 3), H(0, 18, 2.5, 130, 0.6, 12, 3, 0.6),
         anim=circle_palm(EDDY, "left", twist=56, lean=16, wide=True), start=EDDY)
ws.fmove("slip_stream", "jab", "eddy", "stream", (3, 2, 5, 2), H(0, 8, 2.4, 100, 0.2, 8, 1, 0.2),
         anim=circle_palm(EDDY, "left", twist=36, lean=12, drive=-4.0, low=1.5), start=EDDY)
ws.fmove("whirlpool_palm", "finisher", "eddy", "still", (12, 3, 8, 5),
         H(0, 26, 2.8, 200, 1.2, 16, 4, 1.0, knockdown=True, ender="knockdown"),
         anim=whirlpool_sweep(EDDY))
# --- Openers outside a string (C16)
ws.fmove("gliding_palm", "jab", "still", "stream", (4, 2, 5, 2), H(0, 10, 3.0, 90, 0.4, 9, 2, 0.4, lunge=0.8),
         anim=circle_palm(STILL, "left", twist=30, lean=24, drive=-6.0))
ws.fmove("surging_palms", "break", "still", "torrent", (9, 3, 7, 4), H(0, 20, 3.0, 110, 0.8, 12, 3, 0.7, lunge=1.2),
         stepping(double_palm(STILL, lean=28, drive=-7)))
# --- The ultimate: Water Stream Rock Smashing Fist (WS6). 100 Flow and the third lesson: the next finisher is a flood
# of twelve palms; the last breaks any guard and their posture outright and carries them about 14 blocks, or slams
# them into the wall in the way (WaterStreamLaunch.ultimateLastPalm).
ws.fmove("rock_smashing_fist", "finisher", "still", "still", (20, 24, 8, 5), H(0, 6, 2.8, 120, 0, 10, 0, 0.3, dmg=0.2),
         anim=palm_flurry(STILL, 12, ribbon=True, last_double=True, gather=4, circle=True), palms=12, last_gather=4)
# --- The counter (every parry is a Redirect, and the counter stance answers it at once from Eddy)
ws.move("redirect_palm", (5, 2, 5, 2), H(4.0, 18, 2.4, 120, 0.9, 12, 3, 0.6), anim=stream_redirect(EDDY, guard=WS_GUARD))

# Still Water's hands circle widest and slowest (calm, the whole stream turning); Stream's quicker (the palms moving)
ws.position("still", STILL, {"light": "ripple_palm", "heavy": "river_turn", "third": "stone_in_stream"}, "riverstone",
            period=72, breathe=circling_hands(15, 20, bend=9, sway=4))
ws.position("stream", STREAM, {"light": "flowing_palms", "heavy": "undertow", "third": "silver_hook"}, "current_pin", period=40,
            breathe=circling_hands(12, 16, bend=10, sway=4))
ws.position("torrent", TORRENT, {"light": "torrent_palm", "heavy": "waterfall", "third": "rock_smash"}, "riverbed", period=32,
            breathe=circling_hands(8, 10, bend=6, sway=2))  # low and pressing: tight, quick circles at the waist
ws.position("eddy", EDDY, {"light": "side_palm", "heavy": "backflow", "third": "slip_stream"}, "whirlpool_palm", period=48,
            breathe=circling_hands(10, 14, bend=8, sway=3))  # side-on: wide circles, the lead hand turning them past



# ------------------------------------------------------------------ Void Fist (Suiryu, One Punch Man)
# Suiryu's art (canon): maximum damage through a constant flow, built on twisting the whole body; a spinning air
# barrage, a stomp that plants the foot, and a twisting rising punch after the stomp; he hardens one part of the body
# to block, and against a weaker opponent he fights with his legs alone. Four positions:
#   Loose: his lazy, hands-low, bouncing stance (the start), where he flicks jabs and snap kicks;
#   Coil: the torso wound back on the rear hip, every move a twist unwinding (corkscrews, the rising twist);
#   Root: the stomp stance, low and wide, the foot planted (the stomp, the twisting rising punch that follows it);
#   Spin: up on his toes, turned, every move a spinning kick (the air barrage).
# Torque (VoidFistStyle): landed hits wind it, the finisher lets it go.
LOOSE = P(torso=(2, 6, 0, 1), head=(0, -2, 0), left_arm=(-34, 12, -8, 34), right_arm=(-26, -14, 10, 40),
          body=dict(pos=(0, -0.4, 0), rot=(0, 0, 0)), **legs((-6, 10, 8), (8, 8, 8)))
COIL = P(torso=(10, 34, 0, 4), head=(0, -24, 0), left_arm=(-96, 18, -10, 60), right_arm=(-50, -10, 30, 118),
         body=dict(pos=(0, -1.6, 0.4), rot=(0, 0, 0)), **legs((-14, 16, 24), (14, 14, 22)))
ROOTED = P(torso=(14, 10, 0, 6), head=(-10, -4, 0), left_arm=(-84, 14, -14, 48), right_arm=(-66, -20, 16, 90),
         body=dict(pos=(0, -3.0, 0), rot=(0, 0, 0)), **legs((-26, 22, 40), (14, 20, 36)))
SPIN = P(torso=(0, 24, 0, 0), head=(0, -14, 0), left_arm=(-40, 70, -60, 20), right_arm=(-40, -70, 60, 20),
         body=dict(pos=(0, 0.8, 0), rot=(0, 0, 0)), **legs((-4, 4, 2), (4, 4, 2)))
LOOSE_BOUNCE = dict(torso=(1, 0, 0, 0), left_arm=(4, 0, 0, -4), right_arm=(4, 0, 0, -4), body=dict(pos=(0, -0.6, 0)))

# Yaw keys a spinning move steps by: the client's body spring blends a turn the short way round, so keys exactly half a turn
# apart could spin either way; a quarter turn a key can't.
SPIN_KEY_STEP = 90.0
# Ticks each of the barrage's later kicks is held (the first is held a full tick, for the hit test).
KICK_HOLD = 0.75


def kick_barrage(stance, kicks, lift=3.0, gather=0, wind=None, hop_lead=2.0, airtime=9.0):
    """Suiryu's spinning air barrage (MoveFlow.palms, one kick a beat): a crouch wound the other way, then up off the
    ground (the server hops him just before the first kick, VoidFistStyle.HOP), half a turn a beat, the kicks taking
    turns: a front kick facing the target, then a spinning back kick with his back to it, the heel driven out behind
    him. Every kick snaps on the beat the game lands it, the knees tucked through the quarter turn between (keys a
    quarter turn apart, SPIN_KEY_STEP). The last waits `gather` ticks, if any. He lands square: the whole turn a
    multiple of 360. The server's hop carries him up (`lift` only adds a little tuck height): a crouch, the push-off
    on the hop tick (`hop_lead` before the first kick, VoidFistStyle.HOP_LEAD), and he comes down about `airtime` ticks
    after the push-off. Each kick is held KICK_HOLD ticks so the front and back kicks read."""
    from motion import Anim
    front = [dict(torso=(-10, 0, -20, 0), right_leg=(-92, 0, 30, 8), left_leg=(12, 0, -10, 40),
                  left_arm=(-50, 50, -30, 50), right_arm=(-40, -40, 30, 60)),
             dict(torso=(-10, 0, 20, 0), left_leg=(-92, 0, -30, 8), right_leg=(12, 0, 10, 40),
                  left_arm=(-40, 40, -30, 60), right_arm=(-50, -50, 30, 50))]
    # the back kick: leaning over the standing leg, the kicking heel driven straight out behind him (at the target)
    back = [dict(torso=(30, 0, 10, 10), head=(-30, 0, 0), left_leg=(78, 0, -6, 6), right_leg=(-14, 0, 6, 30),
                 left_arm=(-70, 30, -30, 60), right_arm=(-70, -30, 30, 60)),
            dict(torso=(30, 0, -10, 10), head=(-30, 0, 0), right_leg=(78, 0, 6, 6), left_leg=(-14, 0, -6, 30),
                 left_arm=(-70, 30, -30, 60), right_arm=(-70, -30, 30, 60))]
    tuck = dict(torso=(6, 0, 0, 2), right_leg=(-60, 0, 10, 110), left_leg=(-50, 0, -10, 100),
                left_arm=(-60, 30, -20, 80), right_arm=(-60, -30, 20, 80))
    half = -180.0

    def build(name, t):
        w, a, r = t
        total = w + a + r
        anim = Anim(name, total, timing=t)
        times, beat = palm_beats(a, kicks, gather)

        def kick(i):
            # front kicks take turns; every back kick is the same leg, the one the spin leads with
            shape = front[(i // 2) % 2] if i % 2 == 0 else back[0]
            return full(stance(**shape).add(body=dict(rot=(0, half * i, 0), pos=(0, lift, -1 if i % 2 == 0 else 0))), stance)

        def tucked(turn):
            return full(stance(**tuck).add(body=dict(rot=(0, turn, 0), pos=(0, lift * 1.15, -0.5))), stance)

        crouch = full((wind or stance(torso=(24, 0, 0, 10))).add(body=dict(rot=(0, 16, 0), pos=(0, -2.0, 0))), stance)
        # the push-off: legs driving straight, arms swept up, the body already turning into the spin
        push = full(stance(torso=(-8, 0, 0, -2), left_leg=(4, 0, -4, 4), right_leg=(4, 0, 4, 4),
                           left_arm=(-110, 30, -20, 30), right_arm=(-110, -30, 20, 30)).add(
            body=dict(rot=(0, 8, 0), pos=(0, 1.0, 0))), stance)
        hop = w - hop_lead
        anim.key(0, full(stance, kick(0)))
        if hop - 2.2 >= 0.6:
            # (early enough that the antic hold, which moves the push-off to a tick before the hold ends, stays clear of it)
            anim.key(hop - 2.2, crouch, "easeOutCubic")
        if hop >= 0.6 and w - hop >= 0.5:
            anim.key(hop, push, "easeOutQuad")
        anim.snapkey(w, kick(0), hold=1.0)
        for i in range(1, kicks):
            at, prev_at = w + times[i], w + times[i - 1]
            free = prev_at + (1.0 if i == 1 else KICK_HOLD)  # the first kick is held a full tick, the rest KICK_HOLD
            chamber = (free + at) / 2.0
            if chamber - free >= 0.5 and at - chamber >= 0.5:
                anim.key(chamber, tucked(half * (i - 0.5)), "linear")
            anim.key(at, kick(i), "snap", hold=KICK_HOLD if i < kicks - 1 else 1.0)
        last = half * (kicks - 1)
        end = -360.0 * math.ceil(-last / 360.0 - 1e-9)  # the next whole turn on
        t0 = w + times[-1] + 1.0
        steps0 = int(round((last - end) / SPIN_KEY_STEP))
        # down when the hop brings him down, but not before the spin can finish (a quarter turn a key, half a tick apart)
        # (and a clear follow-through after the active frames end: check_moves' MIN_FOLLOW_TICKS)
        land_at = max(hop + airtime, t0 + 0.5 * (steps0 + 1), w + a + 1.5)
        turn, stamp = last, t0
        steps = int(round((last - end) / SPIN_KEY_STEP))
        for k in range(1, steps + 1):  # spin on to square, a quarter turn a key, coming down
            turn = last - SPIN_KEY_STEP * k
            stamp = t0 + (land_at - t0) * k / float(steps + 1)
            legs_only = {k2: v for k2, v in tuck.items() if k2.endswith("_leg")}  # arms settle back as he comes down
            anim.key(stamp, full(stance(**legs_only).add(body=dict(rot=(0, turn, 0), pos=(0, lift * (1 - k / float(steps + 1)), 0))),
                                 stance), "linear")
        land = full(stance(torso=(16, 0, 0, 6)).add(body=dict(rot=(0, end, 0), pos=(0, -1.0, 0))), stance)
        anim.key(land_at, land, "easeInQuad")
        anim.key(total, full(stance.add(body=dict(rot=(0, end, 0))), land), "easeInOutSine")
        return anim
    return build


def stomp_rise(stance, side="right", wind=0.35, plant=0.62, stomp=True, arm_hit=-130.0, rise_up=3.0):
    """Earth Splitter, Suiryu's stomp and the twisting rising punch after it, as one blow: the knee raised high (at
    `wind` of the wind-up), the foot driven into the ground with the whole body sinking (at `plant`: the server cracks
    the ground then, VoidFistStyle.STOMP_PLANT), the punching shoulder wound back over the planted leg, then the rising
    twist: hips and shoulders unwinding together and the body rising as the fist comes up through the chin (the hit,
    about -130; the arm's yaw counters the turn, as punch() does, so the fist stays on the target); overhead (-170) only
    as follow-through. Twists keep the body within FOOT_PLANT_YAW while low, so the feet stay planted.
    `stomp`=False: the rising twist alone (the Rising Dragon after a Stomp, Dragon Twist): wound on the planted leg,
    then up. `rise_up`: model pixels the body rises through the hit (the punch lifts him out of the crouch)."""
    from motion import Anim
    s = sgn(side)
    arm, leg = side + "_arm", side + "_leg"
    rear_arm = other(side) + "_arm"

    def build(name, t):
        w, a, r = t
        total = w + a + r
        anim = Anim(name, total, timing=t)
        knee = full(stance(torso=(-6, 0, 0, -2), **{leg: (-96, 0, 0, 104), arm: (-50, s * 30, -s * 20, 70),
                                                   rear_arm: (-50, -s * 30, s * 20, 70)}).add(body=dict(pos=(0, 0.8, 0))), stance)
        planted = full(stance(torso=(24, 0, 0, 10), **{leg: (-14, 0, 0, 26), arm: (-40, s * 20, -s * 20, 40),
                                                      rear_arm: (-40, -s * 20, s * 20, 40)}).add(body=dict(pos=(0, -4.2, 0))), stance)
        coiled = full(stance(torso=(26, -s * 40, 0, 12), **{leg: (-14, 0, 0, 26), arm: (-18, s * 8, -s * 10, 124),
                                                           rear_arm: (-70, -s * 20, s * 10, 80)}).add(
            body=dict(rot=(0, -s * 16, 0), pos=(0, -4.0, 0.4))), stance)
        rise = full(stance(torso=(-8, s * 34, 0, -3), **{leg: (-6, s * 14, 0, 8), arm: (arm_hit, -s * 44, s * 6, 26),
                                                        rear_arm: (-46, s * 24, -s * 14, 70)}).add(
            body=dict(rot=(0, s * 16, 0), pos=(0, rise_up, -2.2))), stance)
        over = full(stance(torso=(-14, s * 40, 0, -5), **{leg: (-4, s * 14, 0, 6), arm: (arm_hit - 40, -s * 30, s * 4, 8),
                                                         rear_arm: (-40, s * 20, -s * 10, 60)}).add(
            body=dict(rot=(0, s * 18, 0), pos=(0, rise_up + 1.6, -2.6))), stance)
        anim.key(0, full(stance, rise))
        if stomp:
            anim.key(w * wind, knee, "easeOutCubic")
            anim.key(w * plant, planted, "easeInQuart")  # the foot comes down hard
            anim.key(max(w * plant + 0.6, w - 1.2), coiled, "easeOutSine")
        else:
            anim.key(max(0.6, w * 0.55), coiled, "easeOutCubic")
        anim.snapkey(w, rise, hold=1.0)
        anim.key(w + a + max(1.0, r * 0.35), over, "easeOutQuad")
        anim.key(total, full(stance, over), "easeInOutSine")
        return anim
    return build


# The client keeps feet planted only while the body turns under this many degrees (HumanoidAnimator.plantFeet, 0.35 rad)
# and a leg turns under 17 (0.3 rad); check_moves.py fails a low key turned past it.
FOOT_PLANT_YAW = 20.0


def hips(poses, side, wind_yaw=14.0, hit_yaw=14.0, torso=20.0):
    """A kick thrown with the hips turned into it (Corkscrew Kick): the body and torso wound away from the kicking side,
    then turned through as the leg snaps out."""
    wind, hit = poses
    s = sgn(side)
    return (wind.add(body=dict(rot=(0, -s * wind_yaw, 0)), torso=(0, -s * torso, 0)),
            hit.add(body=dict(rot=(0, s * hit_yaw, 0)), torso=(0, s * torso, 0)))


def aim(style, name, side, lean=4.0):
    """Points the striking arm back at the target on its strike key: the arm's yaw takes out whatever the body and
    torso turned by then, `lean` degrees across, so a twisted straight punch meets the target however much the builder
    exaggerated the turn (the second Void Fist review measured them 17-26 degrees wide)."""
    a = next(x for x in style.anims if x.name == "%s_%s" % (style.key, name))
    s = sgn(side)
    arm = side + "_arm"
    for n, (t, pose, ease, hold) in enumerate(a.keys):
        if abs(t - a.strike) > 1e-6:
            continue
        p = pose.copy()
        body = p.bones.get("body", {}).get("rot", (0.0, 0.0, 0.0))[1]
        torso = p.bones.get("torso", {}).get("rot", (0.0, 0.0, 0.0))[1]
        r = list(p.bones[arm]["rot"])
        r[1] = -(body + torso) + s * lean
        p.bones[arm]["rot"] = tuple(r)
        a.keys[n] = (t, p, ease, hold)


def whole_body(poses, side, wind_yaw=16.0, hit_yaw=16.0, pivot=14.0):
    """Suiryu's twist runs through the whole body, not the torso alone: the body wound back with the shoulders at the
    wind-up and turned through with them at the hit (the same way as the torso: punch() turns the torso -s at the
    wind-up and +s at the hit), the rear foot pivoting on the ball. The punching arm's yaw takes the extra turn back
    out, so the fist still meets the target. Kept within FOOT_PLANT_YAW so the planted feet don't sink."""
    wind, hit = poses
    s = sgn(side)
    arm, leg = side + "_arm", side + "_leg"
    return (wind.add(body=dict(rot=(0, -s * wind_yaw, 0))),
            hit.add(body=dict(rot=(0, s * hit_yaw, 0)), **{leg: (0, s * pivot, 0), arm: (0, -s * hit_yaw, 0)}))


vf = FlowStyle("void_fist", LOOSE, 16, LOOSE_BOUNCE, base_damage=2.9,
               poses={"loose": LOOSE, "coil": COIL, "root": ROOTED, "spin": SPIN})
STYLES.append(vf)
# --- Loose
vf.fmove("flick_jab", "jab", "loose", "loose", (3, 2, 4, 2), H(0, 8, 2.6, 90, 0.2, 8, 1, 0.25),
         punch(LOOSE, "left", twist=24, lean=8, height=-88, drive=-1.5))
vf.fmove("twisting_cross", "break", "loose", "coil", (8, 2, 6, 3), H(0, 17, 2.6, 100, 0.5, 12, 3, 0.6, lunge=0.3),
         whole_body(punch(LOOSE, "right", twist=60, lean=20, drive=-3.5), "right"))
vf.fmove("lazy_kick", "jab", "loose", "spin", (4, 2, 4, 2), H(0, 9, 2.8, 90, 0.4, 8, 1, 0.3),
         front_kick(LOOSE, "right", height=80, lean=-12), sink=False)
# the whole body wound the other way first, then unwound through the fist: the twist is the blow
vf.fmove("void_spiral", "finisher", "loose", "loose", (12, 3, 8, 5), H(0, 25, 2.8, 110, 1.2, 16, 4, 0.9, lunge=0.5, ender="splat"),
         (LOOSE(torso=(-6, 95, 0, -3), head=(0, -60, 0), right_arm=(-30, 10, 40, 124), left_arm=(-96, -40, -20, 30),
                left_leg=(-20, 0, -8, 30), right_leg=(16, 0, 6, 20)).add(body=dict(rot=(0, 18, 0), pos=(0, -1.4, 2.6))),
          LOOSE(torso=(32, -55, 0, 12), right_arm=(-92, 62, 6, 2), left_arm=(-36, -24, -10, 70)).add(
              body=dict(rot=(0, -16, 0), pos=(0, -2.4, -5.2)), right_leg=(0, -14, 0))))
# --- Coil
vf.fmove("coil_hook", "jab", "coil", "coil", (3, 2, 4, 2), H(0, 9, 2.5, 130, 0.3, 8, 2, 0.3),
         hook(COIL, "left", twist=44, lean=12), start=COIL)
vf.fmove("corkscrew", "break", "coil", "root", (8, 2, 6, 3), H(0, 19, 2.7, 100, 0.6, 12, 3, 0.7, lunge=0.4),
         (lambda w, h: (w, h.add(right_arm=(0, 0, 45))))(*whole_body(punch(COIL, "right", twist=70, lean=22, drive=-4), "right")),
         start=COIL)  # the corkscrew: the forearm rolls over as the fist lands
vf.fmove("coil_knee", "jab", "coil", "loose", (4, 2, 4, 2), H(0, 10, 2.2, 110, 0.4, 9, 2, 0.35),
         knee(COIL, "right"), start=COIL, sink=False)
vf.fmove("dragon_twist", "finisher", "coil", "loose", (12, 3, 8, 5), H(0, 26, 2.6, 100, 0.8, 16, 4, 1.0, lift=0.7, ender="launch"),
         anim=stomp_rise(COIL, "right", stomp=False, arm_hit=-140.0, rise_up=4.0))
# --- Root
vf.fmove("root_palm", "jab", "root", "root", (3, 2, 4, 2), H(0, 9, 2.4, 100, 0.3, 8, 1, 0.3),
         punch(ROOTED, "left", twist=20, lean=16, height=-80), start=ROOTED)
# the stomp: the foot raised high and driven into the ground, the whole body sinking behind it (the server cracks
# the ground round him on the hit, VoidFistStyle.shock)
vf.fmove("stomp", "break", "root", "root", (9, 2, 7, 4), H(0, 22, 2.4, 160, 0.2, 14, 4, 0.9),
         (ROOTED(torso=(-4, 0, 0, -2), right_leg=(-84, 0, 6, 96), left_arm=(-60, 30, -20, 60), right_arm=(-60, -30, 20, 60)).add(
             body=dict(pos=(0, 0.6, 0))),
          ROOTED(torso=(24, 0, 0, 10), right_leg=(-12, 0, 6, 24), left_arm=(-40, 20, -20, 40), right_arm=(-40, -20, 20, 40)).add(
             body=dict(pos=(0, -3.8, 0)))), start=ROOTED, sink=False)
# the twisting rising punch that follows the stomp (canon): the stomp plants the rear (right) foot, and the same side
# rises off it, the hips and shoulders unwinding together and the body rising out of the crouch as the fist comes up
# through the chin (VoidFistStyle: straight after a Stomp that landed it hits 1.25x, with a gold spiral). A break: the
# pair's payoff, not a jab.
vf.fmove("rising_dragon", "break", "root", "spin", (6, 2, 6, 3), H(0, 20, 2.4, 100, 0.7, 12, 3, 0.6, lift=0.6),
         anim=stomp_rise(ROOTED, "right", stomp=False, rise_up=4.0))
vf.fmove("root_breaker", "finisher", "root", "loose", (12, 3, 8, 5), H(0, 25, 2.5, 140, 0.6, 18, 4, 1.0, knockdown=True, ender="knockdown"),
         low_sweep(ROOTED, "right", depth=5.0), start=ROOTED, sink=False)
# Suiryu's third lesson: the stomp and the twisting rising punch as one blow, through any guard
vf.fmove("earth_splitter", "finisher", "root", "loose", (14, 3, 8, 5),
         H(0, 32, 2.6, 140, 1.4, 18, 5, 1.2, dmg=1.35, lift=0.8, guard_break=True, ender="launch"),
         anim=stomp_rise(ROOTED, "right", rise_up=5.0))
# --- Spin (spinning kicks; the air barrage leaves the ground)
vf.fmove("spin_kick", "jab", "spin", "spin", (4, 2, 4, 2), H(0, 10, 2.8, 140, 0.4, 9, 2, 0.35),
         roundhouse(SPIN, "right", height=84, turn=80), start=SPIN, sink=False)
vf.fmove("air_barrage", "break", "spin", "loose", (8, 8, 6, 3), H(0, 5, 2.8, 150, 0.1, 8, 1, 0.3, dmg=0.28),
         anim=kick_barrage(SPIN, 4), palms=4)
vf.fmove("heel_drop", "jab", "spin", "root", (5, 2, 5, 2), H(0, 12, 2.4, 90, 0.2, 10, 2, 0.4),
         (SPIN(torso=(-14, 0, 0, -4), right_leg=(-150, 0, 4, 0)), SPIN(torso=(24, 0, 0, 8), right_leg=(-30, 0, 4, 10)).add(
             body=dict(pos=(0, -2.2, -1)))), start=SPIN, sink=False)
vf.fmove("void_tempest", "finisher", "spin", "loose", (13, 7, 8, 5), H(0, 9, 2.8, 180, 0.9, 14, 4, 1.0, dmg=0.37, ender="launch"),
         anim=kick_barrage(SPIN, 3, lift=4.0, gather=1), palms=3, last_gather=1)
# --- Legs only (canon: against a weaker opponent he fights with his legs alone): the kicks that take Loose's and Coil's
# light and heavy (VoidFistStyle.deckOverride, with Suiryu's second lesson)
vf.fmove("snap_kick", "jab", "loose", "loose", (3, 2, 4, 2), H(0, 8, 2.7, 90, 0.3, 8, 1, 0.25),
         front_kick(LOOSE, "left", height=70, lean=-8), sink=False)
vf.fmove("switch_kick", "break", "loose", "coil", (8, 2, 6, 3), H(0, 17, 2.8, 120, 0.5, 12, 3, 0.6),
         roundhouse(LOOSE, "left", height=88, turn=90), sink=False)
vf.fmove("coil_roundhouse", "jab", "coil", "coil", (4, 2, 4, 2), H(0, 9, 2.7, 130, 0.3, 8, 2, 0.3),
         roundhouse(COIL, "right", height=60, turn=70), start=COIL, sink=False)
vf.fmove("corkscrew_kick", "break", "coil", "root", (8, 2, 6, 3), H(0, 19, 2.8, 100, 0.6, 12, 3, 0.7, lunge=0.4),
         hips(front_kick(COIL, "right", height=96, lean=-24), "right"), start=COIL, sink=False)
# the rest of Legs Only: every punch has a kick (VoidFistStyle.LEGS)
vf.fmove("root_kick", "jab", "root", "root", (3, 2, 4, 2), H(0, 9, 2.5, 100, 0.3, 8, 1, 0.3),
         front_kick(ROOTED, "left", height=50, lean=-6), start=ROOTED, sink=False)
vf.fmove("rising_heel", "break", "root", "spin", (6, 2, 6, 3), H(0, 20, 2.5, 100, 0.7, 12, 3, 0.6, lift=0.6),
         hips(front_kick(ROOTED, "right", height=124, lean=-30), "right"), start=ROOTED, sink=False)
CRESCENT = LOOSE(torso=(-10, 0, -20, 0), right_leg=(-112, 0, 30, 6), left_leg=(10, 0, -10, 30),
                 left_arm=(-50, 50, -30, 50), right_arm=(-40, -40, 30, 60))
vf.fmove("crescent_kick", "finisher", "loose", "loose", (12, 3, 8, 5), H(0, 25, 2.9, 140, 1.2, 16, 4, 0.9, lunge=0.5, ender="splat"),
         anim=spin_strike(LOOSE, CRESCENT, LOOSE(torso=(22, 40, 0, 8)), turn=-360, mid_turn=1.0), sink=False)
vf.fmove("dragon_kick", "finisher", "coil", "loose", (12, 3, 8, 5), H(0, 26, 2.7, 100, 0.8, 16, 4, 1.0, lift=0.8, ender="launch"),
         anim=leap_strike(COIL, COIL(torso=(30, 0, 0, 12)),
                          COIL(torso=(-24, 0, 0, -6), right_leg=(-160, 0, 6, 6), left_leg=(24, 0, -8, 40),
                               left_arm=(-40, 40, -30, 40), right_arm=(-30, -40, 30, 40)), rise=6.0, drive=-4.0))
# --- Openers outside a string (running: a darting kick, a flying knee) and the counter after a Hard Point
vf.fmove("darting_kick", "jab", "loose", "loose", (4, 2, 5, 2), H(0, 10, 3.0, 100, 0.4, 9, 2, 0.4, lunge=1.0),
         front_kick(LOOSE, "right", height=86, lean=-20), sink=False)
vf.fmove("flying_knee", "break", "loose", "root", (9, 3, 7, 4), H(0, 20, 3.0, 110, 0.9, 12, 3, 0.7, lunge=1.4),
         anim=leap_strike(LOOSE, LOOSE(torso=(30, 0, 0, 12)),
                          LOOSE(torso=(-6, 0, 0, 2), right_leg=(-110, 0, 6, 120), left_leg=(20, 0, -8, 30),
                                left_arm=(-60, 20, -20, 70), right_arm=(-60, -20, 20, 70)), rise=5.0, drive=-12.0))
# the counter after a parry: the lead forearm still raised where it took the blow (Hard Point), the rear fist driving
# through under it
vf.move("hard_return", (4, 2, 6, 2), H(4.0, 18, 2.4, 100, 0.7, 12, 3, 0.6),
        (lambda w, h: (w.add(left_arm=(-70, -10, -20, 70)), h))(*punch(LOOSE, "right", twist=50, lean=18, drive=-3)), end=LOOSE)
vf.move("return_kick", (4, 2, 6, 2), H(3.4, 18, 2.6, 100, 0.7, 12, 3, 0.6),
        hips(front_kick(LOOSE, "right", height=90, lean=-18), "right"), end=LOOSE)
for punch_name in ("twisting_cross", "corkscrew", "void_spiral", "hard_return"):
    aim(vf, punch_name, "right")

vf.position("loose", LOOSE, {"light": "flick_jab", "heavy": "twisting_cross", "third": "lazy_kick"}, "void_spiral",
            period=16, breathe=LOOSE_BOUNCE)
vf.position("coil", COIL, {"light": "coil_hook", "heavy": "corkscrew", "third": "coil_knee"}, "dragon_twist", period=40,
            breathe=dict(torso=(0, -4, 0, 1), right_arm=(-4, 0, 0, 4), body=dict(pos=(0, -0.3, 0))))
vf.position("root", ROOTED, {"light": "root_palm", "heavy": "stomp", "third": "rising_dragon"}, "root_breaker", period=48,
            breathe=dict(torso=(2, 0, 0, 1), body=dict(pos=(0, -0.4, 0))))
vf.position("spin", SPIN, {"light": "spin_kick", "heavy": "air_barrage", "third": "heel_drop"}, "void_tempest", period=20,
            breathe=dict(torso=(0, 6, 0, 0), body=dict(pos=(0, -0.5, 0))))

# ---------------------------------------------------------------------------------------------- Silent Killing
# Zabuza's art (docs/WAVE_SILENT_KILLING.md): Veil stands upright with the hands hidden in the sleeves, Fade is low and
# half gone, Behind stands at your back with the hands at neck height. Nothing is wound up big: the blade hand leaves the
# sleeve and is back in it. The server moves him behind on a Needle Step that lands (SilentKillingStyle).
VEIL = P(torso=(2, 4, 0, 1), head=(6, -4, 0), left_arm=(-46, 40, 0, 96), right_arm=(-50, -40, 0, 98),
         body=dict(pos=(0, -0.3, 0), rot=(0, 0, 0)), **legs((-4, 6, 6), (6, 6, 6)))
FADE = P(torso=(30, 24, 0, 12), head=(-22, -14, 0), left_arm=(-70, 34, -12, 86), right_arm=(24, -6, 18, 30),
         body=dict(pos=(0, -4.0, 0), rot=(0, 0, 0)), **legs((-32, 18, 62), (14, 18, 50)))
AT_BACK = P(torso=(10, 4, 0, 5), head=(4, -2, 0), left_arm=(-92, 22, -10, 72), right_arm=(-66, -18, 14, 104),
            body=dict(pos=(0, -1.0, 0), rot=(0, 0, 0)), **legs((-10, 10, 18), (12, 10, 18)))
STILL_AIR = dict(torso=(1, 0, 0, 0), body=dict(pos=(0, -0.2, 0)))

sk = FlowStyle("silent_killing", VEIL, 64, STILL_AIR, base_damage=2.9,
               poses={"veil": VEIL, "fade": FADE, "behind": AT_BACK})
STYLES.append(sk)


def draw_cut(stance, side="right", height=-88, twist=30, lean=8, drive=-2.0):
    """A cut with the edge of the hand drawn out of the opposite sleeve: from across the body to wide open."""
    s = sgn(side)
    arm = side + "_arm"
    wind = stance(**{"torso": (6, s * twist, 0, 3), arm: (-62, s * 62, 0, 104)})
    hit = stance(**{"torso": (lean, -s * twist, 0, 5), arm: (height, -s * 34, 0, 6)}).add(body=dict(pos=(0, -0.8, drive)))
    return wind, hit


# --- Veil
sk.fmove("sleeve_draw", "jab", "veil", "fade", (3, 2, 4, 2), H(0, 6, 2.6, 120, 0.2, 8, 1, 0.2), draw_cut(VEIL))
sk.fmove("needle_step", "break", "veil", "behind", (8, 2, 6, 3), H(0, 15, 3.0, 90, 0.1, 12, 3, 0.5, lunge=0.8),
         punch(VEIL, "right", twist=46, lean=24, height=-94, drive=-5.0))
sk.fmove("smoke_palm", "jab", "veil", "fade", (5, 2, 5, 3), H(0, 0, 2.6, 120, 0.2, 9, 1, 0.3, dmg=0.7),
         double_palm(VEIL, height=-70, lean=14, drive=-2.0, spread=16))
sk.fmove("crossing_draw", "finisher", "veil", "veil", (12, 3, 8, 5), H(0, 24, 2.8, 150, 1.0, 16, 4, 0.8, lunge=0.5, ender="splat"),
         (VEIL(torso=(14, 0, 0, 8), right_arm=(-60, 60, 0, 110), left_arm=(-60, -60, 0, 110)).add(body=dict(pos=(0, -2.0, 1.6))),
          VEIL(torso=(10, 0, 0, 4), right_arm=(-84, -48, 0, 4), left_arm=(-84, 48, 0, 4)).add(body=dict(pos=(0, -1.6, -4.4)))))
# --- Fade
sk.fmove("ghost_cut", "jab", "fade", "veil", (4, 2, 4, 2), H(0, 8, 2.8, 130, 0.2, 9, 2, 0.35),
         draw_cut(FADE, "right", height=-100, twist=40, lean=16, drive=-3.0), start=FADE)
sk.fmove("mist_sweep", "break", "fade", "fade", (9, 2, 7, 4), H(0, 20, 2.6, 150, 0.3, 14, 3, 0.6),
         low_sweep(FADE, "right", depth=5.0), start=FADE, sink=False)
sk.fmove("wire_trip", "jab", "fade", "veil", (6, 2, 6, 3), H(0, 15, 4.0, 80, 0.0, 14, 2, 0.4, knockdown=True),
         grab(FADE), start=FADE)
sk.fmove("undertow", "finisher", "fade", "veil", (12, 3, 8, 5), H(0, 25, 2.7, 140, 0.4, 18, 4, 0.9, knockdown=True, ender="knockdown"),
         low_sweep(FADE, "left", depth=6.0), start=FADE, sink=False)
# --- Behind
sk.fmove("hollow_rib", "jab", "behind", "behind", (4, 2, 4, 2), H(0, 9, 2.4, 100, 0.1, 9, 2, 0.3),
         punch(AT_BACK, "left", twist=22, lean=14, height=-72, drive=-1.5), start=AT_BACK)
sk.fmove("neck_chop", "break", "behind", "behind", (6, 2, 6, 3), H(0, 25, 2.4, 100, 0.2, 14, 3, 0.6),
         (AT_BACK(torso=(-4, -24, 0, -2), right_arm=(-150, -10, 20, 70)),
          AT_BACK(torso=(16, 22, 0, 8), right_arm=(-96, 24, 0, 12)).add(body=dict(pos=(0, -1.0, -1.6)))), start=AT_BACK)
sk.fmove("collar_throw", "break", "behind", "veil", (11, 3, 8, 5), H(0, 20, 2.2, 100, 1.4, 18, 4, 0.9, lift=0.5, knockdown=True),
         (AT_BACK(torso=(16, 0, 0, 8), right_arm=(-112, -16, 0, 20), left_arm=(-112, 16, 0, 20)),
          AT_BACK(torso=(34, 40, 0, 14), right_arm=(-40, -30, 0, 30), left_arm=(-40, 40, 0, 30)).add(body=dict(pos=(0, -2.4, 0)))),
         start=AT_BACK)
sk.fmove("spine_strike", "finisher", "behind", "veil", (10, 3, 8, 5), H(0, 25, 2.4, 100, 0.6, 18, 5, 1.0, dmg=1.1, ender="splat"),
         punch(AT_BACK, "right", twist=50, lean=22, height=-78, drive=-3.5), start=AT_BACK)
# --- the answer after a parry or a dodge: the hand that turned the blow goes on into the ribs
sk.move("return_needle", (4, 2, 6, 2), H(3.4, 16, 2.5, 100, 0.4, 12, 3, 0.5),
        punch(VEIL, "right", twist=36, lean=16, height=-84, drive=-3.0), end=VEIL)

sk.position("veil", VEIL, {"light": "sleeve_draw", "heavy": "needle_step", "third": "smoke_palm"}, "crossing_draw", period=64,
            breathe=STILL_AIR)
sk.position("fade", FADE, {"light": "ghost_cut", "heavy": "mist_sweep", "third": "wire_trip"}, "undertow", period=52,
            breathe=dict(torso=(2, 0, 0, 1), body=dict(pos=(0, -0.3, 0))))
sk.position("behind", AT_BACK, {"light": "hollow_rib", "heavy": "neck_chop", "third": "collar_throw"}, "spine_strike", period=44,
            breathe=dict(torso=(1, 0, 0, 1), right_arm=(-3, 0, 0, 3), body=dict(pos=(0, -0.2, 0))))

# ---------------------------------------------------------------------------------------------- Gentle Fist
# The Hyūga's palm art (docs/WAVE_BOTH_EYES.md): low, side-on, open hands, always turning round the other fighter and
# never jumping away. A palm travels a short straight way out of a big round step. Three positions:
#   Field: the long low stance at the edge of the circle, lead palm low in the line, rear palm high behind the head;
#   Circle: side-on and walking round them, both hands turning like a wheel;
#   Heart: inside their arms, upright, the two palms close to the chest.
# Palms close chakra points; which ones a move goes for is GentleFistStyle's (Knee Gate: legs, Wrist Gate: arms,
# Temple Gate: head, Heart Gate: chest; the others land where you look). The bar is the trigram under the feet.
FIELD = P(torso=(12, 46, 0, 8), head=(-6, -30, 0), left_arm=(-66, -34, -6, 20), right_arm=(-138, -34, 22, 62),
          left_leg=(-46, 0, -16, 58), right_leg=(38, 0, 18, 52), body=dict(pos=(0, -3.6, 0)))
ROUND = P(torso=(10, 58, 0, 6), head=(-4, -42, 0), left_arm=(-92, -46, -8, 34), right_arm=(-70, 18, 10, 78),
          left_leg=(-24, 0, -18, 46), right_leg=(22, 0, 20, 44), body=dict(pos=(0, -2.8, 0)))
HEART = P(torso=(8, 8, 0, 6), head=(-2, -4, 0), left_arm=(-84, 10, -8, 62), right_arm=(-60, -10, 10, 96),
          left_leg=(-26, 0, -8, 40), right_leg=(20, 0, 10, 36), body=dict(pos=(0, -2.0, 0)))
# A whole turn has to be made standing up: a sunk body that turns would push its feet through the floor.
TALL_ROUND = ROUND(left_leg=(-14, 0, -14, 20), right_leg=(12, 0, 16, 18)).add(body=dict(pos=(0, 2.8, 0)))

gf = FlowStyle("gentle_fist", FIELD, 68, dict(torso=(1, 0, 0, 1), left_arm=(-2, 0, 0, 3), body=dict(pos=(0, -0.2, 0))), base_damage=2.6,
               poses={"field": FIELD, "circle": ROUND, "heart": HEART})
STYLES.append(gf)


def gate_palm(stance, side, height=-90, twist=30, lean=14, drive=-3.0, low=0.0, turn=0.0, wrist=0.0, stride=1.0):
    """A Gentle Fist palm: the hand is drawn back beside the ribs, palm up, while the foot on its side circles in, then goes
    out in one short straight line with the heel of the hand first and the whole low body behind it. `turn`: the hips come
    round as it lands (degrees), `wrist`: how far the hand rolls over."""
    s = sgn(side)
    arm, guard = side + "_arm", other(side) + "_arm"
    wind = stance(**dict({"torso": (lean - 6, -s * twist * 0.9, 0, 9), arm: (-28, s * 24, -s * 20, 122), guard: (-96, -s * 12, s * 6, 22)},
                         **water_step(side, "lift", stride))).add(body=dict(pos=(0, -0.6 - low * 0.4, 0.8)))
    hit = stance(**dict({"torso": (lean, s * twist, 0, 6), arm: (height, -s * twist * 0.85, s * wrist, 0), guard: (-54, s * 20, s * 16, 104)},
                        **water_step(side, "plant", stride))).add(body=dict(pos=(0, -low, drive), rot=(0, s * turn, 0)))
    return wind, hit


def rising_heel_palm(stance, side):
    """Up under the chin with the heel of the hand: out of the crouch, the body rising with it."""
    s = sgn(side)
    arm, guard = side + "_arm", other(side) + "_arm"
    wind = stance(**{"torso": (22, -s * 20, 0, 12), arm: (4, s * 8, -s * 10, 96), guard: (-90, s * 8, s * 6, 60)}).add(body=dict(pos=(0, -2.6, 0.4)))
    hit = stance(**{"torso": (-10, s * 20, 0, -3), arm: (-150, -s * 8, 0, 6), guard: (-40, s * 20, s * 14, 100)}).add(body=dict(pos=(0, 1.6, -1.8)))
    return wind, hit


def palm_wheel(name, period):
    """The Rotation (HyugaTechniques): up on the balls of the feet, both arms out with the palms open, the whole body turning.
    A quarter turn a key (SPIN_KEY_STEP); loops as long as the dome stands."""
    from motion import Anim
    pose = P(torso=(4, 0, 0, 0), head=(-4, 0, 0), left_arm=(-20, 0, -74, 12), right_arm=(-20, 0, 74, 12), **legs((-10, 8, 14), (10, 8, 14)))
    anim = Anim(name, period, loop=True)
    for i in range(5):
        anim.key(period * i / 4.0, full(pose.add(body=dict(rot=(0, -90.0 * i, 0), pos=(0, -0.6 + 0.3 * (i % 2), 0))), pose), "linear")
    return anim


def open_field(stance):
    """64 Palms begins: both hands sweep one great circle, low and wide, and stop with one palm at the ground and one at the
    sky. You are inside the field. The palm that opens it goes out along the way (OPEN_FIELD hits as the hands come round)."""
    from motion import Anim, hold_for

    def build(name, t):
        w, a, r = t
        anim = Anim(name, w + a + r, timing=t)
        high = stance(torso=(-4, 0, 0, -2), left_arm=(-156, 24, -14, 14), right_arm=(-156, -24, 14, 14))
        wide = stance(torso=(8, 20, 0, 5), left_arm=(-88, 66, -30, 10), right_arm=(-88, -66, 30, 10)).add(body=dict(pos=(0, -0.8, 0)))
        out = stance(torso=(18, -10, 0, 8), left_arm=(-90, -8, -4, 0), right_arm=(-90, 8, 4, 0)).add(body=dict(pos=(0, -1.4, -3.4)))
        set_ = stance(torso=(16, 62, 0, 10), head=(-8, -46, 0), left_arm=(-34, -30, -10, 8), right_arm=(-158, -30, 20, 26)).add(body=dict(pos=(0, -1.6, 0)))
        anim.key(0, full(stance, set_))
        anim.key(w * 0.36, high, "easeInOutSine")
        anim.key(w * 0.72, wide, "easeInOutSine")
        anim.snapkey(w, out, hold=hold_for(a))
        anim.key(w + a + r * 0.6, set_, "easeOutCubic")
        anim.key(w + a + r, full(stance, set_), "easeInOutSine")
        return anim
    return build


def hyuga_arts():
    """The techniques' own motions (HyugaTechniques, GentleGates): what the hands do while the chakra does the rest."""
    from motion import Anim, hold_for
    base = P(torso=(16, 0, 0, 8), head=(-10, 0, 0), left_arm=(-60, 10, -10, 40), right_arm=(-60, -10, 10, 40), **legs((-26, 10, 34), (20, 10, 26)))
    low = dict(pos=(0, -1.8, 0))

    def pose(**kw):
        return base.add(body=low).add(**kw) if kw else base.add(body=low)

    def arms(left, right, turn=0, lean=0, drop=0.0):
        """The two arms as they are (not added), the trunk turned with them, the head left looking on."""
        return P(torso=(16 + lean, turn, 0, 8), head=(-10 - lean, -turn, 0), left_arm=left, right_arm=right,
                 **legs((-26, 10, 34), (20, 10, 26))).add(body=dict(pos=(0, -1.8 + drop, 0)))

    out = []
    # the net: one arm always cutting across while the other comes round behind it, high, low, high
    net = Anim("gentle_fist_protective", 12, loop=True)
    cuts = [arms((-150, 40, -20, 10), (-70, -50, 20, 20), 28), arms((-86, -44, 0, 6), (-34, 24, 40, 16), -26, 4, -0.4),
            arms((-30, 30, -46, 14), (-152, -36, 16, 8), -34), arms((-74, 48, -20, 18), (-88, 44, 0, 6), 24, 4, -0.4)]
    for i in range(5):
        net.key(12 * i / 4.0, full(cuts[i % 4], cuts[0]), "easeInOutSine" if i else "linear")
    out.append(net)
    # a wave of the 64 Palms: four palms, left right left right, the shoulders throwing them
    wave = Anim("gentle_fist_wave", 12)
    left = arms((-92, -6, 0, 0), (-62, -22, 16, 96), -34, 4, -0.3)
    right = arms((-62, 22, -16, 96), (-92, 6, 0, 0), 34, 4, -0.3)
    wave.key(0, full(pose(), pose()))
    for i, at in enumerate((2, 4.2, 6.4, 8.6)):
        wave.key(at, full(left if i % 2 == 0 else right, pose()), "easeOutCubic")
    wave.key(12, full(pose(), pose()), "easeInOutSine")
    out.append(wave)
    # the Air Palm: the hand drawn back to the hip, the whole line of the body behind it, held out while the air flies
    air = Anim("gentle_fist_air_palm", 14)
    air.key(0, full(pose(), pose()))
    air.key(3, full(arms((-84, 14, -8, 14), (34, -18, 22, 112), 46, -6), pose()), "easeInOutSine")
    air.snapkey(5, full(arms((26, 26, -34, 60), (-92, 4, 2, 0), -34, 6, -0.6), pose()), hold=5)
    air.key(14, full(pose(), pose()), "easeInOutSine")
    out.append(air)
    # the Twin Lions: the fists cross at the heart, drop, and come up open as the heads form over them
    lions = Anim("gentle_fist_lions", 22)
    crossed = arms((-78, -36, 6, 92), (-78, 36, -6, 92), 0, -8, 0.6)
    dropped = arms((-6, 20, -30, 26), (-6, -20, 30, 26), 0, 14, -1.0)
    raised = arms((-58, 34, -34, 44), (-58, -34, 34, 44), 0, -4, -1.2)
    lions.key(0, full(pose(), pose()))
    lions.key(6, full(crossed, pose()), "easeInOutSine")
    lions.key(11, full(dropped, pose()), "easeInCubic")
    lions.key(15, full(raised, pose()), "easeOutCubic")
    lions.key(18, full(raised.add(left_arm=(-3, 2, -2, 4), right_arm=(-3, -2, 2, 4)), pose()), "easeInOutSine")
    lions.key(22, full(pose(), pose()), "easeInOutSine")
    out.append(lions)
    # a Gentle Gate: palms together at the heart, then pressed slowly down and apart with the breath
    gate = Anim("gentle_fist_gate", 16)
    together = P(torso=(2, 0, 0, 2), head=(8, 0, 0), left_arm=(-62, -30, 4, 78), right_arm=(-62, 30, -4, 78), **legs((-8, 8, 12), (6, 8, 10)))
    pressed = P(torso=(-4, 0, 0, -4), head=(-12, 0, 0), left_arm=(-10, 6, -26, 10), right_arm=(-10, -6, 26, 10), **legs((-12, 8, 18), (10, 8, 16)))
    gate.key(0, full(together, together))
    gate.key(5, full(together.add(body=dict(pos=(0, 0.3, 0))), together), "easeInOutSine")
    gate.key(11, full(pressed.add(body=dict(pos=(0, -0.9, 0))), together), "easeInOutSine")
    gate.key(16, full(pressed.add(body=dict(pos=(0, -0.6, 0))), together), "easeInOutSine")
    out.append(gate)
    return out


def lids(name, up):
    """The far view: sitting back on the heels, two fingers at the brow, quite still."""
    from motion import Anim
    pose = P(torso=(6, 0, 0, 4), head=(4, 0, 0), left_arm=(-58, 30, -8, 96), right_arm=(-126, -22, 10, 112),
             **legs((-24, 8, 40), (16, 8, 34))).add(body=dict(pos=(0, -1.8, 0)))
    anim = Anim(name, up, loop=True)
    anim.key(0, full(pose, pose))
    anim.key(up / 2.0, full(pose.add(torso=(1.5, 0, 0, 1), body=dict(pos=(0, -0.2, 0))), pose), "easeInOutSine")
    anim.key(up, full(pose, pose), "easeInOutSine")
    return anim


def seal_hand(name, ticks):
    """The main house's hand: a half sign before the chest, then the palm goes down on a forehead and stays there. Nothing
    hurried in it, and the face doesn't change."""
    from motion import Anim
    legs_ = legs((-6, 3, 6), (8, 4, 6))
    rest = P(torso=(2, 0, 0, 1), head=(4, 0, 0), left_arm=(-10, 0, -4, 12), right_arm=(-8, 0, 4, 10), **legs_)
    sign = P(torso=(3, 6, 0, 1), head=(10, 0, 0), left_arm=(-62, 34, 0, 96), right_arm=(-40, -10, 4, 60), **legs_)
    reach = P(torso=(12, -14, 0, 5), head=(20, 0, 0), left_arm=(-64, 36, 0, 98), right_arm=(-84, -6, 0, 6), **legs_).add(body=dict(pos=(0, 0, -1.0)))
    press = reach.add(torso=(3, 0, 0, 2), right_arm=(6, 0, 0, 2), head=(4, 0, 0))
    anim = Anim(name, ticks)
    anim.key(0, full(rest, rest))
    anim.key(8, full(sign, rest), "easeInOutSine")
    anim.key(16, full(sign.add(torso=(1, 0, 0, 0)), rest), "easeInOutSine")
    anim.key(26, full(reach, rest), "easeInOutSine")
    anim.key(32, full(press, rest), "easeOutCubic")
    for i in range(int((ticks - 50) / 6)):
        anim.key(38 + i * 6, full(press.add(right_arm=(1.2 if i % 2 else -1.2, 0, 0, 0)), rest), "easeInOutSine")
    anim.key(ticks - 10, full(reach, rest), "easeInOutSine")
    anim.key(ticks, full(rest, rest), "easeInOutSine")
    return anim


# --- Field
gf.fmove("first_palm", "jab", "field", "field", (3, 2, 4, 2), H(0, 9, 3.0, 90, 0.12, 8, 1, 0.22, pierce=0.5),
         gate_palm(FIELD, "left", twist=26, lean=16, height=-88), sink=False)
gf.fmove("opening_palm", "break", "field", "heart", (8, 2, 6, 3), H(0, 17, 3.0, 100, 0.2, 12, 3, 0.5, pierce=0.6, lunge=0.4),
         gate_palm(FIELD, "right", twist=48, lean=20, drive=-5.0, low=0.6), sink=False)
gf.fmove("willow_step", "jab", "field", "circle", (4, 2, 4, 2), H(0, 8, 3.0, 130, 0.1, 9, 1, 0.22, pierce=0.5),
         anim=circle_palm(FIELD, "right", twist=40, lean=14, wide=True))
gf.fmove("falling_mountain", "finisher", "field", "field", (12, 3, 8, 5), H(0, 26, 3.0, 100, 1.9, 16, 4, 0.95, pierce=0.7, lunge=0.5, ender="splat"),
         stepping(double_palm(FIELD, height=-90, lean=22, drive=-6)))
# --- Circle
gf.fmove("turning_palm", "jab", "circle", "circle", (3, 2, 4, 2), H(0, 9, 3.0, 110, 0.1, 8, 1, 0.22, pierce=0.5),
         gate_palm(ROUND, "right", twist=40, lean=14), start=ROUND, sink=False)
gf.fmove("knee_gate", "break", "circle", "field", (8, 2, 6, 3), H(0, 16, 2.8, 120, 0.1, 13, 3, 0.45, pierce=0.6),
         anim=circle_palm(ROUND, "left", twist=34, lean=20, low=4.5, height=-46), start=ROUND, sink=False)
gf.fmove("wrist_gate", "jab", "circle", "heart", (3, 2, 5, 2), H(0, 9, 2.8, 100, 0.1, 9, 2, 0.25, pierce=0.5),
         (ROUND(torso=(4, 40, 0, 2), right_arm=(-148, -20, 14, 40)), ROUND(torso=(18, 18, 0, 10), right_arm=(-72, 16, 0, 10)).add(body=dict(pos=(0, -0.8, -2.0)))),
         start=ROUND)
gf.fmove("turning_heaven", "finisher", "circle", "field", (12, 4, 8, 5), H(0, 24, 3.0, 360, 1.4, 16, 4, 0.9, pierce=0.7, ender="knockdown", knockdown=True),
         anim=spin_strike(TALL_ROUND, TALL_ROUND(torso=(6, 0, 0, 2), left_arm=(-24, 0, -78, 6), right_arm=(-24, 0, 78, 6)),
                          TALL_ROUND(torso=(18, 60, 0, 10), left_arm=(-60, -50, 0, 60), right_arm=(-60, 40, 0, 80)), turn=-360, mid_turn=1.0), sink=False)
# --- Heart
gf.fmove("needle_palms", "jab", "heart", "heart", (3, 6, 4, 2), H(0, 4, 2.6, 90, 0.04, 8, 1, 0.16, dmg=0.42, pierce=0.5),
         anim=palm_flurry(HEART, 3), palms=3)
gf.fmove("heart_gate", "break", "heart", "field", (7, 2, 7, 3), H(0, 18, 2.6, 80, 0.3, 14, 4, 0.55, pierce=0.7),
         gate_palm(HEART, "right", twist=36, lean=12, height=-84, drive=-2.6, wrist=40, stride=0.7), start=HEART, sink=False)
gf.fmove("temple_gate", "jab", "heart", "circle", (4, 2, 5, 2), H(0, 11, 2.6, 90, 0.2, 10, 2, 0.3, pierce=0.5, lift=0.1),
         rising_heel_palm(HEART, "left"), start=HEART, sink=False)
gf.fmove("hollow_breath", "finisher", "heart", "field", (12, 3, 8, 5), H(0, 28, 2.8, 90, 2.2, 18, 5, 1.0, pierce=0.8, ender="splat"),
         (HEART(torso=(-6, -26, 0, 0), left_arm=(-40, 4, -10, 116), right_arm=(-62, -14, 14, 118)).add(body=dict(pos=(0, -1.6, 1.4))),
          HEART(torso=(18, 10, 0, 8), left_arm=(-104, -8, -4, 0), right_arm=(-72, -14, 4, 0), **water_step("left", "plant")).add(body=dict(pos=(0, -1.4, -4.6)))),
         start=HEART)
# --- Running in, a palm for somebody three to five blocks off (it is thrown when nobody is nearer), and the answer
gf.fmove("gliding_gate", "jab", "field", "circle", (4, 2, 5, 2), H(0, 10, 3.2, 100, 0.2, 9, 2, 0.3, pierce=0.5, lunge=0.9),
         gate_palm(FIELD, "left", twist=34, lean=24, drive=-7.0, low=0.8, stride=1.15), sink=False)
gf.fmove("long_palm", "break", "field", "heart", (9, 3, 7, 4), H(0, 20, 3.2, 100, 0.4, 12, 3, 0.6, pierce=0.6, lunge=1.3),
         stepping(double_palm(FIELD, lean=26, drive=-7)))
gf.fmove("far_palm", "break", "field", "field", (12, 2, 7, 4), H(0, 14, 5.2, 60, 0.9, 11, 2, 0.4, pierce=0.5),
         gate_palm(FIELD, "right", twist=52, lean=10, drive=-3.0, wrist=20), sink=False)
gf.fmove("open_field", "finisher", "field", "field", (16, 3, 9, 5), H(0, 20, 3.4, 140, 0.0, 30, 5, 0.6, pierce=0.7, guard_break=True),
         anim=open_field(FIELD), sink=False)
gf.move("turned_palm", (4, 2, 6, 2), H(3.4, 18, 2.8, 120, 0.5, 13, 3, 0.55, pierce=0.6),
        gate_palm(ROUND, "right", twist=52, lean=16, drive=-3.6), end=FIELD)

gf.position("field", FIELD, {"light": "first_palm", "heavy": "opening_palm", "third": "willow_step"}, "falling_mountain", period=68,
            breathe=circling_hands(5, 8, bend=5, sway=2))
gf.position("circle", ROUND, {"light": "turning_palm", "heavy": "knee_gate", "third": "wrist_gate"}, "turning_heaven", period=44,
            breathe=circling_hands(12, 16, bend=9, sway=5))
gf.position("heart", HEART, {"light": "needle_palms", "heavy": "heart_gate", "third": "temple_gate"}, "hollow_breath", period=52,
            breathe=circling_hands(6, 8, bend=6, sway=2))


def write_all():
    u.write({"light": "untrained/jab", "heavy": "untrained/cross", "forward_light": "lunge_jab", "forward_heavy": "running_swing"},
            "push_off",
            {"footwork": "upright", "rhythm": "steady", "move_speed": 1.0,
             "guard": {"type": "standard", "keep": 0.25}, "dodge": {"kind": "step", "speed": 0.9, "iframes": 5}},
            {"required": False}, npc_weight=0,
            extra=u.flow_block(4, "", {"color": "#FFFFFF", "kind": "none"}, untrained=True))
    g.write({"light": "fang_rake", "heavy": "dirty_step", "forward_light": "hunting_lunge", "forward_heavy": "running_fang"},
            "stream_redirect",
            {"footwork": "low", "rhythm": "fast", "move_speed": 1.08,
             "guard": {"type": "standard", "keep": 0.3},
             "dodge": {"kind": "slide", "speed": 1.15, "ticks": 9, "iframes": 6, "lift": 0.0}},
            {"required": True, "watch": 0.0, "scroll": 0}, npc_weight=1, npc=dict(min_class="C"), taijutsu=0,
            extra=g.flow_block(5, "void_fist", {"color": "#9A0A0A", "kind": "claw"}, resource="hunger"))
    ws.write({"light": "ripple_palm", "heavy": "river_turn", "forward_light": "gliding_palm", "forward_heavy": "surging_palms"},
             "redirect_palm",
             {"footwork": "upright", "rhythm": "steady", "move_speed": 1.0,
              "guard": {"type": "counter", "parry_window": 1.4, "keep": 0.3},
              "dodge": {"kind": "sway", "speed": 0.9, "iframes": 6}},
             {"required": True, "watch": 0.0, "scroll": 0}, npc_weight=2, npc=dict(min_class="C"), taijutsu=0,
             extra=ws.flow_block(5, "strong_fist", {"color": "#4FA8FF", "kind": "palm"}, resource="flow"))
    vf.write({"light": "flick_jab", "heavy": "twisting_cross", "forward_light": "darting_kick", "forward_heavy": "flying_knee"},
             "hard_return",
             {"footwork": "upright", "rhythm": "fast", "move_speed": 1.05,
              "guard": {"type": "parry", "parry_window": 0.8, "keep": 0.3},
              "dodge": {"kind": "step", "speed": 1.05, "iframes": 5}},
             {"required": True, "watch": 0.0, "scroll": 0}, npc_weight=1, npc=dict(min_class="C"), taijutsu=0,
             extra=vf.flow_block(5, "silent_killing", {"color": "#E6D7A8", "kind": "fist"}, resource="torque"))
    sk.write({"light": "sleeve_draw", "heavy": "needle_step", "forward_light": "sleeve_draw", "forward_heavy": "needle_step"},
             "return_needle",
             {"footwork": "low", "rhythm": "steady", "move_speed": 1.05, "strike": {"backstab": 1.5},
              "guard": {"type": "standard", "keep": 0.3},
              "dodge": {"kind": "slide", "speed": 1.1, "iframes": 6}},
             {"required": True, "watch": 0.015, "scroll": 3}, npc_weight=1, npc=dict(min_class="C"), taijutsu=0,
             extra=sk.flow_block(5, "water_stream", {"color": "#6058B0", "kind": "palm"}, resource="shadow"))
    gf.write({"light": "first_palm", "heavy": "opening_palm", "forward_light": "gliding_gate", "forward_heavy": "long_palm"},
             "turned_palm",
             {"footwork": "low", "rhythm": "steady", "move_speed": 1.0,
              "guard": {"type": "counter", "parry_window": 1.2, "keep": 0.25},
              "dodge": {"kind": "slide", "speed": 0.95, "iframes": 6}},
             {"required": False}, npc_weight=0, taijutsu=0,
             extra=dict(gf.flow_block(5, "strong_fist", {"color": "#9CC8FF", "kind": "palm"}, resource="trigram"), byakugan=True))


if __name__ == "__main__":
    write_all()
    for st in STYLES:
        for a in st.stance_anims(stance_set):
            a.write()
        if st is g:
            for a in stance_set("garou_awakened", AWAKENED, 56, AWAKENED_BREATHE, (), g.lead):
                a.write()
        if st is ws:
            circling_hands(8, 12, bend=8, sway=2)("guard_water_stream", WS_GUARD, 40).write()
        if st is gf:
            palm_wheel("gentle_fist_rotation", 6).write()
            lids("gentle_fist_far_view", 60).write()
            seal_hand("caged_bird_hand", 100).write()
            for a in hyuga_arts():
                a.write()
        for a in st.anims:
            a.write()
        print("wrote %s: %d moves, %d positions" % (st.key, len(st.moves), len(st.positions)))
