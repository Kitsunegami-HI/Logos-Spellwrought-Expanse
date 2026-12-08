"""沉没符文石阵：三种 NBT 模板（尚立、倾颓、半埋）、风化处理、模板池、结构、结构集、群系标签和可风化方块标签。

模板只写方块，没写的位置保留原地的水；台阶、台阶半砖都写成含水，不在水里留出空气泡。
模板原点投影到海底再下沉 1 格：y=0 那一层嵌在海床里，与海床齐平；石柱、倒下的柱段从 y=1 起。
"""
import math
import sys
from pathlib import Path

from mana_sea_common import RES, DATA, NS, REACH, ABYSS, write, state

sys.path.insert(0, str(Path(__file__).resolve().parent))
from blueprint_nbt import write_structure  # noqa: E402

SIZE = 15
C = 7            # 中心
RING_R = 5.5     # 环的半径（中线）
PILLAR_R = 5     # 八根石柱所在半径
ROT_TAG = 'mana_sea_ruin_rottable'


def wl(name, **props):
    """会挤掉水的非完整方块一律含水。"""
    return state(name, waterlogged='true', **props)


def pillar_spots():
    """八个方位的石柱坐标与朝外的单位方向（取整到格）。"""
    spots = []
    for k in range(8):
        a = k * math.pi / 4
        dx, dz = round(math.cos(a)), round(math.sin(a))
        spots.append((C + round(PILLAR_R * math.cos(a)), C + round(PILLAR_R * math.sin(a)), dx, dz))
    return spots


def base(cells, gap_seed):
    """y=0：外环（石砖、錾制石砖、海晶石交替，按种子缺几块）和环内的符文刻纹。"""
    ring = ['minecraft:stone_bricks', 'minecraft:chiseled_stone_bricks', 'minecraft:prismarine']
    for x in range(SIZE):
        for z in range(SIZE):
            d = math.hypot(x - C, z - C)
            if RING_R - 1 <= d < RING_R + 0.5 and (x * 7 + z * 3 + gap_seed) % 9 != 0:
                cells[(x, 0, z)] = state(ring[(x + z) % 3])
            # 内圈刻纹：半径 2 的海晶石砖细环，四条暗海晶石辐条把它和外环连起来，像一个放大的符文。
            elif 1.6 <= d < 2.4:
                cells[(x, 0, z)] = state('minecraft:prismarine_bricks')
            elif (x == C or z == C) and 2.4 <= d < RING_R - 1:
                cells[(x, 0, z)] = state('minecraft:dark_prismarine')
    # 祭台：中心錾制石砖，四个辐条尽头各嵌一盏海晶灯。
    cells[(C, 0, C)] = state('minecraft:chiseled_stone_bricks')
    for dx, dz in [(3, 0), (-3, 0), (0, 3), (0, -3)]:
        cells[(C + dx, 0, C + dz)] = state('minecraft:sea_lantern')


