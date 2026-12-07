#!/usr/bin/env python3
"""Rasterize the shipped 3D mesh/atlas and Java-exported wrist animation.

Outputs under 临时: 爪子刀预览.png, 爪子刀对照.png, 爪子刀动画.png, 爪子刀动作.gif.
Run ./gradlew test first to export production matrices. This offline wrist preview
supplements the real-client smoke screenshots, including both hands and views.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
MODEL_PATH = ROOT / "src/main/resources/assets/habitrain_skins/models/item/skins/knife/emerald_claw.json"
TEXTURE_PATH = ROOT / "src/main/resources/assets/habitrain_skins/textures/item/skins/knife/emerald_claw.png"
REFERENCE = ROOT.parent / "临时/参考图.png"
OUT = ROOT.parent / "临时"

REFERENCE_ROTATION = -57.0      # makes the reference blade axis exactly upright
REFERENCE_BACKGROUND = (40, 40, 40)
BACKGROUND = (34, 36, 35)

# ── vanilla face tables ─────────────────────────────────────────────────────
MIN_X, MIN_Y, MIN_Z, MAX_X, MAX_Y, MAX_Z = range(6)
FACES = {
    "down":  [(MIN_X, MIN_Y, MAX_Z), (MIN_X, MIN_Y, MIN_Z), (MAX_X, MIN_Y, MIN_Z), (MAX_X, MIN_Y, MAX_Z)],
    "up":    [(MIN_X, MAX_Y, MIN_Z), (MIN_X, MAX_Y, MAX_Z), (MAX_X, MAX_Y, MAX_Z), (MAX_X, MAX_Y, MIN_Z)],
    "north": [(MAX_X, MAX_Y, MIN_Z), (MAX_X, MIN_Y, MIN_Z), (MIN_X, MIN_Y, MIN_Z), (MIN_X, MAX_Y, MIN_Z)],
    "south": [(MIN_X, MAX_Y, MAX_Z), (MIN_X, MIN_Y, MAX_Z), (MAX_X, MIN_Y, MAX_Z), (MAX_X, MAX_Y, MAX_Z)],
    "west":  [(MIN_X, MAX_Y, MIN_Z), (MIN_X, MIN_Y, MIN_Z), (MIN_X, MIN_Y, MAX_Z), (MIN_X, MAX_Y, MAX_Z)],
    "east":  [(MAX_X, MAX_Y, MAX_Z), (MAX_X, MIN_Y, MAX_Z), (MAX_X, MIN_Y, MIN_Z), (MAX_X, MAX_Y, MIN_Z)],
}
# BlockFaceUV#getU/getV at rotation 0: index -> (u slot, v slot).
UV_SLOT = [(0, 1), (0, 3), (2, 3), (2, 1)]
DIFFUSE = {"down": .50, "up": 1.00, "north": .80, "south": .80, "west": .60, "east": .60}

ATLAS = 256
model = json.loads(MODEL_PATH.read_text(encoding="utf-8"))
texture = np.asarray(Image.open(TEXTURE_PATH).convert("RGBA")).astype(float) / 255.0


def face_quads():
    """Exactly the shipped continuous mesh and UVs; normals are geometric."""
    mesh=json.loads((ROOT / "src/main/resources/assets/habitrain_skins/geometry/emerald_claw.json").read_text())
    out=[]
    for face in mesh["quads"]:
        data=np.array(face["vertices"],float)
        p=data[:,:3]
        n=np.cross(p[1]-p[0],p[2]-p[0]); n/=np.linalg.norm(n)
        shade=.58+.30*abs(n[2])+.12*max(0,n[1])
        out.append((p,data[:,3:]*ATLAS/16,shade))
    return out


QUADS = face_quads()


def rot_x(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0, 0], [0, c, -s, 0], [0, s, c, 0], [0, 0, 0, 1]], float)


def rot_y(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s, 0], [0, 1, 0, 0], [-s, 0, c, 0], [0, 0, 0, 1]], float)


def rot_z(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0, 0], [s, c, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]], float)


def translate(x, y, z):
    m = np.eye(4)
    m[:3, 3] = (x, y, z)
    return m


def sample(u, v):
    """Nearest texel lookup, matching Minecraft's crisp item pixels."""
    x = np.clip(np.floor(u), 0, ATLAS - 1).astype(int)
    y = np.clip(np.floor(v), 0, ATLAS - 1).astype(int)
    return texture[y, x]


