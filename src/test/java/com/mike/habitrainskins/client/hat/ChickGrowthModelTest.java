package com.mike.habitrainskins.client.hat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mike.habitrainskins.ChickGrowthSkin;
import com.mike.habitrainskins.StaticSkinSpecs;
import net.minecraft.client.renderer.block.model.BlockModel;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.*;

class ChickGrowthModelTest {

    private static final Path MODELS_DIR =
            Path.of("src/main/resources/assets/habitrain_skins/models/item/skins/hat");
    private static final Path SUBSTRATE_MODEL =
            Path.of("src/main/resources/assets/habitrain_skins/models/item/chick_growth.json");
    private static final Path BLOCKS_ATLAS =
            Path.of("src/main/resources/assets/minecraft/atlases/blocks.json");
    private static final Path ATLAS_TEXTURE =
            Path.of("src/main/resources/assets/habitrain_skins/textures/item/skins/hat/chick_growth.png");
    private static final float[] EXPECTED_STAGE_TOPS = {14.24f, 16.64f, 17.36f, 18.53f};

    @Test
    void stageThresholdsMatchExactMatchCountBrackets() {
        assertEquals(0, ChickGrowthSkin.stageForGames(-10));
        assertEquals(0, ChickGrowthSkin.stageForGames(0));
        assertEquals(0, ChickGrowthSkin.stageForGames(99));

        assertEquals(1, ChickGrowthSkin.stageForGames(100));
        assertEquals(1, ChickGrowthSkin.stageForGames(500));
        assertEquals(1, ChickGrowthSkin.stageForGames(999));

        assertEquals(2, ChickGrowthSkin.stageForGames(1000));
        assertEquals(2, ChickGrowthSkin.stageForGames(1500));
        assertEquals(2, ChickGrowthSkin.stageForGames(2000));

        assertEquals(3, ChickGrowthSkin.stageForGames(2001));
        assertEquals(3, ChickGrowthSkin.stageForGames(5000));

        assertEquals(0, ChickGrowthSkin.clampStage(-1));
        assertEquals(3, ChickGrowthSkin.clampStage(99));
    }

    @Test
    void vanillaParserAcceptsAllFourStagesAndExactHeadAnchors() throws Exception {
        assertTrue(StaticSkinSpecs.isOwnSkin(ChickGrowthSkin.TYPE, ChickGrowthSkin.SKIN_ID));
        assertNotNull(BlockModel.fromString(Files.readString(SUBSTRATE_MODEL)));
        assertFalse(BlockModel.fromString(Files.readString(MODELS_DIR.resolve("chick_growth.json")))
                .getElements().isEmpty());

        for (int stage = 0; stage < ChickGrowthSkin.STAGE_COUNT; stage++) {
            Path stagePath = MODELS_DIR.resolve("chick_growth_stage_" + stage + ".json");
            String raw = Files.readString(stagePath);
            BlockModel parsed = BlockModel.fromString(raw);
            assertFalse(parsed.getElements().isEmpty(), "Empty elements in stage " + stage);

            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            var elements = root.getAsJsonArray("elements");
            assertTrue(elements.size() >= 25, "Expected rich 3D geometry in stage " + stage);

            float minY = Float.POSITIVE_INFINITY;
            float maxY = Float.NEGATIVE_INFINITY;
            for (JsonElement elem : elements) {
                JsonObject obj = elem.getAsJsonObject();
                minY = Math.min(minY, obj.getAsJsonArray("from").get(1).getAsFloat());
                maxY = Math.max(maxY, obj.getAsJsonArray("to").get(1).getAsFloat());
            }

            JsonObject head = root.getAsJsonObject("display").getAsJsonObject("head");
            float scale = head.getAsJsonArray("scale").get(0).getAsFloat();
            float ty = head.getAsJsonArray("translation").get(1).getAsFloat();
            float capLocal = -0.625f * (scale * (minY / 16.0f - 0.5f) + ty / 16.0f) - 0.25f;
            float topLocal = -0.625f * (scale * (maxY / 16.0f - 0.5f) + ty / 16.0f) - 0.25f;

            assertEquals(-8.0f / 16.0f, capLocal, 1.0e-4f, "Stage " + stage + " bottom anchor");
            assertEquals(-EXPECTED_STAGE_TOPS[stage] / 16.0f, topLocal, 1.0e-4f, "Stage " + stage + " top anchor");
            assertTrue(topLocal < capLocal, "Stage " + stage + " must stand upright above head top");
        }
    }

