#!/usr/bin/env python3
"""Gifts and flaws (docs/WAVE_UNIQUE_RUNS.md, wave 3): writes the new gift JSONs in data/noirm/traits/, adds the
family (and cures) to the older 38, and adds every name and description to the three lang files.

    python3 tools/traitgen/gen_gifts.py          # write everything
    python3 tools/traitgen/gen_gifts.py --check  # print counts only

The table below is the source of truth for the gifts it lists: change a gift here and rerun (never hand-edit those
JSON files). The older 38 stay hand-made; this script only sets their "family", "cure" and the Sealless weight.
"""
import json
import os
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
TRAITS = os.path.join(ROOT, 'src/main/resources/data/noirm/traits')
P, M, N = 'positive', 'mixed', 'negative'
BODY, CHAKRA, MIND, SPIRIT, SOCIAL, CRAFT, QUIRK = 'body', 'chakra', 'mind', 'spirit', 'social', 'craft', 'quirk'

GIFTS = []


def g(id, family, kind, weight, mods, en, en_desc, es, es_desc, excludes=(), hideable=True, cure=None):
    GIFTS.append(dict(id=id, family=family, kind=kind, weight=weight, mods=mods, excludes=list(excludes), hideable=hideable,
                      cure=cure, en=en, en_desc=en_desc, es=es, es_desc=es_desc))


def cure(stat, points):
    return {'stat': stat, 'points': points}


# ------------------------------------------------------------------ Body
g('iron_stomach', BODY, P, 6, {'poison_immunity': 1, 'food_power': 0.15}, 'Iron Stomach',
  'Poison never takes hold of you, and every meal goes further.', 'Estómago de hierro',
  'El veneno nunca te hace efecto y cada comida rinde más.')
g('long_limbs', BODY, M, 6, {'parry_window': 0.15, 'melee_damage': 0.05, 'xp_speed': -0.1}, 'Long Limbs',
  'Your reach turns blows aside and lands from far, but all that length is slow to train.', 'Extremidades largas',
  'Tu alcance desvía golpes y llega lejos, pero tanto largo cuesta de entrenar en velocidad.', hideable=False)
g('thick_skin', BODY, P, 7, {'damage_taken': -0.05, 'dot_resist': 0.1}, 'Thick Skin',
  'Cuts stay shallow and burns fade fast.', 'Piel gruesa', 'Los cortes quedan superficiales y las quemaduras pasan rápido.',
  excludes=['glass_bones'])
g('light_frame', BODY, M, 6, {'start_speed': 3, 'max_health': -2, 'xp_speed': 0.2}, 'Light Frame',
  'Built like a sparrow: quick from the start, quicker with training, and easy to break.', 'Complexión ligera',
  'Hecho como un gorrión: rápido desde el principio, más con entrenamiento, y fácil de romper.',
  excludes=['giant_frame'], hideable=False)
g('bull_neck', BODY, P, 6, {'posture': 25, 'start_durability': 2}, 'Bull Neck',
  'It takes a lot to rock you off your feet.', 'Cuello de toro', 'Hace falta mucho para sacarte de tu postura.')
g('bad_knees', BODY, N, 4, {'start_speed': -2, 'xp_speed': -0.25}, 'Bad Knees',
  'Your knees complain on every sprint. Speed training can mend them in time.', 'Rodillas malas',
  'Tus rodillas protestan en cada carrera. Entrenar la velocidad puede curarlas con el tiempo.',
  excludes=['born_runner'], cure=cure('speed', 10))
g('weak_lungs', BODY, N, 4, {'max_stamina': -15, 'stamina_regen': -0.2}, 'Weak Lungs',
  'You run out of breath before the others. Building up your vitality can fix that.', 'Pulmones débiles',
  'Te quedas sin aliento antes que los demás. Subir tu vitalidad puede arreglarlo.',
  excludes=['tireless', 'iron_lungs'], cure=cure('vitality', 10))
g('fast_healer', BODY, P, 6, {'health_regen': 0.08, 'dot_resist': 0.1}, 'Fast Healer',
  'Bruises are gone by morning.', 'Cicatrización rápida', 'Los moretones desaparecen para la mañana.', excludes=['bleeder'])
g('bleeder', BODY, N, 4, {'dot_resist': -0.3, 'health_regen': -0.03}, 'Bleeder',
  'Your wounds keep bleeding long after the cut.', 'Sangras fácil',
  'Tus heridas siguen sangrando mucho después del corte.', excludes=['fast_healer'])
g('tireless', BODY, P, 7, {'max_stamina': 20, 'stamina_regen': 0.15}, 'Tireless',
  'You can go all day, and the next one too.', 'Incansable', 'Aguantas todo el día, y el siguiente también.',
  excludes=['weak_lungs'])
g('glass_bones', BODY, N, 4, {'damage_taken': 0.08, 'max_health': -2}, 'Glass Bones',
  'Your bones crack easily. Hardening your body can make them hold.', 'Huesos de cristal',
  'Tus huesos se quiebran fácil. Endurecer tu cuerpo puede hacer que aguanten.',
  excludes=['thick_skin', 'tough_as_nails'], cure=cure('durability', 12))
g('broad_shoulders', BODY, P, 6, {'melee_damage': 0.08, 'guard': 0.1}, 'Broad Shoulders',
  'Your blows land heavy and your guard holds.', 'Hombros anchos', 'Tus golpes pesan y tu guardia aguanta.', hideable=False)
g('clumsy', BODY, N, 4, {'parry_window': -0.2, 'combo_affinity': -1}, 'Clumsy',
  'You trip over your own feet. Taijutsu training will smooth you out.', 'Torpe',
  'Te tropiezas con tus propios pies. El entrenamiento de taijutsu te pulirá.',
  excludes=['double_jointed', 'cat_reflexes'], cure=cure('taijutsu', 10))
