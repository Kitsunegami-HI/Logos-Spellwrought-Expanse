"""魔潮海：远行大陆的魔法海洋，三个群系按魔力浓度分层，全部用原版方块、原版特征类型和原版生物。

设计见 docs/MANA_SEA.md。本脚本在长风草原（tools/changfeng_plains.py）之后运行，反复运行不会叠加修改：
- 写三个群系文件、各自的 configured/placed feature、两份噪声参数；
- 在维度和测试预设里加三个气候盒子；
- 用原版密度函数把魔潮海压成海底（含沙脊、沟槽、涡流凹地）并在靛潮海上空放浮空礁岛，预估地表压到海底以下；
- 在地表规则里给海床和礁岛铺原版方块；
- 写沉没符文石阵的 NBT、模板池、结构、结构集与群系标签。
"""
from pathlib import Path
import json
import sys

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / 'tools'))
from blueprint_nbt import write_structure  # noqa: E402

RES = ROOT / 'src/main/resources/data/logos_dimension'
DATA = RES / 'worldgen'
NS = 'logos_dimension:'
FN = NS + 'mana_sea/'
SHALLOWS, REACH, ABYSS = 'cloudsea_mana_shallows', 'cloudsea_mana_reach', 'cloudsea_mana_abyss'
BIOMES = [SHALLOWS, REACH, ABYSS]

# 气候。侵蚀 -0.35 – -0.15 离两档侵蚀格值（-0.65、0.15）各 0.3；大陆度 ≤ -0.3 是海的那一侧，按深度切成三层。
# 温度、湿度、奇异度全范围；offset 0.42 让魔潮海只在离所有格点都足够远的地方赢（offset 小了会在盒子外大片抢地）。
EROSION = [-0.35, -0.15]
CONTINENTS = {SHALLOWS: [-0.45, -0.3], REACH: [-0.6, -0.45], ABYSS: [-1.2, -0.6]}
OFFSET = 0.42
UNION = {'temperature': [-1.2, 1.2], 'humidity': [-1.2, 1.2], 'continentalness': [-1.2, -0.3],
         'erosion': EROSION, 'weirdness': [-1.2, 1.2]}
AXIS_ROUTER = {'temperature': 'temperature', 'humidity': 'vegetation', 'continentalness': 'continents',
               'erosion': 'erosion', 'weirdness': 'ridges'}
MASK_SOFT = .02
# 海底高度随大陆度变深：(大陆度, 海底 Y)。
FLOOR = [(-1.2, 20), (-0.85, 24), (-0.6, 36), (-0.45, 46), (-0.3, 54), (-0.1, 58)]
# 群系深度的零点。offset² ≈ 0.18 比根须洞穴在深度 0 处的距离（0.35² ≈ 0.12）还大，零点在海底附近时整片海底会归根须洞穴；
# 放到 Y=-20，海底和水里的深度都在 -0.6 以下，根须洞穴赢不了；魔潮海和各格点照常按气候比（深度对它们一样）。
DEPTH_ZERO = -20
# 浮空礁岛：只在靛潮海、遮罩为 1 的地方；岛心 Y=80。
ISLAND_Y = 80


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8', newline='\n')


def add(a, b):
    return {'type': 'minecraft:add', 'argument1': a, 'argument2': b}


def mul(a, b):
    # 原版的 mul 只在第一个参数为 0 时跳过第二个；本脚本里遮罩都写在前面。
    return {'type': 'minecraft:mul', 'argument1': a, 'argument2': b}


def spline(coordinate, points):
    return {'type': 'minecraft:spline', 'spline': {'coordinate': coordinate, 'points': [
        {'location': x, 'value': y, 'derivative': 0} for x, y in points]}}


def noise(name, xz, y=0.0):
    return {'type': 'minecraft:noise', 'noise': name, 'xz_scale': xz, 'y_scale': y}


