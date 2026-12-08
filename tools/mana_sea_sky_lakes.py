"""靛潮海天湖：魔力泡泡方块的贴图与模型，以及用泡泡兜住的悬空湖泊（三种 NBT 模板、模板池、结构、结构集、群系标签）。

贴图由代码绘制（不用图像生成服务）。规则与生成方式见 docs/MANA_SEA.md 第十一、十二节。

湖的写法：先算出水体（碗形或球形），再把与水体六向相邻、又不在水体里的格子写成泡泡——泡泡只出现在水的下面和侧面
（碗）或四周（球），碗的顶面敞开。湖底最下一层水里铺珊瑚块、黏土、海晶石，珊瑚块上长珊瑚与珊瑚扇，
湖底有海带柱和海泡菜。不用沙和沙砾：泡泡对下落方块来说是可替换的，沙会穿过湖底掉下去。
"""
import math
import random
import sys
from pathlib import Path

from PIL import Image

from mana_sea_common import ROOT, RES, DATA, NS, REACH, write, state

sys.path.insert(0, str(Path(__file__).resolve().parent))
from blueprint_nbt import write_structure  # noqa: E402

ASSETS = ROOT / 'src/main/resources/assets/logos_dimension'
BUBBLE = 'mana_bubble'
BUBBLE_STATE = state(NS + BUBBLE)
WATER = state('minecraft:water', level='0')


# ---------------------------------------------------------------- 贴图与模型

def texture():
    """16×16 半透明薄膜：中间几乎透明的淡青，边缘一圈稍亮，青—粉—紫的虹彩沿对角线流转，左上一道白色高光弧。"""
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            t = (x + y) / 30.0
            # 虹彩：青 (120,230,240) → 粉 (240,170,230) → 紫 (170,150,250)
            if t < 0.5:
                k = t / 0.5
                r, g, b = 120 + 120 * k, 230 - 60 * k, 240 - 10 * k
            else:
                k = (t - 0.5) / 0.5
                r, g, b = 240 - 70 * k, 170 - 20 * k, 230 + 20 * k
            alpha = 46 if edge > 1 else 110 if edge == 1 else 150
            # 细微的薄膜纹：两组正弦叠出流动的明暗
            ripple = 0.5 + 0.5 * math.sin(x * 0.9 + y * 0.4) * math.sin(y * 0.7 - x * 0.3)
            alpha = int(alpha + 18 * ripple)
            img.putpixel((x, y), (int(r), int(g), int(b), alpha))
    # 高光弧：以 (5,5) 为圆心、半径 3.5 的左上四分之一圆
    for a in range(180, 271, 6):
        rad = math.radians(a)
        x, y = round(5 + 3.5 * math.cos(rad)), round(5 + 3.5 * math.sin(rad))
        img.putpixel((x, y), (255, 255, 255, 200))
    img.putpixel((7, 2), (255, 255, 255, 150))
    path = ASSETS / f'textures/block/{BUBBLE}.png'
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def models():
    write(ASSETS / f'blockstates/{BUBBLE}.json', {'variants': {'': {'model': f'{NS}block/{BUBBLE}'}}})
    write(ASSETS / f'models/block/{BUBBLE}.json', {
        'parent': 'minecraft:block/cube_all',
        'textures': {'all': f'{NS}block/{BUBBLE}', 'particle': f'{NS}block/{BUBBLE}'},
        'render_type': 'neoforge:translucent'})
    write(ASSETS / f'items/{BUBBLE}.json', {'model': {'type': 'minecraft:model', 'model': f'{NS}block/{BUBBLE}'}})


# ---------------------------------------------------------------- 湖的模板

def bowl(rx, rz, depth):
    """碗形水体：顶面（y=depth）是半轴 rx×rz 的椭圆，往下按椭球收拢。"""
    water = set()
    for y in range(depth + 1):
        s = math.sqrt(max(0.0, 1 - ((depth - y + 0.5) / (depth + 1)) ** 2))
        for x in range(-rx - 1, rx + 2):
            for z in range(-rz - 1, rz + 2):
                if (x / (rx * s + 1e-6)) ** 2 + (z / (rz * s + 1e-6)) ** 2 <= 1:
                    water.add((x, y, z))
    return water


def orb(r):
    """球形水体：四面都被泡泡包住的水球。"""
    return {(x, y, z) for x in range(-r, r + 1) for y in range(-r, r + 1) for z in range(-r, r + 1)
            if x * x + y * y + z * z <= r * r + 0.5}


def shell(water, open_top):
    top = max(p[1] for p in water)
    cells = set()
    for (x, y, z) in water:
        for d in [(1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)]:
            n = (x + d[0], y + d[1], z + d[2])
            if n in water or (open_top and n[1] > top):
                continue
            cells.add(n)
    return cells


