#!/usr/bin/env python3
"""Turns CLAUDE.md's "never do X" rules into checks that fail loudly.

Every rule here used to be a line of prose that a person or an agent had to remember. Each check prints what is
wrong and how to fix the cause, so the fix is obvious without reading the docs.

    python3 tools/dev/conventions.py            # all checks
    python3 tools/dev/conventions.py client     # one or more checks by name: client, renderers, handlers, generated
    python3 tools/dev/conventions.py --fast     # everything except "generated" (it reruns generators, ~1 minute)

Exit code 1 if any check fails. CI runs it on every push (.github/workflows/checks.yml).
"""
import collections
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
JAVA = os.path.join(ROOT, "src", "main", "java")
NOIRM = os.path.join(JAVA, "com", "noirm")
CLIENT_DIR = os.path.join(NOIRM, "client")
MIXINS = os.path.join(ROOT, "src", "main", "resources", "noirm.mixins.json")


def rel(path):
    return os.path.relpath(path, ROOT)


def java_files(base=NOIRM):
    for d, _, names in os.walk(base):
        for n in sorted(names):
            if n.endswith(".java"):
                yield os.path.join(d, n)


_CODE_ONLY = re.compile(r'//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])*\'', re.S)


def strip_noise(src):
    """Blanks out comments, strings and chars (keeps newlines) so braces and words in them don't fool the checks."""
    return _CODE_ONLY.sub(lambda m: re.sub(r"[^\n]", " ", m.group(0)), src)


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


# --------------------------------------------------------------------------------------------------------------
# 1. Client-only code stays in com.noirm.client
# --------------------------------------------------------------------------------------------------------------
def check_client():
    """A class outside com.noirm.client that touches net.minecraft.client crashes a dedicated server when it loads."""
    client_mixins = set()
    if os.path.exists(MIXINS):
        cfg = json.loads(read(MIXINS))
        pkg = cfg.get("package", "").replace(".", os.sep)
        client_mixins = {os.path.join(JAVA, pkg, n.replace(".", os.sep) + ".java") for n in cfg.get("client", [])}
    errors = []
    for path in java_files():
        if path.startswith(CLIENT_DIR + os.sep) or path in client_mixins:
            continue
        code = strip_noise(read(path))
        for i, line in enumerate(code.splitlines(), 1):
            if "net.minecraft.client." in line:
                errors.append(
                    f"{rel(path)}:{i}: uses net.minecraft.client outside com.noirm.client. A dedicated server has no "
                    "client classes, so this crashes it. Move the client part into com.noirm.client and reach it "
                    "through DistExecutor (a mixin that targets client code goes in the \"client\" list of "
                    "noirm.mixins.json instead).")
                break
    return errors


# --------------------------------------------------------------------------------------------------------------
# 2. Every entity type has a renderer
# --------------------------------------------------------------------------------------------------------------
_ENTITY_DECL = re.compile(r"RegistryObject\s*<\s*EntityType\s*<.*?>\s*>\s+(\w+)\s*=", re.S)
_RENDERER_CALL = re.compile(r"registerEntityRenderer\s*\(\s*(?:[\w.]*\.)?(\w+)\.(\w+)\.get\s*\(\s*\)")


def check_renderers():
    """An entity type with no renderer crashes the client the first time one spawns; game tests can't see it."""
    declared = {}  # (owner class, field) -> file
    for path in java_files():
        if path.startswith(CLIENT_DIR + os.sep):
            continue
        code = strip_noise(read(path))
        owner = os.path.splitext(os.path.basename(path))[0]
        for m in _ENTITY_DECL.finditer(code):
            declared[(owner, m.group(1))] = path
    rendered = set()
    for path in java_files(CLIENT_DIR):
        for m in _RENDERER_CALL.finditer(strip_noise(read(path))):
            rendered.add((m.group(1), m.group(2)))
    errors = []
    for (owner, field), path in sorted(declared.items()):
        if (owner, field) not in rendered:
            errors.append(
                f"{rel(path)}: entity type {owner}.{field} has no renderer, so the client crashes when one spawns. "
                f"Add event.registerEntityRenderer({owner}.{field}.get(), ...) to client/NoirmRenderers "
                "(NoopRenderer::new if it is drawn only with particles), then run tools/client-smoke/run.sh.")
    if not declared:
        errors.append("found no RegistryObject<EntityType<...>> fields at all; the check's pattern is out of date")
    return errors


# --------------------------------------------------------------------------------------------------------------
# 3. No two event handlers that Forge would give the same generated class name
# --------------------------------------------------------------------------------------------------------------
_CLASS_DECL = re.compile(r"\b(?:class|interface|enum|record)\s+(\w+)")
_SUBSCRIBE = re.compile(r"@SubscribeEvent\b")
_METHOD = re.compile(r"(\w+)\s*\(\s*(?:final\s+)?([\w.]+)\s*(?:<[^()]*?>)?\s+\w+\s*\)")


def _handlers(code):
    """Yields (simple class name, method, event type simple name, line) for each @SubscribeEvent method."""
    stack = []  # (class name, brace depth at which its body opens)
    depth = 0
    pending = None

    tokens = re.finditer(r"[{}]|@SubscribeEvent\b|\b(?:class|interface|enum|record)\s+\w+", code)
    for t in tokens:
        text = t.group(0)
        if text == "{":
            depth += 1
            if pending is not None:
                stack.append((pending, depth))
                pending = None
        elif text == "}":
            if stack and stack[-1][1] == depth:
                stack.pop()
            depth -= 1
        elif text.startswith("@SubscribeEvent"):
            m = _METHOD.search(code, t.end())
            if m and stack:
                event = m.group(2).split(".")[-1]
                line = code.count("\n", 0, t.start()) + 1
                yield stack[-1][0], m.group(1), event, line
        else:
            pending = _CLASS_DECL.match(text).group(1)


