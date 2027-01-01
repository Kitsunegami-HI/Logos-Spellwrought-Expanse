"""长风平原：用原版密度函数形成连绵长坡，用原版噪声特征铺草浪；只改长风气候带，地底洞穴沿用现有密度。"""
from pathlib import Path
import copy
import json
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
from router_layers import reaches  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / 'src/main/resources/data/logos_dimension/worldgen'
NAMESPACE = 'logos_dimension:changfeng/'
# 长风平原的温度区间，native_worldgen.py 的气候范围与下面的压平遮罩共用这一处。
# 下界不能低于约 0.35：古榉林只长在网格温度 0 的湿润平地（湿度 -0.4、0；0.4 那一档归精灵森林），
# 多噪声里区间内距离恒为 0，区间一旦盖到温度 0 附近就把整片古榉林吞掉（#288 用 -0.35 时古榉林为 0）。
TEMPERATURE = (.35, .55)
# 地面平均高度，与长坡的起伏（格）。
BASE = 74
SWELL = 3
BROAD = 5
# 长坡：低频噪声的等值线天然是又长又弯、彼此平行的曲线，沿噪声值交替取坡顶与坡谷就得到绵延的长岗。
# 噪声一格 1024，典型梯度约 0.0016/格，坡顶到坡顶相隔 2×SWELL_STEP ≈ 160 格，典型坡度约一比九，走路不用跳。
SWELL_STEP = .13
# 草浪：同样取等值线，六档一轮，两档高草、四档短草。短草不到视线高度，高草成条而不成墙。
WAVE = ['minecraft:tall_grass'] * 2 + ['minecraft:short_grass'] * 4
WAVE_REPEATS = 8
# 散草补进草浪的空隙；野花只留零星几朵，银莲花（风花）为主。
SCATTER = [('minecraft:short_grass', 84), ('minecraft:tall_grass', 8),
           ('logos_dimension:journey_silver_anemone', 5), ('minecraft:oxeye_daisy', 3)]
# 每区块尝试次数。两者合计约八成五的地表有植被，与原先的覆盖率相当。
WAVE_COUNT, SCATTER_COUNT = 300, 180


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
    return add(mul(original, add(1, mul(-1, mask))), mul(target, mask))


def climate():
    """在已提交的维度与测试预设里定点改长风平原的温度区间；整条 native_worldgen 管线重跑时同样取 TEMPERATURE。"""
    for path in [DATA.parent / 'dimension/cloudsea.json', ROOT / 'gametest-packs/crucible/data/minecraft/worldgen/world_preset/flat.json']:
        doc = json.loads(path.read_text(encoding='utf-8'))
        generator = doc['generator'] if 'generator' in doc else doc['dimensions']['logos_dimension:cloudsea']['generator']
        boxes = [e for e in generator['biome_source']['biomes']
                 if e['biome'] == 'logos_dimension:cloudsea_silk_folds' and isinstance(e['parameters']['temperature'], list)]
        assert len(boxes) == 1, (path, len(boxes))
        boxes[0]['parameters']['temperature'] = list(TEMPERATURE)
        write(path, doc)


def noise(name, scale):
    return {'type': 'minecraft:noise', 'noise': name, 'xz_scale': scale, 'y_scale': 0}


def rise():
    """地面相对 BASE 的高度：大尺度缓升缓降 + 绵延长坡 + 半格左右的细微起伏。"""
    write(DATA / 'noise/changfeng/swell.json', {'firstOctave': -10, 'amplitudes': [1.0]})
    swell = NAMESPACE + 'swell'
    crests = ramp(noise(swell, 1), [(round(i * SWELL_STEP, 6), SWELL if i % 2 == 0 else -SWELL) for i in range(-7, 8)])
    # 麦田平原借用这块地面，怪圈需要平地：麦田稀有噪声接近阈值（0.2，见 wheat_plains.py）时长坡渐渐放平。
    calm = ramp(noise('logos_dimension:wheat/rarity', 1), [(.1, 1), (.2, 0)])
    return add(add(mul(BROAD, noise(swell, .4)), mul(crests, calm)), mul(.6, noise('minecraft:surface', .02)))


def state(name):
    seasonal = name.startswith('logos_dimension:journey_')
    return {'Name': name, **({'Properties': {'season': '0'}} if seasonal else {})}


