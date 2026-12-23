# Combat design

_Living design doc. "Proposed" items are waiting on the owner's OK; "Agreed" ones are decided._

## Principles (agreed)

- Combat feel is the #1 pillar. Readable beats fast: the player must always be able to
  *see and react to* what's happening.
- Power comes from training under masters, in stages. A technique is only usable once
  strength, mastery and speed are high enough for it.

## 1. Perception: stronger fighters see attacks slower (owner's idea, agreed)

Speed should not mean "everything moves faster than your eyes". The faster or stronger you
are relative to an opponent, the **slower their attacks look to you**.

- **Proportional (agreed):** if you're 20% stronger than an opponent, their attacks play 20%
  slower against you. Formula: `slow factor = clamp(your perception ÷ their perception, 1, 2.5)`.
  The cap keeps it from ever becoming absurd. If you're weaker, there's no speed-up penalty;
  they simply get no slowdown.
- **Perception (agreed):** derived from **speed and taijutsu**, and boosted by **dōjutsu**
  (Sharingan: see attacks slower or before they happen). Until training exists (M3), speed and
  taijutsu are plain stats in `ShinobiData`, defaulting to 10.

Implementation (Minecraft 1.20.1 has no per-player time scale):

- **Wind-up scaling.** Every NOIRM attack has a telegraphed wind-up. When an attack starts, its
  wind-up length is multiplied by the target's slow factor. This is game logic, so it also
  works in multiplayer.
- **Focus moments.** A perfect dodge or parry briefly slows nearby enemies' actions (to 30%
  speed) and movement for about 1 s. It uses the same per-fighter time scale as perception, so
  it also works in multiplayer. (A true whole-game slow-motion is possible later in
  single-player only.)
- **Projectile slowdown:** later, once there are projectiles.
- Vanilla mobs don't use NOIRM's attack system, so perception only affects NOIRM fighters
  (e.g. the sparring ninja).

## 2. Near-death awakening, the "locked in" state (owner's idea, agreed; planned for M3)

- Trigger: health under 20%, plus a chance check driven by a hidden **Resolve** meter (agreed),
  filled by hard fights, training and protecting allies (see Squads in the roadmap).
- Effect: a flash, a sound cue and about 1 s of invulnerability. Then about 15–30 s of boosted
  speed, damage, stamina regen and perception.
- Cost: an exhaustion debuff afterwards, and a long cooldown.
- **Depends on who you are (agreed):** an Uchiha may awaken the Sharingan or gain a tomoe; a
  student of Guy may open an inner gate; a jinchūriki may *lose control* as the beast takes
  over, which is powerful but dangerous. Awakenings can permanently unlock things.

## 3. Feel checklist (agreed: all of it is milestone 2)

1. **Responsiveness:** input buffering (an early press is remembered) and cancel windows
   (the end of an attack can cancel into a dodge).
2. **Impact:** hit-stop scaled by hit weight, knockback, layered sounds, camera kick, hit
   sparks. No custom art needed.
3. **Combo routes, not mashing:** L-L-L string, L-L-H finisher, crouch+H launcher. Masters
   teach new routes.
4. **Posture / guard-break** meter alongside health (Sekiro-style).
5. **Perfect dodge or parry** triggers a Focus moment (see section 1).
6. **Stamina costs fall on defence** (dodge, guard, dash), not on basic attacks.
7. **A sparring ninja enemy** with readable wind-ups, block and dodge, needed to judge feel at all.

## 4. Masters teach in stages (agreed)

Example, Might Guy: basic taijutsu → Leaf Whirlwind → Front Lotus → Reverse Lotus →
Eight Gates stages → Hirudora. Each stage requires taijutsu mastery, speed or stamina
thresholds, and a test from the master.

## 5. As built (milestone 2)

**Controls** (rebindable under Controls → NOIRM): **R** toggles combat mode. In combat mode:
**left click** = light, **right click** (empty hand or sword) = heavy, **crouch + right click** =
launcher, **Alt** = dodge (direction from WASD; none = step back), **hold V** = guard,
**Z** = lock-on. Mining is disabled in combat mode; right click still eats and places blocks
when holding something else.

**The basic style** (`data/noirm/combat/`): light route jab → hook → spin kick; jab → hook →
**heavy** = flip-kick finisher (launches); heavy alone = heavy kick; crouch + heavy = uppercut
launcher. Each move's timing, damage, posture, range, arc, knockback, lift, lunge, hitstun,
hit-stop and shake are in its JSON.

**Key numbers** (`CombatSystem`): input buffer 10 ticks; parry window 5 ticks; guard keeps 25% of
damage and costs stamina (4 + half the damage); dodge costs 20 stamina, lasts 10 ticks with 6
invulnerable (the first 3 count as a perfect dodge); posture 100, a break stuns for 1.5 s; a focus
moment slows everyone within 10 blocks to 30% speed for 1 s.

**Sparring ninja:** 40 HP, speed/taijutsu 10 by default
(`/summon noirm:sparring_ninja ~ ~ ~ {Speed:15,Taijutsu:15}` for a stronger one). It picks from
5 combo patterns, then backs off for 1–2 s; against an opponent's wind-up it guards or dodges
with a chance of 25% × its perception slow factor.

## Styles, grappling and impacts (round 2, 2026-10-13)

- **Styles** (`data/noirm/combat/styles/*.json`): each maps inputs to opening moves (`openers`),
  with optional `taijutsu` and `byakugan` requirements and an `npc_weight`. Academy (basic),
  Brawler (elbows, knees, headbutts), Strong Fist (taijutsu 18: Leaf Whirlwind, Leaf Rising Wind,
  Dynamic Entry), Gentle Fist (Byakugan: palms with `pierce` 0.6 and `chakra` drain). H cycles.
- **Inputs:** light, heavy, launcher, plus `forward_*` (sprinting) and `back_*` (holding S), which
  fall back to the plain input when a style or route has nothing for them; and `grab` (C).
- **Clinch:** a move with `"clinch": "grab"` grabs. Grabs ignore guard; grabbing someone in their
  active frames fails and staggers you (strikes beat grabs). While holding, the grab move's `next`
  routes decide (knee = `hold`, headbutt and throw = `release`). The held fighter escapes with a
  dodge (1.5× stamina). Getting hit makes you let go. Max 50 ticks.
- **Wall splat:** any unguarded hit with knockback ≥ 0.8 and a solid block behind the target:
  +40% damage, 24-tick stun, extra hit-stop, and the wall cracks (`Destruction.smashWall`,
  scaled by damage and taijutsu).
- **Knockdown** (`"knockdown": true`): at least a 32-tick stun and a small bounce.
- **Juggles:** unguarded hits on an airborne target keep them floating (up to 5), each 10% weaker
  (min 50%).

## Round 3 (2026-10-13)

- **Stances:** each style loops its own upper-body stance in combat mode (`stance_<style>`, a
  PlayerAnimator layer under the attacks). Impacts differ per style (`CombatEffects.styleImpact`).
- **Power scale:** no stat cap. `Perception.statPower(stat) = stat/10` drives taijutsu damage and
  jutsu power; `Perception.durability` divides damage taken by √(vitality/10) (NPCs: their
  strength). XP per point steepens past 50.
- **Movement** (`player.Movement`): run ×√(speed/10) (cap ×5), jump +0.11 per doubling of speed,
  sprint-jump leap, step-ups at 25 and 60, softer landings.
- **Crew:** no friendly fire between a player, their shadow clones and their crew (`ally.Crew`).

## NPC animation and bendy limbs (round 4, 2026-10-13)

**Owner:** "NPCs are not following the same animations as I do. Make the character have more
moving parts, like Better Combat and Epic Fight."

**How those mods do it (research notes):**
- **Better Combat** plays its attacks and idle poses through **PlayerAnimator** (KosmX), the same
  library we use for the player. PlayerAnimator moves the six vanilla parts plus a whole-body
  transform; when **bendy-lib** (also KosmX) is installed it can also *bend* each limb and the
  torso in the middle (a `bend` angle and a bend direction per part), deforming the mesh so the
  elbow and knee fold. That is where Better Combat's "softer" look comes from. bendy-lib is on
  `maven.kosmx.dev` as `io.github.kosmx.bendy-lib:bendy-lib-forge` (versions up to 5.1).
- **Epic Fight** replaces the player and mob models with its own **armature**: a joint
  hierarchy (root, torso, chest, head, shoulder → elbow → hand, hip → knee → foot, tool joints)
  and a skinned mesh whose vertices are weighted to joints, animated by its own clips. It reaches
  mobs through "patches" that give each mob type an armature, so NPCs and players share the same
  animations. Third-party mods (Fightura, EpicYSM) map other models onto those joints, which
  shows the joint list is what matters, not the exact mesh.

**What we built (no new dependency):**
- **Same animations for NPCs.** `client/anim/KeyframeAnimation` reads the very JSON files
  PlayerAnimator plays on players (`assets/noirm/player_animation/`) with the same unit and sign
  conversions as PlayerAnimator's GeckoLib reader, and samples them with linear interpolation
  (or the keyframe's easing), looping stances. When an NPC starts a move or dodges, the server
  sets synced entity data on `SparringNinja` (animation id, length, a counter), through
  `CombatAnimated`; the client plays it stretched to the move's real timing, like the player's.
- **Layers and cross-fades** (`client/anim/NpcAnimator`): vanilla walk + natural bends → the
  style's stance (while fighting) → the move/roll → guard → old wind-up poses (only for moves
  without an animation, e.g. a beast's) → hit flinch while staggered. Each fades over 2–4 ticks;
  a new move cross-fades from the old one; a 360° spin fades out the short way.
- **More moving parts** (`client/BendyNinjaModel`): arms and legs are two segments each (elbow,
  knee) and the torso two halves (waist; head and arms ride the bend). It reads the normal 64×64
  player skin, cut in half along each limb, both layers (`tools/animgen/check_uv.py` checks every
  UV rectangle). Rigid segments with skin-textured caps, not a deformed mesh: a sharply bent
  joint looks blocky at the crease, which suits the vanilla style.
- **`"bend"` keyframes** (NOIRM extension, degrees; positive flexes the joint: elbow curls the
  forearm forward, knee folds the shin back, torso hunches forward). `gen_anims.py` writes them
  for all its animations and stances; the Boundless files have none (bend 0 = the base pose's
  soft bend). PlayerAnimator ignores the key, so **players don't bend**.
- **Players + bendy-lib: follow-up, not done.** Adding bendy-lib would also need our bends in a
  format PlayerAnimator's GeckoLib reader understands (it only reads `rotation` and `position`),
  i.e. converting the files to Emotecraft JSON or a small custom loader, and it adds a mod
  players must install. Revisit if the owner wants the player to bend too.

## Animation engine (round 5, 2026-10-15)

**Owner:** "I don't like how the animations are going… the combos work great but the animations
are lacking and take away some of the feeling. Maybe change the player animation mod, or create
our own that works like it but lets you do what I want with the combat. Look at Better Combat and
Epic Fight for inspiration."

**What was wrong:** keyframes were few and linear; players couldn't bend (PlayerAnimator without
bendy-lib); the vanilla model has no hierarchy, so a torso twist left the shoulders and head
behind; legs mostly kept walking under the attack; nothing moved between moves.

