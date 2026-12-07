#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""程序化生成「黑洞手雷」皮肤需要的全部美术资源。

为什么用脚本而不是手绘：
  * 黑洞的辨识度全部来自“径向渐变 + 光子环 + 吸积盘条带”这类可计算的图案，
    程序化生成比 16×16 手绘更容易保持一致，也不会在后续微调时失真；
  * 产物全部是纯文本 JSON + 标准 PNG，任何人改完脚本重跑即可，
    不需要额外的画图工具或第三方库（只用标准库 zlib/struct 手写 PNG）。

用法（在 皮肤mod 目录下执行）：
    python tools/generate_black_hole_assets.py

产物：
    assets/habitrain_skins/models/item/skins/grenade/black_hole.json
    assets/habitrain_skins/models/item/skins/grenade/black_hole_in_hand.json
    assets/habitrain_skins/textures/item/skins/grenade/black_hole_disk.png     (16×16, 剪影/挖空)
    assets/habitrain_skins/textures/item/skins/grenade/black_hole_horizon.png  (16×16, 事件视界)
    assets/habitrain_skins/textures/particle/black_hole_disk.png                       (32×32, 半透明)
    assets/habitrain_skins/textures/particle/black_hole_core.png                       (32×32, 半透明)

模型约定（与 docs/skin-effects-api.md 配套）：
  * 几何体是“平放”的（吸积盘位于 XZ 平面，法线 = 模型 +Y），倾斜角度交给 display 变换，
    这样 SkinAnimation 绕 Y 轴的自转永远等于“绕吸积盘法线自转”，无论在手上、地上还是飞行中都成立；
  * 模型关于 (8,8,8) 严格对称，因此 GUI/手持/地面三种显示变换都不会偏心；
  * 贴图统一 16×16，UV 直接按像素写，规避大图集 UV 归一化的坑。
