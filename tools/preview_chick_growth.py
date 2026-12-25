#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""离线渲染「成长小鸡」四阶段多视角对比图（正/侧/背/3/4/GUI，带 8×8 玩家头部参考）。

每行对应一个阶段（阶段 1..4），每行 5 栏依次为：
  1. GUI 物品视图（display.gui）
  2. 正面佩戴（玩家朝向镜头，核对脸部/蛋斑/嘴/脚/缩放比例）
  3. 侧面佩戴（核对头部比例、呆毛/鸡冠前后阶梯、翅膀与尾巴）
  4. 背面佩戴（核对背影、尾巴与两侧对称性）
  5. 前 3/4 佩戴（核对头顶贴合度、立体层次与整体观感）

运行：python3 tools/preview_chick_growth.py [out.png]
"""
import json
import sys
from pathlib import Path
import preview_black_hole_model as raster
import preview_newbie_sign as pns

ROOT = Path(__file__).resolve().parents[1]
MODELS_DIR = ROOT / "src/main/resources/assets/habitrain_skins/models/item/skins/hat"


def render_row(stage_idx):
    model_path = MODELS_DIR / f"chick_growth_stage_{stage_idx}.json"
    model = json.loads(model_path.read_text(encoding="utf-8"))
    gui_q = pns.model_quads(model, False)
    worn = pns.model_quads(model, True) + pns.head_quads()

    # 相机在 +Z 望向 -Z：
    #   yaw=180 -> 玩家正面 (-Z) 朝向镜头
    #   yaw=90  -> 玩家右侧 (-X) 朝向镜头（喙指向左侧，与参考三视图中栏方向完全一致！）
    #   yaw=0   -> 玩家背面 (+Z) 朝向镜头
    #   yaw=146, pitch=18 -> 前 3/4 英雄视角
    return [
        pns.draw(gui_q, 0, 0, 24.0, 0.0),
        pns.draw(worn, 180, 0, 17.5, 9.8),
        pns.draw(worn, 90, 0, 17.5, 9.8),
        pns.draw(worn, 0, 0, 17.5, 9.8),
        pns.draw(worn, 146, 18, 17.0, 9.8),
    ]


def main():
    size = pns.SIZE
    gap = 10
    rows = [render_row(i) for i in range(4)]
    cols = len(rows[0])
    width = size * cols + gap * (cols - 1)
    height = size * len(rows) + gap * (len(rows) - 1)
    pixels = [(20, 24, 28, 255)] * (width * height)

    for r_idx, panels in enumerate(rows):
        y_off = r_idx * (size + gap)
        for c_idx, panel in enumerate(panels):
            x_off = c_idx * (size + gap)
            for y in range(size):
                dst = (y_off + y) * width + x_off
                src = y * size
                pixels[dst:dst + size] = panel[src:src + size]

    out = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "build/preview/chick_growth_all_stages.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    raster.write_png(str(out), width, height, pixels)
    print(f"Preview written: {out} ({width}x{height})")


if __name__ == "__main__":
    main()