    @Test
    void blockAtlasFilterPreservesChickGrowthStageTextures() throws Exception {
        JsonObject atlas = JsonParser.parseString(Files.readString(BLOCKS_ATLAS)).getAsJsonObject();
        var sources = atlas.getAsJsonArray("sources");
        assertNotNull(sources, "blocks.json must declare sources");

        for (int stage = 0; stage < ChickGrowthSkin.STAGE_COUNT; stage++) {
            JsonObject model = JsonParser.parseString(
                    Files.readString(MODELS_DIR.resolve("chick_growth_stage_" + stage + ".json"))).getAsJsonObject();
            JsonObject textures = model.getAsJsonObject("textures");
            assertNotNull(textures, "Stage " + stage + " missing textures");
            for (var entry : textures.entrySet()) {
                String texId = entry.getValue().getAsString();
                if (texId.startsWith("#")) {
                    continue;
                }
                int colon = texId.indexOf(':');
                String ns = colon >= 0 ? texId.substring(0, colon) : "minecraft";
                String path = colon >= 0 ? texId.substring(colon + 1) : texId;
                for (JsonElement sourceElem : sources) {
                    JsonObject source = sourceElem.getAsJsonObject();
                    if (!"filter".equals(source.get("type").getAsString())) {
                        continue;
                    }
                    JsonObject pattern = source.getAsJsonObject("pattern");
                    boolean nsMatch = !pattern.has("namespace")
                            || Pattern.compile(pattern.get("namespace").getAsString()).matcher(ns).matches();
                    boolean pathMatch = !pattern.has("path")
                            || Pattern.compile(pattern.get("path").getAsString()).matcher(path).matches();
                    assertFalse(nsMatch && pathMatch,
                            "blocks.json filters out stage " + stage + " texture " + texId + ", causing missingno fallback");
                }
            }
        }
    }

    @Test
    void sideFaceRegionsContainNoExtraEyesAndSideUvsNeverSampleFrontFace() throws Exception {
        BufferedImage atlas = ImageIO.read(ATLAS_TEXTURE.toFile());
        assertNotNull(atlas, "Missing chick_growth atlas texture");
        assertEquals(128, atlas.getWidth());
        assertEquals(128, atlas.getHeight());

        // Front faces (chick y=32..56, adult hen y=64..88) must keep clear dark eyes on both left and right halves.
        assertTrue(countDarkEyePixels(atlas, 0, 32, 16, 56) >= 16, "Chick front left eye missing");
        assertTrue(countDarkEyePixels(atlas, 16, 32, 32, 56) >= 16, "Chick front right eye missing");
        assertTrue(countDarkEyePixels(atlas, 0, 64, 16, 88) >= 16, "Adult hen front left eye missing");
        assertTrue(countDarkEyePixels(atlas, 16, 64, 32, 88) >= 16, "Adult hen front right eye missing");

        // Side faces (x=32..60) must be clean feather shading with zero dark eye pixels.
        assertEquals(0, countDarkEyePixels(atlas, 32, 32, 60, 56), "Chick side face must not contain eye pixels");
        assertEquals(0, countDarkEyePixels(atlas, 32, 64, 60, 88), "Adult hen side face must not contain eye pixels");

        // None of the east/west side faces in chick/adult models may map into the front-face UV rects (u in [0,4], v in [4,11]).
        for (int stage = 1; stage < ChickGrowthSkin.STAGE_COUNT; stage++) {
            Path stagePath = MODELS_DIR.resolve("chick_growth_stage_" + stage + ".json");
            JsonObject root = JsonParser.parseString(Files.readString(stagePath)).getAsJsonObject();
            for (JsonElement elem : root.getAsJsonArray("elements")) {
                JsonObject faces = elem.getAsJsonObject().getAsJsonObject("faces");
                for (String side : new String[]{"west", "east"}) {
                    if (!faces.has(side)) {
                        continue;
                    }
                    var uv = faces.getAsJsonObject(side).getAsJsonArray("uv");
                    float uMin = Math.min(uv.get(0).getAsFloat(), uv.get(2).getAsFloat());
                    float uMax = Math.max(uv.get(0).getAsFloat(), uv.get(2).getAsFloat());
                    float vMin = Math.min(uv.get(1).getAsFloat(), uv.get(3).getAsFloat());
                    float vMax = Math.max(uv.get(1).getAsFloat(), uv.get(3).getAsFloat());
                    boolean overlapsChickFront = uMin < 4.0f && uMax > 0.0f && vMin < 7.0f && vMax > 4.0f;
                    boolean overlapsHenFront = uMin < 4.0f && uMax > 0.0f && vMin < 11.0f && vMax > 8.0f;
                    assertFalse(overlapsChickFront || overlapsHenFront,
                            "Stage " + stage + " " + side + " face must not reference front-face eye UV");
                }
            }
        }
    }

    private static int countDarkEyePixels(BufferedImage img, int x0, int y0, int x1, int y1) {
        int count = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                if (r < 95 && g < 60 && b < 40) {
                    count++;
                }
            }
        }
        return count;
    }

    @Test
    void reentrantOwnerScopesRestoreNestedOverridesCleanly() {
        assertNull(ChickGrowthModels.currentHolder());
        assertNull(ChickGrowthModels.currentDisplayedOwner());

        UUID outer = UUID.randomUUID();
        UUID inner = UUID.randomUUID();
        UUID prevOuter = ChickGrowthModels.pushDisplayedOwner(outer);
        try {
            assertEquals(outer, ChickGrowthModels.currentDisplayedOwner());
            UUID prevInner = ChickGrowthModels.pushDisplayedOwner(inner);
            try {
                assertEquals(inner, ChickGrowthModels.currentDisplayedOwner());
            } finally {
                ChickGrowthModels.popDisplayedOwner(prevInner);
            }
            assertEquals(outer, ChickGrowthModels.currentDisplayedOwner());
        } finally {
            ChickGrowthModels.popDisplayedOwner(prevOuter);
        }
        assertNull(ChickGrowthModels.currentDisplayedOwner());
    }
}
