"""南极冰架与谷地冰川：U 形谷冰舌、成组裂隙、崩解断崖与碎海冰；全部使用原版密度函数。"""
from pathlib import Path
import json

ROOT = Path(__file__).resolve().parent.parent
D = ROOT / 'src/main/resources/data/logos_dimension/worldgen'
NS = 'logos_dimension:glacier/'
NY = {'type': 'minecraft:y_clamped_gradient', 'from_y': -64, 'to_y': 320, 'from_value': 64, 'to_value': -320}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8', newline='\n')


def add(a, b): return {'type': 'minecraft:add', 'argument1': a, 'argument2': b}
def mul(a, b): return {'type': 'minecraft:mul', 'argument1': a, 'argument2': b}
def mx(a, b): return {'type': 'minecraft:max', 'argument1': a, 'argument2': b}
def mn(a, b): return {'type': 'minecraft:min', 'argument1': a, 'argument2': b}
def absolute(a): return {'type': 'minecraft:abs', 'argument': a}
def clamp(a, lo=0, hi=1): return {'type': 'minecraft:clamp', 'input': a, 'min': lo, 'max': hi}
def ramp(a, lo, hi): return clamp(mul(add(a, -lo), 1 / (hi - lo)))


def smooth(a, lo, hi):
    t = ramp(a, lo, hi)
    return mul(mul(t, t), add(3, mul(t, -2)))


def mix(a, b, m): return add(mul(a, add(1, mul(m, -1))), mul(b, m))
def cache(a): return {'type': 'minecraft:cache_2d', 'argument': a}
def noise(name): return {'type': 'minecraft:noise', 'noise': 'logos_dimension:glacier_' + name, 'xz_scale': 1, 'y_scale': 0}


def field(name, value):
    write(D / 'density_function/glacier' / (name + '.json'), value)
    return NS + name


