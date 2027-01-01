"""冰川的原版气候格点、冰层、冰山与十六像素魔冰；不运行其他资源生成器。"""
from pathlib import Path
import json
import copy
import math
import re
import runpy
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
R = ROOT / 'src/main/resources'
D = R / 'data/logos_dimension'
A = R / 'assets/logos_dimension'
BIOME = 'logos_dimension:cloudsea_frost_spires'
COAST = 'logos_dimension:glacier_coast'
ICEFIELD = 'logos_dimension:glacier_icefield'
BIOMES = [BIOME, ICEFIELD, COAST]


def read(path):
    return json.loads(path.read_text(encoding='utf-8'))


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8', newline='\n')


def climate():
    """沿用已有冰川雪岭，最冷海域参考原版冰冻海洋；只替换格点，不添加互相抢占的范围。"""
    path = D / 'dimension/cloudsea.json'
    dim = read(path)
    for row in dim['generator']['biome_source']['biomes']:
        p = row['parameters']
        if p['temperature'] == -.8:
            c, e = p['continentalness'], p['erosion']
            if c == -.6: row['biome'] = COAST
            elif c == -.08 or c == .3 and e != -.65: row['biome'] = ICEFIELD
            elif c in [.3, .75] and e == -.65: row['biome'] = BIOME
    write(path, dim)
    fixture = ROOT / 'gametest-packs/crucible/data/minecraft/worldgen/world_preset/flat.json'
    preset = read(fixture)
    preset['dimensions']['logos_dimension:cloudsea'] = dim
    write(fixture, preset)


def block(name, **properties):
    state = {'Name': name}
    if properties: state['Properties'] = {key: str(value) for key, value in properties.items()}
    return {'type': 'minecraft:block', 'result_state': state}


def when(condition, rule):
    return {'type': 'minecraft:condition', 'if_true': condition, 'then_run': rule}


