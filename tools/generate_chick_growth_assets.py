#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""程序化生成「成长小鸡」（hat/chick_growth）四阶段 3D 模型与 128×128 像素材质图集。

贴合玩家 8×8 头顶（y = 8.0）并呈渐进成长比例：
  * 阶段 1（stage_0，对局 < 100）：手工交错编织鸟巢 + 细腻麦草 + 圆润卵形奶油微斑蛋
  * 阶段 2（stage_1，对局 100–999）：同款鸟巢 + 一体化倒角圆头小黄鸡（双呆毛、正脸亮眼腮红、立体小喙、弧形小翅与扇翘尾）
  * 阶段 3（stage_2，对局 1000–2000）：离巢成长小黄鸡（三趾橙色小爪、呆毛/双翅尖/尾尖柔和渐变青翠羽尖）
  * 阶段 4（stage_3，对局 > 2000）：成年翡翠大鸡（飘逸三阶翡翠鸡冠、水滴深青肉垂、蓬松颈羽围领、柔羽薄荷胸腹、三层叠翠羽翼与三羽锦扇尾）

设计约束：
  * 眼睛与腮红仅绘制在正脸（north），侧脸（west/east）为干净柔和的羽毛渐变，杜绝 3/4 视角出现多余侧眼。
  * 仅依赖 Python 标准库（通过 generate_spring_hat_assets.write_png 写 PNG）。

运行：
    python3 tools/generate_chick_growth_assets.py
