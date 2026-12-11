#!/usr/bin/env python3
"""Trait growth (docs/WAVE_UNIQUE_RUNS.md, wave 5): writes the combination gifts and the "overcome" gifts (flaws that
flipped) into data/noirm/traits/, the growth rules into data/noirm/trait_growth/rules.json, and every name and
description into the three lang files.

    python3 tools/traitgen/gen_growth.py          # write everything
    python3 tools/traitgen/gen_growth.py --check  # check the recipes, print counts only

The tables below are the source of truth for the files they list: change them here and rerun (never hand-edit those
JSON files). Combination and overcome gifts have weight 0: nobody is born with them.
"""
import json
import os
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
TRAITS = os.path.join(ROOT, 'src/main/resources/data/noirm/traits')
GROWTH = os.path.join(ROOT, 'src/main/resources/data/noirm/trait_growth')
BODY, CHAKRA, MIND, SPIRIT, SOCIAL, CRAFT, QUIRK = 'body', 'chakra', 'mind', 'spirit', 'social', 'craft', 'quirk'

# ------------------------------------------------------------------ the numbers (owner tuning: docs/TUNING.md)
RULES = {
    # growth points for tiers II, III, IV and V (V also needs a master's lesson)
    'thresholds': [30, 90, 200, 400],
    # what each tier multiplies a gift's good modifiers by (I..V); costs never grow
    'scales': [1.0, 1.25, 1.5, 1.8, 2.25],
    # growth points per stat point gained: gifts of a family linked to the stat, every other gift
    'linked_points': 2,
    'other_points': 1,
    'family_stats': {
        BODY: ['taijutsu', 'speed', 'vitality', 'durability'],
        CHAKRA: ['reserves', 'control'],
        MIND: ['control', 'willpower'],
        SPIRIT: ['willpower', 'vitality'],
    },
    # a death knocks one gift of tier II+ down a tier this often
    'lose_chance': 0.02,
    # a master raises a gift once it has this share of the growth toward its next tier (V: all of it)
    'master_share': 0.5,
    # the families each master can raise
    'masters': {
        'might_guy': [BODY, SPIRIT], 'kakashi': [MIND, CRAFT], 'medic_tsubaki': [CRAFT, BODY],
        'jiraiya': [SOCIAL, SPIRIT, CHAKRA], 'orochimaru': [BODY, CHAKRA], 'scholar_rensai': [MIND, CRAFT],
        'shibi': [MIND, CHAKRA], 'stone_hermit': [SPIRIT, CHAKRA], 'taiko': [SPIRIT, MIND], 'amado': [CRAFT, BODY],
    },
    'flips': {},
}
# the price of a master's "Raise a gift" lesson (written into data/noirm/masters/<id>.json by add_master_lessons)
MASTER_PRICES = {'might_guy': 600, 'kakashi': 900, 'medic_tsubaki': 700, 'jiraiya': 1200, 'orochimaru': 1500,
                 'scholar_rensai': 600, 'shibi': 700, 'stone_hermit': 800, 'taiko': 800, 'amado': 1000}

GIFTS = []


def gift(id, family, mods, en, en_desc, es, es_desc, recipe=None, nature=None, flips=None):
    GIFTS.append(dict(id=id, family=family, mods=mods, en=en, en_desc=en_desc, es=es, es_desc=es_desc,
                      recipe=recipe or {}, nature=nature, flips=flips))
    if flips:
        RULES['flips'][flips] = id


# ------------------------------------------------------------------ flaws overcome (30)
gift('blunt_honesty', SOCIAL, {'crew_respect': 0.2, 'resolve': 0.1}, 'Blunt Honesty',
     'You learned to say hard things kindly. People trust your word now.', 'Franqueza',
     'Aprendiste a decir cosas duras con cuidado. Ahora la gente confía en tu palabra.', flips='abrasive')
gift('present_mind', MIND, {'mastery': 0.2, 'jutsu_cost': -0.04}, 'Present Mind',
     'Your thoughts used to drift. Now they stay exactly where the fight is.', 'Mente presente',
     'Tus pensamientos solían divagar. Ahora se quedan justo donde está la pelea.', flips='absent_minded')
gift('tide_tamer', SPIRIT, {'stamina_regen': 0.1, 'resolve': 0.15}, 'Tide-Tamer',
     'The water that once froze you is just water now, and you breathe easy in it.', 'Domador de mareas',
     'El agua que antes te paralizaba ahora es solo agua, y respiras tranquilo en ella.', flips='afraid_of_water')
