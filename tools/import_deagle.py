"""Import the Desert Eagle through the same mesh/rig conversion as USP-S."""
import argparse
import copy
import hashlib
import json
import subprocess

from import_usp_s import ROOT, ASSETS, PISTOL_DISPLAY, local_mesh, write_json


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('archive', nargs='?', default=str(ROOT.parent / '临时/mcs2_gunpack-1.0.6.jar'))
    parser.add_argument('--java', default='java', help='Java 21+ executable')
    args = parser.parse_args()
    source = ROOT / 'build/import/deagle'
    subprocess.run([args.java, str(ROOT / 'tools/ExtractDeagle.java'), args.archive, str(source)], check=True)
    inputs = source / 'assets/mcs2'
    gun = json.loads((inputs / 'geo_models/gun/cs_deagle_geo.json').read_text(encoding='utf-8'))['minecraft:geometry'][0]
    animations = json.loads((inputs / 'animations/cs_deagle.animation.json').read_text(encoding='utf-8'))['animations']
    bones = copy.deepcopy(gun['bones'])
    dimensions = gun['description']
    # Texture resolution is 256px, but source UV coordinates use the declared 64-unit atlas.
    for bone in bones:
        bone['quads'] = local_mesh(bone, dimensions['texture_width'], dimensions['texture_height'])
        bone.pop('cubes', None)
        bone['material'] = 0
    # Preserve all parents/tracks, hiding optional accessory rails and chamber ammo.
    hidden = {'tactical_rail', 'bullet_in_barrel'}
    while True:
        children = {b['name'] for b in bones if b.get('parent') in hidden}
        if children <= hidden:
            break
        hidden |= children
    for animation in animations.values():
        for key in list(animation):
            if key not in ('animation_length', 'loop', 'bones'):
                del animation[key]
    grip = next(b['pivot'] for b in bones if b['name'] == 'thirdperson_hand')
    files = {
        'textures/item/skins/revolver/deagle.png': 'textures/gun/uv/cs_deagle.png',
        'sounds/item/deagle_shoot.ogg': 'tacz_sounds/cs_deagle/cs_deagle_shoot.ogg',
        'sounds/item/deagle_shoot_3p.ogg': 'tacz_sounds/cs_deagle/cs_deagle_shoot_3p.ogg',
    }
    hashes = {}
    for destination, original in files.items():
        data = (inputs / original).read_bytes()
        output = ASSETS / destination
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_bytes(data)
        hashes[destination] = hashlib.sha256(data).hexdigest()
    write_json('geometry/deagle.json', {
        'bones': bones, 'animations': animations, 'item_grip': grip, 'hidden_bones': sorted(hidden),
        'source': 'mcs2_gunpack-1.0.6.jar / cs_deagle', 'source_sha256': hashes,
    })
    for name in ('deagle', 'deagle_in_hand'):
        write_json(f'models/item/skins/revolver/{name}.json', {
            'ambientocclusion': False, 'gui_light': 'front',
            'textures': {'particle': 'habitrain_skins:item/skins/revolver/deagle'},
            'elements': [], 'display': copy.deepcopy(PISTOL_DISPLAY),
        })
    print(f'Desert Eagle imported: {len(bones)} bones, {sum(len(b["quads"]) for b in bones)} faces, {len(animations)} visual clips')


if __name__ == '__main__':
    main()
