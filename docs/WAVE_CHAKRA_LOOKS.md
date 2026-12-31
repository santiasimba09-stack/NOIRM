# Wave: chakra and jutsu looks (0.67.0, protocol 81)

The owner: "rework the jutsu particles", "make it feel like your battling a real shinobi", "GO CRAZY". 198 questions, all answered:
https://claude.ai/artifact/EYcbX1Ptt4SA1a1WwhZffz . What differs from the defaults, with quotes: project files
`research/chakra-jutsu/answers.md` (defaults in `questions-and-defaults.md`). **One release.** First look sent 2026-12-31.

## Decisions
- **Look:** drawn anime shapes with solid 3D bodies on the pixel grid, about 12 drawings a second; things break apart, they never fade.
  Ink line on big ones, strokes of speed everywhere. The Storm games are the inspiration, never the source. **Never bubble particles.**
- **Big jutsu must feel threatening** (Deep Forest Emergence "MENACING", Kirin the baseline). Sizes: small ones the same but clear, middle ones
  1.5 times, the greatest 2 to 3 times.
- **Aura:** flames that hug the body, in your colour and texture; wilder the harder the fight and the angrier you are, and when you lock in
  near death. No animals, natures don't change it. Shows in fights only. Empty chakra = you can die of it. Lights the dark.
- **Charging:** hold the meditate key: about 70 % of meditation's rate; costs block and dodge; calm glow, flames, burst; the last step makes your
  jutsu stronger for 20 s; nothing happens to the world. A friend can be lent chakra.
- **Casting:** no signs in the air, no names. The body announces the nature. A hit while you weave costs half of what was meant for the jutsu.
  The camera steps back on great ones.
- **Screen shake** (question 59): only what hits you or lands beside you, one push at a time (`Vfx.felt`, `ImpactClient`).
- **Power:** a bigger pool lets you put **more chakra in**: hold longer, bigger and stronger. Mastery has names and gives clear things.
- **Clashes** by nature: wind feeds fire, water puts it out unless overpowered, a wall splits what hits it.
- **Rare:** Rasengan, Chidori, Rasenshuriken, scorch, black lightning, the Second Tsuchikage's invisibility. Chidori is no longer the first lightning jutsu.
- **4 to 5 new jutsu for each nature**, a path through them that makes sense. None removed. The jutsu workshop goes for now.
- **Kekkei genkai by fusion:** time and small games of skill, not level 40.
- **Controls:** more slots than four, quick bars, wheels; the J screen made again from nothing. Substitution belongs to the fight, not the bar.
- **World:** scars stay, grass and flowers grow back over them, craters stay. Trees don't fall, the sky doesn't change (Kirin does).
- Minecraft's own fire and water are drawn to match.

## The engine ("Ink")
| Piece | Where |
|---|---|
| What can be asked for (kind, look, size, time), from the server or the client | `vfx/ink/{Ink,InkKind,InkLook,InkPaths}` |
| What is showing, gliding, ending | `client/ink/InkWorld` (its own clock: the level's time jumps back when the server lags) |
| How each kind is put together | `client/ink/{InkKinds,InkAura,InkHeads,JutsuBallRenderer}` |
| Meshes, colours, the pass | `client/ink/{InkShapes,InkMesh,InkLooks,InkTones,InkPass}`, `shaders/core/noirm_ink.*` |
| Light in the dark (the game's light block, on this computer only) | `client/ink/InkGlow` |
| Old helpers, same names, now drawn | `vfx/*Vfx`, `client/VfxParticle`, sprites from `tools/vfxgen/gen_particles.py` |
| Dragons and sharks | `jutsu/BeastTechniques` (behaviour `beast`), landing in `jutsu/JutsuImpacts` |

A new effect: `Ink.of(InkKind.X, InkLook.Y).at(a).to(b).size(..).wide(..).life(ticks).send(level)`. Continuing ones get a `key`, or `near()`.

## New jutsu
| Nature | New | The way through |
|---|---|---|
| Fire | Running Fire, Phoenix Flower Nails, Flame Encampment, Blast Wave Dance, Searing Migraine | Great Fireball, Phoenix Flower, then dragon / bombs / fields |
| Lightning | Lightning Ball (first one), Electromagnetic Murder, Four Pillar Bind, Lightning Beast, Black Panther | Ball, Murder, Pillars, False Darkness, Armour, Kirin; the Chidori family apart, once somebody teaches you Chidori |
| Water | Water Whip, Water Clone, Hidden Mist, Water Shark, Exploding Water Wave (you ride it) | Bullet, Whip, Clone / Mist, Shark, Dragon, Waterfall |
| Wind | Dust Cloud, Drilling Air Bullet, Cast Net, Sickle Weasel, Rasenshuriken | Palm, Blade, Bullets, Breakthrough, Tornado |
| Earth | Earth Spear (skin of stone), Earth Prison Dome, Opening Earth, Sandwich, Light Rock (you fly) | Wall, Spikes, Dragon, Sandwich, Falling Mountain |
| Anyone | Dustless Bewildering Cover (the Second Tsuchikage) | rare, very hard |

## Later
Two-person jutsu, making your own jutsu (the workshop comes back), a choice of looks. Next wave: ranks and missions.