def mix(original, target, mask):
    return add(mul(add(1, mul(-1, mask)), original), mul(mask, target))


# ---------------------------------------------------------------- 噪声参数

def noises():
    for name, first, amps in [('mana_sea_ridges', -5, [1.0, 0.5]), ('mana_sea_warp', -8, [1.0, 0.5]),
                              ('mana_sea_vortex', -7, [1.0]), ('mana_sea_islands', -6, [1.0, 0.4]),
                              ('mana_sea_bed', -4, [1.0, 0.6, 0.3])]:
        write(DATA / f'noise/{name}.json', {'firstOctave': first, 'amplitudes': amps})


# ---------------------------------------------------------------- 群系

def spawner(kind, weight, low, high):
    return {'type': 'minecraft:' + kind, 'weight': weight, 'minCount': low, 'maxCount': high}


# 第 9 阶段（植被装饰）的总顺序；每个群系取它的一个子序列，三个群系之间不会排出顺序环。
VEGETATION = ['mana_sea_seagrass', 'mana_sea_kelp', 'mana_sea_kelp_dense', 'mana_sea_phosphor_coral',
              'mana_sea_phosphor_pickles', 'mana_sea_amethyst_bed', 'mana_sea_island_amethyst',
              'mana_sea_sea_lantern', 'mana_sea_glowstone', 'mana_sea_glow_lichen']
BIOME_DEF = {
    SHALLOWS: dict(
        water='#3fd3c8', fog='#1f8f9a', fog_scale=1.0,
        vegetation=['mana_sea_seagrass', 'mana_sea_kelp', 'mana_sea_phosphor_coral', 'mana_sea_phosphor_pickles'],
        spawners={'water_ambient': [spawner('cod', 10, 3, 6), spawner('salmon', 8, 2, 5), spawner('tropical_fish', 15, 4, 8)]}),
    REACH: dict(
        water='#3b4fd8', fog='#1d2a7a', fog_scale=0.8,
        vegetation=['mana_sea_seagrass', 'mana_sea_kelp', 'mana_sea_phosphor_coral', 'mana_sea_phosphor_pickles',
                    'mana_sea_amethyst_bed', 'mana_sea_island_amethyst'],
        spawners={'water_creature': [spawner('dolphin', 4, 1, 3)],
                  'water_ambient': [spawner('cod', 6, 3, 5), spawner('tropical_fish', 6, 3, 6)]}),
    ABYSS: dict(
        water='#5a2fb0', fog='#140b2e', fog_scale=0.55,
        vegetation=['mana_sea_seagrass', 'mana_sea_kelp_dense', 'mana_sea_amethyst_bed',
                    'mana_sea_sea_lantern', 'mana_sea_glowstone', 'mana_sea_glow_lichen'],
        spawners={'water_creature': [spawner('squid', 8, 1, 4)],
                  'underground_water_creature': [spawner('glow_squid', 10, 2, 4)]}),
}


def biomes():
    for name, d in BIOME_DEF.items():
        assert [v for v in VEGETATION if v in d['vegetation']] == d['vegetation'], name
        features = [[] for _ in range(11)]
        features[9] = [NS + v for v in d['vegetation']]
        write(DATA / f'biome/{name}.json', {
            'attributes': {
                'minecraft:visual/water_fog_color': d['fog'],
                'minecraft:visual/water_fog_end_distance': {'argument': d['fog_scale'], 'modifier': 'multiply'},
            },
            'has_precipitation': True,
            'temperature': 0.5,
            'downfall': 0.5,
            'effects': {'water_color': d['water']},
            'carvers': ['minecraft:cave', 'minecraft:cave_extra_underground', 'minecraft:canyon'],
            'spawners': d['spawners'],
            'spawn_costs': {},
            'features': features,
        })


# ---------------------------------------------------------------- 特征

def ocean_floor(*extra):
    return [{'type': 'minecraft:in_square'}, {'type': 'minecraft:heightmap', 'heightmap': 'OCEAN_FLOOR'}, *extra,
            {'type': 'minecraft:biome'}]


