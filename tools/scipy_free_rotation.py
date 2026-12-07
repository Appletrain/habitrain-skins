"""Minecraft ItemTransform's Quaternionf.rotationXYZ, without a scipy dependency."""
import math
import numpy as np


def rotation_xyz(x, y, z):
    x,y,z=map(math.radians,(x,y,z))
    cx,sx,cy,sy,cz,sz=math.cos(x),math.sin(x),math.cos(y),math.sin(y),math.cos(z),math.sin(z)
    return (np.array([[1,0,0],[0,cx,-sx],[0,sx,cx]])
            @ np.array([[cy,0,sy],[0,1,0],[-sy,0,cy]])
            @ np.array([[cz,-sz,0],[sz,cz,0],[0,0,1]]))
