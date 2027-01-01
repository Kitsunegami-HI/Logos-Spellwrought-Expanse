"""日系动漫材质的公共着色：冷紫暗部、暖黄亮部、少数几档平涂色阶，不撒逐像素噪点。

各贴图脚本只决定画什么，明暗一律从这里取，保证石、木、瓦、叶、草皮是同一套光。
画法约定见 docs/JOURNEY_ANIME_PAINT.md。
"""
import colorsys
import math
import random

from PIL import Image, ImageDraw

COOL = (74, 78, 138)
WARM = (255, 240, 196)


def rgb(c):
    return tuple(bytes.fromhex(c.lstrip('#'))) if isinstance(c, str) else tuple(c[:3])


def mix(a, b, t):
    return tuple(max(0, min(255, round(x * (1 - t) + y * t))) for x, y in zip(a, b))


def vivid(c, amount=1.12):
    """只提饱和度，不动明度；接近灰的颜色几乎不变。"""
    h, l, s = colorsys.rgb_to_hls(*(v / 255 for v in rgb(c)))
    return tuple(round(v * 255) for v in colorsys.hls_to_rgb(h, l, min(1, s * amount)))


def ramp(c, contrast=1.0):
    """五档色阶：0 勾线、1 暗部、2 固有色、3 亮部、4 高光。"""
    c = vivid(c)
    down = lambda f, t: mix(tuple(v * (1 - (1 - f) * contrast) for v in c), COOL, t * contrast)
    return [down(.62, .24), down(.84, .13), c, mix(c, WARM, .26 * contrast), mix(c, WARM, .52 * contrast)]


def cel(im, step=7, gain=1.15, saturation=1.1):
    """把已有画面收成平涂色阶：按与整张平均明度的差分档，暗档偏冷、亮档偏暖。透明度不变。"""
    im = im.copy()
    alpha = im.mode == 'RGBA'
    px = im.load()
    spots = [(x, y) for y in range(im.height) for x in range(im.width) if not alpha or px[x, y][3]]
    if not spots:
        return im
    luma = lambda c: c[0] * .3 + c[1] * .59 + c[2] * .11
    mean = sum(luma(px[p]) for p in spots) / len(spots)
    for p in spots:
        c = px[p]
        diff = luma(c) - mean
        tone = round(diff * gain / step) * step
        col = vivid(tuple(max(0, min(255, v + tone - diff)) for v in c[:3]), saturation)
        col = mix(col, COOL, min(.20, -tone / 170)) if tone < 0 else mix(col, WARM, min(.20, tone / 190))
        px[p] = col + ((c[3],) if alpha else ())
    return im


def rooted(im, cool=.30, warm=.20):
    """植物竖直渐变：根部沉进冷色暗部，叶尖和花冠受暖光。"""
    im = im.copy()
    px = im.load()
    for y in range(im.height):
        t = y / (im.height - 1)
        for x in range(im.width):
            c = px[x, y]
            if c[3]:
                px[x, y] = (mix(c[:3], COOL, (t - .5) * 2 * cool) if t > .5 else mix(c[:3], WARM, (.5 - t) * 2 * warm)) + (c[3],)
    return im


class Patches:
    """首尾相接的低频起伏，用来分色块。"""

    def __init__(self, rng, n, size):
        self.n, self.size = n, size
        self.v = [[rng.random() for _ in range(n)] for _ in range(n)]

    def __call__(self, x, y):
        px, py = x * self.n / self.size, y * self.n / self.size
        ix, iy = math.floor(px), math.floor(py)
        tx, ty = px - ix, py - iy
        tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        at = lambda a, b: self.v[(iy + b) % self.n][(ix + a) % self.n]
        return (at(0, 0) * (1 - tx) + at(1, 0) * tx) * (1 - ty) + (at(0, 1) * (1 - tx) + at(1, 1) * tx) * ty


def wrapped(im, draw, x, y, reach=10):
    """在贴图边缘处把同一笔画到对侧，平铺时不断开。"""
    w, h = im.size
    for dx in (-w, 0, w):
        for dy in (-h, 0, h):
            if -reach <= x + dx <= w + reach and -reach <= y + dy <= h + reach:
                draw(x + dx, y + dy)


