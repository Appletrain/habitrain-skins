package com.mike.habitrainskins.client;

import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Allocation-conscious math and enum-array constants shared across client skin renderers.
 */
public final class PoseMath {
    public static final InteractionHand[] HANDS = InteractionHand.values();
    public static final Direction[] DIRECTIONS = Direction.values();

    private PoseMath() {
    }

    /**
     * Explicit Z/Y/X Euler decomposition matching {@code ModelPart} ({@code Matrix4f#rotateZYX}).
     * Bundled JOML's {@code Quaternionf#getEulerAnglesZYX} uses an incompatible denominator at combined angles.
     */
    public static Vector3f zyxEuler(Quaternionf q) {
        return zyxEuler(q, new Vector3f());
    }

    public static Vector3f zyxEuler(Quaternionf q, Vector3f dest) {
        q.normalize();
        float x = (float) Math.atan2(2.0 * (q.w * q.x + q.y * q.z), 1.0 - 2.0 * (q.x * q.x + q.y * q.y));
        float sinY = Math.max(-1.0F, Math.min(1.0F, 2.0F * (q.w * q.y - q.z * q.x)));
        float y = (float) Math.asin(sinY);
        float z = (float) Math.atan2(2.0 * (q.w * q.z + q.x * q.y), 1.0 - 2.0 * (q.y * q.y + q.z * q.z));
        return dest.set(x, y, z);
    }

    public static float smoothstep(float value) {
        float t = Math.max(0.0F, Math.min(1.0F, value));
        return t * t * (3.0F - 2.0F * t);
    }

    public static float quinticSmooth(float value) {
        float p = Math.max(0.0F, Math.min(1.0F, value));
        return p * p * p * (10.0F + p * (-15.0F + 6.0F * p));
    }
}
