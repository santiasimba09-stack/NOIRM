"""Writes the weapon movesets: data/noirm/combat/moves/<moveset>/*.json and the
styles data/noirm/combat/styles/weapon_*.json. Run from the repository root:

    python3 tools/weapongen/gen_moves.py

Tune numbers here (or edit the JSON directly and stop running this script). The fields are
explained in CombatMove.java; animation ids are the lead's player_animation files.
"""
import json
import os

ROOT = "src/main/resources/data/noirm/combat"


def compact(obj):
    return json.dumps(obj).replace("{", "{ ").replace("}", " }")


# ---------------------------------------------------------------------------------------------
# The 2026-11 combat rebuild (docs/COMBAT_DESIGN.md, "Combat animation rebuild"). The numbers in the
# move() calls below are the old ones; pace() makes every move faster on the way out:
#   windup: 1-2 stay, longer ones x0.75 (3->2, 4->3, 6->4, 8->6, 11->8)
#   recovery x0.7 (at least 3), cancel_after x0.6 (at least 1), hit-stop one tick shorter (heavies 3-4).
# Each moveset also gets: longer strings (EXTRA_NEXT), enders and guard breaks (FLAGS), sub-stance
# variants (VARIANTS), sub-stances (STANCES) and a dodge counter (<moveset>/counter).


def pace(timing, hitstop):
    w, a, r, c = timing
    w2 = w if w <= 2 else int(w * 0.75 + 0.5)
    r2 = max(3, int(r * 0.7 + 0.5))
    c2 = max(1, int(c * 0.6 + 0.5))
    hs = max(1, hitstop - 1) if hitstop <= 4 else (3 if hitstop == 5 else 4)
    return (w2, a, r2, c2), hs


# Longer strings: extra routes added to a move's own (the last hit of each string is an ender).
EXTRA_NEXT = {
    "kunai/slash_2": {"light": "kunai/backhand_2"},
    "kunai/backhand_2": {"light": "kunai/finishing_stab", "heavy": "kunai/rising_cut"},
    "staff/spin": {"light": "staff/overhead"},
    "staff/return_sweep": {"light": "staff/spin", "heavy": "staff/thrust", "launcher": "staff/rising_sweep"},
    "sword/cross": {"light": "sword/thrust", "heavy": "sword/finishing_slash"},
    "sword/thrust": {"light": "sword/finishing_slash", "heavy": "sword/rising"},
    "tanto/flurry": {"light": "tanto/stab"},
    "tanto/cut_3": {"light": "tanto/flurry", "heavy": "tanto/stab", "launcher": "tanto/rising"},
    "katana/cut_2": {"light": "katana/thrust", "heavy": "katana/finisher"},
    "katana/thrust": {"light": "katana/finisher", "heavy": "katana/rising"},
    "greatsword/return_sweep": {"light": "greatsword/spin", "heavy": "greatsword/cleave", "launcher": "greatsword/drag"},
    "greatsword/spin": {"light": "greatsword/cleave"},
    "tonfa/hook_l": {"light": "tonfa/spin_strike", "heavy": "tonfa/hammer"},
    "tonfa/spin_strike": {"light": "tonfa/hammer"},
    "spear/thrust_2": {"light": "spear/sweep", "heavy": "spear/lunge_thrust"},
    "spear/sweep": {"light": "spear/return", "launcher": "spear/vault"},
    "claws/rake_3": {"light": "claws/maul", "heavy": "claws/shred"},
    "claws/maul": {"light": "claws/shred", "heavy": "claws/rising"},
    "fan/snap_back": {"light": "fan/flourish", "heavy": "fan/gust"},
    "fan/flourish": {"light": "fan/gust", "launcher": "fan/rising"},
}
# Enders (launch / knockdown / splat) and guard breaks.
FLAGS = {
    "kunai/finishing_stab": {"ender": "splat"}, "kunai/rising_cut": {"ender": "launch"},
    "staff/overhead": {"ender": "knockdown", "guard_break": True}, "staff/rising_sweep": {"ender": "launch"},
    "staff/thrust": {"ender": "splat"},
    "sword/finishing_slash": {"ender": "splat", "guard_break": True}, "sword/rising": {"ender": "launch"},
    "tanto/flurry": {"ender": "splat"}, "tanto/stab": {"guard_break": True}, "tanto/rising": {"ender": "launch"},
    "katana/finisher": {"ender": "knockdown", "guard_break": True}, "katana/rising": {"ender": "launch"},
    "katana/iaido": {"ender": "splat"},
    "greatsword/cleave": {"ender": "knockdown", "guard_break": True}, "greatsword/spin": {"ender": "splat"},
    "greatsword/rising": {"ender": "launch"},
    "tonfa/hammer": {"ender": "knockdown", "guard_break": True}, "tonfa/uppercut": {"ender": "launch"},
    "spear/lunge_thrust": {"ender": "splat", "guard_break": True}, "spear/vault": {"ender": "launch"},
    "claws/shred": {"ender": "splat", "guard_break": True}, "claws/rising": {"ender": "launch"},
    "fan/gust": {"ender": "splat", "guard_break": True}, "fan/rising": {"ender": "launch"},
}
# The move that comes out instead in a sub-stance (aggressive: pressing; defensive: a guarded answer;
# low: crouching).
VARIANTS = {
    "kunai/slash": {"low": "kunai/rising_cut", "defensive": "kunai/backhand"},
    "kunai/stab": {"aggressive": "kunai/finishing_stab"},
    "staff/sweep": {"low": "staff/rising_sweep", "defensive": "staff/thrust"},
    "staff/thrust": {"aggressive": "staff/overhead"},
    "sword/slash": {"defensive": "sword/cross"},
    "sword/thrust": {"aggressive": "sword/finishing_slash"},
    "tanto/slash": {"low": "tanto/rising", "aggressive": "tanto/cut_2"},
    "tanto/stab": {"defensive": "tanto/cut_3"},
    "katana/slash": {"defensive": "katana/thrust"},
    "katana/iaido": {"aggressive": "katana/finisher"},
    "greatsword/sweep": {"defensive": "greatsword/spin"},
    "greatsword/cleave": {"aggressive": "greatsword/charge"},
    "tonfa/jab_l": {"low": "tonfa/uppercut", "aggressive": "tonfa/jab_r"},
    "tonfa/spin_strike": {"defensive": "tonfa/hook_l"},
    "spear/thrust": {"low": "spear/vault", "defensive": "spear/sweep"},
    "spear/sweep": {"aggressive": "spear/lunge_thrust"},
    "claws/rake": {"low": "claws/rising", "aggressive": "claws/rake_back"},
    "claws/maul": {"defensive": "claws/rake_3"},
    "fan/snap": {"defensive": "fan/flourish"},
    "fan/gust": {"aggressive": "fan/glide"},
}


