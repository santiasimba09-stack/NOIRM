#!/usr/bin/env python3
"""No new WeakHashMaps keyed by entities (run by the "Data checks" CI job).

Minecraft's Entity compares by its id, and a player who respawns becomes a new entity with the dead one's id. A
WeakHashMap keyed by entities hands the new body the dead one's state (v0.50.0: "after I die in combat mode,
animations break"). Keep per-body state in com.noirm.data.BodyMaps.weak() (identity keys) instead.

The maps that were already there when this check came in are listed in tools/dev/entity_maps_baseline.txt (file and
count). A file may have fewer, never more, and new files none. After moving a map to BodyMaps, run with --update.

Usage: python3 tools/dev/check_entity_maps.py [--update]   (exit 1 and the file:line of each new one)
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
SRC = (ROOT / "src/main/java", ROOT / "src/senrigan/java")
BASELINE = ROOT / "tools/dev/entity_maps_baseline.txt"
NEW_WEAK = re.compile(r"new\s+(?:java\.util\.)?WeakHashMap")
DECLARED_KEY = re.compile(r"(?:Map|Set)<\s*([\w.]+)")
ENTITY_KEYS = {"Entity", "LivingEntity", "Player", "ServerPlayer", "LocalPlayer", "AbstractClientPlayer", "Mob",
               "PathfinderMob", "Monster", "Animal", "TamableAnimal", "Projectile"}


def entity_like(key):
    name = key.split(".")[-1]
    return name in ENTITY_KEYS or name.endswith("Ninja") or (name.endswith("Entity") and not name.endswith("BlockEntity"))


def findings():
    """{relative path: [line numbers]} of WeakHashMaps keyed by entities (or with no key type on the line)."""
    found = {}
    for path in sorted(p for src in SRC for p in src.rglob("*.java")):
        for number, line in enumerate(path.read_text(encoding="utf-8").split("\n"), 1):
            code = line.split("//")[0]
            if not NEW_WEAK.search(code):
                continue
            key = DECLARED_KEY.search(code)
            if key is None or entity_like(key.group(1)):
                found.setdefault(path.relative_to(ROOT).as_posix(), []).append(number)
    return found


def main():
    found = findings()
    if "--update" in sys.argv:
        BASELINE.write_text("".join(f"{p} {len(lines)}\n" for p, lines in found.items()), encoding="utf-8")
        print(f"baseline: {sum(len(v) for v in found.values())} maps in {len(found)} files")
        return 0
    allowed = {}
    for row in BASELINE.read_text(encoding="utf-8").split("\n"):
        if row.strip():
            path, count = row.rsplit(" ", 1)
            allowed[path] = int(count)
    problems = []
    for path, lines in found.items():
        if len(lines) > allowed.get(path, 0):
            problems += [f"{path}:{n}: a WeakHashMap keyed by entities; use com.noirm.data.BodyMaps.weak()" for n in lines]
    print("\n".join(problems) or f"no new entity-keyed WeakHashMaps ({sum(len(v) for v in found.values())} older ones left)")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