"""

import json
import math
from pathlib import Path
from generate_spring_hat_assets import write_png

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/habitrain_skins"
MODEL_DIR = ASSETS / "models/item/skins/hat"
TEXTURE_PATH = ASSETS / "textures/item/skins/hat/chick_growth.png"
SUBSTRATE_MODEL_PATH = ASSETS / "models/item/chick_growth.json"

# ════════════════════════════════════════════════════════════════
#  头顶缩放与锚点常量（1 单位 = 1/16 格，Y 轴朝上，原点在玩家脖子）
#  各阶段在 8×8 玩家头顶上呈自然成长递进（底座底面均精确落在 y = 8.0）：
#    阶段 1（巢中蛋）  : scale = 0.96 -> 巢宽 9.0, 顶高 y = 14.24
#    阶段 2（巢中小鸡）: scale = 0.96 -> 巢宽 9.0, 顶高 y = 16.64（与阶段 1 同尺寸鸟巢）
#    阶段 3（青尖小鸡）: scale = 1.04 -> 身翅宽 8.7, 顶高 y = 17.36（离巢长胖长高）
#    阶段 4（成年翠鸡）: scale = 1.08 -> 丰满宽 9.8, 顶高 y = 18.53（最饱满大气）
#  必须与 build.gradle verifySkinAssets ⑥ 及 ChickGrowthModelTest 的锚点校验保持一致。
# ════════════════════════════════════════════════════════════════
HEAD_TOP = 8.0
STAGE_HEAD_SCALES = [0.96, 0.96, 1.04, 1.08]
STAGE_TOPS = [10.4, 14.4, 14.4, 15.6]

ATLAS_SIZE = 128
ALLOWED_ANGLES = (-45.0, -22.5, 0.0, 22.5, 45.0)

# ════════════════════════════════════════════════════════════════
#  128×128 图集分区（像素坐标 [u0, v0, u1, v1]，全区域零重叠）
#  UV 方向铁律（Minecraft FaceInfo）：
#    north (-Z): u0=+X(观看左), u1=-X(观看右), v0=+Y(上), v1=-Y(下)
#    west  (-X): u0=-Z(前),     u1=+Z(后),     v0=+Y(上), v1=-Y(下)
#    east  (+X): u0=+Z(后),     u1=-Z(前),     v0=+Y(上), v1=-Y(下)
#    up    (+Y): v0=-Z(前),     v1=+Z(后)
#    down  (-Y): v0=+Z(后),     v1=-Z(前)
# ════════════════════════════════════════════════════════════════
# Row 0..1 (y = 0..32): 鸟巢、麦草、蛋壳、青翠色系
TILE_NEST_LIGHT = (0, 0, 16, 16)
TILE_NEST_MID = (16, 0, 32, 16)
TILE_STRAW = (32, 0, 48, 16)
TILE_STRAW_LIGHT = (48, 0, 64, 16)
TILE_EGG_TOP = (64, 0, 80, 16)
TILE_EGG_CLEAN = (80, 0, 96, 16)
TILE_EGG_SPECKLE_A = (96, 0, 112, 16)
TILE_EGG_SPECKLE_B = (112, 0, 128, 16)

TILE_NEST_DARK = (0, 16, 16, 32)
TILE_NEST_DEEP = (16, 16, 32, 32)
TILE_STRAW_DARK = (32, 16, 48, 32)
TILE_NEST_INNER = (48, 16, 64, 32)
TILE_EGG_SHADE = (64, 16, 80, 32)
TILE_TEAL_TIP = (80, 16, 96, 32)
TILE_TEAL_DARK = (96, 16, 112, 32)
TILE_TEAL_DEEP = (112, 16, 128, 32)

# Row 2..3 (y = 32..64): 小黄鸡区域
TILE_CHICK_FACE = (0, 32, 32, 56)           # 32×24 正脸（圆角亮眼 + 柔和桃粉腮红）
# 侧脸干净纯绒毛渐变（彻底无多余眼睛、无侧腮红）
TILE_CHICK_SIDE_WEST = (32, 32, 60, 56)     # 28×24，前(-Z)微暖亮、后(+Z)柔和过渡
TILE_CHICK_SIDE_EAST = (60, 32, 32, 56)     # 水平翻转使前缘对齐 -Z
TILE_CHICK_TUFT_TEAL = (0, 56, 32, 64)      # 32×8 顶部青翠→底部嫩黄垂直渐变
TILE_EGG_STEP_UP = (32, 56, 60, 64)         # 28×8 蛋壳阶梯顶面光影补偿色（消除亮白层纹）

TILE_CHICK_YELLOW = (64, 32, 80, 48)
TILE_CHICK_GOLD = (80, 32, 96, 48)
TILE_CHICK_TOP = (96, 32, 112, 48)
TILE_CHICK_BACK = (112, 32, 128, 48)
TILE_CHICK_BELLY = (64, 48, 80, 64)
TILE_BEAK_UPPER = (80, 48, 96, 56)
TILE_BEAK_LOWER = (80, 56, 96, 64)
TILE_FOOT_ORANGE = (96, 48, 112, 64)
# 阶段 3 翅膀侧贴图：左(u0=前-Z) 明黄羽，右(u1=后+Z) 柔和渐变为青翠羽尖
TILE_CHICK_WING_TEAL_WEST = (112, 48, 128, 64)
TILE_CHICK_WING_TEAL_EAST = (128, 48, 112, 64)

# Row 4..7 (y = 64..128): 成年翡翠鸡区域
TILE_HEN_FACE = (0, 64, 32, 88)             # 32×24 正脸（清澈圆角亮眼 + 浅薄荷颊斑）
# 侧脸干净纯翡翠绒毛（彻底无多余眼睛、无侧腮红）
TILE_HEN_SIDE_WEST = (32, 64, 60, 88)       # 28×24
TILE_HEN_SIDE_EAST = (60, 64, 32, 88)       # 水平翻转使前缘对齐 -Z
TILE_HEN_COMB = (0, 88, 32, 96)             # 32×8 顶部亮孔雀青→底部暗青羽冠渐变
TILE_HEN_COLLAR = (32, 88, 60, 96)          # 28×8 亮翠颈羽围领

TILE_EMERALD_MAIN = (64, 64, 80, 80)
TILE_EMERALD_LIT = (80, 64, 96, 80)
TILE_EMERALD_SHADE = (96, 64, 112, 80)
TILE_EMERALD_TOP = (112, 64, 128, 80)
TILE_HEN_BELLY = (64, 80, 96, 112)          # 32×32 柔羽浅薄荷绿胸腹
TILE_HEN_WING_WEST = (96, 80, 128, 112)     # 32×32 前鲜翠→后深青渐变大翅
TILE_HEN_WING_EAST = (128, 80, 96, 112)
TILE_HEN_WING_UP = (0, 96, 32, 128)         # 32×32 翅顶面前鲜翠→后深青
TILE_HEN_WING_DOWN = (0, 128, 32, 96)
TILE_HEN_TAIL = (32, 96, 64, 128)           # 32×32 孔雀青大翎羽（带亮翠羽轴）
# 阶段 3 翅膀顶/底面：上(v0=前-Z) 明黄 → 下(v1=后+Z) 青翠尖
TILE_CHICK_WING_TEAL_UP = (64, 112, 96, 128)
TILE_CHICK_WING_TEAL_DOWN = (64, 128, 96, 112)
TILE_WATTLE = (96, 112, 128, 128)           # 32×16 深青肉垂


def clamp_byte(v):
    return 0 if v < 0 else (255 if v > 255 else int(round(v)))


def blend(c1, c2, t):
    t = 0.0 if t < 0.0 else (1.0 if t > 1.0 else t)
    return (
        clamp_byte(c1[0] + (c2[0] - c1[0]) * t),
        clamp_byte(c1[1] + (c2[1] - c1[1]) * t),
        clamp_byte(c1[2] + (c2[2] - c1[2]) * t),
    )


def hash2d(ix, iy, seed):
    n = (ix * 374761393 + iy * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def build_texture():
    """生成 128×128 RGBA 精致像素材质图集（柔和体素羽毛光影、无多余侧眼）。"""
    W = H = ATLAS_SIZE
    pixels = [(240, 212, 164, 255)] * (W * H)

    def put(x, y, rgb, a=255):
        if 0 <= x < W and 0 <= y < H:
            pixels[y * W + x] = (clamp_byte(rgb[0]), clamp_byte(rgb[1]), clamp_byte(rgb[2]), a)

    def fill_grain_tile(rect, base, light, dark, seed, grain_x=2, grain_y=2,
                        grad_top=0.10, grad_bot=0.14, edge_bevel=False):
        x0, y0, x1, y1 = rect
        rw, rh = x1 - x0, y1 - y0
        for y in range(y0, y1):
            for x in range(x0, x1):
                u, v = x - x0, y - y0
                t_v = v / max(1, rh - 1)
                r = hash2d(u // grain_x, v // grain_y, seed)
                fine = hash2d(u, v, seed + 17)
                if r > 0.62:
                    col = blend(base, light, (r - 0.62) / 0.38 * 0.55)
                elif r < 0.38:
                    col = blend(base, dark, (0.38 - r) / 0.38 * 0.55)
                else:
                    col = base
                col = blend(col, light if fine > 0.5 else dark, abs(fine - 0.5) * 0.16)
                if t_v < 0.4:
                    col = blend(col, light, (1.0 - t_v / 0.4) * grad_top)
                elif t_v > 0.55:
                    col = blend(col, dark, ((t_v - 0.55) / 0.45) * grad_bot)
                if edge_bevel:
                    if v == 0:
                        col = blend(col, light, 0.18)
                    elif v == rh - 1:
                        col = blend(col, dark, 0.22)
                put(x, y, col)

    def paint_rect(x0, y0, w, h, rgb):
        for dy in range(h):
            for dx in range(w):
                put(x0 + dx, y0 + dy, rgb)

    def paint_soft_speckle(ox, oy, cx, cy, size, col_core, col_edge):
        if size == 1:
            put(ox + cx, oy + cy, col_core)
        elif size == 2:
            paint_rect(ox + cx, oy + cy, 2, 2, col_core)
            put(ox + cx + 1, oy + cy + 1, col_edge)
        else:
            paint_rect(ox + cx, oy + cy, 3, 2, col_edge)
            paint_rect(ox + cx, oy + cy, 2, 2, col_core)
            put(ox + cx + 1, oy + cy + 2, col_edge)

    # ── 1. 鸟巢木枝（细腻横向木纤维纹 + 暖棕明暗层次） ──
    fill_grain_tile(TILE_NEST_LIGHT, (176, 102, 50), (204, 128, 70), (144, 78, 34), 101,
                    grain_x=4, grain_y=1, grad_top=0.14, grad_bot=0.18, edge_bevel=True)
    fill_grain_tile(TILE_NEST_MID,   (146, 80, 38),  (174, 102, 52), (118, 60, 24), 102,
                    grain_x=4, grain_y=1, grad_top=0.12, grad_bot=0.18, edge_bevel=True)
    fill_grain_tile(TILE_NEST_DARK,  (118, 60, 26),  (144, 78, 36),  (90, 42, 16),  103,
                    grain_x=4, grain_y=1, grad_top=0.10, grad_bot=0.20, edge_bevel=True)
    fill_grain_tile(TILE_NEST_DEEP,  (90, 44, 18),   (114, 58, 26),  (66, 30, 12),  104,
                    grain_x=4, grain_y=1, grad_top=0.08, grad_bot=0.22, edge_bevel=True)

    # ── 2. 细腻暖麦稻草（偏温润小麦金，与小黄鸡鲜明黄拉开清晰色温层次） ──
    fill_grain_tile(TILE_STRAW,       (232, 184, 76),  (248, 208, 106), (202, 150, 48), 111,
                    grain_x=1, grain_y=4, grad_top=0.16, grad_bot=0.18, edge_bevel=False)
    fill_grain_tile(TILE_STRAW_LIGHT, (244, 204, 102), (254, 224, 134), (218, 170, 68), 112,
                    grain_x=1, grain_y=4, grad_top=0.16, grad_bot=0.16, edge_bevel=False)
    fill_grain_tile(TILE_STRAW_DARK,  (204, 152, 52),  (226, 176, 74),  (168, 118, 34), 113,
                    grain_x=1, grain_y=4, grad_top=0.12, grad_bot=0.20, edge_bevel=False)
    fill_grain_tile(TILE_NEST_INNER,  (156, 108, 42),  (184, 132, 56),  (118, 76, 26),  114,
                    grain_x=2, grain_y=2, grad_top=0.08, grad_bot=0.22, edge_bevel=False)

    # ── 3. 温润奶油蛋壳（柔和瓷润高光 + 光照补偿阶梯顶面 + 自然焦糖小雀斑） ──
    fill_grain_tile(TILE_EGG_TOP,       (246, 232, 206), (253, 244, 224), (236, 218, 186), 120,
                    grain_x=2, grain_y=2, grad_top=0.10, grad_bot=0.08)
    fill_grain_tile(TILE_EGG_CLEAN,     (244, 226, 192), (252, 238, 210), (232, 210, 172), 121,
                    grain_x=2, grain_y=2, grad_top=0.08, grad_bot=0.10)
    fill_grain_tile(TILE_EGG_SPECKLE_A, (242, 222, 186), (250, 235, 204), (228, 204, 166), 122,
                    grain_x=2, grain_y=2, grad_top=0.06, grad_bot=0.12)
    fill_grain_tile(TILE_EGG_SPECKLE_B, (242, 222, 186), (250, 235, 204), (228, 204, 166), 123,
                    grain_x=2, grain_y=2, grad_top=0.06, grad_bot=0.12)
    fill_grain_tile(TILE_EGG_SHADE,     (228, 202, 164), (240, 218, 182), (208, 178, 138), 124,
                    grain_x=2, grain_y=2, grad_top=0.06, grad_bot=0.16)
    # 蛋壳阶梯曲面的 up 面光照补偿色（抵消 Minecraft up=1.0 与侧面 0.8/0.6 的亮度跃迁，消除白条纹！）
    fill_grain_tile(TILE_EGG_STEP_UP,   (208, 188, 156), (218, 198, 166), (196, 176, 144), 125,
                    grain_x=2, grain_y=2, grad_top=0.05, grad_bot=0.05)

    # 雀斑 A（正/左面：清晰可爱的淡焦糖小雀斑）
    paint_soft_speckle(96, 0, 3, 4, 2, (194, 156, 112), (216, 184, 142))
    paint_soft_speckle(96, 0, 10, 3, 2, (202, 164, 120), (220, 188, 148))
    paint_soft_speckle(96, 0, 11, 8, 3, (190, 152, 108), (214, 180, 138))
    paint_soft_speckle(96, 0, 5, 11, 2, (198, 160, 116), (218, 186, 144))
    paint_soft_speckle(96, 0, 2, 9, 1, (204, 168, 124), (222, 192, 152))
    # 雀斑 B（右/背面：稀疏错落，避免四面机械重复）
    paint_soft_speckle(112, 0, 4, 5, 2, (196, 158, 114), (218, 186, 146))
    paint_soft_speckle(112, 0, 10, 9, 2, (200, 164, 120), (220, 188, 148))
    paint_soft_speckle(112, 0, 7, 12, 1, (204, 168, 124), (222, 192, 152))

    # ── 4. 青翠羽尖与深翡翠青色系 ──
    fill_grain_tile(TILE_TEAL_TIP,  (44, 188, 148), (82, 218, 176), (24, 152, 118), 131,
                    grain_x=2, grain_y=3, grad_top=0.16, grad_bot=0.16)
    fill_grain_tile(TILE_TEAL_DARK, (14, 122, 98),  (32, 152, 122), (6, 92, 74),    132,
                    grain_x=2, grain_y=3, grad_top=0.14, grad_bot=0.18)
    fill_grain_tile(TILE_TEAL_DEEP, (8, 92, 74),    (22, 122, 98),  (4, 66, 52),    133,
                    grain_x=2, grain_y=3, grad_top=0.12, grad_bot=0.20)

    # ── 5. 小黄鸡绒毛、柔羽奶黄肚皮、蜜橘小喙与橙爪 ──
    fill_grain_tile(TILE_CHICK_YELLOW, (254, 208, 38), (255, 232, 92),  (238, 182, 20), 141,
                    grain_x=2, grain_y=2, grad_top=0.14, grad_bot=0.14)
    fill_grain_tile(TILE_CHICK_GOLD,   (244, 188, 24), (255, 214, 58),  (220, 158, 14), 142,
                    grain_x=2, grain_y=2, grad_top=0.10, grad_bot=0.18)
    fill_grain_tile(TILE_CHICK_TOP,    (255, 220, 64), (255, 238, 118), (244, 196, 30), 143,
                    grain_x=2, grain_y=2, grad_top=0.10, grad_bot=0.10)
    fill_grain_tile(TILE_CHICK_BACK,   (250, 202, 34), (255, 226, 76),  (232, 174, 18), 144,
                    grain_x=2, grain_y=2, grad_top=0.14, grad_bot=0.18)
    fill_grain_tile(TILE_BEAK_UPPER,   (252, 134, 28), (255, 168, 66),  (224, 102, 14), 145,
                    grain_x=2, grain_y=2, grad_top=0.18, grad_bot=0.16)
    fill_grain_tile(TILE_BEAK_LOWER,   (218, 90, 18),  (242, 114, 30),  (186, 68, 10),  146,
                    grain_x=2, grain_y=2, grad_top=0.10, grad_bot=0.20)
    fill_grain_tile(TILE_FOOT_ORANGE,  (246, 124, 28), (255, 154, 58),  (210, 92, 14),  147,
                    grain_x=2, grain_y=2, grad_top=0.16, grad_bot=0.18)

    # 小黄鸡柔羽奶黄肚皮 (64..80, 48..64)：温暖像素绒毛质感（拒绝刺眼发光白光斑）
    for y in range(48, 64):
        for x in range(64, 80):
            u, v = x - 64, y - 48
            bx, by = u // 2, v // 2
            # 像素阶梯式圆盾胸腹 + 底部绒羽层次
            scallop = 0.08 * math.sin((u + 0.5) * 1.15)
            d = math.hypot((u - 7.5) / 6.9, (v - 8.2) / 7.5) + scallop
            r = hash2d(bx, by, 148)
            fine = hash2d(u, v, 149)
            if d < 0.72:
                # 温暖鹅黄奶绒（微偏柔和奶油，不发死白）
                col = blend((255, 236, 142), (255, 244, 168), r * 0.55)
            elif d < 0.98:
                col = blend((255, 224, 96), (255, 236, 132), r * 0.50)
            else:
                col = blend((252, 206, 38), (240, 184, 22), r * 0.50)
            # 轻微下摆绒毛压暗
            if v >= 13:
                col = blend(col, (230, 174, 20), ((v - 12) / 4.0) * 0.25)
            col = blend(col, (255, 244, 172) if fine > 0.5 else (234, 182, 28), abs(fine - 0.5) * 0.12)
            put(x, y, col)

    # ── 6. 小黄鸡正脸 (0..32, 32..56)：柔光大额头 + 圆润黑亮大眼 + 柔和桃粉腮红 ──
    for y in range(32, 56):
        for x in range(0, 32):
            u, v = x, y - 32
            r = hash2d(u // 2, v // 2, 151)
            fine = hash2d(u, v, 159)
            base = (254, 210, 42)
            forehead_d = math.hypot((u - 15.5) / 10.5, (v - 3.5) / 5.5)
            if forehead_d < 1.0:
                col = blend(base, (255, 236, 108), (1.0 - forehead_d) * 0.62)
            elif v >= 19:
                col = blend(base, (240, 184, 22), ((v - 18) / 6.0) * 0.52)
            else:
                col = base
            col = blend(col, (255, 228, 78) if r > 0.5 else (244, 192, 24), abs(r - 0.5) * 0.34)
            col = blend(col, (255, 232, 92) if fine > 0.5 else (242, 188, 22), abs(fine - 0.5) * 0.14)
            put(x, y, col)

    eye_pupil = (44, 22, 12)
    eye_iris = (86, 46, 22)
    eye_rim = (224, 166, 22)
    eye_shine = (255, 252, 244)
    eye_glint = (244, 220, 184)
    cheek_core = (255, 134, 86)
    cheek_soft = (255, 174, 78)

    # 灵动圆角大圆眼（只画在正脸！宽 6、高 6，微切四角水汪汪）
    for ex in (5, 21):
        ey = 32 + 8
        paint_rect(ex + 1, ey + 6, 4, 1, eye_rim)
        paint_rect(ex + 1, ey, 4, 6, eye_pupil)
        paint_rect(ex, ey + 1, 6, 4, eye_pupil)
        paint_rect(ex + 1, ey + 4, 4, 1, eye_iris)
        paint_rect(ex + 2, ey + 5, 2, 1, eye_iris)
        paint_rect(ex + 3, ey + 1, 2, 2, eye_shine)
        put(ex + 1, ey + 4, eye_glint)

    # 柔和椭圆桃粉腮红（仅在正脸眼外下方）
    for cx0 in (2, 25):
        cy0 = 32 + 15
        paint_rect(cx0, cy0, 5, 3, cheek_soft)
        paint_rect(cx0 + 1, cy0, 3, 3, cheek_core)
        paint_rect(cx0, cy0 + 1, 5, 1, cheek_core)

    # 小黄鸡侧脸 (32..60, 32..56)：彻底无眼睛、无侧腮红！干净温润的纯绒毛侧脸
    for y in range(32, 56):
        for x in range(32, 60):
            u, v = x - 32, y - 32
            r = hash2d(u // 2, v // 2, 152)
            fine = hash2d(u, v, 153)
            t_v = v / 23.0
            t_u = u / 27.0
            col = blend((255, 220, 62), (242, 188, 22), t_v * 0.62 + t_u * 0.18)
            col = blend(col, (255, 232, 86) if r > 0.5 else (238, 182, 20), abs(r - 0.5) * 0.34)
            col = blend(col, (255, 234, 96) if fine > 0.5 else (238, 182, 20), abs(fine - 0.5) * 0.14)
            put(x, y, col)

    # 阶段 3 呆毛垂直渐变 (0..32, 56..64)：顶(v=0) 青翠 → 底(v=7) 嫩黄
    for y in range(56, 64):
        for x in range(0, 32):
            u, v = x, y - 56
            r = hash2d(u // 2, v // 2, 154)
            t = v / 7.0
            if t < 0.45:
                col = blend((46, 192, 150), (74, 214, 172), r * 0.45)
            elif t < 0.72:
                col = blend((46, 192, 150), (254, 210, 42), (t - 0.45) / 0.27)
            else:
                col = blend((254, 210, 42), (244, 188, 24), r * 0.45)
            put(x, y, col)

    # 阶段 3 翅膀侧面渐变 (112..128, 48..64)：左(u=0,前-Z) 明黄 → 右(u=15,后+Z) 清新青翠羽尖
    for y in range(48, 64):
        for x in range(112, 128):
            u, v = x - 112, y - 48
            r = hash2d(u // 2, v // 2, 156)
            seam = 9.8 - (v / 15.0) * 1.4
            if u >= seam + 1.4:
                col = blend((42, 188, 148), (74, 216, 174) if r > 0.5 else (24, 156, 120), abs(r - 0.5) * 0.6)
            elif u >= seam - 0.8:
                t = (u - (seam - 0.8)) / 2.2
                col = blend((246, 208, 56), (42, 188, 148), t)
            else:
                col = blend((254, 208, 38), (255, 230, 84) if r > 0.5 else (238, 182, 20), abs(r - 0.5) * 0.5)
            if v <= 1:
                col = blend(col, (255, 244, 170), 0.16)
            elif v >= 14:
                col = blend(col, (168, 124, 22) if u < seam else (12, 96, 74), 0.22)
            put(x, y, col)

    # 阶段 3 翅膀顶/底面渐变 (64..96, 112..128)：上(v=0,前-Z) 明黄 → 下(v=15,后+Z) 青翠尖
    for y in range(112, 128):
        for x in range(64, 96):
            u, v = x - 64, y - 112
            r = hash2d(u // 2, v // 2, 157)
            if v >= 11:
                col = blend((42, 188, 148), (74, 216, 174) if r > 0.5 else (24, 156, 120), abs(r - 0.5) * 0.6)
            elif v >= 9:
                t = (v - 8.5) / 2.5
                col = blend((250, 210, 48), (42, 188, 148), t)
            else:
                col = blend((255, 216, 52), (255, 236, 98) if r > 0.5 else (240, 186, 22), abs(r - 0.5) * 0.45)
            put(x, y, col)

    # ── 7. 成年翡翠鸡（阶段 4）正脸、纯翡翠无眼侧脸、围领、鸡冠、胸腹、大翅与翎尾 ──
    fill_grain_tile(TILE_EMERALD_MAIN,  (24, 192, 140), (50, 222, 168), (14, 158, 114), 161,
                    grain_x=2, grain_y=3, grad_top=0.14, grad_bot=0.16)
    fill_grain_tile(TILE_EMERALD_LIT,   (50, 222, 170), (90, 244, 196), (26, 186, 138), 162,
                    grain_x=2, grain_y=3, grad_top=0.16, grad_bot=0.14)
    fill_grain_tile(TILE_EMERALD_SHADE, (16, 156, 114), (34, 188, 138), (8, 122, 88),   163,
                    grain_x=2, grain_y=3, grad_top=0.10, grad_bot=0.20)
    fill_grain_tile(TILE_EMERALD_TOP,   (40, 212, 158), (74, 236, 184), (22, 178, 130), 164,
                    grain_x=2, grain_y=2, grad_top=0.12, grad_bot=0.12)

    # 成年翡翠鸡正脸 (0..32, 64..88)：神采奕奕圆角亮眼 + 柔和浅薄荷颊羽（绝不画侧眼）
    for y in range(64, 88):
        for x in range(0, 32):
            u, v = x, y - 64
            r = hash2d(u // 2, v // 2, 165)
            fine = hash2d(u, v, 175)
            base = (28, 200, 148)
            forehead_d = math.hypot((u - 15.5) / 11.0, (v - 3.0) / 5.0)
            if forehead_d < 1.0:
                col = blend(base, (72, 234, 182), (1.0 - forehead_d) * 0.55)
            elif v >= 19:
                col = blend(base, (16, 164, 118), ((v - 18) / 6.0) * 0.50)
            else:
                col = base
            col = blend(col, (54, 226, 172) if r > 0.5 else (16, 170, 122), abs(r - 0.5) * 0.36)
            col = blend(col, (60, 230, 176) if fine > 0.5 else (14, 164, 118), abs(fine - 0.5) * 0.14)
            put(x, y, col)

    mint_core = (146, 248, 212)
    mint_soft = (92, 232, 186)
    # 成年翡翠鸡正脸圆角亮眼（只画在正脸！）
    for ex in (4, 22):
        ey = 64 + 6
        paint_rect(ex + 1, ey, 4, 6, eye_pupil)
        paint_rect(ex, ey + 1, 6, 4, eye_pupil)
        paint_rect(ex + 1, ey + 4, 4, 1, eye_iris)
        paint_rect(ex + 2, ey + 5, 2, 1, eye_iris)
        paint_rect(ex + 3, ey + 1, 2, 2, eye_shine)
        put(ex + 1, ey + 4, eye_glint)
    # 柔和浅薄荷颊羽（仅在正脸眼外下）
    for cx0 in (2, 25):
        cy0 = 64 + 13
        paint_rect(cx0, cy0, 5, 3, mint_soft)
        paint_rect(cx0 + 1, cy0, 3, 3, mint_core)
        paint_rect(cx0, cy0 + 1, 5, 1, mint_core)

    # 成年翡翠鸡侧脸 (32..60, 64..88)：彻底无眼睛、无侧腮红！干净柔润翡翠羽面
    for y in range(64, 88):
        for x in range(32, 60):
            u, v = x - 32, y - 64
            r = hash2d(u // 2, v // 2, 166)
            fine = hash2d(u, v, 176)
            t_v = v / 23.0
            t_u = u / 27.0
            col = blend((42, 214, 160), (16, 164, 118), t_v * 0.62 + t_u * 0.20)
            col = blend(col, (62, 230, 176) if r > 0.5 else (14, 158, 114), abs(r - 0.5) * 0.34)
            col = blend(col, (66, 232, 180) if fine > 0.5 else (12, 154, 110), abs(fine - 0.5) * 0.14)
            put(x, y, col)

    # 翡翠鸡冠 (0..32, 88..96)：顶(v=0) 亮孔雀青 → 底(v=7) 深松石青
    for y in range(88, 96):
        for x in range(0, 32):
            u, v = x, y - 88
            r = hash2d(u // 2, v // 2, 170)
            t = v / 7.0
            col = blend((28, 158, 128), (8, 96, 76), t)
            col = blend(col, (48, 182, 148) if r > 0.5 else (6, 76, 60), abs(r - 0.5) * 0.45)
            put(x, y, col)

    # 颈羽围领 (32..60, 88..96)：亮翡翠渐变到尖端清透薄荷光泽
    for y in range(88, 96):
        for x in range(32, 60):
            u, v = x - 32, y - 88
            r = hash2d(u // 2, v // 2, 171)
            t = v / 7.0
            col = blend((52, 224, 172), (118, 244, 204), t * 0.62)
            col = blend(col, (148, 250, 216) if r > 0.5 else (26, 188, 140), abs(r - 0.5) * 0.38)
            put(x, y, col)

    # 成年翡翠鸡柔羽浅薄荷胸腹 (64..96, 80..112)：柔和像素羽瓣质感（彻底消除刺眼亮白圆斑！）
    for y in range(80, 112):
        for x in range(64, 96):
            u, v = x - 64, y - 80
            bx, by = u // 2, v // 2
            scallop = 0.06 * math.sin((u + 0.5) * 0.85)
            d = math.hypot((u - 15.5) / 13.0, (v - 16.5) / 14.2) + scallop
            r = hash2d(bx, by, 167)
            fine = hash2d(u, v, 177)
            if d < 0.72:
                # 温润浅薄荷羽绒，配微妙胸羽叠纹
                col = blend((114, 236, 196), (144, 246, 212), r * 0.55)
                if (by % 3 == 2) and ((bx + by) % 2 == 0):
                    col = blend(col, (82, 220, 176), 0.25)
            elif d < 0.96:
                col = blend((70, 222, 174), (108, 234, 194), r * 0.50)
            else:
                col = blend((24, 192, 140), (14, 158, 114), r * 0.50)
            if v >= 26:
                col = blend(col, (14, 152, 110), ((v - 25) / 7.0) * 0.28)
            col = blend(col, (152, 248, 216) if fine > 0.5 else (18, 166, 122), abs(fine - 0.5) * 0.12)
            put(x, y, col)

    # 成年翡翠鸡大翅侧贴图 (96..128, 80..112)：
    # 左(u=0, 前-Z) 饱和碧翠肩羽 → 中段清翠飞羽 → 右(u=31, 后+Z) 斜向羽状深青尖 + 立体羽廓
    for y in range(80, 112):
        for x in range(96, 128):
            u, v = x - 96, y - 80
            r = hash2d(u // 2, v // 2, 168)
            seam = 20.5 - (v / 31.0) * 3.0
            if u >= seam + 1.8:
                col = blend((10, 108, 86), (22, 138, 110) if r > 0.5 else (6, 78, 62), abs(r - 0.5) * 0.6)
            elif u >= seam - 1.2:
                t = (u - (seam - 1.2)) / 3.0
                col = blend((22, 184, 134), (10, 108, 86), t)
            else:
                t_u = u / max(1.0, seam)
                col = blend((38, 210, 156), (20, 178, 130), t_u * 0.85)
                col = blend(col, (62, 228, 176) if r > 0.5 else (14, 152, 110), abs(r - 0.5) * 0.45)
            if v in (10, 21) and u >= 5:
                col = blend(col, (6, 72, 58), 0.28)
            if v <= 1:
                col = blend(col, (142, 246, 210), 0.22)
            elif v >= 30:
                col = blend(col, (5, 62, 48), 0.28)
            put(x, y, col)

    # 成年翡翠鸡翅顶面 (0..32, 96..128)：上(v=0,前-Z) 亮翡翠 → 下(v=31,后+Z) 深青尖
    for y in range(96, 128):
        for x in range(0, 32):
            u, v = x, y - 96
            r = hash2d(u // 2, v // 2, 169)
            if v >= 21:
                col = blend((10, 108, 86), (22, 138, 110) if r > 0.5 else (6, 78, 62), abs(r - 0.5) * 0.6)
            elif v >= 18:
                t = (v - 17.5) / 3.5
                col = blend((30, 198, 146), (10, 108, 86), t)
            else:
                col = blend((38, 210, 156), (64, 232, 178) if r > 0.5 else (18, 170, 124), abs(r - 0.5) * 0.45)
            put(x, y, col)

    # 成年翡翠鸡锦扇尾翎羽 (32..64, 96..128)：中轴亮翠羽茎 + 顶部孔雀青光泽 + 底部暗翡翠
    for y in range(96, 128):
        for x in range(32, 64):
            u, v = x - 32, y - 96
            r = hash2d(u // 2, v // 2, 172)
            t_v = v / 31.0
            col = blend((16, 138, 110), (8, 92, 74), t_v * 0.75)
            col = blend(col, (34, 168, 134) if r > 0.5 else (4, 68, 54), abs(r - 0.5) * 0.5)
            if 14 <= u <= 17 and v >= 3:
                col = blend(col, (56, 208, 164), 0.42)
            if v <= 5:
                col = blend(col, (48, 198, 156), (1.0 - v / 5.0) * 0.35)
            put(x, y, col)

    # 深青肉垂 (96..128, 112..128)
    fill_grain_tile(TILE_WATTLE, (12, 114, 92), (28, 146, 118), (6, 80, 64), 173,
                    grain_x=2, grain_y=2, grad_top=0.14, grad_bot=0.22)

    return W, H, pixels


def uv_rect(px_rect):
    scale = 16.0 / ATLAS_SIZE
    u0, v0, u1, v1 = [round(v * scale, 4) for v in px_rect]
    for c in (u0, v0, u1, v1):
        assert 0.0 <= c <= 16.0, f"UV out of range: {px_rect}"
    return [u0, v0, u1, v1]


def make_box(lo, hi, face_uvs, rotation=None):
    lo_r = [round(float(v), 4) for v in lo]
    hi_r = [round(float(v), 4) for v in hi]
    for c in lo_r + hi_r:
        assert 0.0 <= c <= 16.0, f"Model coordinate out of [0,16]: {lo_r} -> {hi_r}"
    for i in range(3):
        assert lo_r[i] <= hi_r[i], f"Inverted box bounds: {lo_r} -> {hi_r}"
    faces = {}
    for d, rect in face_uvs.items():
        if rect is None:
            continue
        faces[d] = {"texture": "#atlas", "uv": uv_rect(rect)}
    elem = {"from": lo_r, "to": hi_r, "faces": faces}
    if rotation is not None:
        origin, axis, angle = rotation
        assert angle in ALLOWED_ANGLES, f"Illegal rotation angle: {angle}"
        elem["rotation"] = {
            "origin": [round(float(v), 4) for v in origin],
            "axis": axis,
            "angle": angle,
        }
    return elem


def all_faces(rect):
    return {d: rect for d in ("north", "south", "east", "west", "up", "down")}


def sym_faces(side, top=None, bottom=None, front=None, back=None):
    t = top if top is not None else side
    b = bottom if bottom is not None else side
    return {
        "north": front if front is not None else side,
        "south": back if back is not None else side,
        "east": side,
        "west": side,
        "up": t,
        "down": b,
    }


def add_oct_slice(elements, cx, cz, y0, y1, rx, rz, inset, faces_x, faces_z=None, eps=0.02):
    """用两块互不共面的正交十字盒构建圆润八角方块层（无 Z-fighting）。"""
    fz = faces_z if faces_z is not None else faces_x
    elements.append(make_box(
        (cx - rx, y0, cz - (rz - inset)),
        (cx + rx, y1, cz + (rz - inset)),
        faces_x,
    ))
    elements.append(make_box(
        (cx - (rx - inset), y0 + eps, cz - rz),
        (cx + (rx - inset), y1 - eps, cz + rz),
        fz,
    ))


def add_three_toed_foot(elements, cx, cz, mirror_sign, width_scale=1.0):
    """构建精致三趾橙色小鸡爪（底面精确落在 y = 0.0）。"""
    w = 0.62 * width_scale
    # 脚掌基座
    elements.append(make_box(
        (cx - 0.72 * width_scale, 0.0, cz + 0.15),
        (cx + 0.72 * width_scale, 0.78, cz + 1.45),
        all_faces(TILE_FOOT_ORANGE),
    ))
    # 中趾（最长，向前探出）
    elements.append(make_box(
        (cx - w * 0.55, 0.0, cz - 0.85),
        (cx + w * 0.55, 0.62, cz + 0.35),
        all_faces(TILE_FOOT_ORANGE),
    ))
    # 内侧趾（微内斜 22.5°）
    inner_x = cx - mirror_sign * 0.68 * width_scale
    elements.append(make_box(
        (inner_x - w * 0.45, 0.02, cz - 0.62),
        (inner_x + w * 0.45, 0.58, cz + 0.42),
        all_faces(TILE_FOOT_ORANGE),
        rotation=((inner_x, 0.30, cz + 0.25), "y", mirror_sign * 22.5),
    ))
    # 外侧趾（微外展 -22.5°）
    outer_x = cx + mirror_sign * 0.68 * width_scale
    elements.append(make_box(
        (outer_x - w * 0.45, 0.02, cz - 0.62),
        (outer_x + w * 0.45, 0.58, cz + 0.42),
        all_faces(TILE_FOOT_ORANGE),
        rotation=((outer_x, 0.30, cz + 0.25), "y", -mirror_sign * 22.5),
    ))


# ════════════════════════════════════════════════════════════════
#  共享部件：手工编织鸟巢 + 细腻暖麦稻草（阶段 1 与阶段 2 复用）
# ════════════════════════════════════════════════════════════════
def add_nest_and_straw(elements, for_chick=False):
    cx, cz = 8.0, 8.0

    # 1. 底层平底托座（y = 0.0 .. 0.90，正八角黄金收口，精确贴合玩家头顶 y = 8.0）
    add_oct_slice(
        elements, cx, cz, 0.0, 0.90, rx=5.2, rz=5.2, inset=1.45,
        faces_x=all_faces(TILE_NEST_DEEP),
        faces_z=all_faces(TILE_NEST_DARK),
    )

    # 2. 第 2 层外扩圆碗底壁（y = 0.88 .. 1.92）
    add_oct_slice(
        elements, cx, cz, 0.88, 1.92, rx=6.25, rz=6.25, inset=1.75,
        faces_x=all_faces(TILE_NEST_DARK),
        faces_z=all_faces(TILE_NEST_MID),
    )
    for lo, hi, tile in [
        ((3.1, 0.95, 1.48), (8.2, 1.72, 2.15), TILE_NEST_MID),
        ((7.8, 1.12, 13.85), (12.9, 1.88, 14.52), TILE_NEST_MID),
        ((1.48, 0.98, 7.6), (2.15, 1.75, 12.7), TILE_NEST_LIGHT),
        ((13.85, 1.08, 3.3), (14.52, 1.84, 8.4), TILE_NEST_LIGHT),
    ]:
        elements.append(make_box(lo, hi, all_faces(tile)))

    # 3. 第 3 层编织中空碗壁（y = 1.90 .. 2.95，八段直枝 + 45° 斜切角编织木枝）
    wall_mid = [
        ((3.6, 1.90, 1.02), (8.5, 2.86, 2.25), None, TILE_NEST_MID),
        ((8.2, 2.02, 1.15), (12.6, 2.94, 2.30), None, TILE_NEST_LIGHT),
        ((3.4, 2.00, 13.70), (8.0, 2.92, 14.85), None, TILE_NEST_LIGHT),
        ((7.7, 1.90, 13.75), (12.5, 2.86, 14.98), None, TILE_NEST_MID),
        ((1.02, 1.90, 3.5), (2.25, 2.86, 8.4), None, TILE_NEST_DARK),
        ((1.15, 2.02, 8.1), (2.30, 2.94, 12.5), None, TILE_NEST_MID),
        ((13.70, 2.00, 3.4), (14.85, 2.92, 8.0), None, TILE_NEST_MID),
        ((13.75, 1.90, 7.7), (14.98, 2.86, 12.5), None, TILE_NEST_DARK),
        ((1.45, 1.94, 2.55), (4.55, 2.92, 3.55), ((3.0, 2.43, 3.05), "y", 45.0), TILE_NEST_DARK),
        ((11.45, 1.94, 2.55), (14.55, 2.92, 3.55), ((13.0, 2.43, 3.05), "y", -45.0), TILE_NEST_MID),
        ((1.45, 1.94, 12.45), (4.55, 2.92, 13.45), ((3.0, 2.43, 12.95), "y", -45.0), TILE_NEST_MID),
        ((11.45, 1.94, 12.45), (14.55, 2.92, 13.45), ((13.0, 2.43, 12.95), "y", 45.0), TILE_NEST_DARK),
    ]
    for lo, hi, rot, tile in wall_mid:
        elements.append(make_box(lo, hi, all_faces(tile), rotation=rot))

    # 4. 第 4 层外翻圆润巢沿（y = 2.90 .. 4.02，斜角枝条勾勒柔和圆环）
    wall_rim = [
        ((3.7, 2.92, 0.58), (7.9, 3.76, 1.88), None, TILE_NEST_LIGHT),
        ((7.6, 3.04, 0.68), (12.4, 3.88, 1.94), None, TILE_NEST_MID),
        ((3.6, 3.02, 14.06), (8.4, 3.86, 15.32), None, TILE_NEST_MID),
        ((8.1, 2.92, 14.12), (12.3, 3.76, 15.42), None, TILE_NEST_LIGHT),
        ((0.58, 2.92, 3.7), (1.88, 3.76, 7.9), None, TILE_NEST_MID),
        ((0.68, 3.04, 7.6), (1.94, 3.88, 12.4), None, TILE_NEST_LIGHT),
        ((14.06, 3.02, 3.6), (15.32, 3.86, 8.4), None, TILE_NEST_LIGHT),
        ((14.12, 2.92, 8.1), (15.42, 3.76, 12.3), None, TILE_NEST_MID),
        ((0.95, 2.96, 2.15), (4.65, 3.90, 3.25), ((2.80, 3.43, 2.70), "y", 45.0), TILE_NEST_LIGHT),
        ((11.35, 2.96, 2.15), (15.05, 3.90, 3.25), ((13.20, 3.43, 2.70), "y", -45.0), TILE_NEST_MID),
        ((0.95, 2.96, 12.75), (4.65, 3.90, 13.85), ((2.80, 3.43, 13.30), "y", -45.0), TILE_NEST_MID),
        ((11.35, 2.96, 12.75), (15.05, 3.90, 13.85), ((13.20, 3.43, 13.30), "y", 45.0), TILE_NEST_LIGHT),
        ((4.8, 3.55, 0.72), (9.8, 4.02, 1.38), ((7.3, 3.78, 1.05), "y", 22.5), TILE_NEST_MID),
        ((6.2, 3.55, 14.62), (11.2, 4.02, 15.28), ((8.7, 3.78, 14.95), "y", -22.5), TILE_NEST_LIGHT),
    ]
    for lo, hi, rot, tile in wall_rim:
        elements.append(make_box(lo, hi, all_faces(tile), rotation=rot))

    # 5. 巢内柔和暗草垫（拉出碗内纵深）
    add_oct_slice(
        elements, cx, cz, 1.92, 2.86, rx=5.7, rz=5.7, inset=1.55,
        faces_x=all_faces(TILE_NEST_INNER),
        faces_z=all_faces(TILE_STRAW_DARK),
    )

    # 6. 纤细轻盈的金麦稻草穗（阶段 2 略微外让给小鸡翅膀，绝不粘连打架）
    if for_chick:
        straw_sticks = [
            ((1.45, 2.75, 4.1), (2.15, 4.55, 4.95), ((1.80, 2.85, 4.5), "z", 22.5), TILE_STRAW),
            ((1.80, 2.80, 10.6), (2.45, 4.45, 11.45), ((2.12, 2.90, 11.0), "z", 45.0), TILE_STRAW_DARK),
            ((13.85, 2.75, 4.2), (14.55, 4.55, 5.05), ((14.20, 2.85, 4.6), "z", -22.5), TILE_STRAW),
            ((13.55, 2.80, 10.7), (14.20, 4.45, 11.55), ((13.88, 2.90, 11.1), "z", -45.0), TILE_STRAW_DARK),
            ((2.45, 2.85, 2.35), (3.25, 4.55, 3.15), ((2.85, 2.95, 2.75), "z", 22.5), TILE_STRAW_LIGHT),
            ((12.75, 2.85, 2.35), (13.55, 4.55, 3.15), ((13.15, 2.95, 2.75), "z", -22.5), TILE_STRAW_LIGHT),
            ((2.45, 2.85, 12.85), (3.25, 4.50, 13.65), ((2.85, 2.95, 13.25), "z", 22.5), TILE_STRAW_DARK),
            ((12.75, 2.85, 12.85), (13.55, 4.50, 13.65), ((13.15, 2.95, 13.25), "z", -22.5), TILE_STRAW_DARK),
            ((4.1, 2.85, 13.25), (5.0, 4.45, 13.95), ((4.55, 2.95, 13.6), "x", 22.5), TILE_STRAW),
            ((11.0, 2.85, 13.25), (11.9, 4.45, 13.95), ((11.45, 2.95, 13.6), "x", 22.5), TILE_STRAW),
            ((4.1, 2.85, 1.95), (5.0, 4.35, 2.65), ((4.55, 2.95, 2.3), "x", -22.5), TILE_STRAW),
            ((11.0, 2.85, 1.95), (11.9, 4.35, 2.65), ((11.45, 2.95, 2.3), "x", -22.5), TILE_STRAW),
            ((6.9, 2.90, 1.85), (9.1, 3.85, 2.50), ((8.0, 3.00, 2.18), "x", -22.5), TILE_STRAW_LIGHT),
        ]
    else:
        straw_sticks = [
            ((1.55, 2.70, 4.8), (2.25, 4.95, 5.70), ((1.90, 2.80, 5.25), "z", 22.5), TILE_STRAW),
            ((1.90, 2.75, 9.6), (2.58, 4.85, 10.45), ((2.24, 2.85, 10.0), "z", 45.0), TILE_STRAW_DARK),
            ((1.75, 2.80, 7.2), (2.40, 4.65, 8.15), ((2.08, 2.90, 7.68), "z", 22.5), TILE_STRAW_LIGHT),
            ((13.75, 2.70, 5.0), (14.45, 4.95, 5.90), ((14.10, 2.80, 5.45), "z", -22.5), TILE_STRAW),
            ((13.42, 2.75, 9.8), (14.10, 4.85, 10.65), ((13.76, 2.85, 10.2), "z", -45.0), TILE_STRAW_DARK),
            ((13.60, 2.80, 7.4), (14.25, 4.65, 8.35), ((13.92, 2.90, 7.88), "z", -22.5), TILE_STRAW_LIGHT),
            ((2.55, 2.85, 2.55), (3.35, 4.75, 3.35), ((2.95, 2.95, 2.95), "z", 22.5), TILE_STRAW),
            ((12.65, 2.85, 2.55), (13.45, 4.75, 3.35), ((13.05, 2.95, 2.95), "z", -22.5), TILE_STRAW),
            ((2.55, 2.85, 12.65), (3.35, 4.75, 13.45), ((2.95, 2.95, 13.05), "z", 22.5), TILE_STRAW_DARK),
            ((12.65, 2.85, 12.65), (13.45, 4.75, 13.45), ((13.05, 2.95, 13.05), "z", -22.5), TILE_STRAW_DARK),
            ((4.3, 2.80, 12.95), (5.25, 4.65, 13.70), ((4.78, 2.90, 13.32), "x", 22.5), TILE_STRAW),
            ((10.75, 2.80, 12.95), (11.70, 4.65, 13.70), ((11.22, 2.90, 13.32), "x", 22.5), TILE_STRAW),
            ((4.3, 2.80, 2.25), (5.25, 4.60, 3.00), ((4.78, 2.90, 2.62), "x", -22.5), TILE_STRAW),
            ((10.75, 2.80, 2.25), (11.70, 4.60, 3.00), ((11.22, 2.90, 2.62), "x", -22.5), TILE_STRAW),
            ((7.1, 2.85, 2.05), (8.9, 4.15, 2.75), ((8.0, 2.95, 2.40), "x", -45.0), TILE_STRAW_LIGHT),
        ]
    for lo, hi, rot, tile in straw_sticks:
        elements.append(make_box(lo, hi, all_faces(tile), rotation=rot))


# ════════════════════════════════════════════════════════════════
#  阶段 1：鸟巢与瓷润卵形奶油微斑蛋（y = 0.0 .. 10.4）
# ════════════════════════════════════════════════════════════════
def build_stage_0_egg_in_nest():
    elements = []
    add_nest_and_straw(elements, for_chick=False)

    # 中下层 up 面使用光影补偿 TILE_EGG_STEP_UP，彻底消除 3/4 视角刺眼的亮白横向层纹！
    egg_shade = sym_faces(TILE_EGG_SHADE, top=TILE_EGG_STEP_UP, bottom=TILE_EGG_SHADE)
    egg_speck_a = {
        "north": TILE_EGG_SPECKLE_A,
        "south": TILE_EGG_SPECKLE_B,
        "east": TILE_EGG_SPECKLE_B,
        "west": TILE_EGG_SPECKLE_A,
        "up": TILE_EGG_STEP_UP,
        "down": TILE_EGG_SHADE,
    }
    egg_speck_b = {
        "north": TILE_EGG_SPECKLE_B,
        "south": TILE_EGG_CLEAN,
        "east": TILE_EGG_CLEAN,
        "west": TILE_EGG_SPECKLE_B,
        "up": TILE_EGG_STEP_UP,
        "down": TILE_EGG_SHADE,
    }
    egg_clean = sym_faces(TILE_EGG_CLEAN, top=TILE_EGG_STEP_UP, bottom=TILE_EGG_SHADE)
    egg_upper = sym_faces(TILE_EGG_CLEAN, top=TILE_EGG_STEP_UP, bottom=TILE_EGG_SHADE)
    egg_crown = sym_faces(TILE_EGG_TOP, top=TILE_EGG_TOP, bottom=TILE_EGG_CLEAN)

    # 7 层优雅卵形曲线切片（正八角黄金比例 inset ≈ 0.285 * r，圆润饱满无阶梯纹）
    egg_layers = [
        (2.40, 3.65, 3.84, egg_shade, egg_shade),
        (3.65, 5.20, 4.16, egg_speck_a, egg_speck_b),
        (5.20, 6.55, 3.98, egg_speck_b, egg_speck_a),
        (6.55, 7.65, 3.52, egg_clean, egg_speck_b),
        (7.65, 8.60, 2.86, egg_clean, egg_clean),
        (8.60, 9.38, 2.08, egg_upper, egg_upper),
        (9.38, 10.00, 1.32, egg_crown, egg_crown),
    ]
    for y0, y1, r, fx, fz in egg_layers:
        add_oct_slice(elements, 8.0, 8.0, y0, y1, rx=r, rz=r, inset=round(r * 0.285, 3),
                      faces_x=fx, faces_z=fz)
    # 顶部柔和瓷润圆冠（精确至 y = 10.4）
    elements.append(make_box((7.30, 9.98, 7.30), (8.70, 10.40, 8.70), egg_crown))
    return elements


# ════════════════════════════════════════════════════════════════
#  小黄鸡本体（阶段 2 巢内 & 阶段 3 离巢青羽尖 共用，一体化倒角圆头萌系造型）
# ════════════════════════════════════════════════════════════════
def add_yellow_chick(elements, teal_tips=False):
    head_y0 = 6.05 if not teal_tips else 5.65
    head_y1 = 12.15 if not teal_tips else 12.05
    tuft_top = 14.4

    body_faces = {
        "north": TILE_CHICK_BELLY,
        "south": TILE_CHICK_BACK,
        "east": TILE_CHICK_YELLOW,
        "west": TILE_CHICK_YELLOW,
        "up": TILE_CHICK_TOP,
        "down": TILE_CHICK_GOLD,
    }
    belly_front_faces = {
        "north": TILE_CHICK_BELLY,
        "south": TILE_CHICK_YELLOW,
        "east": TILE_CHICK_YELLOW,
        "west": TILE_CHICK_YELLOW,
        "up": TILE_CHICK_YELLOW,
        "down": TILE_CHICK_GOLD,
    }

    if teal_tips:
        # ── 阶段 3 离巢：精致三趾橙色小爪（精确落底 y = 0.0）+ 圆滚胖团子身躯 ──
        add_three_toed_foot(elements, 5.25, 3.65, mirror_sign=-1.0, width_scale=0.95)
        add_three_toed_foot(elements, 10.75, 3.65, mirror_sign=1.0, width_scale=0.95)

        add_oct_slice(elements, 8.0, 8.0, 0.35, 1.35, rx=4.20, rz=4.15, inset=1.20,
                      faces_x=all_faces(TILE_CHICK_GOLD), faces_z=body_faces)
        add_oct_slice(elements, 8.0, 8.0, 1.35, 2.45, rx=4.72, rz=4.60, inset=1.35,
                      faces_x=all_faces(TILE_CHICK_YELLOW), faces_z=body_faces)
        add_oct_slice(elements, 8.0, 8.0, 2.45, 4.75, rx=4.92, rz=4.78, inset=1.40,
                      faces_x=all_faces(TILE_CHICK_YELLOW), faces_z=body_faces)
        add_oct_slice(elements, 8.0, 8.0, 4.75, 5.85, rx=4.42, rz=4.28, inset=1.25,
                      faces_x=all_faces(TILE_CHICK_YELLOW), faces_z=body_faces)
        # 圆润柔和前鼓奶黄小肚皮
        elements.append(make_box((5.15, 1.55, 2.95), (10.85, 4.85, 3.55), belly_front_faces))
        elements.append(make_box((5.95, 2.15, 2.68), (10.05, 4.30, 3.10), belly_front_faces))
    else:
        # ── 阶段 2 巢内坐姿：圆嘟嘟小身子暖暖嵌于麦草巢中 ──
        add_oct_slice(elements, 8.0, 8.0, 2.35, 5.15, rx=4.55, rz=4.45, inset=1.30,
                      faces_x=all_faces(TILE_CHICK_YELLOW), faces_z=body_faces)
        add_oct_slice(elements, 8.0, 8.0, 5.15, 6.25, rx=4.18, rz=4.08, inset=1.18,
                      faces_x=all_faces(TILE_CHICK_YELLOW), faces_z=body_faces)
        elements.append(make_box((5.30, 2.95, 3.35), (10.70, 5.75, 3.95), belly_front_faces))
        elements.append(make_box((6.05, 3.45, 3.10), (9.95, 5.25, 3.55), belly_front_faces))

    # ── 一体化八角倒角圆头（正脸平整清晰；侧脸彻底无眼、整面平滑无耳罩补丁！） ──
    head_z0 = 3.05 if teal_tips else 3.20
    head_z1 = 9.85 if teal_tips else 10.00
    head_core_y1 = head_y1 - 0.52

    head_front_back_faces = {
        "north": TILE_CHICK_FACE,       # 大圆亮眼 + 柔和桃粉腮红（仅正脸！）
        "south": TILE_CHICK_BACK,
        "west": TILE_CHICK_SIDE_WEST,   # 纯绒毛无眼！
        "east": TILE_CHICK_SIDE_EAST,   # 纯绒毛无眼！
        "up": TILE_CHICK_TOP,
        "down": TILE_CHICK_GOLD,
    }
    head_side_span_faces = {
        "north": TILE_CHICK_YELLOW,
        "south": TILE_CHICK_BACK,
        "west": TILE_CHICK_SIDE_WEST,   # 纯绒毛无眼！
        "east": TILE_CHICK_SIDE_EAST,   # 纯绒毛无眼！
        "up": TILE_CHICK_TOP,
        "down": TILE_CHICK_GOLD,
    }
    # 前后向核心主盒（保证正脸宽 7.70 平整清晰）
    elements.append(make_box(
        (4.15, head_y0, head_z0), (11.85, head_core_y1, head_z1),
        head_front_back_faces,
    ))
    # 左右向全高贯通倒角盒（与核心主盒几乎齐平，构成圆润无缝八角头，绝无“耳罩/侧贴片”感！）
    elements.append(make_box(
        (3.65, head_y0 + 0.02, head_z0 + 0.65), (12.35, head_core_y1 - 0.02, head_z1 - 0.65),
        head_side_span_faces,
    ))
    # 头顶八角平滑收顶（与下方正八角轮廓精准契合）
    head_cz = (head_z0 + head_z1) * 0.5
    add_oct_slice(
        elements, 8.0, head_cz, head_core_y1 - 0.02, head_y1 - 0.20,
        rx=3.92, rz=3.02, inset=0.65,
        faces_x=all_faces(TILE_CHICK_TOP),
        faces_z=all_faces(TILE_CHICK_TOP),
    )
    elements.append(make_box(
        (5.00, head_y1 - 0.22, head_z0 + 0.85),
        (11.00, head_y1, head_z1 - 0.85),
        all_faces(TILE_CHICK_TOP),
    ))

    # ── 立体圆润小鸡嘴（两阶微锥上喙 + 精致微缩下喙） ──
    beak_y = head_y0 + 1.32
    elements.append(make_box(
        (6.72, beak_y + 0.50, head_z0 - 0.80),
        (9.28, beak_y + 1.44, head_z0 + 0.12),
        all_faces(TILE_BEAK_UPPER),
    ))
    elements.append(make_box(
        (7.16, beak_y + 0.56, head_z0 - 1.34),
        (8.84, beak_y + 1.24, head_z0 - 0.72),
        all_faces(TILE_BEAK_UPPER),
    ))
    elements.append(make_box(
        (7.12, beak_y + 0.02, head_z0 - 0.86),
        (8.88, beak_y + 0.56, head_z0 + 0.12),
        all_faces(TILE_BEAK_LOWER),
    ))

    # ── 头顶清爽一体双呆毛（主呆毛优雅三阶微弯至 14.4，不分叉；副呆毛小巧微斜，阶段 3 带嫩绿芽尖） ──
    tuft_teal_faces = sym_faces(TILE_CHICK_TUFT_TEAL, top=TILE_TEAL_TIP, bottom=TILE_CHICK_YELLOW)
    # 主呆毛（右偏后，柔和单簇收尖微倾，精准顶至 14.4）
    elements.append(make_box((7.95, head_y1 - 0.12, 6.20), (9.18, head_y1 + 0.92, 7.42),
                             all_faces(TILE_CHICK_YELLOW)))
    elements.append(make_box((8.16, head_y1 + 0.86, 6.38), (9.22, head_y1 + 1.72, 7.44),
                             all_faces(TILE_CHICK_YELLOW)))
    elements.append(make_box((8.36, head_y1 + 1.66, 6.56), (9.18, tuft_top, 7.38),
                             all_faces(TILE_CHICK_TOP)))

    # 副呆毛（左偏前，俏皮微倾 22.5°，阶段 3 顶段萌出柔美青翠嫩芽尖）
    if teal_tips:
        elements.append(make_box(
            (6.75, head_y1 - 0.12, 5.10), (7.88, head_y1 + 0.80, 6.22),
            all_faces(TILE_CHICK_YELLOW),
            rotation=((7.32, head_y1, 5.66), "z", 22.5),
        ))
        elements.append(make_box(
            (6.58, head_y1 + 0.70, 5.08), (7.58, head_y1 + 1.54, 6.08),
            tuft_teal_faces,
            rotation=((7.08, head_y1 + 0.78, 5.58), "z", 22.5),
        ))
    else:
        elements.append(make_box(
            (6.75, head_y1 - 0.12, 5.10), (7.88, head_y1 + 0.84, 6.22),
            all_faces(TILE_CHICK_YELLOW),
            rotation=((7.32, head_y1, 5.66), "z", 22.5),
        ))
        elements.append(make_box(
            (6.60, head_y1 + 0.74, 5.12), (7.54, head_y1 + 1.48, 6.06),
            all_faces(TILE_CHICK_TOP),
            rotation=((7.08, head_y1 + 0.80, 5.59), "z", 22.5),
        ))

    # ── 两侧蓬松弧形小翅膀（圆润贴身 + 收尖羽梢；阶段 3 渐变青翠羽尖） ──
    wy = 0.25 if not teal_tips else -0.85
    chick_teal_wing_faces = {
        "west": TILE_CHICK_WING_TEAL_WEST,
        "east": TILE_CHICK_WING_TEAL_EAST,
        "north": TILE_CHICK_YELLOW,
        "south": TILE_TEAL_TIP,
        "up": TILE_CHICK_WING_TEAL_UP,
        "down": TILE_CHICK_WING_TEAL_DOWN,
    }
    for sign in (-1.0, 1.0):
        # 1) 圆润肩羽
        xa, xb = sorted((8.0 + sign * 3.95, 8.0 + sign * 5.20))
        elements.append(make_box(
            (xa, 4.15 + wy, 5.55), (xb, 5.55 + wy, 9.25),
            all_faces(TILE_CHICK_TOP if not teal_tips else TILE_CHICK_YELLOW),
            rotation=((8.0 + sign * 4.55, 4.85 + wy, 7.40), "x", -22.5),
        ))
        # 2) 中层主羽
        xc, xd = sorted((8.0 + sign * 4.55, 8.0 + sign * 5.95))
        elements.append(make_box(
            (xc, 3.35 + wy, 6.05), (xd, 4.75 + wy, 10.25),
            chick_teal_wing_faces if teal_tips else all_faces(TILE_CHICK_YELLOW),
            rotation=((8.0 + sign * 5.25, 4.05 + wy, 8.15), "x", -22.5),
        ))
        # 3) 外下修长收尖羽梢
        xe, xf = sorted((8.0 + sign * 4.88, 8.0 + sign * 6.14))
        if teal_tips:
            elements.append(make_box(
                (xe, 2.55 + wy, 6.65), (xf, 3.65 + wy, 10.85),
                chick_teal_wing_faces,
                rotation=((8.0 + sign * 5.52, 3.10 + wy, 8.75), "x", -22.5),
            ))
            xg, xh = sorted((8.0 + sign * 5.08, 8.0 + sign * 6.24))
            elements.append(make_box(
                (xg, 2.72 + wy, 9.85), (xh, 3.68 + wy, 11.40),
                all_faces(TILE_TEAL_TIP),
                rotation=((8.0 + sign * 5.65, 3.20 + wy, 10.62), "x", -22.5),
            ))
        else:
            elements.append(make_box(
                (xe, 2.95 + wy, 6.55), (xf, 3.92 + wy, 10.15),
                all_faces(TILE_CHICK_GOLD),
                rotation=((8.0 + sign * 5.50, 3.45 + wy, 8.35), "x", -22.5),
            ))

    # ── 俏皮蓬松小扇翘尾（基部圆润 + 中央主尾羽 + 两侧微张副羽） ──
    ty0 = 3.85 if not teal_tips else 2.25
    tz0 = 11.35 if not teal_tips else 11.55
    elements.append(make_box(
        (6.55, ty0, tz0 - 0.55), (9.45, ty0 + 2.15, tz0 + 1.05),
        all_faces(TILE_CHICK_GOLD),
        rotation=((8.0, ty0 + 1.05, tz0 + 0.25), "x", 22.5),
    ))
    for sign in (-1.0, 1.0):
        tx0, tx1 = sorted((8.0 + sign * 0.65, 8.0 + sign * 1.85))
        elements.append(make_box(
            (tx0, ty0 + 0.95, tz0 + 0.05), (tx1, ty0 + 3.15, tz0 + 1.25),
            all_faces(TILE_CHICK_YELLOW),
            rotation=((8.0 + sign * 1.15, ty0 + 1.10, tz0 + 0.65), "z", -sign * 22.5),
        ))
    if teal_tips:
        elements.append(make_box(
            (7.15, ty0 + 1.15, tz0 + 0.05), (8.85, ty0 + 3.85, tz0 + 1.45),
            all_faces(TILE_CHICK_YELLOW),
            rotation=((8.0, ty0 + 2.50, tz0 + 0.75), "x", 22.5),
        ))
        elements.append(make_box(
            (7.35, ty0 + 3.70, tz0 + 0.55), (8.65, ty0 + 5.10, tz0 + 1.85),
            tuft_teal_faces,
            rotation=((8.0, ty0 + 4.40, tz0 + 1.20), "x", 22.5),
        ))
    else:
        elements.append(make_box(
            (7.18, ty0 + 1.10, tz0 + 0.05), (8.82, ty0 + 3.95, tz0 + 1.45),
            all_faces(TILE_CHICK_YELLOW),
            rotation=((8.0, ty0 + 2.50, tz0 + 0.75), "x", 22.5),
        ))
        elements.append(make_box(
            (7.42, ty0 + 3.80, tz0 + 0.55), (8.58, ty0 + 4.55, tz0 + 1.65),
            all_faces(TILE_CHICK_TOP),
            rotation=((8.0, ty0 + 4.15, tz0 + 1.10), "x", 22.5),
        ))


def build_stage_1_chick_in_nest():
    elements = []
    add_nest_and_straw(elements, for_chick=True)
    add_yellow_chick(elements, teal_tips=False)
    return elements


def build_stage_2_sprouting_chick():
    elements = []
    add_yellow_chick(elements, teal_tips=True)
    return elements


# ════════════════════════════════════════════════════════════════
#  阶段 4：成年翡翠大鸡（y = 0.0 .. 15.6，仪态挺拔华丽）
# ════════════════════════════════════════════════════════════════
def build_stage_3_adult_emerald_chicken():
    elements = []

    # ── 1. 一对精致三趾橙色立爪（底部精确落在 y = 0.0） ──
    add_three_toed_foot(elements, 5.40, 3.65, mirror_sign=-1.0, width_scale=1.0)
    add_three_toed_foot(elements, 10.60, 3.65, mirror_sign=1.0, width_scale=1.0)

    # ── 2. 饱满圆润的翡翠鸡躯干（正八角黄金收边 + 柔羽浅薄荷胸腹） ──
    body_front_faces = {
        "north": TILE_HEN_BELLY,
        "south": TILE_EMERALD_MAIN,
        "east": TILE_EMERALD_MAIN,
        "west": TILE_EMERALD_MAIN,
        "up": TILE_EMERALD_TOP,
        "down": TILE_EMERALD_SHADE,
    }
    belly_arc_faces = {
        "north": TILE_HEN_BELLY,
        "south": TILE_EMERALD_MAIN,
        "east": TILE_EMERALD_MAIN,
        "west": TILE_EMERALD_MAIN,
        "up": TILE_EMERALD_MAIN,
        "down": TILE_EMERALD_SHADE,
    }
    add_oct_slice(elements, 8.0, 8.15, 0.32, 1.38, rx=4.75, rz=4.55, inset=1.35,
                  faces_x=all_faces(TILE_EMERALD_SHADE), faces_z=body_front_faces)
    add_oct_slice(elements, 8.0, 8.05, 1.38, 2.75, rx=5.38, rz=5.05, inset=1.50,
                  faces_x=all_faces(TILE_EMERALD_MAIN), faces_z=body_front_faces)
    add_oct_slice(elements, 8.0, 8.00, 2.75, 4.95, rx=5.55, rz=5.20, inset=1.55,
                  faces_x=all_faces(TILE_EMERALD_MAIN), faces_z=body_front_faces)
    add_oct_slice(elements, 8.0, 8.05, 4.95, 6.65, rx=4.75, rz=4.55, inset=1.35,
                  faces_x=all_faces(TILE_EMERALD_MAIN), faces_z=body_front_faces)
    add_oct_slice(elements, 8.0, 7.40, 6.65, 7.65, rx=3.85, rz=3.70, inset=1.08,
                  faces_x=all_faces(TILE_EMERALD_LIT), faces_z=all_faces(TILE_EMERALD_LIT))

    # 圆鼓柔顺的浅薄荷胸腹
    elements.append(make_box((5.15, 1.50, 2.42), (10.85, 5.15, 3.15), belly_arc_faces))
    elements.append(make_box((5.85, 2.15, 2.08), (10.15, 4.55, 2.58), belly_arc_faces))

    # ── 3. 华美蓬松的羽毛围领（错落叠层羽瓣环绕脖颈 + 胸前倒垂亮翠尖羽） ──
    collar_faces = sym_faces(TILE_HEN_COLLAR, top=TILE_EMERALD_LIT, bottom=TILE_EMERALD_MAIN)
    add_oct_slice(elements, 8.0, 6.50, 7.35, 8.35, rx=3.65, rz=2.95, inset=0.95,
                  faces_x=collar_faces, faces_z=collar_faces)
    add_oct_slice(elements, 8.0, 6.35, 8.15, 8.80, rx=3.15, rz=2.65, inset=0.80,
                  faces_x=all_faces(TILE_EMERALD_LIT), faces_z=all_faces(TILE_EMERALD_LIT))
    elements.append(make_box((6.95, 6.05, 2.75), (9.05, 7.85, 3.72), collar_faces))
    elements.append(make_box((7.35, 5.45, 2.88), (8.65, 6.18, 3.65), collar_faces))
    for sign in (-1.0, 1.0):
        cx0, cx1 = sorted((8.0 + sign * 1.15, 8.0 + sign * 2.55))
        elements.append(make_box((cx0, 6.50, 3.05), (cx1, 7.95, 4.10), collar_faces))
        sx0, sx1 = sorted((8.0 + sign * 2.55, 8.0 + sign * 3.75))
        elements.append(make_box((sx0, 6.90, 4.45), (sx1, 8.15, 7.45), collar_faces))
    elements.append(make_box((5.65, 7.15, 8.55), (10.35, 8.25, 9.55), collar_faces))

    # ── 4. 一体化八角倒角翡翠圆头（正脸大圆眼 + 浅薄荷颊斑；侧脸彻底无眼、整面光滑！） ──
    head_front_back_faces = {
        "north": TILE_HEN_FACE,         # 圆角亮眼 + 薄荷颊斑（仅正脸！）
        "south": TILE_EMERALD_MAIN,
        "west": TILE_HEN_SIDE_WEST,     # 纯翡翠羽毛无眼！
        "east": TILE_HEN_SIDE_EAST,     # 纯翡翠羽毛无眼！
        "up": TILE_EMERALD_TOP,
        "down": TILE_EMERALD_SHADE,
    }
    head_side_span_faces = {
        "north": TILE_EMERALD_MAIN,
        "south": TILE_EMERALD_MAIN,
        "west": TILE_HEN_SIDE_WEST,     # 纯翡翠羽毛无眼！
        "east": TILE_HEN_SIDE_EAST,     # 纯翡翠羽毛无眼！
        "up": TILE_EMERALD_TOP,
        "down": TILE_EMERALD_SHADE,
    }
    # 核心前后主盒
    elements.append(make_box((5.30, 8.60, 3.40), (10.70, 12.60, 8.70), head_front_back_faces))
    # 全高左右倒角贯通盒（消除侧脸耳罩感，呈顺滑圆润八角头）
    elements.append(make_box((4.88, 8.62, 3.98), (11.12, 12.58, 8.12), head_side_span_faces))
    # 头顶八角平滑收顶
    add_oct_slice(
        elements, 8.0, 6.05, 12.58, 12.90, rx=2.76, rz=2.30, inset=0.52,
        faces_x=all_faces(TILE_EMERALD_TOP),
        faces_z=all_faces(TILE_EMERALD_TOP),
    )
    elements.append(make_box((6.10, 12.88, 4.25), (9.90, 13.10, 7.85), all_faces(TILE_EMERALD_TOP)))

    # ── 5. 立体双层尖喙 + 水滴形深青肉垂（wattle） ──
    elements.append(make_box((6.95, 9.75, 2.40), (9.05, 10.62, 3.52), all_faces(TILE_BEAK_UPPER)))
    elements.append(make_box((7.32, 9.78, 1.82), (8.68, 10.44, 2.48), all_faces(TILE_BEAK_UPPER)))
    elements.append(make_box((7.20, 9.24, 2.34), (8.80, 9.78, 3.52), all_faces(TILE_BEAK_LOWER)))
    elements.append(make_box((7.28, 8.05, 2.62), (8.72, 9.28, 3.58), all_faces(TILE_WATTLE)))
    elements.append(make_box((7.56, 7.58, 2.78), (8.44, 8.12, 3.45), all_faces(TILE_TEAL_DEEP)))

    # ── 6. 飘逸利落的三阶翡翠鸡冠（前低后高主冠 + 轻盈微展侧羽瓣） ──
    comb_faces = sym_faces(TILE_HEN_COMB, top=TILE_TEAL_TIP, bottom=TILE_TEAL_DEEP)
    elements.append(make_box((7.30, 12.95, 3.70), (8.70, 14.05, 5.15), comb_faces))
    elements.append(make_box((7.22, 12.95, 5.08), (8.78, 14.85, 6.72), comb_faces))
    elements.append(make_box((7.28, 12.95, 6.62), (8.72, 15.60, 8.32), comb_faces))
    elements.append(make_box((7.48, 14.95, 8.15), (8.52, 15.52, 8.75), comb_faces))
    for sign in (-1.0, 1.0):
        kx0, kx1 = sorted((8.0 + sign * 0.65, 8.0 + sign * 1.30))
        elements.append(make_box(
            (kx0, 12.92, 5.35), (kx1, 14.48, 7.45),
            all_faces(TILE_TEAL_DARK),
            rotation=((8.0 + sign * 0.78, 13.05, 6.40), "z", -sign * 22.5),
        ))

    # ── 7. 优雅贴体的三层叠翠羽翼（前段碧翠肩羽 → 中段渐变飞羽 → 后端修长深青尖） ──
    wing_faces = {
        "west": TILE_HEN_WING_WEST,
        "east": TILE_HEN_WING_EAST,
        "north": TILE_EMERALD_LIT,
        "south": TILE_TEAL_DARK,
        "up": TILE_HEN_WING_UP,
        "down": TILE_HEN_WING_DOWN,
    }
    for sign in (-1.0, 1.0):
        xa, xb = sorted((8.0 + sign * 4.55, 8.0 + sign * 5.95))
        elements.append(make_box(
            (xa, 4.65, 5.15), (xb, 5.95, 10.65),
            wing_faces,
            rotation=((8.0 + sign * 5.25, 5.30, 7.90), "x", -22.5),
        ))
        xc, xd = sorted((8.0 + sign * 4.95, 8.0 + sign * 6.55))
        elements.append(make_box(
            (xc, 3.45, 5.55), (xd, 4.78, 11.75),
            wing_faces,
            rotation=((8.0 + sign * 5.75, 4.12, 8.65), "x", -22.5),
        ))
        xe, xf = sorted((8.0 + sign * 4.85, 8.0 + sign * 6.28))
        elements.append(make_box(
            (xe, 2.38, 6.25), (xf, 3.52, 11.45),
            wing_faces,
            rotation=((8.0 + sign * 5.55, 2.95, 8.85), "x", -22.5),
        ))
        xg, xh = sorted((8.0 + sign * 4.70, 8.0 + sign * 5.85))
        elements.append(make_box(
            (xg, 2.75, 10.65), (xh, 3.72, 12.25),
            all_faces(TILE_TEAL_DARK),
            rotation=((8.0 + sign * 5.25, 3.24, 11.45), "x", -22.5),
        ))

    # ── 8. 华丽展开的三羽锦扇尾（丰盈尾基紧密衔接 + 收尖孔雀翎羽） ──
    tail_faces = sym_faces(TILE_HEN_TAIL, top=TILE_TEAL_TIP, bottom=TILE_TEAL_DEEP)
    elements.append(make_box(
        (6.05, 2.95, 11.15), (9.95, 5.75, 13.20),
        all_faces(TILE_EMERALD_SHADE),
        rotation=((8.0, 4.35, 12.18), "x", 22.5),
    ))
    elements.append(make_box(
        (6.60, 4.20, 11.65), (9.40, 7.20, 13.50),
        all_faces(TILE_TEAL_DEEP),
        rotation=((8.0, 5.65, 12.58), "x", 22.5),
    ))
    # 中央挺拔主翎羽（两段共用同一旋转原点，居中收尖严丝合缝）
    center_tail_origin = (8.0, 6.00, 12.69)
    elements.append(make_box(
        (7.10, 5.05, 11.88), (8.90, 10.55, 13.50),
        tail_faces,
        rotation=(center_tail_origin, "x", 22.5),
    ))
    elements.append(make_box(
        (7.40, 10.35, 12.08), (8.60, 12.85, 13.30),
        tail_faces,
        rotation=(center_tail_origin, "x", 22.5),
    ))
    # 左右对称展开副翎羽（上下两段共用同一旋转原点与轴，笔直贯通优雅开屏 ±22.5°）
    for sign in (-1.0, 1.0):
        side_tail_origin = (8.0 + sign * 0.55, 4.25, 12.78)
        tx0, tx1 = sorted((8.0 + sign * 0.35, 8.0 + sign * 2.00))
        elements.append(make_box(
            (tx0, 3.85, 11.98), (tx1, 8.95, 13.58),
            tail_faces,
            rotation=(side_tail_origin, "z", -sign * 22.5),
        ))
        tt0, tt1 = sorted((8.0 + sign * 0.60, 8.0 + sign * 1.75))
        elements.append(make_box(
            (tt0, 8.75, 12.16), (tt1, 11.15, 13.40),
            tail_faces,
            rotation=(side_tail_origin, "z", -sign * 22.5),
        ))

    return elements


def build_stage_model(stage_index, elements, expected_top, head_scale):
    min_y = min(e["from"][1] for e in elements)
    max_y = max(e["to"][1] for e in elements)
    assert abs(min_y - 0.0) < 1e-4, f"Stage {stage_index} min_y must be 0.0, got {min_y}"
    assert abs(max_y - expected_top) < 1e-4, f"Stage {stage_index} max_y expected {expected_top}, got {max_y}"

    # 精确锚点推导：headLocalY(min_y) == -8.0/16.0
    head_ty = round(6.4 - head_scale * (min_y - 8.0), 4)
    gui_ty = round((8.0 - max_y * 0.5) * 0.88 - 0.35, 3)
    gui_scale = 0.86 if stage_index == 0 else (0.78 if stage_index < 3 else 0.74)

    return {
        "credit": f"成长小鸡 阶段 {stage_index + 1}：由 tools/generate_chick_growth_assets.py 生成",
        "ambientocclusion": False,
        "gui_light": "side",
        "textures": {
            "particle": "habitrain_skins:item/skins/hat/chick_growth",
            "atlas": "habitrain_skins:item/skins/hat/chick_growth",
        },
        "display": {
            "head": {"rotation": [0, 0, 0], "translation": [0, head_ty, 0], "scale": [head_scale] * 3},
            "gui": {"rotation": [18, 150, 0], "translation": [0, gui_ty, 0], "scale": [gui_scale] * 3},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, gui_ty, 0], "scale": [0.85] * 3},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2.0, 0], "scale": [0.45] * 3},
            "thirdperson_righthand": {"rotation": [0, 180, 0], "translation": [0, 2.5, 1.0], "scale": [0.5] * 3},
            "thirdperson_lefthand": {"rotation": [0, 180, 0], "translation": [0, 2.5, 1.0], "scale": [0.5] * 3},
            "firstperson_righthand": {"rotation": [0, 150, 0], "translation": [1.0, 2.5, 1.0], "scale": [0.55] * 3},
            "firstperson_lefthand": {"rotation": [0, -150, 0], "translation": [1.0, 2.5, 1.0], "scale": [0.55] * 3},
        },
        "elements": elements,
    }


def write_substrate_model():
    substrate = {
        "credit": "底物物品的 GUI 外观使用原版屏障图标，head 变换缩放为 0，避免默认无皮肤状态穿戴占位物；带 hat/chick_growth 组件时由四阶段皮肤模型接管。",
        "parent": "minecraft:item/generated",
        "textures": {
            "layer0": "minecraft:item/barrier",
        },
        "display": {
            "head": {
                "scale": [0, 0, 0],
            },
        },
    }
    SUBSTRATE_MODEL_PATH.parent.mkdir(parents=True, exist_ok=True)
    SUBSTRATE_MODEL_PATH.write_text(json.dumps(substrate, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def main():
    MODEL_DIR.mkdir(parents=True, exist_ok=True)
    TEXTURE_PATH.parent.mkdir(parents=True, exist_ok=True)

    builders = [
        build_stage_0_egg_in_nest,
        build_stage_1_chick_in_nest,
        build_stage_2_sprouting_chick,
        build_stage_3_adult_emerald_chicken,
    ]

    for idx, builder in enumerate(builders):
        elements = builder()
        head_scale = STAGE_HEAD_SCALES[idx]
        model = build_stage_model(idx, elements, STAGE_TOPS[idx], head_scale)
        out_path = MODEL_DIR / f"chick_growth_stage_{idx}.json"
        out_path.write_text(json.dumps(model, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        if idx == 0:
            (MODEL_DIR / "chick_growth.json").write_text(
                json.dumps(model, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
            )
        worn_top = round(HEAD_TOP + 0.625 * head_scale * STAGE_TOPS[idx], 4)
        print(
            f"Stage {idx + 1}: {len(elements)} elements, scale={head_scale}, "
            f"model y=0..{STAGE_TOPS[idx]}, head y={HEAD_TOP}..{worn_top}, "
            f"HEAD_TY={model['display']['head']['translation'][1]}"
        )

    write_substrate_model()
    w, h, pixels = build_texture()
    write_png(str(TEXTURE_PATH), w, h, pixels)
    print(f"Texture written: {TEXTURE_PATH} ({w}x{h})")


if __name__ == "__main__":
    main()
