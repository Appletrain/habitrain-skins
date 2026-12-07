"""Build the Emerald Claw from Minecraft-sized cuboids and crisp pixel UVs.

The measured outline stays the same; half-unit rows turn its curves into a
deliberate stair-step silhouette. The shipped mesh and vanilla JSON fallback
are made from these exact same boxes, so inventory and held views agree.
"""

import math


BLADE = [(65, 246, 246), (74, 260, 272), (88, 281, 307),
         (106, 297, 332), (124, 311, 354), (142, 321, 373),
         (160, 326, 388), (178, 328, 398), (196, 331, 406),
         (214, 331, 412), (232, 333, 416), (250, 333, 419),
         (268, 333, 420), (280, 331, 421), (294, 327, 419),
         (301, 332, 399)]
GRIP = [(280, 399, 410), (290, 378, 426), (302, 322, 425),
        (312, 319, 418), (318, 321, 416), (326, 338, 413),
        (334, 347, 410), (342, 352, 409), (350, 354, 408),
        (358, 354, 408), (366, 351, 409), (374, 344, 411),
        (382, 335, 414), (388, 334, 415), (396, 338, 414),
        (404, 338, 412), (412, 336, 409), (420, 332, 407),
        (428, 327, 404), (436, 318, 401), (441, 313, 400),
        (448, 315, 397), (456, 314, 394), (464, 312, 391),
        (472, 306, 388), (480, 298, 385), (488, 292, 381),
        (497, 319, 376), (508, 325, 370), (522, 331, 362),
        (540, 331, 351), (558, 323, 339)]

# The same vertex and UV ordering used by vanilla BlockElementFace.
FACES = {
    "down": ((0, 1, 5), (0, 1, 2), (3, 1, 2), (3, 1, 5)),
    "up": ((0, 4, 2), (0, 4, 5), (3, 4, 5), (3, 4, 2)),
    "north": ((3, 4, 2), (3, 1, 2), (0, 1, 2), (0, 4, 2)),
    "south": ((0, 4, 5), (0, 1, 5), (3, 1, 5), (3, 4, 5)),
    "west": ((0, 4, 2), (0, 1, 2), (0, 1, 5), (0, 4, 5)),
    "east": ((3, 4, 5), (3, 1, 5), (3, 1, 2), (3, 4, 2)),
}
UV_SLOT = ((0, 1), (0, 3), (2, 3), (2, 1))


def outline(stations, g):
    """Convert the original measured silhouette to model coordinates."""
    return sorted(((590 - py) / 32.875, (left - 229) / 32.875 + g.SHIFT_X,
                   (right - 229) / 32.875 + g.SHIFT_X)
                  for py, left, right in stations)


def sample(rows, y):
    if y <= rows[0][0]:
        return rows[0][1:]
    for a, b in zip(rows, rows[1:]):
        if a[0] <= y <= b[0]:
            t = (y - a[0]) / (b[0] - a[0])
            return (a[1] + (b[1] - a[1]) * t,
                    a[2] + (b[2] - a[2]) * t)
    return rows[-1][1:]


def snap(value, unit=.5):
    return round(value / unit) * unit


