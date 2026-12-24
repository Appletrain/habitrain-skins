package com.mike.habitrainskins.client.knife;

import com.google.gson.JsonObject;
import com.mike.habitrainskins.client.usp.UspRig;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Both knives use the existing numeric Bedrock rig evaluator and their own grip basis. */
public final class McsKnifeRig {
    // The source's first key pulls the hand behind the camera in a single frame.
    // Start at its visible reverse-grip windup, then retain the authored sweep up
    // to the last visible key, before the pack hides/flips the blade for recovery.
    public static final float SOURCE_WINDUP_SECONDS = .0667f;
    public static final float SOURCE_STRIKE_SECONDS = .1833f;
    public static final float SOURCE_FOLLOW_THROUGH_SECONDS = .4167f;
    public static final float STRIKE_SECONDS = .14f;
    private static final float FOLLOW_THROUGH_SECONDS = .30f;
    private static final float RECOVER_SECONDS = .60f;
    private final UspRig rig;
    private final Matrix4f itemBasis;
    private final Matrix4f[] idle, windup;
    private final Vector3f itemGrip;
    private final Matrix4f windupAlignment;
    private final int elbow, knife, hand, supportHand;

    public McsKnifeRig(JsonObject data) {
        this(new UspRig(data),
                new Vector3f(
                        data.getAsJsonArray("itemGrip").get(0).getAsFloat(),
                        data.getAsJsonArray("itemGrip").get(1).getAsFloat(),
                        data.getAsJsonArray("itemGrip").get(2).getAsFloat()),
                data.get("itemScale").getAsFloat(),
                data.get("itemRoll").getAsFloat());
    }

    public static McsKnifeRig readStreaming(java.io.Reader source) throws java.io.IOException {
        java.util.Map<String, Object> extra = new java.util.HashMap<>();
        UspRig rig = UspRig.readStreaming(source, extra);
        Vector3f grip = (Vector3f) extra.getOrDefault("itemGrip", new Vector3f());
        float scale = extra.containsKey("itemScale") ? (Float) extra.get("itemScale") : 1.0f;
        float roll = extra.containsKey("itemRoll") ? (Float) extra.get("itemRoll") : 0.0f;
        return new McsKnifeRig(rig, grip, scale, roll);
    }

    private McsKnifeRig(UspRig rig, Vector3f grip, float scale, float itemRoll) {
        this.rig = rig;
        itemBasis = new Matrix4f().translate(8, 4, 8)
                .rotateZ(itemRoll * (float) Math.PI / 180)
                .scale(-scale, -scale, scale)
                .translate(-grip.x, -grip.y, -grip.z)
                .mul(new Matrix4f(rig.pose("static_idle", 0, "", 0)[rig.index("knife")]).invert());
        itemGrip = new Vector3f(grip);
        idle = rig.localPose("static_idle", 0, "", 0);
        elbow = rig.index("right_elbow");
        knife = rig.index("knife");
        hand = rig.index("righthand_pos");
        supportHand = rig.index("lefthand_pos");
        windup = sourceAttack(SOURCE_WINDUP_SECONDS);
        // Keep the authored wrist/blade orientation, but frame the held windup
        // beside the shoulder instead of below the screen as in the quick attack.
        Matrix4f[] guard = worldPose(idle), sourceWindup = worldPose(windup);
        Vector3f idlePalm = palm(guard);
        Vector3f targetPalm = new Vector3f(idlePalm).add(0, -4, -3);
        float degrees = (float) Math.PI / 180;
        Matrix4f shoulder = new Matrix4f().translate(targetPalm)
                .rotateZYX(40 * degrees, 8 * degrees, -30 * degrees)
                .translate(-idlePalm.x, -idlePalm.y, -idlePalm.z).mul(guard[elbow]);
        Matrix4f alignment = shoulder.mul(new Matrix4f(sourceWindup[elbow]).invert());
        Vector3f correction = new Vector3f(targetPalm).sub(alignment.transformPosition(palm(sourceWindup)));
        windupAlignment = new Matrix4f().translate(correction).mul(alignment);
        alignElbow(windup, 1);
        attachKnife(windup);
    }

    public UspRig source() { return rig; }
    public Matrix4f itemBasis() { return new Matrix4f(itemBasis); }

    public Matrix4f[] pose(McsKnifeTimeline.Frame frame) {
        return worldPose(localPose(frame));
    }

    private Matrix4f[] worldPose(Matrix4f[] local) {
        Matrix4f[] result = new Matrix4f[local.length];
        for (int i = 0; i < result.length; i++) accumulate(i, local, result);
        return result;
    }

    private Matrix4f accumulate(int i, Matrix4f[] local, Matrix4f[] result) {
        if (result[i] != null) return result[i];
        int parent = rig.index(rig.bones().get(i).parent());
        return result[i] = parent < 0 ? local[i] : new Matrix4f(accumulate(parent, local, result)).mul(local[i]);
    }