# Heavy weapons keep going through a light hit while they wind up and strike (Effects.armour: that share is shrugged off).
ARMOURED = ("greatsword/", "hammer/", "shark/", "greatfan/")
# The great blades gather themselves longer than pace() leaves them; a trained swordsman gets that back (WeaponFeel.windup).
GATHER = {"greatsword/sweep": 7, "greatsword/return_sweep": 7, "greatsword/cleave": 10, "greatsword/spin": 8, "greatsword/rising": 8}


def move(path, anim, timing, hit, nxt=None, paced=False):
    if not paced:
        timing, hit["hitstop"] = pace(timing, hit["hitstop"])
    timing = (GATHER.get(path, timing[0]),) + tuple(timing[1:])
    hit.update(FLAGS.get(path, {}))
    hit["hitstop"] = min(5, hit["hitstop"])  # CombatSystem.MAX_HITSTOP (WeaponFeel.GREAT_HITSTOP comes on top for great weapons)
    nxt = dict(nxt or {})
    for k, v in EXTRA_NEXT.get(path, {}).items():
        nxt[k] = v
    variants = VARIANTS.get(path)
    w, a, r, c = timing
    lines = ["{",
             f'  "animation": "noirm:{anim}",',
             '  "timing": ' + compact({"windup": w, "active": a, "recovery": r, "cancel_after": c}) + ",",
             '  "hit": ' + compact(hit) + ("," if nxt or variants else "")]
    if nxt:
        lines.append('  "next": ' + compact({k: "noirm:" + v for k, v in nxt.items()}) + ("," if variants else ""))
    armoured = path.startswith(ARMOURED) and not path.endswith("counter")
    if variants:
        lines.append('  "variants": ' + compact({k: "noirm:" + v for k, v in variants.items()}) + ("," if armoured else ""))
    if armoured:
        lines[-1] += "" if lines[-1].endswith(",") else ","
        lines.append('  "effects": { "armour": 0.25 }')
    lines.append("}")
    out = os.path.join(ROOT, "moves", path + ".json")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w") as f:
        f.write("\n".join(lines) + "\n")


def H(damage, posture, rng, arc, kb, hitstun, hitstop, shake, lunge=0, lift=0, **extra):
    h = {"damage": damage, "posture": posture, "range": rng, "arc": arc, "knockback": kb}
    if lift:
        h["lift"] = lift
    if lunge:
        h["lunge"] = lunge
    h.update({"hitstun": hitstun, "hitstop": hitstop, "shake": shake})
    h.update(extra)
    return h


# Sub-stances per moveset (each has its own stance animation, stance_<moveset>_<kind>).
STANCES = {
    "kunai": ("aggressive", "defensive", "low"), "staff": ("aggressive", "defensive", "low"),
    "sword": ("aggressive", "defensive"), "tanto": ("aggressive", "defensive", "low"),
    "katana": ("aggressive", "defensive"), "greatsword": ("aggressive", "defensive"),
    "tonfa": ("aggressive", "defensive", "low"), "spear": ("aggressive", "defensive", "low"),
    "claws": ("aggressive", "defensive", "low"), "fan": ("aggressive", "defensive"),
}


def style(name, openers):
    key = name[len("weapon_"):]
    stances = {"neutral": {"animation": "noirm:stance_" + key, "switch": 2}}
    for kind in STANCES.get(key, ()):
        stances[kind] = {"animation": "noirm:stance_%s_%s" % (key, kind), "switch": 2}
    d = {"openers": {k: "noirm:" + v for k, v in openers.items()}, "npc_weight": 0, "playable": False,
         "stances": stances, "counter": "noirm:%s/counter" % key}
    with open(os.path.join(ROOT, "styles", name + ".json"), "w") as f:
        f.write(json.dumps(d, indent=2) + "\n")


# Kunai: fast, short cuts; a stab finisher. (Back + heavy with a kunai throws it instead.)
move("kunai/slash", "kunai_slash", (2, 2, 5, 2), H(3, 8, 2.4, 100, 0.1, 6, 1, 0.2, lunge=0.25), {"light": "kunai/backhand", "heavy": "kunai/stab"})
move("kunai/backhand", "kunai_backhand", (2, 2, 6, 2), H(3, 8, 2.4, 110, 0.15, 6, 1, 0.2, lunge=0.2), {"light": "kunai/slash_2", "heavy": "kunai/stab"})
move("kunai/slash_2", "kunai_slash_2", (3, 2, 7, 3), H(3.5, 10, 2.5, 110, 0.2, 7, 2, 0.3, lunge=0.25), {"light": "kunai/finishing_stab", "heavy": "kunai/finishing_stab"})
move("kunai/backhand_2", "kunai_backhand_2", (2, 2, 6, 2), H(3.5, 10, 2.4, 110, 0.2, 7, 2, 0.3, lunge=0.25))
move("kunai/finishing_stab", "kunai_finishing_stab", (5, 2, 12, 7), H(6.5, 24, 2.7, 50, 0.9, 14, 5, 0.7, lunge=0.5, pierce=0.2), {"light": "kunai/slash"})
move("kunai/stab", "kunai_stab", (4, 2, 9, 5), H(5, 16, 2.7, 50, 0.5, 10, 3, 0.4, lunge=0.4, pierce=0.2), {"light": "kunai/slash", "heavy": "kunai/finishing_stab"})
move("kunai/rising_cut", "kunai_rising_cut", (5, 3, 10, 6), H(4, 14, 2.5, 100, 0.1, 20, 4, 0.6, lunge=0.2, lift=0.7), {"light": "kunai/slash"})
move("kunai/lunging_stab", "kunai_lunging_stab", (5, 2, 10, 6), H(5, 16, 3.0, 50, 0.6, 10, 4, 0.5, lunge=0.9, pierce=0.2), {"light": "kunai/backhand"})

