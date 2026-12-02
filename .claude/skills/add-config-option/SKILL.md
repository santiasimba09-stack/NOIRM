---
name: add-config-option
description: Add or change an option in config/noirm-common.toml (NoirmConfig) - the Value field, the spec with its comment and range, reading it in code, the TUNING.md row, and the traps (existing config files keep old values, the defaults test). Use whenever a number or switch should be tunable without code.
---

# Add a config option

1. **Field** in `config/NoirmConfig.java`, in its section block:
   `public static final Value<Integer> MY_THING = value("section.myThing", 20);`
2. **Spec** in the static block, inside the matching `b.comment("...").push("section") … b.pop();` (a new section gets
   its own push/pop with a one-line comment):
   `MY_THING.spec = b.comment("What it does, in plain words.").defineInRange("myThing", 20, 0, 1000);`
   (`define(name, bool)` for switches.) The default in `value(...)` and in the spec must match.
3. **Read it** with `NoirmConfig.MY_THING.get()` (doubles: `NoirmConfig.f(...)`). Hot code may read it every tick: it's
   a plain field.
4. **Docs:** a row in `docs/TUNING.md` (wish, key, meaning, safe range, "config"). `/noirm config` lists it by itself.
5. **Tests:** `NoirmConfig.MY_THING.override(v)` in a test, `NoirmConfig.resetAll()` (or `.reset()`) in a `finally`.
   `ConfigGameTests.defaultsAreTheOldConstants` checks every option is at its default in a fresh file.

## Traps
- **Changing a default doesn't reach existing installs:** Forge keeps the value already written in
  `config/noirm-common.toml`. Say so in the changelog ("delete that line to take the new default").
- The same applies to the test server: a stale `run/config/noirm-common.toml` fails the defaults test after a default
  changes. Move it to your scratch folder and rerun.
- Don't use config for per-world choices: that's a gamerule (`GameRules.register`, see `WildSpawner.RULE`).
