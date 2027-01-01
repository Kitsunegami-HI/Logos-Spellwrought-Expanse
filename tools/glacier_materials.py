"""清透浅蓝冰与不透明的致密冰：折光切面、冰内气泡与细裂纹；性质和掉落沿用原版冰。"""
from pathlib import Path
import json
import math
import re
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
R = ROOT / 'src/main/resources'
A = R / 'assets/logos_dimension'
D = R / 'data/logos_dimension'
ICES = ['glacial_ice', 'stratified_ice', 'deep_glacial_ice', 'magic_ice']
SOLIDS = ['dense_glacial_ice', 'glacial_till']


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8', newline='\n')


def ice_texture(name, top=False, frame=0):
    # 同一青蓝色系由浅到深：气泡冰泛白，接在雪边；冰川冰清透；澄蓝冰用在裂隙深处。
    base = {'glacial_ice': (171, 221, 240, 161), 'stratified_ice': (206, 232, 242, 196),
            'deep_glacial_ice': (134, 199, 229, 150), 'magic_ice': (174, 218, 241, 157)}[name]
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            v = ((x * 31 + y * 47 + x * y) % 5) - 2
            im.putpixel((x, y), (base[0] + v, base[1] + v, base[2] + v, base[3] + v))
    q = ImageDraw.Draw(im)
    # 切面只做轻微明暗差；大面积重复铺设后仍是安静的冰面，不形成水纹或窗格。
    q.polygon([(0, 3), (6, 0), (10, 0), (3, 8), (0, 9)],
              fill=(base[0] + 9, base[1] + 6, base[2] + 4, base[3] - 3))
    q.polygon([(5, 16), (12, 6), (15, 4), (15, 9), (11, 16)],
              fill=(base[0] - 5, base[1] - 4, base[2] - 2, base[3] + 2))
    q.line([(2, 6), (4, 5), (5, 3)],
           fill=(base[0] + 16, base[1] + 8, min(250, base[2] + 5), base[3] + 6))
    if not top:
        q.line([(11, 13), (12, 11)],
               fill=(base[0] + 16, base[1] + 8, min(250, base[2] + 6), base[3] + 5))
    if name == 'stratified_ice':
        for x, y in [(3, 3), (8, 9), (13, 12)]:
            q.point((x, y), fill=(228, 243, 250, 208))
            q.point((x, y + 1), fill=(192, 225, 239, 186))
    if name == 'deep_glacial_ice':
        q.line([(6, 11), (7, 9), (9, 8)], fill=(160, 214, 238, 162))
    if name == 'magic_ice':
        path = [(0, 11), (3, 10), (5, 7), (8, 8), (10, 5), (13, 4), (15, 1)]
        for k, (x, y) in enumerate(path):
            pulse = (.5 + .5 * math.sin(frame * math.tau / 16 - k * .7)) ** 3
            q.point((x, y), fill=(round(179 + 35 * pulse), round(210 + 23 * pulse), 248, round(157 + 25 * pulse)))
    return im


def solid_texture(name, top):
    # 不画横线：贴图会成片平铺，任何贯通的线都会连成砖缝一样的条纹。
    im = Image.new('RGBA', (16, 16))
    base, span = ((112, 178, 216), 3) if name == 'dense_glacial_ice' else ((84, 91, 94), 9)
    for y in range(16):
        for x in range(16):
            v = (x * 31 + y * 17 + x * y * 3 + (5 if top else 0)) % (span * 2 + 1) - span
            im.putpixel((x, y), tuple(c + v for c in base) + (255,))
    q = ImageDraw.Draw(im)
    if name == 'dense_glacial_ice':
        # 压实冰的碎切面和两道短的愈合裂纹。
        q.polygon([(2, 2), (7, 1), (5, 6)], fill=(119, 185, 221))
        q.polygon([(9, 9), (14, 7), (12, 13)], fill=(105, 171, 211))
        q.line([(4, 12), (6, 10)], fill=(133, 195, 227))
        q.line([(11, 4), (12, 2)], fill=(133, 195, 227))
    else:
        # 棱角碎屑：亮面朝上，下缘留一点暗影。
        for x, y, w in [(1, 2, 3), (8, 1, 2), (12, 5, 3), (4, 7, 2), (9, 10, 4), (2, 12, 2)]:
            q.line([(x, y), (x + w - 1, y)], fill=(112, 118, 118))
            q.line([(x, y + 1), (x + w - 1, y + 1)], fill=(66, 73, 78))
    return im