g('double_jointed', BODY, P, 5, {'parry_window': 0.15, 'xp_taijutsu': 0.15}, 'Double-jointed',
  'You bend where others snap, and slip out of holds.', 'Hiperlaxo',
  'Te doblas donde otros se rompen y te escapas de los agarres.', excludes=['clumsy'])
g('heavy_sleeper', BODY, M, 5, {'health_regen': 0.06, 'perception': -0.08}, 'Heavy Sleeper',
  'You heal like a log sleeps, and notice about as much.', 'Sueño pesado',
  'Sanas como duerme un tronco, y te enteras de lo mismo.')
g('born_runner', BODY, P, 7, {'start_speed': 2, 'xp_speed': 0.25, 'max_stamina': 10}, 'Born Runner',
  'You were running before you could walk.', 'Corredor nato', 'Corrías antes de saber caminar.', excludes=['bad_knees'])
g('giant_frame', BODY, M, 4, {'max_health': 6, 'start_speed': -2, 'posture': 15}, 'Giant Frame',
  'A head taller than everyone: hard to knock down, slow to get going.', 'Corpulento',
  'Una cabeza más alto que todos: difícil de derribar, lento al arrancar.',
  excludes=['light_frame', 'small_and_quick'], hideable=False)
g('small_and_quick', BODY, M, 5, {'start_speed': 2, 'xp_speed': 0.3, 'damage_taken': 0.05}, 'Small and Quick',
  'Small enough to dart through gaps, light enough to be sent flying.', 'Pequeño y veloz',
  'Lo bastante pequeño para colarte por cualquier hueco y lo bastante ligero para salir volando.',
  excludes=['giant_frame'], hideable=False)
g('high_pain_threshold', BODY, P, 6, {'resolve': 0.2, 'damage_taken': -0.04}, 'High Pain Threshold',
  'You notice the wound after the fight.', 'Alto umbral de dolor', 'Te das cuenta de la herida después de la pelea.')
g('allergies', BODY, N, 4, {'pill_toxicity': 0.3, 'food_power': -0.15}, 'Allergies',
  'Half the pantry makes you sneeze and pills hit you hard.', 'Alergias',
  'Media despensa te hace estornudar y las píldoras te sientan fatal.', excludes=['iron_stomach'])
g('old_injury', BODY, N, 4, {'start_taijutsu': -2, 'posture': -15}, 'An Old Injury',
  'An injury from childhood never quite healed. Building your vitality can finish the job.', 'Una vieja herida',
  'Una herida de la infancia nunca terminó de sanar. Subir tu vitalidad puede terminar el trabajo.',
  cure=cure('vitality', 12))
g('ambidextrous', BODY, P, 5, {'combo_affinity': 1, 'xp_taijutsu': 0.15}, 'Ambidextrous',
  'Either hand will do, so your combos run longer.', 'Ambidiestro', 'Te da igual qué mano usar, así que tus combos duran más.')
g('iron_lungs', BODY, P, 5, {'max_stamina': 15, 'stamina_regen': 0.1}, 'Iron Lungs',
  'You hold your breath and your pace longer than anyone.', 'Pulmones de hierro',
  'Aguantas la respiración y el ritmo más que nadie.', excludes=['weak_lungs'])
g('cat_reflexes', BODY, P, 6, {'parry_window': 0.12, 'start_speed': 1}, 'Cat Reflexes',
  'You move before you think.', 'Reflejos felinos', 'Te mueves antes de pensar.', excludes=['clumsy'])
g('cold_blooded', BODY, M, 5, {'dot_resist': 0.25, 'stamina_regen': -0.1}, 'Cold-blooded',
  'Poison and fire crawl through you slowly, and so does your second wind.', 'Sangre fría',
  'El veneno y el fuego avanzan despacio por tu cuerpo, y tu segundo aliento también.')

# ------------------------------------------------------------------ Chakra
g('chakra_leak', CHAKRA, M, 5, {'chakra_regen': 0.5, 'chakra_beacon': 1.0}, 'Chakra Leak',
  'Your chakra pours back fast, and leaks so loudly that sensors and beasts find you from far away.', 'Fuga de chakra',
  'Tu chakra vuelve rápido y se escapa con tanto ruido que los sensores y las bestias te encuentran desde lejos.')
g('vast_pool', CHAKRA, P, 5, {'max_chakra': 60}, 'Vast Pool',
  'More chakra than your body seems able to hold.', 'Reserva enorme', 'Más chakra del que tu cuerpo parece poder contener.',
  excludes=['thin_coils'])
g('thin_coils', CHAKRA, N, 4, {'max_chakra': -30, 'xp_reserves': -0.2}, 'Thin Coils',
  'Your chakra network is narrow. Training your reserves widens it.', 'Red de chakra estrecha',
  'Tu red de chakra es estrecha. Entrenar tus reservas la ensancha.',
  excludes=['vast_pool', 'overflowing', 'deep_reserves'], cure=cure('reserves', 12))
g('dense_chakra', CHAKRA, M, 6, {'jutsu_power': 0.15, 'jutsu_cost': 0.1}, 'Dense Chakra',
  'Your chakra hits hard and comes out thick: every jutsu costs a little more.', 'Chakra denso',
  'Tu chakra pega fuerte y sale espeso: cada jutsu cuesta un poco más.')
g('smooth_flow', CHAKRA, P, 6, {'jutsu_cost': -0.08, 'chakra_regen': 0.08}, 'Smooth Flow',
  'Chakra moves through you like water through a clean pipe.', 'Flujo suave',
  'El chakra corre por ti como el agua por una tubería limpia.', excludes=['leaky_seals'])
