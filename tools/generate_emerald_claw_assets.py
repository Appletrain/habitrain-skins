#!/usr/bin/env python3
"""Generate the Emerald Claw pixel model, matching mesh, atlas and particle.

The original measured outline is quantized into cuboids in claw_mesh.py. The
shipping mesh and vanilla JSON fallback share those cuboids. The 256px atlas
stores nearest-neighbour enlarged 32px pixel art; UVs still use 0..16.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from claw_mesh import generate_mesh

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/habitrain_skins"
MODEL = ASSETS / "models/item/skins/knife"
TEXTURE = ASSETS / "textures/item/skins/knife/emerald_claw.png"
PARTICLE = ASSETS / "textures/particle/emerald_shard.png"
PARTICLE_JSON = ASSETS / "particles/emerald_shard.json"

ATLAS = 256                 # square atlas edge, in texels
SOURCE_PIXEL = ATLAS // 32  # one hard-edged source pixel spans 8 atlas texels
SHIFT_X = 5.15              # centres the reference silhouette inside 0..16
ELEMENTS = []

# ── atlas regions: (x, y, width, height) ────────────────────────────────────
REGION = {
    "blade": (0, 0, 256, 112),       # u = cutting edge -> spine, v = tip -> base
    "grip": (0, 112, 128, 128),      # charcoal checker pixels
    "rail": (128, 112, 32, 128),     # dark grip edge pixels
    "steel": (160, 112, 96, 64),     # guard / ricasso
    "dark": (160, 176, 96, 64),      # choil, pins, shadow
    "ring": (0, 240, 192, 16),       # two-tone emerald band
    "rim": (192, 240, 64, 16),       # pale mint highlight
}

# ── sprite coordinates used by the pixel cuboids ──
def const(name, u=.5, v=.5):
    rx, ry, rw, rh = REGION[name]
    # Constant UVs must sit inside a colour block. The ring's old u=.5
    # landed at atlas x=96, exactly between dark green and mint. Perspective
    # interpolation could round to either side and speckle the whole face.
    # Use source-pixel centres so the colour also survives atlas mipmaps.
    def centre(start, size, fraction):
        cell = min(size // SOURCE_PIXEL - 1,
                   max(0, math.floor(fraction * size / SOURCE_PIXEL)))
        return start + (cell + .5) * SOURCE_PIXEL

    fu, fv = centre(rx, rw, u), centre(ry, rh, v)
    return lambda *_: (fu, fv)



# ── vanilla cuboid fallback, shared with the shipped mesh ──
def box(x0, y0, z0, x1, y1, z1, us, uw=None, uu=None, shade=True):
    """One six-faced cuboid with the vanilla u/v corner order for every face.

    `us(x, y)` textures the north/south faces (the flat faces of blade and grip),
    `uw(z, y)` the west/east ones and `uu(x, z)` the top/bottom ones (they default
    to `us`). Every face uses the same hard-edged sprite coordinates as the mesh.

    All helpers return atlas *texels*; the model format counts 0..16 across the
    whole sprite, so a texel becomes `texel / 16` (ATLAS = 256 texels = 16 units).
    """
    if uw is None:
        uw = const("dark")
    if uu is None:
        uu = us
    face = lambda fn, a0, b0, a1, b1: [
        round(fn(a0, b0)[0] * 16.0 / ATLAS, 4), round(fn(a0, b0)[1] * 16.0 / ATLAS, 4),
        round(fn(a1, b1)[0] * 16.0 / ATLAS, 4), round(fn(a1, b1)[1] * 16.0 / ATLAS, 4)]
    element = {
        "from": [round(x0, 4), round(y0, 4), round(z0, 4)],
        "to": [round(x1, 4), round(y1, 4), round(z1, 4)],
        "faces": {
            "north": {"texture": "#atlas", "uv": face(us, x1, y1, x0, y0)},
            "south": {"texture": "#atlas", "uv": face(us, x0, y1, x1, y0)},
            "west": {"texture": "#atlas", "uv": face(uw, z0, y1, z1, y0)},
            "east": {"texture": "#atlas", "uv": face(uw, z1, y1, z0, y0)},
            "up": {"texture": "#atlas", "uv": face(uu, x0, z0, x1, z1)},
            "down": {"texture": "#atlas", "uv": face(uu, x0, z1, x1, z0)},
        },
    }
    if not shade:
        element["shade"] = False
    ELEMENTS.append(element)
    return element



# ── pixel atlas ──
def build_texture():
    # Work at a true 32x32 pixel-art resolution, then enlarge without blending.
    pixels = np.zeros((32, 32, 4), dtype=np.uint8)
    for y in range(14):
        for x in range(32):
            if x < 2:
                colour = (231, 255, 239)
            elif x < 6:
                colour = (159, 239, 202)
            elif x < 13:
                colour = (69, 205, 141)
            elif x < 23:
                colour = (28, 152, 100)
            elif x < 29:
                colour = (14, 91, 65)
            else:
                colour = (75, 217, 153)
            # Small square glints recall emerald facets without a smooth gradient.
            if 6 <= x < 23 and (x - 2 * y) % 11 == 0:
                colour = (106, 228, 170)
            if x > 10 and (x + y) % 13 == 0:
                colour = (20, 114, 78)
            pixels[y, x] = (*colour, 255)
    for y in range(14, 30):
        for x in range(16):
            shade = (x // 2 + y // 2) % 3
            pixels[y, x] = ((52, 59, 61), (66, 73, 74),
                            (79, 86, 84))[shade] + (255,)
        for x in range(16, 20):
            pixels[y, x] = ((98, 105, 103) if y % 3 else
                            (52, 58, 58)) + (255,)
    for y in range(14, 22):
        for x in range(20, 32):
            pixels[y, x] = ((150, 160, 154) if (x + y) % 5 == 0 else
                            (111, 122, 119)) + (255,)
    pixels[22:30, 20:32] = (29, 34, 35, 255)
    for x in range(24):
        pixels[30, x] = (132, 233, 180, 255) if x % 6 < 2 else (39, 149, 103, 255)
        pixels[31, x] = (26, 128, 86, 255)
    pixels[30:32, 24:32] = (192, 248, 216, 255)
    TEXTURE.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(pixels, "RGBA").resize((ATLAS, ATLAS),
                                             Image.Resampling.NEAREST).save(TEXTURE)
    build_shard_particle()


def build_shard_particle():
    """命中迸发的碎晶贴图：一颗带亮芯的锥形翠玉碎片，四边全透明。"""
    size = 32
    px, py = np.mgrid[0:size, 0:size]
    nx = (px + .5 - size / 2) / (size / 2)
    ny = (py + .5 - size / 2) / (size / 2)
    taper = np.abs(ny)
    half = .34 * np.clip(1 - taper * taper, 0, 1) ** .55          # 两端收成尖
    core = np.clip(1 - np.abs(nx) / np.maximum(half, 1e-3), 0, 1)  # 中心亮芯
    alpha = np.clip((half - np.abs(nx)) / .12 + .30, 0, 1)
    alpha *= np.clip(1 - taper ** 3, 0, 1)
    deep = np.array([26., 190., 118.])
    mint = np.array([226., 255., 242.])
    colour = deep[None, None, :] + (mint - deep)[None, None, :] * (core ** 1.4)[:, :, None]
    rgba = np.dstack([np.clip(colour, 0, 255), alpha * 255])
    out = PARTICLE
    out.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(rgba.astype(np.uint8), "RGBA").save(out)


# ── assembly ────────────────────────────────────────────────────────────────
DISPLAY = {
    "gui": {"rotation": [16, -26, -6], "translation": [0, 0, 0], "scale": [1.0] * 3},
    "ground": {"rotation": [0, 0, -18], "translation": [0, 2, 0], "scale": [.62] * 3},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [.88] * 3},
    "thirdperson_righthand": {"rotation": [-26, 0, -16], "translation": [0., 1.2, 1.6],
                              "scale": [.88] * 3},
    "thirdperson_lefthand": {"rotation": [-26, 0, 16], "translation": [0., 1.2, 1.6],
                             "scale": [.88] * 3},
    "firstperson_righthand": {"rotation": [-14, -26, -18], "translation": [1., 1.6, 0.],
                              "scale": [.92] * 3},
    "firstperson_lefthand": {"rotation": [-14, 26, 18], "translation": [1., 1.6, 0.],
                             "scale": [.92] * 3},
}


def generate():
    ELEMENTS.clear()
    build_texture()
    mesh = generate_mesh(sys.modules[__name__])
    geometry = ASSETS / "geometry/emerald_claw.json"
    geometry.parent.mkdir(parents=True, exist_ok=True)
    geometry.write_text(json.dumps(mesh, separators=(",", ":")) + "\n", encoding="utf-8")
    # Derive display translations from the real palm anchor, including ItemRenderer's
    # (-8,-8,-8) centring. ItemTransform mirrors Y/Z rotation and X translation itself.
    from scipy_free_rotation import rotation_xyz
    for context in ("thirdperson", "firstperson"):
        for hand in ("righthand", "lefthand"):
            left = hand == "lefthand"
            display = DISPLAY[context + "_" + hand]
            display["rotation"] = [-5, -28, -50] if context == "firstperson" else [-26, -12, -14]
            if context == "firstperson": display["scale"] = [.78]*3
            sign = -1 if left else 1
            rx,ry,rz=display["rotation"]
            rotation = rotation_xyz(rx,ry*sign,rz*sign)
            offset = rotation @ ((np.array(mesh["grip"])-8)*display["scale"][0])
            translation = np.array([0,-2,2])-offset
            translation[0] *= sign
            display["translation"] = [round(float(v),5) for v in translation]
    for index, element in enumerate(ELEMENTS):
        for key in ("from", "to"):
            for value in element[key]:
                if value < -.001 or value > 16.001:
                    raise ValueError(f"element {index} leaves the 0..16 canvas: {element[key]}")
    MODEL.mkdir(parents=True, exist_ok=True)
    model = {
        "credit": "翠影爪刃 / generated by tools/generate_emerald_claw_assets.py",
        "ambientocclusion": False,
        "gui_light": "side",
        "textures": {"atlas": "habitrain_skins:item/skins/knife/emerald_claw",
                     "particle": "habitrain_skins:item/skins/knife/emerald_claw"},
        "display": DISPLAY,
        "elements": ELEMENTS,
    }
    (MODEL / "emerald_claw.json").write_text(json.dumps(model, indent=2) + "\n",
                                             encoding="utf-8")
    (MODEL / "emerald_claw_in_hand.json").write_text(
        json.dumps({"parent": "habitrain_skins:item/skins/knife/emerald_claw"}, indent=2) + "\n",
        encoding="utf-8")
    PARTICLE_JSON.parent.mkdir(parents=True, exist_ok=True)
    PARTICLE_JSON.write_text(json.dumps(
        {"textures": ["habitrain_skins:emerald_shard"]}, indent=2) + "\n", encoding="utf-8")
    print(f"翠影爪刃: {len(ELEMENTS)} pixel cuboids, atlas {ATLAS}x{ATLAS}, "
          f"{len(mesh['quads'])} pixel quads, shard particle {PARTICLE.name}")


if __name__ == "__main__":
    generate()
