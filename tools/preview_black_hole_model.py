#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""离线预览「黑洞手雷」的物品模型（不做光照除外的任何近似）。

存在的意义：模型是否“看起来像黑洞”（盘面倾斜角度、核心大小、盘面厚度、贴图映射）
只有在游戏里才看得出来，而每次改模型都开一次游戏成本很高。这个脚本用纯标准库把
模型 JSON 按原版的规则做正交投影 + 平面着色 + 贴图采样（cutout），直接给出 PNG 预览。

用法：
    python tools/preview_black_hole_model.py [模型路径] [输出路径]

默认预览 `black_hole.json`，输出到 build/preview/black_hole_model.png，
包含三个视角：GUI（display.gui 的旋转）、侧视（再绕 Y 55°）、四分之三视（绕 Y 35°）。
"""

import json
import math
import os
import struct
import sys
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_MODEL = os.path.join(
    ROOT, "src", "main", "resources", "assets", "habitrain_skins",
    "models", "item", "skins", "grenade", "black_hole.json")
DEFAULT_OUT = os.path.join(ROOT, "build", "preview", "black_hole_model.png")

PANEL = 300          # 每个视角的画布边长
SUBDIV = 16          # 每个面细分成的格数（越高越接近贴图细节：cutout 的边缘越平滑）
# 原版的面亮度（shade）：上 1.0 / 下 0.5 / 南北 0.8 / 东西 0.6
FACE_SHADE = {"up": 1.0, "down": 0.5, "north": 0.8, "south": 0.8, "east": 0.6, "west": 0.6}
FACE_NORMAL = {"up": (0, 1, 0), "down": (0, -1, 0), "north": (0, 0, -1),
               "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}
# 每个面内 (u, v) 对应的模型轴：u 沿第一个轴，v 沿第二个轴（与 JSON 里的 uv 同序）
FACE_AXES = {"up": (0, 2), "down": (0, 2), "north": (0, 1), "south": (0, 1),
             "east": (2, 1), "west": (2, 1)}
# 面所在的那个固定轴，以及它取 box 的哪一端（min / max）
FACE_FIXED = {"north": (2, "min"), "south": (2, "max"), "west": (0, "min"),
              "east": (0, "max"), "up": (1, "max"), "down": (1, "min")}


# ── PNG ───────────────────────────────────────────────────────────
def read_png(path):
    data = open(path, "rb").read()
    assert data[:8] == b"\x89PNG\r\n\x1a\n", path
    pos, width, height, idat = 8, None, None, b""
    while pos < len(data):
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        tag = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + length]
        if tag == b"IHDR":
            width, height, depth, color = struct.unpack(">IIBB", body[:10])
            assert depth == 8 and color == 6, "只支持 8bit RGBA"
        elif tag == b"IDAT":
            idat += body
        pos += 12 + length
    raw = zlib.decompress(idat)
    stride = width * 4
    rows, prev = [], bytearray(stride)
    for y in range(height):
        filt = raw[y * (stride + 1)]
        line = bytearray(raw[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        if filt == 1:
            for i in range(4, stride):
                line[i] = (line[i] + line[i - 4]) & 255
        elif filt == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 255
        elif filt == 3:
            for i in range(stride):
                a = line[i - 4] if i >= 4 else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 255
        elif filt == 4:
            for i in range(stride):
                a = line[i - 4] if i >= 4 else 0
                b = prev[i]
                c = prev[i - 4] if i >= 4 else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 255
        rows.append(bytes(line))
        prev = line
    return width, height, rows


def write_png(path, width, height, pixels):
    raw = bytearray()
    for y in range(height):
        raw.append(0)
        for x in range(width):
            r, g, b, a = pixels[y * width + x]
            raw += bytes((int(r) & 255, int(g) & 255, int(b) & 255, int(a) & 255))

    def chunk(tag, body):
        return struct.pack(">I", len(body)) + tag + body + struct.pack(">I", zlib.crc32(tag + body) & 0xFFFFFFFF)

    blob = (b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "wb").write(blob)


# ── 几何 ──────────────────────────────────────────────────────────
def rotate(point, origin, axis, degrees):
    """围绕过 origin 的坐标轴旋转（与模型 JSON 的 rotation 语义一致）。"""
    if degrees == 0:
        return point
    x, y, z = (point[i] - origin[i] for i in range(3))
    rad = math.radians(degrees)
    cos, sin = math.cos(rad), math.sin(rad)
    if axis == "x":
        y, z = y * cos - z * sin, y * sin + z * cos
    elif axis == "y":
        x, z = x * cos + z * sin, -x * sin + z * cos
    else:
        x, y = x * cos - y * sin, x * sin + y * cos
    return (x + origin[0], y + origin[1], z + origin[2])


def face_vertices(box_from, box_to, face):
    lo, hi = box_from, box_to
    def corner(fx, fy, fz):
        return (hi[0] if fx else lo[0], hi[1] if fy else lo[1], hi[2] if fz else lo[2])
    return {
        "north": [corner(0, 0, 0), corner(1, 0, 0), corner(1, 1, 0), corner(0, 1, 0)],
        "south": [corner(0, 0, 1), corner(1, 0, 1), corner(1, 1, 1), corner(0, 1, 1)],
        "west": [corner(0, 0, 1), corner(0, 0, 0), corner(0, 1, 0), corner(0, 1, 1)],
        "east": [corner(1, 0, 0), corner(1, 0, 1), corner(1, 1, 1), corner(1, 1, 0)],
        "up": [corner(0, 1, 1), corner(1, 1, 1), corner(1, 1, 0), corner(0, 1, 0)],
        "down": [corner(0, 0, 0), corner(1, 0, 0), corner(1, 0, 1), corner(0, 0, 1)],
    }[face]


def load_texture(reference, textures, resources, cache):
    if reference.startswith("#"):
        reference = textures.get(reference[1:], "")
    namespace, _, path = reference.partition(":")
    png_path = os.path.join(resources, "assets", namespace, "textures", path + ".png")
    if png_path not in cache:
        cache[png_path] = read_png(png_path)
    return cache[png_path]


def collect_faces(model, resources, extra_rotation):
    """把模型展开成“细分后的四边形”列表，每个四边形都带贴图采样点与亮度。

    关键：细分必须在**局部（未旋转）**的方块坐标里做，然后把每个顶点依次过
    元素 rotation、以及 display 的额外旋转，否则会出现“半旋转”的假形状。
    """
    textures = model.get("textures", {})
    cache = {}
    center = (8.0, 8.0, 8.0)
    quads = []

    for element in model.get("elements", []):
        box_from = [float(v) for v in element["from"]]
        box_to = [float(v) for v in element["to"]]
        element_rotation = element.get("rotation")

        def to_world(point):
            result = point
            if element_rotation:
                result = rotate(result, [float(v) for v in element_rotation["origin"]],
                                element_rotation["axis"], float(element_rotation["angle"]))
            result = rotate(result, center, "x", extra_rotation[0])
            return rotate(result, center, "y", extra_rotation[1])

        for face_name, face in element["faces"].items():
            texture = load_texture(face["texture"], textures, resources, cache)
            uv = [float(v) for v in face.get("uv", [0, 0, 16, 16])]
            axis_u, axis_v = FACE_AXES[face_name]
            axis_w, end = FACE_FIXED[face_name]
            low_u, high_u = box_from[axis_u], box_to[axis_u]
            low_v, high_v = box_from[axis_v], box_to[axis_v]
            fixed = box_to[axis_w] if end == "max" else box_from[axis_w]

            for i in range(SUBDIV):
                for j in range(SUBDIV):
                    fu0, fu1 = i / SUBDIV, (i + 1) / SUBDIV
                    fv0, fv1 = j / SUBDIV, (j + 1) / SUBDIV

                    def local(fu, fv):
                        point = [0.0, 0.0, 0.0]
                        point[axis_u] = low_u + (high_u - low_u) * fu
                        point[axis_v] = low_v + (high_v - low_v) * fv
                        point[axis_w] = fixed
                        return tuple(point)

                    corners = [to_world(local(fu0, fv0)), to_world(local(fu1, fv0)),
                               to_world(local(fu1, fv1)), to_world(local(fu0, fv1))]
                    quads.append({
                        "corners": corners,
                        "depth": sum(p[2] for p in corners) / 4.0,
                        "sample_u": uv[0] + (uv[2] - uv[0]) * ((fu0 + fu1) / 2.0),
                        "sample_v": uv[1] + (uv[3] - uv[1]) * ((fv0 + fv1) / 2.0),
                        "texture": texture,
                        "shade": FACE_SHADE[face_name],
                    })
    return quads


def draw_panel(quads, size):
    pixels = [(26, 22, 34, 255)] * (size * size)
    margin = 0.90
    scale = size * margin / 16.0
    offset = (size - 16.0 * scale) / 2.0

    def project(point):
        return (offset + point[0] * scale, size - (offset + point[1] * scale))

    quads = sorted(quads, key=lambda item: item["depth"])
    for quad in quads:
        width, height, rows = quad["texture"]
        tx = min(width - 1, max(0, int(quad["sample_u"] / 16.0 * width)))
        ty = min(height - 1, max(0, int(quad["sample_v"] / 16.0 * height)))
        r, g, b, a = rows[ty][tx * 4:tx * 4 + 4]
        if a < 128:
            continue
        shade = quad["shade"]
        color = (int(r * shade), int(g * shade), int(b * shade), 255)
        fill_polygon(pixels, size, [project(p) for p in quad["corners"]], color)
    return pixels


def fill_polygon(pixels, size, polygon, color):
    ys = [p[1] for p in polygon]
    y0, y1 = max(0, int(min(ys))), min(size - 1, int(max(ys)) + 1)
    for y in range(y0, y1 + 1):
        xs = []
        for i in range(len(polygon)):
            (x1, y1_), (x2, y2_) = polygon[i], polygon[(i + 1) % len(polygon)]
            if (y1_ <= y < y2_) or (y2_ <= y < y1_):
                t = (y - y1_) / (y2_ - y1_)
                xs.append(x1 + (x2 - x1) * t)
        if len(xs) < 2:
            continue
        xs.sort()
        for x in range(max(0, int(xs[0])), min(size - 1, int(xs[-1])) + 1):
            pixels[y * size + x] = color


def main():
    model_path = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_MODEL
    out_path = sys.argv[2] if len(sys.argv) > 2 else DEFAULT_OUT
    resources = os.path.join(ROOT, "src", "main", "resources")
    model = json.load(open(model_path, encoding="utf-8"))

    display = model.get("display", {})
    gui = display.get("gui", {}).get("rotation", [0, 0, 0])
    panels = [
        ("GUI (display.gui)", (float(gui[0]), float(gui[1]))),
        ("侧视 (再绕 Y 55°)", (float(gui[0]), float(gui[1]) + 55.0)),
        ("四分之三 (再绕 Y 35°)", (float(gui[0]), float(gui[1]) + 35.0)),
    ]

    total_width = PANEL * len(panels) + 8 * (len(panels) - 1)
    canvas = [(16, 14, 20, 255)] * (total_width * PANEL)
    for index, (_, rotation) in enumerate(panels):
        faces = collect_faces(model, resources, rotation)
        panel = draw_panel(faces, PANEL)
        x_offset = index * (PANEL + 8)
        for y in range(PANEL):
            for x in range(PANEL):
                canvas[y * total_width + x_offset + x] = panel[y * PANEL + x]

    write_png(out_path, total_width, PANEL, canvas)
    print(f"预览已生成：{out_path}")
    print("视角（左→右）：" + " | ".join(title for title, _ in panels))


if __name__ == "__main__":
    main()