def in_water():
    return {'type': 'minecraft:block_predicate_filter',
            'predicate': {'type': 'minecraft:matching_fluids', 'fluids': 'minecraft:water'}}


def noise_count(factor, ratio, offset=0.0):
    return {'type': 'minecraft:noise_based_count', 'noise_factor': factor, 'noise_offset': offset,
            'noise_to_count_ratio': ratio}


def state(name, **props):
    s = {'Name': name}
    if props:
        s['Properties'] = props
    return s


def amethyst(waterlogged):
    w = 'true' if waterlogged else 'false'
    return {'type': 'minecraft:weighted_state_provider', 'entries': [
        {'weight': 3, 'data': state('minecraft:amethyst_cluster', facing='up', waterlogged=w)},
        {'weight': 2, 'data': state('minecraft:large_amethyst_bud', facing='up', waterlogged=w)},
        {'weight': 2, 'data': state('minecraft:medium_amethyst_bud', facing='up', waterlogged=w)}]}


def survives(block_state):
    return {'type': 'minecraft:block_predicate_filter',
            'predicate': {'type': 'minecraft:would_survive', 'state': block_state}}


def features():
    cf, pf = DATA / 'configured_feature', DATA / 'placed_feature'
    # 自己的 configured feature（原版特征类型，原版方块）
    write(cf / 'mana_sea_amethyst_bed.json', {'type': 'minecraft:simple_block', 'config': {'to_place': amethyst(True)}})
    write(cf / 'mana_sea_island_amethyst.json', {'type': 'minecraft:simple_block', 'config': {'to_place': amethyst(False)}})
    write(cf / 'mana_sea_sea_lantern.json', {'type': 'minecraft:simple_block', 'config': {
        'to_place': {'type': 'minecraft:simple_state_provider', 'state': state('minecraft:sea_lantern')}}})
    write(cf / 'mana_sea_glowstone.json', {'type': 'minecraft:simple_block', 'config': {
        'to_place': {'type': 'minecraft:simple_state_provider', 'state': state('minecraft:glowstone')}}})
    write(cf / 'mana_sea_glow_lichen.json', {'type': 'minecraft:multiface_growth', 'config': {
        'block': 'minecraft:glow_lichen',
        'can_be_placed_on': ['minecraft:gravel', 'minecraft:clay', 'minecraft:sand', 'minecraft:dark_prismarine',
                             'minecraft:prismarine', 'minecraft:amethyst_block', 'minecraft:stone'],
        'can_place_on_ceiling': False, 'can_place_on_floor': True, 'can_place_on_wall': True,
        'chance_of_spreading': 0.6, 'search_range': 8}})
    # 放置：海草、海带、磷光带按噪声成片；磷光带的珊瑚和海泡菜用同一组噪声参数，落在同一条带子上。
    placed = {
        'mana_sea_seagrass': ('minecraft:seagrass_tall', [noise_count(64, 70, 0.2)]),
        'mana_sea_kelp': ('minecraft:kelp', [noise_count(80, 60)]),
        'mana_sea_kelp_dense': ('minecraft:kelp', [noise_count(80, 140, 0.3)]),
        'mana_sea_phosphor_coral': ('minecraft:warm_ocean_vegetation', [noise_count(160, 24)]),
        'mana_sea_phosphor_pickles': ('minecraft:sea_pickle', [noise_count(160, 4)]),
    }
    for name, (feature, count) in placed.items():
        write(pf / f'{name}.json', {'feature': feature, 'placement': [*count, *ocean_floor()]})
    cluster_wet = state('minecraft:amethyst_cluster', facing='up', waterlogged='true')
    cluster_dry = state('minecraft:amethyst_cluster', facing='up', waterlogged='false')
    write(pf / 'mana_sea_amethyst_bed.json', {'feature': NS + 'mana_sea_amethyst_bed', 'placement': [
        {'type': 'minecraft:count', 'count': 5}, *ocean_floor(in_water(), survives(cluster_wet))]})
    # 礁岛顶：MOTION_BLOCKING 在海面上停在水面，水面上的空气格下面是水，紫水晶活不了，只会落在岛上。
    write(pf / 'mana_sea_island_amethyst.json', {'feature': NS + 'mana_sea_island_amethyst', 'placement': [
        {'type': 'minecraft:count', 'count': 24}, {'type': 'minecraft:in_square'},
        {'type': 'minecraft:heightmap', 'heightmap': 'MOTION_BLOCKING'},
        {'type': 'minecraft:block_predicate_filter', 'predicate': {'type': 'minecraft:matching_blocks', 'blocks': 'minecraft:air'}},
        survives(cluster_dry), {'type': 'minecraft:biome'}]})
    write(pf / 'mana_sea_sea_lantern.json', {'feature': NS + 'mana_sea_sea_lantern', 'placement': [
        {'type': 'minecraft:rarity_filter', 'chance': 2}, *ocean_floor(in_water())]})
    write(pf / 'mana_sea_glowstone.json', {'feature': NS + 'mana_sea_glowstone', 'placement': [
        {'type': 'minecraft:rarity_filter', 'chance': 3}, *ocean_floor(in_water())]})
    write(pf / 'mana_sea_glow_lichen.json', {'feature': NS + 'mana_sea_glow_lichen', 'placement': [
        {'type': 'minecraft:count', 'count': 10}, *ocean_floor(in_water())]})


