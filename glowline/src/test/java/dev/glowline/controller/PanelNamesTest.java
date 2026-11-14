package dev.glowline.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.glowline.controller.rules.Mode;
import dev.glowline.controller.rules.RedstoneSetting;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every mode and every redstone setting but off, which says nothing, has an English name in the lang file
 * tools/resources/panel.mjs writes, for what tells players of a panel in words beside its picture, as Jade's tooltip
 * does: a mode added in Java is named in the generator too.
 */
class PanelNamesTest {
    @Test
    void everyModeAndRedstoneSettingIsNamed() throws IOException {
        Path lang = Path.of(System.getProperty("glowline.generated")).resolve("1.21.1/assets/glowline/lang/en_us.json");
        JsonObject names = JsonParser.parseString(Files.readString(lang)).getAsJsonObject();
        Stream<String> modes = Stream.of(Mode.values()).map(mode -> "glowline.mode." + lowerCase(mode));
        Stream<String> redstone = Stream.of(RedstoneSetting.values()).filter(setting -> setting != RedstoneSetting.OFF)
            .map(setting -> "glowline.redstone." + lowerCase(setting));
        List<String> unnamed = Stream.concat(modes, redstone).filter(key -> !names.has(key)).toList();
        assertTrue(unnamed.isEmpty(), "Without an English name: " + unnamed);
    }

    private static String lowerCase(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
