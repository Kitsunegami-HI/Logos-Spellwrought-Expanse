# -*- coding: utf-8 -*-
"""拉塞塔奥义的亮相动作 ultimate_pose（docs/LACERTA_COMPANION.md 第 22 节「亮相」）：用她模型里已有的几段动作取样拼出来，
写进 lacerta_companion.animation.json（文件是一整行压缩的 JSON，读进来再原样写回，只多这一段）。

拼法：每根骨骼在几个关键时刻取某一段动作某一刻的姿势，按 catmullrom 连起来。
  0.00 秒  备战：炽焰突刺第 0 刻（同剑招待机，剑反手垂在身后）
  0.55 秒  起势：翅膀展开一半，剑往上抬（拔剑第 0.35 秒的手臂）
  1.10 秒  举剑：翅膀全展（晒翅第 1.75 秒），手臂和剑是拔剑第 0.5 秒（剑竖在右肩前、剑尖朝天，脸露在外面），身子略转向右前方（10°），站直
  1.75 秒  停一停，胸口微微起伏（龙炎顺着剑身燃起，特效在客户端）
  2.40 秒  转身压低重心、剑锋前指：炽突刺第 0.12 秒（冲出去前那一下），翅膀往后收成流线（突刺第 0.15 秒）
  2.45 秒  定住（动作停在最后一帧，交还镜头时她一直蓄着势）
脸上的骨骼不动（表情由 face_battle 管），腿和整体位置不取拔剑的，只在原地。
举剑那一帧是在游戏里把她定在几段动作的不同时刻截图挑的（坠星第 0.27 秒剑在脑后、剑尖朝下，看不见剑身，不用）。

用法：python tools/lacerta_ultimate_pose.py（重复跑会先删掉旧的再写）
"""
import json
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PATH = os.path.join(ROOT, 'src/main/resources/assets/logos_dimension/geckolib/animations/entity/lacerta_companion.animation.json')
NAME = 'ultimate_pose'
LENGTH = 2.45

FACE = re.compile(r'Eye|Lid|Iris|Pupil|Shine|Sparkle|Lash|Tear|Mouth|Brow|Blush|Mark')


def keyed(value):
    """一个通道的关键帧：[(秒, [x, y, z])]，按时间排好。"""
    if isinstance(value, list):
        return [(0.0, [float(v) for v in value])]
    out = []
    for t, v in value.items():
        if isinstance(v, dict):
            v = v.get('post', v.get('vector', v.get('pre')))
        out.append((float(t), [float(x) for x in v]))
    out.sort(key=lambda p: p[0])
    return out


def sample(anims, clip, bone, channel, t):
    """{@code clip} 里 {@code bone} 的 {@code channel} 在第 {@code t} 秒的值（线性插值）；没有这根骨骼、这个通道就是 0。"""
    v = anims[clip]['bones'].get(bone, {}).get(channel)
    if v is None:
        return [0.0, 0.0, 0.0]
    keys = keyed(v)
    if t <= keys[0][0]:
        return list(keys[0][1])
    for (t0, a), (t1, b) in zip(keys, keys[1:]):
        if t0 <= t <= t1:
            k = 0 if t1 == t0 else (t - t0) / (t1 - t0)
            return [a[i] + (b[i] - a[i]) * k for i in range(3)]
    return list(keys[-1][1])


def lerp(a, b, k):
    return [a[i] + (b[i] - a[i]) * k for i in range(3)]


def group(bone):
    if bone.startswith('Wing'):
        return 'wing'
    if bone == 'Weapon' or ('Arm' in bone or 'Hand' in bone or 'Pauldron' in bone or 'Vambrace' in bone):
        return 'arm'
    if bone in ('UpBody', 'UpperBody', 'AllHead', 'Head'):
        return 'torso'
    if bone == 'AllBody':
        return 'all'
    return 'rest'


def compose(anims):
    ready = ('crimson_crimson_thrust', 0.0)
    lunge = ('crimson_crimson_thrust', 0.12)
    swept = ('crimson_crimson_thrust', 0.15)
    raise_mid = ('crimson_draw', 0.35)
    overhead = ('crimson_draw', 0.5)
    spread = ('act_wingspan', 1.75)
    sources = [ready, lunge, swept, raise_mid, overhead, spread]
    bones = set()
    for clip, _ in sources:
        bones.update(b for b in anims[clip]['bones'] if not FACE.search(b))

    def at(src, bone, ch):
        return sample(anims, src[0], bone, ch, src[1])

    def pose(bone, ch, phase):
        g = group(bone)
        r0 = at(ready, bone, ch)
        if phase == 'ready':
            return r0
        if phase == 'lunge':
            if g == 'wing':
                return at(swept, bone, ch)
            v = at(lunge, bone, ch)
            if bone == 'AllBody' and ch == 'position':
                v = [0.0, v[1], 0.0]          # 压低重心，不往前挪（往前冲在后面那一段里）
            return v
        if g == 'wing':
            full = at(spread, bone, ch)
            return lerp(r0, full, .5) if phase == 'mid' else full
        if g in ('arm', 'torso'):
            src = raise_mid if phase == 'mid' else overhead
            v = at(src, bone, ch)
            if phase == 'breath' and bone == 'UpperBody' and ch == 'rotation':
                v = [v[0] - 2.5, v[1], v[2]]
            return v
        if g == 'all':
            if ch == 'position':
                return [0.0, 0.0, 0.0]        # 站直
            return [0.0, 5.0 if phase == 'mid' else 10.0, 0.0]   # 举剑时身子略转向她右前方（镜头多半在那一边）
        return r0                              # 腿、尾巴、头发：备战的样子

    times = [(0.0, 'ready'), (0.55, 'mid'), (1.10, 'over'), (1.75, 'breath'), (2.40, 'lunge'), (LENGTH, 'lunge')]
    out = {}
    for bone in sorted(bones):
        entry = {}
        for ch in ('rotation', 'position'):
            frames = {}
            prev = None
            for t, phase in times:
                v = pose(bone, ch, phase)
                if ch == 'rotation' and prev is not None:
                    # 每个分量都走近的那一边（差 360° 是同一个角），免得手臂绕一大圈
                    v = [x - 360 * round((x - p) / 360) for x, p in zip(v, prev)]
                prev = v
                v = [round(x, 4) for x in v]
                frames[f'{t:.2f}'.rstrip('0').rstrip('.') if t else '0.0'] = {'post': v, 'lerp_mode': 'catmullrom'}
            values = [f['post'] for f in frames.values()]
            if all(abs(x) < 1e-4 for v in values for x in v):
                continue
            entry[ch] = frames
        if entry:
            out[bone] = entry
    return {'loop': 'hold_on_last_frame', 'animation_length': LENGTH, 'bones': out}


def main():
    raw = open(PATH, encoding='utf-8').read()
    data = json.loads(raw)
    anims = data['animations']
    anims.pop(NAME, None)
    anims[NAME] = compose(anims)
    text = json.dumps(data, ensure_ascii=False, separators=(',', ':'))
    with open(PATH, 'w', encoding='utf-8', newline='') as f:
        f.write(text)
    print(f'{NAME}: {len(anims[NAME]["bones"])} bones, {LENGTH}s')


if __name__ == '__main__':
    main()