g('nature_child', CHAKRA, P, 6, {'nature_xp': 0.4}, 'Child of Nature',
  'The elements answer you quickly: natures grow faster.', 'Hijo de la naturaleza',
  'Los elementos te responden rápido: tus naturalezas crecen antes.')
g('burns_out', CHAKRA, N, 4, {'strain': 0.25, 'chakra_regen': -0.1}, 'Burns Out',
  'Big jutsu wring you dry. Chakra control training teaches you to hold back.', 'Te agotas',
  'Los jutsu grandes te dejan seco. Entrenar el control de chakra te enseña a contenerte.',
  excludes=['stable_core'], cure=cure('control', 12))
g('elemental_ear', CHAKRA, P, 5, {'nature_xp': 0.25, 'jutsu_power': 0.05}, 'Elemental Ear',
  'You hear the hum in each element and tune your jutsu to it.', 'Oído elemental',
  'Oyes el zumbido de cada elemento y afinas tus jutsu con él.')
g('wild_chakra', CHAKRA, M, 5, {'jutsu_power': 0.2, 'rough_control': 0.25}, 'Wild Chakra',
  'Raw power that doesn\'t like being told what to do.', 'Chakra salvaje',
  'Poder en bruto al que no le gusta que le digan qué hacer.', excludes=['fine_control'])
g('stable_core', CHAKRA, P, 6, {'strain': -0.25, 'jutsu_cost': -0.05}, 'Stable Core',
  'Even your biggest jutsu leave you steady.', 'Núcleo estable', 'Incluso tus jutsu más grandes te dejan firme.',
  excludes=['burns_out'])
g('deep_breather', CHAKRA, P, 6, {'chakra_regen': 0.2, 'stamina_regen': 0.1}, 'Deep Breather',
  'A few slow breaths and you\'re back.', 'Respiración profunda', 'Unas cuantas respiraciones lentas y estás de vuelta.')
g('leaky_seals', CHAKRA, N, 4, {'jutsu_cost': 0.12, 'sealing_cost': 0.2}, 'Leaky Seals',
  'Chakra spills between your fingers as you weave. Control training tightens them.', 'Sellos con fugas',
  'El chakra se escapa entre tus dedos al hacer los sellos. Entrenar el control los ajusta.',
  excludes=['smooth_flow'], cure=cure('control', 10))
g('chakra_taster', CHAKRA, P, 5, {'sensor': 12, 'genjutsu_resist': 0.1}, 'Chakra Taster',
  'You can taste chakra in the air: who is near, and whether it\'s real.', 'Paladar de chakra',
  'Saboreas el chakra en el aire: quién está cerca y si es real.')
g('overflowing', CHAKRA, M, 5, {'max_chakra': 50, 'jutsu_cost': 0.08}, 'Overflowing',
  'So much chakra that holding it back is the hard part.', 'Desbordante',
  'Tanto chakra que lo difícil es contenerlo.', excludes=['thin_coils'])
g('slow_tide', CHAKRA, M, 5, {'max_chakra': 40, 'chakra_regen': -0.2}, 'Slow Tide',
  'A deep well that refills slowly.', 'Marea lenta', 'Un pozo hondo que se llena despacio.', excludes=['quick_tide'])
g('quick_tide', CHAKRA, M, 5, {'chakra_regen': 0.3, 'max_chakra': -20}, 'Quick Tide',
  'A shallow pool that never stays empty for long.', 'Marea rápida', 'Un estanque poco profundo que nunca queda vacío mucho tiempo.',
  excludes=['slow_tide'])
g('gate_born', CHAKRA, M, 3, {'gate_mastery': 0.4, 'max_health': -2}, 'Gate-born',
  'Your inner gates swing open easily, and your body pays for it.', 'Nacido para las puertas',
  'Tus puertas internas se abren con facilidad, y tu cuerpo lo paga.')
g('weak_projection', CHAKRA, N, 4, {'jutsu_power': -0.1, 'mastery': -0.2}, 'Weak Projection',
  'Your jutsu leave your hands half-formed. Control training can sharpen them.', 'Proyección débil',
  'Tus jutsu salen de tus manos a medio formar. Entrenar el control puede afinarlos.', cure=cure('control', 15))
for nature, en, es, en_n, es_n in [('fire', 'Fire Rod', 'Pararrayos de fuego', 'fire', 'fuego'),
                                   ('wind', 'Wind Rod', 'Pararrayos de viento', 'wind', 'viento'),
                                   ('lightning', 'Lightning Rod', 'Pararrayos', 'lightning', 'rayo'),
                                   ('earth', 'Earth Rod', 'Pararrayos de tierra', 'earth', 'tierra'),
                                   ('water', 'Water Rod', 'Pararrayos de agua', 'water', 'agua')]:
    g(nature + '_rod', CHAKRA, M, 3, {'rod_' + nature: 1, 'nature_xp': 0.1}, en,
      f'{en_n.capitalize()} jutsu are drawn to you: you catch about a third of them and throw them back at their caster, '
      f'but the rest hit you harder.', es,
      f'Los jutsu de {es_n} se sienten atraídos por ti: atrapas cerca de un tercio y se los devuelves a quien los lanzó, '
      f'pero el resto te golpea más fuerte.',
      excludes=[n + '_rod' for n in ('fire', 'wind', 'lightning', 'earth', 'water') if n != nature]
      + (['afraid_of_water'] if nature == 'water' else []))

