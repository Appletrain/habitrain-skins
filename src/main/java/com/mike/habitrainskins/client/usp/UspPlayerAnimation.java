package com.mike.habitrainskins.client.usp;

import com.mike.habitrainskins.client.PoseMath;
import com.mike.habitrainskins.client.pistol.ImportedPistol;
import com.mike.habitrainskins.client.pistol.PistolArmPose;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Third-person aiming and support-hand reach share the imported gun's magazine pose. */
public final class UspPlayerAnimation implements IAnimation {
    private final AbstractClientPlayer player;
    private float partial;
    private UspPlayerAnimation(AbstractClientPlayer player) { this.player = player; }

    public static void register() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) ->
                stack.addAnimLayer(910,new UspPlayerAnimation(player)));
    }

    @Override public boolean isActive() {
        return player.isAlive() && !player.isSpectator() && !player.isSleeping() && !player.isFallFlying()
                && !player.isVisuallySwimming() && ImportedPistol.of(player.getMainHandItem()) != null;
    }
    @Override public void setupAnim(float tickDelta) { partial = tickDelta; }
    @Override public FirstPersonMode getFirstPersonMode(float tickDelta) { return FirstPersonMode.NONE; }

    private long cachedTick = Long.MIN_VALUE;
    private float cachedPartial = Float.NaN;
    private ImportedPistol cachedPistol;
    private boolean cachedRight;
    private float cachedPitch = Float.NaN;
    private float cachedYaw = Float.NaN;
    private Vec3f cachedSupportRot;
    private Vec3f cachedSupportPos;

    @Override public Vec3f get3DTransform(String part, TransformType type, float tickDelta, Vec3f original) {
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        boolean holding = part.equals(right ? "rightArm" : "leftArm");
        boolean support = part.equals(right ? "leftArm" : "rightArm");
        if ((!holding && !support) || (type != TransformType.POSITION && type != TransformType.ROTATION)) return original;
        float pitch = player.getViewXRot(partial)*Mth.DEG_TO_RAD;
        float yaw = Mth.wrapDegrees(Mth.rotLerp(partial,player.yHeadRotO,player.yHeadRot)
                - Mth.rotLerp(partial,player.yBodyRotO,player.yBodyRot))*Mth.DEG_TO_RAD;
        Vector3f rotation = PistolArmPose.holding(right,pitch,yaw);
        if (holding) return type == TransformType.ROTATION ? vector(rotation) : original;
        if (!player.getOffhandItem().isEmpty()) return original;
        ImportedPistol pistol = ImportedPistol.of(player.getMainHandItem());
        var rig = UspPistolModels.rig(pistol);
        if (rig == null) return original;
        int leftIdx = rig.index("lefthand_pos");
        if (leftIdx < 0) return original;

        long tick = player.tickCount;
        if (cachedTick != tick || cachedPartial != partial || cachedPistol != pistol
                || cachedRight != right || cachedPitch != pitch || cachedYaw != yaw
                || cachedSupportRot == null || cachedSupportPos == null) {
            var frame = UspAnimation.frame(player);
            var bones = rig.pose(frame.action(),frame.seconds(),"",0);
            // Source hand locator includes the player arm's own shoulder/palm offset.
            Matrix4f anchor = new Matrix4f(bones[leftIdx]).rotateZ((float)Math.PI);
            Vector3f target = anchor.transformPosition(new Vector3f(4,10,0));
            rig.displayBasis().transformPosition(target);
            PistolArmPose.gunTransform(right,rotation).transformPosition(target);
            Vector3f shoulder = new Vector3f(right ? 5 : -5,2,0);
            Vector3f palm = new Vector3f(right ? 1 : -1,8,0);
            Quaternionf arm = new Quaternionf().rotationTo(new Vector3f(palm).normalize(),
                    new Vector3f(target).sub(shoulder).normalize());
            Vector3f angles = PoseMath.zyxEuler(arm);
            Vector3f offset = new Matrix4f().rotateZYX(angles.z,angles.y,angles.x).transformDirection(palm);
            // Bound the shoulder reach for Minecraft's shorter third-person arms.
            Vector3f reach = target.sub(offset).sub(shoulder);
            if (reach.length() > 5) reach.normalize(5);
            cachedTick = tick;
            cachedPartial = partial;
            cachedPistol = pistol;
            cachedRight = right;
            cachedPitch = pitch;
            cachedYaw = yaw;
            cachedSupportRot = vector(angles);
            cachedSupportPos = vector(shoulder.add(reach));
        }
        return type == TransformType.ROTATION ? cachedSupportRot : cachedSupportPos;
    }

    private static Vec3f vector(Vector3f v) { return new Vec3f(v.x,v.y,v.z); }
}
