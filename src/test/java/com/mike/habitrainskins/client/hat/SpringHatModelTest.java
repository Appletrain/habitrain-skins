package com.mike.habitrainskins.client.hat;

import net.minecraft.client.renderer.block.model.BlockModel;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class SpringHatModelTest {
    @Test void vanillaParserAcceptsEntireStaticSpringModel() throws Exception {
        var model = BlockModel.fromString(Files.readString(Path.of(
                "src/main/resources/assets/habitrain_skins/models/item/skins/hat/spring_hat.json")));
        assertFalse(model.getElements().isEmpty());
    }
}