# Staff: wide sweeps, reach, a spinning finisher and an overhead smash.
move("staff/sweep", "staff_sweep", (5, 3, 9, 5), H(4.5, 14, 3.6, 160, 0.6, 9, 3, 0.4, lunge=0.2), {"light": "staff/return_sweep", "heavy": "staff/overhead"})
move("staff/return_sweep", "staff_return_sweep", (5, 3, 9, 5), H(4.5, 14, 3.6, 160, 0.6, 9, 3, 0.4, lunge=0.2), {"light": "staff/spin", "heavy": "staff/thrust"})
move("staff/spin", "staff_spin", (7, 5, 12, 8), H(6, 25, 3.6, 360, 1.1, 14, 5, 0.7), {"light": "staff/sweep"})
move("staff/thrust", "staff_thrust", (6, 2, 10, 6), H(6, 22, 4.2, 40, 1.0, 12, 4, 0.6, lunge=0.3), {"light": "staff/sweep", "heavy": "staff/overhead"})
move("staff/overhead", "staff_overhead", (9, 3, 12, 7), H(8, 32, 3.8, 70, 0.4, 20, 6, 0.9, knockdown=True))
move("staff/rising_sweep", "staff_rising_sweep", (6, 3, 10, 6), H(4.5, 15, 3.4, 120, 0.1, 20, 4, 0.6, lift=0.75), {"light": "staff/sweep"})
move("staff/lunging_thrust", "staff_lunging_thrust", (6, 2, 10, 6), H(6, 22, 4.2, 40, 1.0, 12, 4, 0.6, lunge=0.8), {"light": "staff/sweep"})

# Sword (ninjatō and vanilla swords): solid slashes, a thrust, a rising cut.
move("sword/slash", "sword_slash", (4, 2, 8, 4), H(5, 14, 3.0, 120, 0.25, 8, 3, 0.35, lunge=0.3), {"light": "sword/cross", "heavy": "sword/thrust"})
move("sword/cross", "sword_cross", (4, 2, 9, 4), H(5, 14, 3.0, 120, 0.3, 8, 3, 0.35, lunge=0.25), {"light": "sword/finishing_slash", "heavy": "sword/thrust"})
move("sword/finishing_slash", "sword_finishing_slash", (6, 3, 12, 7), H(7, 24, 3.1, 150, 0.9, 14, 5, 0.7, lunge=0.35), {"light": "sword/slash"})
move("sword/thrust", "sword_thrust", (6, 2, 10, 6), H(7, 20, 3.4, 40, 0.7, 12, 4, 0.6, lunge=0.5, pierce=0.25), {"light": "sword/slash", "heavy": "sword/finishing_slash"})
move("sword/rising", "sword_rising", (6, 3, 10, 6), H(5.5, 16, 3.0, 100, 0.1, 20, 4, 0.6, lunge=0.2, lift=0.75), {"light": "sword/slash"})
move("sword/dash_thrust", "sword_dash_thrust", (6, 2, 10, 6), H(7, 20, 3.4, 40, 0.7, 12, 4, 0.6, lunge=0.9, pierce=0.25), {"light": "sword/cross"})

# Dodge counters: a 1-tick wind-up cut thrown from behind or beside the enemy (CombatSystem). Written
# with their final timing (pace() leaves a 1-tick wind-up alone).
for key, dmg, rng in (("kunai", 4.5, 2.6), ("staff", 5.5, 3.6), ("sword", 6, 3.0), ("tanto", 4.5, 2.6), ("katana", 7.5, 3.3),
                      ("greatsword", 9, 4.0), ("tonfa", 4.5, 2.4), ("spear", 6, 4.6), ("claws", 4.5, 2.5), ("fan", 4.5, 2.7)):
    move(key + "/counter", key + "_counter", (1, 2, 9, 5), H(dmg, 20, rng, 140, 0.6, 13, 4, 0.6, lunge=0.2), {"light": {
        "kunai": "kunai/slash", "staff": "staff/sweep", "sword": "sword/slash", "tanto": "tanto/slash", "katana": "katana/slash",
        "greatsword": "greatsword/sweep", "tonfa": "tonfa/jab_l", "spear": "spear/thrust", "claws": "claws/rake", "fan": "fan/snap"}[key]})

style("weapon_kunai", {"light": "kunai/slash", "heavy": "kunai/stab", "launcher": "kunai/rising_cut",
                       "forward_light": "kunai/lunging_stab", "forward_heavy": "kunai/lunging_stab", "back_light": "kunai/backhand"})
style("weapon_staff", {"light": "staff/sweep", "heavy": "staff/thrust", "launcher": "staff/rising_sweep",
                       "forward_heavy": "staff/lunging_thrust", "back_light": "staff/butt", "back_heavy": "staff/spin"})
style("weapon_sword", {"light": "sword/slash", "heavy": "sword/thrust", "launcher": "sword/rising",
                       "forward_light": "sword/dash_thrust", "forward_heavy": "sword/dash_thrust", "back_heavy": "sword/finishing_slash"})


# ---------------------------------------------------------------------------------------------
# v0.13 blades: seven movesets with clearly different feels. Their animations are written by
# tools/weapongen/swordplay.py (timed from these files; run it after this script).

# Tantō: the fastest blade. Tiny wind-ups, short reach; the heavy is a stab (a tantō in the back
# cuts 1.6x, see BladeEvents), the dash a shadow-step stab.
move("tanto/slash", "tanto_slash", (2, 2, 4, 2), H(2.5, 7, 2.4, 100, 0.1, 5, 1, 0.15, lunge=0.3), {"light": "tanto/cut_2", "heavy": "tanto/stab"})
move("tanto/cut_2", "tanto_cut_2", (2, 2, 4, 2), H(2.5, 7, 2.4, 110, 0.15, 5, 1, 0.15, lunge=0.25), {"light": "tanto/cut_3", "heavy": "tanto/stab"})
move("tanto/cut_3", "tanto_cut_3", (2, 2, 5, 2), H(3, 8, 2.5, 110, 0.2, 6, 2, 0.25, lunge=0.3), {"light": "tanto/flurry", "heavy": "tanto/flurry"})
move("tanto/flurry", "tanto_flurry", (4, 3, 10, 6), H(5, 20, 2.6, 90, 0.7, 12, 4, 0.5, lunge=0.5), {"light": "tanto/slash"})
move("tanto/stab", "tanto_stab", (5, 2, 9, 5), H(5.5, 16, 2.7, 40, 0.4, 10, 3, 0.4, lunge=0.5, pierce=0.3), {"light": "tanto/slash", "heavy": "tanto/flurry"})
move("tanto/rising", "tanto_rising", (4, 3, 9, 5), H(3.5, 12, 2.4, 100, 0.1, 18, 3, 0.5, lunge=0.2, lift=0.7), {"light": "tanto/slash"})
move("tanto/shadow_step", "tanto_shadow_step", (4, 2, 9, 5), H(5, 14, 3.0, 50, 0.4, 10, 3, 0.4, lunge=1.1, pierce=0.3), {"light": "tanto/cut_2"})

