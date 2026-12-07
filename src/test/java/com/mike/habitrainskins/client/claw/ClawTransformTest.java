package com.mike.habitrainskins.client.claw;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the production transform with vanilla centring and ItemInHandLayer. */
class ClawTransformTest {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    static List<ClawTimeline.Pose> poses() {
        var timeline = new ClawTimeline();
        var result = new ArrayList<ClawTimeline.Pose>();
        for (int i=0;i<=ClawTimeline.DRAW_TICKS+1;i++) {
            for (float p : new float[]{0,.25f,.5f,.75f}) result.add(timeline.pose(p));
            timeline.tick(false,false,0);
        }
        for (int i=0;i<8;i++) timeline.tick(true,false,0);
        timeline.tick(false,false,0);
        for (int i=0;i<=ClawTimeline.ATTACK_TICKS+1;i++) {
            for (float p : new float[]{0,.25f,.5f,.75f}) result.add(timeline.pose(p));
            timeline.tick(false,false,0);
        }
        return result;
    }

    @Test void selectedGripRemainsInTheRealPalmInBothHandsForTheWholeAnimation() throws Exception {
        var model = net.minecraft.client.renderer.block.model.BlockModel.fromString(Files.readString(Path.of(
                "src/main/resources/assets/habitrain_skins/models/item/skins/knife/emerald_claw.json")))
                ;
        for (boolean left : new boolean[]{false,true}) {
            for (String view : new String[]{"firstperson","thirdperson"}) {
                var display=model.getTransforms().getTransform(net.minecraft.world.item.ItemDisplayContext.valueOf(
                        (view.equals("firstperson")?"FIRST_PERSON":"THIRD_PERSON")+(left?"_LEFT_HAND":"_RIGHT_HAND")));
                for (var motion:poses()) {
                    PoseStack poses = new PoseStack();
                    poses.mulPose(new org.joml.Quaternionf().rotationX(-(float)Math.PI/2));
                    poses.mulPose(new org.joml.Quaternionf().rotationY((float)Math.PI));
                    poses.translate((left?-1:1)/16f,2/16f,-10/16f);
                    display.apply(left,poses);
                    ClawRenderer.applyMotion(poses,motion,left,view.equals("firstperson"));
                    poses.translate(-.5,-.5,-.5);
                    float x=ClawRenderer.FIST_X+(ClawRenderer.RING_X-ClawRenderer.FIST_X)*motion.ringGrip();
                    float y=ClawRenderer.FIST_Y+(ClawRenderer.RING_Y-ClawRenderer.FIST_Y)*motion.ringGrip();
                    Vector3f hand=poses.last().pose().transformPosition(new Vector3f(x/16,y/16,.5f));
                    assertEquals((left?1:-1)/16f,hand.x,1e-5f,view+" palm X");
                    assertEquals(.5f,hand.y,1e-5f,view+" palm Y");
                    assertEquals(0,hand.z,1e-5f,view+" palm Z");
                    if((motion.drawRoll()>.001f && motion.drawRoll()<.999f)
                            || (motion.inspectRoll()>.001f && motion.inspectRoll()<.999f))
                        assertEquals(1,motion.ringGrip(),1e-5f,"ring must be seated during every roll frame");
                }
            }
        }
    }

    @Test void animationEndsOnIdleAndExportsProductionMatricesForThePreview() throws Exception {
        var frames=new ArrayList<float[]>();
        PoseStack idlePose=new PoseStack();
        ClawRenderer.applyMotion(idlePose,ClawTimeline.Pose.IDLE,false);
        idlePose.translate(-.5,-.5,-.5);
        Matrix4f idle=new Matrix4f(idlePose.last().pose());
        Matrix4f last=null;
        for(var motion:poses()) {
            PoseStack poses=new PoseStack();
            ClawRenderer.applyMotion(poses,motion,false);
            poses.translate(-.5,-.5,-.5);
            last=new Matrix4f(poses.last().pose());
            frames.add(last.get(new float[16]));
        }
        assertTrue(idle.equals(last,1e-5f),"final frame must settle exactly on idle");
        Files.createDirectories(Path.of("build/preview"));
        Files.writeString(Path.of("build/preview/claw-motion.json"),new Gson().toJson(frames));
    }

