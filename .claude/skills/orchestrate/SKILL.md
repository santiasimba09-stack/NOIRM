---
name: orchestrate
description: The orchestrator session's playbook for NOIRM - turn the owner's messages into wave briefs, ask the owner questions first, reserve version and protocol numbers, start each wave in its own session, merge in order, build and deliver the jar, keep the progress map and docs/status/ORCHESTRATOR.md current, and hand over to a fresh orchestrator. Use only in the session that coordinates waves, not in a wave.
---

# Orchestrate

You plan, brief, merge and deliver. You don't build features (waves do). Keep your own context small: read
`docs/status/ORCHESTRATOR.md` first (the handoff), then `docs/STATUS.md`, the progress map's `questions` and `notes`.

## 1. From the owner's message to a brief
- Write `docs/WAVE_<NAME>.md` (see `start-wave` step 4: the owner's words, decisions, design with numbers, deferred
  items). 4-5 items per wave. New ideas during a wave go to the progress-map notes or the next brief (freeze the brief).
- **Big waves:** ask the owner first, many questions with options (AskUserQuestion, 2-4 options each, a recommended
  one first). Collect reference images before the wave starts (`noirm-reference-reading`). Record the answers in the brief.

## 2. Reserve numbers
- Next `mod_version` and `PROTOCOL_VERSION`: take the highest in `ORCHESTRATOR.md` "Reserved numbers", `gradle.properties` and
  `python3 tools/dev/protocol.py check origin/main`, add one per wave that needs it (a wave with no packet changes
  gets no protocol number). Write them into the brief and into `ORCHESTRATOR.md` **before** starting the session.
- Waves never choose their own. If a wave runs over or is cancelled, free the number in `ORCHESTRATOR.md`.

## 3. Start a wave (one session each, at most 2 at once; a third waits)
Prompt template:
```
You are building NOIRM wave <NAME>. Start cheaply: read CLAUDE.md, docs/INDEX.md, docs/WAVE_<NAME>.md, skills `start-wave`
and `helper-rules`, then only what the brief needs. Branch: claude/<branch> from <base>. Reserved numbers: mod_version
<x.y.z>, PROTOCOL_VERSION <n> (don't pick others). Rules: quick runner while working, `tools/dev/test.sh --once` at the end
(fresh world), never edit generated files (docs/GENERATED.md), WIP commits, trailers <...>. When done: push, open a draft PR
to <base>, and when CI is green send me "PR #N green" plus a plain-language report and a What-to-test list via send_message
to <orchestrator session id>. Don't subscribe to PR events.
```

## 4. Merge in order
- Oldest/lowest reserved numbers first. Per branch: skill `merge-helper-branch` (lang driver, `protocol.py check`/`resolve`).
- Docs conflicts (STATUS, CHANGELOG, INDEX, WAVE_NEXT): keep **both sides**, newest-first order for CHANGELOG.
- Generated files: rerun the generator, don't hand-merge (`docs/GENERATED.md`).
- Cheapest verify after each merge: `lang.py check`, `compileJava`, then the quick runner for both areas. Full run once at the end.

## 5. Deliver
Skill `release`: build the jar, send the owner the jar with a **What to test** list (plain language, what to try and what
to look for). Then update the progress map (skill `wrap-up`, section 2: systems, releases, roadmap, `meta/now`, questions).

## 6. Keep the handoff current
Update `docs/status/ORCHESTRATOR.md` after every start, merge and delivery (open PRs, running sessions, queued waves,
reserved numbers, owner's standing rules). Commit it with the docs.

## 7. Rotate
Every ~3 waves (or when your context is heavy), stop and write the handoff; the owner starts a fresh orchestrator from
`docs/status/ORCHESTRATOR.md`. Say so before it gets big, not after.