# Katana: two hands, slower, every cut lands hard; the heavy is a drawing cut (iaido) that slips
# 35% through a guard.
move("katana/slash", "katana_slash", (5, 2, 9, 5), H(6, 16, 3.2, 120, 0.3, 9, 3, 0.4, lunge=0.3), {"light": "katana/cut_2", "heavy": "katana/thrust"})
move("katana/cut_2", "katana_cut_2", (5, 2, 9, 5), H(6, 16, 3.2, 120, 0.35, 9, 3, 0.4, lunge=0.3), {"light": "katana/finisher", "heavy": "katana/thrust"})
move("katana/finisher", "katana_finisher", (7, 3, 13, 8), H(9, 28, 3.3, 90, 0.9, 16, 6, 0.8, lunge=0.4), {"light": "katana/slash"})
move("katana/iaido", "katana_iaido", (8, 2, 12, 7), H(9, 26, 3.6, 140, 0.6, 14, 6, 0.8, lunge=0.8, pierce=0.35), {"light": "katana/slash"})
move("katana/thrust", "katana_thrust", (6, 2, 10, 6), H(7.5, 20, 3.6, 40, 0.7, 12, 4, 0.6, lunge=0.5, pierce=0.3), {"light": "katana/slash", "heavy": "katana/finisher"})
move("katana/rising", "katana_rising", (6, 3, 10, 6), H(6, 16, 3.1, 100, 0.1, 20, 4, 0.6, lunge=0.2, lift=0.8), {"light": "katana/slash"})
move("katana/dash_cut", "katana_dash_cut", (7, 2, 11, 6), H(8, 22, 3.6, 60, 0.6, 12, 5, 0.7, lunge=1.0, pierce=0.3), {"light": "katana/cut_2"})

# Nodachi (greatsword): slow, huge, wide. 200-degree sweeps that clear a crowd, a full spin, an
# overhead cleave that floors; every hit also shoves (BladeEvents CLEAVE).
move("greatsword/sweep", "greatsword_sweep", (8, 3, 12, 7), H(8, 22, 4.0, 200, 0.9, 12, 5, 0.7, lunge=0.2), {"light": "greatsword/return_sweep", "heavy": "greatsword/cleave"})
move("greatsword/return_sweep", "greatsword_return", (8, 3, 12, 7), H(8, 22, 4.0, 200, 0.9, 12, 5, 0.7, lunge=0.2), {"light": "greatsword/spin", "heavy": "greatsword/cleave"})
move("greatsword/spin", "greatsword_spin", (10, 5, 14, 9), H(10, 32, 4.0, 360, 1.3, 16, 6, 0.9), {"light": "greatsword/sweep"})
move("greatsword/cleave", "greatsword_cleave", (11, 3, 15, 9), H(12, 40, 4.2, 60, 0.5, 24, 8, 1.0, knockdown=True))
move("greatsword/rising", "greatsword_rising", (9, 3, 13, 8), H(8, 24, 3.8, 120, 0.1, 22, 5, 0.8, lift=0.85), {"light": "greatsword/sweep"})
move("greatsword/charge", "greatsword_charge", (9, 3, 13, 8), H(9, 26, 4.2, 100, 1.0, 14, 6, 0.8, lunge=1.0), {"light": "greatsword/return_sweep"})

# Tonfa: both arms, quick alternating blunt blows; every blow crushes the guard (+8 posture).
move("tonfa/jab_l", "tonfa_jab_l", (2, 2, 4, 2), H(2.5, 10, 2.3, 70, 0.2, 5, 1, 0.2, lunge=0.25), {"light": "tonfa/jab_r", "heavy": "tonfa/spin_strike"})
move("tonfa/jab_r", "tonfa_jab_r", (2, 2, 4, 2), H(2.5, 10, 2.3, 70, 0.2, 5, 1, 0.2, lunge=0.25), {"light": "tonfa/hook_l", "heavy": "tonfa/spin_strike"})
move("tonfa/hook_l", "tonfa_hook_l", (3, 2, 5, 3), H(3, 12, 2.3, 110, 0.3, 6, 2, 0.3, lunge=0.2), {"light": "tonfa/hammer", "heavy": "tonfa/hammer"})
move("tonfa/hammer", "tonfa_hammer", (5, 2, 10, 6), H(5.5, 26, 2.4, 80, 0.8, 14, 5, 0.7, lunge=0.3), {"light": "tonfa/jab_l"})
move("tonfa/spin_strike", "tonfa_spin_strike", (5, 3, 10, 6), H(5, 22, 2.6, 140, 0.7, 10, 4, 0.5, lunge=0.3), {"light": "tonfa/jab_l", "heavy": "tonfa/hammer"})
move("tonfa/uppercut", "tonfa_uppercut", (4, 2, 9, 5), H(3.5, 14, 2.3, 80, 0.1, 18, 3, 0.5, lift=0.75), {"light": "tonfa/jab_l"})
move("tonfa/rush", "tonfa_rush", (4, 2, 9, 5), H(4, 16, 2.8, 70, 0.6, 10, 3, 0.4, lunge=0.9), {"light": "tonfa/jab_r"})

# Yari (spear): the longest reach (thrusts to 4.8-5.2 blocks), narrow thrusts, a wide shaft sweep.
move("spear/thrust", "spear_thrust", (5, 2, 8, 5), H(5, 14, 4.8, 30, 0.6, 9, 3, 0.4, lunge=0.3, pierce=0.2), {"light": "spear/thrust_2", "heavy": "spear/sweep"})
move("spear/thrust_2", "spear_thrust_2", (5, 2, 8, 5), H(5, 14, 4.8, 30, 0.6, 9, 3, 0.4, lunge=0.3, pierce=0.2), {"light": "spear/lunge_thrust", "heavy": "spear/sweep"})
move("spear/lunge_thrust", "spear_lunge_thrust", (7, 2, 12, 7), H(8, 24, 5.2, 30, 1.1, 14, 5, 0.7, lunge=0.6, pierce=0.3), {"light": "spear/thrust"})
move("spear/sweep", "spear_sweep", (7, 3, 11, 7), H(5.5, 20, 4.4, 180, 0.9, 10, 4, 0.6, lunge=0.1), {"light": "spear/thrust", "heavy": "spear/lunge_thrust"})
move("spear/vault", "spear_vault", (6, 3, 10, 6), H(5, 16, 4.2, 90, 0.1, 20, 4, 0.6, lift=0.8), {"light": "spear/thrust"})
move("spear/charge", "spear_charge", (6, 2, 11, 6), H(7, 20, 5.0, 30, 1.0, 12, 4, 0.6, lunge=1.1, pierce=0.3), {"light": "spear/thrust_2"})

