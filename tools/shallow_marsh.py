"""浅水泽原：湿润、低侵蚀的浅水漫地，全部用原版方块、原版特征和原版生物。

方案出自草原设计图「图 4 气候网格里的空位群系」：浅水泽原 = 湿 + 低侵蚀，地表浅水漫地、行走减速，
御剑飞行成为解法；生物沿用同一份设计的规则（原版生物、每群 3–6 只、群与群相隔约 100 格）。

本脚本在长风草原（tools/changfeng_plains.py）之后运行，反复运行不会叠加修改：
- 写群系文件 worldgen/biome/cloudsea_shallow_marsh.json；
- 在维度和测试预设里加一个气候盒子；
- 用原版密度函数把泽原的地面压到海平面下一格左右，预估地表压到 55 以下，由原版含水层灌上海平面的水；
- 在地表规则里给它铺草皮（露出水面）与泥巴（水下）。
"""
from pathlib import Path
import json

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / 'src/main/resources/data/logos_dimension/worldgen'
BIOME = 'logos_dimension:cloudsea_shallow_marsh'
NAMESPACE = 'logos_dimension:shallow_marsh/'
# 气候区间。设计图写的是「湿 0.7 以上 + 侵蚀 -0.7 以下」，但这个维度里湿度 ≥ 0.7 只占约 0.1%、侵蚀 ≤ -0.7 约 1%，
# 两者同时满足几乎为零。第一版盒子因此几乎取不到，泽原是靠奇异度取全范围、比单值格点更近，在盒子外面抢到的碎地。
# 现在按 cloudsea_biome_census 导出的气候值离线重算后重定：
# - 温度 0.25–0.5（设计图 0–0.5 之内）、湿度 0.5 以上（这个维度最湿的一档）、侵蚀 -0.34 – -0.19（低于 0 的一档）、
#   大陆度 -0.09–0.11（近岸低地）；离每个单值格点至少 0.3。
# - 奇异度只取 ±0.3、再加 offset 0.27：区间条目在其他轴上距离为 0，天然比格点「近」，不加限制就会在盒子外面大片抢地；
#   offset 让泽原只在离所有格点都足够远的地方赢。
# - 湿度 0.42 起、奇异度 ±0.5 时实测占地 1.3–1.5%，幽深阔叶林被分走 20–60%、山地松林 8–20%；收到现在的范围后
#   离线估算（与实测普查逐点一致）占地 0.6–0.8%，被分走最多的是幽深阔叶林 7–10%、静水湖泊约 6%、精灵森林约 4%。
# 普查里侵蚀 -0.25 一带离所有侵蚀格值（-0.65、0.15）都约 0.4，那里的格点本来就离得很远，泽原在盒子外面（湿度 0.1–0.3）也赢；
# 这部分改由压平遮罩覆盖（见下），不再铺在原地形上。
CLIMATE = {
    'temperature': [0.25, 0.5],
    'humidity': [0.5, 1.2],
    'continentalness': [-0.09, 0.11],
    'erosion': [-0.34, -0.19],
    'weirdness': [-0.3, 0.3],
    'depth': 0,
    'offset': 0.27,
}
# 压平遮罩按多噪声的实际胜负来算，而不是按盒子：格点是完整的直角网格，离最近格点的平方距离等于各轴离最近格值的平方和，
# 离盒子的平方距离同样逐轴相加，所以「泽原比格点近」= 五个单轴函数之和 > offset²，每个单轴函数都能写成原版样条。
# 和 0 的差在 ±MASK_SOFT 之内线性过渡，泽原边缘留一圈缓坡。这样泽原赢下的每一处遮罩都 ≥ 0.5。
# 泽原里赢的余量中位数只有约 0.024：过渡取 ±0.02 时三四成的泽原只压平一半、地面露出水面，取 ±0.01 时约八成完全压平。
# 长风草原、玫瑰沙丘、麦田平原是区间条目，不在格点里：泽原比某个区间近同样能逐轴相加
# （各轴「离那个区间的平方 − 离泽原盒子的平方」之和 > offset²），每个区间各算一项，遮罩取所有项的最小值。
# 只比格点时，泽原湿度偏低的那一侧实际是长风草原赢，遮罩却当成泽原，长风草原被压平淹进水里（普查约占全图 0.6%）。
# 根须洞穴（深度 0.35 起）不再进遮罩：泽原的深度零点放到水底下面（DEPTH_ZERO），水面和水底的深度为负，根须洞穴赢不了。
MASK_SOFT = .01
AXIS_ROUTER = {'temperature': 'temperature', 'humidity': 'vegetation', 'continentalness': 'continents',
               'erosion': 'erosion', 'weirdness': 'ridges'}