def floors():
    """先铺成条的草浪，再用散草与零星风花补空；两层都是原版 simple_block。"""
    def configured(name, provider):
        write(DATA / f'configured_feature/{name}.json', {'type': 'minecraft:simple_block', 'config': {'to_place': provider}})
    configured('cloudsea_silk_folds_floor', {
        'type': 'minecraft:noise_provider', 'seed': 740031,
        # 噪声一格 250 格地面，典型梯度约 0.0066/格：一轮草浪约 36 格，其中高草约 12 格宽。
        'noise': {'firstOctave': 0, 'amplitudes': [1.0]}, 'scale': .004,
        'states': [state(name) for name in WAVE * WAVE_REPEATS]})
    configured('changfeng_scatter', {'type': 'minecraft:weighted_state_provider',
                                     'entries': [{'data': state(name), 'weight': weight} for name, weight in SCATTER]})
    path = DATA / 'placed_feature/cloudsea_silk_folds_floor.json'
    waves = json.loads(path.read_text(encoding='utf-8'))
    waves['placement'][0]['count'] = WAVE_COUNT
    write(path, waves)
    scatter = copy.deepcopy(waves)
    scatter['feature'] = 'logos_dimension:changfeng_scatter'
    scatter['placement'][0]['count'] = SCATTER_COUNT
    write(DATA / 'placed_feature/changfeng_scatter.json', scatter)
    path = DATA / 'biome/cloudsea_silk_folds.json'
    biome = json.loads(path.read_text(encoding='utf-8'))
    features = biome['features'][9]
    if scatter['feature'] not in features:
        features.insert(features.index('logos_dimension:cloudsea_silk_folds_floor') + 1, scatter['feature'])
    write(path, biome)


def main():
    climate()
    floors()
    path = DATA / 'noise_settings/journey.json'
    settings = json.loads(path.read_text(encoding='utf-8'))
    router = settings['noise_router']
    functions = DATA / 'density_function/changfeng'
    # 再运行时不重复套混合层；原始地形与深度只保存一次。外面已经包了别的层（如浅水泽原）时，
    # 长风这一层还在引用链上，只重写自己的函数，不把外层存成原值（否则两层互相引用成环），见 router_layers.py。
    layered = {key: reaches(router[key], NAMESPACE + name)
               for key, name in [('final_density', 'terrain'), ('depth', 'depth'), ('preliminary_surface_level', 'surface')]}
    if not layered['final_density']:
        write(functions / 'original.json', router['final_density'])
    if not layered['depth']:
        write(functions / 'original_depth.json', add(router['depth'], 0))
    # 注册表文件根节点不接受引用字符串，引用需要包在一个原版函数里。
    saved_depth = json.loads((functions / 'original_depth.json').read_text(encoding='utf-8'))
    if isinstance(saved_depth, str):
        write(functions / 'original_depth.json', add(saved_depth, 0))
    if not layered['preliminary_surface_level']:
        write(functions / 'original_surface.json', router['preliminary_surface_level'])
    mask = ramp('minecraft:overworld/erosion', [(-.05, 0), (.15, 1), (1.2, 1)])
    for coordinate, points in [
        (router['temperature'], [(round(TEMPERATURE[0] - .2, 6), 0), (TEMPERATURE[0], 1), (TEMPERATURE[1], 1), (round(TEMPERATURE[1] + .2, 6), 0)]),
        (router['vegetation'], [(-1.2, 0), (-.95, 1), (.2, 1), (.4, 0)]),
        ('minecraft:overworld/continents', [(-.1, 0), (0, 1), (1.05, 1), (1.2, 0)]),
    ]:
        mask = mul(mask, ramp(coordinate, points))
    write(functions / 'region.json', {'type': 'minecraft:cache_2d', 'argument': mask})
    write(functions / 'rise.json', {'type': 'minecraft:cache_2d', 'argument': rise()})
    # 每格高度对应密度 0.05，地面正好落在 BASE + rise。
    target = add({'type': 'minecraft:y_clamped_gradient', 'from_y': BASE - 14, 'to_y': BASE + 14, 'from_value': .7, 'to_value': -.7},
                 mul(.05, NAMESPACE + 'rise'))
    above_caves = {'type': 'minecraft:y_clamped_gradient', 'from_y': 48, 'to_y': 64, 'from_value': 0, 'to_value': 1}
    write(functions / 'terrain.json', mix(NAMESPACE + 'original', target, mul(NAMESPACE + 'region', above_caves)))
    # 群系深度同时随新地表移动，避免平原表面被原先山体的地下群系占据。
    depth = {'type': 'minecraft:y_clamped_gradient', 'from_y': -64, 'to_y': 320, 'from_value': 2.15625, 'to_value': -3.84375}
    depth = add(depth, mul(6 / 384, NAMESPACE + 'rise'))
    write(functions / 'depth.json', mix(NAMESPACE + 'original_depth', depth, NAMESPACE + 'region'))
    surface = add(BASE, NAMESPACE + 'rise')
    write(functions / 'surface.json', {'type': 'minecraft:cache_2d', 'argument': mix(NAMESPACE + 'original_surface', surface, NAMESPACE + 'region')})
    for key, name in [('final_density', 'terrain'), ('depth', 'depth'), ('preliminary_surface_level', 'surface')]:
        if not layered[key]:
            router[key] = NAMESPACE + name
    write(path, settings)


if __name__ == '__main__':
    main()