"""

import json
import math
import os
import struct
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
NS = "habitrain_skins"
ITEM_DIR = os.path.join(RES, "assets", NS, "models", "item", "skins", "grenade")
TEX_ITEM_DIR = os.path.join(RES, "assets", NS, "textures", "item", "skins", "grenade")
TEX_PARTICLE_DIR = os.path.join(RES, "assets", NS, "textures", "particle")

SKIN_ID = "black_hole"
FACES = ("north", "south", "east", "west", "up", "down")
# 倾斜角：display 变换里绕 X 的旋转。58° 时吸积盘相对正面约 32°，
# 既有明显的椭圆透视，又不会薄到看不见。
TILT = 58
# 吸积盘法线为 +Y，绕 X 倾斜才会朝向视线（Z 轴）；62° = 法线偏离正面 28°。
# 原版自动镜像左手的 Y/Z 角度，X 倾角在左右手保持一致。
HAND_TILT = 62


# ────────────────────────────────────────────────────────────────
#  PNG 写出：只用标准库，避免引入 Pillow 依赖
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


def quantize(color, alpha, dither=0.0):
    """把浮点颜色量化成 8 位；dither>0 时做一点有序抖动，避免 16×16 出现色带。"""
    r, g, b = color
    return (clamp_byte(r + dither), clamp_byte(g + dither), clamp_byte(b + dither), clamp_byte(alpha))


def dither_amount(x, y):
    """4×4 有序抖动表，取值约 -3..+3，用来模拟原版贴图的颗粒感。"""
    table = ((0, 8, 2, 10), (12, 4, 14, 6), (3, 11, 1, 9), (15, 7, 13, 5))
    return (table[y % 4][x % 4] / 15.0 - 0.5) * 7.0


# 调色板：从白热核心 → 冰蓝 → 紫罗兰 → 深紫，与「星空 / 末地」原版色系一致
HOT = (255, 252, 240)
CYAN = (150, 232, 255)
AZURE = (110, 170, 255)
VIOLET = (150, 92, 255)
DEEP = (58, 26, 96)
VOID = (6, 4, 12)


def hot_spots(radius_norm, angle):
    """几个更亮的“热斑”：吸积盘本来就不均匀，同时让自转一眼可见。"""
    total = 0.0
    for r0, a0, size in ((0.355, 0.65, 0.075), (0.425, 2.75, 0.095), (0.315, 4.55, 0.06)):
        delta_r = radius_norm - r0
        delta_a = math.atan2(math.sin(angle - a0), math.cos(angle - a0))
        dist = math.hypot(delta_r, delta_a * radius_norm * 1.15)
        total += max(0.0, 1.0 - dist / size) ** 2
    return total


def disk_color(radius_norm, angle, x, y):
    """吸积盘的颜色：按半径做白热→冰蓝→紫罗兰渐变，按角度做条带与多普勒增亮。"""
    # 基础径向渐变（半径分段与 item_disk_texture 里的挖空/光子环阈值对齐）
    if radius_norm < 0.335:
        base = mix(HOT, CYAN, (radius_norm - 0.265) / 0.07)
    elif radius_norm < 0.395:
        base = mix(CYAN, AZURE, (radius_norm - 0.335) / 0.06)
    elif radius_norm < 0.45:
        base = mix(AZURE, VIOLET, (radius_norm - 0.395) / 0.055)
    else:
        base = mix(VIOLET, DEEP, (radius_norm - 0.45) / 0.05)

    # 螺旋条带：让自转“看得见”，也让盘面不像塑料
    streak = 0.5 + 0.5 * math.sin(angle * 3.0 + radius_norm * 46.0)
    band = 0.5 + 0.5 * math.sin(angle * 7.0 - radius_norm * 30.0)
    brightness = 0.60 + 0.52 * streak + 0.16 * band

    # 多普勒增亮：靠近观察者的一侧更亮，是黑洞最标志性的细节之一
    doppler = 1.0 + 0.30 * math.cos(angle - math.pi * 0.25)
    brightness *= doppler
    brightness *= 1.0 + 0.85 * hot_spots(radius_norm, angle)

    return mix(VOID, base, min(1.0, brightness))


def item_disk_texture(size=16):
    """物品模型用的吸积盘贴图：剪影式 alpha（只有 0/255）。

    半径分层（按 16×16 贴图的像素半径，盘面本体半径 8px）：
      * r < 4.2   挖空 —— 由黑色核心的几何体填满，黑色才是“事件视界”；
      * 4.2–5.0   光子环（紧贴视界的亮环，黑洞辨识度的关键）；
      * 5.0–7.9   吸积盘本体（螺旋条带 + 多普勒增亮 + 热斑）；
      * 7.9–8.1   外缘暗环，给剪影收边；
      * > 8.1     透明。
    """
    pixels = []
    half = size / 2.0
    for y in range(size):
        for x in range(size):
            dx = (x + 0.5) - half
            dy = (y + 0.5) - half
            radius = math.hypot(dx, dy)          # 像素半径
            angle = math.atan2(dy, dx)
            if radius < 4.2:
                pixels.append((0, 0, 0, 0))
            elif radius < 5.0:
                glow = mix(HOT, CYAN, (radius - 4.2) / 0.8)
                # 顶部更亮一点：模拟远景盘面被引力弯折后叠在上方
                lift = 1.0 + 0.35 * max(0.0, -math.sin(angle))
                pixels.append(quantize([min(255.0, channel * lift) for channel in glow], 255,
                                       dither_amount(x, y) * 0.6))
            elif radius < 7.9:
                pixels.append(quantize(disk_color(radius / size, angle, x, y), 255,
                                       dither_amount(x, y) * (0.4 if radius < 7.2 else 0.9)))
            elif radius < 8.1:
                pixels.append(quantize(mix(DEEP, VOID, (radius - 7.9) / 0.2), 255,
                                       dither_amount(x, y)))
            else:
                pixels.append((0, 0, 0, 0))
    return pixels


def item_horizon_texture(size=16):
    """事件视界贴图：接近纯黑，只留极弱的紫色细节，避免 3D 黑块变成死平面。"""
    pixels = []
    half = size / 2.0
    for y in range(size):
        for x in range(size):
            dx = (x + 0.5) - half
            dy = (y + 0.5) - half
            radius = math.hypot(dx, dy) / half
            grain = 0.5 + 0.5 * math.sin(x * 2.3 + y * 1.7)
            # 靠近边缘略微透出一点紫，像被周围的光“擦亮”了一圈
            rim = max(0.0, radius - 0.55) / 0.45
            color = mix(VOID, (26, 12, 44), 0.18 * grain + 0.55 * rim)
            pixels.append(quantize(color, 255, dither_amount(x, y) * 0.5))
    return pixels


def particle_disk_texture(size=32):
    """爆炸特效用的吸积盘贴图：半透明、软边，中心是纯黑视界。"""
    pixels = []
    half = size / 2.0
    for y in range(size):
        for x in range(size):
            dx = (x + 0.5) - half
            dy = (y + 0.5) - half
            radius = math.hypot(dx, dy) / size
            angle = math.atan2(dy, dx)
            if radius > 0.5:
                pixels.append((0, 0, 0, 0))
                continue
            if radius < 0.262:
                # 视界阴影：不透明纯黑，任何角度都能把背景“吃掉”
                pixels.append((2, 1, 5, 255))
            elif radius < 0.315:
                glow = mix(HOT, CYAN, (radius - 0.262) / 0.053)
                lift = 1.0 + 0.30 * max(0.0, -math.sin(angle))
                pixels.append(quantize([min(255.0, c * lift) for c in glow], 255))
            else:
                color = disk_color(radius, angle, x, y)
                # 外缘软过渡：0.42 之后 alpha 渐隐，避免出现硬边圆盘
                alpha = 255.0 if radius <= 0.42 else 255.0 * (1.0 - (radius - 0.42) / 0.08)
                pixels.append(quantize(color, max(0.0, alpha), dither_amount(x, y)))
    return pixels


def particle_core_texture(size=32):
    """爆炸特效的核心贴图：黑色球体 + 光子环 + 上下两段引力透镜弧 + 外发光。"""
    pixels = []
    half = size / 2.0
    for y in range(size):
        for x in range(size):
            dx = (x + 0.5) - half
            dy = (y + 0.5) - half
            radius = math.hypot(dx, dy) / size
            angle = math.atan2(dy, dx)
            if radius > 0.5:
                pixels.append((0, 0, 0, 0))
                continue
            if radius < 0.185:
                pixels.append((2, 1, 5, 255))
            elif radius < 0.225:
                glow = mix(HOT, CYAN, (radius - 0.185) / 0.04)
                pixels.append(quantize(glow, 255))
            else:
                # 外发光：上下两条更亮（被弯折的远景盘面），其余是柔和紫晕
                arc = max(0.0, abs(math.sin(angle)) - 0.55) / 0.45
                fade = 1.0 - (radius - 0.225) / 0.275
                alpha = 235.0 * fade * (0.55 + 0.75 * arc)
                color = mix(VIOLET, CYAN, 0.45 * arc + 0.25 * fade)
                pixels.append(quantize(color, max(0.0, alpha), dither_amount(x, y)))
    return pixels


# ────────────────────────────────────────────────────────────────
#  模型 JSON
# ────────────────────────────────────────────────────────────────

def box_element(box_from, box_to, texture, uv=(0, 0, 16, 16), rotation=None, faces=None):
    """一个方块元素。`faces` 可以只保留部分面（例如薄板只留上下面，避免出现方框边框）。"""
    wanted = faces if faces is not None else FACES
    rendered = {}
    for face in wanted:
        rendered[face] = {"texture": texture, "uv": list(uv)}
    element = {"from": list(box_from), "to": list(box_to), "faces": rendered}
    if rotation is not None:
        element["rotation"] = rotation
    return element


# 事件视界几何体的半径（模型单位）：平面处 3.4，45° 旋转后的棱角处约 4.8。
CORE_INNER = 4.6
CORE_OUTER = 11.4


def build_elements():
    """事件视界 = 方块 + 绕 Y 旋转 45° 的同一方块（八棱柱，像一颗被磨圆的黑色球），
    吸积盘 = 一片只保留上下面的薄板（靠贴图 alpha 剪成圆盘）。

    为什么不做“三个方向都旋转”的球：绕 X 或 Z 旋转 45° 会让方块的棱角伸出去，
    正面看会变成带尖刺的星形；只绕 Y 旋转得到的八棱柱从主要视角看都是圆润的，
    而且完全不需要超过 ±45° 的旋转（原版上限）。
    """
    elements = []
    elements.append(box_element((CORE_INNER, CORE_INNER, CORE_INNER),
                                (CORE_OUTER, CORE_OUTER, CORE_OUTER), "#horizon"))
    elements.append(box_element((CORE_INNER, CORE_INNER, CORE_INNER),
                                (CORE_OUTER, CORE_OUTER, CORE_OUTER), "#horizon",
                                rotation={"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": False}))
    # 吸积盘：只保留 up/down 两个面。若保留侧面，薄板的四个边会在物品上画出一个
    # 发光的“方框”（离线预览 tools/preview_black_hole_model.py 能直接看出来）。
    elements.append(box_element((0.2, 7.6, 0.2), (15.8, 8.4, 15.8), "#disk",
                                uv=(0, 0, 16, 16), faces=("up", "down")))
    return elements


def display_block(hand_contexts_only=False):
    """display 变换。

    吸积盘几何体是平放的，所以“看起来像一块倾斜的盘”完全由这里决定：
      * GUI / 地面 / 展示框：绕 X 倾斜 58°；
      * 手持：绕 X 倾斜 62°，使 +Y 法线朝向 Z 轴，盘面呈椭圆而不是侧立；
        左右手使用同一 X 倾角，不额外对 Y/Z 做镜像；
      * 平移沿用原版 handheld / generated 的数值，所以屏幕位置和原版物品一致。
    """
    hand = {
        "thirdperson_righthand": {"rotation": [HAND_TILT, 0, 0], "translation": [0, 4, 0.5],
                                  "scale": [0.7, 0.7, 0.7]},
        "thirdperson_lefthand": {"rotation": [HAND_TILT, 0, 0], "translation": [0, 4, 0.5],
                                 "scale": [0.7, 0.7, 0.7]},
        "firstperson_righthand": {"rotation": [HAND_TILT, 0, 0], "translation": [1.13, 3.2, 1.13],
                                  "scale": [0.72, 0.72, 0.72]},
        "firstperson_lefthand": {"rotation": [HAND_TILT, 0, 0], "translation": [1.13, 3.2, 1.13],
                                 "scale": [0.72, 0.72, 0.72]},
    }
    world = {
        "gui": {"rotation": [TILT, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
        "ground": {"rotation": [TILT, 0, 0], "translation": [0, 2, 0], "scale": [0.55, 0.55, 0.55]},
        "fixed": {"rotation": [TILT, 0, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
        "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [0.85, 0.85, 0.85]},
    }
    if hand_contexts_only:
        # 手持专用模型：以手持为准（更大的手持缩放），其余上下文与基础模型一致。
        hand["firstperson_righthand"]["scale"] = [0.78, 0.78, 0.78]
        hand["firstperson_lefthand"]["scale"] = [0.78, 0.78, 0.78]
        display = dict(world)
        display.update(hand)
        return display
    display = dict(hand)
    display.update(world)
    return display


def build_model(hand_contexts_only=False):
    return {
        "credit": "黑洞手雷 —— 由 tools/generate_black_hole_assets.py 生成，请勿手改",
        "ambientocclusion": False,
        "gui_light": "front",
        "textures": {
            "particle": f"{NS}:item/skins/grenade/{SKIN_ID}_horizon",
            "horizon": f"{NS}:item/skins/grenade/{SKIN_ID}_horizon",
            "disk": f"{NS}:item/skins/grenade/{SKIN_ID}_disk",
        },
        "elements": build_elements(),
        "display": display_block(hand_contexts_only),
    }


# ────────────────────────────────────────────────────────────────
#  主流程
# ────────────────────────────────────────────────────────────────

def write_json(path, payload):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as handle:
        json.dump(payload, handle, ensure_ascii=False, indent=2)
        handle.write("\n")


def main():
    written = []

    base_model = os.path.join(ITEM_DIR, f"{SKIN_ID}.json")
    hand_model = os.path.join(ITEM_DIR, f"{SKIN_ID}_in_hand.json")
    write_json(base_model, build_model(False))
    write_json(hand_model, build_model(True))
    written += [base_model, hand_model]

    disk_png = os.path.join(TEX_ITEM_DIR, f"{SKIN_ID}_disk.png")
    horizon_png = os.path.join(TEX_ITEM_DIR, f"{SKIN_ID}_horizon.png")
    write_png(disk_png, 16, 16, item_disk_texture(16))
    write_png(horizon_png, 16, 16, item_horizon_texture(16))
    written += [disk_png, horizon_png]

    fx_disk = os.path.join(TEX_PARTICLE_DIR, "black_hole_disk.png")
    fx_core = os.path.join(TEX_PARTICLE_DIR, "black_hole_core.png")
    write_png(fx_disk, 32, 32, particle_disk_texture(32))
    write_png(fx_core, 32, 32, particle_core_texture(32))
    written += [fx_disk, fx_core]

    elements = len(build_elements())
    print(f"[黑洞手雷] 已生成 {len(written)} 个文件（模型元素 {elements} 个，"
          f"面数约 {elements * 6 - 2}）：")
    for path in written:
        print("  " + os.path.relpath(path, ROOT).replace("\\", "/"))


if __name__ == "__main__":
    main()