# 地面的零点：海平面 63 时水面在 Y=62，地面多在 Y=61，起伏两格左右，露出泥岛，水深 1–3 格。
SURFACE = 61.5
# 群系深度的零点。放在地面以下 12 格：水底（约 Y=58–61）的深度约 -0.15，根须洞穴的距离约 0.5，泽原和各格点照常按气候比；
# 深度零点在地面时，泽原离盒子稍远的地方，水底就被根须洞穴占去（普查样地水底大半是根须洞穴）。
DEPTH_ZERO = SURFACE - 12
# 预估地表（preliminary_surface_level）。原版含水层只在「预估地表 + 8」处的全局流体不是空气时才按海平面灌水，
# 所以它要低于 55；原版的预估地表本来就比实际地面低一截，+8 是在补这段差。
PRELIMINARY = 52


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
    """original·(1−mask) + target·mask。原版 mul 在第一个参数为 0 时不算第二个，所以权重放在前面：
    泽原外（mask=0）不用算泽原的地形噪声，泽原里（mask=1）不用算原地形。"""
    return add(mul(add(1, mul(-1, mask)), original), mul(mask, target))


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


def competitors():
    """气候表里的其他条目：单值格点在每个轴上的取值，和长风草原等区间条目各轴的区间（根须洞穴按深度分，不算）。"""
    doc = json.loads((DATA.parent / 'dimension/cloudsea.json').read_text(encoding='utf-8'))
    values = {axis: set() for axis in AXIS_ROUTER}
    boxes = []
    for entry in doc['generator']['biome_source']['biomes']:
        p = entry['parameters']
        if entry['biome'] == BIOME or p.get('depth', 0) != 0:
            continue
        if any(isinstance(p[axis], list) for axis in AXIS_ROUTER):
            boxes.append({axis: p[axis] if isinstance(p[axis], list) else [p[axis], p[axis]] for axis in AXIS_ROUTER})
        else:
            for axis in AXIS_ROUTER:
                values[axis].add(p[axis])
    return {axis: sorted(v) for axis, v in values.items()}, boxes


def gap(x, low, high):
    return max(0, low - x, x - high)


def summed(router, terms):
    """把每个轴的单轴函数写成原版样条再相加；terms[axis] = (函数, 额外折点)。"""
    total = None
    for axis, (f, kinks) in terms.items():
        def slope(x, f=f, h=1e-5):
            return (f(x + h) - f(x - h)) / (2 * h)
        # 单轴函数在折点（相邻格值的中点、区间边）之间是二次曲线，三次样条只要两端的值和导数对，就和它完全一样；
        # 折点两侧各放一个点、各取那一侧的导数，样条就是原函数（只差折点两侧 1e-4 的一小段）。
        kinks = sorted({round(k, 4) for k in kinks if -1.5 < k < 1.5})
        xs = sorted({-1.5, 1.5} | {round(k + s * 1e-4, 6) for k in kinks for s in (-1, 1)})
        spline = {'type': 'minecraft:spline', 'spline': {'coordinate': router[AXIS_ROUTER[axis]], 'points': [
            {'location': x, 'value': round(f(x), 6), 'derivative': round(slope(x), 6)} for x in xs]}}
        total = spline if total is None else add(total, spline)
    return total


def advantages(router):
    """泽原比每一类对手近多少：先是全部格点（各轴「离最近格值的平方 − 离盒子的平方」之和），
    再是每个区间条目（各轴「离那个区间的平方 − 离盒子的平方」之和）。每一项大于 offset² 处泽原才赢。"""
    values, boxes = competitors()
    terms = {}
    for axis, grid in values.items():
        low, high = CLIMATE[axis]
        terms[axis] = (lambda x, grid=grid, low=low, high=high:
                       min(abs(x - v) for v in grid) ** 2 - gap(x, low, high) ** 2,
                       [low, high] + [(a + b) / 2 for a, b in zip(grid, grid[1:])])
    result = [summed(router, terms)]
    for box in boxes:
        terms = {}
        for axis in AXIS_ROUTER:
            low, high = CLIMATE[axis]
            b0, b1 = box[axis]
            terms[axis] = (lambda x, low=low, high=high, b0=b0, b1=b1: gap(x, b0, b1) ** 2 - gap(x, low, high) ** 2,
                           [low, high, b0, b1])
        result.append(summed(router, terms))
    return result