**What we built (our own, replacing PlayerAnimator):**
- **One body for everyone** (`client/BendyModel`, `client/NoirmPlayerRenderer`): players are drawn
  with the same jointed model as NPC ninjas (slim and wide skins). `client/anim/Rig` bakes a real
  hierarchy into the vanilla parts: the torso turns about the hips and carries the head and arms
  (then the waist bend carries them again); armor, held items and eye layers follow untouched.
- **Living layers** (`client/anim/HumanoidAnimator`), Epic Fight's "living animations" in spirit:
  vanilla base → our gait (knees, elbows, shoulders countering the hips, bob) and the **ninja run**
  → air (tuck up, reach down) and landing (sinks into the knees by how hard) → the style's stance
  (upper body always, its footwork only standing) → the move (stretched to the server's timing,
  cross-faded) → guard / stagger → a **flinch** thrown away from the hit's direction → lean into
  turns → **springs** on every joint (frequency, damping, response per bone; arms overshoot a
  little for follow-through). **Hit-stop** freezes both fighters' animation clocks on the client
  (server sends it with the hit).
- **Authoring** (`tools/animgen/motion.py` + `gen_anims.py`): poses in plain degrees, mirroring,
  per-key easing (back, expo, cubic… and true Catmull-Rom), and `strike()`, which times anticipation
  → contact → follow-through → settle from the move's own windup/active/recovery so the contact key
  lands on the hit tick. Whole-body by default: hips turn, feet step, the head is left to the engine.
- **First person** (`client/FirstPersonArms`): in combat mode (or mid-move) the model's own arms are
  drawn from the eyes, so fists, punches and weapon swings match third person.
- **Preview:** `/noirm anim <name> [ticks] [targets]`; F3+T reloads animation files.

**Inspiration only:** Epic Fight (armature, living animations, hit-stop) and Better Combat (bendy
limbs, weapon movesets) were studied for ideas; no code or animation data was taken from them.
The old section above ("NPC animation and bendy limbs") describes round 4; its PlayerAnimator
parts no longer apply.

## Round 6 additions

- **Footwork:** `HumanoidAnimator.plantFeet` keeps standing feet on the ground with two-bone leg
  IK (thigh and shin 6 px); a planted foot keeps its spot until the animation steps it more than
  `STEP_DISTANCE`, and the hips drop up to `MAX_PELVIS_DROP` for wide stances. `motion.strike`
  adds weight transfer to every attack: the body sinks on the wind-up (`SINK_WINDUP`) and drives
  forward at contact (`DRIVE_CONTACT`); spins and flips are left alone.
- **Hit reactions by strength:** the health a hit takes (relative to max health) sets
  `flinchStrength` (0.5–1.6): light hits move mostly the head, heavy ones shove the body back,
  buckle the knees, last longer and hold a longer hit-stop.
- **Weapon trails** (`client/WeaponTrails`): while a move plays with a sword, kunai or staff, the
  blade's base and tip are sampled each frame and drawn as a fading ribbon after particles.
- **More moves per style:** the back inputs (hold back + light / heavy) and dash heavy now have
  their own moves in every style (see `data/noirm/combat/styles/`); NPC combos use them.
- **Hand seals:** `data/noirm/jutsu_seals/<jutsu>.json` lists a jutsu's seals; `tools/animgen/seals.py`
  writes them and the matching `seals_<nature>_<name>` animation (3 ticks per seal). Charged and
  channelled jutsu play the sequence; every cast names the seals above the hotbar.

## Combat animation rebuild (owner's brief, 2026-11-11)
The owner's view: "Each time I attack, it tries to be too realistic for Minecraft and doesn't get to a
point where it feels comfortable." They want combat "clean and smooth but still brutal and raw". Their
pose sheets (mood only, never traced) show strong, exaggerated key poses: wide stances, twisted torsos,
big wind-ups, foreshortened fists and kicks. These are the owner's answers; ask before changing them.
- **Snappy key poses.** A quick wind-up pose, then an instant snap to a big, exaggerated strike pose
  that is held for a few frames on impact, then a short recovery back to stance. Few in-between
  frames, strong silhouettes. No mocap-like blending through every joint.
- **Stances: both kinds.**
  - Each style (unarmed and weapon) has its own idle guard stance, footwork and move set.
  - Each style also has 2–3 **sub-stances** (high/low, aggressive/defensive…) that change its moves.
  - **The game picks the sub-stance automatically** from what you're doing: guarding, pressing,
    crouching, and so on.
- **Expansion:**
  - **Longer combo strings:** more hits, branching routes, and enders that launch, knock down or
    wall-splat.
  - **Dash and counters:** a well-timed dodge opens a short window where your next attack becomes a
    fast counter (behind or beside the enemy); sprinting into an attack does a dash strike; a few
    guard-break moves for blockers.
- **Pace: faster overall.** Everything quicker and more fluid, with a smaller hit-stop.
- **Impact: hard but clean.** A short, sharp hit-stop, a punch of camera shake, blood and debris on
  heavy hits, enemies crumpling or flying on enders. It stays readable and fast.
- **Scope:** unarmed styles, grabs and throws; every weapon moveset; hand seals and jutsu casts; getting
  hit, dodges, guard, idle and the ninja run.

### How the rebuild is built (2026-11)

Built on the round-5 engine (HumanoidAnimator, Rig, KeyframeAnimation, SkeletonPose, leg IK,
springs, lean, hit-stop). Nothing was replaced; these are the extensions.

**Snappy key poses (engine).**
- `KeyframeAnimation` reads three new keys. `"easing": "snap"` (or `"snap": true | <fraction>`) on a
  keyframe makes a near-stepped move into it: the pose is reached in the first 35% of the gap
  (`SNAP_REACH`), overshooting by about 6% (`SNAP_OVERSHOOT`), then it holds. `"hold": <seconds>` on a
  keyframe holds its pose that long. `"strike"` and `"strike_hold"` on the animation mark the hit tick
  (the strike marker).
- `HumanoidAnimator` pins the springs to the pose while a snap key is being reached or held
  (`SNAP_PIN` 0.9), for the body too, so the strike lands as authored. The springs, leg IK and lean
  take over again for the recovery. Hit-stop still freezes the clock on top of the hold.
- `tools/animgen/motion.py` has `snap()`, a builder with the old `strike()` arguments: stance → a quick
  wind-up (half the windup) → snap to the strike pose on the hit tick, held 1–3 ticks (the active
  frames) → a short recovery → the stance. `exaggerate()` pushes poses for the blocky model: torso twist
  ×1.35, lean ×1.2, legs 45% wider and 25% longer in stride, knees 8° deeper, the body 1.2 px lower and
  driven 30% further, and the hitting arm or leg fully straight. Base stances are wider and lower too.
- `tools/animgen/check_moves.py` checks that every move's animation lasts the move and strikes on its
  windup. The game test `strikePosesLandOnTheHitTick` checks the same thing.

**Sub-stances.** Every style JSON has `"stances"`: `neutral` plus 2–3 of `aggressive`, `defensive`,
`low` and `air`, each with an `animation` (`stance_<style>_<kind>`) and a `switch` time in ticks (2).
The server picks one each tick (`CombatSystem.pickSubStance`), in this order:
1. **air:** off the ground for at least 4 ticks.
2. **low:** crouching.
3. **defensive:** guarding, or hit within the last 24 ticks.
4. **aggressive:** in a string (second hit on), or landed a hit within the last 30 ticks.

When both defensive and aggressive apply, whichever happened last wins. A style without that
sub-stance stays in neutral. The pick is synced in `SyncState` for the player and in entity data for
NPCs. The client snaps the stance over the `switch` ticks, and the HUD shows it next to "Combat mode".

A move's `"variants"` swap in another move for a sub-stance. Examples:
- The jab becomes a low kick when crouching and an air kick in the air.
- The heavy kick becomes the axe kick (a guard break) when aggressive and a push kick when defensive.

| Style | Sub-stances |
|---|---|
| Academy | aggressive, defensive, low, air |
| Brawler | aggressive, defensive, low |
| Strong Fist | aggressive, defensive, air |
| Gentle Fist | aggressive, defensive, low |
| kunai, staff, tantō, tonfa, yari, tekko-kagi | aggressive, defensive, low |
| sword, katana, nodachi, tessen | aggressive, defensive |

**Long strings.** Each light route is now 5 hits and ends in an ender, with branches on the way:
- Academy: jab › hook › body shot › spin kick › axe kick. Hook + heavy is a flip kick (launch); spin
  kick + heavy is a heavy kick (splat).
- Brawler: elbow › rising knee › back elbow › body hook › uppercut elbow (launch).
- Strong Fist: jab › straight › rapid kick › Leaf Whirlwind › Leaf Great Flash (guard break, knockdown).
- Gentle Fist: palm › palm › palm › palm flurry › Twin Lion Palms (splat).
- Weapons: at least 4 hits each (see `EXTRA_NEXT` in `tools/weapongen/gen_moves.py`).

