"""代码绘制长风平原的顺风草簇与风的粒子贴图；草簇用原版双面交叉片，保持面数。"""
from pathlib import Path
import json
import math
import random
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent / 'src/main/resources/assets/logos_dimension'


def texture(variant, tall):
    """所有叶片都向贴图右侧（下风）弯；短草压得低，高草梢头带浅色草穗。"""
    rng = random.Random(22031 + variant * 53 + int(tall) * 991)
    height = 32 if tall else 16
    image = Image.new('RGBA', (16, height))
    draw = ImageDraw.Draw(image)
    count = 7 if tall else 6
    for n in range(count):
        # 叶根偏上风一侧，叶梢留到下风一侧，叶与叶之间露出空隙。
        root = .6 + (9.5 if tall else 10) * n / (count - 1) + rng.uniform(-.6, .6)
        plume = tall and n in (1, 3, 4)
        length = rng.uniform(22, 29) if plume else rng.uniform(11, 20) if tall else rng.uniform(6, 11)
        # 不越过卡片右缘，免得叶梢被切平。
        reach = min(rng.uniform(8, 12) if tall else rng.uniform(6, 9), 14.6 - root)
        width = rng.uniform(1.5, 2.3)
        shade = rng.randrange(146, 220)
        centers, left, right = [], [], []
        for step in range(25):
            t = step / 24
            # 先直立，过了六成开始折向下风，梢头略低垂。
            x = root + reach * t ** 2.2
            y = height - 1 - length * math.sin(t * math.pi * .62)
            half = width * .5 * (1 - t ** 3)
            centers.append((round(x), round(y)))
            left.append((round(x - half), round(y)))
            right.append((round(x + half), round(y)))
        draw.polygon(left + right[::-1], fill=(round(shade * .73), round(shade * .94), round(shade * .42), 255))
        draw.line(centers, fill=(round(shade * .8), round(shade * .99), round(shade * .47), 255), width=1)
        if plume:
            # 草穗顺着梢头拖向下风，颜色比叶片浅，成片时连成一道浪头。
            draw.line(centers[14:], fill=(226, 220, 160, 255), width=1)
            draw.line([(x, y + 1) for x, y in centers[17:23]], fill=(204, 196, 132, 255), width=1)
    return image


def card(axis, angle, texture_right_is_downwind):
    """一张双面卡片。两面都按世界方向弯：背面看过去左右相反，所以把其中一面的 u 翻过来。"""
    straight, mirrored = [0, 0, 16, 16], [16, 0, 0, 16]
    front, back = ('south', 'north') if axis == 'x' else ('west', 'east')
    uv = {front: straight if texture_right_is_downwind else mirrored, back: mirrored if texture_right_is_downwind else straight}
    return {
        'from': [0, 0, 8] if axis == 'x' else [8, 0, 0], 'to': [16, 16, 8] if axis == 'x' else [8, 16, 16], 'shade': False,
        'rotation': {'origin': [8, 0, 8], 'axis': 'y', 'angle': angle},
        'faces': {face: {'uv': uv[face], 'texture': '#plant', 'tintindex': 0} for face in sorted(uv)}
    }


def model(texture_id, layout):
    """风朝 +X（东）吹，见 ChangfengWind。绕 y 转 a 度后，沿 x 的卡片仍指向 +X；
    沿 z 的卡片 a>0 时 +z 端在下风、a<0 时 -z 端在下风。三种摆法只换角度，不换朝向。"""
    if layout == 0:
        elements = [card('x', -45, True), card('x', 45, True)]
    else:
        angle = 22.5 if layout == 1 else -22.5
        elements = [card('x', angle, True), card('z', angle, angle > 0)]
    # 两张双面卡片共四面；双层高草共八面，与原版高草保持一致。
    return {'parent': 'minecraft:block/block', 'ambientocclusion': False,
            'render_type': 'minecraft:cutout', 'textures': {'plant': texture_id, 'particle': texture_id}, 'elements': elements}


def particles():
    """两张风的粒子：被吹走的草籽（带冠毛），和贴着草面掠过的一缕风。"""
    folder = ROOT / 'textures/particle'
    seed = Image.new('RGBA', (16, 16))
    draw = ImageDraw.Draw(seed)
    for tip in [(13, 4), (14, 7), (13, 10), (10, 3), (11, 12)]:
        draw.line([(7, 8), tip], fill=(250, 246, 226, 170), width=1)
    draw.line([(3, 9), (7, 8)], fill=(206, 182, 120, 255), width=2)
    seed.save(folder / 'changfeng_seed.png')
    streak = Image.new('RGBA', (16, 16))
    for x in range(16):
        y = 8 + round(1.6 * math.sin(x / 15 * math.pi * 1.5))
        streak.putpixel((x, y), (244, 250, 240, round(210 * math.sin(math.pi * (x + .5) / 16))))
    streak.save(folder / 'changfeng_streak.png')
    for name in ['changfeng_seed', 'changfeng_streak']:
        (ROOT / f'particles/{name}.json').write_text(
            json.dumps({'textures': [f'logos_dimension:{name}']}, indent=2) + '\n', encoding='utf-8', newline='\n')


def main():
    textures = ROOT / 'textures/block/changfeng'
    models = ROOT / 'models/block/changfeng'
    textures.mkdir(parents=True, exist_ok=True)
    models.mkdir(parents=True, exist_ok=True)
    for variant in range(3):
        for tall in [False, True]:
            name = ('tall' if tall else 'short') + f'_{variant}'
            image = texture(variant, tall)
            parts = [('lower', False), ('upper', True)] if tall else [('', None)]
            for suffix, upper in parts:
                part = name + ('_' + suffix if suffix else '')
                pixels = image if upper is None else image.crop((0, 0 if upper else 16, 16, 16 if upper else 32))
                pixels.save(textures / f'{part}.png')
                for layout in range(3):
                    path = models / f'{part}_{layout}.json'
                    path.write_text(json.dumps(model(f'logos_dimension:block/changfeng/{part}', layout), indent=2) + '\n', encoding='utf-8', newline='\n')
    particles()


if __name__ == '__main__':
    main()
