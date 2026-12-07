package com.mike.habitrainskins.mixin.client;

import com.habitrain.lottery.client.gui.SkinWardrobeScreen;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mike.habitrainskins.client.WardrobePreviewMotion;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SkinWardrobeScreen.class)
public abstract class SkinWardrobeScreenMixin {
    @WrapMethod(method = "render")
    private void habitrain_skins$withoutPreviewBob(GuiGraphics graphics, int mouseX, int mouseY,
            float delta, Operation<Void> original) {
        WardrobePreviewMotion.render(() -> original.call(graphics, mouseX, mouseY, delta));
    }
}
