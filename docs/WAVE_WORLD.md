# The world wave: hunter squads, wars, more villages, the downed system

The owner's brief (2026-12-02), in our words, with the design as built. **Part B** (hunter squads and world events) is
built in NOIRM v0.7 (= v0.24.0, branch `claude/wave-squads-wars`). **Part A** (villages, more wild ninjas, the downed
system) is the **next** session: it is written down here so that session starts from it.

## What the owner said

Ninjas are sometimes hard to find, and villages are too rare (the owner found only two, both in deserts). The owner
wants:
1. ninja squads that follow you, learn about you, then try to kill you in an ambush;
2. world events like wars, with far more ninjas and more XP;
3. villages and outposts that are much more common;
4. a downed system instead of instant death.

Order chosen by the owner: **Part B first** (1 and 2), **Part A next** (3 and 4).

## Part B: hunter squads (built in v0.7)

### Heat: who gets hunted
Each player has a **heat** score (0-100, `/noirm hunt` shows it and why). It's worked out fresh each time from:

| Source | Heat |
|---|---|
| Ninja class (D 0, C 6, B 12, A 18, S 24) | +6 per class |
| Rank (genin +3 … Kage candidate +15) | +3 per rank |
| Your own bounty (grows when you kill hunters, halves after each quiet hour) | +1 per 100 ryo, up to +20 |
| Uzumaki "loud chakra" (the `chakra_beacon` perk) | +10 per extra ×1 |
| A tailed beast sealed in you | +15 |
| Sharingan / Byakugan | +8 / +6 |
| Killing hunters | +4 each (fades: −1 per 10 minutes) |
| Time since your last hunt | +1 per 10 minutes, up to +20 |

A player under **10 heat** is never hunted. Higher heat means a squad picks you sooner and is bigger and stronger: the
squad's strength is the area's **danger level** (the same one wild ninjas use) × (1 + heat/100), with 3 + heat/25
members (at most `hunts.maxSquad`, default 6).

### How often
Every minute, a player who isn't being hunted has a `0.02 × heat/30 × hunts.ratePercent/100` chance of drawing a
squad: at 30 heat, about one hunt every 50 minutes of play; at 60 heat, every 25. After a hunt ends there's a
**cooldown** (`hunts.cooldownMinutes`, default 20). Never in a player's first `hunts.safeStartMinutes` (default 60) of
play, never within 300 blocks of the world spawn in the first 2 hours, and never within `hunts.graceMinutes` (default
10) of respawning.

### Phase 1: shadowing (about 2 minutes)
One **scout** turns up 36-48 blocks behind you. It's hidden (invisible, crouching, keeps 28-40 blocks away and out of
your way). You can notice it:
- **cues** now and then: rustling leaves behind you, "you feel watched…" on the action bar, and a short **glimpse**
  (it shows itself for two seconds on a ridge);
- **sensing reveals it** (it glows for a while): an open **Byakugan** within its sight range, the **sensor** talent or
  clan perk (24 blocks + 16 per point), or your **hound** within its smell range (the hound tells you).

**Killing the scout, or hurting it enough that it flees, before it reports cancels the hunt** (and adds heat).

### Phase 2: gathering information (up to 3 minutes)
The scout keeps watching and studies your fights (it needs about 20 seconds of you fighting, or it reports what it has
at the end). It learns your **main nature** (your strongest affinity), your **fighting style**, and your **eyes**
(Sharingan, Byakugan, a tailed beast). Then it reports (the scout leaves) and the squad prepares:
- **counter-natures**, from the same nature wheel jutsu clashes use (`data/noirm/jutsu_clash`): Water beats Fire, Fire
  beats Wind, Wind beats Lightning, Lightning beats Earth, Earth beats Water. Every hunter learns the nature that beats
  yours, and their jutsu set is rolled again with it;
- **against a Sharingan**: the hunters avoid your eyes, so your genjutsu catch them half as often;
- **against your style**: they know it (the report names it); no special counter yet.

### Phase 3: the ambush
The squad waits (up to 10 minutes) for a **bad moment**: night, you below half health, you under 30 % chakra, or you
in a fight with something else. Then:
1. **Warning** (fairness): a sharp whistle and a smoke puff 3 seconds before the strike, with "Ambush!" on screen.
2. They **encircle** you (10-14 blocks out, evenly around) and open with **traps**: a smoke bomb (a second of
   blindness), ninja wire (a short slow), and an explosive tag that goes off near you (no terrain damage).
