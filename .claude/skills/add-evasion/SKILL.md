---
name: add-evasion
description: Add or change an evasion in NOIRM (a dodge picked by context - a roll, slip, backflip, circle step, a style's own sway or step, a ninja technique like the Substitution) - the JSON in data/noirm/combat/evasions/, its priority and context, who may use it, its follow-ups, its pose and its test. Use for any new dodge, any "this dodge feels wrong", or a style or clan that should evade its own way.
---

# Add an evasion

Read first: `docs/COMBAT_DESIGN.md`, section "Evasions, struggles, tells and pattern memory" (the table of the current
set and every field). Code: `combat/Evasion` (the schema), `Evasions` (context and choice), `CombatSystem.performEvasion`.

1. **Copy the closest file** in `src/main/resources/data/noirm/combat/evasions/` to `<name>.json` (id `noirm:<name>`).
   Keep a `_comment` line saying what it feels like.
2. **Context and priority.** `when` flags are true = must, false = must not, absent = either. The highest priority among
   matches wins: generic 0–60, style evasions 70–79, ninja techniques 85–95. A style one needs `who.styles`.
3. **Numbers.** `timing` (ticks / iframes / perfect), `cost.stamina` (× 20), `motion` (`dash` / `orbit` / `wall` / `none`;
   `speed`, `lift`, optional `curve`). Keep the default set's feel: 6 i-frames and a 3-tick perfect window are normal;
   a bigger perfect window must cost something (less motion, a cooldown).
4. **Follow-ups.** Always a `counter` (its window). Add `dash_strike`, `fast_attack`, `jutsu` or `evasion` (`into`) only
   when the move asks for it.
5. **A jutsu evasion** names `jutsu` and `action` (`jutsu` casts it at once; `substitution` arms the log): the jutsu's
   own chakra and cooldown are paid by `JutsuCaster.castAsEvasion`, and the fighter must know it.
6. **Pose:** reuse a `dodge_*` clip, or copy one to `assets/noirm/player_animation/evade_<name>.json` (rename the key
   inside). Snake-case bone names (`right_arm`).
7. **Test:** add the id to `EvasionGameTests.evasionDataLoads` and a context line to `evasionPickedByContext`; run
   `tools/dev/test.sh evasion,dodge`. Add a `docs/TUNING.md` row only for a new kind of number.
- **Never hand-edit generated files:** the `dodge_*` animations and the move JSON come from `tools/animgen` (`gen_styles.py`, `gen_anims.py`, `gen_moves_unarmed.py`); change the generator (`docs/GENERATED.md`). Evasion JSON in `data/noirm/combat/evasions/` is hand-written.
