#!/usr/bin/env python3
"""Generate the shipped, closed 3D baguette mesh, six wear stages and crumb sprites.

Greedy surface meshing removes every interior face. The loaf and all its broken
cross-sections share one small, deterministic 128x64 pixel atlas.
"""
import json
import math
import random
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/habitrain_skins'
MODELS = ASSETS / 'models/item/skins/bat'
STEP = (.42, .52, .42)
ORIGIN = (6.53, .4, 6.53)
DISPLAY = {
    'gui': {'rotation': [15, 145, -32], 'translation': [0, 0, 0], 'scale': [.98]*3},
    'ground': {'rotation': [0, 0, 80], 'translation': [0, 2, 0], 'scale': [.6]*3},
    'fixed': {'rotation': [0, 0, -25], 'translation': [0, 0, 0], 'scale': [.95]*3},
    'thirdperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 6.12, 2], 'scale': [1.45]*3},
    'thirdperson_lefthand': {'rotation': [0, 0, 0], 'translation': [0, 6.12, 2], 'scale': [1.45]*3},
    'firstperson_righthand': {'rotation': [0, 160, -12], 'translation': [.7, 4.4, 0], 'scale': [1.0]*3},
    'firstperson_lefthand': {'rotation': [0, -160, 12], 'translation': [.7, 4.4, 0], 'scale': [1.0]*3},
}
DIRECTIONS = {'east': (0, 1), 'west': (0, -1), 'up': (1, 1),
              'down': (1, -1), 'south': (2, 1), 'north': (2, -1)}


def position(cell):
    return tuple(ORIGIN[i] + (cell[i]+.5)*STEP[i] for i in range(3))


def loaf():
    cells = set()
    for x in range(7):
        for y in range(29):
            # Slender French loaf, with distinct tapered tips and a flattened baked underside.
            taper = min(1, .25 + min(y, 28-y)*.23)
            for z in range(7):
                px, py, pz = position((x, y, z))
                if ((px-8)/(1.45*taper))**2 + ((pz-8)/(1.18*taper))**2 <= 1:
                    cells.add((x, y, z))
    return cells


def in_score(cell):
    x, y, z = position(cell)
    return z < 7.3 and any(abs(y-center-.65*(x-8)) < .29 for center in (4.2, 6.5, 8.8, 11.1, 13.4))


def wear(cell, stage):
    x, y, z = position(cell)
    if stage >= 1 and ((x-9.1)/.8)**2 + ((y-13.25)/.85)**2 + ((z-7.1)/.85)**2 < 1: return True
    if stage >= 2 and ((x-6.8)/.9)**2 + ((y-10.5)/1.2)**2 + ((z-7.5)/1.0)**2 < 1: return True
    if stage >= 3 and y > 14.0 + .25*(x-8): return True
    if stage >= 4 and y > 12.85 + .22*math.sin(x*5) + .18*(z-8): return True
    if stage >= 5 and y > 11.3 + .3*math.sin(x*4) + .22*math.cos(z*5): return True
    if stage >= 5 and ((x-9.15)/1.0)**2 + ((y-9.0)/1.1)**2 + ((z-7.3)/.95)**2 < 1: return True
    return False


def material(cell, neighbor, full, intact, direction):
    # Newly exposed interior faces are pale porous bread, never a hollow shell.
    if neighbor in intact: return 4
    if neighbor in full or in_score(cell): return 3
    if direction == 'south': return 2
    if direction in ('up', 'east'): return 1
    return 0