def generate_mesh(g):
    parts = []

    def add(part, x0, y0, z0, x1, y1, z1, top, side):
        if x1 <= x0 or y1 <= y0 or z1 <= z0:
            return
        g.box(x0, y0, z0, x1, y1, z1, top, side, side)
        parts.append(part)

    def blade_uv(left, right):
        def uv(x, y):
            u = max(0, min(1, (x - left) / (right - left)))
            v = max(0, min(1, (16 - y) / 7))
            return .5 + 255 * u, .5 + 111 * v
        return uv

    blade = outline(BLADE, g)
    for row in range(14):
        y0 = 9 + row * .5
        y1 = y0 + .5
        left, right = sample(blade, (y0 + y1) / 2)
        left, right = snap(left), snap(right)
        if right <= left:
            right = left + .5
        uv = blade_uv(left, right)
        edge = min(left + .5, right)
        spine = max(edge, right - .5)
        add("blade", left, y0, 7.84, edge, y1, 8.16, uv,
            g.const("blade", .02, .5))
        add("blade", edge, y0, 7.60, spine, y1, 8.40, uv,
            g.const("blade", .55, .5))
        add("blade", spine, y0, 7.54, right, y1, 8.46, uv,
            g.const("blade", .96, .5))

    def grip_uv(x, y):
        return (1 + ((x - 7.5) * 22) % 126,
                113 + ((9 - y) * 19) % 126)

    grip = outline(GRIP, g)
    for row in range(13):
        y0 = 2.5 + row * .5
        y1 = y0 + .5
        left, right = sample(grip, (y0 + y1) / 2)
        left, right = snap(left), snap(right)
        if right <= left:
            right = left + .5
        add("grip", left, y0, 7.45, right, y1, 8.55,
            grip_uv, g.const("steel", .28, .45))
        # Three charcoal recesses keep the finger-groove rhythm from the source.
        if row in (2, 5, 9):
            x1 = min(right - .25, left + .75)
            for z0, z1 in ((7.40, 7.45), (8.55, 8.60)):
                add("groove", left + .25, y0 + .125, z0,
                    x1, y1 - .125, z1, g.const("dark", .3, .4),
                    g.const("dark", .3, .4))

    # Square metal collar at the blade root; the blade itself stays green.
    add("guard", 7.5, 8.65, 7.25, 10.5, 9.0, 8.75,
        g.const("steel", .7, .3), g.const("steel", .4, .7))
    add("guard", 7.75, 8.5, 7.30, 10.25, 8.65, 8.70,
        g.const("dark", .5, .4), g.const("steel", .3, .6))

    # A stepped, hollow ring: each quarter-unit cell has a hard square edge.
    cx, cy = 6.92, 1.72
    for iy in range(12):
        cells = []
        for ix in range(12):
            x0, y0 = cx - 1.5 + ix * .25, cy - 1.5 + iy * .25
            x1, y1 = x0 + .25, y0 + .25
            centre = math.hypot((x0 + x1) / 2 - cx, (y0 + y1) / 2 - cy)
            dx = max(x0 - cx, cx - x1, 0)
            dy = max(y0 - cy, cy - y1, 0)
            if centre > 1.41 or math.hypot(dx, dy) <= 1.0:
                continue
            cells.append(ix)
        # Merge adjacent pixels into solid bars so neighbouring faces cannot
        # show hairline cracks at a slanted camera angle.
        runs = []
        for ix in cells:
            if runs and ix == runs[-1][-1] + 1:
                runs[-1].append(ix)
            else:
                runs.append([ix])
        for run in runs:
            x0 = cx - 1.5 + run[0] * .25
            x1 = cx - 1.5 + (run[-1] + 1) * .25
            y0 = cy - 1.5 + iy * .25
            y1 = y0 + .25
            add("ring", x0, y0, 7.61, x1, y1, 8.39,
                g.const("ring", .5, .12), g.const("ring", .3, .7))

    # The tang reaches the top-right of the ring without closing its opening.
    add("collar", 7.75, 2.75, 7.35, 8.25, 3.25, 8.65,
        g.const("ring", .25, .5), g.const("steel", .4, .4))
    add("spur", 5.75, .25, 7.75, 6.0, .75, 8.25,
        g.const("ring", .65, .5), g.const("ring", .65, .5))

    quads = []
    for element, part in zip(g.ELEMENTS, parts):
        coordinates = element["from"] + element["to"]
        for direction, corners in FACES.items():
            uv = element["faces"][direction]["uv"]
            vertices = []
            for corner, slot in zip(corners, UV_SLOT):
                vertices.append([*(coordinates[axis] for axis in corner),
                                 uv[slot[0]], uv[slot[1]]])
            quads.append({"part": part, "vertices": vertices})
    return {"format": 2, "grip": [9.85, 5.70, 8],
            "ring": [cx, cy, 8], "quads": quads}
