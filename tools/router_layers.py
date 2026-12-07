"""远行大陆噪声路由的「外包一层」：长风草原、魔潮海等脚本各自把 final_density / depth / preliminary_surface_level
换成自己的混合函数，原来的值存进自己的 original*.json。

几层叠在一起时，只看路由当前的值是不是自己那一层不够：另一层包在外面以后，路由指向的是外层，
再按「不是自己就保存原值」处理，会把外层存成自己的 original，而外层的 original 又指回自己，成环。
所以先沿引用链往下找：自己已经在链上（不管在哪一层），就只重写自己的函数文件，不动路由和 original。
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FUNCTIONS = ROOT / 'src/main/resources/data/logos_dimension/worldgen/density_function'
NS = 'logos_dimension:'


def _refs(value):
    """一个密度函数里直接引用的本附属函数 ID。"""
    if isinstance(value, str):
        return [value] if value.startswith(NS) else []
    if isinstance(value, dict):
        return [r for v in value.values() for r in _refs(v)]
    if isinstance(value, list):
        return [r for v in value for r in _refs(v)]
    return []


def reaches(value, target):
    """从 value 出发沿本附属的函数文件往下找，能不能走到 target（如 'logos_dimension:mana_sea/terrain'）。"""
    seen, stack = set(), _refs(value)
    while stack:
        ref = stack.pop()
        if ref == target:
            return True
        if ref in seen:
            continue
        seen.add(ref)
        path = FUNCTIONS / (ref[len(NS):] + '.json')
        if path.exists():
            stack.extend(_refs(json.loads(path.read_text(encoding='utf-8'))))
    return False