# ------------------------------------------------------------------ Mind
g('photographic_memory', MIND, P, 3, {'photographic_memory': 1, 'xp_control': 0.1}, 'Photographic Memory',
  'Watch the same ordinary jutsu three times and you know it. Slower than an eye, but no eye needed.',
  'Memoria fotográfica',
  'Mira el mismo jutsu corriente tres veces y lo sabrás. Más lento que un ojo, pero sin necesitar ninguno.')
g('analytical', MIND, P, 6, {'mastery': 0.4, 'perception': 0.05}, 'Analytical',
  'You take every jutsu apart until you understand it.', 'Analítico',
  'Desarmas cada jutsu hasta entenderlo.', excludes=['scatterbrained'])
g('daydreamer', MIND, M, 5, {'genjutsu_power': 0.2, 'perception': -0.1}, 'Daydreamer',
  'Your head is full of other worlds: great for illusions, bad for noticing kunai.', 'Soñador',
  'Tu cabeza está llena de otros mundos: genial para las ilusiones, malo para ver venir un kunai.')
g('paranoid', MIND, M, 5, {'perception': 0.15, 'resolve': -0.1}, 'Paranoid',
  'You see every ambush coming, and some that never were.', 'Paranoico',
  'Ves venir cada emboscada, y algunas que nunca existieron.')
g('calm_mind', MIND, P, 6, {'genjutsu_resist': 0.2, 'strain': -0.1}, 'Calm Mind',
  'Still water: illusions slide off it.', 'Mente serena', 'Agua quieta: las ilusiones resbalan por ella.',
  excludes=['fragile_mind'])
g('scatterbrained', MIND, N, 4, {'mastery': -0.3, 'stat_xp': -0.1}, 'Scatterbrained',
  'Lessons go in one ear and out the other. Willpower training can anchor them.', 'Despistado',
  'Las lecciones te entran por un oído y te salen por el otro. Entrenar la voluntad puede anclarlas.',
  excludes=['analytical', 'focused'], cure=cure('willpower', 12))
g('stubborn', MIND, M, 6, {'resolve': 0.3, 'stat_xp': -0.08}, 'Stubborn',
  'You never give up, and never take advice.', 'Terco', 'Nunca te rindes, y nunca aceptas consejos.')
g('quick_wit', MIND, P, 6, {'parry_window': 0.1, 'mastery': 0.2}, 'Quick Wit',
  'You read a move a beat before it comes.', 'Ingenio rápido', 'Lees un movimiento un instante antes de que llegue.')
g('fragile_mind', MIND, N, 4, {'genjutsu_resist': -0.3}, 'Fragile Mind',
  'Illusions take you easily. Willpower training or the mindscape can harden you.', 'Mente frágil',
  'Las ilusiones te atrapan fácil. Entrenar la voluntad o el paisaje mental pueden endurecerte.',
  excludes=['iron_will', 'calm_mind'], cure=cure('willpower', 12))
g('illusion_eye', MIND, P, 5, {'genjutsu_power': 0.25, 'perception': 0.05}, 'Eye for Illusion',
  'You know exactly where a mind will look away.', 'Ojo para la ilusión',
  'Sabes exactamente hacia dónde apartará la mirada una mente.', excludes=['blind'])
g('bookworm', MIND, M, 5, {'xp_control': 0.3, 'xp_taijutsu': -0.2}, 'Bookworm',
  'Scrolls over sparring, every time.', 'Ratón de biblioteca', 'Pergaminos antes que combates, siempre.')
g('battle_reader', MIND, P, 5, {'parry_window': 0.12, 'combo_affinity': 1}, 'Battle Reader',
  'A fight is a conversation and you hear every word.', 'Lector de combate',
  'Una pelea es una conversación y tú oyes cada palabra.')
g('absent_minded', MIND, N, 4, {'jutsu_cost': 0.08, 'mastery': -0.15}, 'Absent-minded',
  'You forget a seal halfway and waste chakra fixing it. Control training helps.', 'Distraído',
  'Olvidas un sello a la mitad y gastas chakra arreglándolo. Entrenar el control ayuda.', cure=cure('control', 10))
g('focused', MIND, P, 6, {'xp_control': 0.25, 'jutsu_power': 0.05}, 'Focused',
  'When you train, nothing else exists.', 'Concentrado', 'Cuando entrenas, no existe nada más.', excludes=['scatterbrained'])
g('nightmares', MIND, N, 4, {'resolve': -0.2, 'health_regen': -0.02}, 'Nightmares',
  'Something chases you every night. The mindscape is where you face it.', 'Pesadillas',
  'Algo te persigue cada noche. En el paisaje mental es donde lo enfrentas.')
g('cold_reader', MIND, P, 5, {'genjutsu_resist': 0.15, 'perception': 0.1}, 'Cold Reader',
  'You read people like scrolls: lies and illusions show.', 'Lector de gente',
  'Lees a la gente como pergaminos: las mentiras y las ilusiones se notan.')
g('obsessive', MIND, M, 5, {'mastery': 0.6, 'stamina_regen': -0.15}, 'Obsessive',
  'You drill one jutsu a thousand times and forget to rest.', 'Obsesivo',
  'Repites un jutsu mil veces y te olvidas de descansar.')

# ------------------------------------------------------------------ Spirit
g('night_born', SPIRIT, M, 4, {'night_born': 1}, 'Night-born',
  'Born under the moon: stronger at night (damage, chakra regen), a little weaker by day.', 'Nacido de noche',
  'Naciste bajo la luna: más fuerte de noche (daño, regeneración de chakra), algo más débil de día.', excludes=['sun_born'])
g('sun_born', SPIRIT, M, 4, {'sun_born': 1}, 'Sun-born',
  'Born at noon: stronger by day (damage, chakra regen), a little weaker at night.', 'Nacido de sol',
  'Naciste a mediodía: más fuerte de día (daño, regeneración de chakra), algo más débil de noche.', excludes=['night_born'])