# ---------------------------------------------------------------- 气候

def climate():
    for path in [DATA.parent / 'dimension/cloudsea.json', ROOT / 'gametest-packs/crucible/data/minecraft/worldgen/world_preset/flat.json']:
        doc = json.loads(path.read_text(encoding='utf-8'))
        generator = doc['generator'] if 'generator' in doc else doc['dimensions']['logos_dimension:cloudsea']['generator']
        entries = generator['biome_source']['biomes']
        entries[:] = [e for e in entries if e['biome'].split(':')[1] not in BIOMES]
        at = next(i for i, e in enumerate(entries) if e['biome'] == 'logos_dimension:cloudsea_silk_folds'
                  and isinstance(e['parameters']['temperature'], list)) + 1
        for name in reversed(BIOMES):
            entries.insert(at, {'biome': NS + name, 'parameters': {
                'temperature': [-1.2, 1.2], 'humidity': [-1.2, 1.2], 'continentalness': CONTINENTS[name],
                'erosion': EROSION, 'weirdness': [-1.2, 1.2], 'depth': 0, 'offset': OFFSET}})
        write(path, doc)


def lattice():
    """气候表里单值格点在每个轴上的取值（区间条目不算）。"""
    doc = json.loads((DATA.parent / 'dimension/cloudsea.json').read_text(encoding='utf-8'))
    values = {axis: set() for axis in AXIS_ROUTER}
    for entry in doc['generator']['biome_source']['biomes']:
        p = entry['parameters']
        if not any(isinstance(p[axis], list) for axis in AXIS_ROUTER):
            for axis in AXIS_ROUTER:
                values[axis].add(p[axis])
    return {axis: sorted(v) for axis, v in values.items()}


def advantage(router):
    """各轴「离最近格值的平方 − 离盒子的平方」之和；大于 offset² 处魔潮海比所有格点都近。
    格点是完整的直角网格，离最近格点的平方距离等于各轴离最近格值的平方和，所以能拆成五条单轴样条相加。"""
    total = None
    for axis, values in lattice().items():
        low, high = UNION[axis]

        def f(x):
            near = min(abs(x - v) for v in values)
            out = max(0, low - x, x - high)
            return near * near - out * out

        def slope(x, h=1e-4):
            return (f(x + h) - f(x - h)) / (2 * h)
        xs = {round(-1.5 + i * .025, 4) for i in range(121)} | {low, high} | {
            round((a + b) / 2, 4) for a, b in zip(values, values[1:])}
        xs = sorted(x for x in xs if -1.5 <= x <= 1.5)
        part = {'type': 'minecraft:spline', 'spline': {'coordinate': router[AXIS_ROUTER[axis]], 'points': [
            {'location': x, 'value': round(f(x), 6), 'derivative': round(slope(x), 6)} for x in xs]}}
        total = part if total is None else add(total, part)
    return total