def column(cells, x, z, height, lean=None):
    """立一根石柱；lean=(dx,dz) 时每升两格向外歪一格，看得出是倾斜的。"""
    for y in range(1, height + 1):
        ox = oz = 0
        if lean and y >= 3:
            ox, oz = lean[0] * ((y - 1) // 2), lean[1] * ((y - 1) // 2)
        top = y == height
        cells[(x + ox, y, z + oz)] = state('minecraft:chiseled_stone_bricks' if top and height >= 3 else 'minecraft:stone_bricks')


def toppled(cells, x, z, dx, dz, length):
    """倒下的柱段：从柱脚往外平躺在海床上（y=1），末端碎成一块台阶半砖。"""
    for i in range(1, length + 1):
        px, pz = x + dx * i, z + dz * i
        if not (0 <= px < SIZE and 0 <= pz < SIZE):
            return
        cells[(px, 1, pz)] = state('minecraft:stone_bricks') if i < length else wl('minecraft:stone_brick_slab', type='bottom')


def altar_lamp(cells, lit=True):
    if lit:
        cells[(C, 1, C)] = state('minecraft:sea_lantern')
    else:
        cells[(C + 1, 1, C)] = state('minecraft:sea_lantern')       # 灯从祭台上滚落到一旁
        cells[(C, 1, C)] = wl('minecraft:stone_brick_stairs', facing='east', half='bottom', shape='straight')


def standing():
    """尚立：多数石柱还立着，高低不齐；一根歪斜，两根断掉、柱段倒在环外，祭台灯还亮。"""
    cells = {}
    base(cells, 0)
    heights = [4, 3, 4, 1, 4, 3, 0, 2]
    for k, (x, z, dx, dz) in enumerate(pillar_spots()):
        if heights[k]:
            column(cells, x, z, heights[k], lean=(dx, dz) if k == 5 else None)
        if k in (3, 6):
            toppled(cells, x, z, dx, dz, 3)
    altar_lamp(cells, True)
    return cells


def collapsed():
    """倾颓：大半石柱倒向外侧，只剩矮桩；祭台崩了一角，灯滚到一边。"""
    cells = {}
    base(cells, 4)
    heights = [1, 2, 0, 1, 3, 0, 1, 2]
    for k, (x, z, dx, dz) in enumerate(pillar_spots()):
        if heights[k]:
            column(cells, x, z, heights[k])
        if heights[k] < 3:
            toppled(cells, x, z, dx, dz, 4 - heights[k])
    cells[(C, 0, C)] = state('minecraft:cracked_stone_bricks')
    altar_lamp(cells, False)
    return cells


def buried():
    """半埋：洋流把沙和沙砾推到石阵一侧（模板的 -x 半边），堆成两格高的斜坡，盖住那边的环和刻纹，
    只露出柱头；另一侧照尚立的样子。"""
    cells = standing()
    for x in range(SIZE):
        for z in range(SIZE):
            d = math.hypot(x - C, z - C)
            if d > RING_R + 1.5:
                continue
            drift = 2 if x < C - 2 else 1 if x < C else 0        # 越往 -x 越厚
            for y in range(1, drift + 1):
                if (x, y, z) not in cells or cells[(x, y, z)]['Name'] != 'minecraft:chiseled_stone_bricks':
                    cells[(x, y, z)] = state('minecraft:sand' if (x + z + y) % 4 else 'minecraft:gravel')
    return cells


def write_all():
    variants = [('standing', standing(), 2), ('collapsed', collapsed(), 2), ('buried', buried(), 1)]
    for name, cells, _ in variants:
        write_structure(RES / f'structure/mana_sea/rune_circle_{name}.nbt', (SIZE, 6, SIZE), cells, data_version=4790)
    # 旧的单一模板不再用
    old = RES / 'structure/mana_sea/rune_circle.nbt'
    if old.exists():
        old.unlink()
    # 风化：先按 12% 随机去掉石砖类方块（不碰海晶灯和海晶石），再把石砖换成裂纹 25%、苔石 20%。
    write(RES / f'tags/block/{ROT_TAG}.json', {'replace': False, 'values': [
        'minecraft:stone_bricks', 'minecraft:cracked_stone_bricks', 'minecraft:mossy_stone_bricks',
        'minecraft:stone_brick_slab', 'minecraft:stone_brick_stairs']})
    write(DATA / 'processor_list/mana_sea_ruin_weathering.json', {'processors': [
        {'processor_type': 'minecraft:block_rot', 'integrity': 0.88, 'rottable_blocks': '#' + NS + ROT_TAG},
        {'processor_type': 'minecraft:rule', 'rules': [
            {'input_predicate': {'predicate_type': 'minecraft:random_block_match', 'block': 'minecraft:stone_bricks', 'probability': 0.25},
             'location_predicate': {'predicate_type': 'minecraft:always_true'}, 'output_state': state('minecraft:cracked_stone_bricks')},
            {'input_predicate': {'predicate_type': 'minecraft:random_block_match', 'block': 'minecraft:stone_bricks', 'probability': 0.27},
             'location_predicate': {'predicate_type': 'minecraft:always_true'}, 'output_state': state('minecraft:mossy_stone_bricks')}]}]})
    write(DATA / 'template_pool/mana_sea/rune_circle.json', {
        'name': NS + 'mana_sea/rune_circle', 'fallback': 'minecraft:empty', 'elements': [
            {'weight': w, 'element': {'element_type': 'minecraft:single_pool_element',
                                      'location': NS + f'mana_sea/rune_circle_{name}',
                                      'processors': NS + 'mana_sea_ruin_weathering', 'projection': 'rigid'}}
            for name, _, w in variants]})
    write(DATA / 'structure/mana_sea_rune_circle.json', {
        'type': 'minecraft:jigsaw', 'biomes': '#' + NS + 'has_structure/mana_sea_rune_circle', 'step': 'surface_structures',
        'spawn_overrides': {}, 'terrain_adaptation': 'none', 'start_pool': NS + 'mana_sea/rune_circle', 'size': 1,
        'start_height': {'absolute': -1}, 'project_start_to_heightmap': 'OCEAN_FLOOR_WG',
        'max_distance_from_center': 16, 'use_expansion_hack': False})
    # 稀有度：每 36×36 区块（约 576×576 格）一次尝试，两座至少隔 20 区块；起点还得落在靛潮海或幽海。
    write(DATA / 'structure_set/mana_sea_rune_circles.json', {
        'structures': [{'structure': NS + 'mana_sea_rune_circle', 'weight': 1}],
        'placement': {'type': 'minecraft:random_spread', 'spacing': 36, 'separation': 20, 'salt': 61829043,
                      'spread_type': 'linear'}})
    write(RES / 'tags/worldgen/biome/has_structure/mana_sea_rune_circle.json',
          {'replace': False, 'values': [NS + REACH, NS + ABYSS]})
