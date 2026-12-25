package com.mike.habitrainskins.client.hat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mike.habitrainskins.ChickGrowthSkin;
import com.mike.habitrainskins.StaticSkinSpecs;
import net.minecraft.client.renderer.block.model.BlockModel;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class ChickGrowthModelTest {

    private static final Path MODELS_DIR =
            Path.of("src/main/resources/assets/habitrain_skins/models/item/skins/hat");
    private static final Path SUBSTRATE_MODEL =
            Path.of("src/main/resources/assets/habitrain_skins/models/item/chick_growth.json");
    private static final Path BLOCKS_ATLAS =
            Path.of("src/main/resources/assets/minecraft/atlases/blocks.json");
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