# ---------------------------------------------------------------- 地形

def terrain(router):
    fn = DATA / 'density_function/mana_sea'
    if router['final_density'] != FN + 'terrain':
        write(fn / 'original.json', add(router['final_density'], 0))
        write(fn / 'original_depth.json', add(router['depth'], 0))
        write(fn / 'original_surface.json', add(router['preliminary_surface_level'], 0))
    mask = {'type': 'minecraft:clamp', 'min': 0, 'max': 1,
            'input': add(.5, mul(1 / (2 * MASK_SOFT), add(-OFFSET ** 2, advantage(router))))}
    write(fn / 'region.json', {'type': 'minecraft:cache_2d', 'argument': mask})
    region = FN + 'region'
    continents = router['continents']
    # 沙脊与沟槽：脊状噪声 1−2|n|，坐标用低频噪声扭曲，脊线连成一道道顺着同一股走向弯曲的线。
    # 偏移以方块计，±24 格左右。
    warp_x = mul(24, noise(NS + 'mana_sea_warp', 1.0))
    warp_z = mul(24, {'type': 'minecraft:shifted_noise', 'noise': NS + 'mana_sea_warp', 'xz_scale': 1.0, 'y_scale': 0,
                       'shift_x': 37.0, 'shift_y': 0.0, 'shift_z': -53.0})
    ridged = {'type': 'minecraft:shifted_noise', 'noise': NS + 'mana_sea_ridges', 'xz_scale': 1.0, 'y_scale': 0,
              'shift_x': warp_x, 'shift_y': 0.0, 'shift_z': warp_z}
    ridges = mul(2.5, add(0.6, mul(-2, {'type': 'minecraft:abs', 'argument': ridged})))
    # 魔力涡流：稀疏噪声在 0.45 附近取一圈压下 6 格，峰顶（> 0.52）不压，成中间稍高、一圈凹槽的环形凹地。
    vortex = spline(noise(NS + 'mana_sea_vortex', 1.0), [(-1, 0), (0.38, 0), (0.45, -6), (0.52, 0), (1, 0)])
    floor = add(spline(continents, FLOOR), add(ridges, vortex))
    write(fn / 'floor.json', {'type': 'minecraft:cache_2d', 'argument': floor})
    floor = FN + 'floor'
    # 密度每格 -1/64，在 Y=64 为 0；加上 (海底 − 64)/64 后在海底处为 0，海底以下为实心。
    seabed = add({'type': 'minecraft:y_clamped_gradient', 'from_y': 0, 'to_y': 128, 'from_value': 1, 'to_value': -1},
                 mul(1 / 64, add(floor, -64)))
    above_caves = {'type': 'minecraft:y_clamped_gradient', 'from_y': -10, 'to_y': 10, 'from_value': 0, 'to_value': 1}
    sea = mix(FN + 'original', seabed, mul(region, above_caves))
    # 浮空礁岛：只在靛潮海（大陆度 -0.58 – -0.47）且遮罩接近 1 的地方算；透镜形，岛心 Y=80，噪声越高越厚。
    zone = mul(region, spline(continents, [(-0.63, 0), (-0.58, 1), (-0.47, 1), (-0.42, 0)]))
    lens = add(mul(6, add(noise(NS + 'mana_sea_islands', 1.0), -0.55)),
               mul(-1, {'type': 'minecraft:abs', 'argument': {'type': 'minecraft:y_clamped_gradient', 'from_y': ISLAND_Y - 80,
                        'to_y': ISLAND_Y + 80, 'from_value': -10, 'to_value': 10}}))
    islands = {'type': 'minecraft:range_choice', 'input': zone, 'min_inclusive': 0.9, 'max_exclusive': 10,
               'when_in_range': lens, 'when_out_of_range': -1}
    write(fn / 'terrain.json', {'type': 'minecraft:max', 'argument1': sea, 'argument2': islands})
    # 群系深度：零点放到 Y=DEPTH_ZERO（原版深度在 -64 → 320 线性下降 6）。
    top = round(2.15625 - (74 - DEPTH_ZERO) * 6 / 384, 6)
    depth = {'type': 'minecraft:y_clamped_gradient', 'from_y': -64, 'to_y': 320, 'from_value': top, 'to_value': round(top - 6, 6)}
    write(fn / 'depth.json', mix(FN + 'original_depth', depth, region))
    # 预估地表放在海底以下 8 格：原版含水层只在「预估地表 + 8」处的全局流体不是空气时才按海平面灌水，海底最高约 57，这里不超过 49。
    write(fn / 'surface.json', {'type': 'minecraft:cache_2d', 'argument': mix(FN + 'original_surface', add(floor, -8), region)})
    router['final_density'] = FN + 'terrain'
    router['depth'] = FN + 'depth'
    router['preliminary_surface_level'] = FN + 'surface'