def check_handlers():
    """Forge names each handler's generated class after package + simple class name + method + event type. Two that
    share all four collide and the game crashes at launch (seen with two nested Registration classes)."""
    seen = collections.defaultdict(list)
    for path in java_files():
        package = os.path.relpath(os.path.dirname(path), JAVA).replace(os.sep, ".")
        for cls, method, event, line in _handlers(strip_noise(read(path))):
            seen[(package, cls, method, event)].append(f"{rel(path)}:{line}")
    errors = []
    for (package, cls, method, event), where in sorted(seen.items()):
        if len(where) > 1:
            errors.append(
                f"{cls}.{method}({event}) appears {len(where)} times in package {package}: "
                f"{', '.join(where)}. Forge gives these the same generated class name and the game crashes at "
                "launch. Rename one of the classes to something specific (e.g. VignetteRegistration).")
    return errors


# --------------------------------------------------------------------------------------------------------------
# 4. Generated files match their generators
# --------------------------------------------------------------------------------------------------------------
# The text generators from docs/GENERATED.md that need only the standard library, in the order the doc gives.
# Image and sound generators are left out: their bytes depend on library versions.
GENERATORS = [
    "tools/weapongen/gen_moves.py",
    "tools/animgen/gen_moves_unarmed.py",
    "tools/animgen/gen_styles.py",
    "tools/animgen/gen_anims.py",
    "tools/weapongen/gen_blade_anims.py",
    "tools/animgen/seals.py",
    "tools/animgen/style_lang.py",
    "tools/advancements/gen_advancements.py",
    "tools/landgen/gen_lands.py",
    "tools/lootgen/gen_structure_loot.py",
    "tools/aburamegen/gen_jutsu.py",
    "tools/aburamegen/clan_perks.py",
    "tools/aburamegen/gen_data.py",
    "tools/aburamegen/lang.py",
    "tools/pillgen/pill_lang.py",
    "tools/traitgen/gen_gifts.py",
    "tools/traitgen/gen_growth.py",
    "tools/docs/gen_commands.py",
    "tools/dev/codemap.py",
]
_COPY = ["src", "tools", "docs"]
_SKIP = shutil.ignore_patterns("*.png", "*.jpg", "*.jpeg", "*.gif", "*.mp4", "*.webm", "*.ogg", "*.wav", "__pycache__")


def _tree(base, subs):
    files = {}
    for sub in subs:
        for d, _, names in os.walk(os.path.join(base, sub)):
            for n in names:
                p = os.path.join(d, n)
                r = os.path.relpath(p, base)
                if _SKIP(d, [n]):
                    continue
                with open(p, "rb") as f:
                    files[r] = f.read()
    return files


def check_generated():
    """Reruns the text generators in a scratch copy (your working tree is never touched) and lists any file that
    comes out different: someone edited a generated file by hand, or changed a generator without rerunning it."""
    errors = []
    with tempfile.TemporaryDirectory(prefix="noirm-gen-") as tmp:
        for sub in _COPY:
            shutil.copytree(os.path.join(ROOT, sub), os.path.join(tmp, sub), ignore=_SKIP)
        before = _tree(tmp, ["src/main/resources", "docs"])
        for script in GENERATORS:
            if not os.path.exists(os.path.join(tmp, script)):
                errors.append(f"{script} is listed in conventions.py but no longer exists; update GENERATORS")
                continue
            run = subprocess.run([sys.executable, script], cwd=tmp, capture_output=True, text=True)
            if run.returncode != 0:
                tail = (run.stderr or run.stdout).strip().splitlines()[-3:]
                errors.append(f"{script} failed (exit {run.returncode}): {' | '.join(tail)}")
        after = _tree(tmp, ["src/main/resources", "docs"])
    changed = sorted(p for p in set(before) | set(after) if before.get(p) != after.get(p))
    for p in changed[:40]:
        what = "would be deleted" if p not in after else "would be created" if p not in before else "differs"
        errors.append(
            f"{p} {what} when its generator reruns. Either it was edited by hand (move the change into the "
            "generator in tools/, see docs/GENERATED.md) or a generator changed without being rerun (rerun it "
            "and commit both).")
    if len(changed) > 40:
        errors.append(f"... and {len(changed) - 40} more files")
    return errors


CHECKS = collections.OrderedDict([
    ("client", ("client-only code stays in com.noirm.client", check_client)),
    ("renderers", ("every entity type has a renderer", check_renderers)),
    ("handlers", ("no two event handlers share a generated name", check_handlers)),
    ("generated", ("generated files match their generators", check_generated)),
])


def main(argv):
    names = [a for a in argv if not a.startswith("-")]
    unknown = [n for n in names if n not in CHECKS]
    if unknown:
        print(f"unknown check(s): {', '.join(unknown)}. Known: {', '.join(CHECKS)}")
        return 2
    picked = names or [n for n in CHECKS if not ("--fast" in argv and n == "generated")]
    failed = 0
    for name in picked:
        title, fn = CHECKS[name]
        errors = fn()
        print(f"{'ok  ' if not errors else 'FAIL'} {name}: {title}")
        for e in errors:
            print(f"     {e}")
        failed += bool(errors)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
