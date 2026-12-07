"""Import the two MCS2 knives, numeric visual tracks and original texture bytes."""
import argparse
import copy
import json
import zipfile
from pathlib import Path

from import_usp_s import local_mesh

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/habitrain_skins'
SKINS = {
    # The actual Minecraft skin palm in the source idle rig, expressed in Bedrock coordinates.
    't_knife': {'grip': [-0.00394657, 0.86698434, 2.67190881], 'itemRoll': 90},
    'ct_knife': {'grip': [-7.87760774, 8.20937360, -0.48702299], 'itemRoll': -90},
}


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, separators=(',', ':')) + '\n', encoding='utf-8')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('archive', nargs='?', default=str(
        ROOT.parent / '临时/MCS2_Gunpack_v1.0.4_AWP_tacz1.1.4_hotfix3.zip'))
    args = parser.parse_args()
    with zipfile.ZipFile(args.archive) as archive:
        for name, settings in SKINS.items():
            geometry = json.loads(archive.read(f'assets/mcs2/geo_models/gun/{name}_geo.json'))['minecraft:geometry'][0]
            description = geometry['description']
            bones = copy.deepcopy(geometry['bones'])
            by_name = {bone['name']: bone for bone in bones}
            for bone in bones:
                # Hand locator cubes are pack placeholders; Minecraft renders the actual skin arms.
                bone['quads'] = [] if bone['name'].endswith('hand_pos') else local_mesh(
                    bone, description['texture_width'], description['texture_height'])
                bone.pop('cubes', None)
                bone['material'] = 0
            animations = json.loads(archive.read(f'assets/mcs2/animations/{name}.animation.json'))['animations']
            animations = {clip: {key: value for key, value in data.items()
                                if key in ('animation_length', 'loop', 'bones')}
                          for clip, data in animations.items()}
            pivot = by_name['knife']['pivot']
            grip = settings['grip']
            write_json(ASSETS / f'geometry/{name}.json', {
                'source': f'{Path(args.archive).name} / {name}',
                'bones': bones, 'animations': animations,
                'itemGrip': [grip[0] - pivot[0], pivot[1] - grip[1], grip[2] - pivot[2]],
                'itemRoll': settings['itemRoll'], 'itemScale': 0.6,
            })
            for directory, target in [('uv', name), ('slot', name + '_icon')]:
                path = ASSETS / f'textures/item/skins/knife/{target}.png'
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(archive.read(f'assets/mcs2/textures/gun/{directory}/{name}.png'))
            display = {
                'thirdperson_righthand': {'rotation': [-90, 0, 0], 'translation': [0, 0, -3.4], 'scale': [.85] * 3},
                'thirdperson_lefthand': {'rotation': [-90, 0, 0], 'translation': [0, 0, -3.4], 'scale': [.85] * 3},
                'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1, 2, 0], 'scale': [.9] * 3},
                'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1, 2, 0], 'scale': [.9] * 3},
                'gui': {'rotation': [12, -35, -35], 'translation': [0, -1, 0], 'scale': [.85] * 3},
                'ground': {'rotation': [0, 0, -90], 'translation': [0, 3, 0], 'scale': [.55] * 3},
                'fixed': {'rotation': [0, 180, -35], 'translation': [0, -1, 0], 'scale': [.85] * 3},
            }
            for model in (name, name + '_in_hand'):
                write_json(ASSETS / f'models/item/skins/knife/{model}.json', {
                    'parent': 'minecraft:item/generated', 'ambientocclusion': False, 'gui_light': 'front',
                    'textures': {'layer0': f'habitrain_skins:item/skins/knife/{name}_icon',
                                 'particle': f'habitrain_skins:item/skins/knife/{name}'},
                    'display': display,
                })
            print(f'{name}: {len(bones)} bones, {sum(len(b["quads"]) for b in bones)} faces, {len(animations)} visual clips')


if __name__ == '__main__':
    main()