gift('clean_blood', BODY, {'pill_toxicity': -0.15, 'dot_resist': 0.1}, 'Clean Blood',
     'Your body made peace with what it used to fight: pills and poisons pass through you cleanly.', 'Sangre limpia',
     'Tu cuerpo hizo las paces con lo que antes combatía: píldoras y venenos te atraviesan limpiamente.', flips='allergies')
gift('spring_legs', BODY, {'xp_speed': 0.25, 'parry_window': 0.05}, 'Spring Legs',
     'The knees that held you back are the strongest part of you now.', 'Piernas de resorte',
     'Las rodillas que te frenaban ahora son lo más fuerte de ti.', flips='bad_knees')
gift('omen_breaker', SPIRIT, {'damage_taken': -0.04, 'resolve': 0.1}, 'Omen Breaker',
     'They said you were born under a bad sign. You broke it.', 'Rompepresagios',
     'Decían que naciste bajo un mal signo. Lo rompiste.', flips='bad_omen')
gift('quick_clot', BODY, {'dot_resist': 0.25, 'health_regen': 0.03}, 'Quick Clot',
     'Your blood learned to stay where it belongs.', 'Coágulo rápido',
     'Tu sangre aprendió a quedarse donde debe.', flips='bleeder')
gift('slow_burn', CHAKRA, {'strain': -0.15, 'chakra_regen': 0.1}, 'Slow Burn',
     'You used to flare out. Now you burn low, long and steady.', 'Combustión lenta',
     'Antes te apagabas de golpe. Ahora ardes bajo, largo y constante.', flips='burns_out')
gift('strong_swimmer', QUIRK, {'stamina_regen': 0.1, 'max_stamina': 10}, 'Strong Swimmer',
     'You once sank like a stone. Now the current carries you.', 'Gran nadador',
     'Antes te hundías como una piedra. Ahora la corriente te lleva.', flips='cant_swim')
gift('steady_pulse', QUIRK, {'jutsu_cost': -0.05, 'mastery': 0.1}, 'Steady Pulse',
     'The hiccups in your chakra smoothed into a heartbeat you can count on.', 'Pulso firme',
     'El hipo de tu chakra se volvió un latido con el que puedes contar.', flips='chakra_hiccups')
gift('hard_won_grace', BODY, {'parry_window': 0.12, 'combo_affinity': 1}, 'Hard-Won Grace',
     'Every fall taught you where your feet go. Now you move like water.', 'Gracia ganada',
     'Cada caída te enseñó dónde van tus pies. Ahora te mueves como el agua.', flips='clumsy')
gift('patient_fingers', CRAFT, {'sealing_power': 0.15, 'sealing_cost': -0.15}, 'Patient Fingers',
     'Fingers that fumbled every seal now draw them slow and perfect.', 'Dedos pacientes',
     'Los dedos que fallaban cada sello ahora los trazan lentos y perfectos.', flips='clumsy_fingers')
gift('brave_heart', SPIRIT, {'resolve': 0.3, 'xp_willpower': 0.15}, 'Brave Heart',
     'You know fear better than anyone, and you walk into it anyway.', 'Corazón valiente',
     'Conoces el miedo mejor que nadie, y aun así caminas hacia él.', flips='faint_heart')
gift('settled_genome', BODY, {'gene_glitch': -0.3, 'gene_rejection': -0.1}, 'Settled Genome',
     'Your restless blood finally found its shape.', 'Genoma asentado',
     'Tu sangre inquieta por fin encontró su forma.', flips='fragile_genome')
gift('tempered_mind', MIND, {'genjutsu_resist': 0.25, 'strain': -0.05}, 'Tempered Mind',
     'Illusions broke you so many times that your mind set like steel.', 'Mente templada',
     'Las ilusiones te rompieron tantas veces que tu mente se templó como el acero.', flips='fragile_mind')
gift('mended_bones', BODY, {'damage_taken': -0.05, 'max_health': 2}, 'Mended Bones',
     'Every break healed thicker than before.', 'Huesos soldados',
     'Cada fractura sanó más gruesa que antes.', flips='glass_bones')
gift('iron_jaw', BODY, {'posture': 25, 'damage_taken': -0.03}, 'Iron Jaw',
     'You took so many hits on the chin that it stopped noticing.', 'Mandíbula de hierro',
     'Recibiste tantos golpes en el mentón que dejó de notarlos.', flips='glass_jaw')
