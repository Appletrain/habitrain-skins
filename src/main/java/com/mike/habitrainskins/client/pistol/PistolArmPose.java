package com.mike.habitrainskins.client.pistol;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Common pistol palm anchor; moving support hands come from each imported source rig. */
public final class PistolArmPose {
    private static final float DEG = (float) Math.PI / 180;
    private static final float HAND_ROLL = -8 * DEG;
    private static final Vector3f GRIP = new Vector3f(3.85F, 7.6F, 8);

    private PistolArmPose() { }

    public static Vector3f holding(boolean right, float pitch, float yaw) {
        // ItemInHandLayer + display rotation sends the +X barrel to (0, cos(8), sin(8)).
        // Cancel that tilt before applying the view pitch/yaw; both camera modes use this arm.
        float aimedPitch = -(float) Math.PI / 2 + HAND_ROLL + pitch;
        return new Vector3f(aimedPitch, yaw, 0);
    }

    public static Matrix4f gunTransform(boolean right, Vector3f holdingRotation) {
        float roll = HAND_ROLL;
        float tx = GRIP.x - 8, ty = GRIP.y - 8;
        float displayY = -2 - .8F * (tx * (float) Math.sin(roll) + ty * (float) Math.cos(roll));
        float displayZ = 2 + .8F * (tx * (float) Math.cos(roll) - ty * (float) Math.sin(roll));
        return armTransform(holdingRotation, new Vector3f(right ? -5 : 5, 2, 0))
                .rotateX(-90 * DEG).rotateY(180 * DEG).translate(right ? 1 : -1, 2, -10)
                .translate(0, displayY, displayZ).rotateXYZ(0, 90 * DEG, roll)
                .scale(.8F).translate(-8, -8, -8);
    }

    public static Matrix4f armTransform(Vector3f rotation, Vector3f position) {
        return new Matrix4f().translate(position).rotateZYX(rotation.z, rotation.y, rotation.x);
    }

}
