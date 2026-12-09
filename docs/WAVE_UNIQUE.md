# Wave: unique worlds, unique runs (owner's brief, 2026-12-09)

**The owner's words:** "I want each new world to feel more unique, each run and player to feel much more active and
unique… for example having 2 principal clans, you can be half Uzumaki half Hōzuki, and combine traits."

**How to deliver:** one jar, **v0.18**, containing the 0.35.1 fixes plus this wave. The owner will test this wave on its
own before Tsunade and the motivation wave.

The wave is split into two sessions:
- **Part A, Bloodlines:** 0.36.0, protocol 49.
- **Part B, Living world:** 0.37.0, protocol 50.

Part A lands first. Part B merges main after A and adapts.

## Part A: Bloodlines (two clans, chakra identity)
1. **One or two clans.**
   - Most characters roll **two clans** (a father's and a mother's). A roll can still give a **pure single clan**.
     - Pure single-clan characters get that clan at full strength.
     - Mixed characters inherit **perk by perk**.
   - Rolls and rerolls work as in the creator today. The creator shows both clans and which parent each perk came from.
2. **Perks are rolled per perk** (real genetics). Each of the two clans' perks and drawbacks is inherited from one
   parent at random. Every mixed character is different, even with the same pair. Keep the existing perk caps and
   balance rules.
3. **Kekkei genkai:**
   - The dominant clan's kekkei genkai is usable from the start.
   - The other clan's is **dormant** and can **awaken later** through a trial or a big moment, using the existing
     awakening system (`clan/AwakeningPath`).
4. **Rare pairs:** rival or very powerful pairs (Senju + Uchiha, Uchiha + Hyūga, Uzumaki + Senju…) are **possible but
   very rare**, and have story consequences: both clans distrust you, and hunters notice.
5. **Half-blood specials:** a handful of **canon-linked pairs** get a named special nobody else has. Research canon
   ties first. Examples:
   - Senju + Uzumaki: "Blood of the First", longevity and healing;
   - Hōzuki + Uzumaki: water plus sealing;
   - Uchiha + Senju: rare, and never Asura or Indra (that stays reincarnation-only, in a later wave).
6. **NPCs follow the same rules:** NPC ninjas roll one or two clans like the player.
7. **Mixed looks:** hair, eyes and skin are rolled from both parents, sometimes as a blend. Clan clothing comes from
   either clan.
8. **Chakra identity:**
   - Each character rolls a **unique chakra colour** that tints their aura and jutsu effects.
   - **Nature affinities are biased by clan.** An Uchiha very likely gets Fire; Hōzuki get Water.
   - About 10% of characters roll **two affinities** and about 1% roll three.
9. **Two-nature kekkei genkai, rare awakening** (canon: Mei Terumī). A character with both natures can, through a hard
   trial or a crisis, awaken the combined release: Lava, Boil, Storm, Ice, Magnet, Dust… It is very rare and earned.
   Build it on the existing nature-fusion code (`ally/CrewFusion`, `nature/`).
10. **Old saves:** existing characters stay pure single-clan. Add a cheat command to give a second clan for testing.
11. **DNA:** implants still work. A born second clan is not an implant and doesn't add genetic load.

## Part B: Living world (world roll, origins, rival, events)
1. **The world roll: a canon base with shuffled details.** Villages and the great clans stay canon. Each world rolls:
   - **The clan power map:** some clans dominant, some scattered, some nearly extinct. If *your* clan is nearly
     extinct, you get story and bonuses: people react, hunters want your blood, and clan relics and scrolls are hidden
     in ruins for you.
   - **Random legends:** generated famous ninjas with a bounty book.
   - **The canon Seven Swordsmen of the Mist** (Zabuza, Kisame, Mangetsu, Kushimaru, Jinpachi, Jinin, Ameyuri, Fuguki…
     use the canon roster for the generation the world rolls) as **named bosses carrying their blades**. Beat one to
     take their blade. Each blade has its own power: Samehada eats chakra, Kiba carries lightning, the Executioner's
     Blade regenerates from blood…
   - **Shuffled masters and tailed beasts:** masters, beasts and jinchūriki start in different places and states.
   - **A "Bloodline Purge" era**, rolled in some worlds (canon: the Bloody Mist). A village hunts kekkei genkai users:
     more hunters if you have one, hidden refugees to rescue, and a way to end the purge.
2. **Origin stories**, rolled in the creator and rerollable. Each changes where you start, your gear, your first quest
   and who trusts you:
   - clan heir;
   - orphan;
   - war refugee;
   - merchant's kid;
   - Root recruit;
   - missing-nin's child;
   - hermit or temple child.