gift('ghost_friend', SPIRIT, {'genjutsu_resist': 0.15, 'sensor': 8}, 'Ghost-Friend',
     'The things that haunted you became company. They whisper who is near.', 'Amigo de fantasmas',
     'Lo que te atormentaba se volvió compañía. Te susurran quién está cerca.', flips='haunted')
gift('steel_nerves', SPIRIT, {'resolve': 0.2, 'melee_damage': 0.04}, 'Steel Nerves',
     'Blood used to freeze you. Now the sight of it only sharpens you.', 'Nervios de acero',
     'La sangre antes te paralizaba. Ahora verla solo te afila.', flips='hemophobia')
gift('tight_seals', CHAKRA, {'jutsu_cost': -0.06, 'sealing_cost': -0.12}, 'Tight Seals',
     'The leaks are closed. Not a drop of chakra goes astray.', 'Sellos herméticos',
     'Las fugas están cerradas. Ni una gota de chakra se pierde.', flips='leaky_seals')
gift('dream_walker', MIND, {'resolve': 0.15, 'health_regen': 0.02}, 'Dream Walker',
     'You faced your nightmares until they faced you. Now you rest like a stone.', 'Caminante de sueños',
     'Enfrentaste tus pesadillas hasta que ellas te enfrentaron. Ahora descansas como una piedra.', flips='nightmares')
gift('scar_tissue', BODY, {'posture': 15, 'damage_taken': -0.03}, 'Scar Tissue',
     'The old wound closed into armour.', 'Tejido cicatrizado',
     'La vieja herida se cerró como una armadura.', flips='old_injury')
gift('pill_wise', CRAFT, {'pill_power': 0.12, 'pill_toxicity': -0.15}, 'Pill-Wise',
     'Years of bad reactions taught you exactly how much, and when.', 'Sabio de píldoras',
     'Años de malas reacciones te enseñaron exactamente cuánto y cuándo.', flips='pill_sensitive')
gift('many_minds', MIND, {'mastery': 0.15, 'stat_xp': 0.05, 'perception': 0.06}, 'Many Minds',
     'Your scattered attention became a wide one: you notice everything at once.', 'Muchas mentes',
     'Tu atención dispersa se volvió amplia: lo notas todo a la vez.', flips='scatterbrained')
gift('hard_earned_control', CHAKRA, {'jutsu_cost': -0.08, 'xp_control': 0.2}, 'Hard-Earned Control',
     'Control you had to fight for, and will never lose.', 'Control ganado',
     'Un control por el que tuviste que pelear, y que nunca perderás.', flips='shaky_control')
gift('quiet_strength', SOCIAL, {'resolve': 0.15, 'perception': 0.05}, 'Quiet Strength',
     'You still speak little, but when you do, everyone listens.', 'Fuerza tranquila',
     'Sigues hablando poco, pero cuando lo haces, todos escuchan.', flips='shy')
gift('survivor', BODY, {'max_health': 3, 'dot_resist': 0.2, 'health_regen': 0.02}, 'Survivor',
     'The sickly child outlived every fever. Nothing takes you down easily now.', 'Superviviente',
     'El niño enfermizo sobrevivió a cada fiebre. Ahora nada te derriba fácilmente.', flips='sickly')
gift('stretched_coils', CHAKRA, {'max_chakra': 30, 'xp_reserves': 0.2}, 'Stretched Coils',
     'Your thin coils stretched under years of strain and kept growing.', 'Canales estirados',
     'Tus canales delgados se estiraron con años de esfuerzo y siguieron creciendo.', flips='thin_coils')
gift('bellows_chest', BODY, {'max_stamina': 15, 'stamina_regen': 0.15}, 'Bellows Chest',
     'The weak lungs turned into a forge bellows.', 'Pecho de fuelle',
     'Los pulmones débiles se volvieron un fuelle de forja.', flips='weak_lungs')
gift('focused_projection', CHAKRA, {'jutsu_power': 0.08, 'mastery': 0.1}, 'Focused Projection',
     'Your jutsu used to fizzle out. Now every one lands exactly as you meant it.', 'Proyección enfocada',
     'Tus jutsu solían apagarse. Ahora cada uno llega justo como querías.', flips='weak_projection')

# ------------------------------------------------------------------ combinations (rare recipes)
gift('two_blades_one_mind', BODY, {'melee_damage': 0.12, 'parry_window': 0.1, 'combo_affinity': 1}, 'Two Blades, One Mind',
     'Both hands, any weapon, no hesitation.', 'Dos hojas, una mente', 'Ambas manos, cualquier arma, sin dudar.',
     recipe={'ambidextrous': 3, 'weapon_feel': 2})
