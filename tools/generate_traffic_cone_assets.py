#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成原版像素风路障帽。几何、贴图与 display.head 是预览器的唯一数据源。

12 层方盒组成四棱锥；每层 1 模型单位，对齐 32×32 图集中的一行像素。
橙色塑料薄底座下面保留深色橡胶边，两条暖白警示带连续绕过四面与台阶顶面。
仅依赖标准库。运行：python tools/generate_traffic_cone_assets.py
"""
import json
from pathlib import Path
from generate_spring_hat_assets import write_png

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/habitrain_skins'
HEAD_TOP = BASE_BOTTOM = 8.0
BASE_TOP = CONE_BOTTOM = 9.0
BASE_HALF = 5.0
CONE_TOP = 21.0
CONE_BOTTOM_HALF = 4.25
CONE_TOP_HALF = 0.375
CONE_LAYERS = 12
ITEM_OFFSET = -6.5
HEAD_SCALE = 1.6
HEAD_TY = 16 * (0.4 - ITEM_OFFSET / 10)
TEXTURE_SIZE = 32
# 从底部开始编号；带宽两层，轮廓和色带都严格对齐。
WHITE_LAYERS = {3, 4, 8, 9}
ORANGE = (235, 107, 34)
ORANGE_LIGHT = (247, 132, 49)
ORANGE_DARK = (210, 85, 24)
WHITE = (239, 235, 213)
WHITE_LIGHT = (250, 247, 229)
WHITE_DARK = (219, 215, 195)
RUBBER = (58, 55, 51)
# 图集像素坐标，写入 JSON 时统一乘以 16/32。
TILES = {'orange': (0, 16, 12, 28), 'white': (16, 16, 28, 28),
         'rubber': (16, 0, 28, 12), 'rim': (0, 28, 12, 30)}


def build_texture():
    pixels = [(*ORANGE, 255)] * (TEXTURE_SIZE ** 2)
    def put(x, y, color):
        pixels[y * TEXTURE_SIZE + x] = (*color, 255)
    # 低对比、稀疏像素斑块，不使用渐变或有序噪点。
    def plastic(x, y, white=False):
        main, light, dark = (WHITE, WHITE_LIGHT, WHITE_DARK) if white else (ORANGE, ORANGE_LIGHT, ORANGE_DARK)
        if (x, y) in {(2, 2), (3, 2), (7, 6), (8, 6), (5, 10)}:
            return light
        if (x, y) in {(8, 3), (9, 3), (3, 8)}:
            return dark
        return main
    for y in range(12):
        for x in range(12):
            put(x, y, plastic(x, y, 11 - y in WHITE_LAYERS))
    for name, (x0, y0, x1, y1) in TILES.items():
        for y in range(y0, y1):
            for x in range(x0, x1):
                u, v = x - x0, y - y0
                if name == 'rubber':
                    color = (72, 68, 62) if (u + 3*v) % 13 == 0 else RUBBER
                elif name == 'rim':
                    color = ORANGE_LIGHT if v == 0 else ORANGE_DARK
                else:
                    color = plastic(u, v, name == 'white')
                put(x, y, color)
    return TEXTURE_SIZE, TEXTURE_SIZE, pixels


def face(rect):
    return {'texture': '#atlas', 'uv': [round(v / 2, 4) for v in rect]}


def top_uv(tile, half):
    x0, y0, x1, y1 = TILES[tile]
    cx, cy = (x0+x1)/2, (y0+y1)/2
    return (cx-half, cy-half, cx+half, cy+half)


def box(half, bottom, top, side, upper, lower=None):
    faces = {direction: face(side) for direction in ('north', 'south', 'east', 'west')}
    faces['up'] = face(upper)
    if lower is not None:
        faces['down'] = face(lower)
    return {'from': [round(8-half, 4), round(bottom+ITEM_OFFSET, 4), round(8-half, 4)],
            'to': [round(8+half, 4), round(top+ITEM_OFFSET, 4), round(8+half, 4)], 'faces': faces}


def build_model():
    elements = [
        box(BASE_HALF, BASE_BOTTOM, BASE_BOTTOM+0.25, (16, 0, 26, 1),
            top_uv('rubber', BASE_HALF), top_uv('rubber', BASE_HALF)),
        box(BASE_HALF, BASE_BOTTOM+0.25, BASE_TOP, TILES['rim'], top_uv('orange', BASE_HALF)),
    ]
    for index in range(CONE_LAYERS):
        half = CONE_BOTTOM_HALF + (CONE_TOP_HALF-CONE_BOTTOM_HALF)*index/(CONE_LAYERS-1)
        v = CONE_LAYERS-1-index
        # 顶面只使用当前材质，避免整条色带映射到窄台阶而出现横向杂线。
        elements.append(box(half, CONE_BOTTOM+index, CONE_BOTTOM+index+1,
                            (6-half, v, 6+half, v+1),
                            top_uv('white' if index in WHITE_LAYERS else 'orange', half)))
    return {
        'credit': '路障：由 tools/generate_traffic_cone_assets.py 生成',
        'ambientocclusion': False, 'gui_light': 'side',
        'textures': {'particle': 'habitrain_skins:item/skins/hat/traffic_cone',
                     'atlas': 'habitrain_skins:item/skins/hat/traffic_cone'},
        'display': {
            'head': {'rotation': [0, 0, 0], 'translation': [0, HEAD_TY, 0], 'scale': [HEAD_SCALE]*3},
            'gui': {'rotation': [20, 35, 0], 'translation': [0, 0, 0], 'scale': [0.9]*3},
            'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [1]*3},
            'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.5]*3},
            'thirdperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 3, 1], 'scale': [0.55]*3},
            'thirdperson_lefthand': {'rotation': [0, 0, 0], 'translation': [0, 3, 1], 'scale': [0.55]*3},
            'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68]*3},
            'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68]*3},
        }, 'elements': elements,
    }


def main():
    model = build_model()
    model_path = ASSETS / 'models/item/skins/hat/traffic_cone.json'
    model_path.write_text(json.dumps(model, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
    width, height, pixels = build_texture()
    write_png(str(ASSETS / 'textures/item/skins/hat/traffic_cone.png'), width, height, pixels)
    print(f'Traffic cone: {len(model["elements"])} elements, {width}x{height} atlas, head base y={BASE_BOTTOM}')


if __name__ == '__main__':
    main()
