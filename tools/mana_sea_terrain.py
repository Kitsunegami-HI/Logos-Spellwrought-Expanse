"""魔潮海的地形与海床：全部是原版密度函数和原版地表规则，写进 noise_settings/journey.json 的路由与地表规则。

- 压平遮罩：按多噪声的实际胜负算，魔潮海赢下的地方遮罩 ≥ 0.5。
- 海底：三层台地加两道陡坎（common.FLOOR），叠扭曲的脊状噪声做沙脊与沟槽，越深起伏越大。
- 涡流：同一层涡流噪声在海床上压出环形凹槽，在涡心上空托起浮空礁岛（倒锥底、两级平顶）。
- 群系深度零点下移，预估地表放在海底以下 8 格让含水层灌水。
- 地表规则：礁岛顶与岛底、磷光带的珊瑚块、按深度换色的海床。
"""
import itertools
import json

from router_layers import reaches
from mana_sea_common import (DATA, NS, FN, SHALLOWS, REACH, ABYSS, BIOMES, UNION, OFFSET, AXIS_ROUTER, FLOOR,
                             DEPTH_ZERO, ISLAND_TOP, VORTEX_RING, VORTEX_ISLAND, RIBBON, RIBBON_Y,
                             write, add, mul, dmin, dmax, dabs, spline, noise, mix)

MASK_SOFT = .02


# ---------------------------------------------------------------- 遮罩

def climate_entries():
    doc = json.loads((DATA.parent / 'dimension/cloudsea.json').read_text(encoding='utf-8'))
    return [e for e in doc['generator']['biome_source']['biomes'] if e['biome'][len(NS):] not in BIOMES]


def lattice():
    """气候表里每个轴出现过的单值（区间不算）。
    区间条目里的单值也要收进来：麦田在怪异度上用 2.0 做标记、其余轴是区间，漏掉 2.0 的话，
    怪异度 2.0 处离最近格值的距离被高估，遮罩会以为魔潮海赢了，把麦田压成海底。
    多收的值只会让「离最近格值」变近，遮罩只会更保守。"""
    values = {axis: set() for axis in AXIS_ROUTER}
    for entry in climate_entries():
        for axis in AXIS_ROUTER:
            if not isinstance(entry['parameters'][axis], list):
                values[axis].add(entry['parameters'][axis])
    return {axis: sorted(v) for axis, v in values.items()}


def axis_advantage(axis, values):
    """单轴的「离最近格值的平方 − 离魔潮海盒子的平方」。"""
    low, high = UNION[axis]

    def f(x):
        near = min(abs(x - v) for v in values)
        out = max(0, low - x, x - high)
        return near * near - out * out
    return f


def check_boxes(lat):
    """区间条目（长风、麦田、玫瑰沙丘、根须洞穴……）不在直角网格上，遮罩不知道它们。
    在每个区间条目的盒子里取格点，确认遮罩在那里为 0；以后谁加了离魔潮海近的区间条目，这里会报错。"""
    parts = {axis: axis_advantage(axis, values) for axis, values in lat.items()}
    for entry in climate_entries():
        p = entry['parameters']
        if not any(isinstance(p[axis], list) for axis in AXIS_ROUTER) or isinstance(p.get('depth', 0), list):
            continue
        grids = []
        for axis in AXIS_ROUTER:
            v = p[axis]
            lo, hi = (max(v[0], -1.5), min(v[1], 1.5)) if isinstance(v, list) else (v, v)
            grids.append([lo + (hi - lo) * i / 8 for i in range(9)])
        worst = max(sum(parts[axis](x) for axis, x in zip(AXIS_ROUTER, point)) for point in itertools.product(*grids))
        assert worst <= OFFSET ** 2 - MASK_SOFT, (entry['biome'], worst)


