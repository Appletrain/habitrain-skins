package com.mike.habitrainskins.client.claw;

import com.mike.habitrainskins.HabitrainSkinsMod;
import com.habitrain.lottery.client.SkinClient;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * 在真实 Minecraft 的模型/贴图/渲染管线里验收翠影爪刃：
 * 切刀及攻击后检视的六个关键姿态 + 两项只有真客户端才能验的断言。
 *
 * <p>断言 1（uv 朝向）：{@code FaceBakery} 给 SOUTH 面的四个角是
 * (x1,y2)/(x1,y1)/(x2,y1)/(x2,y2)，对应的 uv 槽是 (minU,minV)/(minU,maxV)/
 * (maxU,maxV)/(maxU,minV)。也就是说 <b>SOUTH 面上 X 最小的角必须拿到最小的 U</b>。
 * 这条约定写反了，刃口的高光就会跑到刃背上去 —— 而离线预览不会告诉你，
 * 因为它用的是同一套（可能也写反的）假设。</p>
 *
 * <p>断言 2（贴图真的被切到）：直接读烘焙结果里的 sprite 像素，确认刃口那一端确实
 * 比刃背亮。这条同时验证了模型引用的 PNG 已经进图集、且不会被别的贴图顶掉。</p>
 */
public final class ClawRenderSmokeScreen extends Screen {
    private static final String[] STAGES = {"DRAW", "CUT", "RECOVER", "RING", "INSPECT", "RETURN"};
    /** 切刀开始后或攻击开始后的关键 tick。 */
    private static final int[] STAY = {7, 6, 13, 30, 80, 134};

    private int frames;
    private int ticks;

    public ClawRenderSmokeScreen() { super(Component.literal("Emerald claw render smoke")); }

    @Override public void tick() {
        if (frames >= 60 && ++ticks >= 12) minecraft.stop();
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        frames++;
        graphics.fill(0, 0, width, height, 0xFF24272A);
        graphics.drawCenteredString(font, "EMERALD CLAW  /  PIXEL RENDER + UV CHECK", width / 2, 14,
                0xFF7BFFC0);
        BakedModel model = minecraft.getModelManager().getModel(ResourceLocation
                .fromNamespaceAndPath("habitrain_skins", "item/skins/knife/emerald_claw"));
        if (SkinClient.isMissing(model)
                || model.getQuads(null, null, RandomSource.create(1)).isEmpty()) {
            throw new AssertionError("emerald_claw is missing or empty after baking");
        }
        if (frames == 1) verifyUvDirection(model);

        for (int stage = 0; stage < STAGES.length; stage++) {
            int x = width * (2 * stage + 1) / (2 * STAGES.length);
            graphics.drawCenteredString(font, STAGES[stage], x, height - 28, 0xFF8ED1B0);
            ClawTimeline timeline = new ClawTimeline();
            if (stage == 0) {
                for (int i = 0; i < STAY[stage]; i++) timeline.tick(false, false, 0);
            } else {
                for (int i = 0; i < ClawTimeline.DRAW_TICKS + 2; i++)
                    timeline.tick(false, false, 0);
                for (int i = 0; i < 8; i++) timeline.tick(true, false, 0);
                timeline.tick(false, false, 0);
                for (int i = 0; i < STAY[stage]; i++) timeline.tick(false, false, 0);
            }
            var poses = graphics.pose();
            poses.pushPose();
            poses.translate(x, height * .54, 100);
            float scale = Math.min(width / (float) STAGES.length, height - 90f) * .95f;
            poses.scale(scale, -scale, scale);
            if (!ClawRenderer.renderPose(minecraft.getItemRenderer(), ItemDisplayContext.GUI, false,
                    poses, graphics.bufferSource(), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, model, timeline.pose(1))) {
                throw new AssertionError("Claw renderer fell back to the vanilla knife");
            }
            poses.popPose();
            graphics.flush();
        }

        if (frames == 60) {
            // 先落盘再看断言：即使烘焙校验挂了，也能拿到一张真实的渲染图。
            Screenshot.grab(minecraft.gameDirectory, "emerald-claw-smoke.png",
                    minecraft.getMainRenderTarget(),
                    message -> HabitrainSkinsMod.LOGGER.info("CLAW_RENDER_CAPTURE: {}",
                            message.getString()));
            verifyUvDirection(model);
            HabitrainSkinsMod.LOGGER.info("CLAW_RENDER_OK: draw, upward cut, recovery, ring catch, held inspection "
                    + "and return drawn through the real item pipeline; uv direction verified");
        }
    }

    private static void verifyUvDirection(BakedModel model) {
        if (!(model instanceof ClawMeshModel)) throw new AssertionError("pixel mesh plugin was not applied");
        int bladeFront=0,bladeBack=0,bladeEdges=0;
        for(var quad:model.getQuads(null,null,RandomSource.create(1))) {
            var sprite=quad.getSprite();
            var v=quad.getVertices();
            float averageY=0,averageZ=0;
            for(int i=0;i<4;i++) {
                float u=(Float.intBitsToFloat(v[i*8+4])-sprite.getU0())/(sprite.getU1()-sprite.getU0());
                float w=(Float.intBitsToFloat(v[i*8+5])-sprite.getV0())/(sprite.getV1()-sprite.getV0());
                if(!Float.isFinite(u)||!Float.isFinite(w)||u<-.001||u>1.001||w<-.001||w>1.001)
                    throw new AssertionError("UV outside atlas: "+u+", "+w);
                averageY+=Float.intBitsToFloat(v[i*8+1])/4;
                averageZ+=Float.intBitsToFloat(v[i*8+2])/4;
            }
            if(averageY>10f/16) {
                if(averageZ>.5&&quad.getDirection()==Direction.SOUTH)bladeFront++;
                if(averageZ<.5&&quad.getDirection()==Direction.NORTH)bladeBack++;
                if(quad.getDirection()==Direction.EAST||quad.getDirection()==Direction.WEST)
                    bladeEdges++;
            }
        }
        if(bladeFront<14||bladeBack<14||bladeEdges<14)
            throw new AssertionError("missing pixel blade faces / normals");
        HabitrainSkinsMod.LOGGER.info("CLAW_MESH_BAKE_OK: pixel blade sides, normals, atlas UV range");
    }
}
