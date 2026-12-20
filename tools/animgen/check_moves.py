#!/usr/bin/env python3
"""Checks the combat data against the animations (run from the repo root after the generators):
every move's animation exists, lasts the move and has its strike marker on the hit tick (the
windup); every style's openers, routes, variants, counter and stance animations exist.
The game test AnimationGameTests.strikePosesLandOnTheHitTick checks the same in the game."""
import glob
import json
import os
import sys

MOVES = "src/main/resources/data/noirm/combat/moves"
STYLES = "src/main/resources/data/noirm/combat/styles"
ANIMS = "src/main/resources/assets/noirm/player_animation"

anims = {}
for f in glob.glob(os.path.join(ANIMS, "*.json")):
    for name, a in json.load(open(f)).get("animations", {}).items():
        anims[name] = a
moves = {}
for f in glob.glob(os.path.join(MOVES, "*", "*.json")):
    moves["noirm:" + os.path.relpath(f, MOVES)[:-5]] = json.load(open(f))

# CombatSystem.MAX_HITSTOP: the engine clamps longer freezes anyway, and
# CombatRebuildGameTests.fasterTimings fails on them, so catch them here, before the game runs.
MAX_HITSTOP = 5
# the styles built from scratch in the redesign (gen_flow_styles.py); the older styles go away with it
# (read from the data: every style with a flow block, so a new style is checked the day it lands; a fixed list here
# missed Void Fist's first commit)
FLOW_STYLES = {os.path.basename(f)[:-5] for f in glob.glob(os.path.join(STYLES, "*.json")) if "flow" in json.load(open(f))}
# held poses, not follow-throughs (gen_flow_styles.HELD_POSES): Stone in the Stream's laid palm outlasts the chain cut
HELD_POSES = {"noirm:water_stream/stone_in_stream"}
# the least a flow-style follow-through gets after the strike is released (ticks), so it reads as a motion, not a
# one-tick pop (follow_by_cancel spreads a squeezed recovery up to the cut, so it never needs less)
MIN_FOLLOW_TICKS = 1.5

bad = []
for mid, m in sorted(moves.items()):
    if m.get("hit", {}).get("hitstop", 0) > MAX_HITSTOP:
        bad.append("%s: hit-stop %d is over the cap of %d (CombatSystem.MAX_HITSTOP)" % (mid, m["hit"]["hitstop"], MAX_HITSTOP))
    t = m["timing"]
    total = t["windup"] + t["active"] + t["recovery"]
    for k, target in list(m.get("next", {}).items()) + list(m.get("variants", {}).items()):
        if target not in moves:
            bad.append("%s routes %s to missing %s" % (mid, k, target))
    if "animation" not in m:
        continue
    name = m["animation"].split(":")[1]
    a = anims.get(name)
    if a is None:
        bad.append("%s: no animation %s" % (mid, name))
        continue
    length = a["animation_length"] * 20
    if abs(length - total) > 0.01:
        bad.append("%s: %s lasts %.1f ticks, the move %d" % (mid, name, length, total))
    if "strike" not in a:
        bad.append("%s: %s has no strike marker" % (mid, name))
    elif abs(a["strike"] * 20 - t["windup"]) > 0.01:
        bad.append("%s: %s strikes at %.1f, the hit lands at %d" % (mid, name, a["strike"] * 20, t["windup"]))
    elif a.get("strike_hold", 0) * 20 < 1 - 0.01:
        # the game test strikePosesLandOnTheHitTick wants every strike pose held a full tick
        bad.append("%s: %s holds its strike pose %.2f ticks, under 1" % (mid, name, a.get("strike_hold", 0) * 20))
    if mid.split(":")[1].split("/")[0] in FLOW_STYLES and 0 < t["cancel_after"] < t["recovery"] and mid not in HELD_POSES:
        # the redesign's styles: the follow-through (the palm's circle closing) is posed before a chained move cuts
        # in, cancel_after ticks into the recovery, or nobody sees it in a string (gen_flow_styles.follow_by_cancel)
        stamps = sorted({float(k) * 20 for b in a["bones"].values() for ch in b.values() if isinstance(ch, dict) for k in ch})
        cut = t["windup"] + t["active"] + t["cancel_after"]
        if len(stamps) > 1 and stamps[-2] > cut + 0.01:
            bad.append("%s: %s poses its follow-through at %.2f ticks, after a chain cuts in at %d"
                       % (mid, name, stamps[-2], cut))
        release = t["windup"] + t["active"]
        if len(stamps) > 1 and stamps[-2] > release and stamps[-2] - release < min(MIN_FOLLOW_TICKS, t["cancel_after"]) - 0.01:
            bad.append("%s: %s's follow-through lands %.2f ticks after the strike is released, under %.1f"
                       % (mid, name, stamps[-2] - release, min(MIN_FOLLOW_TICKS, t["cancel_after"])))
    palms = m.get("flow", {}).get("palms", 1)
    if palms > 1:
        # a many-palm move: the animation snaps a palm out on every beat the game lands one (combat.MoveFlow.beatAt:
        # an even beat apart, the last "last_gather" ticks later), so what you see is what hits
        active = t["active"]
        gather = min(m["flow"].get("last_gather", 0), max(0, active - palms))
        beat = (active - gather) / float(palms)
        snaps = set()
        for bone in a["bones"].values():
            for stamp, frame in bone.get("rotation", {}).items():
                if frame.get("easing") == "snap":
                    snaps.add(round(float(stamp) * 20, 2))
        for i in range(palms):
            at = t["windup"] + i * beat + (gather if i == palms - 1 else 0)
            if not any(abs(at - s) < 0.06 for s in snaps):
                bad.append("%s: %s snaps no palm at %.2f ticks, where the game lands palm %d" % (mid, name, at, i + 1))
