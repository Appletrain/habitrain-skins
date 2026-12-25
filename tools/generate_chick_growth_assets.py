#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""程序化生成「成长小鸡」（hat/chick_growth）四阶段 3D 模型与 128×128 像素材质图集。

严格依据四张正交三视图设计，贴合玩家 8×8 头顶（y = 8.0）并呈渐进成长比例：
  * 阶段 1（stage_0，对局 < 100）：编织木枝鸟巢 + 金黄稻草 + 圆润奶油微斑蛋
  * 阶段 2（stage_1，对局 100–999）：同款鸟巢 + 破壳坐姿小黄鸡（双呆毛、亮眼腮红、橙喙、小翅与翘尾）
  * 阶段 3（stage_2，对局 1000–2000）：离巢成长小黄鸡（橙色小脚、矮呆毛/双翅尖/尾尖萌出青翠绿尖）
  * 阶段 4（stage_3，对局 > 2000）：成年翡翠大鸡（三阶深青鸡冠、肉垂、颈羽围领、浅薄荷肚皮、三层青尖叠翅与三羽扇尾）

仅依赖 Python 标准库（通过 generate_spring_hat_assets.write_png 写 PNG）。运行：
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
#  必须与 build.gradle verifySkinAssets ⑥ 的锚点校验保持一致。
# ════════════════════════════════════════════════════════════════
HEAD_TOP = 8.0
STAGE_HEAD_SCALES = [0.96, 0.96, 1.04, 1.08]
STAGE_TOPS = [10.4, 14.4, 14.4, 15.6]

ATLAS_SIZE = 128
ALLOWED_ANGLES = (-45.0, -22.5, 0.0, 22.5, 45.0)

# ════════════════════════════════════════════════════════════════
#  128×128 图集分区（像素坐标 [u0, v0, u1, v1]）
#  UV 方向铁律（Minecraft FaceInfo）：
#    west (-X): u0=-Z(前), u1=+Z(后)
#    east (+X): u0=+Z(后), u1=-Z(前)
#    up   (+Y): v0=-Z(前), v1=+Z(后)
#    down (-Y): v0=+Z(后), v1=-Z(前)
# ════════════════════════════════════════════════════════════════
TILE_NEST_LIGHT = (0, 0, 16, 16)
TILE_NEST_MID = (16, 0, 32, 16)
TILE_NEST_DARK = (0, 16, 16, 32)
TILE_NEST_DEEP = (16, 16, 32, 32)
TILE_STRAW = (32, 0, 48, 16)
TILE_STRAW_DARK = (32, 16, 48, 32)

TILE_EGG_CLEAN = (48, 0, 64, 16)
TILE_EGG_SPECKLE = (64, 0, 80, 16)
TILE_EGG_SHADE = (48, 16, 64, 32)
TILE_EGG_TOP = (64, 16, 80, 32)

TILE_TEAL_TIP = (96, 0, 112, 16)
TILE_TEAL_DARK = (112, 0, 128, 16)
TILE_TEAL_DEEP = (112, 16, 128, 32)

TILE_CHICK_FACE = (0, 32, 32, 56)          # 32×24 小黄鸡正脸
# 侧脸眼睛画在左侧 u = 0..4（靠近 u0）：west 直接用，east 水平翻转使眼角贴前缘 (-Z)
TILE_CHICK_SIDE_WEST = (32, 32, 56, 56)
TILE_CHICK_SIDE_EAST = (56, 32, 32, 56)

TILE_CHICK_YELLOW = (64, 32, 80, 48)
TILE_CHICK_GOLD = (80, 32, 96, 48)
TILE_CHICK_BELLY = (64, 48, 80, 64)
TILE_BEAK_UPPER = (80, 48, 96, 56)
TILE_BEAK_LOWER = (80, 56, 96, 64)
TILE_FOOT_ORANGE = (96, 48, 112, 64)
TILE_CHICK_TOP = (112, 32, 128, 48)
TILE_CHICK_BACK = (112, 48, 128, 64)

TILE_HEN_FACE = (0, 64, 32, 88)            # 32×24 成年翡翠鸡正脸
TILE_HEN_SIDE_WEST = (32, 64, 56, 88)      # 眼角在 u=0..4 (前 -Z)
TILE_HEN_SIDE_EAST = (56, 64, 32, 88)      # 水平翻转，眼角在 u1 (前 -Z)

TILE_EMERALD_MAIN = (64, 64, 80, 80)
TILE_EMERALD_LIT = (80, 64, 96, 80)
TILE_EMERALD_SHADE = (96, 64, 112, 80)
TILE_EMERALD_TOP = (112, 64, 128, 80)
TILE_HEN_BELLY = (64, 80, 96, 112)         # 32×32 浅薄荷绿肚皮胸口
# 翡翠大翅侧贴图：左(u0=前-Z) 70% 鲜翠绿，右(u1=后+Z) 30% 深青尖
TILE_HEN_WING_WEST = (96, 80, 128, 112)
TILE_HEN_WING_EAST = (128, 80, 96, 112)
# 翡翠大翅顶/底面：上(v0=前-Z) 70% 鲜翠绿，下(v1=后+Z) 30% 深青尖
TILE_HEN_WING_UP = (0, 96, 32, 128)
TILE_HEN_WING_DOWN = (0, 128, 32, 96)


def clamp_byte(v):
    return 0 if v < 0 else (255 if v > 255 else int(round(v)))