gift('iron_body', BODY, {'damage_taken': -0.08, 'posture': 20, 'dot_resist': 0.1}, 'Iron Body',
     'Skin like hide and bones like nails: blows simply stop on you.', 'Cuerpo de hierro',
     'Piel como cuero y huesos como clavos: los golpes simplemente se detienen en ti.',
     recipe={'thick_skin': 3, 'tough_as_nails': 3})
gift('wind_runner', BODY, {'xp_speed': 0.3, 'max_stamina': 15, 'parry_window': 0.05}, 'Wind Runner',
     'You run like the wind owes you money.', 'Corredor del viento', 'Corres como si el viento te debiera dinero.',
     recipe={'fleet_footed': 3, 'born_runner': 2})
gift('bottomless_lungs', BODY, {'max_stamina': 30, 'stamina_regen': 0.2}, 'Bottomless Lungs',
     'Others stop for breath. You never seem to need it.', 'Pulmones sin fondo',
     'Los demás paran a respirar. Tú nunca pareces necesitarlo.', recipe={'tireless': 3, 'iron_lungs': 2})
gift('rubber_body', BODY, {'parry_window': 0.15, 'damage_taken': -0.03}, 'Rubber Body',
     'You bend where others break, and spring back.', 'Cuerpo de goma',
     'Te doblas donde otros se rompen, y vuelves como un resorte.', recipe={'double_jointed': 2, 'cat_reflexes': 3})
gift('regenerator', BODY, {'health_regen': 0.12, 'dot_resist': 0.15}, 'Regenerator',
     'Wounds close while you watch.', 'Regenerador', 'Las heridas se cierran mientras miras.',
     recipe={'fast_healer': 3, 'quick_recovery': 2})
gift('mountain_stance', BODY, {'posture': 40, 'guard': 0.1}, 'Mountain Stance',
     'Planted, you are a mountain: nothing moves you.', 'Postura de montaña',
     'Plantado, eres una montaña: nada te mueve.', recipe={'bull_neck': 3, 'broad_shoulders': 2})
gift('furnace_belly', BODY, {'food_power': 0.3, 'health_regen': 0.04, 'max_stamina': 10}, 'Furnace Belly',
     'Everything you eat turns straight into fight.', 'Estómago de horno',
     'Todo lo que comes se convierte directo en pelea.', recipe={'glutton': 2, 'iron_stomach': 2})
gift('taijutsu_monster', BODY, {'melee_damage': 0.15, 'xp_taijutsu': 0.3, 'posture': 15}, 'Taijutsu Monster',
     'No jutsu, no problem. Your fists are enough.', 'Monstruo del taijutsu',
     'Sin jutsu, no hay problema. Tus puños bastan.', recipe={'taijutsu_genius': 4, 'stubborn_body': 2})
gift('living_wall', BODY, {'damage_taken': -0.06, 'resolve': 0.15}, 'Living Wall',
     'You stand between your friends and harm, and you do not fall.', 'Muro viviente',
     'Te pones entre tus amigos y el daño, y no caes.', recipe={'high_pain_threshold': 3, 'thick_skin': 2})
gift('beast_blood', BODY, {'gene_expression': 0.2, 'gene_rejection': -0.15, 'health_regen': 0.03}, 'Beast Blood',
     'Foreign cells take to you like they were always yours.', 'Sangre de bestia',
     'Las células ajenas se adaptan a ti como si siempre hubieran sido tuyas.',
     recipe={'cell_affinity': 3, 'stable_genome': 2})
gift('endless_well', CHAKRA, {'max_chakra': 80, 'chakra_regen': 0.1}, 'Endless Well',
     'People feel your reserves from across a field.', 'Pozo sin fin',
     'La gente siente tus reservas desde el otro lado del campo.', recipe={'vast_pool': 3, 'deep_reserves': 3})
gift('silk_flow', CHAKRA, {'jutsu_cost': -0.12, 'mastery': 0.15}, 'Silk Flow',
     'Your chakra moves like silk through your hands: nothing wasted, nothing rough.', 'Flujo de seda',
     'Tu chakra se mueve como seda entre tus manos: nada se pierde, nada es áspero.',
     recipe={'smooth_flow': 3, 'fine_control': 3})