A hit's `"ender"` can be `launch` (lift at least `ENDER_LAUNCH_LIFT` 0.8), `knockdown`, or `splat`
(knockback at least `ENDER_SPLAT_KNOCKBACK` 1.4, which slams into a wall when there is one). An ender
plays a reaction on the target (`hit_launch`, `hit_crumple` or `hit_fly`) and adds `ENDER_SHAKE` 0.3 of
camera shake, plus blood (when gore is on) and debris.

**Dodge into counter.** A perfect dodge (hit in the first 3 ticks of a dodge) opens a
`DODGE_COUNTER_WINDOW` (14 ticks). The next attack, which may cut the roll short, becomes the style's
`"counter"` move:
- It slips to `DODGE_COUNTER_DISTANCE` (1.2 blocks) behind the enemy, or beside them after a sideways
  dodge (`DODGE_COUNTER_SIDE` 0.35). Sideways dodges are a side step now, not a roll.
- It has a 1-tick wind-up and hits like a parry counter: ×1.5 damage, and it can't be guarded.

**Dash strike.** Sprinting into an attack (the forward inputs) has a 1-tick shorter wind-up and 0.45
more lunge, and does ×1.2 damage and ×1.3 posture (the `DASH_STRIKE_*` constants). A trail of dust
marks it.

**Guard break.** `"guard_break": true` shatters a guard that blocks the move: a posture break, and the
hit does 60% of its damage. A parry still beats it. It telegraphs with a red glow. Guard breaks:
- Academy: axe kick.
- Brawler: hammer fist.
- Strong Fist: Leaf Great Flash.
- Gentle Fist: double palm.
- Weapons: their heaviest move.

**NPCs** use the 5-hit strings and their branches. They dash-strike from 3.2 to 6 blocks (8% a tick),
counter as soon as a perfect dodge opens the window, and against a raised guard they press with a jab
into a heavy, which is a guard break when they're aggressive.

**Pace and impact (before → after).** Weapons use `pace()` in gen_moves.py: windups longer than 2 ×0.75,
recovery ×0.7, cancel ×0.6, and hit-stop one tick less.

| Move | windup / active / recovery (total) | hit-stop |
|---|---|---|
| jab | 3/2/6 (11) → 2/2/4 (8) | 2 → 1 |
| hook | 3/2/7 (12) → 2/2/5 (9) | 2 → 1 |
| spin kick | 6/3/10 (19) → 4/3/7 (14) | 4 → 3 |
| heavy kick | 9/3/12 (24) → 6/3/8 (17) | 5 → 3 |
| uppercut | 6/3/10 (19) → 4/3/7 (14) | 4 → 3 |
| Brawler hammer fist | 8/2/13 (23) → 6/2/9 (17) | 6 → 4 |
| Leaf Great Flash | 8/3/13 (24) → 6/3/9 (18) | 6 → 4 |
| katana slash | 5/2/9 (16) → 4/2/6 (12) | 3 → 2 |
| nodachi cleave | 11/3/15 (29) → 8/3/11 (22) | 8 → 4 |

- No hit-stop is longer than `MAX_HITSTOP` (5). A wall splat adds `WALL_SPLAT_HITSTOP` (2), down from 4.
- `COMBO_RESET_TICKS` went from 12 to 10.
- A hit counts as "heavy" from hit-stop 3 (`HEAVY_HITSTOP`, was 4). Enders always count as heavy.
- The camera shake is a punch: 3.2° instead of 2.5°, faster, and it dies off faster (`SHAKE_DECAY`
  0.68, was 0.8).
- Heavy hits kick up debris from the ground, plus blood when gore is on.

**Other animations.**
- Hand seals snap into each seal and hold it, on a wider base. The jutsu release pose snaps out and
  holds.
- The rolls tuck at once.
- The ninja run leans deeper and sweeps the arms further back.
- The leg IK may drop the hips up to 4.5 px (was 3) for the lower stances.
- First-person arms show the same snapped poses, because they come from the same animator.

## Chakra reinforcement and ninja armour (owner's answer, 2026-11-12)
The owner: "it should mostly ignore the vanilla armour, although I want you to be able to reinforce your body
and armour with chakra, so the more chakra and chakra control you have, the more damage you deal and the less
you take." Then: "the armor should also get a boosted durability with the chakra reinforcement, displayed by
the side of the armour's normal durability." Code: `combat/ChakraReinforcement` (the rules and numbers),
`combat/NinjaArmour` + `mixin/LivingEntityArmourMixin` (armour), `combat/NinjaFire` (fire),
`combat/ChakraArmour` + `mixin/ItemStackWearMixin` (chakra durability), `client/ChakraArmourDisplay` (tooltip
and slot line), the HUD line in `client/ShinobiHudOverlay`. Tests: `gametest/ReinforcementGameTests`.