3. **Parents depend on your origin.**
   - Heir: both alive, living NPCs who teach clan basics.
   - Orphan: both dead; they leave a letter and an heirloom.
   - Refugee: lost; you can find them.
   - Missing-nin's child: one parent is a wanted rogue.
   - Living parents can be hurt or killed in world events.
4. **A personal rival, generated each run:** your age, with their own clan mix, on the opposite path. The rival
   **grows with the world**: if you play a lot you stay ahead, and if not they catch up. They can beat you to a master,
   an item or your clan's relic. They show up to fight, challenge or steal your target.
5. **World news and events with a big popup in 3 tiers:**
   - **Local** (a village raided nearby): a small banner.
   - **Regional** (a beast sighted, a clan feud): a bigger ink-scroll popup with a sound.
   - **World** (a Great War, a beast rampage, a Kage dies): a full-screen brush-stroke title with a drum hit.

   Events happen without you, and reuse the existing world events, wars and hunts.

## Left out for now (owner)
- the signature jutsu forge;
- the hardcore heir or legacy mode;
- clan compounds and clan rank (later);
- training goals (they go into the motivation wave);
- mission boards and rival "encounter spam" beyond the rival above;
- reincarnation (Asura and Indra, with the Rinnegan and Pain later).

## Hōzuki (in the 0.35.1 fixes)
Hydrification works anywhere, with a **body-water meter**: drink, swim or stand in rain to refill.

## Part A as built (v0.36.0, branch `claude/wave-bloodlines`)
- **Code:** `clan/Bloodline` (what one character carries), `clan/Bloodlines` (rolling, inheritance, natures, chakra
  colour, looks, the crisis awakenings), `clan/BloodlineRules` (`data/noirm/bloodlines/rules.json`), `clan/Lineage`
  (the API for Part B, documented in `docs/CLANS.md` → "Lineage API"). `ClanIdentity` keeps the blood (old saves load
  as pure); `SparringNinja.joinLineage` for NPCs; `CharacterCreator.roll` rolls a bloodline; the creator screen shows
  both clans, F/M/✦ tags on each perk, what wasn't inherited, the dormant kekkei genkai, the special and a chakra swatch.
- **Numbers:** pure 30 %; each perk from the dominant parent 60 %; natures 89/10/1 %; rare pairs kept 4-8 %
  (+20 heat, crew of either clan respect ×0.5); dormant awakening 25 % + 25 %/crisis; release 6 % + 4 %/crisis
  (Dust ×0.35). Canon research: `docs/clans/bloodlines.md`.
- **Cheats:** `/noirm bloodline` (show), `second <clan>`, `pure`, `awaken`, `release [nature]`, `chakra`, `roll`.
- **Seams for Part B:** `Bloodlines.child(father, mother, random)` for parents; `Lineage.of(bloodline)` for a
  rival before it spawns; `Lineage.heat` / `Lineage.distrust` are where clan-power-map reactions can hook in.