def advantage(router):
    """各轴「离最近格值的平方 − 离盒子的平方」之和；大于 offset² 处魔潮海比所有格点都近。
    格点是完整的直角网格，离最近格点的平方距离等于各轴离最近格值的平方和，所以能拆成五条单轴样条相加。"""
    lat = lattice()
    check_boxes(lat)
    total = None
    for axis, values in lat.items():
        low, high = UNION[axis]
        f = axis_advantage(axis, values)

        def slope(x, h=1e-4):
            return (f(x + h) - f(x - h)) / (2 * h)
        # 样条覆盖到所有格值（麦田的 2.0 在 ±1.5 之外），区间外原版按端点导数线性外推。
        edge = max(1.5, max(abs(v) for v in values))
        xs = {round(-edge + i * .025, 4) for i in range(round(2 * edge / .025) + 1)} | {low, high} | {
            round((a + b) / 2, 4) for a, b in zip(values, values[1:])}
        xs = sorted(x for x in xs if -edge <= x <= edge)
        part = {'type': 'minecraft:spline', 'spline': {'coordinate': router[AXIS_ROUTER[axis]], 'points': [
            {'location': x, 'value': round(f(x), 6), 'derivative': round(slope(x), 6)} for x in xs]}}
        total = part if total is None else add(total, part)
    return total


# ---------------------------------------------------------------- 密度函数

def density(router):
    fn = DATA / 'density_function/mana_sea'
    # 每个路由项各查一次：魔潮海这一层已经在引用链上（可能被别的层包在里面），就不再保存原值、不改路由，
    # 只重写自己的函数文件；否则外层会被存成原值，两层互相引用成环。见 tools/router_layers.py。
    layers = [('final_density', 'terrain', 'original'), ('depth', 'depth', 'original_depth'),
              ('preliminary_surface_level', 'surface', 'original_surface')]
    fresh = {key: not reaches(router[key], FN + name) for key, name, _ in layers}
    for key, _, saved in layers:
        if fresh[key]:
            write(fn / f'{saved}.json', add(router[key], 0))
    write(fn / 'region.json', {'type': 'minecraft:cache_2d', 'argument': {
        'type': 'minecraft:clamp', 'min': 0, 'max': 1,
        'input': add(.5, mul(1 / (2 * MASK_SOFT), add(-OFFSET ** 2, advantage(router))))}})
    region, continents = FN + 'region', router['continents']
    write(fn / 'vortex.json', {'type': 'minecraft:cache_2d', 'argument': noise(NS + 'mana_sea_vortex')})
    vortex = FN + 'vortex'

    # 沙脊与沟槽：脊状噪声 0.6−2|n|，坐标用低频噪声扭曲 ±24 格，脊线连成一道道顺着同一股走向弯曲的线。
    # 起伏随深度放大：浅海 ±2 格左右，幽海约 ±4 格，深处像被冲出来的长沟。
    warp_x = mul(24, noise(NS + 'mana_sea_warp'))
    warp_z = mul(24, {'type': 'minecraft:shifted_noise', 'noise': NS + 'mana_sea_warp', 'xz_scale': 1.0, 'y_scale': 0,
                      'shift_x': 37.0, 'shift_y': 0.0, 'shift_z': -53.0})
    ridged = {'type': 'minecraft:shifted_noise', 'noise': NS + 'mana_sea_ridges', 'xz_scale': 1.0, 'y_scale': 0,
              'shift_x': warp_x, 'shift_y': 0.0, 'shift_z': warp_z}
    swell = spline(continents, [(-0.9, 1.7), (-0.6, 1.5), (-0.45, 1.0), (-0.3, 0.8)])
    ridges = mul(swell, mul(2.5, add(0.6, mul(-2, dabs(ridged)))))
    # 涡流凹地：0.38–0.52 一圈压下 6 格；峰顶不压，留中间的涡心台。
    lo, mid, hi = VORTEX_RING
    basin = spline(vortex, [(-1, 0), (lo, 0), (mid, -6), (hi, 0), (1, 0)])
    write(fn / 'floor.json', {'type': 'minecraft:cache_2d', 'argument': add(spline(continents, FLOOR), add(ridges, basin))})
    floor = FN + 'floor'

    # 海底：密度每格 -1/64，在海底处为 0、以下实心。地下 Y=-10 以下沿用原地形与洞穴。
    seabed = add({'type': 'minecraft:y_clamped_gradient', 'from_y': 0, 'to_y': 128, 'from_value': 1, 'to_value': -1},
                 mul(1 / 64, add(floor, -64)))
    above_caves = {'type': 'minecraft:y_clamped_gradient', 'from_y': -10, 'to_y': 10, 'from_value': 0, 'to_value': 1}
    sea = mix(FN + 'original', seabed, mul(region, above_caves))

    # 浮空礁岛：只在靛潮海、遮罩为 1、涡流 > 0.55 的涡心上空。
    # 顶面是两级平台（涡流过 0.61 再高 1 格），底面是朝涡心收拢的倒锥：涡流越高越厚（最厚约 13 格），
    # 再叠 0–3 格的参差，像从下面那圈凹地里被涡流托起来的一块海床。岛底最低约 Y=66，高于海面。
    y = {'type': 'minecraft:y_clamped_gradient', 'from_y': -64, 'to_y': 320, 'from_value': -64, 'to_value': 320}
    top = add(ISLAND_TOP, spline(vortex, [(VORTEX_ISLAND, 0), (0.6, 0), (0.62, 1), (1, 1)]))
    thickness = add(mul(30, add(vortex, -VORTEX_ISLAND)), mul(3, dabs(noise(NS + 'mana_sea_islands'))))
    lens = mul(0.1, dmin(add(top, mul(-1, y)), add(y, add(mul(-1, top), thickness))))
    zone = mul(region, spline(continents, [(-0.63, 0), (-0.58, 1), (-0.47, 1), (-0.42, 0)]))
    gate = add(vortex, mul(2, add(zone, -1)))  # 不在靛潮海内部时整体减到 0.55 以下，岛不算
    islands = {'type': 'minecraft:range_choice', 'input': gate, 'min_inclusive': VORTEX_ISLAND, 'max_exclusive': 10,
               'when_in_range': lens, 'when_out_of_range': -1}
    write(fn / 'terrain.json', dmax(sea, islands))

    top_depth = round(2.15625 - (74 - DEPTH_ZERO) * 6 / 384, 6)
    depth = {'type': 'minecraft:y_clamped_gradient', 'from_y': -64, 'to_y': 320, 'from_value': top_depth,
             'to_value': round(top_depth - 6, 6)}
    write(fn / 'depth.json', mix(FN + 'original_depth', depth, region))
    # 预估地表在海底以下 8 格（海底最高约 60，这里不超过 52 < 55）：原版含水层这样才按海平面灌水。
    write(fn / 'surface.json', {'type': 'minecraft:cache_2d', 'argument': mix(FN + 'original_surface', add(floor, -8), region)})
    for key, name, _ in layers:
        if fresh[key]:
            router[key] = FN + name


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