def main():
    for name in ICES + SOLIDS:
        folder = A / 'textures/block'
        folder.mkdir(parents=True, exist_ok=True)
        if name == 'magic_ice':
            sheet = Image.new('RGBA', (16, 256))
            for f in range(16): sheet.paste(ice_texture(name, frame=f), (0, f * 16))
            sheet.save(folder / 'magic_ice.png')
            write(folder / 'magic_ice.png.mcmeta', {'animation': {'width': 16, 'height': 16, 'frametime': 4, 'interpolate': True}})
            model = {'parent': 'minecraft:block/cube_all', 'render_type': 'neoforge:translucent', 'textures': {'all': 'logos_dimension:block/magic_ice'}}
        else:
            for top in [False, True]:
                im = ice_texture(name, top) if name in ICES else solid_texture(name, top)
                im.save(folder / (name + ('_top' if top else '') + '.png'))
            model = {'parent': 'minecraft:block/cube_column', 'textures': {'side': 'logos_dimension:block/' + name, 'end': 'logos_dimension:block/' + name + '_top'}}
            if name in ICES: model['render_type'] = 'neoforge:translucent'
        if name in ICES:
            # 表层冰不叠加方块角落阴影；朝向明暗要留着，否则冰崖和裂隙没有立体感，只剩一片平色。
            model['ambientocclusion'] = False
            textures = {'all': 'all'} if name == 'magic_ice' else {'side': 'side', 'end': 'end'}
            model['elements'] = [{'from': [0, 0, 0], 'to': [16, 16, 16], 'shade': True,
                'faces': {face: {'uv': [0, 0, 16, 16], 'texture': '#' + (
                    'all' if 'all' in textures else 'end' if face in ['up', 'down'] else 'side'), 'cullface': face}
                    for face in ['down', 'up', 'north', 'south', 'west', 'east']}}]
        write(A / 'models/block' / (name + '.json'), model)
        write(A / 'blockstates' / (name + '.json'), {'variants': {'': [{'model': 'logos_dimension:block/' + name, 'y': a} for a in [0, 90, 180, 270]]}})
        write(A / 'items' / (name + '.json'), {'model': {'type': 'minecraft:model', 'model': 'logos_dimension:block/' + name}})
        conditions = [{'condition': 'minecraft:match_tool', 'predicate': {'predicates': {'minecraft:enchantments': [{'enchantments': 'minecraft:silk_touch', 'levels': {'min': 1}}]}}}] if name != 'glacial_till' else [{'condition': 'minecraft:survives_explosion'}]
        write(D / 'loot_table/blocks' / (name + '.json'), {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'conditions': conditions, 'entries': [{'type': 'minecraft:item', 'name': 'logos_dimension:' + name}]}]})
    tag = R / 'data/minecraft/tags/block/mineable/pickaxe.json'
    data = json.loads(tag.read_text(encoding='utf-8'))
    data['values'] = list(dict.fromkeys(data['values'] + ['logos_dimension:' + n for n in ICES + SOLIDS]))
    write(tag, data)
    for lang, values in [('zh_cn', ['冰川冰', '气泡冰', '澄蓝冰', '魔冰', '致密冰', '冰碛岩']), ('en_us', ['Glacial Ice', 'Bubbled Ice', 'Clear Blue Ice', 'Mana Ice', 'Dense Glacial Ice', 'Glacial Till'])]:
        path = A / 'lang' / (lang + '.json')
        text = path.read_text(encoding='utf-8')
        entries = {prefix + '.logos_dimension.' + name: title
                   for name, title in zip(ICES + SOLIDS, values) for prefix in ['block', 'item']}
        entries.update({'biome.logos_dimension.glacier_icefield': '极境冰原' if lang == 'zh_cn' else 'Polar Icefield',
                        'biome.logos_dimension.glacier_coast': '破碎冰海' if lang == 'zh_cn' else 'Shattered Ice Coast'})
        for key, title in entries.items():
            pattern = r'("' + re.escape(key) + r'"\s*:\s*)"[^"\n]*"'
            if re.search(pattern, text): text = re.sub(pattern, lambda m: m[1] + json.dumps(title, ensure_ascii=False), text)
            else: text = text.rstrip()[:-1].rstrip() + ',\n  ' + json.dumps(key) + ': ' + json.dumps(title, ensure_ascii=False) + '\n}\n'
        path.write_text(text, encoding='utf-8', newline='\n')


if __name__ == '__main__': main()
