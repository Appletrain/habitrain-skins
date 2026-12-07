"""Import USP-S visuals and suppressed gunshots from Mike's MCS2 pack, never gameplay data."""
from pathlib import Path
import argparse
import copy
import json
import math
import zipfile

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/habitrain_skins'
PISTOL_DISPLAY = {
    'thirdperson_righthand': {'rotation': [0, 90, -8], 'translation': [0, -2.1451689131901146, -1.332225380529235], 'scale': [.8, .8, .8]},
    'thirdperson_lefthand': {'rotation': [0, -90, 8], 'translation': [0, -2.1451689131901146, -1.332225380529235], 'scale': [.8, .8, .8]},
    'firstperson_righthand': {'rotation': [0, 90, -4], 'translation': [1.2, 3, .5], 'scale': [.88, .88, .88]},
    'firstperson_lefthand': {'rotation': [0, -90, 4], 'translation': [1.2, 3, .5], 'scale': [.88, .88, .88]},
    'gui': {'rotation': [12, 155, -4], 'translation': [0, .1, 0], 'scale': [1.02, 1.02, 1.02]},
    'ground': {'rotation': [0, 0, -90], 'translation': [0, 3, 0], 'scale': [.65, .65, .65]},
    'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, 0], 'scale': [.95, .95, .95]},
}


def rotate(p, angles):
    x, y, z = p
    a, b, c = map(math.radians, angles)
    y, z = y*math.cos(a)-z*math.sin(a), y*math.sin(a)+z*math.cos(a)
    x, z = x*math.cos(b)+z*math.sin(b), -x*math.sin(b)+z*math.cos(b)
    return [x*math.cos(c)-y*math.sin(c), x*math.sin(c)+y*math.cos(c), z]


def local_mesh(bone, width, height):
    """Java model coordinates, relative to the bone, with exact per-face UVs."""
    result = []
    faces = {'down': [5,4,0,1], 'up': [2,3,7,6], 'west': [0,4,7,3],
             'north': [1,0,3,2], 'east': [5,1,2,6], 'south': [4,5,6,7]}
    # Bedrock's up/down UV faces are mapped to Java's opposite Y direction.
    uv_faces = {'down': 'up', 'up': 'down', 'east': 'west', 'west': 'east'}
    normals = {'down': [0,-1,0], 'up': [0,1,0], 'west': [-1,0,0],
               'east': [1,0,0], 'north': [0,0,-1], 'south': [0,0,1]}
    bp = bone['pivot']
    for cube in bone.get('cubes', []):
        origin, size = cube['origin'], cube['size']
        pivot = cube.get('pivot', bp)
        angles = cube.get('rotation', [0,0,0])
        inflate = cube.get('inflate', 0)
        x, y, z = origin[0]-pivot[0], pivot[1]-origin[1]-size[1], origin[2]-pivot[2]
        lo = [x-inflate, y-inflate, z-inflate]
        hi = [x+size[0]+inflate, y+size[1]+inflate, z+size[2]+inflate]
        points = [[lo[0],lo[1],lo[2]], [hi[0],lo[1],lo[2]],
                  [hi[0],hi[1],lo[2]], [lo[0],hi[1],lo[2]],
                  [lo[0],lo[1],hi[2]], [hi[0],lo[1],hi[2]],
                  [hi[0],hi[1],hi[2]], [lo[0],hi[1],hi[2]]]
        offset = [pivot[0]-bp[0], bp[1]-pivot[1], pivot[2]-bp[2]]
        points = [[a+b for a,b in zip(rotate(p, angles), offset)] for p in points]
        for face, indices in faces.items():
            uv = cube['uv'].get(uv_faces.get(face, face))
            if uv is None:
                continue
            u,v = uv['uv']; du,dv = uv['uv_size']
            coords = [(u+du,v),(u,v),(u,v+dv),(u+du,v+dv)]
            result.append({'vertices': [[round(n,7) for n in points[i]] + [tu/width,tv/height]
                                        for i,(tu,tv) in zip(indices,coords)],
                           'normal': rotate(normals[face], angles)})
    return result


