# Orchestrator handoff

_Last brought up to date 2026-12-09 (genetics research done, questions page out). First filled in 2026-12-03 after the v0.11 round. Originally a template filled from `docs/STATUS.md` and the `WAVE_*.md` briefs on 2026-12-03. **The orchestrator must correct it**
(this was written without seeing the live sessions or the PR list). Update it after every start, merge and delivery
(skill `orchestrate`). A fresh orchestrator reads this first, then `STATUS.md`, then the progress map's `questions`
and `notes`._

## Open PRs
- #31 and #32, the genetics research PRs (docs only), are landed through the orchestrator branch's PR. GitHub marks
  them merged when that PR merges.
- Everything else through v0.18 (0.37.0) is merged.

## Running sessions
None. The genetics research sessions R1 and R2 finished and were told to stand down.

## Waiting on the owner (playtests and questions)
- **The genetics questions page:** https://claude.ai/artifact/8wHVCpaZwV1jQZfQbkXDs6
  - 24 ideas and 157 questions, plus a "Build it?" pick per idea.
  - The answers are in the page's database: `ArtifactData` `list` on `answers` and `ideas`, `get` on
    `general/note`.
  - Wait for the owner to say they're done, then plan the genetics build waves from the answers (`WAVE_GENETICS.md`
    Phase 2 and 3).
