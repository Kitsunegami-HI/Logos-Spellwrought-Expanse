"""浅水泽原：湿润、低侵蚀的浅水漫地，全部用原版方块、原版特征和原版生物。

方案出自草原设计图「图 4 气候网格里的空位群系」：浅水泽原 = 湿 + 低侵蚀，地表浅水漫地、行走减速，
御剑飞行成为解法；生物沿用同一份设计的规则（原版生物、每群 3–6 只、群与群相隔约 100 格）。

本脚本在长风草原（tools/changfeng_plains.py）之后运行，反复运行不会叠加修改：
- 写群系文件 worldgen/biome/cloudsea_shallow_marsh.json；
- 在维度和测试预设里加一个气候盒子；
- 用原版密度函数把盒子里的地面压到海平面下一格左右，再由原版含水层灌上海平面的水；
- 在地表规则里给它铺草皮（露出水面）与泥巴（水下）。
"""
from pathlib import Path
import json

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / 'src/main/resources/data/logos_dimension/worldgen'
BIOME = 'logos_dimension:cloudsea_shallow_marsh'
NAMESPACE = 'logos_dimension:shallow_marsh/'
# 气候区间。温度、湿度、侵蚀取自设计图的窄带（温度 0–0.5、湿度 0.7 以上、侵蚀 -0.7 以下，
# 到噪声尽头的一侧照现有盒子写到 ±1.2）。湿度和长风草原（≤ 0.2）隔 0.5，侵蚀和玫瑰沙丘（≥ 0.45）不相交。
# 设计图没给大陆度：只取近岸到中等内陆，避开海洋（-0.6）和内陆大山（0.75）那两档格点。
CLIMATE = {
    'temperature': [0.0, 0.5],
    'humidity': [0.7, 1.2],
    'continentalness': [0.0, 0.5],
    'erosion': [-1.2, -0.7],
    'weirdness': [-1.2, 1.2],
    'depth': 0,
    'offset': 0,
}
# 地面的零点：海平面 63 时水面在 Y=62，地面多在 Y=61，起伏两格左右，露出泥岛，水深 1–3 格。
SURFACE = 61.5


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8', newline='\n')


def add(a, b):
    return {'type': 'minecraft:add', 'argument1': a, 'argument2': b}


def mul(a, b):
    return {'type': 'minecraft:mul', 'argument1': a, 'argument2': b}


def ramp(coordinate, points):
    return {'type': 'minecraft:spline', 'spline': {'coordinate': coordinate, 'points': [
        {'location': x, 'value': y, 'derivative': 0} for x, y in points]}}


def mix(original, target, mask):
    return add(mul(original, add(1, mul(-1, mask))), mul(target, mask))


def biome():
    """原版沼泽的特征与颜色；刷怪只留青蛙，按设计每群 3–6 只，生成区块时约四十个区块出一群（约 100 格一群）。"""
    features = [[] for _ in range(11)]
    features[6] = ['minecraft:disk_clay']
    features[9] = [
        'minecraft:trees_swamp',
        'minecraft:flower_swamp',
        'minecraft:patch_waterlily',
        'minecraft:brown_mushroom_swamp',
        'minecraft:red_mushroom_swamp',
        'minecraft:patch_sugar_cane_swamp',
        'minecraft:patch_firefly_bush_swamp',
        'minecraft:patch_firefly_bush_near_water_swamp',
        'minecraft:seagrass_swamp',
    ]
    write(DATA / 'biome/cloudsea_shallow_marsh.json', {
        'attributes': {
            'minecraft:audio/background_music': {'default': {
                'max_delay': 24000, 'min_delay': 12000, 'sound': 'minecraft:music.overworld.swamp'}},
            'minecraft:visual/water_fog_color': '#232317',
            'minecraft:visual/water_fog_end_distance': {'argument': 0.85, 'modifier': 'multiply'},
        },
        'has_precipitation': True,
        'temperature': 0.8,
        'downfall': 0.9,
        'effects': {
            'water_color': '#617b64',
            'foliage_color': '#6a7039',
            'dry_foliage_color': '#7b5334',
            'grass_color_modifier': 'swamp',
        },
        'carvers': ['minecraft:cave', 'minecraft:cave_extra_underground', 'minecraft:canyon'],
        'creature_spawn_probability': 0.025,
        'spawners': {'creature': [{'type': 'minecraft:frog', 'weight': 10, 'minCount': 3, 'maxCount': 6}]},
        'spawn_costs': {},
        'features': features,
    })


def climate():
    for path in [DATA.parent / 'dimension/cloudsea.json', ROOT / 'gametest-packs/crucible/data/minecraft/worldgen/world_preset/flat.json']:
        doc = json.loads(path.read_text(encoding='utf-8'))
        generator = doc['generator'] if 'generator' in doc else doc['dimensions']['logos_dimension:cloudsea']['generator']
        entries = generator['biome_source']['biomes']
        entries[:] = [e for e in entries if e['biome'] != BIOME]
        # 区间条目写在长风草原的盒子后面，和其他区间条目放在一起。
        at = next(i for i, e in enumerate(entries) if e['biome'] == 'logos_dimension:cloudsea_silk_folds'
                  and isinstance(e['parameters']['temperature'], list)) + 1
        entries.insert(at, {'biome': BIOME, 'parameters': dict(CLIMATE)})
        write(path, doc)


