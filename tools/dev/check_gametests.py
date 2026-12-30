#!/usr/bin/env python3
"""Static checks on the game tests (run by the "Data checks" CI job).

1. No runAfterDelay / runAtTickTime / onEachTick inside another one's callback (onEachTick's callbacks are scheduled
   ones too: NatureGameTests once hid a runAfterDelay inside one, which this check missed). Vanilla 1.20.1 runs those callbacks while it walks
   its own schedule map; adding to the map from inside a callback can crash the whole test server
   ("this.wrapped is null" in GameTestInfo.tickInternal), depending on hash order, so it fails at random.
   Schedule every step from the test body instead (runAfterDelay(5, ...), runAfterDelay(15, ...)).

2. Event listeners a test adds to the Forge bus hear the whole server, and tests run side by side: they go on the bus
   only through TestKit.listen (which takes them off at the test's timeout, so a failing test can't leave one hearing
   every later test) or for a synchronous moment, taken off in a finally; and a sound listener reads where the sound was (getPosition) or whose it was (getEntity), or a
   neighbour's ninja crying out counts as yours (the round 4 "one cry: 3" failure).

3. No game-test file over MAX_LINES lines: a style's tests split by what they cover (WaterStreamGameTests reached
   1,300 lines before the round 8 review asked for the split), with shared helpers in a kit class.

Usage: python3 tools/dev/check_gametests.py   (exit 1 and the file:line of each problem)
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2] / "src/main/java/com/noirm/gametest"
SCHEDULE = re.compile(r"\.(runAfterDelay|runAtTickTime|onEachTick)\(")


# a helper method that schedules is the same trap one step away (whenTicking called itself from its own callback)
HELPER = re.compile(r"\n    (?:public |private |protected )?static [^\n;=]*?(\w+)\(")


def scheduling_helpers(text):
    """Names of the static methods in a file, other than tests, whose bodies schedule something."""
    names = set()
    for m in HELPER.finditer(text):
        annotated = "@GameTest" in text[text.rfind("\n\n", 0, m.end()) + 1:m.end()]
        body = text[m.end():text.find("\n    }", m.end())]
        if not annotated and SCHEDULE.search(body):
            names.add(m.group(1))
    return names


STRING = re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'')


def nested_schedules(path):
    """Every callback sits inside its scheduling call's parentheses, so follow the parentheses (not braces): that
    also catches two calls on one line and a brace-less lambda that runs over several lines."""
    problems, frames, depth = [], [], 0
    text = path.read_text(encoding="utf-8")
    kit = scheduling_helpers((ROOT / "TestKit.java").read_text(encoding="utf-8"))
    names = [r"\bTestKit\." + n for n in kit] + [r"(?<![\w.])" + n for n in scheduling_helpers(text)]
    helper = re.compile(r"(?:" + "|".join(names) + r")\(") if names else None
    for number, line in enumerate(text.split("\n"), 1):
        code = STRING.sub('""', line.split("//")[0])
        calls = {m.end() - 1: m.group(1) for m in SCHEDULE.finditer(code)}  # index of each call's "("
        through = {m.end() - 1: m.group(0)[:-1] for m in helper.finditer(code)} if helper else {}
        for i, ch in enumerate(code):
            if ch == "(":
                if i in through and frames:
                    problems.append(f"{path.name}:{number}: {through[i]} schedules, and is called inside a scheduled callback")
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
    for number, line in enumerate(lines, 1):
        if path.name != "TestKit.java" and "EVENT_BUS.addListener(" in line:
            after = "\n".join(lines[number:number + 15])
            if not re.search(r"finally\s*\{[^}]*EVENT_BUS\.unregister", after):
                problems.append(f"{path.name}:{number}: a listener added to the event bus directly: use TestKit.listen"
                                " (or take it off in a finally right after)")
    for number, line in enumerate(lines, 1):
        if re.search(r"Consumer<\s*PlayLevelSoundEvent", line) and "listen(" not in line:
            body = "\n".join(lines[number - 1:number + 8])
            if "getPosition()" not in body and "getEntity()" not in body:
                problems.append(f"{path.name}:{number}: a sound listener that doesn't check where the sound was")
    for number, line in enumerate(lines, 1):
        if re.match(r"\s*(TestKit\.)?listen\(", line):
            problems.append(f"{path.name}:{number}: TestKit.listen's result thrown away: keep it, it's the listener to unregister")
    return problems


MAX_LINES = 1000


def too_long(path):
    lines = path.read_text(encoding="utf-8").count("\n")
    return [f"{path.name}: {lines} lines (over {MAX_LINES}): split it by what the tests cover"] if lines > MAX_LINES else []


def main():
    files = sorted([*ROOT.glob("*.java"), *(ROOT.parents[4] / "senrigan/java/com/senrigan/gametest").glob("*.java")])
    problems = ([p for f in files for p in nested_schedules(f)] + [p for f in files for p in loose_listeners(f)]
                + [p for f in files for p in too_long(f)])
    for p in problems:
        print(p)
    if problems:
        print("Schedule each step from the test body (nested scheduling can crash the test server at random); unregister"
              " every listener and filter what it hears to your own test.")
        return 1
    print("game tests OK: no nested scheduling, every listener unregistered and filtered, no file over"
          f" {MAX_LINES} lines")
    return 0


if __name__ == "__main__":
    sys.exit(main())