g('unbreakable', SPIRIT, P, 6, {'resolve': 0.4, 'start_willpower': 2}, 'Unbreakable',
  'They can beat you. They can\'t make you quit.', 'Inquebrantable', 'Pueden vencerte. No pueden hacer que te rindas.',
  excludes=['faint_heart'])
g('faint_heart', SPIRIT, N, 4, {'resolve': -0.25, 'xp_willpower': -0.2}, 'Faint Heart',
  'Your courage fails when it counts. Willpower training builds it back.', 'Corazón débil',
  'Tu valor falla cuando más importa. Entrenar la voluntad lo reconstruye.',
  excludes=['unbreakable', 'dauntless'], cure=cure('willpower', 10))
g('lucky', SPIRIT, P, 6, {'damage_taken': -0.03, 'pill_power': 0.1, 'stat_xp': 0.05}, 'Lucky',
  'Things just go your way a little more often.', 'Afortunado', 'Las cosas te salen bien un poco más a menudo.',
  excludes=['bad_omen', 'cursed_luck'])
g('bad_omen', SPIRIT, N, 4, {'damage_taken': 0.06, 'pill_toxicity': 0.15}, 'Bad Omen',
  'Crows follow you. So does trouble.', 'Mal agüero', 'Los cuervos te siguen. Los problemas también.', excludes=['lucky'])
g('last_breath', SPIRIT, M, 4, {'resolve': 0.5, 'max_health': -2}, 'To the Last Breath',
  'You fight hardest with nothing left, maybe because you so often have nothing left.', 'Hasta el último aliento',
  'Peleas mejor cuando no te queda nada, quizá porque a menudo no te queda nada.')
g('fire_in_the_belly', SPIRIT, P, 6, {'melee_damage': 0.06, 'resolve': 0.2}, 'Fire in the Belly',
  'A fire that pushes every punch.', 'Fuego en las entrañas', 'Un fuego que empuja cada puñetazo.')
g('old_soul', SPIRIT, M, 5, {'xp_willpower': 0.3, 'xp_speed': -0.15}, 'Old Soul',
  'Wise beyond your years, and in no hurry.', 'Alma vieja', 'Sabio para tu edad, y sin ninguna prisa.')
g('spirit_sight', SPIRIT, P, 4, {'sensor': 10, 'genjutsu_resist': 0.15}, 'Spirit Sight',
  'You see the shape of chakra behind things.', 'Vista espiritual', 'Ves la forma del chakra detrás de las cosas.')
g('grudge_keeper', SPIRIT, M, 5, {'melee_damage': 0.1, 'crew_respect': -0.15}, 'Grudge Keeper',
  'You never forget a wrong, and it shows in how you hit.', 'Rencoroso',
  'Nunca olvidas una ofensa, y se nota en cómo golpeas.')
g('serene', SPIRIT, P, 6, {'chakra_regen': 0.12, 'strain': -0.1}, 'Serene',
  'Calm settles on you, and chakra settles with it.', 'Sereno', 'La calma se posa en ti, y el chakra con ella.',
  excludes=['restless'])
g('restless', SPIRIT, M, 5, {'stamina_regen': 0.2, 'chakra_regen': -0.1}, 'Restless',
  'You can\'t sit still, so your body is always ready and your chakra never settles.', 'Inquieto',
  'No puedes quedarte quieto: tu cuerpo siempre está listo y tu chakra nunca se asienta.', excludes=['serene'])
g('haunted', SPIRIT, N, 4, {'genjutsu_resist': -0.15, 'resolve': -0.1}, 'Haunted',
  'Something follows you from your past. The mindscape is where you face it.', 'Atormentado',
  'Algo te sigue desde tu pasado. En el paisaje mental es donde lo enfrentas.')
g('dauntless', SPIRIT, P, 6, {'posture': 15, 'resolve': 0.2}, 'Dauntless',
  'You walk toward the danger.', 'Intrépido', 'Caminas hacia el peligro.', excludes=['faint_heart'])
g('hemophobia', SPIRIT, N, 4, {'hemophobia': 1}, 'Hemophobia',
  'The sight of your own blood can freeze you for a moment. Willpower training helps you push through.', 'Hemofobia',
  'Ver tu propia sangre puede paralizarte un momento. Entrenar la voluntad te ayuda a superarlo.',
  cure=cure('willpower', 15))
g('afraid_of_water', SPIRIT, N, 4, {'water_fear': 1}, 'Afraid of Water',
  'In water you go weak and slow. Willpower training can calm the fear.', 'Miedo al agua',
  'En el agua te vuelves débil y lento. Entrenar la voluntad puede calmar el miedo.',
  excludes=['water_rod'], hideable=False, cure=cure('willpower', 12))

# ------------------------------------------------------------------ Social
g('beast_tongue', SOCIAL, P, 3, {'beast_tongue': 1, 'beast_bond': 0.3}, 'Beast Tongue',
  'You understand animals. Sneak and use one with an empty hand to hear what it says (and what danger it smells).',
  'Lengua de bestia',
  'Entiendes a los animales. Agáchate y usa uno con la mano vacía para oír lo que dice (y qué peligro huele).')
g('charming', SOCIAL, P, 6, {'crew_respect': 0.35}, 'Charming',
  'People like you before you open your mouth.', 'Encantador', 'Le caes bien a la gente antes de abrir la boca.',
  excludes=['abrasive', 'shy'])