def blend(c1, c2, t):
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
    """生成 128×128 RGBA 像素风图集，贴合四张参考图柔和干净的方块像素质感。"""
    W = H = ATLAS_SIZE
    pixels = [(245, 215, 160, 255)] * (W * H)

    def put(x, y, rgb, a=255):
        if 0 <= x < W and 0 <= y < H:
            pixels[y * W + x] = (clamp_byte(rgb[0]), clamp_byte(rgb[1]), clamp_byte(rgb[2]), a)

    def fill_voxel_tile(rect, base, light, dark, seed, cell=4, horiz=False, edge_bevel=True):
        x0, y0, x1, y1 = rect
        for y in range(y0, y1):
            for x in range(x0, x1):
                u, v = x - x0, y - y0
                cx = u // (cell * 2 if horiz else cell)
                cy = v // cell
                r = hash2d(cx, cy, seed)
                if r > 0.70:
                    col = blend(base, light, (r - 0.70) / 0.30 * 0.65)
                elif r < 0.30:
                    col = blend(base, dark, (0.30 - r) / 0.30 * 0.65)
                else:
                    col = base
                if edge_bevel:
                    if v == 0:
                        col = blend(col, light, 0.14)
                    elif v == (y1 - y0) - 1:
                        col = blend(col, dark, 0.14)
                put(x, y, col)

    def paint_rect(x0, y0, w, h, rgb):
        for dy in range(h):
            for dx in range(w):
                put(x0 + dx, y0 + dy, rgb)

    # ── 1. 鸟巢木枝（4 档暖棕色调，块面干净立体） ──
    fill_voxel_tile(TILE_NEST_LIGHT, (182, 106, 50), (206, 126, 66), (156, 86, 36), 101, cell=2, horiz=True)
    fill_voxel_tile(TILE_NEST_MID,   (152, 82, 36),  (176, 102, 48), (126, 64, 24), 102, cell=2, horiz=True)
    fill_voxel_tile(TILE_NEST_DARK,  (124, 62, 24),  (148, 80, 34),  (98, 46, 16),  103, cell=2, horiz=True)
    fill_voxel_tile(TILE_NEST_DEEP,  (96, 46, 18),   (118, 60, 24),  (74, 34, 12),  104, cell=2, horiz=True)

    # ── 2. 金黄稻草 ──
    fill_voxel_tile(TILE_STRAW,      (250, 204, 68), (255, 228, 108), (222, 166, 36), 111, cell=2, horiz=True)
    fill_voxel_tile(TILE_STRAW_DARK, (228, 174, 46), (248, 202, 76),  (196, 138, 24), 112, cell=2, horiz=True)

    # ── 3. 奶油色蛋壳（柔和光滑奶油质感，无条纹感 + 图 1 淡棕像素斑点） ──
    fill_voxel_tile(TILE_EGG_CLEAN,   (243, 223, 188), (250, 236, 210), (233, 210, 172), 121, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_EGG_SPECKLE, (240, 218, 182), (248, 232, 202), (228, 202, 162), 122, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_EGG_SHADE,   (230, 204, 166), (240, 218, 182), (214, 186, 146), 123, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_EGG_TOP,     (248, 234, 206), (254, 244, 224), (238, 218, 184), 124, cell=4, edge_bevel=False)
    # 蛋壳下部像素斑点（精准还原图 1 的 3~4 枚淡褐方块斑）
    paint_rect(64 + 4, 4, 3, 3, (212, 182, 140))
    paint_rect(64 + 2, 7, 2, 2, (220, 192, 150))
    paint_rect(64 + 10, 7, 3, 3, (208, 176, 134))
    paint_rect(64 + 6, 11, 3, 2, (216, 186, 144))

    # ── 4. 青翠羽尖与深青色（阶段 3 羽尖 & 阶段 4 鸡冠/尾羽/肉垂） ──
    fill_voxel_tile(TILE_TEAL_TIP,  (46, 180, 142), (76, 208, 168), (28, 148, 114), 131, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_TEAL_DARK, (12, 114, 92),  (26, 140, 114), (6, 88, 70),    132, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_TEAL_DEEP, (8, 90, 72),    (18, 116, 94),  (4, 66, 52),    133, cell=4, edge_bevel=False)

    # ── 5. 小黄鸡明黄羽毛、奶黄肚皮、橙色喙与小脚 ──
    fill_voxel_tile(TILE_CHICK_YELLOW, (254, 204, 34), (255, 226, 76),  (238, 182, 20), 141, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_CHICK_GOLD,   (244, 188, 22), (255, 212, 50),  (222, 160, 14), 142, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_CHICK_TOP,    (255, 216, 56), (255, 234, 98),  (244, 194, 28), 143, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_CHICK_BACK,   (250, 198, 30), (255, 220, 62),  (234, 174, 18), 144, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_BEAK_UPPER,   (250, 128, 26), (255, 154, 52),  (226, 104, 16), 145, cell=2, edge_bevel=False)
    fill_voxel_tile(TILE_BEAK_LOWER,   (216, 86, 16),  (238, 108, 24),  (188, 68, 10),  146, cell=2, edge_bevel=False)
    fill_voxel_tile(TILE_FOOT_ORANGE,  (244, 122, 28), (255, 148, 52),  (212, 94, 16),  147, cell=2, edge_bevel=False)

    # 小黄鸡奶黄肚皮（64..80, 48..64）：大块柔和奶黄圆斑
    for y in range(48, 64):
        for x in range(64, 80):
            u, v = x - 64, y - 48
            cu, cv = (u // 2) * 2 + 1, (v // 2) * 2 + 1
            d = math.hypot(abs(cu - 8.0) / 6.6, abs(cv - 8.5) / 7.5)
            r = hash2d(u // 2, v // 2, 148)
            if d < 0.80:
                col = blend((255, 238, 154), (255, 246, 186), r * 0.65)
            elif d < 1.08:
                col = blend((255, 220, 92), (255, 234, 134), r * 0.6)
            else:
                col = blend((252, 200, 34), (238, 180, 20), r * 0.5)
            put(x, y, col)

    # ── 6. 小黄鸡正脸 (0..32, 32..56)：大眼萌脸 + 右上白高光 + 桃橙腮红 ──
    for y in range(32, 56):
        for x in range(0, 32):
            u, v = x, y - 32
            bx, by = u // 4, v // 4
            r = hash2d(bx, by, 151)
            if by <= 1 and 2 <= bx <= 5:
                col = blend((255, 224, 72), (255, 238, 114), r * 0.6)
            elif by >= 5:
                col = blend((246, 190, 24), (254, 206, 38), r * 0.5)
            else:
                col = blend((254, 206, 38), (255, 222, 68) if r > 0.5 else (244, 190, 24), abs(r - 0.5) * 0.65)
            put(x, y, col)

    eye_dark = (58, 30, 16)
    eye_mid = (76, 40, 22)
    eye_shine = (254, 248, 236)
    cheek_blush = (254, 146, 72)
    # 醒目大眼睛（6×6，居中靠下配大额头，与参考图 2/3 比例完全一致）
    for ex in (5, 21):
        paint_rect(ex, 32 + 9, 6, 6, eye_dark)
        paint_rect(ex, 32 + 13, 6, 2, eye_mid)
        paint_rect(ex + 3, 32 + 10, 2, 2, eye_shine)
    # 桃橙色腮红（位于眼外下角）
    paint_rect(2, 32 + 15, 5, 4, cheek_blush)
    paint_rect(25, 32 + 15, 5, 4, cheek_blush)

    # 小黄鸡侧脸 (32..56, 32..56)：眼角与腮红绘制在最左前缘 u = 0..4 (对应 west 面的 -Z 前缘)
    for y in range(32, 56):
        for x in range(32, 56):
            u, v = x - 32, y - 32
            bx, by = u // 4, v // 4
            r = hash2d(bx, by, 152)
            col = blend((252, 202, 34), (255, 220, 64) if r > 0.5 else (240, 184, 20), abs(r - 0.5) * 0.7)
            put(x, y, col)
    paint_rect(32 + 0, 32 + 9, 4, 6, eye_dark)
    paint_rect(32 + 1, 32 + 10, 2, 2, eye_shine)
    paint_rect(32 + 1, 32 + 15, 4, 4, cheek_blush)

    # ── 7. 成年翡翠鸡（阶段 4）正脸、侧脸、羽毛、薄荷肚皮与渐变羽翅 ──
    fill_voxel_tile(TILE_EMERALD_MAIN,  (24, 196, 142), (48, 224, 168), (14, 166, 118), 161, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_EMERALD_LIT,   (42, 218, 162), (76, 240, 186), (22, 186, 134), 162, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_EMERALD_SHADE, (16, 164, 118), (30, 192, 140), (10, 134, 96),  163, cell=4, edge_bevel=False)
    fill_voxel_tile(TILE_EMERALD_TOP,   (36, 210, 154), (64, 234, 178), (20, 178, 128), 164, cell=4, edge_bevel=False)

    # 成年翡翠鸡正脸 (0..32, 64..88)
    for y in range(64, 88):
        for x in range(0, 32):
            u, v = x, y - 64
            bx, by = u // 4, v // 4
            r = hash2d(bx, by, 165)
            col = blend((26, 200, 146), (52, 226, 170) if r > 0.5 else (16, 170, 122), abs(r - 0.5) * 0.65)
            put(x, y, col)
    mint_cheek = (128, 242, 200)
    for ex in (4, 22):
        paint_rect(ex, 64 + 7, 6, 6, eye_dark)
        paint_rect(ex, 64 + 11, 6, 2, eye_mid)
        paint_rect(ex + 3, 64 + 8, 2, 2, eye_shine)
    paint_rect(3, 64 + 13, 4, 4, mint_cheek)
    paint_rect(25, 64 + 13, 4, 4, mint_cheek)

    # 成年翡翠鸡侧脸 (32..56, 64..88)：眼角绘制在最左前缘 u = 0..4 (west 面 -Z 前缘)
    for y in range(64, 88):
        for x in range(32, 56):
            u, v = x - 32, y - 64
            bx, by = u // 4, v // 4
            r = hash2d(bx, by, 166)
            col = blend((24, 196, 142), (48, 220, 164) if r > 0.5 else (15, 166, 118), abs(r - 0.5) * 0.7)
            put(x, y, col)
    paint_rect(32 + 0, 64 + 7, 4, 6, eye_dark)
    paint_rect(32 + 1, 64 + 8, 2, 2, eye_shine)
    paint_rect(32 + 1, 64 + 13, 4, 4, mint_cheek)

    # 成年翡翠鸡浅薄荷绿肚皮 (64..96, 80..112)
    for y in range(80, 112):
        for x in range(64, 96):
            u, v = x - 64, y - 80
            bx, by = u // 4, v // 4
            cx, cy = bx * 4 + 2, by * 4 + 2
            d = math.hypot((cx - 16.0) / 11.5, (cy - 17.0) / 13.5)
            r = hash2d(bx, by, 167)
            if d < 0.74:
                col = blend((146, 246, 210), (178, 254, 226), r * 0.6)
            elif d < 1.04:
                col = blend((90, 232, 184), (126, 242, 200), r * 0.6)
            else:
                col = blend((24, 196, 142), (16, 166, 118), r * 0.55)
            put(x, y, col)

    # 成年翡翠鸡翅膀侧贴图 (96..128, 80..112)：
    # 左 (u=0..22, 对应 west -Z 前段) 鲜翠绿，右 (u=22..32, 对应 west +Z 后尖) 深青绿！
    for y in range(80, 112):
        for x in range(96, 128):
            u, v = x - 96, y - 80
            bx, by = u // 4, v // 4
            r = hash2d(bx, by, 168)
            if u >= 22:
                base = (10, 110, 88)
                col = blend(base, (22, 136, 110) if r > 0.5 else (6, 84, 66), abs(r - 0.5) * 0.7)
            elif u >= 20:
                col = (16, 146, 114)
            else:
                base = (30, 204, 150)
                col = blend(base, (56, 228, 174) if r > 0.5 else (18, 174, 126), abs(r - 0.5) * 0.65)
            if v <= 1:
                col = blend(col, (148, 248, 212), 0.14)
            elif v >= 30:
                col = blend(col, (6, 68, 54), 0.22)
            put(x, y, col)

    # 成年翡翠鸡翅顶面 (0..32, 96..128)：上 (v=0..22, 前 -Z) 鲜翠绿 -> 下 (v=22..32, 后 +Z) 深青尖
    for y in range(96, 128):
        for x in range(0, 32):
            u, v = x, y - 96
            bx, by = u // 4, v // 4
            r = hash2d(bx, by, 169)
            if v >= 22:
                base = (10, 110, 88)
                col = blend(base, (22, 136, 110) if r > 0.5 else (6, 84, 66), abs(r - 0.5) * 0.7)
            else:
                base = (36, 210, 154)
                col = blend(base, (62, 234, 178) if r > 0.5 else (20, 178, 128), abs(r - 0.5) * 0.65)
            put(x, y, col)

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


# ════════════════════════════════════════════════════════════════
#  共享部件：编织鸟巢 + 金黄稻草（阶段 1 与阶段 2 复用）
# ════════════════════════════════════════════════════════════════
def add_nest_and_straw(elements):
    cx, cz = 8.0, 8.0

    # 底层平底托座（y = 0.0 .. 0.95，精确贴合玩家头顶 y = 8.0）
    add_oct_slice(
        elements, cx, cz, 0.0, 0.95, rx=5.3, rz=5.3, inset=1.2,
        faces_x=all_faces(TILE_NEST_DEEP),
        faces_z=all_faces(TILE_NEST_DARK),
    )

    # 第 2 层编织木枝（y = 0.92 .. 1.98）
    add_oct_slice(
        elements, cx, cz, 0.92, 1.98, rx=6.2, rz=6.2, inset=1.4,
        faces_x=all_faces(TILE_NEST_DARK),
        faces_z=all_faces(TILE_NEST_MID),
    )
    for lo, hi, tile in [
        ((3.3, 1.00, 1.55), (7.6, 1.92, 2.30), TILE_NEST_MID),
        ((8.4, 1.00, 13.70), (12.7, 1.92, 14.45), TILE_NEST_MID),
        ((1.55, 1.00, 8.2), (2.30, 1.92, 12.5), TILE_NEST_LIGHT),
        ((13.70, 1.00, 3.5), (14.45, 1.92, 7.8), TILE_NEST_LIGHT),
    ]:
        elements.append(make_box(lo, hi, all_faces(tile)))

    # 第 3 层编织中空碗壁（y = 1.95 .. 3.05）
    for lo, hi, tile in [
        ((3.4, 1.95, 1.1), (8.2, 3.05, 2.45), TILE_NEST_MID),
        ((8.2, 1.95, 1.2), (12.6, 3.05, 2.45), TILE_NEST_LIGHT),
        ((3.4, 1.95, 13.55), (7.8, 3.05, 14.8), TILE_NEST_LIGHT),
        ((7.8, 1.95, 13.55), (12.6, 3.05, 14.9), TILE_NEST_MID),
        ((1.1, 1.95, 3.4), (2.45, 3.05, 8.2), TILE_NEST_DARK),
        ((1.2, 1.95, 8.2), (2.45, 3.05, 12.6), TILE_NEST_MID),
        ((13.55, 1.95, 3.4), (14.8, 3.05, 7.8), TILE_NEST_MID),
        ((13.55, 1.95, 7.8), (14.9, 3.05, 12.6), TILE_NEST_DARK),
        ((2.0, 1.98, 2.0), (3.8, 3.02, 3.8), TILE_NEST_DARK),
        ((12.2, 1.98, 2.0), (14.0, 3.02, 3.8), TILE_NEST_MID),
        ((2.0, 1.98, 12.2), (3.8, 3.02, 14.0), TILE_NEST_MID),
        ((12.2, 1.98, 12.2), (14.0, 3.02, 14.0), TILE_NEST_DARK),
    ]:
        elements.append(make_box(lo, hi, all_faces(tile)))

    # 第 4 层外翻巢沿（y = 3.02 .. 4.10，最外宽 15.2，饱满稳固）
    for lo, hi, tile in [
        ((3.5, 3.02, 0.55), (7.5, 4.02, 2.05), TILE_NEST_LIGHT),
        ((7.5, 3.05, 0.65), (12.5, 4.08, 2.05), TILE_NEST_MID),
        ((3.5, 3.05, 13.95), (8.5, 4.08, 15.35), TILE_NEST_MID),
        ((8.5, 3.02, 13.95), (12.5, 4.02, 15.45), TILE_NEST_LIGHT),
        ((0.55, 3.02, 3.5), (2.05, 4.02, 7.6), TILE_NEST_MID),
        ((0.65, 3.05, 7.6), (2.05, 4.08, 12.5), TILE_NEST_LIGHT),
        ((13.95, 3.05, 3.5), (15.35, 4.08, 8.4), TILE_NEST_LIGHT),
        ((13.95, 3.02, 8.4), (15.45, 4.02, 12.5), TILE_NEST_MID),
        ((1.5, 3.04, 1.5), (3.7, 4.12, 3.7), TILE_NEST_LIGHT),
        ((12.3, 3.04, 1.5), (14.5, 4.12, 3.7), TILE_NEST_MID),
        ((1.5, 3.04, 12.3), (3.7, 4.12, 14.5), TILE_NEST_MID),
        ((12.3, 3.04, 12.3), (14.5, 4.12, 14.5), TILE_NEST_LIGHT),
    ]:
        elements.append(make_box(lo, hi, all_faces(tile)))

    # 巢底厚实草垫
    elements.append(make_box((2.3, 1.95, 2.3), (13.7, 2.95, 13.7), all_faces(TILE_STRAW_DARK)))

    # 探出巢沿的饱满金黄稻草束（呼应图 1/2 左右斜翘与前侧斜铺的亮黄稻草）
    straw_sticks = [
        ((1.65, 2.6, 5.0), (2.65, 5.45, 6.2), ((2.15, 2.7, 5.6), "z", 22.5), TILE_STRAW),
        ((2.10, 2.6, 9.4), (3.05, 5.30, 10.6), ((2.55, 2.7, 10.0), "z", 45.0), TILE_STRAW_DARK),
        ((1.85, 2.7, 7.1), (2.75, 5.05, 8.5), ((2.30, 2.8, 7.8), "z", 22.5), TILE_STRAW),
        ((13.35, 2.6, 5.2), (14.35, 5.45, 6.4), ((13.85, 2.7, 5.8), "z", -22.5), TILE_STRAW),
        ((12.95, 2.6, 9.6), (13.90, 5.30, 10.8), ((13.45, 2.7, 10.2), "z", -45.0), TILE_STRAW_DARK),
        ((13.25, 2.7, 7.3), (14.15, 5.05, 8.7), ((13.70, 2.8, 8.0), "z", -22.5), TILE_STRAW),
        ((2.7, 2.8, 2.7), (3.8, 5.10, 3.8), ((3.25, 2.9, 3.25), "z", 22.5), TILE_STRAW),
        ((12.2, 2.8, 2.7), (13.3, 5.10, 3.8), ((12.75, 2.9, 3.25), "z", -22.5), TILE_STRAW),
        ((2.7, 2.8, 12.2), (3.8, 5.10, 13.3), ((3.25, 2.9, 12.75), "z", 22.5), TILE_STRAW_DARK),
        ((12.2, 2.8, 12.2), (13.3, 5.10, 13.3), ((12.75, 2.9, 12.75), "z", -22.5), TILE_STRAW_DARK),
        ((4.4, 2.7, 12.8), (5.8, 4.95, 13.7), ((5.1, 2.8, 13.25), "x", 22.5), TILE_STRAW),
        ((10.2, 2.7, 12.8), (11.6, 4.95, 13.7), ((10.9, 2.8, 13.25), "x", 22.5), TILE_STRAW),
        ((4.2, 2.7, 2.2), (5.7, 4.80, 3.1), ((4.95, 2.8, 2.65), "x", -22.5), TILE_STRAW),
        ((10.3, 2.7, 2.2), (11.8, 4.80, 3.1), ((11.05, 2.8, 2.65), "x", -22.5), TILE_STRAW),
        ((7.1, 2.8, 2.0), (8.9, 4.45, 2.9), ((8.0, 2.9, 2.45), "x", -45.0), TILE_STRAW_DARK),
    ]
    for lo, hi, rot, tile in straw_sticks:
        elements.append(make_box(lo, hi, all_faces(tile), rotation=rot))


# ════════════════════════════════════════════════════════════════
#  阶段 1（图 1）：鸟巢与饱满圆润奶油蛋（y = 0.0 .. 10.4）
# ════════════════════════════════════════════════════════════════
def build_stage_0_egg_in_nest():
    elements = []
    add_nest_and_straw(elements)

    egg_speckle = sym_faces(TILE_EGG_SPECKLE, top=TILE_EGG_TOP, bottom=TILE_EGG_SHADE)
    egg_clean = sym_faces(TILE_EGG_CLEAN, top=TILE_EGG_TOP, bottom=TILE_EGG_SHADE)
    egg_top = sym_faces(TILE_EGG_TOP, top=TILE_EGG_TOP, bottom=TILE_EGG_CLEAN)

    # 饱满卵形：直腹丰盈（y=2.2..6.6 保持宽厚蛋身），上部圆润收顶至 y = 10.4
    add_oct_slice(elements, 8.0, 8.0, 2.2, 6.2, rx=4.30, rz=4.30, inset=0.88, faces_x=egg_speckle)
    add_oct_slice(elements, 8.0, 8.0, 6.2, 7.6, rx=3.85, rz=3.85, inset=0.82, faces_x=egg_clean)
    add_oct_slice(elements, 8.0, 8.0, 7.6, 8.8, rx=3.05, rz=3.05, inset=0.72, faces_x=egg_clean)
    add_oct_slice(elements, 8.0, 8.0, 8.8, 9.7, rx=2.20, rz=2.20, inset=0.52, faces_x=egg_top)
    elements.append(make_box((6.75, 9.7, 6.75), (9.25, 10.4, 9.25), egg_top))
    return elements


# ════════════════════════════════════════════════════════════════
#  小黄鸡本体（阶段 2 巢内 & 阶段 3 离巢青羽尖 共用，大头萌系比例）
# ════════════════════════════════════════════════════════════════
def add_yellow_chick(elements, teal_tips=False):
    head_y0 = 6.2 if not teal_tips else 5.8
    head_y1 = 12.2 if not teal_tips else 12.1
    tuft_top = 14.4

    body_faces = {
        "north": TILE_CHICK_BELLY,
        "south": TILE_CHICK_BACK,
        "east": TILE_CHICK_YELLOW,
        "west": TILE_CHICK_YELLOW,
        "up": TILE_CHICK_TOP,
        "down": TILE_CHICK_GOLD,
    }

    if teal_tips:
        # 阶段 3 离巢：橙色小脚（底部精确 y = 0.0）+ 肥嘟嘟圆润坐姿小身子
        elements.append(make_box((4.25, 0.0, 2.55), (5.80, 1.00, 4.25), all_faces(TILE_FOOT_ORANGE)))
        elements.append(make_box((10.20, 0.0, 2.55), (11.75, 1.00, 4.25), all_faces(TILE_FOOT_ORANGE)))
        add_oct_slice(elements, 8.0, 8.0, 0.2, 1.4, rx=4.4, rz=4.4, inset=1.05,
                      faces_x=all_faces(TILE_CHICK_GOLD), faces_z=body_faces)
        add_oct_slice(elements, 8.0, 8.0, 1.4, 5.3, rx=4.9, rz=4.8, inset=1.20,
                      faces_x=all_faces(TILE_CHICK_YELLOW), faces_z=body_faces)
        # 向前微微圆鼓的浅奶黄肚皮（还原图 3 侧视圆鼓胸腹）
        elements.append(make_box((4.95, 1.4, 2.85), (11.05, 5.1, 3.55), body_faces))
        add_oct_slice(elements, 8.0, 8.0, 5.3, 6.1, rx=4.4, rz=4.3, inset=0.95,
                      faces_x=all_faces(TILE_CHICK_YELLOW), faces_z=body_faces)
    else:
        # 阶段 2 巢内坐姿：身子暖暖嵌在鸟巢稻草中
        add_oct_slice(elements, 8.0, 8.0, 2.2, 6.5, rx=4.5, rz=4.4, inset=1.05,
                      faces_x=all_faces(TILE_CHICK_YELLOW), faces_z=body_faces)
        elements.append(make_box((5.1, 2.8, 3.45), (10.9, 6.2, 4.10), body_faces))

    # ── 可爱大方头（宽 8.8、深 7.2、高 6.0，大眼与腮红紧贴前侧两面！） ──
    head_x0, head_x1 = 3.6, 12.4
    head_z0 = 2.95 if teal_tips else 3.15
    head_z1 = 10.05 if teal_tips else 10.25
    head_faces = {
        "north": TILE_CHICK_FACE,
        "south": TILE_CHICK_BACK,
        "west": TILE_CHICK_SIDE_WEST,
        "east": TILE_CHICK_SIDE_EAST,
        "up": TILE_CHICK_TOP,
        "down": TILE_CHICK_GOLD,
    }
    elements.append(make_box((head_x0, head_y0, head_z0), (head_x1, head_y1 - 0.35, head_z1), head_faces))
    elements.append(make_box(
        (head_x0 + 0.50, head_y1 - 0.35, head_z0 + 0.40),
        (head_x1 - 0.50, head_y1, head_z1 - 0.40),
        all_faces(TILE_CHICK_TOP),
    ))

    # ── 双层立体橙色小嘴 ──
    beak_y = head_y0 + 1.45
    elements.append(make_box((6.60, beak_y + 0.62, head_z0 - 1.40), (9.40, beak_y + 1.62, head_z0 + 0.1),
                             all_faces(TILE_BEAK_UPPER)))
    elements.append(make_box((6.90, beak_y, head_z0 - 1.00), (9.10, beak_y + 0.66, head_z0 + 0.1),
                             all_faces(TILE_BEAK_LOWER)))

    # ── 头顶双呆毛（高呆毛在 +X/略后，矮呆毛在 -X/略前，完美吻合正/侧/背三视图！） ──
    elements.append(make_box((7.95, head_y1 - 0.1, 6.45), (9.45, tuft_top, 7.95), all_faces(TILE_CHICK_YELLOW)))
    if teal_tips:
        elements.append(make_box((6.55, head_y1 - 0.1, 5.25), (8.05, 13.05, 6.75), all_faces(TILE_CHICK_YELLOW)))
        elements.append(make_box((6.55, 13.05, 5.25), (8.05, 13.70, 6.75), all_faces(TILE_TEAL_TIP)))
    else:
        elements.append(make_box((6.55, head_y1 - 0.1, 5.25), (8.05, 13.65, 6.75), all_faces(TILE_CHICK_YELLOW)))

    # ── 两侧软萌阶梯小翅膀（规整微上扬 -22.5°，阶段 3 外下翅尖带醒目青绿方块尖！） ──
    wy = 0.0 if not teal_tips else -0.95
    for sign in (-1.0, 1.0):
        x_in = 8.0 + sign * 4.10
        x_mid = 8.0 + sign * 5.55
        x_out = 8.0 + sign * 6.35
        xa, xb = sorted((x_in, x_mid))
        xc, xd = sorted((x_mid - sign * 0.55, x_out))
        # 上层宽翅体
        elements.append(make_box(
            (xa, 4.15 + wy, 5.55), (xb, 5.85 + wy, 10.15),
            all_faces(TILE_CHICK_YELLOW),
            rotation=((8.0 + sign * 4.8, 5.0 + wy, 7.85), "x", -22.5),
        ))
        # 外侧中层羽毛
        elements.append(make_box(
            (xc, 3.55 + wy, 6.20), (xd, 5.05 + wy, 10.65),
            all_faces(TILE_CHICK_YELLOW),
            rotation=((8.0 + sign * 5.6, 4.3 + wy, 8.45), "x", -22.5),
        ))
        if teal_tips:
            # 下缘前段明黄 + 后端单一连贯青绿翅尖（兼顾正/侧/背三视图，避免侧视出现两处孤立青斑）
            elements.append(make_box(
                (xc, 2.55 + wy, 6.25), (xd, 3.65 + wy, 9.05),
                all_faces(TILE_CHICK_GOLD),
                rotation=((8.0 + sign * 5.6, 3.1 + wy, 7.80), "x", -22.5),
            ))
            # 外延微宽 0.25，确保正视图双翅外下角与侧/背视图后下尖呈现同一块鲜明青绿羽尖
            tip_x0, tip_x1 = sorted((x_mid - sign * 0.45, x_out + sign * 0.28))
            elements.append(make_box(
                (tip_x0, 2.35 + wy, 9.00), (tip_x1, 3.70 + wy, 11.15),
                all_faces(TILE_TEAL_TIP),
                rotation=((8.0 + sign * 5.7, 3.0 + wy, 10.00), "x", -22.5),
            ))
        else:
            elements.append(make_box(
                (xc, 2.80 + wy, 6.50), (xd, 3.85 + wy, 10.80),
                all_faces(TILE_CHICK_GOLD),
                rotation=((8.0 + sign * 5.6, 3.3 + wy, 8.65), "x", -22.5),
            ))

    # ── 尾部俏皮上翘小尾巴（阶段 3 顶端萌出青绿尖！） ──
    ty0 = 3.7 if not teal_tips else 2.2
    tz0 = 11.4 if not teal_tips else 11.6
    elements.append(make_box(
        (6.40, ty0, tz0 - 0.35), (9.60, ty0 + 2.45, tz0 + 1.25),
        all_faces(TILE_CHICK_GOLD),
        rotation=((8.0, ty0 + 1.2, tz0 + 0.5), "x", 22.5),
    ))
    if teal_tips:
        elements.append(make_box(
            (7.05, ty0 + 1.1, tz0 + 0.1), (8.95, ty0 + 4.35, tz0 + 1.65),
            all_faces(TILE_CHICK_YELLOW),
            rotation=((8.0, ty0 + 2.7, tz0 + 0.85), "x", 22.5),
        ))
        elements.append(make_box(
            (7.05, ty0 + 4.30, tz0 + 0.70), (8.95, ty0 + 5.40, tz0 + 2.25),
            all_faces(TILE_TEAL_TIP),
            rotation=((8.0, ty0 + 4.85, tz0 + 1.50), "x", 22.5),
        ))
    else:
        elements.append(make_box(
            (7.05, ty0 + 1.0, tz0 + 0.1), (8.95, ty0 + 4.55, tz0 + 1.65),
            all_faces(TILE_CHICK_YELLOW),
            rotation=((8.0, ty0 + 2.7, tz0 + 0.85), "x", 22.5),
        ))


def build_stage_1_chick_in_nest():
    elements = []
    add_nest_and_straw(elements)
    add_yellow_chick(elements, teal_tips=False)
    return elements


def build_stage_2_sprouting_chick():
    elements = []
    add_yellow_chick(elements, teal_tips=True)
    return elements


# ════════════════════════════════════════════════════════════════
#  阶段 4（图 4）：成年翡翠大鸡（y = 0.0 .. 15.6）
# ════════════════════════════════════════════════════════════════
def build_stage_3_adult_emerald_chicken():
    elements = []

    # ── 1. 一对橙色小脚（底部精确落在 y = 0.0） ──
    elements.append(make_box((4.60, 0.0, 2.75), (6.00, 0.92, 4.30), all_faces(TILE_FOOT_ORANGE)))
    elements.append(make_box((10.00, 0.0, 2.75), (11.40, 0.92, 4.30), all_faces(TILE_FOOT_ORANGE)))

    # ── 2. 饱满圆润的翡翠鸡身体（多层柔和八角 + 浅薄荷圆润大胸腹） ──
    body_front_faces = {
        "north": TILE_HEN_BELLY,
        "south": TILE_EMERALD_MAIN,
        "east": TILE_EMERALD_MAIN,
        "west": TILE_EMERALD_MAIN,
        "up": TILE_EMERALD_TOP,
        "down": TILE_EMERALD_SHADE,
    }
    add_oct_slice(elements, 8.0, 8.1, 0.2, 1.35, rx=4.95, rz=4.75, inset=1.35,
                  faces_x=all_faces(TILE_EMERALD_SHADE), faces_z=body_front_faces)
    add_oct_slice(elements, 8.0, 8.0, 1.35, 5.05, rx=5.70, rz=5.25, inset=1.50,
                  faces_x=all_faces(TILE_EMERALD_MAIN), faces_z=body_front_faces)
    # 柔和圆鼓的浅薄荷胸口
    elements.append(make_box((5.10, 1.45, 2.35), (10.90, 5.20, 3.15), body_front_faces))
    elements.append(make_box((5.80, 2.15, 2.00), (10.20, 4.55, 2.50), body_front_faces))
    add_oct_slice(elements, 8.0, 8.1, 5.05, 6.90, rx=4.85, rz=4.65, inset=1.25,
                  faces_x=all_faces(TILE_EMERALD_MAIN), faces_z=body_front_faces)
    add_oct_slice(elements, 8.0, 7.4, 6.90, 7.80, rx=3.95, rz=3.80, inset=1.00,
                  faces_x=all_faces(TILE_EMERALD_LIT), faces_z=all_faces(TILE_EMERALD_LIT))

    # ── 3. 蓬松阶梯颈羽围领（正前垂领 + 两侧/后颈围羽，还原图 4） ──
    for lo, hi, tile in [
        ((4.40, 7.25, 4.05), (11.60, 8.20, 8.95), TILE_EMERALD_LIT),
        ((5.00, 7.95, 3.65), (11.00, 8.70, 9.25), TILE_EMERALD_LIT),
        ((6.70, 6.15, 2.65), (9.30, 7.95, 3.75), TILE_EMERALD_LIT),
        ((5.30, 6.75, 3.15), (6.80, 8.15, 4.25), TILE_EMERALD_MAIN),
        ((9.20, 6.75, 3.15), (10.70, 8.15, 4.25), TILE_EMERALD_MAIN),
        ((4.25, 7.05, 5.15), (5.35, 8.35, 7.65), TILE_EMERALD_LIT),
        ((10.65, 7.05, 5.15), (11.75, 8.35, 7.65), TILE_EMERALD_LIT),
    ]:
        elements.append(make_box(lo, hi, all_faces(tile)))

    # ── 4. 昂首翡翠头（眼角紧贴前缘，侧面与正面均清晰利落） ──
    head_faces = {
        "north": TILE_HEN_FACE,
        "south": TILE_EMERALD_MAIN,
        "west": TILE_HEN_SIDE_WEST,
        "east": TILE_HEN_SIDE_EAST,
        "up": TILE_EMERALD_TOP,
        "down": TILE_EMERALD_SHADE,
    }
    elements.append(make_box((5.05, 8.55, 3.35), (10.95, 12.75, 8.75), head_faces))
    elements.append(make_box((5.45, 12.70, 3.75), (10.55, 13.05, 8.35), all_faces(TILE_EMERALD_TOP)))

    # ── 5. 橙色双层鸡喙 + 深青肉垂（wattle） ──
    elements.append(make_box((6.90, 9.75, 1.95), (9.10, 10.68, 3.45), all_faces(TILE_BEAK_UPPER)))
    elements.append(make_box((7.12, 9.20, 2.30), (8.88, 9.78, 3.45), all_faces(TILE_BEAK_LOWER)))
    elements.append(make_box((7.18, 7.90, 2.50), (8.82, 9.25, 3.55), all_faces(TILE_TEAL_DARK)))
    elements.append(make_box((7.42, 7.58, 2.65), (8.58, 8.00, 3.45), all_faces(TILE_TEAL_DEEP)))

    # ── 6. 三阶深青绿鸡冠（侧视前低后高三阶 + 正/背视三瓣对称冠峰） ──
    elements.append(make_box((7.05, 12.95, 3.75), (8.95, 14.05, 5.25), all_faces(TILE_TEAL_DARK)))
    elements.append(make_box((7.05, 12.95, 5.20), (8.95, 14.85, 6.75), all_faces(TILE_TEAL_DARK)))
    elements.append(make_box((7.05, 12.95, 6.70), (8.95, 15.60, 8.35), all_faces(TILE_TEAL_DARK)))
    elements.append(make_box((5.90, 12.95, 5.15), (7.08, 14.70, 7.80), all_faces(TILE_TEAL_DEEP)))
    elements.append(make_box((8.92, 12.95, 5.15), (10.10, 14.70, 7.80), all_faces(TILE_TEAL_DEEP)))

    # ── 7. 三层叠翠大翅膀（向尾羽微扬 -22.5°，前段鲜翠绿 + 后尖深青绿，紧贴身侧！） ──
    wing_faces = {
        "west": TILE_HEN_WING_WEST,
        "east": TILE_HEN_WING_EAST,
        "north": TILE_EMERALD_LIT,
        "south": TILE_TEAL_DARK,
        "up": TILE_HEN_WING_UP,
        "down": TILE_HEN_WING_DOWN,
    }
    for sign in (-1.0, 1.0):
        # 三层平行后扬羽层（紧凑贴体，从上到下呈图 4 柔和弧度外包）
        tiers = [
            (4.85, 6.45, 4.55, 6.05, 5.05, 11.45),  # 上层主羽
            (5.10, 6.90, 3.35, 4.75, 5.50, 11.95),  # 中层宽羽
            (4.95, 6.65, 2.25, 3.50, 6.10, 11.55),  # 下层飞羽（略后收上提，轮廓更利落）
        ]
        for x_i, x_o, y0, y1, z0, z1 in tiers:
            xa, xb = sorted((8.0 + sign * x_i, 8.0 + sign * x_o))
            cx, cy, cz = (xa + xb) * 0.5, (y0 + y1) * 0.5, (z0 + z1) * 0.5
            elements.append(make_box(
                (xa, y0, z0), (xb, y1, z1),
                wing_faces,
                rotation=((cx, cy, cz), "x", -22.5),
            ))

    # ── 8. 三羽展开深青绿大扇尾（中羽挺拔后仰 + 两侧羽对称展开，还原图 4 侧/背双视图） ──
    elements.append(make_box(
        (7.00, 4.40, 11.45), (9.00, 12.40, 13.55),
        all_faces(TILE_TEAL_DARK),
        rotation=((8.0, 5.4, 12.5), "x", 22.5),
    ))
    elements.append(make_box(
        (7.25, 5.30, 10.45), (8.75, 10.50, 11.95),
        all_faces(TILE_TEAL_DEEP),
        rotation=((8.0, 6.0, 11.2), "x", 22.5),
    ))
    elements.append(make_box(
        (5.70, 3.45, 12.05), (7.60, 10.45, 14.15),
        all_faces(TILE_TEAL_DEEP),
        rotation=((7.35, 3.8, 13.1), "z", 22.5),
    ))
    elements.append(make_box(
        (8.40, 3.45, 12.05), (10.30, 10.45, 14.15),
        all_faces(TILE_TEAL_DEEP),
        rotation=((8.65, 3.8, 13.1), "z", -22.5),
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
