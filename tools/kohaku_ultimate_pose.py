# -*- coding: utf-8 -*-
"""琥珀奥义的亮相动作（docs/KOHAKU_COMPANION.md 第 20 节）：写进她动画文件里的 `ult_pose`（3 秒，播完停在最后一帧）。

终末地式的亮相：长杖举到胸前，左手掌心朝上，指尖凝出一小块琥珀；轻轻往上一抛、看着它落回来、接住；慵懒地一笑，
长杖放回身侧拄着，左手抬到下巴前竖起一指——停在指尖要弹出去的那一下。最后一帧和连携切入的 `cutin` 一样
（左手）、右手回到拄杖的样子（`hold_mainhand#logos_dimension:companion_staffs`），接在后面的那一段一开始播 `cutin` 时接得上。

琥珀本身是特效（client/companion/KohakuUltimateFx），按 KohakuUltimatePose 的时间表画：第 0.7 秒抛起、第 1.3 秒接住。
数值是 Blockbench 导出的 Bedrock 动画的写法（度）。动作慢、幅度清楚，不位移。表情交给 misc 的 face_*（服务端换）。

用法：python tools/kohaku_ultimate_pose.py   （改完直接写回 kohaku_companion.animation.json）
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FILE = ROOT / 'src/main/resources/assets/logos_dimension/geckolib/animations/entity/kohaku_companion.animation.json'
NAME = 'ult_pose'
LENGTH = 3.0

# 拄杖（hold_mainhand 的右手）；连携切入的 cutin（左手抬到下巴前竖起一指）
HOLD = {'RightArm': [-6, 0, -9], 'RightForeArm': [-8, 0, 0], 'RightHand': [-60, 0, -22]}
POISED = {'LeftArm': [-37.8661, -11.6937, -96.2539], 'LeftForeArm': [-77.4195, 0, 0]}
# 左手掌心朝上托在胸前；抛的时候往上一扬，接的时候往下一沉
PALM = {'LeftArm': [-22, -8, -55], 'LeftForeArm': [-70, 0, 0]}
TOSS = {'LeftArm': [-40, -10, -78], 'LeftForeArm': [-92, 0, 0]}
CATCH = {'LeftArm': [-14, -6, -48], 'LeftForeArm': [-60, 0, 0]}
# 长杖举在胸前（cast_ward 举起来那一下，收着点）
RAISED = {'RightArm': [-46, 0, -8], 'RightForeArm': [-38, 0, 0], 'RightHand': [-6, 0, -20]}

REST = [0, 0, 0]

# 每根骨骼：(秒, 角度) 依次排开。时刻和 KohakuUltimatePose 对齐（刻 = 秒 × 20）：
# 0.15–0.6 秒指尖凝出琥珀（特效），0.7 秒（TOSS 14）左手往上一扬抛起，1.3 秒（CATCH 26）往下一沉接住，
# 1.5 秒（POISED 30）起长杖放回身侧、左手抬到下巴前，1.9 秒摆好，之后停着（镜头 2.2 秒起交还）。
KEYS = {
    'RightArm': [(0, HOLD['RightArm']), (.35, [-50, 0, -8]), (.6, RAISED['RightArm']), (1.0, [-48, 0, -7]), (1.5, RAISED['RightArm']),
                 (1.9, HOLD['RightArm']), (LENGTH, HOLD['RightArm'])],
    'RightForeArm': [(0, HOLD['RightForeArm']), (.35, RAISED['RightForeArm']), (1.5, RAISED['RightForeArm']), (1.9, HOLD['RightForeArm']),
                     (LENGTH, HOLD['RightForeArm'])],
    'RightHand': [(0, HOLD['RightHand']), (.35, RAISED['RightHand']), (1.5, RAISED['RightHand']), (1.9, HOLD['RightHand']),
                  (LENGTH, HOLD['RightHand'])],
    'LeftArm': [(0, REST), (.4, PALM['LeftArm']), (.62, [-18, -8, -52]), (.7, TOSS['LeftArm']), (.85, PALM['LeftArm']),
                (1.25, PALM['LeftArm']), (1.3, CATCH['LeftArm']), (1.45, PALM['LeftArm']), (1.5, PALM['LeftArm']),
                (1.9, POISED['LeftArm']), (LENGTH, POISED['LeftArm'])],
    'LeftForeArm': [(0, REST), (.4, PALM['LeftForeArm']), (.62, [-66, 0, 0]), (.7, TOSS['LeftForeArm']), (.85, PALM['LeftForeArm']),
                    (1.25, PALM['LeftForeArm']), (1.3, CATCH['LeftForeArm']), (1.45, PALM['LeftForeArm']), (1.5, PALM['LeftForeArm']),
                    (1.9, POISED['LeftForeArm']), (LENGTH, POISED['LeftForeArm'])],
    # 低头看掌心 → 抬头看着它飞起来 → 低头接住 → 懒洋洋地歪头
    'Head': [(0, REST), (.4, [5, 0, -2]), (.7, [0, 0, -1]), (1.0, [-14, 0, -2]), (1.3, [5, 0, -3]), (1.6, [0, 0, -6]),
             (1.9, [-3, 0, -8]), (LENGTH, [-3, 0, -8])],
    'UpperBody': [(0, REST), (.4, [2, 0, 0]), (1.0, [-3, 0, 0]), (1.3, [2, 0, 0]), (1.9, [-4, 0, 2]), (LENGTH, [-4, 0, 2])],
}


def track(keys):
    return {f'{t:g}' if t else '0.0': {'post': [float(v) for v in angle], 'lerp_mode': 'catmullrom'} for t, angle in keys}


def main():
    data = json.loads(FILE.read_text(encoding='utf-8'))
    anims = data['animations']
    anims[NAME] = {
        'loop': False,
        'animation_length': LENGTH,
        'bones': {bone: {'rotation': track(keys)} for bone, keys in KEYS.items()},
    }
    # 原文件是一格缩进、末尾没有换行：照它写，差异里只有这一段
    FILE.write_text(json.dumps(data, ensure_ascii=False, indent=1), encoding='utf-8', newline='\n')
    print('wrote', NAME, 'to', FILE.relative_to(ROOT))


if __name__ == '__main__':
    main()
