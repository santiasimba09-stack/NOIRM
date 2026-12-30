#!/usr/bin/env python3
"""The names of regions and peaks in the new land: a word and a kind of country ("Crane Hills", "Colinas de la Grulla").
Writes the senrigan.name.* and senrigan.region.* and senrigan.terrain.* lines of the three lang files of Senrigan. Rerun after a change."""
import json, os
HERE = os.path.dirname(os.path.abspath(__file__))
LANG = os.path.join(HERE, '../../src/senrigan/resources/assets/senrigan/lang')
WORDS = [l.split('|') for l in """Crane|de la Grulla
Fox|del Zorro
Heron|de la Garza
Nine Bell|de las Nueve Campanas
Lantern|del Farol
Old Drum|del Viejo Tambor
Moth|de la Polilla
Sleeping Ox|del Buey Dormido
Red Thread|del Hilo Rojo
White Hare|de la Liebre Blanca
Tiger's Back|del Lomo del Tigre
Broken Bow|del Arco Roto
Seven Monks|de los Siete Monjes
Willow|del Sauce
Paper Moon|de la Luna de Papel
Kite|de la Cometa
Blind Carp|de la Carpa Ciega
Snail|del Caracol
Empty Cup|de la Copa Vacía
Falcon|del Halcón
Long Night|de la Larga Noche
Three Brothers|de los Tres Hermanos
Widow's|de la Viuda
Needle|de la Aguja
Bear Paw|de la Garra del Oso
Cicada|de la Cigarra
Quiet Bell|de la Campana Muda
Plum|del Ciruelo
Rope|de la Soga
Ash Crow|del Cuervo Gris
Morning|de la Mañana
Lost Sandal|de la Sandalia Perdida
Old Turtle|de la Vieja Tortuga
Copper|del Cobre
Whisper|del Susurro
Firefly|de la Luciérnaga
Stag|del Ciervo
Mask|de la Máscara
Half Moon|de la Media Luna
Thunder Egg|del Huevo del Trueno
Pilgrim's|del Peregrino
Wild Goose|del Ganso Salvaje
Thousand Step|de los Mil Pasos
Smoke|del Humo
Silver Eel|de la Anguila de Plata
First Snow|de la Primera Nieve
Two Swords|de las Dos Espadas
Old King's|del Viejo Rey
Persimmon|del Caqui
Storm Child|del Hijo de la Tormenta""".split('\n')]
KINDS = [l.split('|') for l in """leaf_forest|Woods|Bosque|forest|bosque
elder_forest|Deepwood|Selva Honda|forest of giants|bosque de gigantes
maple_hills|Hills|Colinas|maple hills|colinas de arces
green_plains|Fields|Campos|green plains|llanos verdes
river_woods|Riverwood|Soto|river woods|bosque de ribera
great_dunes|Sands|Arenas|high dunes|dunas altas
mesas|Mesas|Mesetas|table mountains|mesetas
salt_flats|Flats|Salar|salt flats|salar
wind_rocks|Rocks|Rocas|wind-cut rocks|rocas talladas por el viento
thorn_steppe|Steppe|Estepa|thorn steppe|estepa de espinos
mist_isles|Isles|Islas|misty isles|islas de niebla
pine_stacks|Stacks|Farallones|pine stacks|farallones con pinos
tide_marsh|Marsh|Marismas|tide marsh|marismas
storm_peaks|Peaks|Picos|storm peaks|picos de tormenta
cloud_meadows|Meadows|Prados|cloud meadows|prados entre nubes
grey_steppe|Moor|Páramo|grey moor|páramo gris
rock_wastes|Wastes|Yermo|rock wastes|yermo de roca
stone_forest|Pillars|Pilares|forest of stone|bosque de piedra
red_badlands|Canyons|Cañones|red canyons|cañones rojos
high_grass|Heights|Altos|high grass|pastos altos
rain_lakes|Lakes|Lagos|rain lakes|lagos de lluvia
iron_snow|Snows|Nieves|iron snow|nieves de hierro
grass_sea|Prairie|Pradera|sea of grass|mar de hierba
cascades|Falls|Saltos|waterfall country|tierra de cascadas
terraces|Terraces|Terrazas|rice terraces|terrazas de arroz
river_meadows|Waters|Vegas|river meadows|vegas de río
steam_springs|Springs|Termas|steam springs|aguas termales
frost_pines|Pines|Pinares|frozen pines|pinares helados
tea_hills|Gardens|Jardines|tea hills|colinas de té
wave_isles|Shores|Costas|wave isles|islas de olas
whirl_ruins|Ruins|Ruinas|ruins by the whirlpools|ruinas junto a los remolinos
far_jungle|Jungle|Jungla|jungle|jungla
far_savanna|Savanna|Sabana|savanna|sabana
far_taiga|Taiga|Taiga|dark taiga|taiga oscura
far_plains|Plains|Llanos|open plains|llanos abiertos
far_ash|Ashlands|Cenizales|ash land|tierra de ceniza
far_snow|White|Tierra Blanca|snowfields|campos de nieve""".split('\n')]
COUNT = len(WORDS)

def main():
    for lang in ('en_us', 'es_es', 'es_mx'):
        path = os.path.join(LANG, lang + '.json')
        d = {k: v for k, v in json.load(open(path, encoding='utf-8')).items() if not k.startswith(('senrigan.name.', 'senrigan.region.', 'senrigan.terrain.', 'senrigan.peak'))}
        es = lang != 'en_us'
        for i, w in enumerate(WORDS):
            d[f'senrigan.name.{i}'] = w[es]
        for k in KINDS:
            d['senrigan.region.' + k[0]] = f'{k[2]} %s' if es else f'%s {k[1]}'
            d['senrigan.terrain.' + k[0]] = k[4] if es else k[3]
        d['senrigan.peak'] = 'Monte %s' if es else '%s Mountain'
        json.dump(d, open(path, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)
        open(path, 'a').write('\n')
    print(COUNT, 'words,', len(KINDS), 'kinds of country')

if __name__ == '__main__':
    main()