def worldgen():
    base = read(D / 'worldgen/biome/cloudsea_frost_spires.json')
    for bid in BIOMES:
        biome = copy.deepcopy(base)
        biome['temperature'] = -.35
        biome['effects']['water_color'] = '#83bed5'
        biome['features'] = [[] for _ in range(11)]
        if bid == COAST:
            biome['features'][2] = ['minecraft:iceberg_packed', 'minecraft:iceberg_blue']
            biome['features'][4] = ['minecraft:blue_ice']
        else:
            biome['features'][1] = ['logos_dimension:glacier_melt_lake']
        biome['features'][6] = ['logos_dimension:glacier_mana_seams']
        # 积雪直接由表面规则按厚度放置，不让后续冻结特征把整个冰面刷成同一层白色。
        write(D / 'worldgen/biome' / (bid.split(':')[1] + '.json'), biome)
    settings = read(D / 'worldgen/noise_settings/journey.json')
    def depth(n):
        return {'type': 'minecraft:stone_depth', 'offset': n, 'add_surface_depth': False, 'secondary_depth_range': 0, 'surface_type': 'floor'}
    def threshold(name, lo, hi=1000):
        return {'type': 'minecraft:noise_threshold', 'noise': name, 'min_threshold': lo, 'max_threshold': hi}
    def above(y):
        return {'type': 'minecraft:y_above', 'anchor': {'absolute': y}, 'surface_depth_multiplier': 0, 'add_stone_depth': False}
    def negate(condition): return {'type': 'minecraft:not', 'invert': condition}
    def seq_of(*rules): return {'type': 'minecraft:sequence', 'sequence': list(rules)}
    # 原地表线以下约六格就不算露天：裂隙深处和融水洞因此不积雪，露出更蓝的冰。
    open_air = {'type': 'minecraft:above_preliminary_surface'}
    steep = {'type': 'minecraft:steep'}
    till = block('logos_dimension:glacial_till')
    rubble = when(threshold('logos_dimension:glacier_ice_grain', .12), block('minecraft:gravel'))
    rock_rubble = when(threshold('logos_dimension:glacier_ice_grain', .25), block('minecraft:tuff'))
    flow = 'logos_dimension:glacier_flow'
    def beyond(width): return negate(threshold(flow, -width, width))
    rules = []
    for bid, snow_level, rock, ice_floor in [(BIOME, 0, .24, 65), (ICEFIELD, -.15, .5, 65), (COAST, -.1, None, 48)]:
        def snow(level):
            return when(open_air, when(depth(1), when(negate(steep), when(threshold('logos_dimension:glacier_snow', level), block('minecraft:snow_block')))))
        choices = []
        if rock: choices.append(when(beyond(rock), seq_of(snow(-.05), rock_rubble, till)))
        if bid == BIOME:
            # 侧碛贴着岩壁，中碛顺着冰舌中线断续延伸；都只是压在冰面上的一薄层碎石。
            medial = when(threshold(flow, -.014, .014), when(threshold('logos_dimension:glacier_moraine', 0), seq_of(rubble, till)))
            choices.append(when(open_air, when(depth(1), seq_of(when(beyond(.205), seq_of(rubble, till)), medial))))
        # 雪与冰齐平：地表规则只能替换地面本身，用薄雪层会把冰面挖出一圈浅坑。雪和净冰之间用泛白的气泡冰过渡。
        choices += [
            snow(snow_level),
            when(open_air, when(depth(1), when(threshold('logos_dimension:glacier_snow', snow_level - .1), block('logos_dimension:stratified_ice')))),
            when(depth(2), seq_of(when(open_air, block('logos_dimension:glacial_ice')), block('logos_dimension:deep_glacial_ice'))),
            # 透明冰只做表面三格，下面是不透明的致密冰；否则整座冰川像空心玻璃壳。
            block('logos_dimension:dense_glacial_ice')]
        rules.append(when({'type': 'minecraft:biome', 'biome_is': [bid]}, seq_of(when(above(ice_floor), seq_of(*choices)), till)))
    seq = settings['surface_rule']['sequence']
    def glacier_rule(rule):
        if set(rule.get('if_true', {}).get('biome_is', [])) & set(BIOMES): return True
        return any(glacier_rule(v) for v in rule.get('sequence', []))
    seq[:] = [rule for rule in seq if not glacier_rule(rule)]
    seq[1:1] = rules
    write(D / 'worldgen/noise_settings/journey.json', settings)
    provider = lambda name: {'type': 'minecraft:simple_state_provider', 'state': {'Name': name}}
    write(D / 'worldgen/configured_feature/glacier_melt_lake.json', {'type': 'minecraft:lake', 'config': {'fluid': provider('minecraft:water'), 'barrier': provider('logos_dimension:glacial_ice')}})
    write(D / 'worldgen/placed_feature/glacier_melt_lake.json', {'feature': 'logos_dimension:glacier_melt_lake', 'placement': [
        {'type': 'minecraft:rarity_filter', 'chance': 40}, {'type': 'minecraft:in_square'},
        {'type': 'minecraft:heightmap', 'heightmap': 'WORLD_SURFACE_WG'},
        {'type': 'minecraft:random_offset', 'xz_spread': 0, 'y_spread': -4}, {'type': 'minecraft:biome'}]})
    write(D / 'worldgen/configured_feature/glacier_mana_seams.json', {
        'type': 'minecraft:ore', 'config': {'size': 9, 'discard_chance_on_air_exposure': 0,
        'targets': [{'target': {'predicate_type': 'minecraft:block_match', 'block': ice},
                     'state': {'Name': 'logos_dimension:magic_ice'}} for ice in ['minecraft:packed_ice', 'minecraft:blue_ice', 'logos_dimension:glacial_ice', 'logos_dimension:stratified_ice', 'logos_dimension:deep_glacial_ice', 'logos_dimension:dense_glacial_ice']]}})
    write(D / 'worldgen/placed_feature/glacier_mana_seams.json', {
        'feature': 'logos_dimension:glacier_mana_seams', 'placement': [
            {'type': 'minecraft:count', 'count': 4}, {'type': 'minecraft:in_square'},
            {'type': 'minecraft:height_range', 'height': {'type': 'minecraft:uniform', 'min_inclusive': {'absolute': 68}, 'max_inclusive': {'absolute': 175}}},
            {'type': 'minecraft:biome'}]})
    write(D / 'tags/worldgen/biome/glacial_biomes.json', {'replace': False, 'values': BIOMES})
    write(D / 'tags/block/glacier_heat_sources.json', {'replace': False, 'values': [
        'minecraft:fire', 'minecraft:soul_fire', 'minecraft:lava', 'minecraft:magma_block',
        'minecraft:torch', 'minecraft:wall_torch', 'minecraft:soul_torch', 'minecraft:soul_wall_torch',
        'minecraft:lantern', 'minecraft:soul_lantern', 'minecraft:redstone_lamp',
        'minecraft:jack_o_lantern', 'minecraft:glowstone', 'minecraft:shroomlight',
        'minecraft:furnace', 'minecraft:blast_furnace', 'minecraft:smoker',
        '#minecraft:campfires', '#minecraft:candles', '#minecraft:candle_cakes']})


def assets():
    runpy.run_path(str(ROOT / 'tools/glacier_materials.py'), run_name='__main__')


def main():
    climate()
    runpy.run_path(str(ROOT / 'tools/glacier_terrain.py'), run_name='__main__')
    worldgen()
    assets()


if __name__ == '__main__':
    main()
