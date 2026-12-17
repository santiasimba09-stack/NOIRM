#!/usr/bin/env python3
"""Static checks on the game tests (run by the "Data checks" CI job).

1. No runAfterDelay / runAtTickTime / onEachTick inside another one's callback (onEachTick's callbacks are scheduled
   ones too: NatureGameTests once hid a runAfterDelay inside one, which this check missed). Vanilla 1.20.1 runs those callbacks while it walks
   its own schedule map; adding to the map from inside a callback can crash the whole test server
   ("this.wrapped is null" in GameTestInfo.tickInternal), depending on hash order, so it fails at random.
   Schedule every step from the test body instead (runAfterDelay(5, ...), runAfterDelay(15, ...)).

2. Event listeners a test adds to the Forge bus hear the whole server, and tests run side by side: each one is
   unregistered (as many unregister calls as addListener calls in the file), and a sound listener reads where the
   sound was (getPosition) or whose it was (getEntity), or a neighbour's ninja crying out counts as yours (the round 4
   "one cry: 3" failure).

Usage: python3 tools/dev/check_gametests.py   (exit 1 and the file:line of each problem)
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2] / "src/main/java/com/noirm/gametest"
SCHEDULE = re.compile(r"\.(runAfterDelay|runAtTickTime|onEachTick)\(")


STRING = re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'')


def nested_schedules(path):
    """Every callback sits inside its scheduling call's parentheses, so follow the parentheses (not braces): that
    also catches two calls on one line and a brace-less lambda that runs over several lines."""
    problems, frames, depth = [], [], 0
    for number, line in enumerate(path.read_text(encoding="utf-8").split("\n"), 1):
        code = STRING.sub('""', line.split("//")[0])
        calls = {m.end() - 1: m.group(1) for m in SCHEDULE.finditer(code)}  # index of each call's "("
        for i, ch in enumerate(code):
            if ch == "(":
                if i in calls:
                    if frames:
                        problems.append(f"{path.name}:{number}: {calls[i]} inside another scheduled callback")
                    frames.append(depth)
                depth += 1
            elif ch == ")":
                depth -= 1
                while frames and depth <= frames[-1]:
                    frames.pop()
    return problems


def loose_listeners(path):
    lines = path.read_text(encoding="utf-8").split("\n")
    text = "\n".join(lines)
    problems = []
    added, removed = text.count("EVENT_BUS.addListener("), text.count("EVENT_BUS.unregister(")
    if added > removed:
        problems.append(f"{path.name}: {added} listeners added to the event bus, {removed} unregistered")
    for number, line in enumerate(lines, 1):
        if re.search(r"Consumer<\s*PlayLevelSoundEvent", line):
            body = "\n".join(lines[number - 1:number + 8])
            if "getPosition()" not in body and "getEntity()" not in body:
                problems.append(f"{path.name}:{number}: a sound listener that doesn't check where the sound was")
    return problems


def main():
    files = sorted(ROOT.glob("*.java"))
    problems = [p for f in files for p in nested_schedules(f)] + [p for f in files for p in loose_listeners(f)]
    for p in problems:
        print(p)
    if problems:
        print("Schedule each step from the test body (nested scheduling can crash the test server at random); unregister"
              " every listener and filter what it hears to your own test.")
        return 1
    print("game tests OK: no nested scheduling, every listener unregistered and filtered")
    return 0


if __name__ == "__main__":
    sys.exit(main())
