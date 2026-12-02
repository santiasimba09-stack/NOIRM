---
name: add-encounter
description: Add a kind of NPC ninja group to NOIRM - a wild encounter (data/noirm/encounters/*.json), or a special group a system spawns itself (hunters, war squads, bosses) with its own targeting, steering, tags and clean despawn. Use for any new group of ninjas in the world, world event or ambush.
---

# Add a group of ninjas

## A wild encounter (turns up by itself)
1. `data/noirm/encounters/<id>.json` (fields: `EncounterType`): `weight`, `night_weight`, `min_size`, `max_size`,
   `hostile`, `leader_strength`, `member_strength` (× the area's danger), `outfit` (`clan`, `village`, `rogue`),
   `same_clan`, `hunts_rogues`, `defends_players`, `min_distance`, `min_played_minutes`. Reloads with `/reload`.
2. Lang: `python3 tools/dev/lang.py add encounter.noirm.<id> "A …" "Un …"`.
3. Test: `WildGameTests` style: `WildSpawner.spawn(level, id, pos, danger, random)` and check the group.

## A special group a system spawns (hunters, war squads, a boss)
1. Encounter JSON with **`"weight": 0, "night_weight": 0`** (never picked by the wild spawner) and a constant in
   `world/wild/Encounters`.
2. Spawn with `WildSpawner.spawn(level, id, spot, danger, random[, palette])`: you get ordinary wild ninjas (group AI,
   alerts, caps, sweeps for free). `WildSpawner.findSpot(level, origin, random, min, max)` finds open ground (needs sky:
   in game tests it fails underground, so fall back to `HunterSquads.nextTo`-style spots).
3. **Who they attack:** add a branch to `WildNinjas.wouldAttack` that returns your system's `Boolean` (null = not yours),
   like `WorldEvents.soldierWouldAttack` / `HunterSquads.wouldAttack`. Allies: `SparringNinja.isAlliedTo` hook
   (`WorldEvents.sameSide`). Picking fights at all: `WildNinjas.seeksFights`.
4. **Moving them yourself:** return true from a `steers(ninja)` hook in `WildTravelGoal.canUse`, then navigate them in
   your once-a-second tick.
5. **Bookkeeping without scans:** keep a `Map<UUID, …>` of your live ninjas; tag them in persistent data; in
   `EntityJoinLevelEvent` cancel any tagged ninja your system no longer knows (after a restart); remove on
   `EntityLeaveLevelEvent` / death. Set `setPersistenceRequired()` only if you discard them yourself at the end.
6. **Rewards:** `KillXp` gives kill XP by itself; ryo with `Ryo.give(player, NoirmConfig.ryoReward(n))`.
7. **Announcements:** vanilla titles (`ClientboundSetTitleTextPacket`…) and `ServerBossEvent`: no new packets.
8. Skip automatic starts on the test server (`TestWorld.isTestServer`); give tests public `start`/`advance`/`stop`.
See `world/hunt/HunterSquads` and `world/event/WorldEvents` (docs/WAVE_WORLD.md) for full examples.