def facets(name, color, size=32, count=9, flat=1.5, contrast=.8):
    """岩石：大块切面，左上受光、右下压暗，接缝只勾一像素。flat 越大层理越扁。"""
    rng = random.Random(name)
    r = ramp(color, contrast)
    seeds = []
    while len(seeds) < count:  # 种子互相让开，避免碎石渣
        best = max(((rng.random() * size, rng.random() * size) for _ in range(12)), key=lambda p: min(
            [_gap(p, q, size, flat)[0] for q in seeds] or [0]))
        seeds.append(best)
    tones = [mix(r[2], r[1 + 2 * (i % 2)], rng.uniform(.05, .38)) for i in range(count)]

    def owner(x, y):
        return min(range(count), key=lambda i: _gap((x, y), seeds[i], size, flat)[0])
    own = [[owner(x + .5, y + .5) for x in range(size)] for y in range(size)]
    im = Image.new('RGB', (size, size))
    for y in range(size):
        for x in range(size):
            me = own[y][x]
            at = lambda dx, dy: own[(y + dy) % size][(x + dx) % size]
            if at(0, 1) != me or at(1, 0) != me:
                c = mix(r[0], r[1], .35)
            elif at(0, -1) != me:
                c = r[4] if at(-2, 0) == me and at(2, 0) == me else r[3]
            elif at(-1, 0) != me:
                c = r[3]
            elif at(0, 2) != me or at(2, 0) != me:
                c = mix(tones[me], r[1], .6)
            else:
                c = tones[me]
            im.putpixel((x, y), c)
    return im


def _gap(a, b, size, flat):
    dx, dy = abs(a[0] - b[0]) % size, abs(a[1] - b[1]) % size
    dx, dy = min(dx, size - dx), min(dy, size - dy)
    return (math.hypot(dx, dy * flat),)


def masonry(name, color, size=32, rows=4, contrast=.9):
    """砌块：每块一个平涂色，上沿受光、下沿落影、圆角，少数块带一道斜光。"""
    rng = random.Random(name)
    r = ramp(color, contrast)
    h, w = size // rows, size // 2
    im = Image.new('RGB', (size, size), mix(r[0], r[1], .3))
    for row in range(rows):
        for k in range(2):
            x0, y0 = k * w + (row % 2) * w // 2, row * h
            tone = mix(r[2], rng.choice((r[1], r[3], r[2])), .32)
            for y in range(h - 1):
                for x in range(w - 1):
                    if x in (0, w - 2) and y in (0, h - 2):
                        continue
                    c = r[4] if y == 0 and x < w * .6 else r[3] if y == 0 or x == 0 else r[1] if y == h - 2 else tone
                    im.putpixel(((x0 + x) % size, y0 + y), c)
            if size >= 32 and rng.random() < .4:
                s = rng.randrange(3, w - 7)
                for i in range(h - 4):
                    im.putpixel(((x0 + s + i) % size, y0 + h - 3 - i), r[3])
                    im.putpixel(((x0 + s + i + 1) % size, y0 + h - 3 - i), r[3])
    return im