- **Unanswered v0.18 questions** (asked in chat 2026-12-09):
  1. Is 30% pure right?
  2. Should perks lean 60/40 or 50/50?
  3. Is the dormant kekkei genkai's 25% + 25% per crisis right?
  4. Hōzuki hydrification: bloodline or taught art?
  5. Are the famous families too light?
  6. Akimichi pill costs?
  7. Is the rival pace too pushy?
  8. Should "last of your clan" get a quest line?
  9. Are 0–2 chronicle events a day too many?

  Also unanswered: Orochimaru (takeover odds, the Edo Tensei health cost, how the marks and snakes look) and
  Jiraiya (does he stay away until Pain, the chief toad's pipe and blade, bond pace).
- **Playtests:** the jars v0.16 (DNA + Jiraiya), v0.17 (Orochimaru) and v0.18 (two clans, the clan revision, the
  living world). The body-water HUD bar has not been seen in a real client yet.
- **Older WG-2 questions** are on the progress map.

## Queued waves
1. Genetics build waves, from the owner's answers. Split them by theme, for example:
   - bodies: Kawaki's body, prosthetics, Level 2, the Kabuto path;
   - labs: Amado, the clones, the organ bank, the Mitsuki vat;
   - god-tier: Kāma, Jōgan, chakra fruit, God Trees, Shinjutsu;
   - Akatsuki and Sound bodies.
2. Tsunade: gambling towns, cheating at dice, a random bad omen, no permanent cost.
3. Motivation (`WAVE_MOTIVATION.md`): goal tracker, level-ups, unlock trees, genin team, training goals.
4. Follow-ups from v0.18:
   - use the clan `home` field in the living world;
   - a news-history screen;
   - relic names for generated clans;
   - both clans' wearables in the creator.
5. WG-2 places (`WAVE_WORLDGEN.md`), the other tailed beasts (built like Shukaku), and a flaky-test hunt
   (`aburameNinjasWearCoats`, `ninjaLandsAndStandsOnWater`, `dodgeIntoCounterLandsBehind`; skill
   `fix-flaky-test`).
6. On hold by the owner: Pain and the Rinnegan, and reincarnation (Asura/Indra).

## Reserved numbers
| Wave | mod_version | PROTOCOL_VERSION | Status |
|---|---|---|---|
| v0.11 world part 1 | 0.29.0 | 44 | on main |
| process fixes (tooling) | unchanged (0.29.0) | unchanged (44) | on main (#17) |
| feel fixes (`WAVE_FEEL.md`) | 0.30.0 | 44 (no packets) | merged (#19) |
| biome beauty (`WAVE_BIOMES.md`) | 0.31.0 | 44 (no packets) | merged via #21 |
| Sannin part 2: Jiraiya + toad partner + summon system | 0.34.0 | 47 | merged (#23); jar delivered (with DNA) |
| Clan DNA + Hashirama cells (`WAVE_DNA.md`) | 0.33.0 | 46 | merged (#24) |
| Orochimaru | 0.35.0 | 47 (no packets) | merged (#25); jar delivered |
| Fixes (downed stat spike, Hōzuki water meter) | 0.35.1 | 48 | merged (#26) |
| Clan revision from the owner's clan book | 0.36.1 (was 0.35.2) | 49 | merged (#28) |
| Unique A: Bloodlines (two clans, chakra identity) | 0.36.0 | 49 | merged (#29; #27 closed) |
| Unique B: Living world (world roll, origins, rival, Seven Swordsmen, event popups) | 0.37.0 | 50 | merged (#30); v0.18 jar delivered |
| Genetics research R1 (Boruto science) | — | — | done (#31, docs only, landed via the orchestrator branch) |
| Genetics research R2 (Naruto bodies) | — | — | done (#32, docs only, landed via the orchestrator branch); the owner answers 157 questions on https://claude.ai/artifact/8wHVCpaZwV1jQZfQbkXDs6 (how to read them: `WAVE_GENETICS.md` Phase 2) |
| Genetics G1: Born different (births, secret births, kill switches, simple engineered body and Kāma) | 0.38.0 | 51 | merged (#34); jar released |
| Genetics G2 part 1: Amado and his labs (+ stacking modes, downed ninjas stop, Jūgo's nature absorption, clean DNA implants) | 0.39.0 | 51 (no packets) | merged (#35); released |
| Genetics G2 part 2: prosthetic arms, the Kote, the tool bench, Amado's lab child | 0.40.0 | 52 | merged (#36); released |
| S1 Science that trains (tech age, gauge, scan, simulator dimension, training gear, drugs, machines, tech views) | 0.41.0 | 53 | merged (#37); released |
| S2 The mindscape (dimension, nine trials, Taiko and the Falls of Truth, mind seal scroll; far-start origin void fix) | 0.42.0 | 54 | merged (#38); released |
| Unique runs wave 1: the world table (run settings, presets, odds tiers, pity, world rules, quirks, run card; `WAVE_UNIQUE_RUNS.md`) | 0.43.0 | 55 | merged (#39); released |
| Unique runs wave 2: hits that land (impact weight, speed lines, impact frames, jutsu clashes, power moments; `WAVE_UNIQUE_RUNS.md`) | 0.44.0 | 56 | merged (#40); released |
| Unique runs wave 3: gifts and flaws (~150 gifts, families, hidden and sleeping gifts, rule gifts, starts, cures; `WAVE_UNIQUE_RUNS.md`) | 0.45.0 | 57 | merged (#41); released |
| Unique runs wave 4: the VFX base and the beast cloak (effect files, chakra shader, ink outlines, Low/High/Insane, cloak V1/V2, physical tails, nine looks, full mode, seal glow; `WAVE_UNIQUE_RUNS.md`) | 0.46.0 | 58 | merged (#42); released |
| Unique runs wave 5: trait tiers and chakra identity (gift tiers I-V, ~50 combos, flips, masters' lesson; chakra texture, quality, shade, affinity strengths, signature; `WAVE_UNIQUE_RUNS.md`) | 0.47.0 | 58 (no packet change) | merged (#43); released |
| Owner patch: the beast cloak loses its outer shell (a body coat with more flames and the old aura); gore without blood, light bruises, rarer lost limbs (`WAVE_UNIQUE_RUNS.md`, "0.47.1") | 0.47.1 | 58 (no packet change) | merged (#44); released |
| Unique runs wave 6: auras and Sage Mode (aura states, charging look, shapes, named looks, sensing through walls; sage schools, marks, imperfect features, petrifying from the feet; `WAVE_UNIQUE_RUNS.md`) | 0.48.0 | 59 | branch `claude/project-thread-88nn9f` |
| next | 0.49.0 | 60 | unique runs wave 7, clan trees; then waves 8-17 in `WAVE_UNIQUE_RUNS.md` (one version each, 0.50.0..0.59.0; protocol only when packets change) |
Rule: waves never pick their own; take the next free pair here, then confirm with
`python3 tools/dev/protocol.py check origin/main`.

## The owner's standing rules
- New to programming: plain language, small steps, each milestone ends in something playable.
- Priorities: combat feel → training and masters → villages and world gen → exploration. Missions secondary. Single-player first.
- No artist: placeholders, vanilla textures, our own generated art; owner references are mood only; never copy NYDO.
- The name NOIRM stays. The owner tests builds: screenshots are never deliverables.
- Keep context fresh: STATUS, CHANGELOG, INDEX, progress map at the end of every session (`wrap-up`).
- Process (docs/PROCESS_REVIEW.md): one session per wave, at most 2 at once, waves report "PR #N green", the release bar
  is one fresh local full run plus green CI, a frozen brief during a wave, rotate the orchestrator every few waves
  (needs the owner's go-ahead).
- Commit trailers: `Co-Authored-By` and `Claude-Session`, and no model names anywhere else.