def band(noise_id, lo, hi):
    return {'type': 'minecraft:noise_threshold', 'noise': noise_id, 'min_threshold': lo, 'max_threshold': hi}


def above(y):
    return {'type': 'minecraft:y_above', 'anchor': {'absolute': y}, 'surface_depth_multiplier': 0, 'add_stone_depth': False}


def dry():
    return {'type': 'minecraft:water', 'offset': -1, 'surface_depth_multiplier': 0, 'add_stone_depth': False}


def palette(entries):
    """(下限, 上限, 方块)，按顺序匹配；下限为 None 的一项兜底。"""
    return seq(*[cond(band(NS + 'mana_sea_bed', lo, hi), block(b)) if lo is not None else block(b) for lo, hi, b in entries])


# 海床按「上层 / 下层」两套配色：同一个群系里，越低的海床蓝紫方块越多，和水色一起往深处加深。
BEDS = {
    SHALLOWS: (50, [(-9, -0.3, 'minecraft:clay'), (0.35, 9, 'minecraft:gravel'), (None, None, 'minecraft:sand')],
                   [(-9, -0.25, 'minecraft:clay'), (0.15, 9, 'minecraft:gravel'), (None, None, 'minecraft:sand')]),
    REACH: (44, [(-9, -0.3, 'minecraft:clay'), (0.5, 9, 'minecraft:prismarine'), (0.25, 0.5, 'minecraft:gravel'),
                 (None, None, 'minecraft:sand')],
                [(-9, -0.35, 'minecraft:clay'), (0.3, 9, 'minecraft:prismarine'), (0.15, 0.3, 'minecraft:dark_prismarine'),
                 (0.0, 0.15, 'minecraft:gravel'), (None, None, 'minecraft:sand')]),
    ABYSS: (28, [(-9, -0.3, 'minecraft:clay'), (0.45, 9, 'minecraft:amethyst_block'), (0.15, 0.45, 'minecraft:dark_prismarine'),
                 (None, None, 'minecraft:gravel')],
                [(0.3, 9, 'minecraft:amethyst_block'), (0.0, 0.3, 'minecraft:dark_prismarine'), (-9, -0.4, 'minecraft:clay'),
                 (None, None, 'minecraft:gravel')]),
}
# 磷光带的珊瑚块配色：浅海暖色（脑纹、火、鹿角，夹管状），靛潮海冷色（管状蓝、气泡紫）。
RIBBON_CORAL = {
    SHALLOWS: [(-9, -0.2, 'minecraft:brain_coral_block'), (-0.2, 0.1, 'minecraft:fire_coral_block'),
               (0.1, 0.35, 'minecraft:horn_coral_block'), (None, None, 'minecraft:tube_coral_block')],
    REACH: [(-9, 0.0, 'minecraft:tube_coral_block'), (None, None, 'minecraft:bubble_coral_block')],
}