def terrain(router):
    functions = DATA / 'density_function/shallow_marsh'
    if router['final_density'] != NAMESPACE + 'terrain':
        write(functions / 'original.json', add(router['final_density'], 0))
        write(functions / 'original_depth.json', add(router['depth'], 0))
        write(functions / 'original_surface.json', add(router['preliminary_surface_level'], 0))
    mask = None
    for advantage in advantages(router):
        margin = add(-CLIMATE['offset'] ** 2, advantage)
        term = {'type': 'minecraft:clamp', 'min': 0, 'max': 1, 'input': add(.5, mul(1 / (2 * MASK_SOFT), margin))}
        mask = term if mask is None else {'type': 'minecraft:min', 'argument1': mask, 'argument2': term}
    write(functions / 'region.json', {'type': 'minecraft:cache_2d', 'argument': mask})
    # 密度每格变化 0.05，噪声 ±0.1 对应地面 ±2 格，尺度约 20 格一块泥岛。
    target = add({'type': 'minecraft:y_clamped_gradient', 'from_y': SURFACE - 14, 'to_y': SURFACE + 14,
                  'from_value': .7, 'to_value': -.7},
                 mul(.1, {'type': 'minecraft:noise', 'noise': 'minecraft:surface', 'xz_scale': .05, 'y_scale': 0}))
    # 地下 Y=36 以下沿用原地形和洞穴，36–52 之间过渡。
    above_caves = {'type': 'minecraft:y_clamped_gradient', 'from_y': 36, 'to_y': 52, 'from_value': 0, 'to_value': 1}
    write(functions / 'terrain.json', mix(NAMESPACE + 'original', target, mul(NAMESPACE + 'region', above_caves)))
    # 原版深度在地表处为 0：-64 → 320 线性下降 6；零点放在 DEPTH_ZERO（地面以下 12 格）。
    top = 2.15625 - (74 - DEPTH_ZERO) * 6 / 384
    depth = {'type': 'minecraft:y_clamped_gradient', 'from_y': -64, 'to_y': 320,
             'from_value': round(top, 6), 'to_value': round(top - 6, 6)}
    write(functions / 'depth.json', mix(NAMESPACE + 'original_depth', depth, NAMESPACE + 'region'))
    # 预估地表压到 55 以下，含水层就用全局水位（海平面）灌满洼地。
    surface = add(PRELIMINARY, mul(1.5, {'type': 'minecraft:noise', 'noise': 'minecraft:surface', 'xz_scale': .05, 'y_scale': 0}))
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
    # 和原版沼泽一样只管预估地表以上（预估地表 + 地表厚度 − 8，约 Y=47–50，比泽原地面低十格左右），
    # 下面洞穴的地面不铺草皮和泥巴。
    rule = {'type': 'minecraft:condition', 'if_true': {'type': 'minecraft:biome', 'biome_is': [BIOME]},
            'then_run': {'type': 'minecraft:condition', 'if_true': {'type': 'minecraft:above_preliminary_surface'},
                         'then_run': {'type': 'minecraft:sequence', 'sequence': [
                {'type': 'minecraft:condition', 'if_true': stone_depth(0), 'then_run': {'type': 'minecraft:sequence', 'sequence': [
                    {'type': 'minecraft:condition', 'if_true': above_water(), 'then_run': block('minecraft:grass_block', snowy='false')},
                    block('minecraft:mud')]}},
                {'type': 'minecraft:condition', 'if_true': stone_depth(3), 'then_run': {'type': 'minecraft:sequence', 'sequence': [
                    {'type': 'minecraft:condition', 'if_true': above_water(), 'then_run': block('minecraft:dirt')},
                    block('minecraft:mud')]}},
            ]}}}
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