def furnish(water, rng, kelp_rate, coral_rate):
    """湖底：最下一层水里铺珊瑚块 / 黏土 / 海晶石，珊瑚块上长珊瑚和珊瑚扇；海带柱长到水面下一格；海泡菜贴底。"""
    blocks = {}
    floor = [p for p in water if (p[0], p[1] - 1, p[2]) not in water]
    coral_blocks = ['tube', 'brain', 'bubble', 'fire', 'horn']
    plants = [f'minecraft:{c}_coral' for c in coral_blocks] + [f'minecraft:{c}_coral_fan' for c in coral_blocks]
    for (x, y, z) in floor:
        above = (x, y + 1, z)
        roll = rng.random()
        if roll < coral_rate:
            blocks[(x, y, z)] = state(f'minecraft:{rng.choice(coral_blocks)}_coral_block')
            if above in water and rng.random() < 0.6:
                blocks[above] = state(rng.choice(plants), waterlogged='true')
        elif roll < coral_rate + 0.12:
            blocks[(x, y, z)] = state(rng.choice(['minecraft:clay', 'minecraft:prismarine']))
        elif roll < coral_rate + 0.12 + kelp_rate:
            column = [(x, yy, z) for yy in range(y, 40) if (x, yy, z) in water]
            column = column[:-1]  # 留出水面下的最后一格，不顶出水面
            for i, p in enumerate(column):
                blocks[p] = state('minecraft:kelp', age='25') if i == len(column) - 1 else state('minecraft:kelp_plant')
        elif roll < coral_rate + 0.12 + kelp_rate + 0.08:
            blocks[(x, y, z)] = state('minecraft:sea_pickle', pickles=str(rng.randint(1, 4)), waterlogged='true')
    return blocks


def template(name, water, open_top, seed, kelp_rate, coral_rate):
    rng = random.Random(seed)
    walls = shell(water, open_top)
    every = water | walls
    minx, miny, minz = (min(p[i] for p in every) for i in range(3))
    maxx, maxy, maxz = (max(p[i] for p in every) for i in range(3))
    cells = {}
    for p in water:
        cells[p] = WATER
    cells.update(furnish(water, rng, kelp_rate, coral_rate))
    for p in walls:
        cells[p] = BUBBLE_STATE
    shifted = {(x - minx, y - miny, z - minz): s for (x, y, z), s in cells.items()}
    size = (maxx - minx + 1, maxy - miny + 1, maxz - minz + 1)
    write_structure(RES / f'structure/mana_sea/sky_lake_{name}.nbt', size, shifted, data_version=4790)
    return size


LAKES = [  # (名字, 水体, 顶面敞开, 种子, 海带比例, 珊瑚比例, 权重)
    ('pond', bowl(5, 4, 3), True, 11, 0.06, 0.30, 3),
    ('lagoon', bowl(9, 6, 5), True, 23, 0.10, 0.28, 2),
    ('orb', orb(4), False, 37, 0.08, 0.25, 1),
]


def structures():
    for name, water, open_top, seed, kelp, coral, _ in LAKES:
        template(name, water, open_top, seed, kelp, coral)
    write(DATA / 'template_pool/mana_sea/sky_lake.json', {
        'name': NS + 'mana_sea/sky_lake', 'fallback': 'minecraft:empty', 'elements': [
            {'weight': w, 'element': {'element_type': 'minecraft:single_pool_element',
                                      'location': NS + f'mana_sea/sky_lake_{name}',
                                      'processors': 'minecraft:empty', 'projection': 'rigid'}}
            for name, *_, w in LAKES]})
    # 高度：湖底 Y 96–118，在礁岛（顶面 Y 84–85）之上，与礁岛之间至少隔十来格；不投影到地面，悬空放置。
    write(DATA / 'structure/mana_sea_sky_lake.json', {
        'type': 'minecraft:jigsaw', 'biomes': '#' + NS + 'has_structure/mana_sea_sky_lake', 'step': 'surface_structures',
        'spawn_overrides': {}, 'terrain_adaptation': 'none', 'start_pool': NS + 'mana_sea/sky_lake', 'size': 1,
        'start_height': {'type': 'minecraft:uniform', 'min_inclusive': {'absolute': 96}, 'max_inclusive': {'absolute': 118}},
        'max_distance_from_center': 24, 'use_expansion_hack': False})
    # 稀有度：每 14×14 区块（约 224×224 格）一次尝试，至少隔 6 区块；起点在靛潮海才生成。
    write(DATA / 'structure_set/mana_sea_sky_lakes.json', {
        'structures': [{'structure': NS + 'mana_sea_sky_lake', 'weight': 1}],
        'placement': {'type': 'minecraft:random_spread', 'spacing': 14, 'separation': 6, 'salt': 40417263,
                      'spread_type': 'linear'}})
    write(RES / 'tags/worldgen/biome/has_structure/mana_sea_sky_lake.json', {'replace': False, 'values': [NS + REACH]})


def write_all():
    texture()
    models()
    structures()
