#!/usr/bin/env python3
"""Proves each check in conventions.py still catches the mistake it is for.

For every check: copy the repo to a scratch folder, plant one known mistake, and expect that check to fail with
the right file in its message. Also plants harmless look-alikes (a comment, a string) that must NOT fail.

    python3 tools/dev/test_conventions.py
"""
import os
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SKIP = shutil.ignore_patterns("*.png", "*.jpg", "*.jpeg", "*.gif", "*.mp4", "*.webm", "*.ogg", "*.wav", "__pycache__")
PKG = "src/main/java/com/noirm"


def scratch():
    tmp = tempfile.mkdtemp(prefix="noirm-conv-test-")
    for sub in ("src", "tools", "docs"):
        shutil.copytree(os.path.join(ROOT, sub), os.path.join(tmp, sub), ignore=SKIP)
    return tmp


def write(tmp, path, text, append=False):
    full = os.path.join(tmp, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "a" if append else "w", encoding="utf-8") as f:
        f.write(text)


def run(tmp, check):
    r = subprocess.run([sys.executable, "tools/dev/conventions.py", check], cwd=tmp, capture_output=True, text=True)
    return r.returncode, r.stdout


HANDLER = """package com.noirm.client;
public final class {outer} {{
    public static final class Registration {{
        @SubscribeEvent
        public static void registerOverlays(net.minecraftforge.client.event.RegisterGuiOverlaysEvent event) {{ }}
    }}
}}
"""

CASES = [
    # (name, check, plant(tmp), expected text in the output, should fail)
    ("client import in common code", "client",
     lambda t: write(t, f"{PKG}/combat/PlantedClientUse.java",
                     "package com.noirm.combat;\nimport net.minecraft.client.Minecraft;\nclass PlantedClientUse {}\n"),
     "PlantedClientUse.java:2", True),
    ("client package named only in a comment and a string", "client",
     lambda t: write(t, f"{PKG}/combat/PlantedHarmless.java",
                     "package com.noirm.combat;\n// net.minecraft.client.Minecraft is client only\n"
                     "class PlantedHarmless { String s = \"net.minecraft.client.Minecraft\"; }\n"),
     "ok   client", False),
    ("entity type with no renderer", "renderers",
     lambda t: write(t, f"{PKG}/registry/PlantedEntities.java",
                     "package com.noirm.registry;\nclass PlantedEntities {\n"
                     "    public static final RegistryObject<EntityType<Foo>> PLANTED = ENTITIES.register(\"planted\",\n"
                     "        () -> EntityType.Builder.<Foo>of(Foo::new, MobCategory.MISC).build(\"planted\"));\n}\n"),
     "PlantedEntities.PLANTED has no renderer", True),
    ("two handlers with the same generated name", "handlers",
     lambda t: (write(t, f"{PKG}/client/PlantedTwinA.java", HANDLER.format(outer="PlantedTwinA")),
                write(t, f"{PKG}/client/PlantedTwinB.java", HANDLER.format(outer="PlantedTwinB"))),
     "PlantedTwinB.java:4", True),
    ("hand edit to a generated file", "generated",
     lambda t: write(t, "docs/COMMANDS.md", "\nA line someone typed by hand.\n", append=True),
     "docs/COMMANDS.md differs", True),
]


def main():
    failures = 0
    for name, check, plant, expected, should_fail in CASES:
        tmp = scratch()
        try:
            plant(tmp)
            code, out = run(tmp, check)
        finally:
            shutil.rmtree(tmp, ignore_errors=True)
        ok = (code == 1) == should_fail and expected in out
        print(f"{'ok  ' if ok else 'FAIL'} {check}: {name}")
        if not ok:
            failures += 1
            print("     expected " + ("a failure" if should_fail else "a pass") + f" mentioning: {expected}")
            print("     got exit " + str(code) + ":\n       " + out.strip().replace("\n", "\n       "))
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