# Tekko-kagi (claws): fast rakes from both hands; every rake makes the target bleed (BladeEvents).
move("claws/rake", "claws_rake", (2, 2, 4, 2), H(2.5, 8, 2.4, 110, 0.1, 5, 1, 0.2, lunge=0.3), {"light": "claws/rake_back", "heavy": "claws/maul"})
move("claws/rake_back", "claws_rake_back", (2, 2, 4, 2), H(2.5, 8, 2.4, 110, 0.1, 5, 1, 0.2, lunge=0.25), {"light": "claws/rake_3", "heavy": "claws/maul"})
move("claws/rake_3", "claws_rake_3", (3, 2, 5, 3), H(3, 9, 2.4, 120, 0.2, 6, 2, 0.3, lunge=0.3), {"light": "claws/shred", "heavy": "claws/shred"})
move("claws/shred", "claws_shred", (4, 3, 10, 6), H(5, 20, 2.5, 140, 0.6, 12, 4, 0.5, lunge=0.4), {"light": "claws/rake"})
move("claws/maul", "claws_maul", (5, 2, 9, 5), H(5.5, 18, 2.5, 100, 0.4, 11, 3, 0.5, lunge=0.4), {"light": "claws/rake", "heavy": "claws/shred"})
move("claws/rising", "claws_rising", (4, 3, 9, 5), H(3.5, 12, 2.4, 100, 0.1, 18, 3, 0.5, lift=0.75), {"light": "claws/rake"})
move("claws/pounce", "claws_pounce", (5, 2, 10, 6), H(5, 16, 3.2, 80, 0.5, 10, 4, 0.5, lunge=1.1), {"light": "claws/rake_back"})

# Tessen (iron war fan): quick snaps, a spinning flourish, a heavy gust that blows the target away.
move("fan/snap", "fan_snap", (2, 2, 5, 2), H(3, 10, 2.6, 100, 0.2, 6, 1, 0.2, lunge=0.25), {"light": "fan/snap_back", "heavy": "fan/gust"})
move("fan/snap_back", "fan_snap_back", (2, 2, 5, 2), H(3, 10, 2.6, 100, 0.2, 6, 1, 0.2, lunge=0.2), {"light": "fan/flourish", "heavy": "fan/gust"})
move("fan/flourish", "fan_flourish", (4, 3, 10, 6), H(4.5, 18, 2.7, 360, 0.8, 12, 4, 0.5), {"light": "fan/snap"})
move("fan/gust", "fan_gust", (6, 2, 10, 6), H(4.5, 16, 3.0, 130, 1.6, 10, 4, 0.5, lift=0.2), {"light": "fan/snap"})
move("fan/rising", "fan_rising", (4, 3, 9, 5), H(3.5, 12, 2.6, 100, 0.1, 18, 3, 0.5, lift=0.8), {"light": "fan/snap"})
move("fan/glide", "fan_glide", (4, 2, 9, 5), H(4, 14, 3.0, 90, 0.6, 10, 3, 0.4, lunge=0.9), {"light": "fan/snap_back"})

style("weapon_tanto", {"light": "tanto/slash", "heavy": "tanto/stab", "launcher": "tanto/rising",
                       "forward_light": "tanto/shadow_step", "forward_heavy": "tanto/shadow_step", "back_light": "tanto/cut_2"})
style("weapon_katana", {"light": "katana/slash", "heavy": "katana/iaido", "launcher": "katana/rising",
                        "forward_light": "katana/dash_cut", "forward_heavy": "katana/dash_cut", "back_heavy": "katana/finisher"})
style("weapon_greatsword", {"light": "greatsword/sweep", "heavy": "greatsword/cleave", "launcher": "greatsword/rising",
                            "forward_light": "greatsword/charge", "forward_heavy": "greatsword/drop", "back_light": "greatsword/ram", "back_heavy": "greatsword/spin"})
style("weapon_tonfa", {"light": "tonfa/jab_l", "heavy": "tonfa/spin_strike", "launcher": "tonfa/uppercut",
                       "forward_light": "tonfa/rush", "forward_heavy": "tonfa/rush", "back_light": "tonfa/hook_l", "back_heavy": "tonfa/whirl"})
style("weapon_spear", {"light": "spear/thrust", "heavy": "spear/sweep", "launcher": "spear/vault",
                       "forward_light": "spear/charge", "forward_heavy": "spear/nail", "back_heavy": "spear/sweep"})
style("weapon_claws", {"light": "claws/rake", "heavy": "claws/maul", "launcher": "claws/rising",
                       "forward_light": "claws/pounce", "forward_heavy": "claws/pounce", "back_light": "claws/rake_back"})
style("weapon_fan", {"light": "fan/snap", "heavy": "fan/gust", "launcher": "fan/rising",
                     "forward_light": "fan/glide", "forward_heavy": "fan/glide", "back_heavy": "fan/flourish"})


# ---------------------------------------------------------------------------------------------
# The wardrobe wave (0.65.0): every kind of weapon fights its own way. These are written with their final timing.
def new(path, timing, hit, light=None, heavy=None, launcher=None):
    key = path.split("/")[0]
    nxt = {k: key + "/" + v for k, v in (("light", light), ("heavy", heavy), ("launcher", launcher)) if v}
    move(path, path.replace("/", "_"), timing, hit, nxt, paced=True)