**Ninja attacks** are the hits NOIRM itself deals: combat-mode strikes (fists and weapons), wall splats, thrown
ninja weapons, blade-flow cuts, every jutsu (`JutsuEffects.hit`, the Mangekyō techniques, the Sage's purge) and
the fire a jutsu lights. They all go through `ChakraReinforcement.hurt`, which marks the hit. Vanilla mobs'
attacks, arrows, lava and falls are not ninja attacks and work exactly as in vanilla.

**The damage pipeline, in order** (one hit):
1. The move or jutsu: damage × taijutsu power (or jutsu power) + the weapon part; dash, counter, guard-break,
   juggle as before; then **× (1 + reinforcement bonus)** for melee and weapon strikes.
2. `LivingHurtEvent`: modes, the cloak, vitality toughness (÷ √(VIT/10)), guard (25%), `npcDamage` config.
3. **Armour and enchantments** (vanilla's two steps, patched): against a ninja attack they keep only
   `ARMOUR_SHARE` = **25%** (config `difficulty.ninjaArmour`) of what they normally stop. Resistance (the
   potion) counts in full. Jutsu, which skip armour in vanilla, meet the same 25% (without wearing it).
4. Absorption hearts (vanilla).
5. `LivingDamageEvent`: **Durability and reinforcement** together: `1 − (1 − DUR)(1 − R)`, capped at
   `COMBINED_CAP` = **70%** (DUR alone stops at 60%). The reinforcement part is paid in chakra here.
6. The **ninja-fire ceiling** (enemy NPC fire against players only), then the health change.

| A 10-point hit on… | vanilla mob | ninja attack |
|---|---:|---:|
| no armour | 10 | 10 |
| full iron (15) | 6.0 | 9.0 |
| full diamond (20, toughness 8) | 3.0 | 8.25 |
| diamond + Protection IV everywhere | 1.1 | 6.9 |

**Reinforcement strength** comes from the chakra stat `C = (Reserves + CTL) / 2` (NPCs: their reserves, and a
CTL of 10 + `NPC_CONTROL_SHARE` 30% of their reserves above 10, since ninjas don't train control the way players
do). `strength = 1 − e^(−(C − 10) / 40)` (× config `difficulty.chakraReinforcement`), then:

| C (Reserves+CTL)/2 | 10 | 20 | 30 | 40 | 60 | 80 | 120 | 200 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| your strikes, ×(1 + …) (max 50%) | 0% | +11% | +20% | +26% | +36% | +41% | +47% | +50% |
| ninja attacks you take (max 35%) | 0% | −8% | −14% | −18% | −25% | −29% | −33% | −35% |

**Example fighters** (a 10-point ninja strike, no armour; DUR and reinforcement together):

| Who | Reserves / CTL / DUR | Hits | Takes | Chakra per strike / per hit taken |
|---|---|---:|---:|---|
| beginner | 10 / 10 / 10 | 10 | 10 (0%) | nothing (nothing to reinforce) |
| mid (chūnin, ~hour 12) | 35 / 30 / 35 | 12.2 | 6.5 (−35%) | 0.58 / 0.29 |
| strong (S class, ~hour 60) | 60 / 53 / 74 | 13.4 | 4.3 (−57%) | 0.43 / 0.22 |
| legend-scale | 200 / 200 / 200 | 15.0 | 3.0 (cap −70%) | 0.3 / 0.15 |

**Chakra:** paid per hit, never over time (walking around costs nothing): `STRIKE_COST` 1 per reinforced strike
landed (not on training dummies), `GUARD_COST_PER_DAMAGE` 0.3 per point the reinforcement stops (at least
`MIN_GUARD_COST` 0.5); both × `√(10 / CTL)` (at least ×0.3). If the chakra isn't there, the hit simply isn't
reinforced. Strikes and softened hits spend chakra like jutsu do (so they also train Reserves); a long fight
costs roughly 10–25% of a pool.

**Look:** a reinforced strike leaves a few faint chakra-blue motes at the point of impact; a reinforced body
shows a thin blue shimmer over the skin when it shrugs a hit off. In combat mode the HUD shows
"◇ Chakra armour +26%" under the combat line, in chakra blue while you have the chakra for it, faint when you
don't, and the chakra durability your worn armour holds ("· +312"). A beginner sees nothing.

### Chakra durability (the owner's follow-up)
Every worn armour piece holds a **pool of chakra durability** on top of its own, stored on the item (NBT
`NoirmChakraDurability` / `…Max`, saved and synced with it).
- **Size:** `POOL_SHARE` 50% of the piece's max durability × the reinforcement strength. A diamond chestplate
  (528): +0 for a beginner, +140 at C 40, +218 at C 80, up to +264.
- **Wear** comes out of the pool first; only what it can't take wears the item (Unbreaking then applies).
- **Refill:** while worn, `REFILL_SHARE` 4% of the pool a second (≈25 s from empty), costing `REFILL_CHAKRA`
  0.025 chakra per point × the CTL factor (a full diamond chestplate at CTL 40: ≈3.5 chakra). No chakra, no
  refill. A piece taken off keeps what it held; if your reinforcement shrinks the pool shrinks with it.
- **Why a pool rather than only "less wear":** it's a number you can see next to the real durability, it
  visibly drains in a hard fight and fills back up after, and running out of chakra stops it refilling, which
  ties it to the same chakra the rest of reinforcement uses.
- **Display:** the tooltip says "Durability 340/528 + 120 chakra" (the chakra part in chakra blue; with
  advanced tooltips it replaces vanilla's line), and a 1-px chakra-blue line sits just above vanilla's
  durability bar in every slot, as long as the pool is full. Vanilla has no armour-durability readout in the
  HUD; NOIRM's "Chakra armour" line shows the total pool worn.
- **NPC ninjas** fill their armour's pools from their own stats and chakra (vanilla never wears a mob's armour,
  so it only shows on a piece they drop).

### Ninja fire (the playthrough's 4-second death)
With armour mostly ignored, fire needed its own rules so a beginner can react (a C-class rogue's charged Great
Fireball is about 32 damage against 20 health, then 6 s of burning and burning grass).
- A jutsu that sets you alight **marks** the burn: the burning and the flames you stand in then count as a ninja
  attack (reinforcement softens them; Fire Protection counts at 25%).
- **Enemy NPC fire burns a player shorter:** `NPC_BURN_SCALE` 60% of the jutsu's `fire_seconds`, at least 2 s
  (Great Fireball 6 → 4 s, Majestic Destroyer Flame 10 → 6 s).
- **A ceiling per second:** in any one second, an enemy NPC's fire (the jutsu's hit, its burning and the flames
  around) takes at most `CAP_PER_SECOND` **35%** of a player's max health. A fresh player loses at most 7 a
  second to fire: one fireball, its burn and the burning grass leave them alive with time to reach water; two
  or three in a row still kill. **Legendary ninjas are exempt.** Players' fire and fire against NPCs are unchanged.

Screenshots: `docs/screenshots/cr-armor-tooltip.jpg` (the tooltip), `cr-armor-slots.jpg` (the blue line over
the durability bar, zoomed), `cr-reinforcement-hud-hit.jpg` (the HUD line and a reinforced strike). No packets
changed: the HUD works the reinforcement out from the stats and chakra it already receives, and the pools travel
on the items themselves.

## Fighting styles (the styles wave, owner's brief 2026-11-18)
The owner: "much more styles of fighting, play with the stances, movement, guards". Fourteen new styles: ten
unarmed and four weapon styles. Each one has its own stance and 2–3 sub-stances, footwork, guard, dodge, a 4–5 hit
light string to an ender, a counter (the dodge counter), a dash strike and a guard break. Each one also *plays*
differently, through a few small, data-driven hooks. Built on the existing engine (snap key poses, sub-stances,
strings, counters, dash strikes, guard breaks); nothing was replaced.

**Where it lives.** A style JSON (`data/noirm/combat/styles/<style>.json`) gained four optional objects:
`identity` (how it plays), `learn`, `weapons` (a weapon style) and `npc` (who favours it). A move JSON gained an
optional `effects` object. Every number is in the JSON and defaults to the old behaviour, so the Academy, Brawler,
Strong Fist and Gentle Fist play exactly as before. Code: `combat/StyleIdentity` (the schema), `StyleSystem`
(knowing, choosing, NPC rolls, the `grant` hook), `StyleLearning` (watching), `StyleItems` (the scroll),
`StylePackets` + `client/StylePickerScreen` (the picker); the rules sit in `CombatSystem` next to the old ones.
The moves, styles and animations are written by `tools/animgen/gen_styles.py` (pose builders in `stylekit.py`);
the text comes from `tools/animgen/style_lang.py`.

### The hooks
| Hook | Where | What it does |
|---|---|---|
| `identity.move_speed` | style | movement speed in combat mode (NPC fighters always), ×1 by default |
| `identity.guard.type` | style | `standard`, `high`, `parry`, `armoured`, `counter` (a parry is answered at once with the style's counter move: a 1-tick wind-up, ×1.5 and unguardable like any counter), `evasive` (no block: pressing guard is a *sway*, a dodge at 45% distance for 50% stamina) |
| `identity.guard.parry_window` | style | × the 5-tick parry window |
| `identity.guard.keep` / `posture` / `speed` | style | the share of a blocked hit that gets through (0.25), × the posture a block builds, movement while guarding (×0.5) |
| `identity.guard.armour` | style | posture armour: this share of *all* posture damage is shrugged off |
| `identity.dodge` | style | `kind` (roll, step, hop, slide, flip, sway: picks the animations `dodge_<kind>_<direction>`), `speed`, `ticks`, `iframes`, `perfect`, `stamina` (× 20), `lift`, or its own `animations` |
| `identity.strike.backstab` / `aerial` | style | × damage from behind (attacker outside the target's front: facing · offset < −0.35) / while off the ground (posture too) |
| `identity.strike.stamina_drain` | style | stamina knocked out of a player per hit (half through a guard); NPCs lose half as much posture instead |
| `identity.strike.momentum` | style | + damage per hit already in the string, up to `momentum_max` |
| `identity.strike.jitter` / `read` | style | wind-ups vary ± this many ticks; × the chance NPCs read (guard or dodge) its wind-ups |
| `identity.feint` | style | guard pressed during your own wind-up cancels it at once (`cost` stamina); for `window` ticks the next attack winds up in ≤ `windup` ticks and, against a guard, pierces `pierce` of it and builds × `posture` |
| `effects.armour` | move | while it winds up and strikes, hits don't stagger you, deal (1 − armour) and push ×0.3 (enders and guard breaks still land) |
| `effects.stamina_drain` / `backstab` / `aerial` | move | on top of the style's |
| `effects.recoil` | move | after it lands, you spring back this far: hit and run |

### The styles
"String" is the light route (✦ = ender); GB = guard break.

| Style | Stance & footwork | Guard | Dodge | Identity (numbers) | String · GB · dash · counter |
|---|---|---|---|---|---|
| **Drunken Fist** | upright but swaying, crossed feet, gourd hand up | parry: window ×1.4, keeps 30%, posture ×0.7 | lurching step, 7 i-frames | wind-ups jitter ±2 ticks; NPCs read it ×0.5 | stagger jab › tipsy hook › falling elbow › drunken kick › gourd slam ✦ · GB gourd slam · falling lunge · counter sway |
| **Iron Body** | wide and rooted, hands high and tight | armoured: window ×0.8, keeps 10%, posture ×0.4, armour 35%, guard speed ×0.3 | short heavy step (×0.55, 4 i-frames, ×1.4 stamina) | speed ×0.82; armoured strikes (0.4–0.6) on its heavies; 18–42 posture a hit | iron jab › cross › elbow › hammer ✦ · GB iron crash · iron crash · iron counter |
| **Viper** | very low, bladed, the lead hand a snake's head | standard, keeps 30% | low slide (×1.2, no hop) | speed ×1.12; fast 2/2/3 jabs; drains 2 stamina a hit + 3–16 per move | fang jab › fang jab › double fang › coil strike › venom strike ✦ · GB venom strike · viper lunge · counter fang |
| **Crane** | high, one knee up, wings spread | high: keeps 22%, window ×1.25 | hop (lift 0.38, 11 ticks, 7 i-frames) | aerial ×1.35; kicks reach 2.9–3.4 | snap kick › roundhouse › crescent › side kick › wing kick ✦ · GB axe kick · dive kick · counter kick |
| **Mountain** | deep horse stance, palms open | counter: window ×2.2, keeps 20%, riposte on every parry | shuffle step (×0.5) | speed ×0.85; slow heavy palms; riposte 6 dmg / 30 posture (×1.5) | stone palm › rock elbow › boulder shoulder › landslide palm › mountain crush ✦ · GB mountain crush · avalanche charge · riposte |
| **Wind Step** | upright, bouncing on the toes, hands low | evasive: guard = a sway | hop (×1.15, 7 i-frames, 5-tick perfect window, ×0.6 stamina) | speed ×1.25; light 2/2/3 strikes; recoil 0.4–0.7 on its hit-and-fade moves | gust jab › gust cross › whirl kick › gale knee › cyclone kick ✦ · GB tornado heel · hurricane dash · wind counter |
| **Shadow** | low, bladed, a hand behind the back | standard, keeps 28% | quick slide (×1.3, 7 ticks) | backstab ×1.6; feint: 6 stamina, 14-tick window, 1-tick follow-up, pierces 60%, posture ×1.6 | shade jab › night hook › veil elbow › eclipse knee › shadow reap ✦ · GB hidden palm · phantom lunge · shadow counter |
| **Leaf Hurricane** (taijutsu 22) | Strong Fist's palm-out stance, bouncing | standard, window ×1.2 | flips | speed ×1.15; momentum +7% a hit (max +35%); aerial ×1.15 | hurricane jab › whirlwind low › mid › high › leaf tornado ✦ · GB hurricane drop · hurricane dive · hurricane counter |
| **Sumo** | very wide and low, palms forward | armoured: keeps 18%, posture ×0.6, armour 25% | short step (×0.6) | speed ×0.92; grab opener (C) and a belt grab in the string → belt lift, belt throw ✦, crush ✦; armoured charges | tsuppari › tsuppari › tsuppari rush › belt grab › (lift / throw) · GB oshidashi · tachiai crash · sumo counter |
| **Monkey** | deep crouch, knuckles near the ground | standard, window ×1.1 | flips (lift 0.32, 7 i-frames) | speed ×1.15; aerial ×1.2; air swipe and double kick | swipe › swipe › tail sweep › cartwheel kick › backflip kick ✦ · GB spinning sweep · monkey leap · monkey counter |
| **Iai** (katana, sword) | crouched, the blade back and low | counter: window ×2.0, keeps 30% | step | draws pierce 20–40% | draw cut › return cut › iai thrust › sheathing cut ✦ · GB sheathing cut · dash draw · iai counter |
| **Blade Dance** (sword, tantō, kunai) | upright and light, blade high | parry: window ×1.3 | flips | speed ×1.12; momentum +6% (max +24%); backstab ×1.3 | dance cut › spin › rising › whirlwind ✦ · GB dance crescent · dance lunge · dance counter |
| **Bō Wall** (staff) | square, staff across the body | high: keeps 12%, posture ×0.7, window ×1.3 | step | thrusts reach 4.0–4.2, sweeps push 0.8–1.5 | wall thrust › sweep › return › wall crash ✦ · GB wall crash · wall ram · wall counter |
| **Spear Dance** (yari) | bouncing, the spear low and long | standard, window ×1.1 | hop (lift 0.3) | speed ×1.15; thrusts reach 4.8–5.2 with recoil 0.3–0.7 | dance thrust › spin cut › double thrust › skewer ✦ · GB skewer · dance lunge · dance counter |

Sub-stances: Drunken Fist, Viper and Shadow have aggressive/defensive/low; Iron Body, Mountain, Sumo, Iai and Bō
Wall aggressive/defensive; Crane aggressive/defensive/air; Wind Step, Leaf Hurricane, Blade Dance and Spear Dance
aggressive/air; Monkey aggressive/low/air. Each swaps some moves (`variants`).

### Learning
The new styles are learned in play (`"learn": {"required": true}`); the old four stay free.
- **Masters:** a lesson can teach a style (`"style": "noirm:<id>"` in the master's JSON). Might Guy teaches Iron Body
  (taijutsu 16) and then the Leaf Hurricane (taijutsu 22); Tsubaki teaches Viper (genin, 300 ryo: pressure points);
  Rensai taught Shadow until 0.53.0; Zabuza and the Mist swordsmen teach Silent Killing now.
- **Style scrolls** (`noirm:style_scroll`): 8% of dungeon, mineshaft, temple, outpost, stronghold, mansion, ancient
  city, igloo, portal and treasure chests (`loot_modifiers/style_loot.json`). Reading one teaches a style you don't
  know, picked by each style's `learn.scroll` weight (Leaf Hurricane: never; Mountain and Iai: rare).
- **Watching and sparring:** each hit a ninja lands in a style with `learn.watch` > 0 may teach it to every player
  within 10 blocks in combat mode (1.5–2.5% a hit), twice as likely for the one being hit. You need the style's
  taijutsu and eyes.
- **Clans:** `StyleSystem.grant(player, styleId)` is the hook for the clan system ("your clan passes its style on").
- `/noirm style learn <style|all>` (cheats). A learned style ignores its taijutsu requirement.

### Choosing: the style picker (I; was Y, moved because the Flying Raijin marks with Y)
Every playable style in two tabs (Unarmed, Weapons): its name, a one-line description, chips for footwork, rhythm,
guard, dodge, speed, parry and the hooks, how you learned it or why it's locked, and **Use** (or click a row twice).
A weapon style is picked for every weapon it lists; "<weapon>: its own moves" goes back to the weapon's own moveset.
H still cycles your unarmed styles. Protocol 28 (`StylePackets`: open, info, choose).

### Ninjas
`pickForNpc` rolls by `npc_weight` + `npc.clans` (Akimichi: sumo +8, Iron Body +4) and leaves out styles above the
ninja's class (`npc.min_class`: Mountain and Leaf Hurricane need B; Iron Body, Viper, Shadow and Iai need C). Ninjas
holding a weapon may fight in one of its weapon styles (rolled once from their UUID; the weapon's own moves weigh 4).
`NinjaFightGoal` uses the identity: evasive styles sway instead of blocking; armoured, counter and parry styles guard
more (counter stances hold the guard longer); feinting styles feint 30% of their wind-ups and strike right after;
aerial styles jump into 35% of their combos; light-footed styles (speed ≥ 1.1) circle between combos; a style's
`read` lowers the chance others react to its wind-ups.

Tests: `gametest/StyleWaveGameTests` (kits, feint, parry window and riposte, posture armour and armoured strikes,
stamina drain, backstab, aerial, sway and style dodges, scroll, master, watching and clan, weapon styles, NPC rolls,
an NPC fighting in sumo); `CombatRebuildGameTests.strikePosesLandOnTheHitTick` checks every new move's strike pose.
Screenshots: `docs/screenshots/st-*.jpg`.

## Evasions, struggles, tells and pattern memory (the evasion wave, 2026-12-02)

The owner's brief: [`WAVE_COMBAT_EVASION.md`](WAVE_COMBAT_EVASION.md). Four systems, all server side.

### Evasions (`combat/Evasion`, `Evasions`, `EvasionContext`; data `data/noirm/combat/evasions/*.json`)

The dodge key no longer does one hard-coded dash. The server reads the **context** (`Evasions.context`: steering
direction, S held ≥ 5 ticks, lock-on, airborne ≥ 3 ticks, a wall where you dodge, an enemy hit landing now, sneak
held, guard held) and picks, from the evasions the fighter **may use** (style, clan, class, stats, known jutsu, its own
cooldown, one air evasion per jump), the one whose `when` matches with the highest `priority`.
`CombatSystem.performEvasion` pays for it, moves the body (`dash`, `orbit`, `wall`, `none`, with an optional per-tick
`curve`), sets its i-frames and perfect window, plays its clip and opens its follow-ups. The **roll** (`from_style:
true`) copies the style's own `identity.dodge`, so every style's default dodge is exactly what it was (same 20
stamina, 10 ticks, 6 i-frames, 3 perfect).

| Evasion | When (priority) | Numbers (ticks / i-frames / perfect, stamina ×20) | Follow-ups |
|---|---|---|---|
| roll | fallback (0) | the style's dodge | counter 14 |
| forward_step | forward (10) | 8/5/3, ×0.8 | counter 14, dash strike 8 |
| backflip | back, S held (20) | 12/7/3, ×1.1, lift 0.32 | counter 14, → air_step 8 |
| circle_step | sideways, locked on (30) | 10/6/3, ×0.9, orbit 75° | counter 16 |
| wall_kick | a wall where you dodge (40) | 10/6/3, ×1, lift 0.55 | counter 14, → air_step 10 (from tick 3) |
| air_step | airborne (50), once per jump | 8/6/3, ×0.9, lift 0.5 | counter 14, jutsu 10 |
| slip | a hit landing now (60) | 8/6/**5**, ×0.6, almost no motion | **counter 20** |
| drunken_sway | Drunken Fist (70) | 11/7/4, ×0.8, random side | counter 18 |
| draw_step | Iai, side/back (70) | 9/6/4, ×0.9 | counter 14, fast attack 10 (wind-up ≤ 2) |
| gale_step | Wind Step (70) | 10/6/3, ×0.6, a 4-tick glide | counter 14, → air_step 8 |
| crane_leap | Crane, S held (75) | 12/7/3, ×1, lift 0.62 | counter 14, → air_step 10 |
| body_flicker | sneak, nothing incoming (85) | casts the Body Flicker (its chakra, chain, cooldown) | counter 14, jutsu 8 |
| rotation | guard held (90) | casts the Rotation (Hyūga; its chakra, cooldown) | counter 14 |
| substitution | sneak + a hit landing (95) | arms the Substitution (its chakra, cooldown): the log takes the hit | counter 16 (from behind) |

**NPCs** use the same system: `NinjaFightGoal` decides at the opponent's wind-up (as before) but evades when the hit
is 2–5 ticks away, through `Evasions.npcChoose` (a weighted draw, `npc_weight`, among the evasions that match a
randomised steer). Substitution and Rotation are tried first (25% / 35%) via `CombatSystem.requestEvasion`.

**How to add an evasion** (skill `add-evasion` has the checklist):

1. Copy the closest file in `data/noirm/combat/evasions/` (e.g. `slip.json` for a "timed" one, `gale_step.json` for a
   style one) to `<name>.json`. Fields: `priority`, `from_style`, `action` (`move` / `substitution` / `jutsu`),
   `jutsu`, `motion` (`type`, `direction`, `speed`, `lift`, `curve`, `arc`), `timing` (`ticks`, `iframes`,
   `perfect`), `cost` (`stamina` ×20, `chakra`, `cooldown`), `animations` (`forward`/`back`/`left`/`right` or `any`),
   `when` (`direction` list, `back_held`, `locked_on`, `airborne`, `near_wall`, `incoming`, `crouching`, `guarding`:
   true = must, false = must not, absent = either), `who` (`styles`, `clans`, `min_class`, `min_taijutsu`,
   `min_speed`), `follow_ups` (`counter`, `dash_strike`, `fast_attack`, `jutsu`, `evasion` with `into`; each with
   `window`, and `opens` = the tick it opens, default the end of the i-frames), `npc_weight`.
2. Pick a priority that slots it in the table above (style evasions sit at 70–79, above the generic ones).
3. One clear pose is enough: reuse a `dodge_*` clip or add one to `assets/noirm/player_animation/` (`evade_*`).
4. `/reload` in game; add its id to `EvasionGameTests.evasionDataLoads` and a context line to `evasionPickedByContext`.

### Struggles (`combat/Struggle`, `client/StruggleHud`; data `data/noirm/combat/struggle/rules.json`)

When a blow reaches a fighter who is swinging back in the same moment (their active frames or the last wind-up tick),
facing them and in reach, and both blows are heavy (or both fighters are armed and one blow is heavy: a blade lock),
`CombatSystem.strongMeet` starts a struggle instead of the hit. Two jutsu projectiles of opposed casters whose clash
powers are within 35% (and both ≥ 8) are held where they meet (`JutsuClash.struggle`) while their casters struggle.
Both are stunned and held facing each other; the meter (−1..+1) moves with each player attack press (0.09; ×1.5 for
presses 3–6 ticks apart, ×0.5 under 2) and each NPC tick (0.022), × √(power ratio) capped at 2. At ±1, or after 40
ticks (a tie under 0.2), it ends: the winner knocks the loser back (1.5), staggers them (24) and adds 30 posture; a tie
throws both back (0.9, 10 ticks); a jutsu struggle's winner flies on, the loser's is snuffed, a tie bursts both. 60
ticks before the same fighter can struggle again. A HUD bar (`StruggleSync` packet), sparks, grinding and shake.

### Tells (`combat/CombatTells`; `"tell"` in move JSON)

NPCs of class B and up, legends and tailed beasts show a tell before a move: its JSON `tell` (`ticks`, `type`), else a
red 9-tick tell on guard breakers and a white 8-tick tell on heavy moves. The wind-up is stretched to at least the
tell (× 1.25 easy, 0.85 hard, clamped 6–12). White glint + bell = parryable; red glint + a low evoker hum =
unblockable (guard and parry don't stop it, a dodge does). The beast's slam, claw and claw-back carry tells in JSON
(`tools/animgen/gen_moves_unarmed.py` writes them).

### Pattern memory (`combat/PatternMemory`)

Ninjas fighting a player note each opener (`opener:<move>`), each two-move string (`string:<a>><b>`) and each jutsu
(`jutsu:<id>`) the player uses: +adapt rate per repeat (class D 0.4, C 0.7, B 1.0, A 1.3, S/legend 1.6), fading 8%
a second. At 3 the pattern is **read**: the ninja reacts to its wind-up +60% more often (below 3 the bonus grows with
the square of the score), switches between a parry and a perfectly timed slip, sidesteps that jutsu as it is cast,
and says so once ("<name> has read your pattern!" above the hotbar, a glint over its head).

Tests: `gametest/EvasionGameTests` (data, context, a real incoming slip, frames and perfect windows, follow-ups,
Substitution and Body Flicker as evasions, NPC picks, struggle win / tie / heavies meeting, tells from data and the
unblockable slam, pattern memory rising and fading).

## Flow styles (the combat redesign, owner's answers 2026-12-16)

The owner's answers to the redesign questions (the Claude Doc "NOIRM: Combat redesign, five styles and anime
choreography") replace the old styles with **five new ones**: Garou, Water Stream, Suiryu's Void Fist, Silent
Killing and Strong Fist, built in that order (T3). Fourteen old styles were
retired in 0.52.0 (`WAVE_FIGHT_CORE.md`; the owner's A12), which also added the core every style shares. Branch
`claude/project-thread-c2oyl7` (PR #49) has the shared core, Garou and the Untrained starter style.

**How a flow style fights** (`combat/FlowSystem`, `FlowStyle`, `MoveFlow`; a `flow` block in the style JSON):
- Each style has **four positions** (T4), like stances in a dance. Each position has a deck: what light, heavy and
  the third button throw there. Every move says where it starts (`from`) and where it leaves you (`to`), so the
  string you throw walks you round the positions.
- Moves come in three weights: **jab** (fast, 3–5 tick wind-up), **break** (pushes through a guard: half its damage
  gets through) and **finisher**. Breaks and finishers **hold their wind-up pose** for 2 ticks first (N28), so the
  hit reads like an anime blow. The `string_length`-th press of a string is the position's finisher (T11:
  standing finishers only).
- Running throws the style's **dash opener** (C16). Holding attack does nothing (C15).
- **Mastery** grows with use (B22): 8, 25, 60, 120 and 250 landed hits give levels 1–5, each +4% damage and +5%
  posture, and a tick off the recovery every two levels. The Untrained style has nothing to master.
- **The circle** (T21): each style beats the next one (`beats`), for 5% extra posture damage. Garou beats Void Fist
  (Suiryu fell to him in canon); the rest of the order is a proposal waiting on the owner (see the progress map).
- Each style has its own swing trail (C6): Garou's are dark red claws (GA25). Trails follow the hand and foot
  themselves, look the same at any frame rate, and dark colours are painted rather than glowed so they stay visible.
- Every flow move ends in the stance of the position it leaves you in, so nothing pops when the stance takes over.
- `/noirm flow` shows where you stand and every position's moves; `/noirm flow deck` puts another of the style's
  moves from that position on a button.

**Untrained** (W1) is the style a new character starts in (Hyūga still start in the Gentle Fist): two positions,
Squared and Scrappy, strings of 4, nothing to learn. Bandits and most ninjas keep the Academy style (A16, W1).

**Garou** (the Human Monster, One Punch Man):
- Positions: Prowl, Mimic, Feral, Remnant. Mimic's buttons throw the moves he has learned from others.
- **Remnant** (he fights better hurt): the first time he falls under half health in a fight, between moves, he drops
  into Remnant; moves thrown from Remnant hit 15% harder while he stays under half health, and a hit taken there keeps him
  in Remnant (anywhere else a hit sends him back to Prowl).
- Positions read as martial technique, not an animal: Prowl throws the Lead Hook and Double Hammer Fist, Feral is a
  low crouch whose moves are the Crouching Hook, Leaping Knee, Ground Sweep and Leg Reap, Remnant has the Staggering
  Hook and Last Stand Knee (the dark red claw trails stay on his hands, GA25; kicks trail as plain streaks). His
  counter is the **Water Stream Redirect** (a visible deflect, palm snap, knockdown), the style he learned from Bang.
- Monster Mode's finisher, in every position, is the **Cross Fang Dragon Slayer Fist** (canon: Bang and Bomb's joint
  art, Water Stream Rock Smashing Fist and Whirlwind Iron Cutting Fist as one, which Garou takes for his own): sweep
  the blow aside, cross the arms high, snap them apart down through the target in an X.
- Monster Mode has its own stance (lower, arms wide, panting faster), the same in every position, and its deck
  wins in every position, Mimic included (a full Hunger plays monster moves, not copies). Its moves that don't
  travel leave him where he stood. Awakened has a stance of its own (upright, open, eerie calm) and a dark haze
  with pale star specks around him. He also draws bigger: 8% in Monster Mode, 12% Awakened, grown into over a few
  ticks (`client/flow/MonsterSize`; only the drawing, his hitbox stays the same).
- **Hunger** (0–100) fills as he lands hits (+5), takes them (+10), is knocked down (+20) or eats one (+15).
  Full Hunger starts **Monster Mode** (B16: full canon): bigger, wilder moves (GA3), 25% more damage and posture,
  15% less damage taken, faster. It burns Hunger for 15 s; hits in the mode feed back only 2 each and 40 in all, so
  it lasts 15 to about 22 s however hard the trade. Then he is exhausted for 5 s (slow, and his hits do 20% less,
  with any weapon or style: the tiredness belongs to the fight, not the style). Drawing a weapon mid-mode ends it
  the same way, and his Hunger stays frozen for 20 s after the mode ends, so a swap isn't a free way out.
- Blocked blows barely feed Hunger: +1 for one he lands into a guard, +2 for one he blocks. Hunger is for trading
  blows (Eat It is how he feeds on a guard). In a duel with a fighter (a player or a ninja), his first two exchanges
  hit 10% lighter (he warms up as he reads you, then each exchange adds 2%, up to 10%); against mobs the penalty
  doesn't apply.
- **Awakened**: in Monster Mode, dropping under 35% health wakes the second stage once a
  fight (45% more damage, 30% less taken, a 20% heal). The cosmic hint (GA17) is a line of text, nothing more.
- **Learning** (GA6): two clean hits from the same move teach it (three moves a fight). Only bare-handed strikes
  teach: no sword cuts, no grabs, no counters. Cows and training dummies feed no
  Hunger and train nothing. The once-a-fight limits (three moves, one Awakening, one Remnant drop) last until a
  minute after the last blow. A player keeps them in the
  style book; he then guards a learned move by himself 20% of the time when he isn't swinging (he keeps
  at most 12 learned moves; the oldest unmastered one goes first), and 20 landings master it (+10% damage).
  Moves seen from the other four new styles are kept as **fragments** (GA27). PvP works the same way (GA8).
- **The style book** (GA27): `/noirm flow book` lists the learned moves (with practice), what sits on Mimic's three
  buttons and the fragments. `/noirm flow mimic <button> <move>` pins a learned move to a button (`auto` lets the
  newest learned move take it again); `/noirm flow fragment <style>` puts a fragment on the last button. A forgotten
  move loses its pin. A screen for the book comes later; the commands come first.
- **Eat It** (GA29): guard and sneak as a hit lands to take half of it, heal 25% of that back and throw the same
  move straight back. It costs 1.5× the posture of a guarded hit, and his reflex guard rests for 3 s after it. A
  just-frame guard is still a parry: the parry wins outright and Eat It isn't spent. If the eaten blow breaks his
  posture, he is staggered and throws nothing back, and gets no Hunger or heal from it (the stamina and the cooldown
  are still spent: Eat It is a gamble). An eaten hit feeds Hunger once (+15) and counts as a clean hit for learning; against an
  armed blow he throws his own counter instead of copying it. It is the same blow, only halved (weapon, chakra,
  backstab and momentum all count), it costs posture like a guarded hit, a guard break beats it, and his answer
  is fast but can be guarded (it isn't a counter).
- **Mimic strings**: a learned move on one of Mimic's buttons plays as a Mimic-to-Mimic jab, so copied moves chain
  into a string like his own. A copied finisher weighs as a jab too (copying a move doesn't copy its weight), and
  copied moves blend in over 3 ticks (`COPIED_BLEND_TICKS`, sent with the move's animation), since Mimic's stance
  copies whoever he fights. Mimic copies only a bare-handed fighter's stance: against a sword he keeps his own. A move
  thrown back by Eat It blends in the same way, and so do a Garou ninja's copies (the blend rides the ninja's synced data).
- **The mentor** (T15): `masters/garou.json`. Beat Garou in a spar, then clear a **Hero Hunt** (his lesson's
  trial) to earn the style. Talking to Garou while the lesson waits sends the heroes (or says why not yet). Nobody else teaches it, and no scroll does.
- **The Hero Hunt** (GA12, `combat/HeroHunt`, `/noirm flow hunt` for Garou fighters and his graduates): three waves
  of 1, 2 and 3 heroes at 85%, 90% and 100% of your own stats, who go for you alone. The heroes are C-, B- and A-Class,
  wave by wave: no masks, a travel cloak with a white, blue or gold cape, and each wave's first hero leads it: a glowing
  outline, a leader title over the head, and the call-out to you. Clearing it pays ryo
  once a Minecraft day (later wins still count for the lesson). A wave falls only to heroes that die: one out of reach
  (an unloaded chunk, another dimension) still stands. Dying,
  running 64 blocks for 30 s, logging out or six minutes ends it. A hero whose chunk unloads still counts as near
  while you stay near where it was last seen. Heroes give no kill XP, and a new hunt waits 5 minutes after the
  last one started (cheats skip the wait).

### Water Stream Rock Smashing Fist (style 2, `combat/WaterStreamStyle`)

Bang's art: calm, upright, a flow of palms that turns an attack aside and pours back. Moves and animations come from
`tools/animgen/gen_flow_styles.py` (21 moves, 4 positions, strings of 5); the rules are `WaterStreamStyle`'s hooks.

- **Positions:** **Still Water** (the calm start: Ripple Palm, River Turn, Stone in the Stream; finisher Riverstone),
  **Stream** (Flowing Palms, Undertow, Silver Hook; Current Pin), **Torrent** (Torrent Palm, Waterfall, Rock Smash;
  Riverbed) and **Eddy**, where a Redirect leaves you (Side Palm, Backflow, Slip Stream; Whirlpool Palm). Eddy's
  moves and the counter hit 10% harder (`EDDY_DAMAGE`).
- **Many palms:** a move can land several palms (`"palms"` in its flow block): Flowing Palms 5, Rock Smash and the
  ultimate 12. Each palm is a hit of its own (the swing forgets who it hit on each beat). Everything outside the
  fight counts the move once, on its first palm: mastery, Garou's learning and Hunger, weapon wear and enchantments,
  training, and a weapon's damage bonus (shared over the palms); it counts on the first palm that touches each target,
  so a missed opener doesn't lose it. The finisher's slide comes on the last. The last palm of a flood lands heavier
  and waits a short gather first (`"last_gather"` ticks: the hands draw back together, then drive). Palms after the
  first can't be parried (a parry against them is only a guard), and a fighter whose swing runs fast still lands every
  palm (the sweep catches up on beats it skipped). Later palms sound lighter and rise in pitch, so the flood builds; the victim cries out (its hurt sound)
  on the first contact only, and an airborne target's juggle counts the flood once. The last palm of Rock Smash and the
  ultimate deals 2.5 palms' damage (`LAST_PALM_DAMAGE`). A flood takes its Flow as it starts and gives it back if it
  ends having touched no one (a jab broke the wind-up, the first palm was parried or dodged). A move can also **pull**
  (`"pull"`): the Silver Hook draws them in.
- **The Redirect:** the guard is a counter stance (`guard.type "counter"`, parry window ×1.4). Every parry is a
  Redirect: the blow's own momentum carries the attacker on beside you (a little along their line, about a block
  aside, still in reach of the counter), you turn
  into Eddy with a fresh string, the Redirect Palm answers at once, and Flow fills (+20; +10 more from Still Water,
  +10 more if perfect). A **perfect** Redirect (the blow lands within 2 ticks of the guard going up, 3 against a
  slower fighter) also costs them 20 posture and turns an NPC half round, and the turn holds for 12 ticks (its fight
goal can't face you again until then; a vanilla mob's own move and look goals are held off every tick for the same 12 ticks, and given back within a goal
  update, 5 ticks at most, after that. Mobs whose AI is a brain rather than goals (piglins, hoglins, the warden) and
  the bosses aren't held: they only stumble, for now). The Redirect Palm sends back the force it turned: its damage is the whole
turned blow (every palm of a flood and their Perception) over 3, between 1× and 1.75× (a jab turned is a
light answer, a heavy blow or a flood a heavy one), for every target its arc catches. A weapon's edge counts less: the
blow's own shape is kept whole and only 15% of the weapon's edge on top (`TURNED_EDGE_SHARE`), so a sword's jab comes
back a little stronger than a bare jab but still as a jab (a single light blow, bare or bladed, comes back at most 1.25×,
`TURNED_LIGHT_MAX`; a flood of palms turns as heavy, `FlowHooks.turnsLight` decides at the parry), and never weaker. It goes to the one Redirect
Palm thrown within 30 ticks of the turn; another move first, a later palm or a second Redirect Palm carries nothing
turned. A vanilla mob's swing turns its attack damage. The Stone (below) takes a mob's own swing as it takes a
fighter's jab when the mob's bare arm hits for 6 or less (what it holds doesn't count: a zombie with a sword still
slips off); the glance takes any blow. Only a blow in reach counts: melee damage straight from the attacker,
within 3.5 blocks plus both bodies' half widths, and not a technique that only borrows its caster's melee damage
(a tail's lash, a summon's strike: those are shots; `CombatSystem.techniqueHurt`, checked by
`tools/dev/check_melee_sources.py`). A parried shot (a snowball, a fireball, a jutsu: arrows and
thrown weapons are turned back instead, `combat/WaterStreamProjectiles`) is no Redirect for any style: its shooter is
out of reach, so nobody is staggered or answered, and Water Stream takes only a shot's +10 Flow (no Redirect drill
either: Silver Fang counts blows turned in reach). All the lesser
turns (a parried shot, an arrow sent back, the glance's Flow) pay once a second at most between
them, and only from someone worth mastering (a player or a monster, not a snowman): the rest of a multishot volley is
turned for nothing. A guard
up in Still Water but past the window still meets a turning palm: 70% of the blow reaches the guard and it adds +3
Flow once per blow, not per palm, within the lesser turns' once-a-second limit (no Redirect, no counter). A guard
raised within 16 ticks of dropping one that met no blow (a blow parried, blocked or turned, an arrow sent back) has no
parry window, only this guard, however long the dropped one was up: the calm answer is a guard raised and held for
the blow, not a flutter (`WaterStreamStyle.tapLocked`, through `FlowHooks.parryAllowed`). It takes
any blow, light or heavy, and arrows too (a locked guard only glances a shot aside). A dodge, a stagger or a blow that
reaches someone (anyone: a substitution log or a passing mob counts, it was still a blow thrown in a fight) between the
two guards forgets the drop, so fighting is never a flutter; a move thrown at air (a whiffed
palm, the Stone) forgets nothing, or a free move would buy a fresh window every few ticks. A glanced arrow counts as
met. Pressing guard again while it's up keeps the window it had, so a Water Stream NPC raises its guard half a window
before the blow lands rather than at the wind-up (and starts no string of its own while it waits), sways instead when
its guard would come up locked, keeps a guard that is up and met nothing as a plain block, drops and raises again
one that met a blow, sways from a raised guard that is locked (and asks the lock again when the guard is due to go
up: a plan from before a stagger or a turn, or from a fight that ended, is dropped; one that can't go up because the
NPC is caught in a move becomes a sway too, and one that would now come up locked becomes a sway), and counts the wind-up (and a sway's timing) in real ticks at the attacker's
own speed with its whole window, bonuses included and read again each tick (`NinjaFightGoal.planCounterGuard`, `CombatSystem.phaseTicksLeft`). A blow (its first palm) or a shot that meets a locked guard inside the window it would have had gives a tell: a dull knock and a
grey puff, so the player learns why it didn't turn. Guarding from Still Water widens the parry window
  by 2 ticks, and perception adds up to 3 against a slower attacker.
- **Flow** (the bar, 0–100): Redirects, turned projectiles (+10), a jab slid off the Stone (+10) and standing still
  and calm in Still Water (+3 a second, only within 3 s of the last blow, against a real opponent within 16 blocks, after half a second
  without moving, read from where you stand) fill it. A full bar glows silver
  (white trails, mist off the hands). A bar at least half full keeps the fight, and so the bar, alive for 30 s after
  the last blow (even with a weapon drawn, like Garou's limits), but it only fills in a live fight.
  `/noirm flow water <0-100>` sets it (cheats).
- **Stone in the Stream** (lesson 1): for half a second (as long as the laid-palm pose; a ripple at your feet shows it), the next light blow you face (a flow style's jab, or anyone's
  blow that isn't heavy) slides off the laid palm and misses (a mob's swing is light unless its own arm hits like a heavy: a zombie with a
  sword slips, an iron golem goes through); if it's a flood, every palm of that flood pours past
  (that throw only: their next flood is a new blow). It isn't
  a parry: no stagger, no counter, no Redirect drill, just +10 Flow and a stumble. Laying the palm lands no hit at all
  and is no hit of the string (it doesn't bring the finisher closer), and after a slip it rests 3 s before it can be laid again (the slot throws the Ripple Palm meanwhile). Any other move, a guard raised or a dodge lifts it
  (it's a held answer, not a shield to attack behind). A ninja lays it only when your jab is already winding up; otherwise its third press is the Ripple Palm.
- **Projectiles:** a guard raised in the parry window turns an arrow, a trident or a thrown weapon back at its thrower
  (now yours, except a trident, which stays its thrower's so Loyalty still calls it home; +10 Flow when someone threw it); a later guard still facing it sends it glancing aside, slower. Jutsu
  and other projectiles aren't turned.
- **Rock Smash** (lesson 2): Torrent's third slot, a twelve-palm flood for 50 Flow that doesn't use up a hit of the
  string. A flood that touches no one gives its Flow back; one that touches anyone, a parry included, keeps the cost.
  Without the lesson or the Flow it's a Torrent Palm, and so is it while the ultimate is ready (the full bar is kept for the finisher). Torrent's finisher
  is Crashing Current until it's taught.
- **Rock Smashing Fist** (lesson 3, the ultimate): with a full bar, the next finisher from any position is twelve
  palms, opened by Bang's slow circle of the hands (a full second) and a held breath; the last one breaks any guard and their posture
  outright, on everyone its arc catches. They hang in the hitstop, then fly about 14 blocks
  (less by their knockback resistance) and slam into any wall they meet on the way. Garou can't copy or eat it, Rock
  Smash or the Stone. It empties the bar.
- **The master:** Silver Fang (`masters/silver_fang.json`, `/noirm master spawn noirm:silver_fang`; no home in the world
  yet). Beat him in a spar for the style; his lessons are drills (20 Redirects, 60 calm seconds, 15 perfect
  Redirects) plus a spar each. NPCs of the style know all three lessons, and take the calm between blows: struck, one
  stands its ground in Still Water (between its strings, never in one) until it has taken a calm second's Flow, for
  at most 2.5 s.
- **Look and sound:** every strike is an open palm that circles out and snaps in (no punches, hooks, elbows or leg
  sweeps: Bang's art is the hands); a quick palm closes its circle in the follow-through; Waterfall's hands rise round
  the outside and fall together; every position idles with circling hands (Still Water's the widest and slowest of all); his guard is his own, not a boxer's: the
  lead hand open and high, the rear palm open low in front of him and a little across (compact, reached for), the body turned well side-on and sunk, both hands
  circling slowly even in guard; no pose of the new styles ever bends an elbow backwards, at a key or anywhere the client plays between keys (a snap's
  overshoot, a curve: `motion.py` lifts the keys and `check_moves.py` samples the played curve and fails on a dip);
  no two keys of an arm sit under half a tick apart (a pop; `check_moves.py` counts a held key's end too);
  the Redirect Palm starts from Bang's guard (every Redirect is a parry), and a
  guard coming down for a move fades out under it rather than over it (`HumanoidAnimator.composeLayers`; a guard let go
  while an older move still plays fades where it was, on top, so nothing jumps), so the catch plays as written; its lead hand meets the blow out wide and high to his left, rides up over the line and carries it
  about twelve pixels across to his right, while the rear hand draws back from the guard to the chamber low beside
  him and waits there, calm, for the drive, which heads out to his right where the attacker was carried (the lead hand
  closing its circle low in front, the waist unwinding in one turn from the guard's side-on stance; the generator
  fails unless the sweep crosses to his right and the palm's travel heads at least 25 degrees that way). His gaze
  holds the line through the guard, the Redirect and Eddy (`check_moves.py` fails a key whose shown gaze, the head's
  yaw plus the 0.3 of the torso's that the animator leaves, is over 8 degrees off), and the Redirect takes over from
  the guard over a tick, covering the guard's own circling (five ticks hold one circle, the lead hand's, not two); the attacker is then
  carried out to his right (their left), the way his hand swept them, and a perfect one spun to their left
  (`PERFECT_TURN` -150), as the hand sweeps across (`REDIRECT_CARRY_TICKS` 3 after the parry, not before the hand
  moves); both reach for those places with the whole rig, and the catch eases
  in over a tick and a half; no eased arm move turns faster than 180 degrees a tick at its peak, rotation or bend, played as the client plays
  it (`check_moves.py`, through `motion.sample_keys`); Rock Smash's palms fan high, level and low like the ultimate's; the Redirect Palm
  catches the blow, carries it round in a wide arc and only then sends it back (a 5-tick wind-up); Whirlpool Palm
  gathers both hands low beside his left hip and stirs them round one ring at belly height well out in front,
  side by side as if round a great pot, leaning in over it (from his left, in close, round to his right, far out in
  front and back, the waist turning after them; six keys spread evenly up to the held wind-up). Each key's arms reach for the ring with the whole rig (`motion.reach_for`)
  and the generator reads the played path back (`motion.hands_at`) and fails unless it is level and at least 0.6 as
  deep as it is wide: a whirlpool, rather than spinning the body; palms, Redirects and turns throw a little
  water spray. A flood's later palms land quiet (`combat/QuietPalms`): the victim's own hurt cry is cancelled during
  that one hurt (a player's too), while the blow's own sounds and a death still play; a player's own client plays
  its cry from the damage event, and `client/HurtCryThrottle` plays it at most once per 8 ticks, counted from the
  last cry that played. Every palm of a flood leaves fading ghost hands beside the real one, fanned high and low and
  spaced evenly half a block round it and turned a little each palm (Rock Smash three and the Rock Smashing Fist four, in a wider ring, on every palm), each an
  arm, a palm and four separate fingers big enough to read (`combat/WaterStreamVfx`), so a flood reads as many hands (`FlowHooks.onPalm`). A flood that slid off the
  Stone is remembered by its thrower, per target, so its later palms slide too whoever else is hitting you.

### Suiryu's Void Fist (style 3, `combat/VoidFistStyle`)

Suiryu's art (canon): maximum damage through a constant flow, built on twisting the whole body; a spinning air barrage,
a stomp that plants the foot and a twisting rising punch after it; one body part hardened to block; and against a weak
opponent, the legs alone. The owner swapped Chakra Enhanced Strength for it (T1) and left the rest to canon, so the
design below is canon plus defaults, open to his changes. Moves and animations come from `gen_flow_styles.py` (24
moves, 4 positions, strings of 5); the rules are `VoidFistStyle`'s hooks. Void Fist beats Silent Killing in the circle.

- **Positions:** **Loose** (the start: hands low, bouncing; Flick Jab, Twisting Cross, Lazy Kick; finisher Void
  Spiral, the whole body wound one way and unwound through the fist), **Coil** (the torso wound on the rear hip; Coil
  Hook, Corkscrew, Coil Knee; Dragon Twist launches), **Root** (the stomp stance, low and wide; Root Palm, Stomp, then
  the Rising Dragon, the twisting rising punch that follows the stomp; Root Breaker knocks down) and **Spin** (up on
  the toes; Spin Kick, the Air Barrage, Heel Drop; Void Tempest). Openers: Darting Kick and Flying Knee; counter Hard
  Return.
- **The air barrage:** four kicks (`palms` 4), one a beat: a crouch, a push-off, and he hops off the ground just
  before the first kick (`HOP`, `HOP_LEAD`; the animation adds only a little height on top and lands when he does), turns half a turn a beat, and the kicks take turns: a front kick facing the target, then a
  spinning back kick with his back to it, the heel driven out behind him, every kick snapped on the beat the game lands
  it and held three quarters of a tick so it reads (`kick_barrage`; its yaw keys a quarter turn apart, so the client's body spring can't spin the wrong way). Void
  Tempest is three kicks, the last waiting a tick. Per kick they are light (the barrage about a heavy break in all,
  Void Tempest about a finisher).
- **The whole-body twist:** Twisting Cross, Corkscrew, Dragon Twist, Rising Dragon and Void Spiral wind the body itself
  back with the shoulders and turn it through with them, the rear foot pivoting, the punching arm's yaw taking the extra
  turn back out so the fist meets the target (`whole_body`, then `aim`, which sets the arm's yaw on the strike key so
  the fist lands within 4 degrees of the target however far the builder turned the torso). Corkscrew rolls the forearm
  over; Void Spiral winds the shoulders 95 degrees back on a step back before it unwinds. Every flow-style stance holds a square body turn, and
  `check_moves.py` fails a move that starts or ends turned off square, or a crouched key turned past 20 degrees (where
  the client stops planting the feet and they sink).
- **The stomp:** the knee raised, the foot driven down, the ground cracking round him (block dust, a stone ring, the
  block's sound, and 6 posture, 10 from Earth Splitter, to anyone else standing within 2 blocks: `VoidFistStyle.shock`)
  on the Stomp's hit and as Earth Splitter's foot plants (never on the stomp's own target, an ally, a dodger or a
  non-opponent). The Rising Dragon, the twisting rising punch off the planted right foot (a break, the fist up through
  the chin at about -130, the body rising out of the crouch), thrown within 30 ticks of a Stomp that landed hits 1.25x
  with a gold spiral (the canon pair).
- **Torque** (0–100, the constant flow): each move that lands clean winds it once, however many kicks or targets it
  touches (+8, a break or a plain finisher +14, into a guard +3; never on a dummy or an animal); each blow that lands
  on him clean takes 30, once per blow; two seconds without landing anything and it bleeds 2 a tick. It carries
  through strings: a finisher stays plain until the bar is full. With a full bar the next finisher releases it: the
  bar empties as it starts and its hits do 1.6x (a guard takes them too); the gold ring, the word and Suiryu's drill
  come on its first clean contact, so a whiffed or guarded release pays nothing. Gold specks gather at both hands past
  half a bar. Leaving the style empties it.
- **Positions:** Loose stands tall and loose, hands low; Coil is wound on the rear hip (the punching shoulder back,
  the head turned to the target); Root is low and wide; Spin is up and narrow, arms out like a top.
- **Suiryu** (`masters/suiryu.json`, `/noirm master spawn noirm:suiryu`): grants the style after a spar, then three
  lessons: **Hard Point** (drill: 15 parries in the style against real opponents; every parry is a hardened forearm,
  8 posture to the attacker, 18 on a perfect one, and Torque, and for a second after it a held guard lets only 75%
  through), **Legs Only** (drill: land 40 kicks; against a foe slower to read, slow factor 1.25 or more, Loose's and
  every punch becomes a kick (`VoidFistStyle.LEGS`: Loose's and Coil's light and heavy, Root's palm and rising punch,
  the Loose and Coil finishers as Crescent Kick and Dragon Kick, and the counter as Return Kick; a counter uses the new
  `FlowHooks.counterOverride`) unless a player put their own move in the slot: he holds back, 0.85x damage, and
  that's the whole trade; he says so once a fight, and a Void Fist NPC tells a weaker player they aren't worth his
  fists) and **Earth Splitter** (drill: 5 released finishers that land; Root's finisher becomes
  the stomp and the rising twist as one blow, the fist up through the chin, through any guard, launching). The Legs
  Only kicks can't be picked into a deck (`FlowHooks.pickable`).

### Silent Killing (style 4, `combat/SilentKillingStyle`, `combat/HiddenMist`)
Rules and row codes: [`WAVE_SILENT_KILLING.md`](WAVE_SILENT_KILLING.md). What isn't obvious from the code:
- **Behind is a fact, not a move's end** (`follow`, every tick): any way of getting there counts, and it ends when they turn.
- **The vanish** goes through two hooks any style may use: `FlowHooks.payVanish` (what it costs) and `onVanish` (what you
  come out doing). The water clone is a client prop (`DirectorFx`, "clone"); `turnAway` keeps weaker foes busy with it.
- **The mist is server state:** `HiddenMist.hidden(viewer, target)` answers for lock-on, name tags, mob targets and NPC
  senses alike; `heard` gives where somebody last made a sound. Clients get the mist and its ripples (`MistPackets`) and draw
  the fog by `View`: SIDE (thin), BLIND, THROUGH (the Byakugan).
- **Quiet End** starts from `FlowHooks.heavyPress`; a finisher on broken posture still comes first.
- **NPCs** of class B and up raise the mist and strike out of it, always after a tell: a ripple behind you, 14 ticks ahead.

**Still to build:** Strong Fist; weapon decks (B20); Garou and Silver Fang turning up in
the world by themselves (for now `/noirm master spawn`). Open for the owner: whether Water Stream should be the Hero
Hunt's prerequisite (Bang taught Garou in canon).
