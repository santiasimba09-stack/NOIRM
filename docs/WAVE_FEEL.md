# Wave: feel fixes (owner, 2026-12-03) — reserved v0.12 = 0.30.0, protocol 45

The owner's order: **feel fixes first**, then the Sannin, then motivation. The biome beauty pass runs in parallel
(`docs/WAVE_BIOMES.md`).

## The owner's words (summary)
- "Health should scale faster and higher; fights end too fast." The owner chose **more health for everyone**: players
  and ninjas both, scaling faster with Vitality and rank, so fights between equals last about 3–4× longer while
  damage stays readable. **A fully trained ninja has 200+ hearts.**
- "Masters shouldn't require a rank or mastery of something. They should be progressive missions or tests: if you
  pass, you get the ability."
- "The sparrings: I want them to hold back a lot more. I met Kakashi, started a spar, and he one-shot me. Make him
  adapt to the player's level, with his cap: he can't scale higher than his own stats."

## What to build
1. **A health curve for everyone.**
   - **Players:** about 15 hearts at the start, rising quickly with Vitality and rank: ~40 by chūnin, ~100 by jōnin,
     200+ at the top (fully trained, high Vitality). Replace the flat `HEALTH_PER_VITALITY = 0.5`.
   - **NPC ninjas** follow the same curve from their stats and rank, so fights between equals last 3–4× longer.
     Bosses (legends, Kage, masters, tailed beasts) scale too.
   - **Damage stays readable:** don't multiply damage. Check healing, regen, pills, medical jutsu, the downed
     threshold, fall and fire damage, and the jutsu that deal % or flat damage, so nothing becomes trivial or
     impossible. Vanilla mobs stay vanilla, a small threat to a strong ninja, which is fine.
   - **A compact health display:** vanilla hearts can't show 400 HP. Show a NOIRM health bar with numbers (HUD kit,
     Shoji look) and hide the vanilla hearts when the bar is on (config toggle).
   - Add rows to `TUNING.md`. Run the balance simulator before and after.
2. **Sparring adapts to the player.**
   - In a spar, a master's effective stats are **min(their own stats, the player's stats × a small edge, about
     1.1–1.25)**. Their damage per hit is capped at a share of the player's max health (for example 12%), so a spar
     can never one-shot.
   - They keep their techniques and style, scaled down. They never exceed their real stats.
   - This applies to every master (Guy, Rensai, Tsubaki, the Stone Hermit, Shibi, Kakashi, and future ones).
   - The real boss fight (hitting them twice) stays full strength.
3. **No rank, stat or mastery gates on masters.**
   - Replace lesson requirements like "taijutsu 30, rank chūnin, mastery ★2" with **progressive tests or missions**:
     each lesson is unlocked by passing its trial (a spar goal, a drill, a field task, an errand), as in the arc
     steps.
   - Pass it and you get the ability. Earlier lessons in the chain must still come first.
   - Convert every existing master's JSON. Keep bond tiers (they come from doing things with the master).
   - Apply the same to Kakashi's arcs where they check stats.
   - Tests: no lesson needs a rank, stat or mastery value; passing the trial grants the lesson.

## Rules
- Use the `start-wave` skill, version 0.30.0 / protocol 45 (bump only if packets change).
- Tests: quick runner while working; at the end, `tools/dev/test.sh --once` plus green CI.
- No screenshots.
- Report "PR #N green" to the orchestrator.

## As built (2026-12-03, branch `claude/wave-feel`, v0.30.0, no packet changes: protocol stays 44)

### 1. The health curve (`health/HealthCurve`)
- **Max health = 30 + 3.5 per vitality point above 10 + a rank bonus** (academy 0, genin 10, chūnin 25, jōnin 60,
  ANBU 80, kage candidate 110). A new player has 30 (15 hearts), a chūnin with vitality ~21 about 90, a jōnin with
  vitality ~36 about 180, a kage candidate with vitality 85 about 400 (200 hearts). Replaces `HEALTH_PER_VITALITY = 0.5`.