g('lone_wolf', SOCIAL, M, 5, {'crew_respect': -0.3, 'stat_xp': 0.12}, 'Lone Wolf',
  'You train better alone, and people can tell.', 'Lobo solitario', 'Entrenas mejor solo, y la gente lo nota.',
  excludes=['born_leader', 'natural_teacher'])
g('natural_teacher', SOCIAL, P, 5, {'crew_respect': 0.25, 'mastery': 0.15}, 'Natural Teacher',
  'Explaining a jutsu makes you understand it twice.', 'Maestro nato',
  'Explicar un jutsu hace que lo entiendas el doble.', excludes=['lone_wolf'])
g('abrasive', SOCIAL, N, 4, {'crew_respect': -0.35}, 'Abrasive',
  'You rub everyone the wrong way. Years of discipline can sand you down.', 'Áspero',
  'A todo el mundo le caes mal. Años de disciplina pueden limarte.', excludes=['charming'], cure=cure('any', 20))
g('street_smart', SOCIAL, P, 6, {'food_power': 0.15, 'perception': 0.05}, 'Street Smart',
  'You know where to eat, where to hide and who to watch.', 'Pícaro de calle',
  'Sabes dónde comer, dónde esconderte y a quién vigilar.')
g('animal_magnet', SOCIAL, P, 5, {'beast_bond': 0.5}, 'Animal Magnet',
  'Animals follow you home.', 'Imán de animales', 'Los animales te siguen a casa.')
g('inspiring', SOCIAL, P, 5, {'resolve': 0.15, 'crew_respect': 0.2}, 'Inspiring',
  'Others fight harder next to you.', 'Inspirador', 'Los demás pelean mejor a tu lado.')
g('shy', SOCIAL, N, 4, {'crew_respect': -0.2, 'resolve': -0.1}, 'Shy',
  'You go quiet around others. Any steady training builds your confidence.', 'Tímido',
  'Te callas cuando hay gente. Cualquier entrenamiento constante te da confianza.', excludes=['charming'],
  cure=cure('any', 15))
g('loyal_heart', SOCIAL, P, 6, {'crew_respect': 0.3, 'resolve': 0.1}, 'Loyal Heart',
  'You never leave a friend behind, and they know it.', 'Corazón leal',
  'Nunca dejas atrás a un amigo, y ellos lo saben.')
g('show_off', SOCIAL, M, 5, {'melee_damage': 0.08, 'damage_taken': 0.05}, 'Show-off',
  'Flashy, loud and wide open.', 'Fanfarrón', 'Llamativo, ruidoso y completamente expuesto.')
g('peacemaker', SOCIAL, M, 5, {'crew_respect': 0.3, 'melee_damage': -0.08}, 'Peacemaker',
  'You would rather talk, and it shows in your punches.', 'Pacificador',
  'Prefieres hablar, y se nota en tus puñetazos.')
g('feared', SOCIAL, M, 4, {'crew_respect': -0.2, 'posture': 20, 'melee_damage': 0.05}, 'Feared',
  'People step aside when you pass, friends included.', 'Temido',
  'La gente se aparta cuando pasas, amigos incluidos.')
g('pack_leader', SOCIAL, P, 4, {'beast_bond': 0.3, 'crew_respect': 0.15}, 'Pack Leader',
  'Beasts and people fall in behind you.', 'Líder de manada', 'Bestias y personas se ponen detrás de ti.')

# ------------------------------------------------------------------ Craft
g('steady_hands', CRAFT, P, 6, {'sealing_power': 0.2, 'medical_power': 0.1}, 'Steady Hands',
  'Your brush and your scalpel never shake.', 'Manos firmes', 'Tu pincel y tu bisturí nunca tiemblan.',
  excludes=['clumsy_fingers'])
g('herbalist', CRAFT, P, 6, {'pharmacology_xp': 0.5, 'pill_power': 0.1}, 'Herbalist',
  'You know every leaf on the path and what it does.', 'Herbolario',
  'Conoces cada hoja del camino y para qué sirve.', excludes=['pill_sensitive'])
g('born_cook', CRAFT, P, 6, {'food_power': 0.5}, 'Born Cook',
  'Food you touch feeds twice as well.', 'Cocinero nato', 'La comida que tocas alimenta el doble.')
g('seal_scribe', CRAFT, P, 5, {'sealing_power': 0.3, 'sealing_cost': -0.15}, 'Seal Scribe',
  'Your seals come out clean and strong.', 'Escriba de sellos', 'Tus sellos salen limpios y fuertes.',
  excludes=['clumsy_fingers'])
g('clumsy_fingers', CRAFT, N, 4, {'sealing_cost': 0.25, 'sealing_power': -0.15}, 'Clumsy Fingers',
  'Ink smudges, seals misfire. Control training steadies your fingers.', 'Dedos torpes',
  'La tinta se corre, los sellos fallan. Entrenar el control te afina los dedos.',
  excludes=['steady_hands', 'seal_scribe'], cure=cure('control', 12))
g('medic_instinct', CRAFT, P, 5, {'medical_power': 0.25, 'xp_control': 0.1}, 'Medic\'s Instinct',
  'You know where it hurts before they tell you.', 'Instinto médico', 'Sabes dónde duele antes de que te lo digan.')
g('tinkerer', CRAFT, P, 5, {'mastery': 0.2, 'pharmacology_xp': 0.2}, 'Tinkerer',
  'You take things apart to see how they work, jutsu included.', 'Manitas',
  'Desarmas las cosas para ver cómo funcionan, jutsu incluidos.')
g('hardened_liver', CRAFT, M, 5, {'pill_toxicity': -0.35, 'food_power': -0.1}, 'Hardened Liver',
  'Pills barely poison you, and food barely fills you.', 'Hígado curtido',
  'Las píldoras apenas te envenenan, y la comida apenas te llena.', excludes=['pill_sensitive'])
