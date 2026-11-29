# -*- coding: utf-8 -*-
"""精灵公主奥义的亮相动作（docs/ELF_PRINCESS_COMPANION.md 第 11 节）：写进她动画文件里的 `ult_pose`。

亮相前 18 刻她合手祈愿（她自己的 `act_pray`，misc 控制器），新苗在她脚下抽枝化箭；第 18 刻起 combat 控制器接上这一段：
从祈愿那一刻的姿势（取 `act_pray` 第 0.9 秒）用半秒慢慢转成拉弓的架势——两臂同她平时拉弓（`use_mainhand:bow`），
右脚往前半步、左脚往后撑，上身往后仰一点、侧过来，头抬起来看箭指的天空——之后一直停在满弓（hold_on_last_frame）。
手臂朝天的那一截仰角由渲染器按她的视线加（npcAiming），这里只写水平拉弓的样子。表情、眼睛、嘴不写，交给表情动作（`face_*`）。

用法：uv run python tools/princess_ultimate_pose.py   （改完直接写回她的 animation.json）
数值和 Blockbench 导出的 Bedrock 动画一致：腿 x 负是往前，上身、头 x 正是往前低。
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FILE = ROOT / 'src/main/resources/assets/logos_dimension/geckolib/animations/entity/elf_princess_companion.animation.json'

NAME = 'ult_pose'
# 祈愿的姿势取在 act_pray 的第几秒（她第 18 刻接过来，正好是祈愿播到这里）
PRAY_AT = 0.9
# 转成拉弓架势用几秒；整段多长（亮相 60 刻里第 18 刻开始，到 60 刻）
TURN, LENGTH = 0.5, 2.1
# 拉弓的架势：在 use_mainhand:bow 的两臂上加腿、上身、头
STANCE = {
    'UpperBody': [-5.0, 10.0, -3.0],
    'Head': [-6.0, -8.0, 3.0],
    'RightLeg': [-12.0, 0.0, 3.0],
    'RightLowerLeg': [6.0, 0.0, 0.0],
    'LeftLeg': [10.0, 0.0, -4.0],
    'LeftLowerLeg': [8.0, 0.0, 0.0],
}
ARMS = ('LeftArm', 'LeftForeArm', 'RightArm', 'RightForeArm')


def keys(channel):
    """一个通道的关键帧：[(秒, [x, y, z])]，按时间排。"""
    out = []
    for t, v in channel.items():
        value = v['post'] if isinstance(v, dict) else v
        out.append((float(t), [float(x) for x in value]))
    return sorted(out)


def sample(anim, bone, t):
    """{bone} 的旋转在第 {t} 秒（关键帧之间线性插值）；这一段没写这根骨骼时是 0。"""
    channel = anim['bones'].get(bone, {}).get('rotation')
    if channel is None:
        return [0.0, 0.0, 0.0]
    ks = keys(channel)
    if t <= ks[0][0]:
        return ks[0][1]
    for (t0, v0), (t1, v1) in zip(ks, ks[1:]):
        if t0 <= t <= t1:
            k = 0 if t1 == t0 else (t - t0) / (t1 - t0)
            return [a + (b - a) * k for a, b in zip(v0, v1)]
    return ks[-1][1]


def key(v):
    return {'post': [round(x, 4) for x in v], 'lerp_mode': 'catmullrom'}


def main():
    text = FILE.read_text(encoding='utf-8')
    data = json.loads(text)
    anims = data['animations']
    pray, bow = anims['act_pray'], anims['use_mainhand:bow']
    bones = {}
    for bone in sorted(set(ARMS) | set(STANCE)):
        start = sample(pray, bone, PRAY_AT)
        end = sample(bow, bone, 0.5) if bone in ARMS else STANCE[bone]
        # 两臂先走（弓先举起来），腿和上身慢一拍才站稳
        mid_t = TURN * (0.6 if bone in ARMS else 0.45)
        mid = [a + (b - a) * (0.8 if bone in ARMS else 0.4) for a, b in zip(start, end)]
        bones[bone] = {'rotation': {'0.0': key(start), str(round(mid_t, 3)): key(mid), str(TURN): key(end), str(LENGTH): key(end)}}
    anims[NAME] = {'loop': 'hold_on_last_frame', 'animation_length': LENGTH, 'bones': bones}
    # 同 tools/chain_cutin_poses.py：照原文件的缩进（1 格）和结尾写回，别的动作一个字节不变
    out = json.dumps(data, ensure_ascii=False, indent=1)
    FILE.write_text(out + ('\n' if text.endswith('\n') else ''), encoding='utf-8', newline='')
    print('写入', NAME, '到', FILE.name, len(bones), '根骨骼')


if __name__ == '__main__':
    main()