def main():
    path = D / 'noise_settings/journey.json'
    settings = json.loads(path.read_text(encoding='utf-8'))
    router = settings['noise_router']
    for key, saved in [('final_density', 'original'), ('depth', 'original_depth'), ('preliminary_surface_level', 'original_surface')]:
        if router[key] != NS + {'final_density': 'terrain', 'depth': 'depth', 'preliminary_surface_level': 'surface'}[key]:
            field(saved, add(router[key], 0))
    for name, octave, amps in [
        ('mass', -8, [1, .35, .12]), ('upland', -9, [1, .4]),
        ('flow', -8, [1, .15]), ('stress', -8, [1]), ('crevasse', -7, [1, .2]),
        ('cross_crack', -5, [1, .3]), ('berg', -6, [1, .2]), ('snow', -7, [1, .3, .2]),
        ('moraine', -7, [1, .3]), ('ice_grain', -4, [1, .25]),
    ]:
        write(D / 'noise' / ('glacier_' + name + '.json'), {'firstOctave': octave, 'amplitudes': amps})
    t = router['temperature']
    c = 'minecraft:overworld/continents'
    e = 'minecraft:overworld/erosion'
    w = 'minecraft:overworld/ridges'
    # 极寒带由海向陆连续分区。只在整个冰川区的外边缘减弱，不在三种冰川地貌之间挖出接缝。
    cold = smooth(mul(t, -1), .60, .70)
    coverage = mx(add(1, mul(smooth(c, .475, .525), -1)), smooth(mul(e, -1), .25, .38))
    old_valley = mul(mul(smooth(c, .525, .66), smooth(mul(e, -1), .25, .42)),
                     mul(smooth(mul(t, -1), .20, .35), smooth(absolute(w), .175, .27)))
    gate = field('gate', cache(mx(mul(cold, coverage), old_valley)))
    coast = field('coast', cache(add(1, mul(smooth(c, -.40, -.22), -1))))
    inland = field('inland', cache(mul(smooth(c, .11, .24), smooth(mul(e, -1), .25, .42))))
    icefield = field('icefield', cache(mul(add(1, mul(coast, -1)), add(1, mul(inland, -1)))))
    mass = field('mass', cache(noise('mass')))
    flow = field('flow', cache(absolute(noise('flow'))))
    # 沿海冰架高出海面二十余格。海陆界线压在几格以内成为崩解断崖，再用短波噪声咬出缺口，不做斜坡。
    edge = add(mass, mul(noise('cross_crack'), .05))
    shelf = field('shelf', cache(smooth(edge, -.06, -.035)))
    # 平顶冰山从冰架上断下，散在海湾里。
    berg = mul(smooth(noise('berg'), .30, .35), add(28, mul(noise('cross_crack'), 5)))
    coast_top = add(47, mx(mul(shelf, add(40, add(mul(noise('upland'), 9), mul(noise('cross_crack'), 2)))), berg))
    # 中段宽广冰原仅有缓慢起伏，少数裸岩山脊（冰原岛峰）打破天际线。
    nunatak = mul(smooth(flow, .46, .70), 42)
    plain_top = add(104, add(mul(noise('upland'), 13), add(mul(noise('snow'), 1.5), nunatak)))
    # U 形谷：约六十格宽的平缓冰舌，两侧岩壁起步最陡、向上变缓；冰舌中央略鼓，边缘消融得低一些。
    wall = ramp(flow, .18, .46)
    ridge = field('ridge', cache(mul(wall, add(2, mul(wall, -1)))))
    valley_top = add(108, add(mul(noise('upland'), 22), add(mul(ramp(flow, 0, .18), -4),
                     add(mul(ridge, 74), mul(noise('ice_grain'), mul(ridge, 9))))))
    body = field('body', cache(mix(mix(plain_top, valley_top, inland), coast_top, coast)))
    # 裂隙是同一应力场的等值线：反复对折得到等间距的三角波，成组、近似平行、微弯，两端随受力区变浅收尾。
    wave = absolute(mul(noise('stress'), 22))
    for half in [16, 8, 4, 2, 1]: wave = absolute(add(wave, -half))
    crack = add(1, mul(smooth(wave, .06, .26), -1))
    front = mul(coast, mul(smooth(mass, -.06, 0), add(1, mul(smooth(mass, .05, .22), -1))))
    zone = mx(smooth(noise('crevasse'), 0, .30), front)
    strength = mul(add(.35, mul(mx(front, inland), .65)),
                   mul(add(1, mul(mul(ridge, inland), -1)), mx(add(1, mul(coast, -1)), shelf)))
    cracks = field('cracks', cache(mul(crack, mul(zone, strength))))
    top = field('top', cache(add(body, mul(cracks, -22))))
    target = mul(add(top, NY), .075)
    # 冰内融水洞顺着低频流线穿行，椭圆断面，洞顶至少留八格冰体；沿海洞口可通向海面。
    bed = field('bed', cache(add(72, add(mul(inland, 13), mul(noise('upland'), 3)))))
    across, rise = mul(flow, 1 / .045), mul(add(bed, NY), 1 / 4)
    bore = mul(add(add(mul(across, across), mul(rise, rise)), -1), .4)
    roof = mul(add(8, mul(add(body, NY), -1)), .2)
    tunnel = field('tunnel', mx(bore, roof))
    target = mn(target, tunnel)
    # 海冰：三格厚的浮冰板，只露出水面一格，被水道切成碎块；只在冰海里出现，下面仍是海水。
    leads = mn(absolute(noise('cross_crack')), absolute(noise('berg')))
    plates = mn(mn(mul(add(leads, -.055), 8), mul(add(noise('crevasse'), .12), 8)), mul(add(coast, -.95), 20))
    slab = add(2, mul(absolute(add(62, NY)), -1))
    floes = field('floes', mn(cache(plates), slab))
    target = mx(target, floes)
    above = {'type': 'minecraft:y_clamped_gradient', 'from_y': 38, 'to_y': 57, 'from_value': 0, 'to_value': 1}
    weight = mul(gate, above)
    def choose(input_value, inside, outside, lo=1):
        return {'type': 'minecraft:range_choice', 'input': input_value, 'min_inclusive': lo,
                'max_exclusive': 2, 'when_in_range': inside, 'when_out_of_range': outside}
    # 核心区不必同时计算权重为零的原山体；过渡带仍保留原公式，深层仍使用原版洞穴。
    field('terrain', choose(weight, target, choose(weight, mix(NS + 'original', target, weight), NS + 'original', .000001)))
    field('depth', mix(NS + 'original_depth', mul(add(body, NY), 1 / 384), gate))
    field('surface', cache(choose(gate, body, mix(NS + 'original_surface', body, gate))))
    router['final_density'] = NS + 'terrain'
    router['depth'] = NS + 'depth'
    router['preliminary_surface_level'] = NS + 'surface'
    write(path, settings)


if __name__ == '__main__':
    main()