g('weapon_feel', CRAFT, P, 6, {'melee_damage': 0.08, 'parry_window': 0.08}, 'Feel for Weapons',
  'Any blade feels like part of your arm.', 'Mano para las armas', 'Cualquier hoja se siente como parte de tu brazo.')
g('pill_sensitive', CRAFT, N, 4, {'pill_toxicity': 0.3, 'pill_power': -0.1}, 'Pill-sensitive',
  'Pills hit your body hard and help it little. A stronger body takes them better.', 'Sensible a las píldoras',
  'Las píldoras te sientan fatal y ayudan poco. Un cuerpo más fuerte las tolera mejor.',
  excludes=['herbalist', 'hardened_liver', 'pill_prodigy'], cure=cure('vitality', 12))
g('trap_sense', CRAFT, P, 5, {'perception': 0.1, 'sensor': 6}, 'Trap Sense',
  'Tripwires and hidden tags itch at the back of your neck.', 'Olfato para trampas',
  'Los cables trampa y las etiquetas ocultas te dan un picor en la nuca.')
g('patient_crafter', CRAFT, M, 5, {'mastery': 0.3, 'xp_speed': -0.1}, 'Patient Crafter',
  'Slow hands, perfect work.', 'Artesano paciente', 'Manos lentas, trabajo perfecto.')

# ------------------------------------------------------------------ Quirks
g('blind', QUIRK, M, 2, {'blind': 1, 'sensor': 20, 'genjutsu_resist': 0.2, 'perception': -0.15}, 'Blind',
  'You were born without sight. Eye genjutsu can\'t catch you and you sense chakra far away, but you read moves a beat late.',
  'Ciego',
  'Naciste sin vista. Los genjutsu oculares no te atrapan y sientes el chakra desde lejos, pero lees los movimientos tarde.',
  excludes=['keen_eyes', 'illusion_eye'], hideable=False)
g('cant_swim', QUIRK, N, 4, {'cant_swim': 1}, 'Can\'t Swim',
  'You sink like a stone and run out of air twice as fast. Speed training can teach you to swim.', 'No sabes nadar',
  'Te hundes como una piedra y te quedas sin aire el doble de rápido. Entrenar la velocidad puede enseñarte a nadar.',
  hideable=False, cure=cure('speed', 10))
g('sleepwalker', QUIRK, M, 4, {'stamina_regen': 0.15, 'perception': -0.08}, 'Sleepwalker',
  'You train in your sleep (or so they say) and wake up tired of noticing things.', 'Sonámbulo',
  'Entrenas dormido (eso dicen) y despiertas sin ganas de fijarte en nada.')
g('left_handed', QUIRK, P, 6, {'parry_window': 0.08, 'combo_affinity': 1}, 'Left-handed',
  'Your blows come from the side nobody expects.', 'Zurdo', 'Tus golpes llegan por el lado que nadie espera.',
  hideable=False)
g('chakra_hiccups', QUIRK, N, 4, {'jutsu_cost': 0.06}, 'Chakra Hiccups',
  'Your chakra hiccups mid-jutsu. Control training settles it.', 'Hipo de chakra',
  'Tu chakra tiene hipo en medio de un jutsu. Entrenar el control lo calma.', cure=cure('control', 8))
g('storm_born', QUIRK, M, 3, {'lightning_weakness': -0.3, 'wind_weakness': -0.3, 'fire_weakness': 0.15}, 'Storm-born',
  'Born in a storm: lightning and wind barely bite, but fire does.', 'Nacido en la tormenta',
  'Naciste en una tormenta: el rayo y el viento apenas te hacen daño, pero el fuego sí.')
g('fire_touched', QUIRK, M, 3, {'fire_weakness': -0.4, 'wind_weakness': 0.2}, 'Fire-touched',
  'Fire is an old friend; wind is not.', 'Tocado por el fuego', 'El fuego es un viejo amigo; el viento no.')
g('sweet_tooth', QUIRK, M, 5, {'food_power': 0.3, 'max_stamina': -5}, 'Sweet Tooth',
  'Sweets give you everything, and you are always a little out of breath.', 'Goloso',
  'Los dulces te dan la vida, y siempre andas algo corto de aliento.')
g('insomniac', QUIRK, M, 5, {'perception': 0.1, 'health_regen': -0.03}, 'Insomniac',
  'Awake when everyone sleeps: you notice everything and never rest.', 'Insomne',
  'Despierto cuando todos duermen: te fijas en todo y nunca descansas.', excludes=['heavy_sleeper'])
g('strange_luck', QUIRK, M, 5, {'stat_xp': 0.15, 'damage_taken': 0.04}, 'Strange Luck',
  'Strange things happen around you: some teach you, some hurt.', 'Suerte extraña',
  'Te pasan cosas raras: algunas te enseñan, otras duelen.')
g('second_wind', QUIRK, P, 6, {'stamina_regen': 0.25}, 'Second Wind',
  'Just when you should drop, you get going again.', 'Segundo aliento',
  'Justo cuando deberías caer, vuelves a arrancar.')
g('hot_hands', QUIRK, M, 4, {'medical_power': -0.15, 'melee_damage': 0.1}, 'Hot Hands',
  'Your hands burn: great for punching, bad for healing.', 'Manos calientes',
  'Tus manos queman: geniales para golpear, malas para curar.')
g('echo_seals', QUIRK, P, 3, {'mastery': 0.3, 'sealing_power': 0.1}, 'Echo Seals',
  'Your seals hum a moment after you weave them, and you learn from the echo.', 'Sellos con eco',
  'Tus sellos zumban un momento después de hacerlos, y aprendes del eco.')

