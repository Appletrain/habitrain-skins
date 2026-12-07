#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""程序化生成「弹簧帽」皮肤需要的物品模型与贴图。

为什么用脚本而不是手绘：
  * 帽子的主体是一圈螺旋弹簧（cylindrical helix）。螺旋只能由「一串小方块」拼出来，
    手写 40 个 cuboid 的 JSON 既不可能维护，也无法保证与 Java 侧的实时物理几何一致；
  * 贴图是一张 16×16 的「色板图集」：底座 / 弹簧钢丝 / 绿苹果 / 果梗 / 叶片
    各自的 UV 矩形由本脚本统一分配，
    Java 侧（SpringHatRenderer）复用同一套矩形（见下方 ATLAS）。
  * 只依赖 Python 标准库（zlib/struct 手写 PNG），不引入 Pillow。

用法（在 皮肤mod 目录下执行）：
    python tools/generate_spring_hat_assets.py

产物：
    assets/habitrain_skins/models/item/skins/hat/spring_hat.json   （静态物品模型）
    assets/habitrain_skins/textures/item/skins/hat/spring_hat.png  （16×16 色板图集）

坐标约定（很重要，决定了「戴在头上」时对不对得上）：
  * 帽子局部坐标系是 **Y 轴朝上** 的，原点在玩家头部模型的枢轴（= 脖子），
    单位是 1/16 格；玩家头部是 8×8×8，即头顶在 y = +8、下巴在 y = 0。
  * 底座从 CAP_BOTTOM=8.0 开始，与头顶齐平；9×9 的底座本身比 8×8 的头宽，
    无需再把侧面嵌入头模，也不会切进额头或玩家皮肤的第二层。
  * 物品模型 JSON 里的坐标要落在 0..16（GUI 槽位就是这个范围），所以整体做一次平移
    ITEM_OFFSET（把整顶帽子在槽位里居中）。
  * 「戴在头上」时原版（1.21.1 CustomHeadLayer#translateToHead → ItemRenderer#render）
    会把物品模型再变换一次。它作用在**头部局部坐标系**上：单位是 1 格（= 16 单位，
    不是 1/16 格！），+Y 朝下，原点在脖子，而且整条链带一个 0.625 缩放与 0.25 格上移。
    把这条链展开（已按 1.21.1 字节码逐条核对；验证方式：原版 `minecraft:carved_pumpkin`
    的 display.head 是缺省的恒等变换，展开后正好「罩住 8×8×8 的头、上下各探出 1 像素」）：
        head_local_y = -0.625 * (scale*(model_y/16 - 0.5) + translation.y/16) - 0.25
    我们期望 head_local_y = -(model_y - ITEM_OFFSET)/16（即帽子局部高度，向上为负），
    逐项对齐系数与常数：
        scale         = 1/0.625                     = 1.6
        translation.y = 16*(0.4 - ITEM_OFFSET/10)   = 6.4 - 1.6*ITEM_OFFSET
    所以 display.head 必须同时是 rotation [0,0,0]、scale 1.6、translation.y = HEAD_TY：
      - rotation 若写 [0,0,180]（早期版本的写法）会把模型 Y 再翻一次 → 帽子上下颠倒；
      - scale 若写 1 会让帽子只有设计尺寸的 0.625（并且整顶沉进身体里）。
    这样「原版物品模型渲染路径」（mixin 注不进去时的兜底）与 Java 侧的实时几何
    落点完全一致。Java 侧实时几何用的是 COIL_BOTTOM 等原始高度（帽子局部单位）。