def terrain(router):
    functions = DATA / 'density_function/shallow_marsh'
    if router['final_density'] != NAMESPACE + 'terrain':
        write(functions / 'original.json', add(router['final_density'], 0))
        write(functions / 'original_depth.json', add(router['depth'], 0))
        write(functions / 'original_surface.json', add(router['preliminary_surface_level'], 0))
    # 遮罩一半在盒子外、一半在盒子里：邻近群系只在贴边处略微下沉，泽原边缘保留一圈缓坡。
    t0, t1 = CLIMATE['temperature']
    c0, c1 = CLIMATE['continentalness']
    mask = ramp('minecraft:overworld/erosion', [(-1.2, 1), (-.78, 1), (-.62, 0)])
    for coordinate, points in [
        (router['temperature'], [(t0 - .08, 0), (t0 + .08, 1), (t1 - .08, 1), (t1 + .08, 0)]),
        (router['vegetation'], [(.62, 0), (.78, 1), (1.2, 1)]),
        ('minecraft:overworld/continents', [(c0 - .08, 0), (c0 + .08, 1), (c1 - .08, 1), (c1 + .08, 0)]),
    ]:
        mask = mul(mask, ramp(coordinate, points))
    write(functions / 'region.json', {'type': 'minecraft:cache_2d', 'argument': mask})
    # 密度每格变化 0.05，噪声 ±0.1 对应地面 ±2 格，尺度约 20 格一块泥岛。
    target = add({'type': 'minecraft:y_clamped_gradient', 'from_y': SURFACE - 14, 'to_y': SURFACE + 14,
                  'from_value': .7, 'to_value': -.7},
                 mul(.1, {'type': 'minecraft:noise', 'noise': 'minecraft:surface', 'xz_scale': .05, 'y_scale': 0}))
    # 地下 Y=36 以下沿用原地形和洞穴，36–52 之间过渡。
    above_caves = {'type': 'minecraft:y_clamped_gradient', 'from_y': 36, 'to_y': 52, 'from_value': 0, 'to_value': 1}
    write(functions / 'terrain.json', mix(NAMESPACE + 'original', target, mul(NAMESPACE + 'region', above_caves)))
    # 原版深度在地表处为 0：-64 → 320 线性下降 6，零点放在新地面上。
    top = 2.15625 - (74 - SURFACE) * 6 / 384
    depth = {'type': 'minecraft:y_clamped_gradient', 'from_y': -64, 'to_y': 320,
             'from_value': round(top, 6), 'to_value': round(top - 6, 6)}
    write(functions / 'depth.json', mix(NAMESPACE + 'original_depth', depth, NAMESPACE + 'region'))
    # 预估地表压到海平面以下，含水层就用全局水位（海平面）灌满洼地。
    surface = add(SURFACE, mul(2, {'type': 'minecraft:noise', 'noise': 'minecraft:surface', 'xz_scale': .05, 'y_scale': 0}))
    write(functions / 'surface.json', {'type': 'minecraft:cache_2d', 'argument': mix(NAMESPACE + 'original_surface', surface, NAMESPACE + 'region')})
    router['final_density'] = NAMESPACE + 'terrain'
    router['depth'] = NAMESPACE + 'depth'
    router['preliminary_surface_level'] = NAMESPACE + 'surface'


def stone_depth(offset):
    return {'type': 'minecraft:stone_depth', 'offset': offset, 'add_surface_depth': False,
            'secondary_depth_range': 0, 'surface_type': 'floor'}


def above_water():
    return {'type': 'minecraft:water', 'offset': -1, 'surface_depth_multiplier': 0, 'add_stone_depth': False}


def block(name, **properties):
    state = {'Name': name}
    if properties:
        state['Properties'] = properties
    return {'type': 'minecraft:block', 'result_state': state}


def surface_rule(settings):
    """露出水面的地方是原版草方块和泥土，水下是原版泥巴。排在通用水底规则之前，否则水底会被铺成泥土。"""
    rules = settings['surface_rule']['sequence']
    rules[:] = [r for r in rules if not (r.get('if_true', {}).get('type') == 'minecraft:biome'
                                         and r['if_true']['biome_is'] == [BIOME])]
    rule = {'type': 'minecraft:condition', 'if_true': {'type': 'minecraft:biome', 'biome_is': [BIOME]},
            'then_run': {'type': 'minecraft:sequence', 'sequence': [
                {'type': 'minecraft:condition', 'if_true': stone_depth(0), 'then_run': {'type': 'minecraft:sequence', 'sequence': [
                    {'type': 'minecraft:condition', 'if_true': above_water(), 'then_run': block('minecraft:grass_block', snowy='false')},
                    block('minecraft:mud')]}},
                {'type': 'minecraft:condition', 'if_true': stone_depth(3), 'then_run': {'type': 'minecraft:sequence', 'sequence': [
                    {'type': 'minecraft:condition', 'if_true': above_water(), 'then_run': block('minecraft:dirt')},
                    block('minecraft:mud')]}},
            ]}}
    # 紧跟在麦田的群系规则之后（第一条是基岩）。
    rules.insert(2, rule)


def main():
    biome()
    climate()
    path = DATA / 'noise_settings/journey.json'
    settings = json.loads(path.read_text(encoding='utf-8'))
    terrain(settings['noise_router'])
    surface_rule(settings)
    write(path, settings)


if __name__ == '__main__':
    main()
