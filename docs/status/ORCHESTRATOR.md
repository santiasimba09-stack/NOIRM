# Orchestrator handoff

_Template, filled from `docs/STATUS.md` and the `WAVE_*.md` briefs on 2026-12-03. **The orchestrator must correct it**
(this was written without seeing the live sessions or the PR list). Update it after every start, merge and delivery
(skill `orchestrate`). A fresh orchestrator reads this first, then `STATUS.md`, then the progress map's `questions`
and `notes`._

## Open PRs
| PR | Branch | What | State |
|---|---|---|---|
| ? | `claude/wave-worldgen-1` | v0.11 the NOIRM world, part 1 (merged as #15 on main) | waiting for the owner's playtest |
| ? | `claude/wave-masters-1` | v0.10 canon masters part 1 (Kakashi) | playtest (STATUS says draft PR; check if merged) |
| ? | `claude/wave-combat-evasion` | v0.9 evasion (STATUS: merged on main) | playtest |
| ? | `claude/process-fixes` | tooling only (this change) | draft |
Also unplaytested per STATUS: v0.7 world wave, Giant Shukaku, the Hyūga wave. Check `gh api repos/<owner>/<repo>/pulls`.

## Running sessions
_(none known: fill in id, branch, what, when started. At most 2 at once.)_

## Queued waves
1. WG-2: Forest of Death, Uzushio, Ryūchi, Shikkotsu, Tanzaku, ruins (`WAVE_WORLDGEN.md`).
2. Masters part 2: Jiraiya and Tsunade plus a basic summon system (`WAVE_MASTERS.md`).
3. The other tailed beasts, built like Shukaku (Matatabi, Kurama…) once the owner likes Shukaku.
4. Owner's queued requests (`WAVE_NEXT.md`); on hold: Aburame v0.3.1, complex clan work, solid-jutsu wave.
5. Suggested, not started: a flaky-test hunt (skill `fix-flaky-test`), splitting the creature skills into core + advanced.

## Reserved numbers
| Wave | mod_version | PROTOCOL_VERSION | Status |
|---|---|---|---|
| v0.11 world part 1 | 0.29.0 | 44 | on main |
| process fixes (tooling) | unchanged (0.29.0) | unchanged (44) | this PR |
| next wave | 0.30.0 | 45 | **unreserved: reserve it when you write the brief** |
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
