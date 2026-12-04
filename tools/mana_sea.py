"""魔潮海：远行大陆的魔法海洋，三个群系按魔力浓度分层，全部用原版方块、原版特征类型和原版生物。

设计见 docs/MANA_SEA.md。入口脚本，在长风草原（tools/changfeng_plains.py）之后运行，反复运行不会叠加修改：

    python tools/mana_sea.py

本文件负责：噪声参数、三个群系文件（水色、雾、刷怪、特征接线）、维度与测试预设里的气候盒子。其余部分：
- tools/mana_sea_terrain.py：压平遮罩、海底台阶与沙脊沟槽、涡流凹地、浮空礁岛、群系深度、预估地表、海床地表规则；
- tools/mana_sea_features.py：海草海带、磷光珊瑚带、紫水晶簇、崖壁色脉、深海幽光；
- tools/mana_sea_ruins.py：沉没符文石阵的三种 NBT、风化处理、模板池、结构、结构集与群系标签；
- tools/mana_sea_sky_lakes.py：魔力泡泡的贴图与模型，靛潮海天湖的三种 NBT、模板池、结构、结构集与群系标签。
"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from mana_sea_common import (DATA, NS, SHALLOWS, REACH, ABYSS, BIOMES, EROSION, CONTINENTS, OFFSET,  # noqa: E402
                             CLIMATE_FILES, write, cloudsea_entries)
import mana_sea_features as features  # noqa: E402
import mana_sea_terrain as terrain  # noqa: E402
import mana_sea_ruins as ruins  # noqa: E402
import mana_sea_sky_lakes as sky_lakes  # noqa: E402


def noises():
    for name, first, amps in [
        ('mana_sea_ridges', -5, [1.0, 0.5]),      # 沙脊：约 32 格一道
        ('mana_sea_warp', -8, [1.0, 0.5]),        # 扭曲沙脊走向，约 256 格尺度
        ('mana_sea_vortex', -7, [1.0]),           # 涡流：凹地与礁岛共用
        ('mana_sea_islands', -4, [1.0, 0.5]),     # 礁岛底部的参差
        ('mana_sea_bed', -4, [1.0, 0.6, 0.3]),    # 海床材质分带
        ('mana_sea_reef', -7, [1.0, 0.3]),        # 磷光带走线
    ]:
        write(DATA / f'noise/{name}.json', {'firstOctave': first, 'amplitudes': amps})


def spawner(kind, weight, low, high):
    return {'type': 'minecraft:' + kind, 'weight': weight, 'minCount': low, 'maxCount': high}


# 水色与水下雾：青 → 靛 → 紫，雾距越深越近。
BIOME_DEF = {
    SHALLOWS: dict(water='#3fd3c8', fog='#1f8f9a', fog_scale=1.0,
                   spawners={'water_ambient': [spawner('cod', 10, 3, 6), spawner('salmon', 8, 2, 5),
                                               spawner('tropical_fish', 15, 4, 8)]}),
    REACH: dict(water='#3b4fd8', fog='#1d2a7a', fog_scale=0.75,
                spawners={'water_creature': [spawner('dolphin', 4, 1, 3)],
                          'water_ambient': [spawner('cod', 6, 3, 5), spawner('tropical_fish', 6, 3, 6)]}),
    ABYSS: dict(water='#5a2fb0', fog='#140b2e', fog_scale=0.5,
                spawners={'water_creature': [spawner('squid', 8, 1, 4)],
                          'underground_water_creature': [spawner('glow_squid', 10, 2, 4)]}),
}


def biomes(steps):
    for name, d in BIOME_DEF.items():
        write(DATA / f'biome/{name}.json', {
            'attributes': {
                'minecraft:visual/water_fog_color': d['fog'],
                'minecraft:visual/water_fog_end_distance': {'argument': d['fog_scale'], 'modifier': 'multiply'},
            },
            'has_precipitation': True,
            'temperature': 0.5,
            'downfall': 0.5,
            'effects': {'water_color': d['water']},
            'carvers': ['minecraft:cave', 'minecraft:cave_extra_underground', 'minecraft:canyon'],
            'spawners': d['spawners'],
            'spawn_costs': {},
            'features': steps[name],
        })


def climate():
    for path in CLIMATE_FILES:
        doc, entries = cloudsea_entries(path)
        entries[:] = [e for e in entries if e['biome'].split(':')[1] not in BIOMES]
        at = next(i for i, e in enumerate(entries) if e['biome'] == 'logos_dimension:cloudsea_silk_folds'
                  and isinstance(e['parameters']['temperature'], list)) + 1
        for name in reversed(BIOMES):
            entries.insert(at, {'biome': NS + name, 'parameters': {
                'temperature': [-1.2, 1.2], 'humidity': [-1.2, 1.2], 'continentalness': CONTINENTS[name],
                'erosion': EROSION, 'weirdness': [-1.2, 1.2], 'depth': 0, 'offset': OFFSET}})
        write(path, doc)


def main():
    noises()
    biomes(features.write_all())
    climate()
    path = DATA / 'noise_settings/journey.json'
    settings = json.loads(path.read_text(encoding='utf-8'))
    terrain.write_all(settings)
    write(path, settings)
    ruins.write_all()
    sky_lakes.write_all()


if __name__ == '__main__':
    main()
