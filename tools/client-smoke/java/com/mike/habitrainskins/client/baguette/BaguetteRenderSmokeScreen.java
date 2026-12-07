package com.mike.habitrainskins.client.baguette;

import com.habitrain.lottery.api.skin.SkinItems;
import com.mike.habitrainskins.BaguetteSkin;
import com.mike.habitrainskins.HabitrainSkinsMod;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Runs the actual skinned ItemRenderer path for every damage stage, then captures it. */
public final class BaguetteRenderSmokeScreen extends Screen {
    private int frames;
    private int ticks;
    private final ItemStack[] stacks = new ItemStack[6];
    public BaguetteRenderSmokeScreen() {
        super(Component.literal("Baguette render smoke"));
        for (int stage = 0; stage < 6; stage++) {
            stacks[stage] = SkinItems.styled("bat", "baguette");
            for (int hit = 0; hit < stage; hit++) BaguetteSkin.chip(stacks[stage]);
        }
    }
    @Override public void tick() { if (frames >= 60 && ++ticks == 12) BaguetteWorldSmoke.start(minecraft); }
    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        frames++;
        graphics.fill(0, 0, width, height, 0xFF191E22);
        graphics.drawCenteredString(font, "BAGUETTE / SIX WEAR STAGES", width/2, 12, 0xFFFFDB93);
        String[] names = {"FRESH", "CHIPPED", "CRACKED", "BROKEN TIP", "TORN CRUST", "FINAL / STILL USABLE"};
        for (int stage = 0; stage < 6; stage++) {
            int x = width*(2*(stage%3)+1)/6;
            int y = (int)(height*(stage < 3 ? .3 : .74));
            var poses = graphics.pose(); poses.pushPose();
            poses.translate(x, y, 100);
            float scale = Math.min(width/3f, height*.42f)*.82f;
            poses.scale(scale, -scale, scale);
            minecraft.getItemRenderer().render(stacks[stage], ItemDisplayContext.GUI, false, poses,
                    graphics.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    minecraft.getItemRenderer().getModel(stacks[stage], null, null, 0));
            poses.popPose(); graphics.flush();
            graphics.drawCenteredString(font, stage+" / "+names[stage], x, (int)(y+height*.18), 0xFFD9BC8A);
        }
        if (frames == 60) {
            Screenshot.grab(minecraft.gameDirectory, "baguette-smoke.png", minecraft.getMainRenderTarget(),
                    message -> HabitrainSkinsMod.LOGGER.info("BAGUETTE_RENDER_CAPTURE: {}", message.getString()));
            HabitrainSkinsMod.LOGGER.info("BAGUETTE_RENDER_OK: six stages through the actual skinned item pipeline");
        }
    }
}
