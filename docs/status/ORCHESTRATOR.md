# Orchestrator handoff

_Filled in by the orchestrator on 2026-12-03 after the v0.11 round. Originally a template filled from `docs/STATUS.md` and the `WAVE_*.md` briefs on 2026-12-03. **The orchestrator must correct it**
(this was written without seeing the live sessions or the PR list). Update it after every start, merge and delivery
(skill `orchestrate`). A fresh orchestrator reads this first, then `STATUS.md`, then the progress map's `questions`
and `notes`._

## Open PRs
None. Everything through v0.11 and the process fixes is merged on main (PRs #1–#17). Releases v0.20.0–v0.29.0 are on
GitHub (the release workflow publishes on each `mod_version` change on main).

## Running sessions
None. The last ones (worldgen-1, masters-1, combat-evasion, process-fixes) all finished and reported.
Session ids don't need tracking: start new ones from the `orchestrate` skill's template.

## Waiting on the owner (playtests and questions)
- **Playtest:** v0.7 (hunts and wars), v0.8 (crawl and carry), v0.9 (evasions, struggles, tells, pattern memory),
  v0.10 (Kakashi), v0.11 (the NOIRM world), plus the giant Shukaku and the Hyūga wave.
- **Questions for WG-2** (also on the progress map):
  - Is ~4,000 blocks per land right? Are ~150 outposts per land too many?
  - Water lands: keep the long sea bridges, or use boats or sand bars?
  - Should the toads get a model before masters part 2?
  - Forest of Death and training grounds: next to Leaf villages only, or near every hidden village?
  - Uzushio: one per Water land, or rarer?
  - Ryūchi and Shikkotsu: as rare as Myōboku?
  - Tanzaku-style towns: one per land, or only in neutral lands?
- **Decisions asked 2026-12-03:**
  - rotate to a fresh orchestrator (this document is the handoff);
  - a flaky-test hunt session.

## Queued waves
0. Order (owner 2026-12-03): feel fixes (with the biome pass in parallel) → the Sannin (`WAVE_MASTERS.md`, last section) → motivation (`WAVE_MOTIVATION.md`). WG-2 places come with the Sannin (Tanzaku, labs, Ryūchi, Shikkotsu).
1. WG-2: Forest of Death, Uzushio, Ryūchi, Shikkotsu, Tanzaku, ruins (`WAVE_WORLDGEN.md`).
2. Masters part 2: Jiraiya and Tsunade plus a basic summon system (`WAVE_MASTERS.md`).
3. The other tailed beasts, built like Shukaku (Matatabi, Kurama…) once the owner likes Shukaku.
4. Owner's queued requests (`WAVE_NEXT.md`); on hold: Aburame v0.3.1, complex clan work, solid-jutsu wave.
5. Suggested, not started: a flaky-test hunt (skill `fix-flaky-test`), splitting the creature skills into core + advanced.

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
| Genetics research R1 (Boruto science) | — | — | running, session_01KETs217eMZ6RsDBtnwqmVe, docs only (`WAVE_GENETICS.md`) |
| Genetics research R2 (Naruto bodies) | — | — | running, session_01KETs21eiPGzF95ACZET9kJ, docs only |
| next | 0.38.0 | 51 | unreserved (genetics build waves after the owner's answers; then Tsunade, motivation) |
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
