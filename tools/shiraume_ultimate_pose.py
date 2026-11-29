# -*- coding: utf-8 -*-
"""白梅奥义的亮相动作 `ult_iai`（docs/SHIRAUME_COMPANION.md 第 11 节「亮相」）：写进她的动画文件。

居合的架势：右手横过身前握住左腰那把流火的刀柄，刀身贴着左胯往后斜下（像收在看不见的鞘里），左手按在刀柄后面托着；
重心压低、右脚在前，上身微微前倾、往左拧，头仍看着前方；九条尾巴炸开成扇面。停在拔刀前一刻。
刀在第 0.4 秒才凝出来（服务端 ShiraumeUltimatePose.IGNITE），那时右手已经到刀柄上。

刀和双手由战斗动作的解算器（tools/combat_author.py 的 Baker）在她自己的骨架上解（同 tools/chain_cutin_poses.py 的连携切入姿势），
手一定握在刀柄上；尾巴整束翘起、九条往两边张开、蓬开。亮相以后的出手接她的逆袈裟（ryuka_gyaku，起手刀就压在左下身后）。

用法：uv run --with numpy --with pillow python tools/shiraume_ultimate_pose.py   （改完直接写回动画文件，别的动作一个字节不变）
"""
import json

from pathlib import Path

from combat_author import Baker, bedrock
from chain_cutin_poses import ANIMS, NO_POSITION, SHIRAUME_RIG, SOLVED, skeleton

ASSET = 'shiraume_companion'
NAME = 'ult_iai'
#: 动作多长（秒）：同服务端的亮相（ShiraumeUltimatePose.POSE 刻）。播完停在最后一帧。
LENGTH = 3.0
#: 尾巴：几秒里展开；整束往上翘几度，九条各往外再张开几度（两边的最多）、蓬开几成（同她吓一跳 act_startle 时尾巴炸开的样子）。
TAILS_OPEN = 0.9
TAIL_RAISE, TAIL_SPREAD, TAIL_FLUFF = 12.0, 16.0, 1.12

# 刀、手在躯干坐标（两肩中点为原点、臂长为单位；前 -Z、上 +Y、她的右手 +X）；hips 以髋高为单位；脚 (x, y, z, 转角)。
# 刀向一直朝后（刀凝出来以前看不见，手先走到刀柄上），免得插值时刀翻面。
BLADE = (-0.28, -0.32, 0.9)
EDGE = (0.0, 0.95, 0.32)
REST_FEET = dict(rfoot=(0.11, 0, 0, 0), lfoot=(-0.11, 0, 0, 0))
STANCE = dict(rfoot=(0.24, 0, -0.34, -8), lfoot=(-0.3, 0, 0.3, 22))
KEYS = [
    # 站着：右手垂在身侧
    dict(t=0.0, grip=(0.42, -0.92, -0.1), blade=BLADE, edge=EDGE, lmode='free', lhand=(-0.42, -0.95, -0.02), lpole=(-1, 0, 0.3),
         hips=(0, 0, 0), up=(0, 0, 0), head=(0, 0, 0), **REST_FEET),
    # 右手横过小腹前
    dict(t=0.2, grip=(0.08, -0.72, -0.48), blade=BLADE, edge=EDGE, lhand=(-0.42, -0.85, -0.1),
         hips=(0, -0.05, 0), up=(5, -6, 0), head=(-2, 6, 0)),
    # 握住左腰的刀柄，刀从这里凝出来；左手按到刀柄后面
    dict(t=0.4, grip=(-0.2, -0.66, -0.36), blade=BLADE, edge=EDGE, lhand=(-0.4, -0.7, -0.12),
         hips=(0, -0.1, 0.02), up=(10, -13, 0), head=(-6, 12, 0), **STANCE),
    # 沉到底：拔刀前一刻
    dict(t=0.9, grip=(-0.22, -0.66, -0.36), blade=BLADE, edge=EDGE, lhand=(-0.41, -0.7, -0.12),
         hips=(0, -0.15, 0.03), up=(13, -16, 0), head=(-9, 15, 0)),
    # 停住，只剩一点呼吸
    dict(t=2.0, grip=(-0.22, -0.67, -0.36), blade=BLADE, edge=EDGE, lhand=(-0.41, -0.71, -0.12),
         hips=(0, -0.165, 0.03), up=(14, -16, 0), head=(-9, 15, 0)),
    dict(t=LENGTH, grip=(-0.22, -0.66, -0.36), blade=BLADE, edge=EDGE, lhand=(-0.41, -0.7, -0.12),
         hips=(0, -0.155, 0.03), up=(13, -16, 0), head=(-9, 15, 0)),
]


def clip():
    return dict(name=NAME, length=LENGTH, loop='hold', keys=KEYS, stance=REST_FEET)


def tails():
    """尾巴：第 0 刻是待机的样子，TAILS_OPEN 秒里整束翘起、九条往两边张开成扇面、蓬开，之后停住。"""
    def track(end):
        mid = [round(v * 0.75, 4) for v in end]
        return {'0.0': {'post': [0.0, 0.0, 0.0], 'lerp_mode': 'catmullrom'},
                f'{TAILS_OPEN * 0.55:g}': {'post': mid, 'lerp_mode': 'catmullrom'},
                f'{TAILS_OPEN:g}': {'post': end, 'lerp_mode': 'catmullrom'},
                f'{LENGTH:g}': {'post': end, 'lerp_mode': 'catmullrom'}}

    def fluff(end):
        mid = round(1 + (end - 1) * 0.75, 4)
        return {'0.0': {'post': [1.0, 1.0, 1.0], 'lerp_mode': 'catmullrom'},
                f'{TAILS_OPEN * 0.55:g}': {'post': [mid] * 3, 'lerp_mode': 'catmullrom'},
                f'{TAILS_OPEN:g}': {'post': [end] * 3, 'lerp_mode': 'catmullrom'},
                f'{LENGTH:g}': {'post': [end] * 3, 'lerp_mode': 'catmullrom'}}

    out = {'Tail': {'rotation': track([TAIL_RAISE, 0.0, 0.0])}}
    for i in range(1, 10):
        # Plume01 在一头、Plume09 在另一头，05 在正中
        k = (i - 5) / 4
        out[f'Plume{i:02d}_01'] = {'rotation': track([0.0, 0.0, round(TAIL_SPREAD * k, 4)]), 'scale': fluff(TAIL_FLUFF)}
    return out


def build(clips):
    sk = skeleton(ASSET, SHIRAUME_RIG)
    c = clip()
    frames = Baker(sk).bake(c, 20)
    anim = bedrock([c], {NAME: frames}, sk, SOLVED, markers=False)['animations'][NAME]
    bones = {}
    for bone, channels in anim['bones'].items():
        bones[bone] = {ch: track for ch, track in channels.items() if not (ch == 'position' and bone in NO_POSITION)}
    bones.update(tails())
    return {'animation_length': LENGTH, 'loop': 'hold_on_last_frame', 'bones': bones}


def main():
    path = ANIMS / f'{ASSET}.animation.json'
    text = path.read_text(encoding='utf-8')
    data = json.loads(text)
    clips = data['animations']
    clips[NAME] = build(clips)
    if '\n' in text.strip():
        out = json.dumps(data, ensure_ascii=False, indent=1)
    else:
        out = json.dumps(data, ensure_ascii=False, separators=(',', ':'))
    path.write_text(out + ('\n' if text.endswith('\n') else ''), encoding='utf-8', newline='')
    print(ASSET, NAME, len(clips[NAME]['bones']), 'bones')


if __name__ == '__main__':
    main()