gift('living_radar', CHAKRA, {'sensor': 20, 'perception': 0.08, 'genjutsu_resist': 0.1}, 'Living Radar',
     'You feel every chakra around you like a hand on your shoulder.', 'Radar viviente',
     'Sientes cada chakra a tu alrededor como una mano en el hombro.', recipe={'chakra_sensor': 3, 'spirit_sight': 2})
gift('breath_of_chakra', CHAKRA, {'chakra_regen': 0.2, 'strain': -0.1}, 'Breath of Chakra',
     'Each breath draws chakra back in, calm and deep.', 'Aliento de chakra',
     'Cada respiración devuelve chakra, calmo y profundo.', recipe={'deep_breather': 3, 'stable_core': 2})
gift('element_whisperer', CHAKRA, {'nature_xp': 0.4, 'jutsu_power': 0.06}, 'Element Whisperer',
     'The elements answer you before you finish asking.', 'Susurrador de elementos',
     'Los elementos te responden antes de que termines de pedir.', recipe={'nature_child': 3, 'elemental_ear': 2})
gift('storm_heart', CHAKRA, {'jutsu_power': 0.1, 'perception': 0.06}, 'Storm Heart',
     'Lightning lives in your chest and leaps out when you call.', 'Corazón de tormenta',
     'El rayo vive en tu pecho y salta cuando lo llamas.', recipe={'lightning_rod': 3, 'storm_born': 2}, nature='lightning')
gift('fire_soul', CHAKRA, {'jutsu_power': 0.1, 'resolve': 0.1}, 'Fire Soul',
     'Your fire burns hotter the angrier you get.', 'Alma de fuego',
     'Tu fuego arde más cuanto más te enojas.', recipe={'fire_rod': 3, 'hot_blooded': 2}, nature='fire')
gift('deep_current', CHAKRA, {'chakra_regen': 0.12, 'jutsu_power': 0.08}, 'Deep Current',
     'Your water runs deep and never stops.', 'Corriente profunda',
     'Tu agua corre profunda y nunca se detiene.', recipe={'water_rod': 3, 'quick_tide': 2}, nature='water')
gift('earth_spine', CHAKRA, {'posture': 30, 'jutsu_power': 0.08}, 'Earth Spine',
     'The ground itself holds you up.', 'Columna de tierra', 'El propio suelo te sostiene.',
     recipe={'earth_rod': 3, 'bull_neck': 2}, nature='earth')
gift('gale_blade', CHAKRA, {'melee_damage': 0.1, 'jutsu_power': 0.08}, 'Gale Blade',
     'Wind runs along every edge you hold.', 'Hoja de vendaval', 'El viento recorre cada filo que sostienes.',
     recipe={'wind_rod': 3, 'weapon_feel': 2}, nature='wind')
gift('overflow', CHAKRA, {'jutsu_power': 0.12, 'max_chakra': 40}, 'Overflow',
     'Your chakra spills over in waves you have finally learned to ride.', 'Desborde',
     'Tu chakra se desborda en olas que por fin aprendiste a montar.', recipe={'overflowing': 3, 'wild_chakra': 2})
gift('gate_breaker', CHAKRA, {'gate_mastery': 0.3, 'resolve': 0.2}, 'Gate Breaker',
     'The gates in your body swing open at your word.', 'Rompepuertas',
     'Las puertas de tu cuerpo se abren a tu voz.', recipe={'gate_born': 3, 'unbreakable': 2})
gift('living_library', MIND, {'mastery': 0.4, 'stat_xp': 0.05}, 'Living Library',
     'Everything you ever read or saw is shelved in your head, ready.', 'Biblioteca viviente',
     'Todo lo que leíste o viste está ordenado en tu cabeza, listo.', recipe={'bookworm': 3, 'photographic_memory': 2})
gift('born_tactician', MIND, {'parry_window': 0.1, 'combo_affinity': 1, 'mastery': 0.15}, 'Born Tactician',
     'You read the fight three moves ahead.', 'Táctico nato', 'Lees la pelea tres movimientos por delante.',
     recipe={'strategist': 3, 'battle_reader': 2})
gift('illusion_master', MIND, {'genjutsu_power': 0.35, 'genjutsu_resist': 0.1}, 'Illusion Master',
     'Your illusions are so real you have to remind yourself.', 'Maestro de ilusiones',
     'Tus ilusiones son tan reales que tienes que recordártelo a ti mismo.',
     recipe={'genjutsu_talent': 3, 'illusion_eye': 2})