"""

import json
import math
import os
import struct
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
NS = "habitrain_skins"
MODEL_DIR = os.path.join(RES, "assets", NS, "models", "item", "skins", "hat")
TEX_DIR = os.path.join(RES, "assets", NS, "textures", "item", "skins", "hat")

SKIN_ID = "spring_hat"
FACES = ("north", "south", "east", "west", "up", "down")

# ════════════════════════════════════════════════════════════════
#  几何参数（1 单位 = 1/16 格；Y 轴朝上，原点在头部枢轴）
#  ★ 这些数值必须与 src/main/java/com/mike/habitrainskins/client/spring/
#    SpringHatGeometry.java 里的常量保持一致（那边是实时物理几何）。
# ════════════════════════════════════════════════════════════════
HEAD_TOP = 8.0            # 头顶高度（玩家头部 8×8×8，枢轴在脖子）
CAP_HALF = 4.5            # 底座半宽 → 9×9，比 8×8 的头略宽一圈
CAP_BOTTOM = HEAD_TOP     # 底座底面与头顶齐平，不再切进头模
CAP_TOP = 10.2            # 底座顶面（保留原先 2.2 单位厚度）
COLLAR_HALF = 1.9         # 底座上的小凸台半宽（弹簧的落地点）
COLLAR_TOP = 11.2
COIL_BOTTOM = 11.2        # 弹簧起点 = 凸台顶面
COIL_RADIUS = 2.5         # 线圈半径（线圈内缘 1.9 ≈ 凸台边缘，看上去是“接上去”的）
COIL_LENGTH = 6.8         # 静止时的弹簧长度（沿轴）
COIL_TURNS = 3.5          # 圈数（半圈收尾，两端自然错开，像真弹簧）
SEGMENTS_PER_TURN = 12    # 与动态线圈保持相同采样数；静态模型的方盒朝向另量化到原版合法角度。
WIRE = 1.0                # 钢丝正方形截面边长（正好 1 像素，原版味最足）
APPLE_LOWER_HALF = 1.6    # 绿苹果收窄的底层
APPLE_LOWER_TOP = 0.8
APPLE_MIDDLE_HALF = 2.3   # 绿苹果最宽的主体层
APPLE_MIDDLE_BOTTOM = 0.6
APPLE_MIDDLE_TOP = 3.4
APPLE_UPPER_HALF = 1.8    # 绿苹果收窄的肩部
APPLE_UPPER_BOTTOM = 3.0
APPLE_BODY_TOP = 4.0
STEM_HALF = 0.35
STEM_TOP = 5.2
LEAF_X_MIN = 0.2
LEAF_X_MAX = 1.8
LEAF_BOTTOM = 4.4
LEAF_TOP = 4.9
LEAF_HALF_Z = 0.25

COIL_TOP = COIL_BOTTOM + COIL_LENGTH
HAT_TOP = COIL_TOP + STEM_TOP

TOTAL_HEIGHT = HAT_TOP - CAP_BOTTOM
# 物品模型 JSON 的坐标必须落在 0..16（GUI 槽位就是这个范围）：
#   * X/Z 要居中到 8（否则 GUI 里会偏在左上角）；
#   * Y 整体平移，让整顶帽子在 0..16 里居中。
# display.head 再据此把模型搬回它在头部局部坐标系里的高度（推导见文件头）：
#   head_local_y = -0.625*(scale*(model_y/16 - 0.5) + translation.y/16) - 0.25
#   => scale = 1/0.625 = 1.6，translation.y = 16*(0.4 - ITEM_OFFSET/10)
MODEL_CENTER = 8.0
ITEM_OFFSET = (16.0 - TOTAL_HEIGHT) / 2.0 - CAP_BOTTOM
HEAD_SCALE = 1.0 / 0.625
HEAD_TY = 16.0 * (0.4 - ITEM_OFFSET / 10.0)

# ════════════════════════════════════════════════════════════════
#  贴图图集：16×16 色板，每个色板一块矩形（UV 直接用 0..16 的像素坐标）
#  ★ Java 侧 SpringHatRenderer 复用同一组矩形，改动时必须两边一起改。
# ════════════════════════════════════════════════════════════════
ATLAS = {
    "brass_top":   (0.0, 0.0, 4.0, 4.0),     # 底座顶面
    "brass_side":  (4.0, 0.0, 8.0, 4.0),     # 底座侧面
    "steel_side":  (8.0, 0.0, 12.0, 4.0),    # 钢丝竖直侧面（上下渐变）
    "steel_end":   (12.0, 0.0, 16.0, 4.0),   # 钢丝端面/底面（暗）
    "apple_side":  (0.0, 4.0, 8.0, 8.0),     # 绿苹果侧面
    "apple_top":   (8.0, 4.0, 12.0, 8.0),    # 绿苹果顶面
    "apple_bottom": (12.0, 4.0, 16.0, 8.0),  # 绿苹果底面
    "collar_side": (0.0, 8.0, 4.0, 12.0),    # 凸台侧面
    "steel_top":   (4.0, 8.0, 8.0, 12.0),    # 钢丝水平顶面（最亮）
    "stem_side":   (8.0, 8.0, 12.0, 12.0),   # 苹果梗侧面
    "stem_top":    (12.0, 8.0, 16.0, 12.0),  # 苹果梗顶面
    "leaf":        (0.0, 12.0, 8.0, 16.0),   # 苹果叶片
}

# 原版风格调色板（都取自原版方块/物品常见的色阶）
BRASS_LIGHT = (233, 210, 122)
BRASS = (194, 162, 76)
BRASS_DARK = (140, 110, 46)
STEEL_LIGHT = (214, 218, 224)
STEEL = (158, 165, 173)
STEEL_DARK = (110, 116, 124)
APPLE_LIGHT = (151, 218, 69)
APPLE_GREEN = (91, 178, 52)
APPLE_DARK = (43, 111, 40)
STEM = (112, 73, 38)
STEM_DARK = (72, 46, 29)
LEAF_LIGHT = (71, 157, 55)
LEAF_DARK = (28, 91, 42)
SHADOW = (54, 48, 44)


# ────────────────────────────────────────────────────────────────
#  PNG 写出 / 调色工具
# ────────────────────────────────────────────────────────────────
def write_png(path, width, height, pixels):
    """pixels 为行优先的 (r, g, b, a) 序列，取值为 0-255。"""
    raw = bytearray()
    for y in range(height):
        raw.append(0)  # filter type 0 (None)
        for x in range(width):
            r, g, b, a = pixels[y * width + x]
            raw += bytes((int(r) & 255, int(g) & 255, int(b) & 255, int(a) & 255))

    def chunk(tag, data):
        return (struct.pack(">I", len(data)) + tag + data
                + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF))

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    blob = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
            + chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as handle:
        handle.write(blob)
    return len(blob)


def mix(c1, c2, t):
    t = max(0.0, min(1.0, t))
    return tuple(c1[i] + (c2[i] - c1[i]) * t for i in range(3))


def clamp_byte(value):
    return max(0, min(255, int(round(value))))


def quantize(color, alpha=255.0, noise=0.0):
    r, g, b = color
    return (clamp_byte(r + noise), clamp_byte(g + noise), clamp_byte(b + noise), clamp_byte(alpha))


def dither(x, y):
    """4×4 有序抖动，模拟原版贴图的颗粒感（幅度约 ±3）。"""
    table = ((0, 8, 2, 10), (12, 4, 14, 6), (3, 11, 1, 9), (15, 7, 13, 5))
    return (table[y % 4][x % 4] / 15.0 - 0.5) * 6.0


def paint(pixels, width, rect, painter):
    """把 ATLAS 里的一块矩形交给 painter(u, v, u01, v01) 上色。"""
    u0, v0, u1, v1 = (int(round(v)) for v in rect)
    for y in range(v0, v1):
        for x in range(u0, u1):
            u01 = (x - u0 + 0.5) / (u1 - u0)
            v01 = (y - v0 + 0.5) / (v1 - v0)
            pixels[y * width + x] = painter(x, y, u01, v01)


# ────────────────────────────────────────────────────────────────
#  弹簧几何：与 Java 侧 SpringHatGeometry 完全同构（静止状态）
# ────────────────────────────────────────────────────────────────
def helix_points():
    """返回弹簧中心线上的采样点（Y 轴朝上，原点在头部枢轴）。"""
    segments = int(round(COIL_TURNS * SEGMENTS_PER_TURN))
    points = []
    for i in range(segments + 1):
        t = i / float(segments)
        angle = 2.0 * math.pi * COIL_TURNS * t
        points.append((
            math.cos(angle) * COIL_RADIUS,
            COIL_BOTTOM + COIL_LENGTH * t,
            math.sin(angle) * COIL_RADIUS,
        ))
    return points


def coil_boxes():
    """把弹簧中心线离散成「一串沿切线方向的方盒」，返回 (中心, 切线角, 段长, 竖直跨度)。

    每段用盒子自身的 Y 轴旋转来对齐切线方向；为了让旋转角落在原版 ±45° 限制内，
    把角度折算到 (-45, 45]：每加/减 90° 就把盒子的 x/z 尺寸互换（等于绕 Y 转 90°）。
    """
    points = helix_points()
    boxes = []
    for i in range(len(points) - 1):
        ax, ay, az = points[i]
        bx, by, bz = points[i + 1]
        cx, cy, cz = (ax + bx) / 2.0, (ay + by) / 2.0, (az + bz) / 2.0
        tangent = math.atan2(bz - az, bx - ax)          # 切线方位角（绕 Y）
        length = math.hypot(bx - ax, bz - az)           # 水平跨度
        rise = abs(by - ay)
        # 90° 折叠：k 为奇数时把 x/z 尺寸互换
        k = int(round(math.degrees(tangent) / 90.0))
        angle = math.degrees(tangent) - 90.0 * k
        while angle > 45.0:
            angle -= 90.0
            k += 1
        while angle <= -45.0:
            angle += 90.0
            k -= 1
        # 盒子在“未旋转”时沿 x 方向长 length、沿 z 方向厚 WIRE；k 为奇数时互换
        span_x = length + WIRE * 0.5                    # 端部互相重叠，避免接缝
        span_z = WIRE
        if abs(k) % 2 == 1:
            span_x, span_z = span_z, span_x
        boxes.append(((cx, cy, cz), angle, span_x, rise + WIRE, span_z))
    return boxes


# ────────────────────────────────────────────────────────────────
#  模型 JSON 生成
# ────────────────────────────────────────────────────────────────
def to_model(y):
    """帽子局部 Y（Y 轴朝上，原点在枢轴）→ 物品模型 JSON 的 Y。"""
    return y + ITEM_OFFSET


def to_model_xz(v):
    """帽子局部 X/Z（以头部轴心为原点）→ 物品模型 JSON 的 X/Z（居中在 8）。"""
    return v + MODEL_CENTER


def face_table(textures):
    """六个面的默认 UV 分配：顶/底单独给，四个侧面给同一块色板。"""
    top, side, bottom = textures
    return {
        "up": top,
        "down": bottom,
        "north": side,
        "south": side,
        "east": side,
        "west": side,
    }


def element(box_from, box_to, face_uv, rotation=None):
    """box_from/box_to 用帽子局部坐标（X/Z 以头部轴心为原点、Y 轴朝上），
    这里统一换算成物品模型 JSON 的坐标（X/Z 居中到 8、Y 平移 ITEM_OFFSET）。"""
    x0, y0, z0 = box_from
    x1, y1, z1 = box_to
    faces = {}
    for face in FACES:
        faces[face] = {"texture": "#atlas", "uv": list(face_uv[face])}
    result = {
        "from": [round(to_model_xz(x0), 4), round(to_model(y0), 4), round(to_model_xz(z0), 4)],
        "to": [round(to_model_xz(x1), 4), round(to_model(y1), 4), round(to_model_xz(z1), 4)],
        "faces": faces,
    }
    if rotation:
        origin = rotation["origin"]
        result["rotation"] = {
            "origin": [round(to_model_xz(origin[0]), 4), round(to_model(origin[1]), 4),
                       round(to_model_xz(origin[2]), 4)],
            "axis": rotation["axis"],
            # JSON 元素旋转只能取 -45/-22.5/0/22.5/45，不能只限制在 ±45。
            "angle": round(rotation["angle"] / 22.5) * 22.5,
            "rescale": False,
        }
    return result


def build_model():
    elements = []

    # ① 底座：比头略宽的方形托盘，顶面亮、侧面暗，读起来像一块金属帽托
    elements.append(element(
        (-CAP_HALF, CAP_BOTTOM, -CAP_HALF),
        (CAP_HALF, CAP_TOP, CAP_HALF),
        face_table((ATLAS["brass_top"], ATLAS["brass_side"], ATLAS["brass_side"])),
    ))

    # ② 凸台：底座中央的小方块，弹簧从这里长出来
    elements.append(element(
        (-COLLAR_HALF, CAP_TOP, -COLLAR_HALF),
        (COLLAR_HALF, COLLAR_TOP, COLLAR_HALF),
        face_table((ATLAS["brass_side"], ATLAS["collar_side"], ATLAS["brass_side"])),
    ))

    # ③ 弹簧：离散成沿切线的方盒；端面用暗色，四个侧面用带竖直渐变的钢丝色板
    for (cx, cy, cz), angle, span_x, span_y, span_z in coil_boxes():
        box_from = (cx - span_x / 2.0, cy - span_y / 2.0, cz - span_z / 2.0)
        box_to = (cx + span_x / 2.0, cy + span_y / 2.0, cz + span_z / 2.0)
        # 端面/底面用暗色，顶面最亮，四个竖直侧面用带竖直渐变的钢丝色板
        face_uv = face_table((ATLAS["steel_top"], ATLAS["steel_side"], ATLAS["steel_end"]))
        rotation = {"origin": (cx, cy, cz), "axis": "y", "angle": angle}
        elements.append(element(box_from, box_to, face_uv, rotation))

    # ④ 顶端绿苹果：三层收放的果肉 + 果梗 + 侧叶，保持原版像素块轮廓
    apple_base = COIL_TOP
    elements.append(element(
        (-APPLE_LOWER_HALF, apple_base, -APPLE_LOWER_HALF),
        (APPLE_LOWER_HALF, apple_base + APPLE_LOWER_TOP, APPLE_LOWER_HALF),
        face_table((ATLAS["apple_top"], ATLAS["apple_side"], ATLAS["apple_bottom"])),
    ))
    elements.append(element(
        (-APPLE_MIDDLE_HALF, apple_base + APPLE_MIDDLE_BOTTOM, -APPLE_MIDDLE_HALF),
        (APPLE_MIDDLE_HALF, apple_base + APPLE_MIDDLE_TOP, APPLE_MIDDLE_HALF),
        face_table((ATLAS["apple_top"], ATLAS["apple_side"], ATLAS["apple_bottom"])),
    ))
    elements.append(element(
        (-APPLE_UPPER_HALF, apple_base + APPLE_UPPER_BOTTOM, -APPLE_UPPER_HALF),
        (APPLE_UPPER_HALF, apple_base + APPLE_BODY_TOP, APPLE_UPPER_HALF),
        face_table((ATLAS["apple_top"], ATLAS["apple_side"], ATLAS["apple_bottom"])),
    ))
    elements.append(element(
        (-STEM_HALF, apple_base + APPLE_BODY_TOP, -STEM_HALF),
        (STEM_HALF, apple_base + STEM_TOP, STEM_HALF),
        face_table((ATLAS["stem_top"], ATLAS["stem_side"], ATLAS["stem_side"])),
    ))
    elements.append(element(
        (LEAF_X_MIN, apple_base + LEAF_BOTTOM, -LEAF_HALF_Z),
        (LEAF_X_MAX, apple_base + LEAF_TOP, LEAF_HALF_Z),
        face_table((ATLAS["leaf"], ATLAS["leaf"], ATLAS["leaf"])),
    ))

    display = {
        # 头顶：rotation 必须是 [0,0,0]（translateToHead 里的 scale(0.625,-0.625,-0.625)
        # 已经翻过一次 Y），scale 1.6 抵消那条链的 0.625，translation.y 见文件头推导。
        "head": {"rotation": [0, 0, 0], "translation": [0, round(HEAD_TY, 4), 0],
                 "scale": [round(HEAD_SCALE, 4)] * 3},
        "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
        "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
        "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
        "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13],
                                  "scale": [0.68, 0.68, 0.68]},
        "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13],
                                 "scale": [0.68, 0.68, 0.68]},
    }

    return {
        "credit": "弹簧帽 —— 由 tools/generate_spring_hat_assets.py 生成，请勿手改",
        "ambientocclusion": False,
        "gui_light": "front",
        "textures": {"particle": f"{NS}:item/skins/hat/{SKIN_ID}", "atlas": f"{NS}:item/skins/hat/{SKIN_ID}"},
        "display": display,
        "elements": elements,
    }


# ────────────────────────────────────────────────────────────────
#  贴图生成
# ────────────────────────────────────────────────────────────────
def build_texture():
    width = height = 16
    pixels = [(0, 0, 0, 0)] * (width * height)

    # 底座顶面：中心亮、边缘一圈稍暗，并压一圈 1px 描边让轮廓在原版里更清楚
    def brass_top(x, y, u, v):
        edge = min(u, v, 1.0 - u, 1.0 - v)
        base = mix(BRASS_DARK, BRASS_LIGHT, min(1.0, edge * 4.0))
        if edge < 0.12:
            base = mix(base, SHADOW, 0.35)
        return quantize(base, noise=dither(x, y))

    # 底座侧面：竖直渐变 + 每 2px 一道暗纹（像车出来的金属帽托）
    def brass_side(x, y, u, v):
        base = mix(BRASS, BRASS_DARK, v * 0.85)
        if int(v * 4) % 2 == 1:
            base = mix(base, BRASS_DARK, 0.35)
        return quantize(base, noise=dither(x, y))

    # 钢丝侧面：上亮下暗的圆柱感，上下各一条深色收边
    def steel_side(x, y, u, v):
        base = mix(STEEL_LIGHT, STEEL, min(1.0, v * 1.6))
        base = mix(base, STEEL_DARK, max(0.0, v - 0.55) * 1.8)
        if v < 0.12 or v > 0.88:
            base = mix(base, STEEL_DARK, 0.55)
        return quantize(base, noise=dither(x, y))

    def steel_end(x, y, u, v):
        return quantize(mix(STEEL_DARK, SHADOW, 0.25 + 0.3 * v), noise=dither(x, y))

    def steel_top(x, y, u, v):
        base = mix(STEEL_LIGHT, STEEL, v * 0.45)
        return quantize(base, noise=dither(x, y) * 0.6)

    # 绿苹果：顶面偏亮、底面偏暗，侧面带一条高光与像素颗粒。
    def apple_side(x, y, u, v):
        base = mix(APPLE_LIGHT, APPLE_DARK, min(1.0, 0.15 + v * 0.85))
        if u < 0.22 and v < 0.5:
            base = mix(base, APPLE_LIGHT, 0.5)
        return quantize(base, noise=dither(x, y))

    def apple_top(x, y, u, v):
        edge = min(u, v, 1.0 - u, 1.0 - v)
        base = mix(APPLE_DARK, APPLE_LIGHT, min(1.0, edge * 3.2))
        if edge < 0.14:
            base = mix(base, APPLE_DARK, 0.45)
        return quantize(base, noise=dither(x, y))

    def apple_bottom(x, y, u, v):
        return quantize(mix(APPLE_DARK, SHADOW, 0.12 + 0.25 * v), noise=dither(x, y))

    def stem_side(x, y, u, v):
        return quantize(mix(STEM, STEM_DARK, 0.2 + 0.7 * v), noise=dither(x, y) * 0.5)

    def stem_top(x, y, u, v):
        return quantize(mix(STEM, STEM_DARK, 0.25), noise=dither(x, y) * 0.4)

    def leaf(x, y, u, v):
        vein = abs(v - 0.5)
        base = mix(LEAF_LIGHT, LEAF_DARK, 0.25 + u * 0.55)
        if vein < 0.12:
            base = mix(base, APPLE_LIGHT, 0.18)
        return quantize(base, noise=dither(x, y) * 0.7)

    def collar_side(x, y, u, v):
        return quantize(mix(BRASS, BRASS_DARK, 0.25 + v * 0.6), noise=dither(x, y))

    painters = {
        "brass_top": brass_top,
        "brass_side": brass_side,
        "steel_side": steel_side,
        "steel_end": steel_end,
        "steel_top": steel_top,
        "apple_side": apple_side,
        "apple_top": apple_top,
        "apple_bottom": apple_bottom,
        "collar_side": collar_side,
        "stem_side": stem_side,
        "stem_top": stem_top,
        "leaf": leaf,
    }
    for name, rect in ATLAS.items():
        paint(pixels, width, rect, painters[name])

    # 图集剩余区域填成透明（调试时一眼能看出有没有 UV 越界）
    return width, height, pixels


def main():
    model_path = os.path.join(MODEL_DIR, SKIN_ID + ".json")
    tex_path = os.path.join(TEX_DIR, SKIN_ID + ".png")

    os.makedirs(MODEL_DIR, exist_ok=True)
    model = build_model()
    with open(model_path, "w", encoding="utf-8") as handle:
        json.dump(model, handle, ensure_ascii=False, indent=2)
        handle.write("\n")

    width, height, pixels = build_texture()
    size = write_png(tex_path, width, height, pixels)

    print(f"模型已生成：{os.path.relpath(model_path, ROOT)}（{len(model['elements'])} 个元素）")
    print(f"贴图已生成：{os.path.relpath(tex_path, ROOT)}（{width}×{height}，{size} 字节）")
    print(f"几何参数：底座 {CAP_BOTTOM}..{CAP_TOP}，线圈 {COIL_BOTTOM}..{COIL_TOP}"
          f"（半径 {COIL_RADIUS}、{COIL_TURNS} 圈 × {SEGMENTS_PER_TURN} 段），"
          f"绿苹果顶部 {HAT_TOP}，总高 {round(TOTAL_HEIGHT, 3)} 单位")
    print(f"display.head = rotation [0,0,0] / translation.y {round(HEAD_TY, 4)} / scale {round(HEAD_SCALE, 4)}"
          f"（模型偏移 {round(ITEM_OFFSET, 4)}）")


if __name__ == "__main__":
    main()
