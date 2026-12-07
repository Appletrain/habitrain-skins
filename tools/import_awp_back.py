"""Import three static AWP back cosmetics with exact source texture bytes and fitted scopes."""
import argparse
import copy
import json
import math
import zipfile
from pathlib import Path

from import_usp_s import local_mesh, rotate

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/habitrain_skins'
VARIANTS = {
    'awp': ('awp_scope_geo', 'awp_scope'),
    'awp_dragon_lore': ('awp_scope_dragon_lore_geo', 'awp_scope_dragon_lore'),
    'awp_fade': ('awp_scope_geo', 'awp_scope_black'),
}


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, separators=(',', ':')) + '\n', encoding='utf-8')


def box_uv(cube):
    """Expand Bedrock box UVs into the per-face representation used by the existing importer."""
    if isinstance(cube['uv'], dict):
        return
    u, v = cube['uv']
    x, y, z = cube['size']
    cube['uv'] = {
        'west': {'uv': [u, v + z], 'uv_size': [z, y]},
        'north': {'uv': [u + z, v + z], 'uv_size': [x, y]},
        'east': {'uv': [u + z + x, v + z], 'uv_size': [z, y]},
        'south': {'uv': [u + 2 * z + x, v + z], 'uv_size': [x, y]},
        'up': {'uv': [u + z, v], 'uv_size': [x, z]},
        'down': {'uv': [u + z + x, v + z], 'uv_size': [x, -z]},
    }


def flatten(geometry, roots, hidden, material, socket=(0, 0, 0)):
    bones = {b['name']: copy.deepcopy(b) for b in geometry['bones']}

    def visible(name):
        if name in hidden:
            return False
        if name in roots:
            return True
        parent = bones[name].get('parent')
        return parent is not None and visible(parent)

    def transform(name, point, normal=False):
        bone = bones[name]
        point = rotate(point, bone.get('rotation', [0, 0, 0]))
        parent = bone.get('parent')
        if not normal:
            pivot = bone['pivot']
            anchor = bones[parent]['pivot'] if parent else [0, 0, 0]
            point = [point[0] + pivot[0] - anchor[0], point[1] - pivot[1] + anchor[1],
                     point[2] + pivot[2] - anchor[2]]
        return transform(parent, point, normal) if parent else point

    quads = []
    desc = geometry['description']
    for name, bone in bones.items():
        if not visible(name):
            continue
        for cube in bone.get('cubes', []):
            box_uv(cube)
        for face in local_mesh(bone, desc['texture_width'], desc['texture_height']):
            face['material'] = material
            face['normal'] = transform(name, face['normal'], True)
            for vertex in face['vertices']:
                point = transform(name, vertex[:3])
                vertex[:3] = [point[0] + socket[0], point[1] - socket[1], point[2] + socket[2]]
            quads.append(face)
    return quads


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('archive', nargs='?', default=str(
        ROOT.parent / '临时/MCS2_Gunpack_v1.0.4_AWP_tacz1.1.4_hotfix3.zip'))
    args = parser.parse_args()
    with zipfile.ZipFile(args.archive) as archive:
        for id, (scope_model, scope_texture) in VARIANTS.items():
            gun = json.loads(archive.read(f'assets/mcs2/geo_models/gun/cs_{id}_geo.json'))['minecraft:geometry'][0]
            scope = json.loads(archive.read(f'assets/mcs2/geo_models/attachments/{scope_model}.json'))['minecraft:geometry'][0]
            socket = next(b['pivot'] for b in gun['bones'] if b['name'] == 'scope_pos')
            quads = flatten(gun, {'AWP_body', 'magzine'},
                            {'bullet_shell', 'bullet_in_barrel', 'bullet_in_mag', 'muzzle_flash'}, 0)
            quads += flatten(scope, {'awp_scope'}, set(), 1, socket)
            points = [v[:3] for q in quads for v in q['vertices']]
            low = [min(p[a] for p in points) for a in range(3)]
            high = [max(p[a] for p in points) for a in range(3)]
            centre = [(a + b) / 2 for a, b in zip(low, high)]
            scale = 25 / (high[2] - low[2])
            for face in quads:
                nx, ny, nz = face['normal']
                length = math.sqrt(nx * nx + ny * ny + nz * nz)
                face['normal'] = [round(n / length, 7) for n in (nz, -ny, nx)]
                for vertex in face['vertices']:
                    x, y, z = [(p - c) * scale for p, c in zip(vertex[:3], centre)]
                    vertex[:3] = [round(8 + z, 7), round(8 - y, 7), round(8 + x, 7)]
                    if not all(math.isfinite(n) for n in vertex):
                        raise ValueError('Non-finite vertex')
                    if not all(-0.001 <= n <= 1.001 for n in vertex[3:]):
                        raise ValueError(f'{id}: invalid UV {vertex[3:]}')
            textures = [f'habitrain_skins:item/skins/back/{id}', f'habitrain_skins:item/skins/back/{id}_scope']
            write_json(ASSETS / f'geometry/back/{id}.json', {
                'source': f'{Path(args.archive).name} / cs_{id} + {scope_model}',
                'textures': textures, 'quads': quads,
            })
            for source, target in [(f'gun/uv/cs_{id}', id), (f'attachments/uv/{scope_texture}', id + '_scope')]:
                target_path = ASSETS / f'textures/item/skins/back/{target}.png'
                target_path.parent.mkdir(parents=True, exist_ok=True)
                target_path.write_bytes(archive.read(f'assets/mcs2/textures/{source}.png'))
            # Particle/scope references stitch both original textures into the vanilla atlas.
            model = {'ambientocclusion': False, 'gui_light': 'front',
                     'textures': {'particle': textures[0], 'scope': textures[1]}, 'elements': [],
                     'display': {
                         # Upper-back anchor: stock at the waist, barrel above the shoulder.
                         'fixed': {'rotation': [0, 0, -65], 'translation': [0, 5, -2.5], 'scale': [1, 1, 1]},
                         'gui': {'rotation': [15, -20, -25], 'scale': [0.52] * 3},
                         'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.5] * 3},
                     }}
            write_json(ASSETS / f'models/item/skins/back/{id}.json', model)
            write_json(ASSETS / f'models/item/skins/back/{id}_in_hand.json', {
                'parent': f'habitrain_skins:item/skins/back/{id}'})
            print(f'{id}: {len(quads)} static faces, original gun/scope textures, 25-pixel length')


if __name__ == '__main__':
    main()
