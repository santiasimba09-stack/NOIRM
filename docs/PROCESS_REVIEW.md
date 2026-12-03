# Process review after the v0.9–v0.11 round (2026-12-03)

Based on `docs/status/metrics.md` (the clones, Hyūga, Shukaku, world, downed, combat-evasion, masters-1 and
world-gen-1 waves) and on what the orchestrator saw.

## What worked
- **The quick runner plus the 3-line summary** (`tools/dev/test.sh <words>`, `gtsummary.py`) was the biggest win in
  every wave. Red runs were diagnosed from three lines instead of 500 KB logs.
- **One session per wave, with few or no helpers.** Most waves ran with 0–1 helpers, had no merge fights inside the
  wave, and were briefed only once.
- **Data tools:** `lang.py add` (dozens of keys, never hand-edited JSON), `protocol.py`, `codemap.py`, `docsec.py`.
- **GitHub CI:** every PR was tested for free (about 5–7 minutes); the orchestrator only had to read pass or fail.
- **"PR #N green" messages** from wave sessions were cheaper than the orchestrator subscribing to PR events.
- **Offline previews:** `preview.py --anim` caught a jaw bug in seconds, and a game test timed the Byakugan scan.

## Bottlenecks (ranked by cost)
1. **Stale test worlds and config: false failures and out-of-memory, in 5 of 8 waves.** An old `run/world`
   (saved force-loaded chunks, old village spacing, a half-saved world after an out-of-memory kill) and an old
   `run/config` (old defaults) caused red runs, re-runs and investigations every time.
2. **Flaky tests: the "twice green in a row" bar was missed in 3 waves.** A different test failed each time (Amaterasu,
   blood pill, scout kill, wall splat, wards). Each miss cost a full extra suite run (about 5 minutes and a long log)
   plus a rerun of the failing test alone.
3. **Version and protocol collisions between parallel waves, 4 times.** Two waves picked the same `mod_version` or
   `PROTOCOL_VERSION`, which led to extra merge rounds, messages and re-pushes.
4. **Mid-wave changes caused rework, 3 times.** Shukaku was rebuilt once when reference notes arrived; the Hyūga and
   squads waves grew mid-way.
5. **Usage-limit pauses and worker restarts.** With 3 sessions running at once the 5-hour limit hit sooner; each pause
   costs a context reload. WIP commits saved the work every time.
6. **The orchestrator's own context is very large.** This conversation is weeks long, and every turn reloads it.
   That is the largest single token cost now, larger than any wave.
7. **Generated files got overwritten.** Tells were written into move JSON that `tools/animgen` rewrites, then had to be
   moved into code.
8. **Heavy skills.** The creature skills are 12–17 KB each and load in full even for small tasks.
9. **No usage numbers.** Sessions can't see their own token totals, so the metrics stay partial.

## Fixes (applied in this review unless marked)
1. **A fresh test world by default:**
   - `tools/dev/test.sh --twice` (and any full run) starts from a fresh `run/world` and default `run/config`;
   - `--keep` keeps them for speed while iterating;
   - the quick runner keeps the world but clears the force-loaded chunk list (already in place).
2. **Release check = one local full run plus CI,** instead of two local runs. GitHub runs the second full pass for
   free on the PR. This saves about 5 minutes and one large log per wave.
3. **Version and protocol reserved by the orchestrator.** Each wave brief names the version and protocol number it
   may use (for example v0.12 = 0.30.0, protocol 45). Waves never pick their own, so parallel waves can't collide.
4. **A flaky-test hunt** (a small session, *suggested*): root-cause the known flaky list once (most failures are batch
   neighbours or timing), using a fixed test-world seed. After that, a red test is always a real failure.
5. **Freeze the brief.** The owner's new ideas during a wave go to the progress-map notes or the next wave's brief.
   Reference images and key decisions are collected before a wave starts (the `start-wave` and
   `noirm-reference-reading` skills).
6. **Two sessions at a time at most;** a third waits. Smaller waves (4–5 items).
7. **Rotate the orchestrator.** Start a fresh orchestrator session every few waves from a short handoff document
   (`docs/status/ORCHESTRATOR.md`: open PRs, running sessions, queued waves, reserved numbers, the owner's standing
   rules). This is the biggest token saving available. *Needs the owner's go-ahead.*
8. **Generated-file guard:** `docs/GENERATED.md` lists every folder written by a `tools/*gen` script, and the
   `textures` and `add-jutsu` skills tell you never to hand-edit those files.
9. **Leaner big skills:** split the three creature skills into a short core and an `advanced.md` loaded only when
   needed (*suggested* to the next creature wave, so it isn't changed blind).
10. **New skills:**
    - `orchestrate` (orchestrator): turn owner messages into a wave brief, reserve numbers, use the session prompt
      template, set the merge order, release and deliver;
    - `fix-flaky-test`: how to root-cause one (batch isolation, timing by game time, test players' quirks, seeds).

## Owner-side habits that help most
- Collect ideas in the progress-map notes, and start each wave with a fixed list.
- Send reference images before a wave starts.
- Report test results as "what I did → what happened → what I expected".