- **Clan clothing:** a mixed NPC wears either parent's clan outfit (50/50). **Deferred:** the player's clan
  wearables are unchanged (offering both clans' wearables is a small follow-up). Chakra colour tints
  every jutsu's opening flash, the locked-in aura and the HUD bar, not every particle of every jutsu.

## Part B as built (v0.37.0, protocol 50, branch `claude/wave-living-world`)

Everything lives in **`com.noirm.living`** (one package per system below). The tunable numbers are in
**`data/noirm/living/`** (`tuning.json`, `eras/*.json`, `origins/*.json`), reloaded by vanilla `/reload` (rows in
`docs/TUNING.md`). Missing keys fall back to the defaults in code, so a half-edited file never breaks a world.

### The world roll (`living/history`)
- **`WorldHistory`** (saved data `noirm_world_history`): rolled once per world, the first time a player is on the server
  (or by `/noirm history reroll [seed]`). It keeps the seed, the clan power map, the Seven Swordsmen era, the purge, the
  beasts' and masters' starting states, the relic caches and the chronicle (the last 40 news lines, for `/noirm history`).
- **Clan power map:** every canon clan rolls `dominant` (≈30 %), `scattered` (≈50 %) or `nearly_extinct` (≈20 %); the
  Uchiha and Senju lean extinct, as in canon. Newcomer and NPC clan rolls are weighted ×1.5 / ×1 / ×0.3.
  **Your clan nearly extinct ("last of your blood"):** a story page when you're created, +20 % training XP, villagers
  react when you talk to them, a `blood` share of heat (hunters want your blood, +12), and **3 relic caches** (small
  overgrown ruins built the first time you come near, each with a chest: your clan's relic and a clan scroll). The
  relic, used by one of its clan, teaches a clan technique you lack and raises your best stat; others can sell it.
- **Random legends:** the bingo book's legends are seeded with the roll, and each gets a rolled deed in the chronicle.
- **The Seven Swordsmen of the Mist** (canon, PG): the roll picks an era (`eras/*.json`): *Zabuza's generation*
  (Zabuza, Kisame, Kushimaru, Jinpachi, Jinin, Ameyuri, Chōjūrō) or *the old generation* (Mangetsu, Fuguki, Kushimaru,
  Jinpachi, Jinin, Ameyuri, and an unnamed Hiramekarei swordsman). Each is a **bingo book page** (`role: swordsman`),
  a legend-strength named boss carrying their blade; ~1 in 7 already fell and their blade lies in a ruin instead.
  Beat (or make yield) a swordsman to take the blade. The seven blades (`weapon/MistBlades`):
  - **Kubikiribōchō:** heavy; heals you on hits and rebuilds itself from the blood (full mend on a kill).
  - **Samehada:** eats chakra (more than the sharkskin greatsword) and feeds it to you; it grows hungry.
  - **Kiba:** twin lightning blades, stun and a lightning arc to a second enemy.
  - **Nuibari:** the long needle; its wire stitches the target in place (slow, then pulled toward you).
  - **Kabutowari:** the axe-and-hammer; smashes guards (big posture damage, guard broken).
  - **Shibuki:** explosive tags on the blade: a blast on hit (every 3 s, no block damage, never hurts you).
  - **Hiramekarei:** stores chakra on each hit (up to 3); right click releases a chakra blade wave.
- **Shuffled masters and beasts:** each canon master starts `present`, `away` (back on a rolled day, with a reason the
  rumours tell) or `wandering`. Beasts 1–9 start `sealed` (a jinchūriki legend in the bingo book), `free` (roaming a
  land; a beast appears when you come near its spot) or `captured` (gone for now; freed later by the chronicle).
- **The Bloodline Purge** (≈30 % of worlds; canon: the Bloody Mist): a village (the Mist when it exists) hunts kekkei
  genkai users: a `purge` share of heat (+15) if your blood carries one, **hidden refugee camps** (frightened refugees;
  talk to one to lead them to safety, ryo and thanks), and **the Purge Captain** (a bingo page). The purge ends when the
  captain falls, or when enough refugees are saved (8): world news.

### Origins (`living/origin`) and parents
Rolled in the creator (a new **Origin** tab, 3 rerolls), saved in persisted player NBT (`noirm_story`), applied when the
creator finishes for a new character. Each origin (`origins/*.json`) sets where you start, your gear, your first quest
and who trusts you (shop prices, starting heat):
`clan_heir`, `orphan`, `war_refugee`, `merchant_kid`, `root_recruit`, `missing_nin_child`, `hermit`.
- **Parents, one per clan** (through `living/Lineage`, the one adapter to Part A's Lineage API): heir: both alive,
  living ninjas at home who teach clan basics (a clan technique, or clan XP, once a day); orphan: both dead, a letter and
  an heirloom; refugee: lost in a far settlement, found when you get there; missing-nin's child: one is a wanted rogue
  (a bingo page): beat them to make them yield and they come home, kill them and they're gone. Living parents can be
  hurt or killed in raids near their home (local news).
- First quests (one per origin) are checked once a second and pay ryo and XP: meet your parents, read the letter, find
  your family, earn 300 ryo, beat three ninjas, find the rogue parent, meditate for a minute.

### The rival (`living/rival`)
One per player (saved data `noirm_rivals`): your age, their own clan mix, the opposite path (loyal if you're a rogue,
missing-nin if not). Their level starts at yours and **grows every day** (+1.5/day, faster when far behind); you stay
ahead only by training. Each day they may: show up to fight you (a named ninja at their level; beaten, they flee and drop
what they took), send a challenge (a meeting point), take a master's attention (the master is away 2 days), beat you to
your clan's relic or a swordsman's blade (yours when you beat them), or claim a bounty page before you.

### World news (`living/news`)
`WorldNews.post` sends one packet (`NewsPacket`, protocol 50) to the players it concerns, plus the chat line:
**local** (a small banner at the top), **regional** (an ink scroll unrolling with a paper sound), **world** (a full-screen
brush-stroke title with a drum hit). The existing events use it: skirmish = local, uprising and rampage = regional, war,
the Kage's arrival and the war's end = world. The **chronicle** rolls 0–2 background events a day that happen without
you (raids, clan feuds that shift the power map, beast sightings, swordsman duels, a Kage dying).

### Cheats (all under `/noirm`, cheats on)
`history`, `history reroll [seed]`, `history purge start|end`, `history day`, `news <local|regional|world>`,
`swordsman list`, `swordsman spawn <id>`, `rival`, `rival spawn`, `rival advance <days>`, `origin`, `origin set <id>`,
`parents`.
