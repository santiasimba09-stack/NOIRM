# The shared fight core (0.52.0, protocol 67)

The owner's ask (2026-12-22): "start from 2, fix the things that shall be fixed and then I'll playtest the version you
release once everything is done." Step 2 is the shared core the redesign answers put in the **first** release (Y1, Y2),
which parts 1 to 3 had left out, plus what the review of 0.51.0 found. Source: the redesign doc
(https://claude.ai/artifact/RCdVYMRZL6VV6hQwgEZVaK), every answer there is "default". The codes (N7, K14…) are its rows.

## What it adds
| Piece | Rule | Code |
|---|---|---|
| **Vanish** (N7) | Sneak + dodge when a blow is about to land (3 ticks) or just landed (12): you come out behind, leaving your style's own thing. 3 dots, one back per 8 s, all after 5 quiet s; a perfect parry gives one back. The other may vanish back within 6 ticks, 6 at most; the last one behind gets a free break. With no blow to escape the keys are the Body Flicker, as before | `FightCore.tryVanish` |
| **Chase** (N8) | Dodge within 10 ticks of launching someone (a jutsu's launch counts): right on them. 15 stamina, once per launch | `tryChase` |
| **Extension** (N4) | Dodge (still or forward) after a landed blow: 15% of max chakra cancels its recovery, 2 per string, each −15% damage | `tryExtend` |
| **Clash** (N11) | Two strikes within 3 ticks, facing: both freeze 6, slide 2 back, the exchange ends. Two heavies still struggle, and the winner's next blow is a counter | `clash` |
| **Separations** (D1, K2) | After a clash, a finisher, 3 parries in a row, or a blocked blow once 3 exchanges were fought toe to toe | `separate` |
| **Initiative** (D9) | The last clean hit, a parry or a perfect slip: your next first move is a tick faster (▲ by the heat bar) | `Duel.initiative` |
| **The beat** (N12) | Each style has a tempo. Wind-ups shift a tick (two under 130 BPM) to land on it; a press on the beat does +10% posture and cracks sharper; a soft drum plays it | `FightBeat` |
| **Heat** (N13) | 0 to 5: varied hits, clashes, vanishes, finishers. At 5, middle mouse held = the ultimate | `StyleHeat` |
| **Finishers** (N10) | A broken posture opens 1.5 s: heavy plays the style's paired scene. 25% of their health; kills under 30%, never a player, master, ally or named ninja, never with `/noirm duel mercy` | `Scenes` |
| **Ultimates** (N19) | Water Stream, Garou and Void Fist. 35% | `Scenes.ultimate` |
| **Defence** | A last-instant dodge costs the attacker 15 posture and the initiative; a blocked break costs 10 stamina; a missed jab ends the string (C8); only a jab cancels into a guard (C14) | `CombatSystem` |
| **The director** (Y2) | Glint before breaks and finishers, afterimages, slide marks for 5 s, the clash's ring, hit-stop by weight (1/3/5, 9 at most), impact frames on clashes and broken postures, the side camera with black bars | `Director`, `client/impact/DirectorFx`, `SceneCamera` |

Only ninjas: players, and NPC ninjas of class C and up (class D sparring partners fight as plainly as before).
`FightCore`'s NPC tables say how often each class clashes, vanishes, chases and finishes.

**Data:** `combat/duel/<style>.json` (tempo, colour, what a vanish leaves, finisher, ultimate), `combat/scenes/*.json`
(beats of a paired scene), `combat/retired_styles/*.json`.

**Try it:** `/noirm duel break` then heavy; `/noirm duel heat 5` then hold middle mouse; `/noirm duel try clash`.
Settings: `/noirm feel director|drum|camera`.

## The old styles (A1, A12)
Fourteen are retired: nobody can pick, learn or roll them, saves that knew one know its successor, and their files stay
as an archive. Crane, Drunken Fist, Leaf Hurricane, Monkey, Wind Step → Strong Fist; Blade Dance, Spear Dance, Staff
Wall → Water Stream; Brawler → Garou; Blade Iai, Viper → Shadow; Iron Body, Mountain, Sumo → Void Fist. **Strong Fist and
Shadow are the old ones, standing in** until the new Strong Fist and Silent Killing exist. NPC ninjas of class C and up
now roll the new styles. Might Guy's Iron Body and Leaf Hurricane lessons and Tsubaki's Viper lesson went.

## Also fixed
Water Stream's feet step with its palms and its palm trail is a clear blue; the Kamui vortex no longer loses a strip
above the horizon.

## Left for later
A deck screen (only `/noirm flow deck`), ultimates for Shadow, Strong Fist and Gentle Fist (they come with their own
waves), weapon forms of the new styles.
