#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""离线预览「弹簧帽」：既看物品模型 JSON，也看“戴在头上 + 物理偏移”的样子。

存在的意义：
  * 弹簧帽是否像一顶弹簧帽、底座有没有浮在头顶、线圈在极端偏移下会不会穿模，
    只有在游戏里才看得出来，而每次改参数都开一次游戏成本极高；
  * Java 侧的实时几何（SpringHatGeometry / SpringHatRenderer）无法离线运行，
    所以这里用**同一套参数**的 Python 复刻做可视化验证（参数与
    tools/generate_spring_hat_assets.py 的头部常量一一对应）。

用法（在 皮肤mod 目录下执行）：
    python tools/preview_spring_hat.py [输出路径]

输出（默认 build/preview/spring_hat.png）四个面板：
    ① 物品模型 JSON 的 GUI 视图（直接读仓库里的 JSON，验证真正发货的模型）
    ② 戴在头上·静止（正视图）
    ③ 戴在头上·走路拖尾（侧视，弹簧被甩在身后）
    ④ 戴在头上·落地压缩（四分之三视，弹簧被压短并横向甩出）
并打印物理参数（自然频率 / 阻尼比 / 各速度下的稳态拖尾量）供数值校对。
"""

import json
import math
import os
import sys

TOOLS = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(TOOLS)
sys.path.insert(0, TOOLS)

# 复用黑洞预览器里已经写好的 PNG 读写 / 多边形填充 / 模型展开（避免重复实现）
import preview_black_hole_model as pbh  # noqa: E402

RES = os.path.join(ROOT, "src", "main", "resources")
MODEL_PATH = os.path.join(RES, "assets", "habitrain_skins", "models", "item", "skins", "hat",
                          "spring_hat.json")
DEFAULT_OUT = os.path.join(ROOT, "build", "preview", "spring_hat.png")

# ════════════════════════════════════════════════════════════════
#  ★ 与 generate_spring_hat_assets.py / SpringHatGeometry.java 保持一致的几何参数
# ════════════════════════════════════════════════════════════════
HEAD_TOP = 8.0
CAP_HALF = 4.5
CAP_BOTTOM = HEAD_TOP
CAP_TOP = 10.2
COLLAR_HALF = 1.9
COLLAR_TOP = 11.2
COIL_BOTTOM = 11.2
COIL_RADIUS = 2.5
COIL_LENGTH = 6.8
COIL_TURNS = 3.5
SEGMENTS_PER_TURN = 12
WIRE = 1.0
APPLE_LOWER_HALF = 1.6
APPLE_LOWER_TOP = 0.8
APPLE_MIDDLE_HALF = 2.3
APPLE_MIDDLE_BOTTOM = 0.6
APPLE_MIDDLE_TOP = 3.4
APPLE_UPPER_HALF = 1.8
APPLE_UPPER_BOTTOM = 3.0
APPLE_BODY_TOP = 4.0
STEM_HALF = 0.35
STEM_TOP = 5.2
LEAF_X_MIN = 0.2
LEAF_X_MAX = 1.8
LEAF_BOTTOM = 4.4
LEAF_TOP = 4.9
LEAF_HALF_Z = 0.25

# ★ 与 SpringHatPhysics.java 保持一致的物理参数
OMEGA = 18.0              # 弹簧自然角频率（rad/s）→ 2.87 Hz
ZETA = 0.26               # 阻尼比
GRAVITY = 8.0             # 重力（格/s²）
MAX_OFFSET = 0.24         # 最大偏移（格），超过就压住并吸收外向速度

# 原版风格配色（与生成脚本的调色板一致）
C_HEAD = (176, 134, 106)
C_HEAD_SHADE = (128, 94, 72)
C_FACE = (58, 44, 36)
C_BRASS = (233, 210, 122)
C_BRASS_SIDE = (176, 146, 66)
C_STEEL = (206, 212, 220)
C_STEEL_DARK = (126, 132, 142)
C_APPLE = (104, 190, 58)
C_APPLE_LIGHT = (153, 222, 75)
C_APPLE_DARK = (42, 111, 40)
C_STEM = (108, 70, 37)
C_LEAF = (51, 132, 48)

PANEL = 340
BG = (26, 22, 34, 255)


# ────────────────────────────────────────────────────────────────
#  向量小工具
# ────────────────────────────────────────────────────────────────
def sub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def add(a, b):
    return (a[0] + b[0], a[1] + b[1], a[2] + b[2])


def mul(a, s):
    return (a[0] * s, a[1] * s, a[2] * s)


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def norm(a):
    length = math.sqrt(dot(a, a))
    return (a[0] / length, a[1] / length, a[2] / length) if length > 1e-9 else (0.0, 1.0, 0.0)


# ────────────────────────────────────────────────────────────────
#  几何：帽子 = 一串“有朝向的盒子”
# ────────────────────────────────────────────────────────────────
def axis_box(center, half, colors):
    return {"center": center, "axes": ((1, 0, 0), (0, 1, 0), (0, 0, 1)), "half": half, "colors": colors}


def oriented_box(center, axis_y, tangent_hint, half, colors):
    ay = norm(axis_y)
    ax = norm(sub(tangent_hint, mul(ay, dot(tangent_hint, ay))))
    az = cross(ax, ay)
    return {"center": center, "axes": (ax, ay, az), "half": half, "colors": colors}


def coil_boxes(offset):
    """按物理偏移 offset（格，帽子局部 Y 轴朝上的坐标系）生成弯曲/伸缩后的线圈盒子。

    offset 的量纲是“格”，格子内部单位是 1/16 格，所以这里乘 16 换成模型单位。
    """
    shift = mul(offset, 16.0)
    base = (0.0, COIL_BOTTOM, 0.0)
    end = add((0.0, COIL_BOTTOM + COIL_LENGTH, 0.0), shift)
    axis = norm(sub(end, base))
    length = max(4.0, math.sqrt(dot(sub(end, base), sub(end, base))))
    if length != math.sqrt(dot(sub(end, base), sub(end, base))):
        end = add(base, mul(axis, length))

    # 构造与轴垂直的两个基向量
    helper = (0.0, 0.0, 1.0) if abs(axis[2]) < 0.9 else (1.0, 0.0, 0.0)
    u = norm(cross(axis, helper))
    v = cross(axis, u)

    segments = int(round(COIL_TURNS * SEGMENTS_PER_TURN))
    points = []
    for i in range(segments + 1):
        t = i / float(segments)
        theta = 2.0 * math.pi * COIL_TURNS * t
        radial = add(mul(u, math.cos(theta)), mul(v, math.sin(theta)))
        points.append(add(add(base, mul(axis, length * t)), mul(radial, COIL_RADIUS)))

    boxes = []
    for i in range(len(points) - 1):
        p0, p1 = points[i], points[i + 1]
        direction = sub(p1, p0)
        segment = math.sqrt(dot(direction, direction))
        center = mul(add(p0, p1), 0.5)
        along = norm(direction)
        # 截面朝外（径向）——让钢丝的四个面朝向合理，光照读起来像一圈金属丝
        radial = sub(p0, add(base, mul(axis, dot(sub(p0, base), axis))))
        if math.sqrt(dot(radial, radial)) < 1e-6:
            radial = u
        colors = (C_STEEL, C_STEEL, C_STEEL_DARK, C_STEEL_DARK)
        boxes.append(oriented_box(center, along, radial,
                                  (WIRE * 0.5, segment * 0.5 + WIRE * 0.35, WIRE * 0.5), colors))
    return boxes, end


def hat_boxes(offset):
    """整顶帽子：底座 + 凸台 + 线圈 + 绿苹果。offset 为苹果的物理偏移（格）。"""
    boxes = [
        axis_box((0.0, (CAP_BOTTOM + CAP_TOP) * 0.5, 0.0), (CAP_HALF, (CAP_TOP - CAP_BOTTOM) * 0.5, CAP_HALF),
                 (C_BRASS, C_BRASS_SIDE, C_BRASS_SIDE, C_BRASS_SIDE)),
        axis_box((0.0, (CAP_TOP + COLLAR_TOP) * 0.5, 0.0), (COLLAR_HALF, (COLLAR_TOP - CAP_TOP) * 0.5, COLLAR_HALF),
                 (C_BRASS_SIDE, C_BRASS_SIDE, C_BRASS_SIDE, C_BRASS_SIDE)),
    ]
    coil, end = coil_boxes(offset)
    boxes.extend(coil)
    # 绿苹果刚性接在弹簧末端，并沿当前弹簧轴线摆放（与 Java 渲染器一致）。
    axis = norm(sub(end, (0.0, COIL_BOTTOM, 0.0)))
    helper = (0.0, 0.0, 1.0) if abs(axis[2]) < 0.9 else (1.0, 0.0, 0.0)
    apple_x = norm(cross(axis, helper))
    apple_z = cross(apple_x, axis)

    def apple_box(y0, y1, half_x, half_z, offset_x=0.0, color=C_APPLE):
        center = add(add(end, mul(axis, (y0 + y1) * 0.5)), mul(apple_x, offset_x))
        boxes.append({"center": center, "axes": (apple_x, axis, apple_z),
                      "half": (half_x, (y1 - y0) * 0.5, half_z),
                      "colors": (C_APPLE_LIGHT if color == C_APPLE else color,
                                 C_APPLE_DARK if color == C_APPLE else color, color, color)})

    apple_box(0.0, APPLE_LOWER_TOP, APPLE_LOWER_HALF, APPLE_LOWER_HALF)
    apple_box(APPLE_MIDDLE_BOTTOM, APPLE_MIDDLE_TOP, APPLE_MIDDLE_HALF, APPLE_MIDDLE_HALF)
    apple_box(APPLE_UPPER_BOTTOM, APPLE_BODY_TOP, APPLE_UPPER_HALF, APPLE_UPPER_HALF)
    apple_box(APPLE_BODY_TOP, STEM_TOP, STEM_HALF, STEM_HALF, color=C_STEM)
    apple_box(LEAF_BOTTOM, LEAF_TOP, (LEAF_X_MAX - LEAF_X_MIN) * 0.5, LEAF_HALF_Z,
              offset_x=(LEAF_X_MAX + LEAF_X_MIN) * 0.5, color=C_LEAF)
    return boxes


def head_boxes():
    """玩家头部：8×8×8，枢轴在脖子（y=0），头顶在 y=8；正面朝 -Z。"""
    boxes = [axis_box((0.0, 4.0, 0.0), (4.0, 4.0, 4.0),
                      (C_HEAD, C_HEAD_SHADE, C_HEAD, C_HEAD))]
    # 脸：正面贴一小块深色，用来判断朝向
    boxes.append(axis_box((0.0, 4.6, -4.05), (2.6, 1.6, 0.08),
                          (C_FACE, C_FACE, C_FACE, C_FACE)))
    return boxes


# ────────────────────────────────────────────────────────────────
#  渲染：正交投影 + 画家算法 + 简易方向光
# ────────────────────────────────────────────────────────────────
def box_quads(box):
    """把一个有朝向的盒子展开成 6 个面（每个面带中心、法线、4 个角、颜色）。"""
    center, (ax, ay, az), (hx, hy, hz), colors = box["center"], box["axes"], box["half"], box["colors"]
    faces = []
    # 面顺序：(法线系数, 颜色索引)，四个角在面内按 (u,v) 走出逆时针
    specs = (
        ((0, 1, 0), colors[0], ((1, 1, -1), (1, 1, 1), (-1, 1, 1), (-1, 1, -1))),
        ((0, -1, 0), colors[1], ((1, -1, 1), (1, -1, -1), (-1, -1, -1), (-1, -1, 1))),
        ((0, 0, -1), colors[2], ((1, 1, -1), (-1, 1, -1), (-1, -1, -1), (1, -1, -1))),
        ((0, 0, 1), colors[3], ((-1, 1, 1), (1, 1, 1), (1, -1, 1), (-1, -1, 1))),
        ((1, 0, 0), colors[2], ((1, 1, 1), (1, 1, -1), (1, -1, -1), (1, -1, 1))),
        ((-1, 0, 0), colors[3], ((-1, 1, -1), (-1, 1, 1), (-1, -1, 1), (-1, -1, -1))),
    )
    for normal, color, corners in specs:
        world_normal = add(add(mul(ax, normal[0]), mul(ay, normal[1])), mul(az, normal[2]))
        points = []
        for sx, sy, sz in corners:
            points.append(add(center, add(add(mul(ax, sx * hx), mul(ay, sy * hy)), mul(az, sz * hz))))
        faces.append((points, world_normal, color))
    return faces


def shade_of(normal):
    """原版风格的定向明暗：上亮下暗，再按朝向做一点区分。"""
    up = max(0.0, dot(normal, (0.0, 1.0, 0.0)))
    front = max(0.0, dot(normal, (0.0, 0.0, -1.0)))
    side = abs(dot(normal, (1.0, 0.0, 0.0)))
    value = 0.56 + 0.34 * up + 0.10 * front + 0.05 * side
    down = max(0.0, -dot(normal, (0.0, 1.0, 0.0)))
    return max(0.32, value - 0.22 * down)


def project(point, yaw, pitch, scale, center):
    yr, pr = math.radians(yaw), math.radians(pitch)
    x, y, z = point
    x, z = x * math.cos(yr) - z * math.sin(yr), x * math.sin(yr) + z * math.cos(yr)
    y, z = y * math.cos(pr) - z * math.sin(pr), y * math.sin(pr) + z * math.cos(pr)
    return (center[0] + x * scale, center[1] - y * scale, z)


def draw_boxes(pixels, size, boxes, yaw, pitch, scale, focus_y, offset_xy=(0.0, 0.0)):
    quads = []
    for box in boxes:
        for points, normal, color in box_quads(box):
            projected = [project(p, yaw, pitch, scale,
                                 (size * 0.5 + offset_xy[0], size * 0.5 + focus_y * scale + offset_xy[1]))
                         for p in points]
            quads.append((sum(p[2] for p in projected) / 4.0, projected, normal, color))
    quads.sort(key=lambda item: -item[0])
    for _, projected, normal, color in quads:
        value = shade_of(normal)
        tint = (int(color[0] * value), int(color[1] * value), int(color[2] * value), 255)
        pbh.fill_polygon(pixels, size, [(p[0], p[1]) for p in projected], tint)
    return pixels


def blank_panel(size):
    return [BG] * (size * size)


def blit(canvas, width, panel, size, x_offset):
    for y in range(size):
        row = y * size
        for x in range(size):
            canvas[y * width + x_offset + x] = panel[row + x]


# ────────────────────────────────────────────────────────────────
#  物理参数自检（把关键数字打出来，方便和 Java 侧对照）
# ────────────────────────────────────────────────────────────────
def report_physics():
    stiffness = OMEGA * OMEGA
    damping = 2.0 * ZETA * OMEGA
    print(f"物理参数：k={stiffness:.1f} 1/s^2  c={damping:.2f} 1/s  "
          f"自然频率={OMEGA / (2 * math.pi):.2f} Hz  阻尼比={ZETA}")
    print(f"          静力下垂（重力）={GRAVITY / stiffness * 16:.2f} 单位  "
          f"最大偏移={MAX_OFFSET * 16:.2f} 单位")
    for label, speed in (("潜行 1.3", 1.3), ("走路 4.3", 4.3), ("疾跑 5.6", 5.6)):
        trail = damping * speed / stiffness
        print(f"          {label} 格/s 的稳态拖尾 = {trail:.3f} 格 = {trail * 16:.2f} 单位")


def main():
    out_path = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_OUT
    report_physics()

    panels = []

    # ① 真正发货的物品模型 JSON（GUI 视图）
    model = json.load(open(MODEL_PATH, encoding="utf-8"))
    gui_rotation = model.get("display", {}).get("gui", {}).get("rotation", [0, 0, 0])
    faces = pbh.collect_faces(model, RES, (float(gui_rotation[0]), float(gui_rotation[1])))
    panels.append(("物品模型 JSON（GUI）", pbh.draw_panel(faces, PANEL)))

    # ②③④⑤ 戴在头上：静止 / 走路拖尾 / 疾跑 / 落地压缩
    # offset 是「苹果相对静止位置的位移」（格），数值取自物理参数的稳态解与冲击响应：
    #   走路 4.3 格/s → 0.124 格；疾跑 5.6 格/s → 0.162 格；落地冲击 → 接近上限 0.24 格。
    states = (
        ("静止（正视图）", 0.0, 0.0, (0.0, 0.0, 0.0)),
        ("走路拖尾（侧视）", 90.0, 0.0, (-0.124, 0.0, 0.0)),
        ("疾跑甩尾（四分之三视）", 35.0, -14.0, (-0.162, 0.02, 0.03)),
        ("落地压缩（四分之三视）", 35.0, -14.0, (-0.10, -0.20, 0.06)),
    )
    for title, yaw, pitch, offset in states:
        pixels = blank_panel(PANEL)
        # 头 + 帽子放在同一个坐标系里；把视点抬高到“头 + 帽子”的中段
        focus = (HEAD_TOP + COIL_BOTTOM + COIL_LENGTH + STEM_TOP) * 0.5
        draw_boxes(pixels, PANEL, head_boxes(), yaw, pitch, 8.0, focus)
        draw_boxes(pixels, PANEL, hat_boxes(offset), yaw, pitch, 8.0, focus)
        panels.append((title, pixels))

    total_width = PANEL * len(panels) + 8 * (len(panels) - 1)
    canvas = [(16, 14, 20, 255)] * (total_width * PANEL)
    for index, (_, panel) in enumerate(panels):
        blit(canvas, total_width, panel, PANEL, index * (PANEL + 8))

    pbh.write_png(out_path, total_width, PANEL, canvas)
    print(f"预览已生成：{out_path}")
    print("面板（左→右）：" + " | ".join(title for title, _ in panels))


if __name__ == "__main__":
    main()