def write_json(relative, data):
    path = ASSETS / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data,ensure_ascii=False,separators=(',',':'))+'\n',encoding='utf-8')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('archive', nargs='?', default=str(ROOT.parent/'临时/MCS2_Gunpack_v1.0.4_AWP_tacz1.1.4_hotfix3.zip'))
    args = parser.parse_args()
    with zipfile.ZipFile(args.archive) as archive:
        gun = json.loads(archive.read('assets/mcs2/geo_models/gun/cs_usp_geo.json'))['minecraft:geometry'][0]
        silencer = json.loads(archive.read('assets/mcs2/geo_models/attachments/usp_silencer_geo.json'))['minecraft:geometry'][0]
        animations = json.loads(archive.read('assets/mcs2/animations/cs_usp.animation.json'))['animations']
        bones = copy.deepcopy(gun['bones'])
        for bone in bones:
            bone['quads'] = local_mesh(bone,256,256)
            bone.pop('cubes',None)
            bone['material'] = 0
        # The attachment origin is the muzzle socket; its source pivot is preserved
        # as a local origin so every original cube keeps its exact position.
        socket = next(b for b in bones if b['name']=='muzzle_pos')['pivot']
        for source in silencer['bones']:
            bone = copy.deepcopy(source)
            bone['quads'] = local_mesh(bone,64,64)
            bone.pop('cubes',None)
            bone['name'] = 'usp_s_'+source['name']
            bone['parent'] = 'usp_s_'+source['parent'] if source.get('parent') else 'muzzle_pos'
            bone['pivot'] = [a+b for a,b in zip(source['pivot'],socket)]
            bone['material'] = 1
            bones.append(bone)
        # Keep visual tracks only: source sound/timeline scripts are never executed.
        for animation in animations.values():
            for key in list(animation):
                if key not in ('animation_length','loop','bones'):
                    del animation[key]
        write_json('geometry/usp_s.json', {'bones':bones,'animations':animations,
            'source':'MCS2_Gunpack_v1.0.4_AWP_tacz1.1.4_hotfix3.zip / cs_usp + usp_silencer'})
        for source,dest in [('assets/mcs2/textures/gun/uv/cs_usp.png','usp_s'),
                            ('assets/mcs2/textures/attachments/uv/usp_silencer.png','usp_s_silencer')]:
            path = ASSETS / f'textures/item/skins/revolver/{dest}.png'
            path.parent.mkdir(parents=True,exist_ok=True)
            path.write_bytes(archive.read(source))
        for source,dest in [('usp_01', 'usp_s_shoot'), ('usp_3p', 'usp_s_shoot_3p')]:
            path = ASSETS / f'sounds/item/{dest}.ogg'
            path.parent.mkdir(parents=True,exist_ok=True)
            path.write_bytes(archive.read(f'assets/mcs2/tacz_sounds/cs_usp/{source}.ogg'))
        # JSON supplies display transforms and texture stitching; the complete mesh
        # is baked by UspPistolModels for inventory, wardrobe and dropped items too.
        display = copy.deepcopy(PISTOL_DISPLAY)
        for name in ('usp_s','usp_s_in_hand'):
            write_json(f'models/item/skins/revolver/{name}.json', {
                'ambientocclusion':False,'gui_light':'front',
                'textures':{'particle':'habitrain_skins:item/skins/revolver/usp_s',
                            'silencer':'habitrain_skins:item/skins/revolver/usp_s_silencer'},
                'elements':[], 'display':display})
    print(f'USP-S imported: {len(bones)} bones, {sum(len(b["quads"]) for b in bones)} faces, {len(animations)} visual clips')
    from PIL import Image
    image = Image.new('RGBA',(32,32))
    for y in range(32):
        for x in range(32):
            dx,dy = abs(x-15.5)/16,abs(y-15.5)/16
            intensity = max(0,1-math.hypot(dx,dy))**3
            intensity = max(intensity,max(0,1-min(dx,dy)*8)*max(0,1-max(dx,dy))**4)
            image.putpixel((x,y),(255,255,255,round(255*intensity)))
    path = ASSETS/'textures/effect/usp_flash.png'
    path.parent.mkdir(parents=True,exist_ok=True)
    image.save(path)


if __name__=='__main__':
    main()