3. They fight as a wild group (the existing group AI: group mates join each other's fights).
4. **Rewards** scale with the squad's strength: kill XP as usual (stronger squads teach more), plus ryo per hunter
   killed (40 × the squad's strength ÷ 10), and a 25 % chance of a jutsu scroll from the leader.
5. Hunters below a third of their health may **flee**; if any get away, the hunt comes back sooner (half the
   cooldown) with one more member.
6. If you die, the squad leaves, and the grace period starts when you respawn.

All of it is in `config/noirm-common.toml` under `[hunts]` and in `docs/TUNING.md`.

## Part B: world events (built in v0.7)

### The Ninja War (rare and big)
- **When:** every `events.warEveryMinutes` (default 150, so about every 2.5 hours of play), lasting
  `events.warDays` in-game days (default 3, about an hour). Off with `events.enabled = false`.
- **Who:** two hidden villages go to war: two built villages with different looks if there are some, otherwise two
  village looks picked at random (Leaf, Sand, Mist, Cloud, Stone, Snow). Title and chat announce it.
- **Where:** the **front** is between the two villages if both are known (and within 1,500 blocks of a player),
  otherwise a region about 120 blocks from a player. It's 96 blocks across each way.
- **Fighting:** while a player is within 160 blocks of the front, squads of 3-5 war ninjas in their village's uniform
  keep arriving on each side's half (up to `events.warMaxNinjas`, default 16, at once) and fight each other.
- **Joining:** sneak + use on a **Kage, patrol or guard** of one side's village, or `/noirm event join <side>`. Your side
  leaves you alone; the other attacks you. **Neutral** players get attacked by both.
- **XP:** all combat XP (kill XP and the fight XP from hits, dodges, parries) × `events.warXpMultiplier` (default 2),
  never above ×5 in all.
- **Score and end:** each soldier killed scores 1 for the other side (3 if a player did it). A boss bar shows the war,
  the score and the time left. When a side reaches 40, or 3/4 of the time has passed, the **final battle**: the losing
  side's **Kage** comes to the front (about 2.2× the area's danger, its own boss bar). Beating the Kage wins the war
  for the other side; otherwise the side ahead when time runs out wins. Players on the winning side who were near the
  front get **1,500 ryo** (× the ryo-rewards config).

### Smaller events (every `events.smallEveryMinutes`, default 40, when no war is on)
- **Border skirmish:** two squads from two villages meet 50-70 blocks from a player and fight. XP ×1.25 while it lasts.
- **Rogue uprising** (15 minutes): rogues turn up three times as often (and more often than other groups), and a
  **rogue warlord** with a band arrives once.
- **Tailed-beast rampage:** a wild tailed beast (2-5 tails) rampages 60-80 blocks away.

Commands: `/noirm event status`, `/noirm event start <war|skirmish|uprising|rampage>`, `/noirm event stop`,
`/noirm event join <side|neutral>`; `/noirm hunt` (your heat), `/noirm hunt start|stop` (cheats).

### Performance
Everything ticks once a second at most, per player, with no world scans: hunters and soldiers are ordinary wild
ninjas in the existing registry (counted, swept and despawned the same way); hunt and war ninjas the system lost track
of (after a restart) are removed when they load. No new packets (titles and boss bars are vanilla).

## Part A: next session (write-up only, not built yet)

### Villages and outposts much more common
- **Root cause (found by the orchestrator):** `NinjaVillageStructure.findGenerationPoint` rejects every site whose
  ground range is above `VillageKind.maxSlope`: an outpost allows 9 blocks of height difference across ~30 blocks, a
  town 20 across ~145, a capital 40 across ~545. Uneven biomes nearly always fail, so villages appear mostly in flat
  deserts and plains.
- **Planned fix:** terrace and fill uneven ground instead of rejecting it. Spacing: outposts every ~250-300 blocks,
  towns every ~600, capitals every ~1,000 (today the `structure_set` spacing is 26 chunks for settlements and 96 for
  capitals).

### More wild ninjas
Raise the base rate (`WildSpawner.BASE_CHANCE` / the attempt interval), keeping the caps.

### The downed system
- At 0 health the player **collapses** instead of dying: they can crawl, with a bleed-out timer.
- An enemy must **execute** them: about a 2-second finisher that can be interrupted.
- Usually they get **saved**: crew, the hound, friendly villagers or neutral ninjas carry them off and revive them
  quickly. They get up **wounded** for a few minutes.
- **Self-revive:** Uzumaki vitality, medical jutsu, pills and Resolve.

### The owner's decisions
- **If nobody saves or executes you in time:** a normal death.
- **Downed applies to enemy ninjas too:** the player chooses to **execute**, **spare** (they flee) or **recruit** them
  (tied into the existing yield and recruit system). Their allies may carry them off.
- **Wars:** rare and big (as built above).
