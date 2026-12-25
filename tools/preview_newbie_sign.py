#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从发货模型 JSON、PNG 和 display.head 离线渲染「新人牌」多视角预览图（纯标准库）。

五栏依次为：
  1. GUI 物品视图（display.gui）
  2. 正面佩戴（玩家朝向镜头，核对正面「实习」正向可读与木板/钢管/绿植比例）
  3. 背面佩戴（玩家背对镜头，核对背面「实习」同样正向可读）
  4. 侧面佩戴（核对支架厚度、头顶落点与立柱空隙）
  5. 前四分之三佩戴（核对立体感、八角钢管、微锈管件与藤蔓绿叶）

运行：python3 tools/preview_newbie_sign.py
"""
import json
import math
import sys
from pathlib import Path
import preview_black_hole_model as raster

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "src/main/resources"
MODEL = RES / "assets/habitrain_skins/models/item/skins/hat/newbie_sign.json"
SIZE = 440
BG = (30, 35, 42, 255)


def vertices(lo, hi, face):
    x0, y0, z0 = lo
    x1, y1, z1 = hi
    # 严格对应 Minecraft FaceInfo 顶点顺序：UV 左上、右上、右下、左下。
    return {
        "north": [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)],
        "south": [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)],
        "east": [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)],
        "west": [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)],
        "up": [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
        "down": [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)],
    }[face]


def mix(a, b, t):
    return (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)


def sub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def model_quads(model, worn):
    quads, cache = [], {}
    display = model["display"]["head" if worn else "gui"]

    def transform(p, elem_rot):
        if elem_rot is not None:
            p = raster.rotate(p, elem_rot["origin"], elem_rot["axis"], float(elem_rot["angle"]))
        p = tuple((p[i] - 8.0) * display["scale"][i] for i in range(3))
        # Minecraft ItemTransform 旋转：外旋 XYZ（先 Z 后 Y 再 X）
        rx, ry, rz = display["rotation"]
        p = raster.rotate(p, (0, 0, 0), "z", rz)
        p = raster.rotate(p, (0, 0, 0), "y", ry)
        p = raster.rotate(p, (0, 0, 0), "x", rx)
        p = tuple(p[i] + display["translation"][i] for i in range(3))
        if worn:
            # LivingEntityRenderer.scale(-1,-1,1) * CustomHeadLayer(Ry(180)*scale(0.625,-0.625,-0.625))
            # = +0.625 * I，原点偏移头顶基准 +4（1/16 格 Y 朝上，-Z 朝向玩家正前方）
            return (0.625 * p[0], 0.625 * p[1] + 4.0, 0.625 * p[2])
        return p

    for element in model["elements"]:
        elem_rot = element.get("rotation")
        for direction, face in element["faces"].items():
            corners = vertices(element["from"], element["to"], direction)
            texture = raster.load_texture(face["texture"], model["textures"], str(RES), cache)
            width, height, rows = texture
            u0, v0, u1, v1 = face["uv"]
            # 精细采样真实贴图像素（保留字体锐利笔画与叶片剪影边缘）
            px_w = abs(u1 - u0) * width / 16.0
            px_h = abs(v1 - v0) * height / 16.0
            nu = max(1, min(96, int(math.ceil(px_w))))
            nv = max(1, min(68, int(math.ceil(px_h))))

            c0, c1, c2, c3 = [transform(pt, elem_rot) for pt in corners]
            shade = raster.FACE_SHADE[direction]

            # 细分成逐纹素四边形，精确还原透明 cutout 与字迹笔画
            for i in range(nu):
                fu0, fu1 = i / nu, (i + 1) / nu
                tu = (u0 + (u1 - u0) * ((i + 0.5) / nu)) * width / 16.0
                tx = min(width - 1, max(0, int(tu)))
                top0 = mix(c0, c1, fu0)
                top1 = mix(c0, c1, fu1)
                bot0 = mix(c3, c2, fu0)
                bot1 = mix(c3, c2, fu1)
                for j in range(nv):
                    tv = (v0 + (v1 - v0) * ((j + 0.5) / nv)) * height / 16.0
                    ty = min(height - 1, max(0, int(tv)))
                    rgba = rows[ty][4 * tx:4 * tx + 4]
                    if rgba[3] < 128:
                        continue
                    fv0, fv1 = j / nv, (j + 1) / nv
                    pts = [
                        mix(top0, bot0, fv0),
                        mix(top1, bot1, fv0),
                        mix(top1, bot1, fv1),
                        mix(top0, bot0, fv1),
                    ]
                    color = (int(rgba[0] * shade), int(rgba[1] * shade), int(rgba[2] * shade), 255)
                    quads.append((pts, color))
    return quads


def head_quads():
    """标准 8×8×8 玩家头部参考模型（脸朝 -Z，头顶 y = +8）。"""
    quads = []

    def box(lo, hi, color):
        for f in raster.FACE_SHADE:
            shade = raster.FACE_SHADE[f]
            quads.append((vertices(lo, hi, f), tuple(int(c * shade) for c in color) + (255,)))

    box((-4, 0, -4), (4, 7.96, 4), (196, 152, 118))
    box((-4.05, 6.2, -4.05), (4.05, 8.0, 4.05), (62, 44, 34))
    # 玩家脸在 -Z 面：双目 + 嘴
    for x in (-2.5, 1.0):
        box((x, 3.5, -4.06), (x + 1.5, 4.5, -4.02), (228, 232, 228))
        box((x + 0.5, 3.5, -4.09), (x + 1.0, 4.5, -4.06), (62, 82, 126))
    box((-1.5, 1.0, -4.06), (1.5, 2.0, -4.02), (122, 78, 58))
    return quads


def draw(quads, yaw, pitch, scale, focus_y):
    """右手正交投影（相机位于 +Z 望向 -Z，+X 向右、+Y 向上，含背面剔除与深度缓冲）。"""
    pixels = [BG] * (SIZE * SIZE)
    zbuf = [-1e9] * (SIZE * SIZE)

    def project(p):
        p = (p[0], p[1] - focus_y, p[2])
        p = raster.rotate(p, (0, 0, 0), "y", yaw)
        p = raster.rotate(p, (0, 0, 0), "x", pitch)
        return (SIZE * 0.5 + p[0] * scale, SIZE * 0.5 - p[1] * scale, p[2])

    for points, color in quads:
        pr = [project(p) for p in points]
        # 屏幕空间背面剔除（相机在 +Z 朝 -Z；逆时针正面在 screen Y-down 下叉积 < 0）
        e1x, e1y = pr[1][0] - pr[0][0], pr[1][1] - pr[0][1]
        e2x, e2y = pr[3][0] - pr[0][0], pr[3][1] - pr[0][1]
        # corners 顺序为 TL, TR, BR, BL -> (TR-TL)x(BL-TL) 在 screen(X右,Y下) 中为正时面向镜头！
        if e1x * e2y - e1y * e2x <= 0.0:
            continue

        ys = [p[1] for p in pr]
        y0 = max(0, int(math.floor(min(ys))))
        y1 = min(SIZE - 1, int(math.ceil(max(ys))))
        z_avg = (pr[0][2] + pr[1][2] + pr[2][2] + pr[3][2]) * 0.25

        # 带深度插值的扫描线光栅化（比粗略 painter 排序彻底消除斜管与相邻面的遮挡瑕疵）
        for y in range(y0, y1 + 1):
            cy = y + 0.5
            hits = []
            for i in range(4):
                x_a, y_a, z_a = pr[i]
                x_b, y_b, z_b = pr[(i + 1) % 4]
                if (y_a <= cy < y_b) or (y_b <= cy < y_a):
                    t = (cy - y_a) / (y_b - y_a)
                    hits.append((x_a + (x_b - x_a) * t, z_a + (z_b - z_a) * t))
            if len(hits) < 2:
                continue
            hits.sort(key=lambda h: h[0])
            xa, za = hits[0]
            xb, zb = hits[-1]
            ix0 = max(0, int(math.ceil(xa - 0.5)))
            ix1 = min(SIZE - 1, int(math.floor(xb - 0.5)))
            dx = xb - xa
            row_off = y * SIZE
            for x in range(ix0, ix1 + 1):
                tx = (x + 0.5 - xa) / dx if dx > 1e-6 else 0.5
                z = za + (zb - za) * tx if dx > 1e-6 else z_avg
                idx = row_off + x
                if z > zbuf[idx]:
                    zbuf[idx] = z
                    pixels[idx] = color
    return pixels


def main():
    model = json.loads(MODEL.read_text(encoding="utf-8"))
    gui_q = model_quads(model, False)
    worn = model_quads(model, True) + head_quads()

    # 相机位于 +Z 望向 -Z：
    #   yaw=180° 把玩家正面 (-Z) 转到 +Z 面向镜头
    #   yaw=0°   展示玩家背面 (+Z)
    #   yaw=90°  展示侧面轮廓
    #   yaw=148°, pitch=16° 展示正面 3/4 英雄视角
    panels = [
        draw(gui_q, 0, 0, 24.0, 0.0),
        draw(worn, 180, 0, 15.5, 11.2),
        draw(worn, 0, 0, 15.5, 11.2),
        draw(worn, 90, 0, 15.5, 11.2),
        draw(worn, 148, 16, 15.5, 11.2),
    ]
    gap = 12
    width = SIZE * len(panels) + gap * (len(panels) - 1)
    pixels = [(20, 24, 28, 255)] * (width * SIZE)
    for i, panel in enumerate(panels):
        for y in range(SIZE):
            start = y * width + i * (SIZE + gap)
            pixels[start:start + SIZE] = panel[y * SIZE:(y + 1) * SIZE]

    path = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "build/preview/newbie_sign.png"
    raster.write_png(str(path), width, SIZE, pixels)
    print(f"Preview written: {path}")


if __name__ == "__main__":
    main()
