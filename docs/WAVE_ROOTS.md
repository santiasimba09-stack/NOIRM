# Wave "Where you come from" (0.63.0, protocol 78): four additions to the character creator

**The owner's words:** far view round 2, question 56 ("What do we add to the character creator?"): *default* = "a family and a home you can
visit; a childhood friend who becomes your rival; your fighting stance and how you run; how your chakra looks. The first four now. The
training yard comes with the training wave." Questions 57-58: small effects only. It sits between Senrigan 2 (the new land) and Senrigan 3.

## 1. A family and a home
- Childhood gets a leaf **"Your family"** between the origin and the moments: both parents by name, how they are (the origin's rule: alive,
  dead, lost, one a rogue) and **what the family did**: three trades rolled out of eight, you say which.
- Trades are files, `data/noirm/family/<id>.json`: `perks` (small), `gifts` (what a parent hands you every few days), `rooms` (blocks at home).
  Smith, healer, farmer, fisher, carpenter, weaver, cook, scribe.
- **The home** is built once near where you wake up, on ground that is free, in the land's own wood (`living/origin/FamilyHome`): one storey,
  porch, hearth, a bed each, the trade's corner, a chest. Dead parents: a small altar with their picture and the letter instead of beds that are
  used. Lost or a rogue: the house stands dark, dust, and it fills again when they come back.
- Parents live there (`Parents.home`), and `/noirm home` tells the way.

## 2. A childhood friend who becomes your rival
- Leaf **"Your friend"** after the moments: a real figure with their own name, look and clan. You say **how it was between you**:
  *a promise* (meet again, stronger), *a quarrel* (they left angry), *always second* (they never beat you once).
- They are the same person as the world's rival (`living/rival`): name, clans, look and path are kept in `RivalBook`.
- **First they are your friend:** they live near your home, spar with you once a day (they stop before it hurts) and talk about what you share.
- **Then they leave:** some days in, or when you outgrow them, a short scene at dusk. From then on they are the rival who already exists:
  they turn up, challenge, take masters and bounties. How they speak and whether they can come back depends on what you chose.
- After enough fights won **and** spared, they can come home: an ally you can ask along (`ally/Crew`).

## 3. Your stance and how you run
- Two new parts of the look (`PlayerLook.Slot`), so everybody sees them and a share code carries them: `STANCE` (how you stand with bare hands
  and the basic style; a learnt style keeps its own) and `RUN`.
- Stances: by the book, hands low, one hand behind the back, wide and low, side on, arms crossed until it starts. Runs: arms back, one arm back,
  long strides, low to the ground, hands in the sleeves. The figure in the creator does them.
- Looks only: no reach, speed or damage in them.

## 4. How your chakra looks
- A leaf on the page of your blood: your chakra round your own figure. Its **colour** stays your blood's; its **shape** is yours to pick from the
  six common textures (cold, electric, heavy, jagged, smooth, warm). A rare one (radiant, regal, abyssal) is only ever born.
- The small effects the textures already have stay as they are and are written under the name.

## Tests
A home finds free ground and never replaces a player's block; a friend turns into the rival once and keeps name and look; an answer that was
not offered is refused; a look saved before this wave loads; every stance and run has its animation.

## As built (0.63.0, protocol 78)
- **Creator:** Childhood has the leaves *Family* (parents, their fate, eight trades) and *Friend* (portrait, crest, three bonds); You has *Chakra*
  (six kinds move round the figure: `client/creator/Wisps`); Look has the section *Moves* (six stances, five runs, moving thumbnails).
- **House:** `living/origin/FamilyHome` finds free ground near where you wake and `world/village/FamilyHouse` builds it (your bed, your parents' bed,
  a corner for the trade from `data/noirm/family/*.json`). Lost parents leave a dark house with cobwebs and cold lamps. `/noirm home` points the way.
- **Friend:** `living/rival/OldFriend` with `Rival.bond/look/phase`: friend for `rival.friend_days` (5), then the rival, then home or crew after
  `friend_home_wins` (3). They talk through the usual choice window. `/noirm friend meet|leave|enough|home` moves the story by hand (cheats).
- **Stances and runs:** drawn by `tools/animgen/gen_own_stances.py`; played by `HumanoidAnimator` for bare hands and the basic style.
- **Seen in the real game:** all the pages, the carpenters' house outside and inside, the friend walking about it and the talk window. Not watched
  live: the goodbye, coming home, a parent's gift (the game tests cover the goodbye and the change into the rival).