# A flow-style move starts and ends square to the target: its body turn at the first and last keys is a whole number of
# turns. A stance pose with no body turn of its own picked up the strike's turn (full(stance, hit)) and every roundhouse
# began and ended facing 70-90 degrees away (the first Void Fist review).
for mid, m in sorted(moves.items()):
    if mid.split(":")[1].split("/")[0] not in FLOW_STYLES:
        continue
    a = anims.get(m.get("animation", "").split(":")[-1])
    rot = a and a["bones"].get("body", {}).get("rotation", {})
    if rot:
        keys = sorted(rot.items(), key=lambda kv: float(kv[0]))
        for where, (stamp, frame) in (("starts", keys[0]), ("ends", keys[-1])):
            v = frame["vector"] if isinstance(frame, dict) else frame
            off = [x for x in v if abs(((x + 180.0) % 360.0) - 180.0) > 0.5]
            if off:
                bad.append("%s: its animation %s turned %s off square to the target" % (mid, where, v))
# Feet stay planted only while the body turns under 20 degrees (HumanoidAnimator.plantFeet drops the planting past 0.35
# rad): a flow-style key that crouches (body down) while turned further sinks both feet through the floor (the second
# Void Fist review: Earth Splitter's coil). Spins and leaps are off the ground (body up) and exempt.
FOOT_PLANT_YAW = 20.5
FOOT_SINK_PX = 1.5  # a pixel or so of sink under a pivoting kick doesn't show


def _lerp_channel(ch, t):
    ks = sorted((float(k) * 20, (v["vector"] if isinstance(v, dict) else v)) for k, v in ch.items())
    if not ks:
        return None
    if t <= ks[0][0]:
        return ks[0][1]
    for (t0, v0), (t1, v1) in zip(ks, ks[1:]):
        if t0 <= t <= t1:
            f = 0.0 if t1 == t0 else (t - t0) / (t1 - t0)
            return [a + (b - a) * f for a, b in zip(v0, v1)]
    return ks[-1][1]


