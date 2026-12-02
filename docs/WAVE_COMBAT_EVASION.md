# Wave: combat evasion (NOIRM v0.9)

_Branch `claude/wave-combat-evasion`, started 2026-12-02. The owner's approved plan, in short, then the design as built._

## What the owner asked for (four parts)

1. **Data-driven evasions.** The one hard-coded dash (back / side / forward with i-frames and a perfect-dodge counter)
   becomes a system that can grow. Each evasion is a JSON file: its motion, i-frames and perfect window, stamina and/or
   chakra cost, cooldown, animation, the context it needs, who may use it (everyone, a style, a clan, a rank, an
   unlock) and its **follow-ups** (what it can cancel into, each with a window). **Context picks the evasion**, not only
   the direction: circle-step (locked on, sideways), slip (tapped as a hit comes in), backflip (holding back), forward
   step, air step, wall kick-off, and the roll as the fallback. Ninja evasions in the same system: Substitution
   (perfect timing, a log takes the hit), Body Flicker (long, costs chakra), the Hyūga Rotation (a guard-evasion), and
   style evasions (Drunken Fist sway, Iai draw-step, plus 1–2 more). The current feel stays the default; NPCs use the
   same system.
2. **Clashes and struggles.** When two strong attacks meet (heavy vs heavy at the same moment, a weapon lock,
   jutsu vs jutsu), both fighters lock facing each other for 1–3 s: the player mashes, NPCs push by power. The winner
   knocks the loser back or staggers them; a tie throws both back. A shared bar, shake and sparks. Only when strong
   moves truly meet.
3. **Enemy tells.** Strong NPCs and bosses show a readable tell before big attacks: a glint, a wind-up pose, a sound,
   and a colour that says parryable or unblockable. 6–12 ticks, scaled by difficulty. Tell data lives in the move JSON.
4. **Combo memory.** NPCs remember your recent patterns (the same string, the same opener, a spammed jutsu) and start
   guarding, parrying or evading them more. It fades, so variety pays. Genin adapt a little, jōnin and Kage fast. A
   subtle cue when they "read" you.

Rules: cheaper and better (at most 2 helpers), no screenshots as deliverables, one client smoke run, tests for every
mechanic, numbers in JSON or constants with `TUNING.md` rows, `COMBAT_DESIGN.md` gets "how to add an evasion".

## Design as built

### 1. Evasions (`combat/Evasions`, `data/noirm/combat/evasions/*.json`)

- The dodge key (and NPC AI) asks `Evasions.choose(entity, context)`: every evasion the fighter **may use** whose
  **context matches** is a candidate; the highest `priority` wins. The `roll` (priority 0, no context) always matches,
  and takes its numbers from the style's own dodge (`identity.dodge`), so every style's dodge feels as it did.
- Context the server reads: the direction (forward / back / side / none), **back held** (the client counts how long
  S has been held; at least 5 ticks = holding back), locked on (`SpaceTimeInput.lockTarget`), airborne, next to a wall,
  crouching (the ninja modifier), guard held, and an **incoming hit** (an enemy within reach, facing you, in its last
  wind-up ticks or active frames).
- **Who:** `styles`, `clans`, `min_class` (D…S, the fighter's class), `jutsu` (must know it; its chakra and cooldown
  are paid), `min_taijutsu`/`min_speed`.
- **Follow-ups:** `counter` (on a perfect dodge: the style's counter, from behind or beside), `dash_strike` (the next
  attack comes out as a dash strike), `jutsu` (a jutsu may start before the evasion ends), `evasion` (cancel into
  another evasion, by id). Each has `window` ticks (and `opens`, the tick it opens; default the end of the i-frames).

The default set (the numbers keep today's feel: 20 stamina, 10 ticks, 6 i-frames, 3 perfect):

| Evasion | Context (priority) | Feel |
|---|---|---|
| `roll` | fallback (0) | the style's own dodge, unchanged |
| `forward_step` | moving forward (10) | a short step in; dash-strike follow-up |
| `backflip` | holding back (20) | a back handspring out of range, a little longer; cancels into air step |
| `circle_step` | locked on, sideways (30) | orbits the target ~70°, ends facing them |
| `wall_kick` | next to a wall (40) | kicks off the wall, away and up; cancels into air step |
| `air_step` | airborne (50) | a mid-air hop (once per jump), resets the fall |
| `slip` | a hit is landing right now (60) | a tiny sway, almost no movement, a 20-tick counter window |
| `drunken_sway` | Drunken Fist (70) | a stumbling sway in a random direction; the counter comes from wherever you staggered |
| `draw_step` | Iai, sideways or back (70) | a side step that keeps the hand on the hilt: the next attack is a counter-speed draw |
| `gale_step` | Wind Step, any direction (70) | a long, light glide for half the stamina |
| `crane_leap` | Crane, holding back (75) | a high back leap that lands you in the air (air kicks) |
| `rotation` | Hyūga, guard held (90) | casts the Rotation (its own chakra and cooldown) |
| `substitution` | crouching + incoming hit (95) | the log takes the hit, you reappear behind (its chakra, its cooldown) |
| `body_flicker` | crouching, no hit incoming (85) | the Body Flicker (its chakra, its chain), behind a locked target |

### 2. Struggles (`combat/Struggle`, `data/noirm/combat/struggle.json`)

- Starts when two **heavy** moves are active against each other within reach in the same few ticks, when two armed
  fighters strike into each other's active frames (a weapon lock), or when two strong jutsu projectiles of opposed
  fighters meet with powers close together (within 35%). Never for light trades.
- Both fighters freeze facing each other; a meter starts at 0 (−1 = A loses, +1 = A wins). Each side pushes:
  players by mashing attack (each press pushes, faster presses push more), NPCs by power every few ticks.
- Ends when the meter reaches ±1 or time runs out (40 ticks = 2 s; a tie under 0.2 from the middle). The winner
  knocks the loser back and staggers them; a tie throws both back. A shared bar on the HUD, shake and sparks.

### 3. Tells (`"tell"` in move JSON)

- `"tell": {"ticks": 8, "type": "parryable" | "unblockable"}`. Shown by NPCs only (players don't tell). Strong NPCs
  (class B and up, legends, tailed beasts) show every move's tell; the wind-up becomes at least the tell's length
  (× difficulty: easy 1.25, normal 1, hard 0.85; clamped 6–12). A glint at the hand (white for parryable, red for
  unblockable), a ring and a sound. **Unblockable** moves go through guard (a dodge still works).

### 4. Pattern memory (`combat/PatternMemory`)

- Each NPC keeps scores for what the player it fights did: the opener, each two-move string, and each jutsu. A repeat
  adds 1; scores fade 8% per second. When a pattern's score passes the read threshold the NPC has **read** it: it
  reacts to that pattern's wind-up far more often (guards, parries, evades), and says so once ("He's read your
  pattern!" above the hotbar, and a small glint over its head).
- Adapt speed by class: D 0.4, C 0.7, B 1.0, A 1.3, S and legends 1.6.

## Deferred / not in this wave

- Struggles for melee jutsu (Rasengan vs Chidori held in the hand): the projectile and strike clash covers most of it;
  the held-orb case needs the jutsu to know it's "in the hand". Noted for the solid-jutsu wave.
- Per-evasion custom animations beyond one pose each (most reuse the existing dodge clips).