FLAGS.update({
    "katana/draw": {"ender": "splat"}, "greatsword/drop": {"ender": "knockdown", "guard_break": True}, "greatsword/ram": {"guard_break": True},
    "greatsword/drag": {"ender": "launch"}, "tonfa/whirl": {"ender": "splat"}, "spear/nail": {"ender": "knockdown", "guard_break": True},
    "scythe/harvest": {"ender": "splat"}, "scythe/fell": {"ender": "knockdown", "guard_break": True}, "scythe/rising": {"ender": "launch"},
    "chain/whirl": {"ender": "splat"}, "chain/slam": {"ender": "knockdown", "guard_break": True}, "chain/rising": {"ender": "launch"},
    "sai/twist": {"guard_break": True}, "sai/spin": {"ender": "splat"}, "sai/rising": {"ender": "launch"},
    "greatfan/gust": {"ender": "splat"}, "greatfan/smash": {"ender": "knockdown", "guard_break": True}, "greatfan/whirlwind": {"ender": "splat"},
    "greatfan/rising": {"ender": "launch"},
    "twin/scissor": {"guard_break": True}, "twin/whirl": {"ender": "splat"}, "twin/rising": {"ender": "launch"},
    "hammer/split": {"ender": "knockdown", "guard_break": True}, "hammer/drive": {"ender": "knockdown", "guard_break": True}, "hammer/spin": {"ender": "splat"},
    "hammer/rising": {"ender": "launch"},
    "shark/maul": {"ender": "knockdown", "guard_break": True}, "shark/spin": {"ender": "splat"}, "shark/rising": {"ender": "launch"}, "shark/grind": {"guard_break": True},
    "sheath/finish": {"ender": "splat", "guard_break": True},
})
# More for the old kinds: the cut out of the sheath (thrown when you attack with the blade still home), and new ways on.
new("katana/draw", (3, 2, 8, 4), H(8.5, 24, 3.5, 150, 0.6, 13, 5, 0.7, lunge=0.8, pierce=0.35), "draw_2", "finisher", "rising")
new("katana/draw_2", (4, 2, 7, 3), H(6, 16, 3.2, 120, 0.35, 9, 3, 0.4, lunge=0.3), "cut_2", "finisher")
new("sword/draw", (2, 2, 6, 3), H(6.5, 20, 3.1, 130, 0.4, 11, 4, 0.5, lunge=0.7, pierce=0.25), "cross", "thrust", "rising")
new("tanto/draw", (1, 2, 5, 2), H(4, 14, 2.7, 110, 0.2, 9, 3, 0.35, lunge=0.7, pierce=0.25), "cut_2", "stab", "rising")
new("greatsword/drop", (11, 3, 13, 8), H(14, 46, 4.0, 70, 0.4, 26, 7, 1.0, lunge=0.9, knockdown=True))
new("greatsword/ram", (5, 2, 9, 4), H(5, 34, 2.6, 60, 1.2, 14, 4, 0.7, lunge=0.6), "sweep", "cleave")
new("greatsword/drag", (8, 3, 11, 6), H(9, 26, 4.0, 130, 0.3, 20, 5, 0.9, lunge=0.6, lift=0.7), "return_sweep", "cleave")
new("tonfa/whirl", (4, 4, 9, 4), H(5.5, 26, 2.6, 360, 0.9, 12, 4, 0.6), "jab_l", "hammer")
new("spear/return", (4, 3, 7, 3), H(5, 16, 4.4, 170, 0.7, 9, 3, 0.4, lunge=0.1), "lunge_thrust", "nail", "vault")
new("spear/nail", (8, 2, 11, 6), H(9, 30, 4.4, 45, 0.3, 20, 5, 0.8, lunge=0.7, pierce=0.3))
new("staff/butt", (3, 2, 6, 2), H(4, 16, 2.8, 50, 0.4, 9, 3, 0.4, lunge=0.3), "return_sweep", "overhead", "rising_sweep")
# Scythe: wide reaping cuts that pull the target in; it bleeds them. Slow to turn round, long to reach.
new("scythe/reap", (5, 3, 7, 3), H(6, 14, 4.0, 180, 0.15, 10, 3, 0.45, lunge=0.3), "reap_back", "fell", "rising")
new("scythe/reap_back", (5, 3, 7, 3), H(6, 14, 4.0, 180, 0.15, 10, 3, 0.45, lunge=0.3), "hook", "harvest", "rising")
new("scythe/hook", (5, 2, 7, 3), H(5.5, 18, 4.2, 90, -0.7, 14, 3, 0.5, lunge=0.1), "harvest", "fell", "rising")
new("scythe/harvest", (7, 4, 12, 7), H(9, 28, 4.2, 360, 0.9, 15, 5, 0.8), "reap")
new("scythe/fell", (8, 3, 12, 7), H(10, 32, 4.2, 70, 0.4, 20, 5, 0.9, lunge=0.3, knockdown=True), "reap")
new("scythe/rising", (6, 3, 9, 5), H(6, 18, 3.8, 110, 0.1, 20, 4, 0.6, lift=0.8), "reap")
new("scythe/dash", (6, 3, 9, 5), H(8, 22, 4.2, 180, 0.4, 13, 4, 0.7, lunge=1.1), "reap_back", "harvest")
# Kusarigama: the weight flies out on its chain, the sickle waits for whoever it drags in.
new("chain/lash", (4, 2, 6, 3), H(4, 14, 5.2, 50, 0.4, 9, 3, 0.4), "lash_2", "drag", "rising")
new("chain/lash_2", (4, 3, 6, 3), H(4, 14, 4.8, 150, 0.4, 9, 3, 0.4), "sickle", "drag", "rising")
new("chain/sickle", (3, 2, 6, 3), H(5.5, 14, 2.8, 120, 0.2, 9, 3, 0.4, lunge=0.6), "whirl", "slam", "rising")
new("chain/whirl", (6, 5, 10, 6), H(6, 22, 4.8, 360, 0.9, 13, 4, 0.6), "lash")
new("chain/drag", (6, 2, 8, 3), H(4.5, 22, 5.6, 45, -1.5, 18, 4, 0.6), "sickle", "slam", "rising")
new("chain/slam", (7, 3, 11, 6), H(8.5, 32, 4.6, 60, 0.3, 20, 5, 0.9, knockdown=True), "lash")
new("chain/rising", (5, 3, 9, 5), H(5, 16, 3.6, 90, 0.1, 20, 4, 0.6, lift=0.8), "lash")
new("chain/dash", (4, 2, 8, 4), H(5.5, 16, 3.2, 80, 0.4, 10, 3, 0.5, lunge=1.1, pierce=0.2), "sickle", "whirl")
# Sai: a short iron in each hand. They catch blades: the twist wrenches a guard open.
new("sai/poke", (2, 2, 4, 1), H(3, 9, 2.6, 60, 0.1, 6, 1, 0.2, lunge=0.3, pierce=0.2), "poke_l", "twist", "rising")
new("sai/poke_l", (2, 2, 4, 1), H(3, 9, 2.6, 60, 0.1, 6, 1, 0.2, lunge=0.3, pierce=0.2), "cross", "twist", "rising")
new("sai/cross", (3, 2, 5, 2), H(5, 14, 2.6, 120, 0.3, 8, 3, 0.4, lunge=0.3), "spin", "twist", "rising")
new("sai/twist", (4, 3, 8, 3), H(4.5, 34, 2.5, 80, 0.2, 16, 4, 0.5, lunge=0.3), "spin", "dash")
new("sai/spin", (4, 4, 8, 5), H(6, 20, 2.7, 360, 0.8, 12, 4, 0.5, lunge=0.4), "poke")
new("sai/rising", (4, 3, 7, 4), H(4, 12, 2.5, 90, 0.1, 18, 3, 0.5, lift=0.75), "poke")
new("sai/dash", (4, 2, 7, 4), H(6, 18, 3.0, 60, 0.6, 11, 4, 0.5, lunge=1.1, pierce=0.3), "poke_l", "twist")
# Giant folding fan: it hits like a door and throws the air in front of it.
new("greatfan/sweep", (6, 3, 8, 4), H(6, 22, 3.6, 190, 1.1, 11, 4, 0.6, lunge=0.2), "sweep_back", "gust", "rising")
new("greatfan/sweep_back", (6, 3, 8, 4), H(6, 22, 3.6, 190, 1.1, 11, 4, 0.6, lunge=0.2), "whirlwind", "smash", "rising")
new("greatfan/gust", (7, 3, 10, 5), H(5, 20, 6.0, 90, 2.2, 14, 4, 0.7, lift=0.25), "sweep")
new("greatfan/smash", (9, 3, 11, 6), H(9, 36, 3.6, 80, 0.4, 20, 5, 1.0, knockdown=True), "sweep")
new("greatfan/whirlwind", (7, 5, 11, 7), H(7, 28, 4.2, 360, 1.8, 14, 5, 0.8, lift=0.2), "sweep")
new("greatfan/rising", (6, 3, 9, 5), H(5.5, 18, 3.6, 110, 0.2, 22, 4, 0.7, lift=1.0), "sweep")
new("greatfan/dash", (6, 3, 9, 5), H(7, 24, 3.6, 150, 1.2, 12, 4, 0.7, lunge=1.0), "sweep_back", "gust")
# Two blades: one in each hand, any two one-handed ones. More cuts, less behind each.
new("twin/cut", (3, 2, 4, 2), H(4, 10, 2.9, 120, 0.15, 7, 2, 0.3, lunge=0.3), "cut_l", "scissor", "rising")
new("twin/cut_l", (3, 2, 4, 2), H(4, 10, 2.9, 120, 0.15, 7, 2, 0.3, lunge=0.3), "cross", "scissor", "rising")
new("twin/cross", (4, 2, 6, 3), H(6, 16, 2.9, 130, 0.3, 9, 3, 0.45, lunge=0.4), "whirl", "thrust", "rising")
new("twin/scissor", (5, 3, 8, 4), H(7.5, 28, 2.9, 100, 0.6, 14, 4, 0.6, lunge=0.4), "whirl", "thrust")
new("twin/whirl", (5, 5, 9, 6), H(8, 24, 3.1, 360, 0.9, 14, 5, 0.7, lunge=0.3), "cut")
new("twin/thrust", (5, 2, 8, 4), H(7, 20, 3.3, 45, 0.7, 12, 4, 0.6, lunge=0.6, pierce=0.3), "cut", "whirl")
new("twin/rising", (5, 4, 8, 5), H(5.5, 16, 2.9, 110, 0.1, 20, 4, 0.6, lift=0.8), "cut")
new("twin/dash", (4, 3, 8, 4), H(6.5, 18, 3.2, 140, 0.4, 11, 4, 0.6, lunge=1.2), "cut_l", "scissor")
# Axe and hammer (Kabutowari): the axe bites, the hammer drives it through whatever is in the way.
new("hammer/chop", (6, 3, 8, 4), H(8, 26, 3.0, 100, 0.4, 12, 5, 0.7, lunge=0.3), "chop_back", "split", "rising")
new("hammer/chop_back", (6, 3, 8, 4), H(8, 26, 3.0, 100, 0.4, 12, 5, 0.7, lunge=0.3), "spin", "drive", "rising")
new("hammer/split", (9, 3, 12, 6), H(12, 48, 3.0, 60, 0.3, 24, 7, 1.0, lunge=0.3, pierce=0.35, knockdown=True), "chop", "drive")
new("hammer/drive", (10, 3, 13, 8), H(14, 55, 3.0, 70, 0.3, 26, 8, 1.0, lunge=0.8, pierce=0.5, knockdown=True))
new("hammer/spin", (8, 5, 12, 7), H(10, 34, 3.2, 360, 1.2, 16, 5, 0.9), "chop")
new("hammer/rising", (7, 3, 10, 6), H(8, 26, 3.0, 110, 0.1, 22, 5, 0.8, lift=0.85), "chop")
new("hammer/dash", (6, 3, 9, 5), H(7, 30, 2.8, 80, 1.1, 14, 5, 0.8, lunge=1.0), "chop_back", "split")
# Samehada: it does not cut, it shaves; it eats the chakra of whatever it touches.
new("shark/shave", (7, 3, 8, 4), H(7.5, 20, 3.8, 190, 0.7, 12, 5, 0.7, lunge=0.2, chakra=10), "shave_back", "maul", "rising")
new("shark/shave_back", (7, 3, 8, 4), H(7.5, 20, 3.8, 190, 0.7, 12, 5, 0.7, lunge=0.2, chakra=10), "grind", "maul", "rising")
new("shark/maul", (10, 3, 13, 7), H(11, 40, 3.8, 70, 0.4, 24, 6, 1.0, lunge=0.3, knockdown=True, chakra=22), "shave")
new("shark/grind", (6, 5, 9, 4), H(8, 30, 3.8, 50, 0.3, 18, 6, 0.8, lunge=0.6, chakra=30), "spin", "maul")
new("shark/spin", (8, 5, 12, 7), H(9, 30, 3.8, 360, 1.2, 16, 5, 0.9, chakra=14), "shave")
new("shark/rising", (8, 3, 11, 6), H(8, 24, 3.6, 120, 0.1, 22, 5, 0.8, lift=0.85, chakra=12), "shave")
new("shark/dash", (8, 3, 10, 5), H(9, 26, 3.8, 110, 0.8, 14, 5, 0.8, lunge=1.0, chakra=14), "shave_back", "maul")
# The sheath in the off hand: only a trained swordsman gets this out of one (Moveset.SHEATH is the sword's own string on).
new("sheath/bash", (3, 2, 5, 2), H(4.5, 22, 2.8, 80, 0.4, 11, 3, 0.4, lunge=0.4), "cross", "sweep")
new("sheath/cross", (3, 2, 5, 2), H(6.5, 18, 3.0, 130, 0.3, 9, 3, 0.45, lunge=0.3), "sweep", "finish")
new("sheath/sweep", (4, 3, 6, 3), H(5, 24, 3.0, 160, 0.3, 14, 3, 0.5, lunge=0.2, lift=0.25), "finish", "finish")
new("sheath/finish", (6, 2, 10, 6), H(11, 34, 3.6, 150, 0.7, 16, 6, 0.9, lunge=0.9, pierce=0.4))
for key, dmg, rng, back in (("scythe", 7, 4.0, "reap"), ("chain", 5.5, 3.2, "sickle"), ("sai", 5, 2.6, "poke_l"), ("greatfan", 7, 3.6, "sweep"), ("twin", 6.5, 3.0, "cut_l"),
                            ("hammer", 9, 3.0, "chop"), ("shark", 9, 3.8, "shave")):
    new(key + "/counter", (1, 2, 8, 4), H(dmg, 22, rng, 140, 0.6, 13, 4, 0.6, lunge=0.2), back)