gift('mind_fortress', MIND, {'genjutsu_resist': 0.4, 'strain': -0.1}, 'Mind Fortress',
     'Nothing gets into your head that you did not invite.', 'Fortaleza mental',
     'Nada entra en tu cabeza sin que lo invites.', recipe={'calm_mind': 3, 'iron_will': 3})
gift('quick_study', MIND, {'stat_xp': 0.1, 'mastery': 0.2}, 'Quick Study',
     'Show you once and you have it.', 'Aprendiz veloz', 'Te lo muestran una vez y ya lo tienes.',
     recipe={'quick_learner': 3, 'focused': 2})
gift('true_sight', MIND, {'perception': 0.2, 'genjutsu_resist': 0.1}, 'True Sight',
     'You see the twitch before the strike and the lie behind the smile.', 'Vista verdadera',
     'Ves el tic antes del golpe y la mentira detrás de la sonrisa.', recipe={'keen_eyes': 3, 'cold_reader': 2})
gift('genius', MIND, {'mastery': 0.5, 'stat_xp': 0.08, 'jutsu_cost': -0.05}, 'Genius',
     'Once a generation, someone like you. The village will talk about you for years.', 'Genio',
     'Una vez por generación, alguien como tú. La aldea hablará de ti durante años.',
     recipe={'prodigy': 3, 'analytical': 2, 'quick_wit': 2})
gift('burning_will', SPIRIT, {'resolve': 0.35, 'melee_damage': 0.06}, 'Burning Will',
     'You get up. You always get up.', 'Voluntad ardiente', 'Te levantas. Siempre te levantas.',
     recipe={'fire_in_the_belly': 3, 'dauntless': 2})
gift('fortunes_child', SPIRIT, {'damage_taken': -0.05, 'pill_power': 0.1, 'stat_xp': 0.05}, "Fortune's Child",
     'Luck stopped being an accident: it simply follows you.', 'Hijo de la fortuna',
     'La suerte dejó de ser un accidente: simplemente te sigue.', recipe={'lucky': 3, 'strange_luck': 2})
gift('calm_in_the_storm', SPIRIT, {'strain': -0.15, 'genjutsu_resist': 0.15, 'chakra_regen': 0.06}, 'Calm in the Storm',
     'The worse it gets, the quieter you become.', 'Calma en la tormenta',
     'Cuanto peor se pone, más tranquilo te vuelves.', recipe={'serene': 3, 'calm_mind': 2})
gift('ghost_eyes', SPIRIT, {'sensor': 12, 'genjutsu_resist': 0.15, 'dormant_wake': 0.1}, 'Ghost Eyes',
     'You see what moves behind the world, and what sleeps in your own blood.', 'Ojos de fantasma',
     'Ves lo que se mueve detrás del mundo, y lo que duerme en tu propia sangre.',
     recipe={'spirit_sight': 3, 'awakened_blood': 2})
gift('last_stand', SPIRIT, {'resolve': 0.3, 'damage_taken': -0.05}, 'Last Stand',
     'At the edge of death you fight like you have nothing to lose.', 'Última resistencia',
     'Al borde de la muerte peleas como si no tuvieras nada que perder.', recipe={'last_breath': 3, 'unbreakable': 2})
gift('ancient_patience', SPIRIT, {'mastery': 0.25, 'strain': -0.1}, 'Ancient Patience',
     'You wait like the mountains wait.', 'Paciencia ancestral', 'Esperas como esperan las montañas.',
     recipe={'old_soul': 3, 'patient_crafter': 2})
gift('moon_hunter', SPIRIT, {'perception': 0.12, 'melee_damage': 0.06}, 'Moon Hunter',
     'Under the moon you see everything, and nothing sees you coming.', 'Cazador lunar',
     'Bajo la luna lo ves todo, y nadie te ve venir.', recipe={'night_born': 3, 'keen_eyes': 2})
gift('sun_warrior', SPIRIT, {'resolve': 0.15, 'stamina_regen': 0.12}, 'Sun Warrior',
     'You fight best at high noon, burning like the sky.', 'Guerrero del sol',
     'Peleas mejor a pleno mediodía, ardiendo como el cielo.', recipe={'sun_born': 3, 'fire_in_the_belly': 2})
gift('heart_of_the_crew', SOCIAL, {'crew_respect': 0.35, 'resolve': 0.15}, 'Heart of the Crew',
     'Your crew would follow you into fire, and you would go first.', 'Corazón del equipo',
     'Tu equipo te seguiría al fuego, y tú irías primero.', recipe={'inspiring': 3, 'loyal_heart': 2})
