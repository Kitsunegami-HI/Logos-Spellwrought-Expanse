"""魔潮海生成器共用的常量与小工具：路径、三个群系、气候盒子、密度函数和放置规则的写法。

只被 tools/mana_sea*.py 引用；常量的来由见 docs/MANA_SEA.md。
"""
from pathlib import Path
import json

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / 'src/main/resources/data/logos_dimension'
DATA = RES / 'worldgen'
NS = 'logos_dimension:'
FN = NS + 'mana_sea/'
SHALLOWS, REACH, ABYSS = 'cloudsea_mana_shallows', 'cloudsea_mana_reach', 'cloudsea_mana_abyss'
BIOMES = [SHALLOWS, REACH, ABYSS]

# 气候盒子：侵蚀 -0.35 – -0.15 离两档侵蚀格值（-0.65、0.15）各 0.3；大陆度 ≤ -0.3 按深度切三层；offset 0.42。
EROSION = [-0.35, -0.15]
CONTINENTS = {SHALLOWS: [-0.45, -0.3], REACH: [-0.6, -0.45], ABYSS: [-1.2, -0.6]}
OFFSET = 0.42
UNION = {'temperature': [-1.2, 1.2], 'humidity': [-1.2, 1.2], 'continentalness': [-1.2, -0.3],
         'erosion': EROSION, 'weirdness': [-1.2, 1.2]}
AXIS_ROUTER = {'temperature': 'temperature', 'humidity': 'vegetation', 'continentalness': 'continents',
               'erosion': 'erosion', 'weirdness': 'ridges'}

# 海底台阶（大陆度, 海底 Y）。三层之间是陡坎：浅海 → 靛潮海在 -0.45 附近落 6 格，靛潮海 → 幽海在 -0.6 附近落 10 格。
# 每层内部几乎是平台，陡坎集中在层与层之间，站在浅海边上往外看是一道看得见的「海崖」。
FLOOR = [(-1.2, 18), (-0.8, 22), (-0.64, 30), (-0.6, 40), (-0.49, 42), (-0.45, 48), (-0.3, 55), (-0.1, 58)]
# 群系深度零点：offset² ≈ 0.18 大于根须洞穴在深度 0 处的距离，零点放到 Y=-20，海底不归根须洞穴。
DEPTH_ZERO = -20
# 浮空礁岛的顶面高度（第二级台地再高 1 格）；岛底最低约 Y=66，在海面之上。
ISLAND_TOP = 84
# 涡流噪声：0.38–0.52 是海床上的环形凹槽，> 0.55 的涡心上空才有礁岛，岛和凹地是同一个涡。
VORTEX_RING = (0.38, 0.45, 0.52)
VORTEX_ISLAND = 0.55
# 磷光带：礁带噪声在 0 附近一条窄带（±RIBBON 以内）铺珊瑚块，约 4–5 格宽，条与条相隔百格上下。
RIBBON = 0.05
RIBBON_Y = (38, 57)


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8', newline='\n')


def add(a, b):
    return {'type': 'minecraft:add', 'argument1': a, 'argument2': b}


def mul(a, b):
    # 原版的 mul 只在第一个参数为 0 时跳过第二个；遮罩都写在前面。
    return {'type': 'minecraft:mul', 'argument1': a, 'argument2': b}


def dmin(a, b):
    return {'type': 'minecraft:min', 'argument1': a, 'argument2': b}


def dmax(a, b):
    return {'type': 'minecraft:max', 'argument1': a, 'argument2': b}


def dabs(a):
    return {'type': 'minecraft:abs', 'argument': a}


def spline(coordinate, points):
    return {'type': 'minecraft:spline', 'spline': {'coordinate': coordinate, 'points': [
        {'location': x, 'value': y, 'derivative': 0} for x, y in points]}}


def noise(name, xz=1.0, y=0.0):
    return {'type': 'minecraft:noise', 'noise': name, 'xz_scale': xz, 'y_scale': y}


def mix(original, target, mask):
    return add(mul(add(1, mul(-1, mask)), original), mul(mask, target))


def state(name, **props):
    s = {'Name': name}
    if props:
        s['Properties'] = props
    return s


def cloudsea_entries(path):
    doc = json.loads(path.read_text(encoding='utf-8'))
    generator = doc['generator'] if 'generator' in doc else doc['dimensions']['logos_dimension:cloudsea']['generator']
    return doc, generator['biome_source']['biomes']


CLIMATE_FILES = [DATA.parent / 'dimension/cloudsea.json',
                 ROOT / 'gametest-packs/crucible/data/minecraft/worldgen/world_preset/flat.json']
