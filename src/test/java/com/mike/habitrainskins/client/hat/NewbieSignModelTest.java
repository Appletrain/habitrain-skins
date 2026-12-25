package com.mike.habitrainskins.client.hat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mike.habitrainskins.NewbieSignSkin;
import com.mike.habitrainskins.StaticSkinSpecs;
import net.minecraft.client.renderer.block.model.BlockModel;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class NewbieSignModelTest {

    private static final Path SKIN_MODEL =
            Path.of("src/main/resources/assets/habitrain_skins/models/item/skins/hat/newbie_sign.json");
    private static final Path DEFAULT_MODEL =
            Path.of("src/main/resources/assets/habitrain_skins/models/item/newbie_sign.json");

    @Test
    void vanillaParserAcceptsNewbieSignAndSubstrateModels() throws Exception {
        String skinJson = Files.readString(SKIN_MODEL);
        var skinModel = BlockModel.fromString(skinJson);
        assertFalse(skinModel.getElements().isEmpty());

        String defaultJson = Files.readString(DEFAULT_MODEL);
        assertNotNull(BlockModel.fromString(defaultJson));
        assertTrue(StaticSkinSpecs.isOwnSkin(NewbieSignSkin.TYPE, NewbieSignSkin.SKIN_ID));
    }

    @Test
    void signPlanksExposeNonMirroredDoubleSidedTextAndExactHeadAnchors() throws Exception {
        JsonObject root = JsonParser.parseString(Files.readString(SKIN_MODEL)).getAsJsonObject();
        var elements = root.getAsJsonArray("elements");
        assertTrue(elements.size() >= 60, "Expected rich 3D geometry for pipes, planks, clamps and vines");

        int doubleSidedPlankCount = 0;
        float minY = Float.POSITIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (JsonElement raw : elements) {
            JsonObject el = raw.getAsJsonObject();
            minY = Math.min(minY, el.getAsJsonArray("from").get(1).getAsFloat());
            maxY = Math.max(maxY, el.getAsJsonArray("to").get(1).getAsFloat());
            JsonObject faces = el.getAsJsonObject("faces");
            if (faces.has("north") && faces.has("south")) {
                var nuv = faces.getAsJsonObject("north").getAsJsonArray("uv");
                var suv = faces.getAsJsonObject("south").getAsJsonArray("uv");
                // The 96x68 sign face occupies UV u in [0, 12], v in [0, 8.5].
                if (nuv.get(0).getAsFloat() == 0.0f && nuv.get(2).getAsFloat() == 12.0f) {
                    assertTrue(nuv.get(0).getAsFloat() < nuv.get(2).getAsFloat());
                    assertTrue(nuv.get(1).getAsFloat() < nuv.get(3).getAsFloat());
                    assertEquals(nuv, suv, "Back sign face must match front non-mirrored UV so text reads left-to-right on both sides");
                    doubleSidedPlankCount++;
                }
            }
        }
        assertEquals(3, doubleSidedPlankCount, "Expected 3 horizontal wooden planks with double-sided lettering");

        JsonObject head = root.getAsJsonObject("display").getAsJsonObject("head");
        float scale = head.getAsJsonArray("scale").get(0).getAsFloat();
        float ty = head.getAsJsonArray("translation").get(1).getAsFloat();
        float capLocal = -0.625f * (scale * (minY / 16.0f - 0.5f) + ty / 16.0f) - 0.25f;
        float topLocal = -0.625f * (scale * (maxY / 16.0f - 0.5f) + ty / 16.0f) - 0.25f;
        assertEquals(-8.0f / 16.0f, capLocal, 1.0e-4f);
        assertEquals(-19.2f / 16.0f, topLocal, 1.0e-4f);
    }
}