    private Matrix4f[] localPose(McsKnifeTimeline.Frame frame) {
        Matrix4f[] result;
        if (frame.clip().equals(McsKnifeTimeline.CHARGE_CLIP)) {
            result = chargePose(frame.seconds(), frame.heldSeconds());
        } else if (frame.clip().equals(McsKnifeTimeline.CHARGED_ATTACK_CLIP)) {
            float seconds = frame.seconds();
            if (seconds < FOLLOW_THROUGH_SECONDS) {
                float sourceTime = seconds < STRIKE_SECONDS
                        ? SOURCE_WINDUP_SECONDS + (SOURCE_STRIKE_SECONDS - SOURCE_WINDUP_SECONDS) * smooth(seconds / STRIKE_SECONDS)
                        : SOURCE_STRIKE_SECONDS + (SOURCE_FOLLOW_THROUGH_SECONDS - SOURCE_STRIKE_SECONDS)
                            * smooth((seconds - STRIKE_SECONDS) / (FOLLOW_THROUGH_SECONDS - STRIKE_SECONDS));
                result = sourceAttack(sourceTime);
                alignElbow(result, 1 - smooth(seconds / STRIKE_SECONDS));
            } else result = blendPose(sourceAttack(SOURCE_FOLLOW_THROUGH_SECONDS), idle,
                    smooth((seconds - FOLLOW_THROUGH_SECONDS) / (RECOVER_SECONDS - FOLLOW_THROUGH_SECONDS)));
        } else result = rig.localPose(frame.clip(), frame.seconds(), "", 0);
        if (frame.previous() != null) {
            Matrix4f[] previous = localPose(frame.previous());
            for (int i = 0; i < result.length; i++) result[i] = blend(previous[i], result[i], frame.blend());
        }
        if (adapted(frame)) attachKnife(result);
        return result;
    }

    private Matrix4f[] chargePose(float progress, float heldSeconds) {
        Matrix4f[] result = blendPose(idle, windup, smooth(progress));
        float tension = smooth(heldSeconds / .20f);
        float tremor = tension * (float) (Math.sin(heldSeconds * 37) + .35 * Math.sin(heldSeconds * 53));
        translateElbow(result, new Vector3f(0, .035f * tremor, .025f * tremor));
        return result;
    }

    private Matrix4f[] sourceAttack(float seconds) {
        Matrix4f[] result = rig.localPose("melee_push", seconds, "", 0);
        // Keep the equipped skin-arm locators while following the authored elbow
        // and wrist motion, so charging never changes the player's arm dimensions.
        result[hand] = new Matrix4f(idle[hand]);
        result[supportHand] = new Matrix4f(idle[supportHand]);
        return result;
    }

    private Vector3f palm(Matrix4f[] pose) {
        return new Matrix4f(pose[hand]).rotateZ((float) Math.PI).transformPosition(new Vector3f(-6, 10, 0));
    }

    private void translateElbow(Matrix4f[] local, Vector3f offset) {
        int parent = rig.index(rig.bones().get(elbow).parent());
        Vector3f translation = parent < 0 ? new Vector3f(offset)
                : new Matrix4f(worldPose(local)[parent]).invert().transformDirection(new Vector3f(offset));
        Matrix4f matrix = local[elbow];
        matrix.setTranslation(matrix.getTranslation(new Vector3f()).add(translation));
    }

    private void alignElbow(Matrix4f[] local, float weight) {
        Matrix4f[] world = worldPose(local);
        int parent = rig.index(rig.bones().get(elbow).parent());
        Matrix4f parentInverse = parent < 0 ? new Matrix4f() : new Matrix4f(world[parent]).invert();
        local[elbow] = parentInverse.mul(blend(new Matrix4f(), windupAlignment, weight)).mul(world[elbow]);
    }

    private void attachKnife(Matrix4f[] local) {
        Matrix4f[] world = worldPose(local);
        int parent = rig.index(rig.bones().get(knife).parent());
        Vector3f target = new Matrix4f(world[parent]).invert().transformPosition(palm(world));
        Vector3f current = local[knife].transformPosition(new Vector3f(itemGrip));
        local[knife].setTranslation(local[knife].getTranslation(new Vector3f()).add(target.sub(current)));
    }

    private static boolean adapted(McsKnifeTimeline.Frame frame) {
        return frame.clip().equals(McsKnifeTimeline.CHARGE_CLIP) || frame.clip().equals(McsKnifeTimeline.CHARGED_ATTACK_CLIP)
                || (frame.previous() != null && adapted(frame.previous()));
    }

    private static Matrix4f[] blendPose(Matrix4f[] from, Matrix4f[] to, float t) {
        Matrix4f[] result = new Matrix4f[from.length];
        for (int i = 0; i < result.length; i++) result[i] = blend(from[i], to[i], t);
        return result;
    }

    /** Zero velocity and acceleration at the ends, including the long-hold tremor fade-in. */
    private static float smooth(float t) {
        float p = Math.max(0, Math.min(1, t));
        return p * p * p * (10 + p * (-15 + 6 * p));
    }

    private static Matrix4f blend(Matrix4f from, Matrix4f to, float t) {
        Vector3f position = from.getTranslation(new Vector3f()).lerp(to.getTranslation(new Vector3f()), t);
        Vector3f fromScale = from.getScale(new Vector3f()), toScale = to.getScale(new Vector3f());
        boolean fromVisible = Math.min(fromScale.x, Math.min(fromScale.y, fromScale.z)) > .00001f;
        boolean toVisible = Math.min(toScale.x, Math.min(toScale.y, toScale.z)) > .00001f;
        // The source temporarily hides the knife with zero scale; that matrix has no rotation.
        Quaternionf fromRotation = fromVisible ? from.getUnnormalizedRotation(new Quaternionf())
                : toVisible ? to.getUnnormalizedRotation(new Quaternionf()) : new Quaternionf();
        Quaternionf toRotation = toVisible ? to.getUnnormalizedRotation(new Quaternionf()) : new Quaternionf(fromRotation);
        Quaternionf rotation = fromRotation.slerp(toRotation, t);
        Vector3f scale = fromScale.lerp(toScale, t);
        return new Matrix4f().translationRotateScale(position, rotation, scale);
    }
}