gift('commander', SOCIAL, {'crew_respect': 0.3, 'mastery': 0.1, 'parry_window': 0.05}, 'Commander',
     'You give orders and people simply follow them.', 'Comandante',
     'Das órdenes y la gente simplemente las sigue.', recipe={'born_leader': 3, 'strategist': 2})
gift('beast_king', SOCIAL, {'beast_bond': 0.35, 'sensor': 8}, 'Beast King',
     'Animals bow their heads when you pass.', 'Rey de las bestias',
     'Los animales inclinan la cabeza cuando pasas.', recipe={'animal_magnet': 3, 'beast_tongue': 2})
gift('pack_alpha', SOCIAL, {'beast_bond': 0.25, 'crew_respect': 0.2}, 'Pack Alpha',
     'Beasts and people alike fall in behind you.', 'Alfa de la manada',
     'Bestias y personas por igual se forman detrás de ti.', recipe={'pack_leader': 3, 'kindred_spirit': 2})
gift('great_teacher', SOCIAL, {'crew_respect': 0.3, 'stat_xp': 0.05}, 'Great Teacher',
     'Teaching others sharpens you too.', 'Gran maestro', 'Enseñar a otros también te afila a ti.',
     recipe={'natural_teacher': 3, 'charming': 2})
gift('shadow_broker', SOCIAL, {'perception': 0.1, 'crew_respect': 0.2}, 'Shadow Broker',
     'You always know a guy, and the guy always knows something.', 'Corredor de sombras',
     'Siempre conoces a alguien, y ese alguien siempre sabe algo.', recipe={'street_smart': 3, 'cold_reader': 2})
gift('healing_saint', CRAFT, {'medical_power': 0.4, 'health_regen': 0.06}, 'Healing Saint',
     'Your hands mend what others call hopeless.', 'Santo sanador',
     'Tus manos curan lo que otros llaman perdido.', recipe={'healing_hands': 3, 'medic_instinct': 2})
gift('seal_master', CRAFT, {'sealing_power': 0.4, 'sealing_cost': -0.25}, 'Seal Master',
     'Your seals are art, and they hold forever.', 'Maestro de sellos',
     'Tus sellos son arte, y aguantan para siempre.',
     recipe={'natural_sealer': 3, 'seal_scribe': 2, 'steady_hands': 2})
gift('apothecary', CRAFT, {'pill_power': 0.25, 'pill_toxicity': -0.2, 'pharmacology_xp': 0.3}, 'Apothecary',
     'Every herb has a use and you know them all.', 'Boticario', 'Cada hierba tiene un uso y los conoces todos.',
     recipe={'herbalist': 3, 'pill_prodigy': 2})
gift('master_tinkerer', CRAFT, {'sealing_power': 0.15, 'mastery': 0.1, 'perception': 0.06}, 'Master Tinkerer',
     'You can make anything out of anything, given an afternoon.', 'Maestro inventor',
     'Puedes hacer cualquier cosa de cualquier cosa, con una tarde.', recipe={'tinkerer': 3, 'patient_crafter': 2})
gift('trap_master', CRAFT, {'perception': 0.15, 'parry_window': 0.06}, 'Trap Master',
     'You see every wire and you lay the ones nobody sees.', 'Maestro de trampas',
     'Ves cada cable y tiendes los que nadie ve.', recipe={'trap_sense': 3, 'street_smart': 2})
gift('field_kitchen', CRAFT, {'food_power': 0.35, 'pill_power': 0.08}, 'Field Kitchen',
     'A campfire and a pot: you feed a squad back into fighting shape.', 'Cocina de campaña',
     'Una fogata y una olla: devuelves a todo un escuadrón a forma de pelea.', recipe={'born_cook': 3, 'herbalist': 2})
gift('echo_sage', QUIRK, {'jutsu_cost': -0.08, 'sealing_power': 0.15}, 'Echo Sage',
     'Your seals echo twice and cost you half.', 'Sabio del eco', 'Tus sellos resuenan dos veces y te cuestan la mitad.',
     recipe={'echo_seals': 3, 'natural_sealer': 2})
gift('southpaw_ambush', QUIRK, {'melee_damage': 0.08, 'parry_window': 0.08}, 'Southpaw Ambush',
     'Nobody guards the side you strike from.', 'Emboscada zurda', 'Nadie cubre el lado desde el que golpeas.',
     recipe={'left_handed': 3, 'ambidextrous': 2})
