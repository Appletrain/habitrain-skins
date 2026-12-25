#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""程序化生成「新人牌」（hat/newbie_sign）3D 模型与 128×128 像素材质图集。

视觉构成：
  * 头部安装座（y = 8.0..9.1）：贴合头顶的防滑橡胶薄垫 + 银色拉丝钢底座 + 双法兰管座；
  * 银色钢管支架与外框（y = 8.75..22.0）：双立柱、45° 加强斜撑、四边八角圆柱感银色钢管、
    四角弯头管件与木板金属卡扣；管件接缝与下端带细腻自然的氧化铁锈渍；
  * 白色三拼木板（y = 12.18..20.68）：三块略有错落厚度的涂白木板 + 暗缝内衬，
    保留独立横向木纹、边角轻微掉漆露木、小钉头与靠近卡扣的微弱锈印；
  * 双面黑字「实习」：在 96×68 高清木板贴图区绘制粗黑手刷体「实」「习」，
    叠加微弱木纹透墨质感，牌子正反两面均正向可读；
  * 边缘绿色植物缠绕：沿左侧立管由下向上贴管螺旋缠绕至左上弯头与上横管左段，
    配带叶脉与日照亮尖的剪影立体绿叶；右下弯头点缀一簇小芽叶，克制留白、绝不遮挡字迹。

仅依赖 Python 标准库（zlib/struct 写 PNG）。运行：
    python3 tools/generate_newbie_sign_assets.py