def ribbon(name):
    """礁带噪声在 0 附近的一条窄带，水下、Y 38–57 的海床顶层铺珊瑚块：连成一条条蜿蜒的带子，不是散点。"""
    return cond(band(NS + 'mana_sea_reef', -RIBBON, RIBBON),
                cond({'type': 'minecraft:not', 'invert': dry()},
                     cond(above(RIBBON_Y[0]), cond({'type': 'minecraft:not', 'invert': above(RIBBON_Y[1])},
                                                   palette(RIBBON_CORAL[name])))))


def surface_rule(settings):
    rules = settings['surface_rule']['sequence']
    assert rules[0]['if_true']['type'] == 'minecraft:vertical_gradient', '第一条应是基岩规则'
    ids = [NS + b for b in BIOMES]
    rules[:] = [r for r in rules if not (r.get('if_true', {}).get('type') == 'minecraft:biome'
                                         and r['if_true']['biome_is'][0] in ids)]
    new = []
    for name in BIOMES:
        split, upper, lower = BEDS[name]
        body = []
        if name == REACH:
            # 礁岛：顶面海晶石、边缘按噪声夹暗海晶石；顶下 3 格和岛底是方解石（白色礁岩）。排在海床之前。
            reef_top = seq(cond(band(NS + 'mana_sea_bed', 0.1, 9), block('minecraft:dark_prismarine')), block('minecraft:prismarine'))
            body.append(cond(dry(), seq(cond(stone_depth(0), reef_top), cond(stone_depth(3), block('minecraft:calcite')),
                                        cond(stone_depth(2, 'ceiling'), block('minecraft:calcite')))))
        if name in RIBBON_CORAL:
            body.append(cond(stone_depth(0), ribbon(name)))
        body.append(cond(stone_depth(3), seq(cond(above(split), palette(upper)), palette(lower))))
        # 只铺在预估地表以上：海底下面的洞穴地面不受影响。
        new.append(cond({'type': 'minecraft:biome', 'biome_is': [NS + name]},
                        cond({'type': 'minecraft:above_preliminary_surface'}, seq(*body))))
    # 紧跟在基岩规则之后，排在通用的水下海床规则（UNDERWATER.md）之前。
    rules[1:1] = new


def write_all(settings):
    density(settings['noise_router'])
    surface_rule(settings)