def mesh(cells, full, intact):
    elements = []
    for face, (axis, sign) in DIRECTIONS.items():
        a, b = [i for i in range(3) if i != axis]
        planes = {}
        for cell in cells:
            neighbor = list(cell); neighbor[axis] += sign; neighbor = tuple(neighbor)
            if neighbor in cells: continue
            plane = cell[axis] + (sign > 0)
            tile = material(cell, neighbor, full, intact, face)
            planes.setdefault((plane, tile), set()).add((cell[a], cell[b]))
        for (plane, tile), grid in sorted(planes.items()):
            while grid:
                u, v = min(grid)
                width = 1
                while (u+width, v) in grid: width += 1
                height = 1
                while all((p, v+height) in grid for p in range(u, u+width)): height += 1
                grid.difference_update((p, q) for p in range(u, u+width) for q in range(v, v+height))
                low, high = [0]*3, [0]*3
                low[axis] = high[axis] = ORIGIN[axis] + plane*STEP[axis]
                low[a], high[a] = ORIGIN[a]+u*STEP[a], ORIGIN[a]+(u+width)*STEP[a]
                low[b], high[b] = ORIGIN[b]+v*STEP[b], ORIGIN[b]+(v+height)*STEP[b]
                tu, tv = (tile % 4)*4+.125, (tile//4)*8+.25
                elements.append({'from': [round(n, 4) for n in low], 'to': [round(n, 4) for n in high],
                    'faces': {face: {'texture': '#loaf', 'uv': [tu, tv, tu+3.75, tv+7.5]}}})
    return elements


def textures():
    rng = random.Random(73491)
    atlas = Image.new('RGBA', (128, 64))
    colors = [(204, 135, 60), (227, 165, 82), (167, 98, 39), (250, 209, 132),
              (249, 225, 176), (238, 199, 127), (187, 118, 48), (255, 236, 191)]
    for tile, base in enumerate(colors):
        x0, y0 = tile%4*32, tile//4*32
        for y in range(32):
            for x in range(32):
                noise = rng.randrange(-9, 10) + round(4*math.sin(y*.45+x*.15))
                atlas.putpixel((x0+x, y0+y), tuple(max(0, min(255, c+noise)) for c in base)+(255,))
        draw = ImageDraw.Draw(atlas)
        for _ in range(27 if tile == 4 else 14):
            x, y = rng.randrange(2, 29), rng.randrange(2, 29)
            dark = tuple(max(0, c-(45 if tile == 4 else 23)) for c in base)+(255,)
            draw.rectangle((x0+x, y0+y, x0+x+rng.randrange(1, 3), y0+y+1), fill=dark)
            if tile == 4: draw.point((x0+x, y0+y+2), fill=(255, 240, 207, 255))
    folder = ASSETS/'textures/item/skins/bat'; folder.mkdir(parents=True, exist_ok=True)
    atlas.save(folder/'baguette.png')
    folder = ASSETS/'textures/particle'; folder.mkdir(parents=True, exist_ok=True)
    for index, color in enumerate([colors[0], colors[1], colors[4], colors[3]]):
        image = Image.new('RGBA', (8, 8))
        draw = ImageDraw.Draw(image)
        draw.polygon([(2,1),(5,1),(6,3),(6,5),(4,6),(1,5),(1,3)], fill=color+(255,))
        draw.line((2,2,4,2), fill=tuple(min(255,c+20) for c in color)+(255,))
        draw.point((4,4), fill=tuple(max(0,c-40) for c in color)+(255,))
        image.save(folder/f'bread_crumb_{index}.png')
    (ASSETS/'particles/bread_crumb.json').write_text(json.dumps(
        {'textures': [f'habitrain_skins:bread_crumb_{i}' for i in range(4)]}, indent=2)+'\n', encoding='utf-8')


def main():
    MODELS.mkdir(parents=True, exist_ok=True)
    textures()
    full = loaf()
    intact = {cell for cell in full if not in_score(cell)}
    for stage in range(6):
        cells = {cell for cell in intact if not wear(cell, stage)}
        model = {'credit': 'Habitrain Skins - procedural French baguette',
                 'ambientocclusion': False, 'gui_light': 'front',
                 'textures': {'loaf': 'habitrain_skins:item/skins/bat/baguette',
                              'particle': 'habitrain_skins:item/skins/bat/baguette'},
                 'display': DISPLAY, 'elements': mesh(cells, full, intact)}
        (MODELS/f'baguette_stage_{stage}.json').write_text(json.dumps(model, indent=2)+'\n', encoding='utf-8')
        print(f'Stage {stage}: {len(cells)} solid voxels, {len(model["elements"])} merged exposed faces')
    for name in ('baguette', 'baguette_in_hand'):
        (MODELS/f'{name}.json').write_text(json.dumps(
            {'parent': 'habitrain_skins:item/skins/bat/baguette_stage_0'}, indent=2)+'\n', encoding='utf-8')


if __name__ == '__main__': main()