def render(matrix, size, scale, centre_depth=True):
    """Orthographic z-buffered render. `matrix` maps model units to view space."""
    height, width = size
    colour = np.zeros((height, width, 4), float)
    depth = np.full((height, width), -1e9)
    screen, uvs, shades, view_z = [], [], [], []
    for points, uv, shade in QUADS:
        view = (np.hstack([points, np.ones((4, 1))]) @ matrix.T)[:, :3]
        origin = (view - np.array([8.0, 8.0, 8.0])) if centre_depth else view
        screen.append(np.stack([origin[:, 0] * scale + width / 2,
                                height / 2 - origin[:, 1] * scale], 1))
        view_z.append(origin[:, 2])
        uvs.append(uv)
        shades.append(shade)
    # Painter's order first keeps coplanar overlaps stable; the z-buffer still resolves
    # the rest, which matters for the 20+ grip slices that touch each other.
    for i in sorted(range(len(QUADS)), key=lambda index: view_z[index].mean()):
        quad, uv, shade = screen[i], uvs[i], shades[i]
        area = ((quad[1, 0] - quad[0, 0]) * (quad[2, 1] - quad[0, 1])
                - (quad[2, 0] - quad[0, 0]) * (quad[1, 1] - quad[0, 1]))
        if area >= 0:
            continue                      # back-facing
        plane = view_z[i]
        for tri in ((0, 1, 2), (0, 2, 3)):
            _triangle(colour, depth, quad[list(tri)], uv[list(tri)], plane[list(tri)], shade)
    return colour


def _triangle(colour, depth, points, uv, z, shade):
    height, width = depth.shape
    x0 = max(0, int(np.floor(points[:, 0].min())))
    x1 = min(width - 1, int(np.ceil(points[:, 0].max())))
    y0 = max(0, int(np.floor(points[:, 1].min())))
    y1 = min(height - 1, int(np.ceil(points[:, 1].max())))
    if x1 < x0 or y1 < y0:
        return
    xs, ys = np.meshgrid(np.arange(x0, x1 + 1) + .5, np.arange(y0, y1 + 1) + .5)
    ax, ay = points[0]
    bx, by = points[1]
    cx, cy = points[2]
    denominator = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy)
    if abs(denominator) < 1e-9:
        return
    w0 = ((by - cy) * (xs - cx) + (cx - bx) * (ys - cy)) / denominator
    w1 = ((cy - ay) * (xs - cx) + (ax - cx) * (ys - cy)) / denominator
    w2 = 1 - w0 - w1
    inside = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
    if not inside.any():
        return
    zz = w0 * z[0] + w1 * z[1] + w2 * z[2]
    window = depth[y0:y1 + 1, x0:x1 + 1]
    take = inside & (zz > window)
    if not take.any():
        return
    u = w0 * uv[0, 0] + w1 * uv[1, 0] + w2 * uv[2, 0]
    v = w0 * uv[0, 1] + w1 * uv[1, 1] + w2 * uv[2, 1]
    texel = sample(u, v)
    source = np.zeros_like(texel)
    source[..., :3] = texel[..., :3] * shade
    source[..., 3] = texel[..., 3]
    window[take] = zz[take]
    target = colour[y0:y1 + 1, x0:x1 + 1]
    alpha = source[..., 3:4]
    target[take] = source[take] * alpha[take] + target[take] * (1 - alpha[take])


def view_matrix(yaw, pitch):
    return translate(8,8,8) @ rot_x(math.radians(pitch)) @ rot_y(math.radians(yaw)) @ translate(-8,-8,-8)


def flatten(colour):
    rgb = colour[..., :3] * colour[..., 3:4] + np.array(BACKGROUND) / 255.0 * (1 - colour[..., 3:4])
    return Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8), "RGB")


def model_bounds(matrix, scale):
    points = np.vstack([np.hstack([p, np.ones((4, 1))]) @ matrix.T for p, _, _ in QUADS])
    xs = points[:, 0] * scale
    ys = points[:, 1] * scale
    return xs.min(), ys.min(), xs.max(), ys.max()


