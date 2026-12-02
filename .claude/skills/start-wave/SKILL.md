---
name: start-wave
description: How to start a NOIRM wave (a session that builds the owner's next request) cheaply - branch, write the owner's brief into docs/WAVE_<NAME>.md first, read only what the task needs, plan the tests and the commits, and decide on helpers. Use at the start of any wave or orchestrated task.
---

# Start a wave

1. **Branch:** the one your brief names (`git checkout -b <branch>` from main if it doesn't exist).
2. **Warm Gradle in the background** while you read: `(flock /tmp/noirm-gradle-heavy.lock ./gradlew compileJava -q > <scratch>/warm.log 2>&1 &)`.
3. **Read cheaply:** `CLAUDE.md` (auto), `docs/INDEX.md`, `docs/STATUS.md`, then only the classes you'll touch:
   `python3 tools/dev/codemap.py <word>` lists a package with sizes; `grep -n "public" <File>.java` shows an API without
   reading the file; read big files by line ranges. Big docs: `python3 tools/dev/docsec.py docs/X.md "heading"`.
   Read the progress map's `questions` and `notes` (skill `wrap-up`) before planning.
4. **Write the brief first:** `docs/WAVE_<NAME>.md` with the owner's words summarised, the owner's decisions, the design
   with its numbers, and anything deferred (so the next session starts from it). Add it to `docs/INDEX.md`. Commit.
5. **Plan the tests:** one game-test class per system (`<Feature>GameTests`, own batches for anything that spawns or
   fights). Pick the quick-runner words now (`tools/dev/test.sh hunt,event`); the full suite twice only at the end.
6. **Reuse before building:** wild groups (`WildSpawner.spawn`, encounter JSON with weight 0 for special groups: skill
   `add-encounter`), the yield/recruit flow (`ally/Crew`), `KillXp`, `Ryo`, `Vfx`, vanilla titles and boss bars (no new
   packets). New tunables: skill `add-config-option`. New player state: skill `add-player-data`.
7. **Helpers:** at most 2, only for work that is truly separate (another package, its own tests), briefed with skill
   `helper-rules`, on a cheaper model for routine work. Doing it yourself is usually cheaper than briefing.
8. **Commit often** (WIP commits are fine) with the session's trailers; no model names anywhere.
