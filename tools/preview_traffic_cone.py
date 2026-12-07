#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从发货模型 JSON、PNG 和 display.head 渲染路障帽；纯标准库离线预览。
四栏依次为物品、正面佩戴、侧面佩戴、四分之三佩戴。不是游戏截图。
"""
import json
import math
import sys
from pathlib import Path
import preview_black_hole_model as raster

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / 'src/main/resources'
MODEL = RES / 'assets/habitrain_skins/models/item/skins/hat/traffic_cone.json'
SIZE = 400
BG = (29, 34, 39, 255)


def vertices(lo, hi, face):
    x0,y0,z0 = lo
    x1,y1,z1 = hi
    # 顺序：UV 左上、右上、右下、左下。
    return {
        'north': [(x1,y1,z0),(x0,y1,z0),(x0,y0,z0),(x1,y0,z0)],
        'south': [(x0,y1,z1),(x1,y1,z1),(x1,y0,z1),(x0,y0,z1)],
        'east': [(x1,y1,z1),(x1,y1,z0),(x1,y0,z0),(x1,y0,z1)],
        'west': [(x0,y1,z0),(x0,y1,z1),(x0,y0,z1),(x0,y0,z0)],
        'up': [(x0,y1,z0),(x1,y1,z0),(x1,y1,z1),(x0,y1,z1)],
        'down': [(x0,y0,z1),(x1,y0,z1),(x1,y0,z0),(x0,y0,z0)],
    }[face]


def mix(a,b,t):
    return tuple(a[i]+(b[i]-a[i])*t for i in range(3))


def model_quads(model, worn):
    quads, cache = [], {}
    display = model['display']['head' if worn else 'gui']
    def transform(p):
        p = tuple((p[i]-8)*display['scale'][i] for i in range(3))
        for axis, angle in zip(('x','y','z'), display['rotation']):
            p = raster.rotate(p, (0,0,0), axis, angle)
        p = tuple(p[i]+display['translation'][i] for i in range(3))
        if worn:
            # CustomHeadLayer 的 Y/Z 反向和 Y 180 度，再转回 Y 朝上的预览空间。
            return (-0.625*p[0], 0.625*p[1]+4, -0.625*p[2])
        return p
    for element in model['elements']:
        for direction, face in element['faces'].items():
            corners = vertices(element['from'], element['to'], direction)
            texture = raster.load_texture(face['texture'], model['textures'], str(RES), cache)
            width,height,rows = texture
            u0,v0,u1,v1 = face['uv']
            # 每个面分块采样真实 UV；最近邻，保留清晰像素边缘。
            nu = max(1,math.ceil(abs(u1-u0)*width/16)*2)
            nv = max(1,math.ceil(abs(v1-v0)*height/16)*2)
            def point(u,v):
                return transform(mix(mix(corners[0],corners[1],u),mix(corners[3],corners[2],u),v))
            for i in range(nu):
                for j in range(nv):
                    tx = min(width-1,max(0,int((u0+(u1-u0)*(i+0.5)/nu)*width/16)))
                    ty = min(height-1,max(0,int((v0+(v1-v0)*(j+0.5)/nv)*height/16)))
                    rgba = rows[ty][4*tx:4*tx+4]
                    if rgba[3]<128:
                        continue
                    shade = raster.FACE_SHADE[direction]
                    color = tuple(int(c*shade) for c in rgba[:3])+(255,)
                    points = [point(i/nu,j/nv),point((i+1)/nu,j/nv),
                              point((i+1)/nu,(j+1)/nv),point(i/nu,(j+1)/nv)]
                    quads.append((points,color))
    return quads


def head_quads():
    quads=[]
    def box(lo,hi,color):
        for f in raster.FACE_SHADE:
            shade=raster.FACE_SHADE[f]
            quads.append((vertices(lo,hi,f),tuple(int(c*shade) for c in color)+(255,)))
    box((-4,0,-4),(4,8,4),(190,145,112))
    box((-4.05,6.3,-4.05),(4.05,8,4.05),(66,43,31))
    for x in (-2.5,1.0):
        box((x,3.5,-4.06),(x+1.5,4.5,-4.02),(222,225,220))
        box((x+0.5,3.5,-4.09),(x+1,4.5,-4.06),(68,79,113))
    box((-1.5,1,-4.06),(1.5,2,-4.02),(114,73,54))
    return quads


def draw(quads,yaw,pitch,scale,focus):
    pixels=[BG]*(SIZE*SIZE)
    def project(p):
        p=(p[0],p[1]-focus,p[2])
        p=raster.rotate(p,(0,0,0),'y',yaw)
        p=raster.rotate(p,(0,0,0),'x',pitch)
        return (SIZE/2+p[0]*scale,SIZE/2-p[1]*scale,p[2])
    faces=[]
    for points,color in quads:
        projected=[project(p) for p in points]
        faces.append((sum(p[2] for p in projected)/4,projected,color))
    for _,points,color in sorted(faces,key=lambda f:-f[0]):
        raster.fill_polygon(pixels,SIZE,[(p[0],p[1]) for p in points],color)
    return pixels


def main():
    model=json.loads(MODEL.read_text(encoding='utf-8'))
    worn=model_quads(model,True)+head_quads()
    panels=[draw(model_quads(model,False),180,0,23,0),draw(worn,0,0,15,10.5),
            draw(worn,90,0,15,10.5),draw(worn,35,-20,15,10.5)]
    width=SIZE*len(panels)+12*(len(panels)-1)
    pixels=[(20,24,28,255)]*(width*SIZE)
    for i,panel in enumerate(panels):
        for y in range(SIZE):
            start=y*width+i*(SIZE+12)
            pixels[start:start+SIZE]=panel[y*SIZE:(y+1)*SIZE]
    path=Path(sys.argv[1]) if len(sys.argv)>1 else ROOT/'build/preview/traffic_cone.png'
    raster.write_png(str(path),width,SIZE,pixels)
    print(path)


if __name__=='__main__':
    main()