for mid, m in sorted(moves.items()):
    if mid.split(":")[1].split("/")[0] not in FLOW_STYLES:
        continue
    a = anims.get(m.get("animation", "").split(":")[-1])
    body = a and a["bones"].get("body", {})
    if not body or "rotation" not in body or "position" not in body:
        continue
    for stamp, frame in body["rotation"].items():
        t = float(stamp) * 20
        yaw = (frame["vector"] if isinstance(frame, dict) else frame)[1]
        off = abs(((yaw + 180.0) % 360.0) - 180.0)
        pos = _lerp_channel(body["position"], t)
        if off > FOOT_PLANT_YAW and pos is not None and pos[1] < -FOOT_SINK_PX:
            bad.append("%s: at %.1f ticks the body is down %.1f px and turned %.0f degrees: the feet sink (keep it within %d)"
                       % (mid, t, -pos[1], off, int(FOOT_PLANT_YAW)))
for f in glob.glob(os.path.join(STYLES, "*.json")):
    s = json.load(open(f))
    sid = os.path.basename(f)[:-5]
    for k, v in s["openers"].items():
        if v not in moves:
            bad.append("%s opens %s with missing %s" % (sid, k, v))
    if "counter" in s and s["counter"] not in moves:
        bad.append("%s: missing counter %s" % (sid, s["counter"]))
    for kind, st in s.get("stances", {}).items():
        if st["animation"].split(":")[1] not in anims:
            bad.append("%s: missing stance %s" % (sid, st["animation"]))
# The redesign's flow styles: every deck move, finisher and position exists, every move's "from" / "to" is one
# of its style's positions, and breaks and finishers hold their wind-up pose (N28, gen_flow_styles.ANTIC_HOLD).
ANTIC_HOLD = 2.0


def antic_hold(a, strike):
    """The longest hold on any key before the strike (the wind-up pose), in ticks."""
    best = 0.0
    for bone in a["bones"].values():
        for stamp, frame in bone.get("rotation", {}).items():
            if float(stamp) * 20 < strike - 0.01:
                best = max(best, frame.get("hold", 0.0) * 20)
    return best


for f in glob.glob(os.path.join(STYLES, "*.json")):
    s = json.load(open(f))
    flow = s.get("flow")
    if not flow:
        continue
    sid = os.path.basename(f)[:-5]
    ids = [p["id"] for p in flow["positions"]]
    if not ids:
        bad.append("%s: a flow style with no positions" % sid)
    for p in flow["positions"]:
        for load in [p] + ([p["mode"]] if "mode" in p else []):
            if load["stance"].split(":")[1] not in anims:
                bad.append("%s/%s: missing stance %s" % (sid, p["id"], load["stance"]))
            for slot, mid in list(load["deck"].items()) + [("finisher", load.get("finisher"))]:
                if mid is None:
                    continue
                if mid not in moves:
                    bad.append("%s/%s: %s is a missing move %s" % (sid, p["id"], slot, mid))
                elif "flow" not in moves[mid]:
                    bad.append("%s/%s: %s %s has no flow block" % (sid, p["id"], slot, mid))
    prefix = "noirm:%s/" % sid
    for mid, m in moves.items():
        if not mid.startswith(prefix) or "flow" not in m:
            continue
        fl = m["flow"]
        for k in ("from", "to"):
            if k in fl and fl[k] not in ids:
                bad.append("%s: flow %s %s is not a position of %s" % (mid, k, fl[k], sid))
        if fl.get("weight", "jab") != "jab":
            a = anims.get(m["animation"].split(":")[1])
            if a is not None and antic_hold(a, m["timing"]["windup"]) < ANTIC_HOLD - 0.01:
                bad.append("%s: a %s must hold its wind-up %d ticks (N28)" % (mid, fl["weight"], ANTIC_HOLD))
# no elbow bends backwards in the redesigned styles' animations, keys or anything the client plays between them
# (motion.py clamps the keys; the snap's overshoot and a catmull-rom curve can still dip between them)
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from motion import channel_keys, min_between_keys, sample_keys  # noqa: E402  (the client's own sampling)


