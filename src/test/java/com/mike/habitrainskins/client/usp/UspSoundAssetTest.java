package com.mike.habitrainskins.client.usp;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class UspSoundAssetTest {
    @Test void shippedShotsMatchBothSuppressedSourceEvents() throws Exception {
        Path assets = Path.of("src/main/resources/assets/habitrain_skins");
        var events = JsonParser.parseString(Files.readString(assets.resolve("sounds.json"))).getAsJsonObject();
        Path archive = Path.of("../临时/MCS2_Gunpack_v1.0.4_AWP_tacz1.1.4_hotfix3.zip");
        for (String suffix : new String[]{"", "_3p"}) {
            var sound = events.getAsJsonObject("item.usp_s.shoot" + suffix)
                    .getAsJsonArray("sounds").get(0).getAsJsonObject();
            assertEquals("habitrain_skins:item/usp_s_shoot" + suffix, sound.get("name").getAsString());
            assertFalse(sound.get("stream").getAsBoolean());
            byte[] shipped = Files.readAllBytes(assets.resolve("sounds/item/usp_s_shoot" + suffix + ".ogg"));
            assertEquals("OggS", new String(shipped, 0, 4, StandardCharsets.US_ASCII));
            if (Files.exists(archive)) try (var zip = new ZipFile(archive.toFile())) {
                var display = JsonParser.parseString(new String(zip.getInputStream(zip.getEntry(
                        "assets/mcs2/display/guns/cs_usp_display.json")).readAllBytes(), StandardCharsets.UTF_8))
                        .getAsJsonObject();
                String source = display.getAsJsonObject("sounds").get("silence" + suffix).getAsString();
                assertTrue(source.startsWith("mcs2:cs_usp/"));
                assertArrayEquals(zip.getInputStream(zip.getEntry("assets/mcs2/tacz_sounds/"
                        + source.substring("mcs2:".length()) + ".ogg")).readAllBytes(), shipped);
            }
        }
    }
}