- **NPC ninjas:** the same curve from their vitality, their "rank" from their strength (15 / 28 / 45 / 65 / 80, the
  class lines), plus 20 (they always had a little more than players). Legends, Kage and masters are ninjas, so they
  follow it; **tailed beasts** ×3.5 (`TailedBeast.HEALTH_CURVE_SCALE`). Vanilla mobs stay vanilla.
- **Past vanilla's 1024 cap:** `RangedAttributeMixin` clamps max health at 100,000 instead.
- **The player's modifier is now permanent** (saved), so logging in with 300 health no longer clamps you to 20; full
  health stays full when the bar grows (also after a respawn).
- **Heals keep their share of the bar:** every heal (food regeneration, pills, medical jutsu, potions) is ×(new curve ÷
  old formula) for players and ninjas (`HealthEvents`); heals that were already a share of max health (awakening, the
  beast's rescue, the seal snap) use `HealthCurve.healShare`.
- **The world's own damage keeps its share too:** falls, fire, lava, drowning, freezing, cactus, suffocating (no attacker) are × the same
  ratio; `/kill` and the void are untouched. Blows and jutsu are **not** multiplied: that's what makes fights longer.
- **Vitality XP is per point of the old bar**, so a bigger bar doesn't train vitality faster (no runaway loop).
- Share-based rules (downed threshold, spar end, DUR XP, Tsukuyomi, gore) already worked as shares; nothing to change.

### 2. The health bar (`ShinobiHudOverlay`)
A "HEALTH 312/400" row above chakra in the top-left corner (gold while you have absorption), numbers always shown;
vanilla's hearts are hidden while it's on. Toggle: `healthBar` in `config/noirm-client.toml` (each player).

### 3. Spars adapt (`MasterNinja.applyStrength`, `MasterSystem.sparEdge`)
- In a spar a master's speed, taijutsu and vitality are **min(their own, yours × 1.1)**; for Kakashi the edge grows
  +0.015 per arc you finished, at most ×1.25. The old `test.level` and `test.min_taijutsu` are gone.
- **One blow takes at most 12 % of your max health** (`SPAR_HIT_CAP`), jutsu included: a spar needs at least 7 blows
  before it ends at your `end_health`. They keep their moves, style and jutsu.
- The real boss fight (provoking a canon master) is untouched: full boss stats, no cap.

### 4. Lesson trials instead of gates (`master/LessonTrials`)
- Lessons lost `taijutsu`, `speed`, `control`, `rank` and `mastery`. Each lesson (not services) has a **`trial`**: steps
  of the arc kinds (drill, field, spar, errand, wait, story). Asking for the lesson starts it (the screen shows
  "Trial 2/3: …"); passing the last step teaches the lesson. Earlier lessons (`after`), the price in ryo, the nature
  affinity and the master's test still apply. Several trials can run at once.
- Every master converted (Guy 7, Tsubaki 8, Rensai 8, Shibi 3, the Stone Hermit 3). Kakashi's lessons were already arcs;
  their `speed` gates were removed. Bond tiers stay.

### Simulator (`tools/balance/simulate.py`, now with a "Health and fight length" table)
Equal fights, hits to go down (an equal NPC on you / you on it), old → new:
academy 5.2 → 7.8 / 9.9 → 12.2; chūnin (h12) 4.0 → 14.7 / 7.6 → 15.8; jōnin (h20) 4.8 → 25.9 / 8.4 → 21.3;
ANBU (h40) 5.2 → 32.2 / 12.2 → 38.7. Longer fights cost time: by 60 h the normal player is ANBU at power 75 (was a
kage candidate at 90); chūnin at 10 h and jōnin at ~20 h are unchanged.

### Left for later / questions
- Players got tougher than ninjas at the top (6× vs 3.4×): `difficulty.npcHealth` / `npcDamage` can rebalance it.
- The ninken in the bell test aren't under the 12 % cap (only the master's own blows are).
