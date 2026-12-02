---
name: add-player-data
description: Decide where new player state lives in NOIRM and wire it - a ShinobiData sub-object synced to the client, or server-only persisted NBT that survives death, or in-memory state - with saving, death/respawn and test notes. Use whenever a system needs to remember something about a player.
---

# Where player state goes

| The client needs it (HUD, screens) | **A ShinobiData sub-object** (`player/ShinobiData`, like `eyes()`, `biju()`): save/load in its NBT, synced by `PowerPackets.SyncPowers` (call `data.markPowersDirty()` / `markDirty()`). Packets change: `python3 tools/dev/protocol.py bump` once per branch. |
| Server only, kept through death | **Persisted NBT:** `player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)`, a sub-compound under your key, written back with `put(PERSISTED_NBT_TAG, …)`. Forge copies it on respawn. Example: `world/hunt/Heat` (heat, bounty, cooldowns), `BingoEvents.GIFT_TAG`. No packets. |
| Server only, reset on death is fine | Plain `player.getPersistentData()` (e.g. `Downed.WOUNDED_TAG`). |
| Only while it happens (a hunt, a downed state) | A static `Map<UUID, State>` in your system, cleared in `ServerStoppedEvent`, ended on `PlayerLoggedOutEvent`. |

## Times
- "Minutes of play" → the play-time stat (`WildSpawner.playedTicks(serverPlayer)`): offline time doesn't count.
- "Game time" → `level.getGameTime()` (moves only while the world runs).

## Tests
- `ProgressGameTests.player(helper)` makes a real `ServerPlayer` (not in the level's player list: tick your system for
  it directly). It has **spawn protection**: `hurt` does nothing; post `ForgeHooks.onLivingDeath(player, source)` or a
  `LivingAttackEvent` on `MinecraftForge.EVENT_BUS` instead. Call `ProgressGameTests.leave` at the end.
- `FakePlayer` (`FakePlayerFactory.get`) for powers tests; systems may skip fake players on purpose.
