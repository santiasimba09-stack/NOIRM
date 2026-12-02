# The downed polish wave (v0.8)

A small follow-up to the world wave ([`WAVE_WORLD.md`](WAVE_WORLD.md)). Branch `claude/wave-downed-polish`, NOIRM v0.8
(= v0.26.0).

## What the owner asked

1. **A visible crawl pose while downed.** A downed player (and a downed NPC ninja) lies prone and crawls slowly, drawn by
   our own animation engine, for players and NPCs. The hitbox shrinks to the crawling height. Everyone sees it.
2. **Allies carry a downed body away**, with a carrying animation. A rescuer (crew mate, hound, resident or neutral
   ninja, or a player sneak-using) picks the downed one up, carries them away from the enemies to a safe spot and
   revives them there. The carrier walks slower and can't attack; hitting the carrier hard makes them drop the body.
   It works for downed NPC ninjas too (their allies carry them off). Both carrier and carried get poses. A big summon
   carrying on its back only if easy.
3. **War XP ×5** ("people born in war periods are either super strong or die early"): the default war multiplier is 5,
   and the cap must really allow it.
4. **Heat grows with fame and fear:** killing many ninjas (any ninja, not only hunters) raises heat, weighted by their
   class, fading slowly. Config numbers; the breakdown in `/noirm hunt`. Hunts still depend only on heat.
5. Tests for all of it.

## Design (as built)

### Crawl pose
- **Server:** going down puts the player in the vanilla **swimming pose** (Forge's forced pose), which is the crawling
  hitbox (0.6 blocks tall). Vanilla's sneak-speed crawl replaces the old heavy slowness. A yielded (downed) NPC ninja
  takes the same pose (its hitbox shrinks the same way) and crawls slowly away from the one who beat it.
- **Sync:** one small packet, `DownedSync(entity, downed)`, to everyone who can see the player (and to themselves), plus
  a catch-up when someone starts seeing them. NPC poses are vanilla entity data (free). Protocol bumped once.
- **Client:** the animation engine gets a **posture layer** (`HumanoidAnimator`): *downed* (lying face down, arms
  reaching forward in turn, legs dragging), *carried* (slung across the carrier's shoulders, arms and shins hanging)
  and *carrying* (arms up holding the body on the shoulders, a slight stoop; the legs keep walking). It blends in and
  out, so getting up is smooth. Players and NPCs use the same code.

### Carrying
- A rescuer that reaches a downed body **while enemies are near** (an enemy within 16 blocks) picks it up; with no
  enemies near it revives on the spot as before. Rescuers: crew mates, residents, neutral wild ninjas, a great hound
  (on its back, once it's big enough to ride), or a player **sneak + use** on the body (players always pick up).
- The body rides the carrier (vanilla riding, so everyone sees it smoothly). The carrier is **35 % slower** and **can't
  attack** (its hits are cancelled, NPC carriers drop their target).
- **NPC carriers** run away from the nearest enemies. Once no enemy is within 16 blocks for `downed.reviveTicks`, they put
  the body down and it gets up (wounded, as before). After `downed.carryMaxSeconds` (default 30) they put it down and
  revive it anyway. **A player carrier** revives the body the same way (safe for a moment), or puts it down by sneaking
  for a second.
- **Hit hard → drop:** a single hit of at least `downed.carryDropDamage` (default 6, three hearts) on the carrier drops the
  body (still downed); the carrier can't pick it up again for 3 seconds.
- The bleed-out timer **pauses while carried**. Enemies can't execute a carried body.
- **Downed enemy ninjas:** a yielded ninja's group mate (a wild group member nearby, not itself yielded) comes for it,
  carries it off away from the victor, and once safe it gets back up (30 % health) and rejoins its group. The victor
  can stop it by hitting the carrier hard, or execute the body on the carrier's shoulders.

### War XP ×5
- `events.warXpMultiplier` defaults to **5**. The event cap (`WorldEvents.MAX_XP`) rises from 5 to **10** (the config range
  is 1-10), so the war really gives ×5 and the owner can still push it higher.
- **Stacking:** the event multiplier is one factor; your own bonuses (training weights, the opponent's strength, the
  training-speed config) still multiply on top, because they're about how you train, not about the world. The opponent
  factor is already clamped, so the total stays sane.

### Fame and fear (heat from kills)
- Each ninja you (or your crew or hound) kill adds **fame**: `hunts.famePerKill` × (1 + the ninja's class: D 1, C 2, B 3,
  A 4, S 5). Default 1, so an S-class kill is +5.
- It fades by 1 per `hunts.fameFadeMinutes` of play (default 5) and is capped at `hunts.fameMax` (default 30).
- It's a new line in `/noirm hunt` ("fame +12"); the existing terms stay. Hunters still add their own +4 (they count
  twice: they're ninjas and hunters).

## Deferred
- A giant summon (Shukaku-size) carrying on its back: skipped (no rider seat on those models yet).
- NPC-to-NPC executions of downed ninjas (enemies finishing a carried NPC) are not modelled.

## What to test (for the owner)

Cheats on, `/gamemode survival`. Delete `warXpMultiplier` from an old `config/noirm-common.toml` to get the new ×5.
1. **Crawl:** let a rogue beat you, or use `/damage @s 1000`. You lie face down and crawl slowly; press F5 to see it. A
   friend on a second account sees it too. You fit under a one-block gap.
2. **Carried away:** go down near a crew mate or village residents while an enemy is close. A friend picks you up
   and runs (both of you are posed), then puts you down and you get up wounded. Hit the carrier hard (an enemy, or
   you on a second account) and the body drops.
3. **Carry a friend:** on two accounts, one goes down and the other sneak + uses them. You walk slower and can't hit;
   sneak for a second to put them down.
4. **Beaten ninjas:** beat a ninja in a wild group until it yields. It lies down and crawls away from you, and a group
   mate comes, picks it up and carries it off. Hit the carrier hard to stop it.
5. **War XP:** `/noirm event start war`, join a side, kill a few. The XP should be about 5× normal.
6. **Fame:** kill a few ninjas, then `/noirm hunt` shows "fame and fear +N". It falls by 1 every 5 minutes of play.