def plaster(name, color, size=32):
    """灰泥：三档很浅的晕染色块，加几笔抹刀的弧线。"""
    rng = random.Random(name)
    r = ramp(color, .34)
    wash = Patches(rng, 4, size)
    im = Image.new('RGB', (size, size))
    for y in range(size):
        for x in range(size):
            v = wash(x, y)
            im.putpixel((x, y), mix(r[2], r[1], .55) if v < .36 else r[2] if v < .66 else mix(r[2], r[3], .7))
    d = ImageDraw.Draw(im)
    for _ in range(4):
        x, y, n = rng.randrange(size), rng.randrange(size), rng.randrange(4, 8)
        wrapped(im, lambda a, b: d.line([(a, b), (a + n // 2, b - 1), (a + n, b - 1)], fill=mix(r[2], r[1], .8)), x, y)
        wrapped(im, lambda a, b: d.line([(a, b + 1), (a + n // 2, b), (a + n, b)], fill=r[3]), x, y)
    return im


def grain(name, color, size=32):
    """木料：几条宽窄不一的流动色带，勾线少而长，木结用同心弧。"""
    rng = random.Random(name)
    r = ramp(color, .85)
    knots = [(rng.randrange(5, 11), rng.randrange(6, 13)), (rng.randrange(20, 27), rng.randrange(20, 27))]
    im = Image.new('RGB', (size, size))
    bands = [2, 2, 3, 2, 1, 0, 2, 3, 2, 2, 1, 2, 3, 2, 1, 0]
    for y in range(size):
        for x in range(size):
            bend = 1.1 * math.sin(y * math.tau / size + x * .35)
            hit = None
            for kx, ky in knots:
                d = math.hypot((x - kx) * 1.7, y - ky)
                bend += (1 if x >= kx else -1) * 2.2 * math.exp(-d * d / 26)
                if d < 2.1:
                    hit = r[0]
                elif d < 3.6:
                    hit = r[3] if y < ky else r[1]
            im.putpixel((x, y), hit or r[bands[int((x - bend) / 2) % 16]])
    return im


def scales(name, color, size=32, tile=8):
    """屋瓦：错缝的圆头瓦，瓦面左上一道弯高光，瓦头下落一条冷影。"""
    rng = random.Random(name)
    r = ramp(color, .82)
    im = Image.new('RGB', (size, size), r[0])
    n = size // tile
    for row in range(n, -2, -1):  # 自下而上叠，上一排压住下一排
        for k in range(-1, n + 1):
            tone = mix(r[2], random.Random(f'{name}{row % n}{k % n}').choice((r[1], r[3], r[2], r[2])), .45)
            x0, y0 = k * tile + (row % 2) * tile // 2, row * tile
            for y in range(tile + 3):
                inset = {tile + 2: 2, tile + 1: 1}.get(y, 0)
                for x in range(inset, tile - inset):
                    px, py = x0 + x, y0 + y
                    if not (0 <= px < size and 0 <= py < size):
                        continue
                    edge = y == tile + 2 or x == inset and y > tile or x == tile - 1 - inset
                    c = r[0] if edge else r[1] if y in (3, 4) or x == tile - 2 else r[4] if x == 2 and 5 <= y <= 8 else r[3] if x in (1, 2) else tone
                    im.putpixel((px, py), c)
    return im


def rings(color, rim, size=32):
    """端面年轮：间隔渐疏的平涂色环，树皮收一圈边。"""
    r = ramp(color, .7)
    im = Image.new('RGB', (size, size), rim)
    for y in range(1, size - 1):
        for x in range(1, size - 1):
            dx, dy = x - size * .47, y - size * .48
            d = math.hypot(dx, dy) + .8 * math.sin(3 * math.atan2(dy, dx))
            band = d / size * 32 % 5
            im.putpixel((x, y), r[1] if band < 1.2 else r[3] if band < 2.2 else r[2])
    return im


def foliage(name, color, size=32, count=42, solid=True):
    """叶簇：先铺冷暗的里层，再叠固有色，最后点受光叶片；每片上缘提亮。"""
    rng = random.Random(name)
    pale = min(rgb(color)) > 170  # 浅色花簇暗部要更重，否则只剩一片白
    r = ramp(vivid(color, 1.28))
    if pale:  # 淡色樱花：暗部走粉紫，不走灰
        c = rgb(color)
        r = [mix(c, (176, 98, 158), .55), mix(c, (232, 138, 184), .5), mix(c, (246, 176, 208), .42), c, mix(c, (255, 255, 250), .6)]
    im = Image.new('RGBA', (size, size))
    d = ImageDraw.Draw(im)
    for n in range(count):
        t = n / count
        tone = 1 if t < .42 else 2 if t < .78 else 3
        x, y = rng.randrange(size), rng.randrange(size)
        w, h = rng.randrange(3, 5), rng.randrange(2, 4)
        lean = rng.choice((-1, 0, 1))

        def leaf(a, b):
            d.polygon([(a - w, b + lean), (a - 1, b - h), (a + 1, b - h), (a + w, b - lean), (a + 1, b + h - 1), (a - 1, b + h)],
                      fill=r[tone] + (255,))
            d.line([(a - w + 1, b + lean), (a - 1, b - h + 1), (a + 1, b - h + 1)], fill=r[min(4, tone + 1)] + (255,))
            d.point((a + 1, b + h - 1), fill=r[tone - 1] + (255,))
        wrapped(im, leaf, x, y)
    return im
