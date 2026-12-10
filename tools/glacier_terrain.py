"""南极冰架与谷地冰川：连片冰体、冰舌断崖、收窄裂隙；全部使用原版密度函数。"""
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
        ('flow', -7, [1, .2]), ('crevasse', -5, [1, .12]),
        ('cross_crack', -6, [1, .18]), ('snow', -5, [1, .2]),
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
    # 沿海冰架高出海面二十余格，边缘为断裂和崩落区；避免一整面七十格高的平直墙。
    shelf = field('shelf', cache(smooth(mass, -.12, -.015)))
    coast_top = add(47, mul(shelf, add(42, add(mul(noise('upland'), 9), mul(noise('flow'), 4)))))
    # 中段宽广冰原仅有缓慢起伏，少数裸岩山脊打破天际线；不铺满裂隙与高频噪点。
    ridge = field('ridge', cache(smooth(absolute(noise('flow')), .12, .57)))
    nunatak = mul(smooth(absolute(noise('flow')), .48, .75), 38)
    plain_top = add(104, add(mul(noise('upland'), 13), add(mul(noise('snow'), 1.5), nunatak)))
    # 山谷冰舌的中心低而宽，两侧升起不对称岩壁。以连续噪声形成支谷，不做规则台阶。
    valley_top = add(108, add(mul(noise('upland'), 22), add(mul(ridge, 78), mul(noise('ice_grain'), mul(ridge, 9)))))
    body = field('body', cache(mix(mix(plain_top, valley_top, inland), coast_top, coast)))
    crack_a = add(1, mul(smooth(absolute(noise('crevasse')), .006, .037), -1))
    crack_b = mul(add(1, mul(smooth(absolute(noise('cross_crack')), .005, .023), -1)), .45)
    zone = smooth(noise('ice_grain'), .02, .25)
    cracks = field('cracks', cache(mul(mx(crack_a, crack_b), mul(zone, add(.4, mul(mx(coast, inland), .6))))))
    depth = mul(mul(cracks, cracks), add(19, mul(noise('flow'), 6)))
    top = field('top', cache(add(body, mul(depth, -1))))
    target = mul(add(top, NY), .075)
    # 冰内融水洞顺着低频流线穿行，洞顶至少留八格冰体；沿海洞口可通向海面。
    bed = field('bed', cache(add(72, add(mul(inland, 13), mul(noise('upland'), 3)))))
    horizontal = mul(add(absolute(noise('flow')), -.045), 18)
    vertical = mul(add(absolute(add(bed, NY)), -3), .3)
    roof = mul(add(8, mul(add(body, NY), -1)), .2)
    tunnel = field('tunnel', mx(mx(horizontal, vertical), roof))
    target = mn(target, tunnel)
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