def reference_blade_up():
    image = Image.open(REFERENCE).convert("RGB")
    rotated = image.rotate(REFERENCE_ROTATION, resample=Image.BICUBIC,
                           fillcolor=REFERENCE_BACKGROUND, expand=True)
    array = np.asarray(rotated).astype(float)
    solid = np.abs(array - np.array(REFERENCE_BACKGROUND, float)).sum(axis=2) > 120
    ys, xs = np.nonzero(solid)
    return rotated.crop((xs.min(), ys.min(), xs.max() + 1, ys.max() + 1))


def silhouette(colour):
    return colour[..., 3] > .35


def main():
    from PIL import ImageFont
    font=ImageFont.load_default(size=20)
    small=ImageFont.load_default(size=15)
    sheet=Image.new("RGB",(1500,750),BACKGROUND)
    d=ImageDraw.Draw(sheet)
    d.text((36,28),"EMERALD CLAW / PIXEL MODEL",font=font,fill=(161,249,204))
    for i,(yaw,label) in enumerate([(0,"REFERENCE PROFILE"),(40,"BEVEL + FINGER GROOVES"),(78,"SOLID CROSS SECTION")]):
        picture=flatten(render(view_matrix(yaw,0),(650,500),37))
        sheet.paste(picture,(500*i,70))
        d.text((500*i+45,706),label,font=small,fill=(159,181,170))
    sheet.save(OUT/"爪子刀预览.png")

    if REFERENCE.exists():
        ref=reference_blade_up()
        scale=ref.height/16
        probe=render(view_matrix(0,0),(700,420),scale)
        ys,xs=np.nonzero(silhouette(probe))
        framed=probe[ys.min():ys.max()+1,xs.min():xs.max()+1]
        model_image=flatten(framed)
        board=Image.new("RGB",(840,ref.height+94),BACKGROUND)
        bd=ImageDraw.Draw(board)
        for i,(im,label) in enumerate([(ref,"REFERENCE"),(model_image,"SHIPPED 3D MESH"),
                                       (flatten(render(view_matrix(38,0),(ref.height,230),scale)),"THREE QUARTER")]):
            board.paste(im,(i*280+(280-im.width)//2,52))
            bd.text((i*280+25,18),label,font=small,fill=(161,249,204))
        board.save(OUT/"爪子刀对照.png")

    motion_path=ROOT/"build/preview/claw-motion.json"
    if motion_path.exists() and "--static" not in sys.argv:
        matrices=json.loads(motion_path.read_text())
        pictures=[]
        draw_frames=104  # (DRAW_TICKS + 2) * four interpolated samples
        for i,values in enumerate(matrices):
            # JOML column-major block coordinates -> model units, same ItemRenderer centring.
            m=np.array(values).reshape(4,4).T
            m[:3,3]*=16
            m=translate(8-(9.85-8),8-(5.70-8),8)@m
            frame=flatten(render(m,(480,480),15))
            fd=ImageDraw.Draw(frame)
            t=i/4 if i<draw_frames else (i-draw_frames)/4
            label=("DRAW / RAISE" if t<9 else "DRAW / RING CATCH" if t<18 else "LOW GUARD") if i<draw_frames else (
                "UPWARD CUT" if t<11 else "RECOVER" if t<19 else "INSPECTION / RING CATCH" if t<38
                else "HELD INSPECTION" if t<118 else "RETURN TO GUARD")
            fd.text((20,20),label,font=font,fill=(161,249,204))
            fd.text((20,448),f"{t/20:.2f} s / production Java transforms",font=small,fill=(155,173,163))
            pictures.append(frame)
        pictures[0].save(OUT/"爪子刀动作.gif",save_all=True,append_images=pictures[1:],duration=[10,10,10,20]*(len(pictures)//4),loop=0)
        grid=Image.new("RGB",(480*4,480*3),BACKGROUND)
        for i,k in enumerate([0,28,60,96,104,128,156,200,240,260,440,len(pictures)-1]):
            grid.paste(pictures[k],((i%4)*480,(i//4)*480))
        grid.save(OUT/"爪子刀动画.png")
    print(f"Rendered {len(QUADS)} shipped mesh faces to {OUT}")


if __name__=="__main__":main()