STANCES.update({k: () for k in ("scythe", "chain", "sai", "greatfan", "twin", "hammer", "shark")})
for key, slots in {
    "scythe": ("reap", "fell", "rising", "dash", "dash", None, "harvest"), "chain": ("lash", "drag", "rising", "dash", "dash", "sickle", "whirl"),
    "sai": ("poke", "twist", "rising", "dash", "dash", "cross", "spin"), "greatfan": ("sweep", "gust", "rising", "dash", "dash", None, "whirlwind"),
    "twin": ("cut", "scissor", "rising", "dash", "thrust", None, "whirl"), "hammer": ("chop", "split", "rising", "dash", "drive", None, "spin"),
    "shark": ("shave", "maul", "rising", "dash", "dash", "grind", "spin"),
}.items():
    names = ("light", "heavy", "launcher", "forward_light", "forward_heavy", "back_light", "back_heavy")
    style("weapon_" + key, {n: key + "/" + m for n, m in zip(names, slots) if m})

# The blades' own numbers (read by weapon/BladeStats when the game starts). damage: the tooltip's
# attack damage (a fist is 1); speed: swings a second; reach: extra blocks.
STATS = {
    # The wardrobe wave (0.65.0).
    "scythe": {"moveset": "scythe", "damage": 8.0, "speed": 1.1, "reach": 1.0, "durability": 500, "enchantability": 14, "trait": "bleed"},
    "sai": {"moveset": "sai", "damage": 4.5, "speed": 2.2, "reach": 0.0, "durability": 350, "enchantability": 16, "trait": "catch"},
    "tanto": {"moveset": "tanto", "damage": 4.5, "speed": 2.4, "reach": 0.0, "durability": 300, "enchantability": 16, "trait": "backstab",
              # Lightning (White Fang's glowing short blade): a stab in the back paralyses.
              "flow": {"nature": "lightning", "damage": 1.1, "chakra": 1.5, "backstab_stun": 14}},
    # His father's white chakra tanto: a tanto with more bite and a longer stun (Kakashi's master items).
    "white_chakra_sabre": {"moveset": "tanto", "damage": 6.5, "speed": 2.4, "reach": 0.0, "durability": 1500, "enchantability": 20, "trait": "backstab",
                           "flow": {"nature": "lightning", "damage": 1.5, "chakra": 1.0, "backstab_stun": 20}},
    # The Kusanagi (Orochimaru's graduation sword): long, straight and light; wind chakra stretches its reach and pierces.
    "kusanagi": {"moveset": "katana", "damage": 7.5, "speed": 1.8, "reach": 1.0, "durability": 2000, "enchantability": 20, "trait": "none",
                 "flow": {"nature": "wind", "damage": 1.2, "chakra": 1.5, "reach": 1.5, "pierce": 2.0}},
    "katana": {"moveset": "katana", "damage": 7.0, "speed": 1.5, "reach": 0.5, "durability": 600, "enchantability": 16, "trait": "none",
               "flow": {"nature": "lightning", "damage": 1.25, "chakra": 2.0, "stun": 5}},
    "nodachi": {"moveset": "greatsword", "damage": 10.0, "speed": 0.85, "reach": 1.0, "durability": 700, "enchantability": 12, "trait": "cleave",
                # Fire: burning sweeps; the target (and enemies right next to it) catch fire.
                "flow": {"nature": "fire", "damage": 1.15, "chakra": 2.5, "burn": 4}},
    "tonfa": {"moveset": "tonfa", "damage": 4.0, "speed": 2.3, "reach": 0.0, "durability": 400, "enchantability": 14, "trait": "crush",
              # Earth: stone-heavy blows crush the guard harder and slow the target.
              "flow": {"nature": "earth", "damage": 1.15, "chakra": 1.5, "posture": 8, "slow": 30}},
    "yari": {"moveset": "spear", "damage": 6.0, "speed": 1.3, "reach": 1.75, "durability": 350, "enchantability": 14, "trait": "none",
             # Wind: a blade of wind lengthens the reach and pierces through to whoever stands behind.
             "flow": {"nature": "wind", "damage": 1.15, "chakra": 2.0, "reach": 1.0, "pierce": 2.5}},
    "tekko_kagi": {"moveset": "claws", "damage": 4.0, "speed": 2.2, "reach": 0.0, "durability": 350, "enchantability": 16, "trait": "bleed",
                   "flow": {"nature": "wind", "damage": 1.3, "chakra": 1.5, "bonus": 2}},
    "tessen": {"moveset": "fan", "damage": 4.0, "speed": 2.0, "reach": 0.25, "durability": 400, "enchantability": 18, "trait": "deflect"},
    # Star metal (world/star): what a fallen star makes of a katana and a nodachi.
    "star_katana": {"moveset": "katana", "damage": 9.5, "speed": 1.6, "reach": 0.5, "durability": 3000, "enchantability": 20, "trait": "star"},
    "star_nodachi": {"moveset": "greatsword", "damage": 13.0, "speed": 0.9, "reach": 1.0, "durability": 3400, "enchantability": 18, "trait": "star"},
}
os.makedirs("src/main/resources/data/noirm/weapons", exist_ok=True)
with open("src/main/resources/data/noirm/weapons/stats.json", "w") as f:
    f.write(json.dumps(STATS, indent=2) + "\n")
