package com.mike.habitrainskins.client.wand;

import com.mike.habitrainskins.HabitrainSkinsMod;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;

/** 在真实 Minecraft 模型/贴图/渲染管线中直接验收三个阶段；不修改存档。 */
public final class WandRenderSmokeScreen extends Screen {
    private int frames;
    private int ticks;
    public WandRenderSmokeScreen() { super(Component.literal("Astral wand render smoke")); }
    @Override public void tick() {
        if (frames >= 60 && ++ticks >= 12) minecraft.stop();
    }
    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        frames++;
        graphics.fill(0, 0, width, height, 0xFF24272A);
        graphics.drawCenteredString(font, "ASTRAL DREAMWEAVER  /  3D RENDER CHECK", width/2, 15, 0xFFBDEFFF);
        String[] labels = {"IDLE / ORBIT", "6 TICKS / BLUE + RED", "RELEASE / CRYSTAL BURST"};
        float t = frames * .25f;
        for (int i=0; i<3; i++) {
            int x = width*(2*i+1)/6;
            graphics.drawCenteredString(font, labels[i], x, height-35, 0xFF8EB9D1);
            WandTimeline timeline = new WandTimeline();
            for (int j=0; j<20; j++) timeline.tick(false);
            if (i != 0) for (int j=0; j<6; j++) timeline.tick(true);
            if (i==2) for (int j=0;j<3;j++) timeline.tick(false);
            var poses = graphics.pose();
            poses.pushPose();
            poses.translate(x, height*.52, 100);
            float scale = Math.min(width/3f, height-80)*.75f;
            poses.scale(scale,-scale,scale);
            var model = minecraft.getModelManager().getModel(ResourceLocation.fromNamespaceAndPath(
                    "habitrain_skins", "item/skins/knife/astral_wand"));
            if (!AstralWandRenderer.renderPose(minecraft.getItemRenderer(), ItemDisplayContext.GUI, false,
                    poses, graphics.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    model, timeline.pose(1), t)) throw new AssertionError("Wand renderer fell back");
            poses.popPose();
            graphics.flush();
        }
        if (frames==60) {
            Screenshot.grab(minecraft.gameDirectory, "astral-wand-smoke.png", minecraft.getMainRenderTarget(),
                    message -> HabitrainSkinsMod.LOGGER.info("ASTRAL_RENDER_CAPTURE: {}",message.getString()));
            HabitrainSkinsMod.LOGGER.info("ASTRAL_RENDER_OK: idle, 6-tick blue/red crystal, release shards rendered through actual item pipeline");
        }
    }
}