# ---------------------------------------------------------------- 地表规则

def cond(test, then):
    return {'type': 'minecraft:condition', 'if_true': test, 'then_run': then}


def seq(*rules):
    return {'type': 'minecraft:sequence', 'sequence': list(rules)}


def block(name):
    return {'type': 'minecraft:block', 'result_state': {'Name': name}}


def stone_depth(offset, kind='floor'):
    return {'type': 'minecraft:stone_depth', 'offset': offset, 'add_surface_depth': False,
            'secondary_depth_range': 0, 'surface_type': kind}


def bed(lo, hi):
    return {'type': 'minecraft:noise_threshold', 'noise': NS + 'mana_sea_bed', 'min_threshold': lo, 'max_threshold': hi}


def dry():
    return {'type': 'minecraft:water', 'offset': -1, 'surface_depth_multiplier': 0, 'add_stone_depth': False}


BEDS = {  # 每层海床：(噪声下限, 上限, 方块)，按顺序匹配，最后一项兜底。
    SHALLOWS: [(-9, -0.25, 'minecraft:clay'), (0.3, 9, 'minecraft:gravel'), (None, None, 'minecraft:sand')],
    REACH: [(-9, -0.3, 'minecraft:clay'), (0.45, 9, 'minecraft:prismarine'), (0.2, 0.45, 'minecraft:gravel'),
            (None, None, 'minecraft:sand')],
    ABYSS: [(-9, -0.3, 'minecraft:clay'), (0.4, 9, 'minecraft:amethyst_block'), (0.15, 0.4, 'minecraft:dark_prismarine'),
            (None, None, 'minecraft:gravel')],
}


def surface_rule(settings):
    rules = settings['surface_rule']['sequence']
    ids = [NS + b for b in BIOMES]
    rules[:] = [r for r in rules if not (r.get('if_true', {}).get('type') == 'minecraft:biome'
                                         and r['if_true']['biome_is'][0] in ids)]
    new = []
    for name in BIOMES:
        palette = seq(*[cond(bed(lo, hi), block(b)) if lo is not None else block(b) for lo, hi, b in BEDS[name]])
        body = [cond(stone_depth(3), palette)]
        if name == REACH:
            # 礁岛：露出水面的顶面海晶石与暗海晶石，岛身和底面方解石。排在海床之前。
            reef_top = seq(cond(bed(0.1, 9), block('minecraft:dark_prismarine')), block('minecraft:prismarine'))
            body = [cond(dry(), seq(cond(stone_depth(0), reef_top), cond(stone_depth(3), block('minecraft:calcite')),
                                    cond(stone_depth(0, 'ceiling'), block('minecraft:calcite')))), *body]
        # 只铺在预估地表以上：海底下面的洞穴地面不受影响。
        new.append(cond({'type': 'minecraft:biome', 'biome_is': [NS + name]},
                        cond({'type': 'minecraft:above_preliminary_surface'}, seq(*body))))
    # 紧跟在基岩规则之后，排在通用的水下海床规则（UNDERWATER.md）之前。
    rules[1:1] = new