    @Test void asymmetricHookMirrorsAcrossBothHandsThroughoutDrawCutAndInspection() throws Exception {
        var model = net.minecraft.client.renderer.block.model.BlockModel.fromString(Files.readString(Path.of(
                "src/main/resources/assets/habitrain_skins/models/item/skins/knife/emerald_claw.json")));
        for (boolean first : new boolean[]{true, false}) {
            for (var motion : poses()) {
                Matrix4f[] matrices = new Matrix4f[2];
                for (int hand = 0; hand < 2; hand++) {
                    boolean left = hand == 1;
                    var context = net.minecraft.world.item.ItemDisplayContext.valueOf(
                            (first ? "FIRST_PERSON" : "THIRD_PERSON") + (left ? "_LEFT_HAND" : "_RIGHT_HAND"));
                    PoseStack poses = new PoseStack();
                    poses.mulPose(new org.joml.Quaternionf().rotationX(-(float) Math.PI / 2));
                    poses.mulPose(new org.joml.Quaternionf().rotationY((float) Math.PI));
                    poses.translate((left ? -1 : 1) / 16f, 2 / 16f, -10 / 16f);
                    model.getTransforms().getTransform(context).apply(left, poses);
                    ClawRenderer.applyMotion(poses, motion, left, first);
                    poses.translate(-.5, -.5, -.5);
                    matrices[hand] = new Matrix4f(poses.last().pose());
                }
                for (Vector3f point : new Vector3f[]{new Vector3f(6.125f, 15.875f, 7.54f),
                        new Vector3f(10.75f, 11, 8.46f), new Vector3f(6.92f, 1.72f, 8)}) {
                    var right = matrices[0].transformPosition(new Vector3f(point).div(16));
                    var left = matrices[1].transformPosition(new Vector3f(point.x, point.y, 16 - point.z).div(16));
                    assertEquals(-right.x, left.x, 2e-5f, "hook X mirror");
                    assertEquals(right.y, left.y, 2e-5f, "hook Y mirror");
                    assertEquals(right.z, left.z, 2e-5f, "hook depth mirror");
                }
            }
        }
    }

    @Test void risingCutMatchesTheReferenceHookAndCuttingEdgeDirection() throws Exception {
        var model = net.minecraft.client.renderer.block.model.BlockModel.fromString(Files.readString(Path.of(
                "src/main/resources/assets/habitrain_skins/models/item/skins/knife/emerald_claw.json")));
        for (boolean left : new boolean[]{false, true}) {
            var display = model.getTransforms().getTransform(left
                    ? net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                    : net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
            var timeline = new ClawTimeline();
            for (int i = 0; i < ClawTimeline.DRAW_TICKS + 2; i++) timeline.tick(false, false, 0);
            timeline.tick(false, true, 0);
            for (int age = 0; age <= 14; age++) {
                for (float partial : new float[]{0, .25f, .5f, .75f, 1}) {
                    var motion = timeline.pose(partial);
                    if (age - 1 + partial < 6) continue;
                    var arm = ClawArmPose.firstPerson(!left, 0, 0, motion);
                    PoseStack poses = new PoseStack();
                    poses.mulPose(new org.joml.Quaternionf().rotationZYX(arm.z, arm.y, arm.x));
                    poses.mulPose(new org.joml.Quaternionf().rotationX(-(float) Math.PI / 2));
                    poses.mulPose(new org.joml.Quaternionf().rotationY((float) Math.PI));
                    poses.translate((left ? -1 : 1) / 16f, 2 / 16f, -10 / 16f);
                    display.apply(left, poses);
                    ClawRenderer.applyMotion(poses, motion, left, true);
                    poses.translate(-.5, -.5, -.5);
                    var matrix = poses.last().pose();
                    var palm = matrix.transformPosition(new Vector3f(ClawRenderer.FIST_X / 16,
                            ClawRenderer.FIST_Y / 16, .5f));
                    // Landmarks from the shipped pixel mesh, including both sides of the curve.
                    var root = matrix.transformPosition(new Vector3f(9.5f / 16, 9 / 16f, .5f));
                    var tip = matrix.transformPosition(new Vector3f(6.125f / 16, 15.875f / 16, .5f));
                    var edge = matrix.transformPosition(new Vector3f(8.5f / 16, 11 / 16f, .5f));
                    var spine = matrix.transformPosition(new Vector3f(10.75f / 16, 11 / 16f, .5f));
                    // Player rendering flips X: positive model X is screen-left for the right hand.
                    assertTrue((tip.x - palm.x) * (left ? -1 : 1) > .2f,
                            "tip must remain visible on the inside of the fist, left=" + left);
                    assertTrue(tip.y < root.y - .08f,
                            "reference tip hooks UP, not down, at age " + age + ", left=" + left);
                    assertTrue(edge.y < spine.y - .04f,
                            "concave cutting edge must face above the spine at age " + age + ", left=" + left);
                }
                timeline.tick(false, false, 0);
            }
        }
    }
}