MAX_EASED_TURN = 180  # degrees a tick an eased (not snapped) arm move may turn at its peak
FLOW_ANIM_PREFIXES = tuple(FLOW_STYLES) + tuple("stance_" + s for s in FLOW_STYLES) + tuple("guard_" + s for s in FLOW_STYLES)
for name, a in sorted(anims.items()):
    if not name.startswith(FLOW_ANIM_PREFIXES):
        continue
    for bone, b in a.get("bones", {}).items():
        if "arm" not in bone:
            continue
        rot = {t: k for t, k in b.get("rotation", {}).items() if t.replace(".", "", 1).isdigit()}
        # a held key ends where the move to the next begins: that end counts as a key too
        stamps = sorted(set([float(t) for t in rot]
                            + [float(t) + k.get("hold", 0) for t, k in rot.items() if isinstance(k, dict) and k.get("hold", 0) > 0]))
        gaps = [(b2 - a2, a2) for a2, b2 in zip(stamps, stamps[1:])]
        tight = [g for g in gaps if 0 < g[0] < 0.5 / 20 - 1e-6]
        if tight:
            bad.append("%s: %s has keys %.2f ticks apart at %.2fs (a pop: spread them at least half a tick)"
                       % (name, bone, tight[0][0] * 20, tight[0][1]))
        # an eased move (not a snap) turns no faster than this at its peak, rotation or bend, as the client plays it
        # (an easeOutCubic starts three times faster than its average). A move's first segment is left out: the
        # client fades a move in over its first ticks (HumanoidAnimator.ACTION_FADE_IN), so it never plays at speed
        # (only a move that fades in at the client's full fade-in: never a looping stance or guard, nor a move with a
        # short blend_in of its own)
        faded = not a.get("loop") and float(a.get("blend_in", 1.0)) * 20 >= 1.0
        for kind in ("rotation", "bend"):
            keys = channel_keys(b.get(kind) or {})
            for (t0, _, _, _), (t1, _, ease, snap) in zip(keys, keys[1:]):
                if (t0 <= 0 and faded) or snap > 0 or (ease or "").lower() == "snap" or t1 <= t0:
                    continue
                step, prev, peak = (t1 - t0) / 40, sample_keys(keys, t0), 0.0
                for n in range(1, 41):
                    cur = sample_keys(keys, t0 + step * n)
                    peak = max(peak, max(abs(x - y) for x, y in zip(cur, prev)) / step)
                    prev = cur
                if peak > MAX_EASED_TURN:
                    bad.append("%s: %s %s turns %.0f degrees a tick at its peak at %.2fs (over %d: a pop; snap it,"
                               " ease it gentler or give it time)" % (name, bone, kind, peak, t0 / 20, MAX_EASED_TURN))
                    break
        low = min_between_keys(b.get("bend", {}))
        if low is not None and low[0] < -0.05:
            bad.append("%s: %s bends backwards (%.1f) at %.2fs, as the client plays it" % (name, bone, low[0], low[1]))
# Water Stream holds the line with his eyes through the guard, the Redirect and Eddy: the gaze the client shows (the
# head's own yaw plus what HumanoidAnimator leaves of the torso's, HEAD_STABILISE 0.7) stays within 8 degrees of ahead
for name in ("guard_water_stream", "stance_water_stream_eddy", "water_stream_redirect_palm"):
    a = anims.get(name)
    if a is None:
        bad.append("%s: missing (the gaze check)" % name)
        continue
    head, torso = channel_keys(a["bones"].get("head", {}).get("rotation") or {}), channel_keys(a["bones"].get("torso", {}).get("rotation") or {})
    for t in sorted({k[0] for k in head + torso}):
        gaze = (sample_keys(head, t) or [0, 0, 0])[1] + 0.3 * (sample_keys(torso, t) or [0, 0, 0])[1]
        if abs(gaze) > 8:
            bad.append("%s: the gaze is %.0f degrees off the line at %.2fs" % (name, gaze, t / 20))
            break
print("\n".join(bad) if bad else "all %d moves line up with their animations" % len(moves))
sys.exit(1 if bad else 0)