# ------------------------------------------------------------------ the older 38: families and cures
OLD = {
    'awakened_blood': SPIRIT, 'born_leader': SOCIAL, 'cell_affinity': BODY, 'chakra_sensor': CHAKRA,
    'chimeric_flesh': BODY, 'cursed_luck': SPIRIT, 'deep_genome': BODY, 'deep_reserves': CHAKRA, 'easygoing': SPIRIT,
    'fine_control': CHAKRA, 'fleet_footed': BODY, 'fragile_genome': BODY, 'frail_but_precise': BODY,
    'genjutsu_talent': MIND, 'glass_jaw': BODY, 'glutton': BODY, 'healing_hands': CRAFT, 'heavy_handed': BODY,
    'hot_blooded': SPIRIT, 'iron_will': SPIRIT, 'keen_eyes': MIND, 'kindred_spirit': SOCIAL, 'late_bloomer': QUIRK,
    'natural_sealer': CRAFT, 'pill_prodigy': CRAFT, 'prodigy': MIND, 'quick_expression': BODY, 'quick_learner': MIND,
    'quick_recovery': BODY, 'sealless': CHAKRA, 'shaky_control': CHAKRA, 'sickly': BODY, 'stable_genome': BODY,
    'strategist': MIND, 'stubborn_body': BODY, 'taijutsu_genius': BODY, 'tough_as_nails': BODY, 'volatile_genome': BODY,
}
OLD_CURES = {'glass_jaw': cure('durability', 12), 'shaky_control': cure('control', 12), 'sickly': cure('vitality', 15)}
OLD_WEIGHTS = {'sealless': 0}  # the owner's answer: no Seal-less gift (the file stays for old saves)

FAMILY_NAMES = {
    BODY: ('Body', 'Cuerpo'), CHAKRA: ('Chakra', 'Chakra'), MIND: ('Mind', 'Mente'), SPIRIT: ('Spirit', 'Espíritu'),
    SOCIAL: ('Social', 'Social'), CRAFT: ('Craft', 'Oficio'), QUIRK: ('Quirk', 'Rareza'),
}


def gift_json(gift):
    out = {'kind': gift['kind'], 'weight': gift['weight'], 'family': gift['family'], 'modifiers': gift['mods']}
    if gift['excludes']:
        out['excludes'] = gift['excludes']
    if not gift['hideable']:
        out['hideable'] = False
    if gift['cure']:
        out['cure'] = gift['cure']
    return out


def main():
    ids = [x['id'] for x in GIFTS]
    dupes = {i for i in ids if ids.count(i) > 1}
    clash = [i for i in ids if i in OLD]
    if dupes or clash:
        sys.exit(f'duplicate gift ids: {sorted(dupes)} {clash}')
    total = len(GIFTS) + len(OLD)
    kinds = {}
    old_kinds = {}
    for name in OLD:
        with open(os.path.join(TRAITS, name + '.json')) as f:
            k = json.load(f).get('kind', 'positive')
        if OLD_WEIGHTS.get(name, 1) > 0:
            old_kinds[k] = old_kinds.get(k, 0) + 1
    for x in GIFTS:
        kinds[x['kind']] = kinds.get(x['kind'], 0) + 1
    all_kinds = {k: kinds.get(k, 0) + old_kinds.get(k, 0) for k in (P, M, N)}
    rolled = total - sum(1 for w in OLD_WEIGHTS.values() if w == 0)
    print(f'{len(GIFTS)} new + {len(OLD)} older = {total} gifts and flaws ({rolled} can be rolled); '
          f'kinds {all_kinds} (mixed {all_kinds[M] / rolled:.0%})')
    fams = {}
    for x in GIFTS:
        fams[x['family']] = fams.get(x['family'], 0) + 1
    for k, v in OLD.items():
        fams[v] = fams.get(v, 0) + 1
    print('families:', fams)
    known = set(ids) | set(OLD)
    for x in GIFTS:
        for e in x['excludes']:
            if e not in known:
                sys.exit(f'{x["id"]} excludes an unknown gift: {e}')
    if '--check' in sys.argv:
        return
    for x in GIFTS:
        with open(os.path.join(TRAITS, x['id'] + '.json'), 'w') as f:
            json.dump(gift_json(x), f, indent=2, ensure_ascii=False)
            f.write('\n')
    for name, family in OLD.items():
        p = os.path.join(TRAITS, name + '.json')
        with open(p) as f:
            data = json.load(f)
        data['family'] = family
        if name in OLD_CURES:
            data['cure'] = OLD_CURES[name]
        if name in OLD_WEIGHTS:
            data['weight'] = OLD_WEIGHTS[name]
        with open(p, 'w') as f:
            json.dump(data, f, indent=2, ensure_ascii=False)
            f.write('\n')
    lang = {}
    for x in GIFTS:
        lang[f'talent.noirm.{x["id"]}'] = [x['en'], x['es']]
        lang[f'talent.noirm.{x["id"]}.desc'] = [x['en_desc'], x['es_desc']]
    for fam, (en, es) in FAMILY_NAMES.items():
        lang[f'gift.noirm.family.{fam}'] = [en, es]
    with tempfile.NamedTemporaryFile('w', suffix='.json', delete=False, encoding='utf-8') as tmp:
        json.dump(lang, tmp, ensure_ascii=False)
        name = tmp.name
    try:
        subprocess.run([sys.executable, os.path.join(ROOT, 'tools/dev/lang.py'), 'add-file', name], check=True)
    finally:
        os.unlink(name)
    print(f'wrote {len(GIFTS)} gift files, patched {len(OLD)}, {len(lang)} lang keys')


if __name__ == '__main__':
    main()