gift('second_life', QUIRK, {'stamina_regen': 0.25, 'resolve': 0.2}, 'Second Life',
     'When you should be finished, something in you starts over.', 'Segunda vida',
     'Cuando deberías estar acabado, algo en ti vuelve a empezar.', recipe={'second_wind': 3, 'last_breath': 2})


def gift_json(x):
    out = {'kind': 'positive', 'weight': 0, 'family': x['family'], 'modifiers': x['mods'], 'hideable': False}
    if x['recipe']:
        out['recipe'] = x['recipe']
    if x['nature']:
        out['recipe_nature'] = x['nature']
    return out


def add_master_lessons():
    """Every master teaches "Raise a gift" (a repeatable service): added once, the price kept in step."""
    for master, price in MASTER_PRICES.items():
        p = os.path.join(ROOT, 'src/main/resources/data/noirm/masters', master + '.json')
        with open(p, encoding='utf-8') as f:
            data = json.load(f)
        lessons = data.setdefault('lessons', [])
        found = [l for l in lessons if l.get('service') == 'raise_gift']
        if found:
            found[0]['ryo'] = price
        else:
            lessons.append({'id': 'raise_gift', 'service': 'raise_gift', 'ryo': price})
        with open(p, 'w', encoding='utf-8') as f:
            json.dump(data, f, indent=2, ensure_ascii=False)
            f.write('\n')


def main():
    existing = {}
    for name in os.listdir(TRAITS):
        if name.endswith('.json'):
            with open(os.path.join(TRAITS, name), encoding='utf-8') as f:
                existing[name[:-5]] = json.load(f)
    ours = {x['id'] for x in GIFTS}
    ids = [x['id'] for x in GIFTS]
    dupes = {i for i in ids if ids.count(i) > 1}
    if dupes:
        sys.exit(f'duplicate ids: {sorted(dupes)}')
    for x in GIFTS:
        if x['id'] in existing and existing[x['id']].get('weight', 10) != 0:
            sys.exit(f'{x["id"]} clashes with a rolled gift')
        for part, tier in x['recipe'].items():
            if part not in existing or part in ours:
                sys.exit(f'{x["id"]}: unknown or non-born part {part}')
            if existing[part].get('kind') == 'negative':
                sys.exit(f'{x["id"]}: a flaw can not be a part ({part})')
            if not 1 <= tier <= 5:
                sys.exit(f'{x["id"]}: tier {tier} out of range')
            for other in x['recipe']:
                if other in existing[part].get('excludes', []):
                    sys.exit(f'{x["id"]}: {part} excludes {other}')
        if x['flips'] and existing.get(x['flips'], {}).get('kind') != 'negative':
            sys.exit(f'{x["id"]}: {x["flips"]} is not a flaw')
    flaws = sorted(k for k, v in existing.items() if v.get('kind') == 'negative')
    missing = [f for f in flaws if f not in RULES['flips']]
    combos = [x for x in GIFTS if x['recipe']]
    print(f'{len(combos)} combinations, {len(RULES["flips"])} flips; flaws without a flip: {missing}')
    if '--check' in sys.argv:
        return
    for x in GIFTS:
        with open(os.path.join(TRAITS, x['id'] + '.json'), 'w', encoding='utf-8') as f:
            json.dump(gift_json(x), f, indent=2, ensure_ascii=False)
            f.write('\n')
    os.makedirs(GROWTH, exist_ok=True)
    with open(os.path.join(GROWTH, 'rules.json'), 'w', encoding='utf-8') as f:
        json.dump(RULES, f, indent=2, ensure_ascii=False)
        f.write('\n')
    add_master_lessons()
    lang = {}
    for x in GIFTS:
        lang[f'talent.noirm.{x["id"]}'] = [x['en'], x['es']]
        lang[f'talent.noirm.{x["id"]}.desc'] = [x['en_desc'], x['es_desc']]
    with tempfile.NamedTemporaryFile('w', suffix='.json', delete=False, encoding='utf-8') as tmp:
        json.dump(lang, tmp, ensure_ascii=False)
        name = tmp.name
    try:
        subprocess.run([sys.executable, os.path.join(ROOT, 'tools/dev/lang.py'), 'add-file', name], check=True)
    finally:
        os.unlink(name)
    print(f'wrote {len(GIFTS)} gift files, rules.json, {len(MASTER_PRICES)} master lessons, {len(lang)} lang keys')


if __name__ == '__main__':
    main()
