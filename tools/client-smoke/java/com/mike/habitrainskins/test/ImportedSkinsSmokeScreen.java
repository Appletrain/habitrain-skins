package com.mike.habitrainskins.test;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinItems;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinQuality;
import com.habitrain.lottery.client.SkinClient;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.HabitrainSkinsRegistry;
import com.mike.habitrainskins.ImportedSkins;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Verify and capture every imported skin through the actual skin item renderer. */
public final class ImportedSkinsSmokeScreen extends Screen {
    private static final ItemDisplayContext[] CONTEXTS = {
            ItemDisplayContext.GUI, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
            ItemDisplayContext.THIRD_PERSON_LEFT_HAND, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
            ItemDisplayContext.FIRST_PERSON_LEFT_HAND, ItemDisplayContext.GROUND, ItemDisplayContext.FIXED
    };
    private final ItemStack[] stacks = new ItemStack[ImportedSkins.DEFINITIONS.size() + 1];
    private int contextIndex;
    private int frames;
    private int ticks;

    public ImportedSkinsSmokeScreen() {
        super(Component.literal("Imported Blockbench skins"));
        for (int i = 0; i < stacks.length; i++) {
            var skin = skinAt(i);
            var registered = HabiSkinApi.find(skin.type(), skin.id()).orElseThrow();
            if (i < ImportedSkins.DEFINITIONS.size() &&
                    (registered.quality() != SkinQuality.BLUE || registered.color() != SkinQuality.BLUE.color())) {
                throw new AssertionError("Imported skin is not blue: " + skin);
            }
            stacks[i] = SkinItems.styled(skin.type(), skin.id());
            if (stacks[i].isEmpty()) throw new AssertionError("No skin substrate: " + skin);
        }
        if (HabitrainSkinsRegistry.ownDefinitions().size() != 14) {
            throw new AssertionError("Expected fourteen skins in own registry");
        }
    }

    private static SkinDefinition skinAt(int index) {
        return index < ImportedSkins.DEFINITIONS.size() ? ImportedSkins.DEFINITIONS.get(index)
                : HabiSkinApi.find("knife", "emerald_claw").orElseThrow();
    }

    private static float visibleLength(BakedModel model, ItemDisplayContext context) {
        float[] min = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
        float[] max = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        for (var quad : model.getQuads(null, null, RandomSource.create())) {
            int[] vertices = quad.getVertices();
            for (int vertex = 0; vertex < 4; vertex++) {
                for (int axis = 0; axis < 3; axis++) {
                    float value = Float.intBitsToFloat(vertices[vertex * 8 + axis]);
                    min[axis] = Math.min(min[axis], value);
                    max[axis] = Math.max(max[axis], value);
                }
            }
        }
        float length = Math.max(max[0] - min[0], Math.max(max[1] - min[1], max[2] - min[2]));
        return length * model.getTransforms().getTransform(context).scale.x();
    }

    @Override
    protected void init() {
        var reference = minecraft.getModelManager().getModel(skinAt(ImportedSkins.DEFINITIONS.size()).model());
        for (var skin : ImportedSkins.DEFINITIONS) {
            for (boolean held : new boolean[]{false, true}) {
                var model = minecraft.getModelManager().getModel(skin.model(held));
                if (SkinClient.isMissing(model) || model.getQuads(null, null, RandomSource.create()).isEmpty()) {
                    throw new AssertionError("Missing or empty imported model: " + skin.model(held));
                }
                for (var context : CONTEXTS) {
                    float expected = visibleLength(reference, context);
                    float actual = visibleLength(model, context);
                    if (Math.abs(actual - expected) > 0.0001f) {
                        throw new AssertionError("Size differs from emerald claw: " + skin.id() + " / " + context
                                + " / " + actual + " vs " + expected);
                    }
                }
            }
        }
        HabitrainSkinsMod.LOGGER.info("IMPORTED_SKINS_ASSETS_OK: seven blue definitions, fourteen nonempty baked models, fourteen owned skins");
        HabitrainSkinsMod.LOGGER.info("IMPORTED_SKINS_SIZE_OK: all seven skins match emerald claw in seven contexts, including both model variants");
    }

    @Override
    public void tick() {
        if (frames < 40 || ++ticks < 6) return;
        if (++contextIndex == CONTEXTS.length) {
            HabitrainSkinsMod.LOGGER.info("IMPORTED_SKINS_RENDER_OK: seven skins plus emerald claw reference in seven contexts");
            minecraft.stop();
        }
        frames = 0;
        ticks = 0;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (contextIndex >= CONTEXTS.length) return;
        frames++;
        var context = CONTEXTS[contextIndex];
        graphics.fill(0, 0, width, height, 0xFF192129);
        graphics.drawCenteredString(font, "SIZE REFERENCE / EMERALD CLAW", width / 2, 7, 0xFFE1E5EB);
        graphics.drawCenteredString(font, context.toString(), width / 2, 18, 0xFFABB9C6);
        for (int i = 0; i < stacks.length; i++) {
            var skin = skinAt(i);
            boolean reference = i == ImportedSkins.DEFINITIONS.size();
            int cellHeight = (height - 36) / 3;
            int cellTop = 30 + (i / 3) * cellHeight;
            int x = width * (2 * (i % 3) + 1) / 6;
            int y = cellTop + (cellHeight - 26) / 2;
            var poses = graphics.pose();
            poses.pushPose();
            poses.translate(x, y, 100);
            float scale = Math.min(width / 3f, cellHeight - 26f) * .78f;
            poses.scale(scale, -scale, scale);
            minecraft.getItemRenderer().render(stacks[i], context,
                    context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                    poses, graphics.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    minecraft.getItemRenderer().getModel(stacks[i], null, null, 0));
            poses.popPose();
            graphics.flush();
            int labelY = cellTop + cellHeight - 22;
            graphics.drawCenteredString(font, skin.id(), x, labelY, reference ? 0xFF78E4BC : skin.quality().color());
            graphics.drawCenteredString(font, reference ? "REFERENCE" : skin.type() + " / " + skin.quality().name(),
                    x, labelY + 11, reference ? 0xFF78E4BC : skin.quality().color());
        }
        if (frames == 40) {
            Screenshot.grab(minecraft.gameDirectory, "imported-skins-" + context.name().toLowerCase(java.util.Locale.ROOT) + ".png",
                    minecraft.getMainRenderTarget(), message -> HabitrainSkinsMod.LOGGER.info("IMPORTED_SKINS_CAPTURE: {}", message.getString()));
        }
    }
}
