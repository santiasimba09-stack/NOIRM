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