"""

import json
import math
import random
from pathlib import Path
from generate_spring_hat_assets import write_png

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/habitrain_skins"
MODEL_PATH = ASSETS / "models/item/skins/hat/newbie_sign.json"
TEXTURE_PATH = ASSETS / "textures/item/skins/hat/newbie_sign.png"

# ════════════════════════════════════════════════════════════════
#  坐标与头顶落点常量（1 单位 = 1/16 格，Y 轴朝上，原点在头部枢轴/脖子）
#  必须与 build.gradle verifySkinAssets ⑥ 的锚点校验保持一致。
# ════════════════════════════════════════════════════════════════
HEAD_TOP = BASE_BOTTOM = 8.0
MODEL_TOP = 22.0
TOTAL_HEIGHT = MODEL_TOP - BASE_BOTTOM                   # 14.0 <= 16.0
ITEM_OFFSET = (16.0 - TOTAL_HEIGHT) / 2.0 - BASE_BOTTOM  # -7.0 -> model Y in [1.0, 15.0]
# 头顶实际佩戴缩放系数（80%）：保留完整细节的同时让头顶牌子与人物头身比例更协调
HEAD_DISPLAY_FACTOR = 0.80
HAT_TOP = BASE_BOTTOM + TOTAL_HEIGHT * HEAD_DISPLAY_FACTOR  # 19.2
HEAD_SCALE = 1.6 * HEAD_DISPLAY_FACTOR                      # 1.28
HEAD_TY = 6.4 - ITEM_OFFSET * HEAD_SCALE                    # 15.36（底座底面精确落在 y = 8.0）

ATLAS_SIZE = 128
ALLOWED_ANGLES = (-45.0, -22.5, 0.0, 22.5, 45.0)

# ════════════════════════════════════════════════════════════════
#  128×128 图集分区（像素坐标，写入模型 UV 时乘以 16 / 128 = 1/8）
#
#  (0,   0)..(96,  68) : 白色三拼木板正/背面 + 黑色「实习」字迹（三块板等高带）
#  (96,  0)..(128, 32) : 白色木板侧边/顶底边纹理（涂白木纹 + 边缘微露浅木）
#  (96, 32)..(128, 64) : 暗缝内衬木槽（板间阴影）
#  (0,  68)..(32, 100) : 洁净银色拉丝钢管（竖向高光柱面渐变）
#  (32, 68)..(64, 100) : 洁净银色拉丝钢管（横向高光柱面渐变）
#  (64, 68)..(96, 100) : 微锈银色钢管（82% 亮银拉丝钢 + 18% 有机边缘与垂流锈斑）
#  (96, 68)..(128,100) : 管件弯头/法兰/套筒（深银机加工金属 + 端面车削槽 + 接缝微锈）
#  (0, 100)..(32, 128) : 绿色藤蔓茎干（橄榄绿/深翠缠绕纹理）
#  (32,100)..(64, 128) : 剪影绿叶 A（斜展尖叶 + 中脉 + 日照亮尖，0/255 alpha）
#  (64,100)..(96, 128) : 剪影绿叶 B（错落双叶嫩芽簇，0/255 alpha）
#  (96,100)..(128,128) : 头顶防滑深灰橡胶垫 + 带螺栓与微锈的固定卡扣
# ════════════════════════════════════════════════════════════════
TILE_WOOD_EDGE = (98, 2, 126, 30)
TILE_WOOD_SEAM = (98, 34, 126, 62)
TILE_STEEL_V = (2, 70, 30, 98)
TILE_STEEL_H = (34, 70, 62, 98)
TILE_STEEL_RUST_V = (66, 70, 94, 98)
TILE_STEEL_JOINT = (98, 70, 126, 98)
TILE_VINE = (2, 102, 30, 126)
TILE_LEAF_A = (32, 100, 64, 128)
TILE_LEAF_B = (64, 100, 96, 128)
TILE_RUBBER = (98, 102, 126, 114)
TILE_CLAMP = (98, 116, 126, 126)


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


def value_noise(x, y, seed):
    ix, iy = int(math.floor(x)), int(math.floor(y))
    fx, fy = x - ix, y - iy
    ux = fx * fx * (3.0 - 2.0 * fx)
    uy = fy * fy * (3.0 - 2.0 * fy)
    v00 = hash2d(ix, iy, seed)
    v10 = hash2d(ix + 1, iy, seed)
    v01 = hash2d(ix, iy + 1, seed)
    v11 = hash2d(ix + 1, iy + 1, seed)
    return (v00 * (1.0 - ux) + v10 * ux) * (1.0 - uy) + (v01 * (1.0 - ux) + v11 * ux) * uy


def fbm(x, y, seed, octaves=3):
    total, amp, freq, norm = 0.0, 0.5, 1.0, 0.0
    for o in range(octaves):
        total += value_noise(x * freq, y * freq, seed + o * 97) * amp
        norm += amp
        amp *= 0.5
        freq *= 2.05
    return total / norm


def dist_point_to_seg(px, py, x0, y0, x1, y1):
    dx, dy = x1 - x0, y1 - y0
    l2 = dx * dx + dy * dy
    if l2 <= 1e-9:
        return math.hypot(px - x0, py - y0), 0.0
    t = max(0.0, min(1.0, ((px - x0) * dx + (py - y0) * dy) / l2))
    return math.hypot(px - (x0 + t * dx), py - (y0 + t * dy)), t


def draw_brush_stroke(mask, w, h, pts, r_start, r_end, taper_end=False):
    """在覆盖度缓冲上绘制带起笔/收笔粗细变化的粗黑体笔画。"""
    total_len = 0.0
    seg_lens = []
    for i in range(len(pts) - 1):
        d = math.hypot(pts[i + 1][0] - pts[i][0], pts[i + 1][1] - pts[i][1])
        seg_lens.append(d)
        total_len += d
    if total_len < 1e-6:
        total_len = 1.0

    max_r = max(r_start, r_end) + 1.5
    xs = [p[0] for p in pts]
    ys = [p[1] for p in pts]
    x_min = max(0, int(math.floor(min(xs) - max_r)))
    x_max = min(w - 1, int(math.ceil(max(xs) + max_r)))
    y_min = max(0, int(math.floor(min(ys) - max_r)))
    y_max = min(h - 1, int(math.ceil(max(ys) + max_r)))

    for py in range(y_min, y_max + 1):
        cy = py + 0.5
        for px in range(x_min, x_max + 1):
            cx = px + 0.5
            best = 0.0
            acc = 0.0
            for i in range(len(pts) - 1):
                x0, y0 = pts[i]
                x1, y1 = pts[i + 1]
                d, local_t = dist_point_to_seg(cx, cy, x0, y0, x1, y1)
                g_t = (acc + local_t * seg_lens[i]) / total_len
                r = r_start + (r_end - r_start) * g_t
                if taper_end and g_t > 0.78:
                    r *= max(0.32, 1.0 - (g_t - 0.78) / 0.22 * 0.68)
                if d <= r:
                    cov = 1.0
                elif d <= r + 0.52:
                    cov = max(0.0, 1.0 - (d - r) / 0.52)
                else:
                    cov = 0.0
                if cov > best:
                    best = cov
                acc += seg_lens[i]
            if best > mask[py][px]:
                mask[py][px] = best


def render_shixi_mask(w=96, h=68):
    """绘制清晰、均衡、带轻微软笔顿感的手刷粗黑体「实习」覆盖掩码（0..1）。"""
    mask = [[0.0] * w for _ in range(h)]

    # ── 「实」字（x ∈ [10..46], y ∈ [9..56]，上「宀」下「头」，8 笔舒展稳重，横画与钩尖避开板缝 y=22/45）──
    # 1. 宝盖头-顶上点 丶（与下方中竖中轴对齐）
    draw_brush_stroke(mask, w, h, [(27.2, 9.2), (29.2, 12.6)], 1.60, 1.85)
    # 2. 宝盖头-左垂点 丶
    draw_brush_stroke(mask, w, h, [(12.6, 15.8), (11.2, 24.0)], 1.55, 1.70)
    # 3. 宝盖头-横钩 乛（横画与收钩整体落在上板内，避免板缝处残留 1px 孤点）
    draw_brush_stroke(mask, w, h, [(12.6, 16.6), (44.2, 16.0)], 1.60, 1.75)
    draw_brush_stroke(mask, w, h, [(44.2, 16.0), (42.8, 18.8), (40.8, 20.9)], 1.70, 1.05, taper_end=True)
    # 4. 头-上点 丶（位于中板左侧，与中竖撇保持清晰呼吸间隙）
    draw_brush_stroke(mask, w, h, [(18.4, 24.4), (22.8, 27.6)], 1.45, 1.75)
    # 5. 头-下点 丶
    draw_brush_stroke(mask, w, h, [(15.6, 30.8), (20.4, 34.0)], 1.45, 1.80)
    # 6. 头-长横 一（稳居中板下半部，避开 y=45 板缝）
    draw_brush_stroke(mask, w, h, [(10.4, 39.2), (45.8, 38.2)], 1.65, 1.75)
    # 7. 头-中竖撇 丿（自中板顶端顺直穿横再舒展左撇，上端不在上板残留毛刺）
    draw_brush_stroke(
        mask, w, h,
        [(29.2, 23.8), (28.8, 31.2), (27.6, 38.6), (23.8, 46.6), (17.6, 52.4), (10.6, 55.6)],
        1.85, 1.25, taper_end=True
    )
    # 8. 头-右反捺 丶（顺势右下按顿收笔，与左撇稳稳撑起底部）
    draw_brush_stroke(
        mask, w, h,
        [(28.2, 41.2), (34.2, 44.8), (40.2, 49.4), (45.0, 54.6)],
        1.50, 2.25
    )

    # ── 「习」字（x ∈ [54..85], y ∈ [14..55]，3 笔笔锋略厚以与「实」字视觉墨量等重）──
    # 1. 横折钩 𠃌（上横微扬、右竖略向内收弧、底钩干脆有力）
    draw_brush_stroke(mask, w, h, [(54.4, 16.0), (83.6, 14.6)], 1.80, 1.95)
    draw_brush_stroke(
        mask, w, h,
        [(83.6, 14.6), (83.4, 26.5), (82.4, 40.5), (80.2, 54.4)],
        1.98, 1.82
    )
    draw_brush_stroke(mask, w, h, [(80.2, 54.4), (76.6, 52.8), (72.6, 50.2)], 1.85, 1.00, taper_end=True)
    # 2. 左上点 丶
    draw_brush_stroke(mask, w, h, [(58.8, 25.0), (62.6, 27.6), (65.6, 30.4)], 1.65, 2.10)
    # 3. 左下提 ㇀（左端与上横对齐，起笔顿实、向右上轻快挑锋）
    draw_brush_stroke(
        mask, w, h,
        [(54.2, 49.2), (63.2, 44.0), (73.4, 37.6)],
        2.10, 1.15, taper_end=True
    )

    return mask


def build_texture():
    """生成 128×128 RGBA 材质图集。"""
    W = H = ATLAS_SIZE
    pixels = [(245, 244, 240, 255)] * (W * H)
    rng = random.Random(20261223)

    def put(x, y, rgb, a=255):
        if 0 <= x < W and 0 <= y < H:
            pixels[y * W + x] = (clamp_byte(rgb[0]), clamp_byte(rgb[1]), clamp_byte(rgb[2]), a)

    # ── 1. 白色三拼木板正/背面 + 黑色「实习」字迹 (0..96, 0..68) ──
    # 略提高涂白木板明度，使在游戏 0.8 面光照下依然呈现干净的「白色木板」观感，
    # 同时通过三块板独立木纹、板间暗缝、上沿受光亮边与轻微边角掉漆保留真实木质触感。
    plank_bases = [
        (250, 249, 245),  # 上板：明亮白漆木
        (246, 245, 240),  # 中板：纯正涂白木板
        (242, 240, 234),  # 下板：略带温润阴影的白木板
    ]
    plank_bounds = [(0, 22), (23, 45), (46, 68)]
    seam_rows = {22, 45}
    wood_knots = [(16, 8, 4.6, 1.7), (83, 34, 5.2, 1.9), (26, 60, 4.4, 1.6)]
    chip_spots = [(3, 5, 3.0), (92, 4, 2.6), (4, 62, 3.4), (91, 61, 2.8)]
    rust_stains = [(2, 11, 5.0), (93, 56, 4.6), (3, 56, 4.4)]
    nails = [(4, 11), (91, 11), (4, 34), (91, 34), (4, 57), (91, 57)]

    text_mask = render_shixi_mask(96, 68)

    for y in range(68):
        if y in seam_rows:
            for x in range(96):
                n = rng.randint(-4, 4)
                put(x, y, (144 + n, 138 + n, 128 + n))
            continue

        p_idx = 0 if y < 22 else (1 if y < 45 else 2)
        p_y0, p_y1 = plank_bounds[p_idx]
        base = plank_bases[p_idx]

        for x in range(96):
            # 每块木板独立种子的拉伸 fBM 横向木纹（真实木纤维走向）
            n_grain = fbm(x * 0.065 + p_idx * 7.3, y * 0.52 + p_idx * 11.1, 401 + p_idx * 31, octaves=3)
            fibers = math.sin(y * 1.45 + n_grain * 5.2 + x * 0.03) * 4.8 + (n_grain - 0.5) * 11.0
            grain = fibers + rng.uniform(-1.4, 1.4)

            for kx, ky, krx, kry in wood_knots:
                kd = math.hypot((x - kx) / krx, (y - ky) / kry)
                if kd < 1.30:
                    grain -= (1.30 - kd) * 10.5 * (0.65 + 0.35 * math.sin(kd * 8.5))

            col = [base[0] + grain, base[1] + grain * 0.96, base[2] + grain * 0.88]

            # 木板上下倒角（上沿高光白边，下沿微暗显板厚）
            if y == p_y0:
                col = [c + 10 for c in col]
            elif y == p_y0 + 1:
                col = [c + 4 for c in col]
            elif y == p_y1 - 1:
                col = [c - 24 for c in col]
            elif y == p_y1 - 2:
                col = [c - 8 for c in col]

            # 紧邻两侧钢框的柔和环境遮蔽
            edge_d = min(x, 95 - x)
            if edge_d == 0:
                col = [c - 26 for c in col]
            elif edge_d == 1:
                col = [c - 11 for c in col]
            elif edge_d == 2:
                col = [c - 4 for c in col]

            # 极轻微边角掉漆露出浅暖原木色
            for cx, cy, cr in chip_spots:
                d = math.hypot((x - cx) * 0.85, (y - cy) * 1.15)
                if d < cr:
                    t = (1.0 - d / cr) * 0.68
                    raw_wood = (204 + rng.randint(-5, 5), 180 + rng.randint(-5, 5), 148 + rng.randint(-5, 5))
                    col = list(blend(col, raw_wood, t))

            # 靠近金属卡扣的极淡锈水晕染
            for rx, ry, rr in rust_stains:
                d = math.hypot((x - rx) * 0.8, (y - ry) * 1.1)
                if d < rr:
                    t = ((1.0 - d / rr) ** 1.8) * 0.34
                    col = list(blend(col, (168, 102, 60), t))

            # 叠加黑色「实习」墨迹（深碳黑 + 极细微木纹透墨）
            cov = text_mask[y][x]
            if cov > 0.14:
                ink_strength = 1.0 if cov > 0.44 else (cov - 0.14) / 0.30 * 0.75
                ink_val = 18 + max(0.0, grain * 0.55)
                ink = (ink_val, ink_val + 2, ink_val + 5)
                if y == p_y1 - 1:
                    ink = (ink[0] - 4, ink[1] - 4, ink[2] - 4)
                col = list(blend(col, ink, ink_strength))

            put(x, y, col)

    # 6 颗固定钉头（略微柔和、不抢文字视觉）
    for nx, ny in nails:
        put(nx, ny, (124, 130, 138))
        put(nx + 1, ny, (186, 192, 200))
        put(nx, ny + 1, (96, 100, 106))
        put(nx + 1, ny + 1, (148, 152, 158))

    # ── 2. 木板侧边/端面纹理 (96..128, 0..32) ──
    for y in range(0, 32):
        for x in range(96, 128):
            u, v = x - 96, y
            wave = (fbm(u * 0.15, v * 0.45, 701, 2) - 0.5) * 16.0
            base = (234, 229, 220)
            if v < 3 or v > 28:
                base = (244, 242, 236)
            put(x, y, (base[0] + wave, base[1] + wave * 0.92, base[2] + wave * 0.84))

    # ── 3. 板间暗缝内衬 (96..128, 32..64) ──
    for y in range(32, 64):
        for x in range(96, 128):
            n = rng.randint(-5, 5) + math.sin((y - 32) * 0.7) * 4
            put(x, y, (134 + n, 125 + n, 114 + n))

    # ── 4. 银色拉丝钢管（竖向柱面高光：0..32, 68..100）──
    def steel_cyl_color(t, along):
        """t ∈ [0,1] 横跨管径，模拟不锈钢/镀锌钢管的柱面镜面高光与柔和反光。"""
        if t < 0.18:
            c = blend((116, 124, 136), (174, 184, 196), t / 0.18)
        elif t < 0.40:
            c = blend((174, 184, 196), (245, 249, 254), (t - 0.18) / 0.22)
        elif t < 0.56:
            c = blend((245, 249, 254), (210, 218, 228), (t - 0.40) / 0.16)
        elif t < 0.82:
            c = blend((210, 218, 228), (138, 147, 160), (t - 0.56) / 0.26)
        else:
            c = blend((138, 147, 160), (172, 180, 192), (t - 0.82) / 0.18)
        brush = math.sin(along * 1.65) * 4.2 + rng.uniform(-2.6, 2.6)
        return (c[0] + brush, c[1] + brush, c[2] + brush * 1.05)

    for y in range(68, 100):
        v = y - 68
        for x in range(0, 32):
            put(x, y, steel_cyl_color(x / 31.0, v))

    # ── 5. 银色拉丝钢管（横向柱面高光：32..64, 68..100）──
    for y in range(68, 100):
        v = y - 68
        for x in range(32, 64):
            put(x, y, steel_cyl_color(v / 31.0, x - 32))

    # ── 6. 微锈银色钢管（64..96, 68..100）—— 多频价值噪声自然锈斑 + 纵向微垂流 ──
    # 锈蚀集中在端头接缝（v 靠近 0/31）及局部受潮处，保留约 82% 明亮银钢光泽
    for y in range(68, 100):
        v = y - 68
        for x in range(64, 96):
            u = x - 64
            base = steel_cyl_color(u / 31.0, v)
            # 沿竖向略微拉伸的 fBM 模拟自然腐蚀坑 + 雨水垂流锈痕
            n1 = fbm(u * 0.22, v * 0.14, 911, octaves=3)
            n2 = fbm(u * 0.45 + 3.1, v * 0.38 - 1.7, 977, octaves=2)
            # 端头接缝附近更易起锈，中段保持零星微斑
            seam_bias = 0.24 * math.exp(-((v - 2.0) / 5.5) ** 2) + 0.22 * math.exp(-((v - 29.0) / 5.2) ** 2)
            spot_bias = 0.26 * math.exp(-(((u - 21.0) / 6.5) ** 2 + ((v - 16.0) / 7.5) ** 2))
            rust_field = n1 * 0.68 + n2 * 0.32 + seam_bias + spot_bias
            # 阈值 0.72 以上才显露锈蚀（严格控制在「稍微有一点生锈」）
            if rust_field > 0.72:
                r_amt = min(1.0, (rust_field - 0.72) / 0.30)
                if r_amt < 0.32:
                    # 失光灰褐过渡晕
                    col = blend(base, (132, 115, 102), r_amt / 0.32 * 0.78)
                elif r_amt < 0.68:
                    # 焦橙氧化铁锈
                    t = (r_amt - 0.32) / 0.36
                    col = blend((146, 94, 56), (178, 86, 40), t)
                else:
                    # 深棕蚀坑核心
                    t = (r_amt - 0.68) / 0.32
                    col = blend((154, 70, 34), (94, 44, 24), t)
                grain_r = (n2 - 0.5) * 26.0
                put(x, y, (col[0] + grain_r, col[1] + grain_r * 0.7, col[2] + grain_r * 0.5))
            else:
                put(x, y, base)

    # ── 7. 管件弯头 / 法兰 / 接缝套筒（96..128, 68..100）──
    for y in range(68, 100):
        v = y - 68
        for x in range(96, 128):
            u = x - 96
            base = steel_cyl_color(u / 31.0, v)
            col = (base[0] * 0.89, base[1] * 0.90, base[2] * 0.92)
            # 机加工套筒两端的车削亮边与螺纹暗槽
            if v in (2, 3, 28, 29):
                col = (col[0] + 24, col[1] + 25, col[2] + 26)
            elif v in (4, 27):
                col = (col[0] - 32, col[1] - 32, col[2] - 30)
            # 沿螺纹暗槽（v ≈ 4 和 v ≈ 27）自然渗出细腻微锈
            groove_bias = 0.28 * math.exp(-((v - 4.5) / 2.8) ** 2) + 0.26 * math.exp(-((v - 27.0) / 3.0) ** 2)
            n_j = fbm(u * 0.26, v * 0.24, 1201, octaves=3) + groove_bias
            if n_j > 0.74:
                r_amt = min(1.0, (n_j - 0.74) / 0.26)
                rust_col = blend((170, 88, 42), (96, 46, 24), r_amt)
                col = blend(col, rust_col, min(0.86, r_amt * 0.95))
            put(x, y, col)

    # ── 8. 绿色藤蔓茎干（0..32, 100..128）──
    for y in range(100, 128):
        v = y - 100
        for x in range(0, 32):
            u = x
            twist = math.sin(u * 0.45 + v * 0.55)
            base = blend((42, 82, 32), (86, 144, 54), 0.5 + 0.45 * twist)
            if (u + v * 2) % 11 == 0:
                base = blend(base, (124, 180, 74), 0.55)
            n = rng.randint(-5, 5)
            put(x, y, (base[0] + n, base[1] + n, base[2] + n))

    # ── 9. 剪影绿叶 A（32..64, 100..128）：单枚精致尖叶 + 中脉 + 0/255 透明剪影 ──
    for y in range(100, 128):
        v = y - 100
        for x in range(32, 64):
            u = x - 32
            dx, dy = (u - 15.5) / 13.0, (v - 14.0) / 12.0
            ca, sa = math.cos(math.radians(-38)), math.sin(math.radians(-38))
            lx = dx * ca - dy * sa
            ly = dx * sa + dy * ca
            half_w = 0.52 * max(0.0, 1.0 - lx * lx) * (1.0 - 0.18 * lx)
            if abs(lx) <= 0.96 and abs(ly) <= half_w:
                t_tip = (lx + 1.0) * 0.5
                col = blend((44, 98, 38), (116, 180, 68), t_tip)
                if ly < 0:
                    col = blend(col, (152, 208, 90), 0.34)
                else:
                    col = blend(col, (34, 76, 30), 0.24)
                if abs(ly) < 0.075 and lx < 0.74:
                    col = blend(col, (166, 218, 104), 0.65)
                elif abs((lx - abs(ly) * 1.2) % 0.36 - 0.18) < 0.035 and abs(ly) < half_w * 0.75:
                    col = blend(col, (134, 190, 78), 0.35)
                if abs(ly) > half_w - 0.08:
                    col = blend(col, (32, 72, 28), 0.45)
                put(x, y, col, 255)
            elif -1.14 <= lx < -0.80 and abs(ly) < 0.10:
                put(x, y, (52, 92, 38), 255)
            else:
                put(x, y, (56, 112, 44), 0)

    # ── 10. 剪影绿叶 B（64..96, 100..128）：一大一小错落双叶嫩芽簇（0/255 alpha）──
    leaf_specs = [
        (11.5, 16.5, 9.5, 6.2, -52),
        (21.5, 12.5, 8.2, 5.2, 22),
        (17.5, 22.0, 6.0, 3.8, -12),
    ]
    for y in range(100, 128):
        v = y - 100
        for x in range(64, 96):
            u = x - 64
            hit = None
            for cx, cy, rx, ry, deg in leaf_specs:
                ca, sa = math.cos(math.radians(deg)), math.sin(math.radians(deg))
                dx, dy = u - cx, v - cy
                lx = (dx * ca - dy * sa) / rx
                ly = (dx * sa + dy * ca) / ry
                hw = max(0.0, 1.0 - lx * lx) * 0.92
                if abs(lx) <= 0.96 and abs(ly) <= hw:
                    t_tip = (lx + 1.0) * 0.5
                    col = blend((48, 104, 40), (134, 194, 78), t_tip)
                    if abs(ly) < 0.14:
                        col = blend(col, (168, 220, 106), 0.50)
                    if abs(ly) > hw - 0.15:
                        col = blend(col, (36, 78, 30), 0.40)
                    hit = col
            if hit is not None:
                put(x, y, hit, 255)
            else:
                put(x, y, (54, 108, 42), 0)

    # ── 11. 橡胶垫（96..128, 100..115）与带微锈螺栓的金属卡扣（96..128, 115..128）──
    for y in range(100, 115):
        for x in range(96, 128):
            n = 10 if (x + 3 * y) % 11 == 0 else rng.randint(-4, 4)
            put(x, y, (56 + n, 54 + n, 52 + n))

    for y in range(115, 128):
        v = y - 115
        for x in range(96, 128):
            u = x - 96
            col = steel_cyl_color(v / 12.0, u)
            col = (col[0] * 0.88, col[1] * 0.89, col[2] * 0.92)
            d_bolt = math.hypot(u - 16, v - 6)
            if d_bolt < 2.5:
                col = (78, 82, 88) if d_bolt > 1.25 else (152, 158, 166)
            elif 2.5 <= d_bolt < 4.4 and (u > 15 or v > 6):
                col = blend(col, (158, 80, 38), (4.4 - d_bolt) / 1.9 * 0.62)
            put(x, y, col)

    return W, H, pixels


def uv_rect(px_rect):
    """将 128×128 像素矩形换算为模型 JSON 的 0..16 UV 坐标。"""
    scale = 16.0 / ATLAS_SIZE
    u0, v0, u1, v1 = [round(v * scale, 4) for v in px_rect]
    for c in (u0, v0, u1, v1):
        assert 0.0 <= c <= 16.0, f"UV out of range: {px_rect}"
    return [u0, v0, u1, v1]


def to_model_box(lo_head, hi_head):
    """头顶局部坐标 (原点在脖子, X/Z 居中 0, Y 朝上) -> 模型 JSON 坐标 [0..16]。"""
    lo = [round(lo_head[0] + 8.0, 4), round(lo_head[1] + ITEM_OFFSET, 4), round(lo_head[2] + 8.0, 4)]
    hi = [round(hi_head[0] + 8.0, 4), round(hi_head[1] + ITEM_OFFSET, 4), round(hi_head[2] + 8.0, 4)]
    for c in lo + hi:
        assert 0.0 <= c <= 16.0, f"Model coordinate out of [0,16]: {lo} -> {hi}"
    return lo, hi


def make_box(lo_head, hi_head, face_uvs, rotation=None):
    lo, hi = to_model_box(lo_head, hi_head)
    faces = {}
    for d, rect in face_uvs.items():
        if rect is None:
            continue
        faces[d] = {"texture": "#atlas", "uv": uv_rect(rect)}
    elem = {"from": lo, "to": hi, "faces": faces}
    if rotation is not None:
        origin_head, axis, angle = rotation
        assert angle in ALLOWED_ANGLES, f"Illegal rotation angle: {angle}"
        elem["rotation"] = {
            "origin": [
                round(origin_head[0] + 8.0, 4),
                round(origin_head[1] + ITEM_OFFSET, 4),
                round(origin_head[2] + 8.0, 4),
            ],
            "axis": axis,
            "angle": angle,
        }
    return elem


def all_faces(rect):
    return {d: rect for d in ("north", "south", "east", "west", "up", "down")}


def add_octagonal_pipe_y(elements, cx, cz, y0, y1, radius, tile_side, tile_end=TILE_STEEL_JOINT):
    """沿 Y 轴的正八角形银色钢管（0° 与 45° 双盒组合，无共面 Z-fighting）。"""
    w = radius * 0.9239
    f_map = {
        "north": tile_side, "south": tile_side, "east": tile_side, "west": tile_side,
        "up": tile_end, "down": tile_end,
    }
    elements.append(make_box((cx - w, y0, cz - w), (cx + w, y1, cz + w), f_map))
    f_rot = {
        "north": tile_side, "south": tile_side, "east": tile_side, "west": tile_side,
        "up": None, "down": None,
    }
    elements.append(make_box(
        (cx - w, y0 + 0.01, cz - w), (cx + w, y1 - 0.01, cz + w),
        f_rot, rotation=((cx, (y0 + y1) * 0.5, cz), "y", 45.0)
    ))


def add_octagonal_pipe_x(elements, x0, x1, cy, cz, radius, tile_side, tile_end=TILE_STEEL_JOINT):
    """沿 X 轴的正八角形银色钢管（0° 与 45° 绕 X 轴双盒组合）。"""
    w = radius * 0.9239
    f_map = {
        "north": tile_side, "south": tile_side, "up": tile_side, "down": tile_side,
        "east": tile_end, "west": tile_end,
    }
    elements.append(make_box((x0, cy - w, cz - w), (x1, cy + w, cz + w), f_map))
    f_rot = {
        "north": tile_side, "south": tile_side, "up": tile_side, "down": tile_side,
        "east": None, "west": None,
    }
    elements.append(make_box(
        (x0 + 0.01, cy - w, cz - w), (x1 - 0.01, cy + w, cz + w),
        f_rot, rotation=(((x0 + x1) * 0.5, cy, cz), "x", 45.0)
    ))


def add_leaf_blade(elements, cx, cy, cz, half_x, half_y, tile, rot_axis, rot_angle, vertical=True):
    """添加一枚带透明剪影的立体双面绿叶。"""
    if vertical:
        elements.append(make_box(
            (cx - half_x, cy - half_y, cz - 0.02),
            (cx + half_x, cy + half_y, cz + 0.02),
            {"north": tile, "south": tile},
            rotation=((cx, cy, cz), rot_axis, rot_angle) if rot_angle != 0 else None,
        ))
    else:
        elements.append(make_box(
            (cx - half_x, cy - 0.02, cz - half_y),
            (cx + half_x, cy + 0.02, cz + half_y),
            {"up": tile, "down": tile},
            rotation=((cx, cy, cz), rot_axis, rot_angle) if rot_angle != 0 else None,
        ))


def build_model():
    elements = []

    # ── 1. 头顶安装座（y = 8.00 .. 9.10）：防滑橡胶薄垫 + 银钢头梁 + 双管座法兰 ──
    elements.append(make_box((-4.45, 8.00, -0.90), (4.45, 8.16, 0.90), all_faces(TILE_RUBBER)))
    elements.append(make_box((-4.40, 8.16, -0.82), (4.40, 8.50, 0.82), {
        "north": TILE_STEEL_H, "south": TILE_STEEL_H, "east": TILE_STEEL_JOINT,
        "west": TILE_STEEL_JOINT, "up": TILE_STEEL_H, "down": TILE_RUBBER,
    }))
    for sign in (-1.0, 1.0):
        px = sign * 3.65
        elements.append(make_box((px - 0.88, 8.16, -0.92), (px + 0.88, 8.66, 0.92), all_faces(TILE_STEEL_JOINT)))
        add_octagonal_pipe_y(elements, px, 0.0, 8.66, 9.10, 0.62, TILE_STEEL_RUST_V if sign < 0 else TILE_STEEL_JOINT)

    # ── 2. 下部双立柱 + 45° 斜撑支架（把牌子稳稳举在头顶上方，留出通透空隙）──
    for sign in (-1.0, 1.0):
        px = sign * 3.65
        add_octagonal_pipe_y(elements, px, 0.0, 9.05, 10.25, 0.44, TILE_STEEL_RUST_V if sign < 0 else TILE_STEEL_V)
        add_octagonal_pipe_y(elements, px, 0.0, 10.25, 11.45, 0.44, TILE_STEEL_V)
        add_octagonal_pipe_y(elements, px, 0.0, 11.08, 12.06, 0.56, TILE_STEEL_JOINT)

        brace_x = sign * 4.68
        brace_y = 10.35
        elements.append(make_box(
            (brace_x - 0.28, brace_y - 1.32, -0.28),
            (brace_x + 0.28, brace_y + 1.32, 0.28),
            all_faces(TILE_STEEL_V),
            rotation=((brace_x, brace_y, 0.0), "z", -45.0 * sign),
        ))

    # ── 3. 四边外框银色钢管（包绕白色木板边缘，撑起整个牌子）──
    # 主体保持亮银拉丝钢质感，仅在受潮的藤蔓段和下弯头附近点缀细微氧化铁锈
    add_octagonal_pipe_y(elements, -6.45, 0.0, 11.55, 14.80, 0.46, TILE_STEEL_RUST_V)
    add_octagonal_pipe_y(elements, -6.45, 0.0, 14.80, 19.20, 0.46, TILE_STEEL_V)
    add_octagonal_pipe_y(elements, -6.45, 0.0, 19.20, 21.30, 0.46, TILE_STEEL_RUST_V)

    add_octagonal_pipe_y(elements, 6.45, 0.0, 11.55, 13.80, 0.46, TILE_STEEL_RUST_V)
    add_octagonal_pipe_y(elements, 6.45, 0.0, 13.80, 21.30, 0.46, TILE_STEEL_V)

    add_octagonal_pipe_x(elements, -6.45, 6.45, 11.58, 0.0, 0.46, TILE_STEEL_H)
    add_octagonal_pipe_x(elements, -6.45, 6.45, 21.30, 0.0, 0.46, TILE_STEEL_H)

    for sx in (-6.45, 6.45):
        for sy in (11.58, 21.30):
            elements.append(make_box((sx - 0.62, sy - 0.62, -0.62), (sx + 0.62, sy + 0.62, 0.62),
                                     all_faces(TILE_STEEL_JOINT)))
            elements.append(make_box((sx - 0.68, sy - 0.42, -0.68), (sx + 0.68, sy + 0.42, 0.68),
                                     all_faces(TILE_STEEL_JOINT)))

    # 顶管两端封头微高帽（未旋转最高点精确对齐 MODEL_TOP = 22.0，经 0.80 缩放后落点 y = 19.2）
    elements.append(make_box((-7.06, 21.35, -0.58), (-5.84, 22.00, 0.58), all_faces(TILE_STEEL_JOINT)))
    elements.append(make_box((5.84, 21.35, -0.58), (7.06, 22.00, 0.58), all_faces(TILE_STEEL_JOINT)))

    # ── 4. 白色三拼木板本体（双面正向黑字「实习」+ 立体板缝与错落木板感）──
    elements.append(make_box((-5.78, 12.24, -0.34), (5.78, 20.62, 0.34), all_faces(TILE_WOOD_SEAM)))

    planks = [
        (-5.88, 5.92, 17.92, 20.68, 0.48, 0, 22),   # 上木板
        (-5.94, 5.86, 15.05, 17.81, 0.52, 23, 45),  # 中木板（微凸 0.04 凸显拼板立体层次）
        (-5.86, 5.90, 12.18, 14.94, 0.48, 46, 68),  # 下木板
    ]
    for x0, x1, y0, y1, hz, v0, v1 in planks:
        face_rect = (0, v0, 96, v1)
        elements.append(make_box(
            (x0, y0, -hz), (x1, y1, hz),
            {
                "north": face_rect,
                "south": face_rect,
                "east": TILE_WOOD_EDGE,
                "west": TILE_WOOD_EDGE,
                "up": TILE_WOOD_EDGE,
                "down": TILE_WOOD_EDGE,
            },
        ))

    # 6 组左右金属抱箍卡扣 + 上下横管中央 4 组固定夹片
    for sy in (13.56, 16.43, 19.30):
        for sign in (-1.0, 1.0):
            cx_in, cx_out = sign * 5.72, sign * 6.52
            elements.append(make_box(
                (min(cx_in, cx_out), sy - 0.30, -0.60), (max(cx_in, cx_out), sy + 0.30, 0.60),
                all_faces(TILE_CLAMP),
            ))
    for sx in (-2.5, 2.5):
        elements.append(make_box((sx - 0.32, 11.78, -0.58), (sx + 0.32, 12.35, 0.58), all_faces(TILE_CLAMP)))
        elements.append(make_box((sx - 0.32, 20.52, -0.58), (sx + 0.32, 21.10, 0.58), all_faces(TILE_CLAMP)))

    # ── 5. 边缘绿色植物缠绕装饰（紧贴八角钢管螺旋攀缘 + 剪影嫩叶，克制点缀、不挡文字）──
    vine_segments_left = [
        (-6.86, 12.08, -0.64, -6.10, 12.34, -0.42, "z", 22.5),
        (-6.98, 12.42, -0.52, -6.74, 13.14, 0.52, "x", 22.5),
        (-6.86, 13.06, 0.42, -6.10, 13.34, 0.64, "z", -22.5),
        (-6.22, 13.42, -0.48, -5.98, 14.18, 0.52, "x", -22.5),
        (-6.86, 14.16, -0.64, -6.08, 14.44, -0.42, "z", 22.5),
        (-6.98, 14.54, -0.48, -6.74, 15.62, 0.48, "x", 22.5),
        (-6.86, 15.68, 0.42, -6.12, 15.94, 0.64, "z", -22.5),
        (-6.96, 16.04, -0.16, -6.74, 18.02, 0.16, "x", -22.5),
        (-6.88, 18.08, -0.64, -6.10, 18.36, -0.42, "z", 22.5),
        (-6.98, 18.52, -0.50, -6.74, 19.62, 0.50, "x", 22.5),
        (-6.88, 19.68, 0.42, -6.10, 19.94, 0.64, "z", -22.5),
        # 绕过左上弯头，沿顶部横管左段轻蔓 3.2 单位
        (-7.00, 20.12, -0.54, -6.74, 21.48, -0.28, "x", 22.5),
        (-6.58, 21.52, -0.62, -5.25, 21.80, -0.36, "y", 22.5),
        (-5.40, 21.56, -0.28, -4.15, 21.82, 0.54, "y", -22.5),
        (-4.35, 21.50, 0.32, -3.28, 21.74, 0.60, "z", -22.5),
    ]
    for x0, y0, z0, x1, y1, z1, axis, angle in vine_segments_left:
        cx, cy, cz = (x0 + x1) * 0.5, (y0 + y1) * 0.5, (z0 + z1) * 0.5
        elements.append(make_box((x0, y0, z0), (x1, y1, z1), all_faces(TILE_VINE),
                                 rotation=((cx, cy, cz), axis, angle)))

    vine_segments_right = [
        (6.10, 12.00, -0.64, 6.86, 12.26, -0.42, "z", -22.5),
        (6.74, 12.30, -0.48, 6.98, 13.22, 0.48, "x", -22.5),
        (6.12, 13.22, 0.42, 6.86, 13.48, 0.64, "z", 22.5),
    ]
    for x0, y0, z0, x1, y1, z1, axis, angle in vine_segments_right:
        cx, cy, cz = (x0 + x1) * 0.5, (y0 + y1) * 0.5, (z0 + z1) * 0.5
        elements.append(make_box((x0, y0, z0), (x1, y1, z1), all_faces(TILE_VINE),
                                 rotation=((cx, cy, cz), axis, angle)))

    # 剪影立体绿叶（贴近藤蔓节芽生长，绝不悬浮，不遮挡牌面文字，严格落在边界与 y ≤ 21.96）
    add_leaf_blade(elements, -7.02, 12.75, -0.50, 0.68, 0.62, TILE_LEAF_A, "z", 22.5, vertical=True)
    add_leaf_blade(elements, -6.98, 14.32, 0.50, 0.66, 0.60, TILE_LEAF_B, "y", 22.5, vertical=True)
    add_leaf_blade(elements, -7.06, 15.82, -0.36, 0.70, 0.64, TILE_LEAF_A, "z", -22.5, vertical=True)
    add_leaf_blade(elements, -7.00, 18.62, -0.52, 0.68, 0.62, TILE_LEAF_B, "z", 22.5, vertical=True)
    add_leaf_blade(elements, -7.04, 20.02, 0.46, 0.70, 0.64, TILE_LEAF_A, "y", -22.5, vertical=True)
    # 左上弯头与顶横管叶片（增添顶部生态轮廓）
    add_leaf_blade(elements, -6.82, 21.24, -0.74, 0.72, 0.64, TILE_LEAF_B, "x", 22.5, vertical=True)
    add_leaf_blade(elements, -6.68, 21.26, 0.72, 0.66, 0.58, TILE_LEAF_A, "x", -22.5, vertical=True)
    add_leaf_blade(elements, -5.62, 21.86, -0.40, 0.76, 0.68, TILE_LEAF_A, "z", -22.5, vertical=False)
    add_leaf_blade(elements, -4.45, 21.34, 0.54, 0.70, 0.62, TILE_LEAF_B, "x", -22.5, vertical=True)
    add_leaf_blade(elements, -3.55, 21.84, -0.34, 0.62, 0.56, TILE_LEAF_A, "y", 45.0, vertical=False)
    # 右下弯头小芽叶
    add_leaf_blade(elements, 7.02, 12.58, -0.50, 0.66, 0.60, TILE_LEAF_B, "z", -22.5, vertical=True)
    add_leaf_blade(elements, 7.00, 13.52, 0.48, 0.60, 0.54, TILE_LEAF_A, "y", -22.5, vertical=True)
    add_leaf_blade(elements, 6.45, 11.42, -0.68, 0.64, 0.56, TILE_LEAF_A, "x", 22.5, vertical=False)

    min_y = min(e["from"][1] for e in elements)
    max_y = max(e["to"][1] for e in elements)
    assert abs(min_y - (BASE_BOTTOM + ITEM_OFFSET)) < 1e-4, f"minY mismatch: {min_y}"
    assert abs(max_y - (MODEL_TOP + ITEM_OFFSET)) < 1e-4, f"maxY mismatch: {max_y}"

    return {
        "credit": "新人牌：由 tools/generate_newbie_sign_assets.py 生成",
        "ambientocclusion": False,
        "gui_light": "side",
        "textures": {
            "particle": "habitrain_skins:item/skins/hat/newbie_sign",
            "atlas": "habitrain_skins:item/skins/hat/newbie_sign",
        },
        "display": {
            "head": {"rotation": [0, 0, 0], "translation": [0, round(HEAD_TY, 4), 0], "scale": [round(HEAD_SCALE, 4)] * 3},
            "gui": {"rotation": [12, 22, 0], "translation": [0, -0.25, 0], "scale": [0.92] * 3},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.95] * 3},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5] * 3},
            "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55] * 3},
            "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55] * 3},
            "firstperson_righthand": {"rotation": [0, -25, 0], "translation": [1.1, 2.8, 1.1], "scale": [0.6] * 3},
            "firstperson_lefthand": {"rotation": [0, 25, 0], "translation": [1.1, 2.8, 1.1], "scale": [0.6] * 3},
        },
        "elements": elements,
    }


def main():
    model = build_model()
    MODEL_PATH.parent.mkdir(parents=True, exist_ok=True)
    MODEL_PATH.write_text(json.dumps(model, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    width, height, pixels = build_texture()
    write_png(str(TEXTURE_PATH), width, height, pixels)
    print(
        f"Newbie sign: {len(model['elements'])} elements, {width}x{height} atlas, "
        f"head y={BASE_BOTTOM}..{HAT_TOP}, HEAD_TY={HEAD_TY}"
    )


if __name__ == "__main__":
    main()
