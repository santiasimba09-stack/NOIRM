#!/usr/bin/env python3
"""Every melee damage source a NOIRM ability hurts with says whether it is a blow (run by the "Data checks" CI job).

A guard answers a parried blow in reach by staggering and countering its thrower (Water Stream's Redirect), and it
knows a blow by its damage type: a mob's or a player's own melee (mobAttack, playerAttack) from close by. A technique
that borrows that source (a tail lash, a giant's stomp, a sword wave) would be answered as if it were a punch. So each
use of mobAttack(, noAggroMobAttack(, playerAttack( or DamageTypes.MOB_ATTACK / PLAYER_ATTACK in src/main/java must, within 3 lines, either hurt through
CombatSystem.techniqueHurt / CombatSystem.asTechnique (a technique: a guard turns it as a shot; a "// technique:"
comment points at a helper that does), or carry a comment
"// blow:" saying why it is a real blow in reach (a bite, a tongue, a lunge).

Usage: python3 tools/dev/check_melee_sources.py   (exit 1 and the file:line of each unmarked one)
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
SRC = ROOT / "src/main/java"
SOURCE = re.compile(r"\b(?:mobAttack|noAggroMobAttack|playerAttack)\(")
# a melee damage type used to build a source (damageSources().source(DamageTypes.MOB_ATTACK, ...)); reading one with
# source.is(...) only asks what a source is, and needs no mark
MELEE_TYPE = re.compile(r"DamageTypes\.(?:MOB_ATTACK|MOB_ATTACK_NO_AGGRO|PLAYER_ATTACK)\b")
READ = re.compile(r"\.is\([\w.]*DamageTypes\.")
MARKED = re.compile(r"techniqueHurt\(|asTechnique\(|// blow:|// technique:")

bad = []
for path in sorted(SRC.rglob("*.java")):
    if "gametest" in path.parts:
        continue
    lines = path.read_text(encoding="utf-8").splitlines()
    for i, line in enumerate(lines):
        makes = SOURCE.search(line) or (MELEE_TYPE.search(line) and not READ.search(line))
        if makes and not any(MARKED.search(l) for l in lines[max(0, i - 3):i + 4]):
            bad.append("%s:%d: %s" % (path.relative_to(ROOT), i + 1, line.strip()))
if bad:
    print("Melee damage sources that don't say whether they are a blow (use CombatSystem.techniqueHurt or asTechnique "
          "for a technique, or add a '// blow: why' comment for a real blow in reach):")
    print("\n".join(bad))
    sys.exit(1)
print("every melee damage source says whether it is a blow")
