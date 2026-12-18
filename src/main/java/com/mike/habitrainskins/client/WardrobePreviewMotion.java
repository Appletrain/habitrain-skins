package com.mike.habitrainskins.client;

import com.habitrain.lottery.api.skin.client.CustomSkinRenderPipeline;

/** The workbench uses the same preview scope as the in-game wardrobe. */
public final class WardrobePreviewMotion {
    private WardrobePreviewMotion() {}
    public static boolean rendering() { return CustomSkinRenderPipeline.renderingWardrobe(); }
    public static void render(Runnable action) { CustomSkinRenderPipeline.inWardrobe(action); }
}