# ---------------------------------------------------------------- 沉没符文石阵

def rune_circle():
    """直径 11 格的石环：石砖、錾制石砖、海晶石交替，八个方位立残缺石柱，环内五盏海晶灯。只写方块，水由原地保留。"""
    cells = {}
    ring = ['minecraft:stone_bricks', 'minecraft:chiseled_stone_bricks', 'minecraft:prismarine']
    center = 5
    for x in range(11):
        for z in range(11):
            d = ((x - center) ** 2 + (z - center) ** 2) ** .5
            if 4.5 <= d < 5.5:
                if (x * 7 + z * 3) % 11 == 0:
                    continue  # 缺几块，看得出年代
                cells[(x, 0, z)] = {'Name': ring[(x + z) % 3]}
    pillars = [(5, 0), (5, 10), (0, 5), (10, 5), (1, 1), (9, 9), (1, 9), (9, 1)]
    for i, (x, z) in enumerate(pillars):
        height = 3 if i < 4 else 1 + i % 2
        for y in range(1, height + 1):
            cells[(x, y, z)] = {'Name': 'minecraft:chiseled_stone_bricks' if y == height else 'minecraft:stone_bricks'}
    for x, z in [(5, 5), (3, 5), (7, 5), (5, 3), (5, 7)]:
        cells[(x, 0, z)] = {'Name': 'minecraft:sea_lantern'}
    write_structure(RES / 'structure/mana_sea/rune_circle.nbt', (11, 4, 11), cells, data_version=4790)
    write(DATA / 'template_pool/mana_sea/rune_circle.json', {
        'name': NS + 'mana_sea/rune_circle', 'fallback': 'minecraft:empty', 'elements': [{'weight': 1, 'element': {
            'element_type': 'minecraft:single_pool_element', 'location': NS + 'mana_sea/rune_circle',
            'processors': 'minecraft:empty', 'projection': 'rigid'}}]})
    write(DATA / 'structure/mana_sea_rune_circle.json', {
        'type': 'minecraft:jigsaw', 'biomes': '#' + NS + 'has_structure/mana_sea_rune_circle', 'step': 'surface_structures',
        'spawn_overrides': {}, 'terrain_adaptation': 'none', 'start_pool': NS + 'mana_sea/rune_circle', 'size': 1,
        'start_height': {'absolute': -1}, 'project_start_to_heightmap': 'OCEAN_FLOOR_WG',
        'max_distance_from_center': 16, 'use_expansion_hack': False})
    write(DATA / 'structure_set/mana_sea_rune_circles.json', {
        'structures': [{'structure': NS + 'mana_sea_rune_circle', 'weight': 1}],
        'placement': {'type': 'minecraft:random_spread', 'spacing': 36, 'separation': 20, 'salt': 61829043,
                      'spread_type': 'linear'}})
    write(RES / 'tags/worldgen/biome/has_structure/mana_sea_rune_circle.json',
          {'replace': False, 'values': [NS + REACH, NS + ABYSS]})


def main():
    noises()
    biomes()
    features()
    climate()
    path = DATA / 'noise_settings/journey.json'
    settings = json.loads(path.read_text(encoding='utf-8'))
    terrain(settings['noise_router'])
    surface_rule(settings)
    write(path, settings)
    rune_circle()


if __name__ == '__main__':
    main()
