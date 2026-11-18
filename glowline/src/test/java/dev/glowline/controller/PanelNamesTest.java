package dev.glowline.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.glowline.controller.rules.Mode;
import dev.glowline.controller.rules.RedstoneSetting;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

/**
 * What tells players of a panel in words beside its pictures is in the lang files tools/resources/panel.mjs writes:
 * every mode's and redstone setting's English name, as Jade's tooltip gives it, and every tile's words, as they are
 * said over the hotbar while the crosshair rests on it, with each name within them, in every data format's lang file.
 * A mode, a setting or a tile added in Java is worded in the generator too.
 */
class PanelNamesTest {
    /** The data formats the generator writes a lang file for, by their folders under src/generated. */
    private static final List<String> FORMATS = List.of("1.20.1", "1.21.1", "1.21.4");

    @Test
    void everyModeAndRedstoneSettingIsNamed() throws IOException {
        JsonObject names = lang("1.21.1");
        Stream<String> modes = Stream.of(Mode.values()).map(mode -> "glowline.mode." + lowerCase(mode));
        Stream<String> redstone = Stream.of(RedstoneSetting.values())
            .map(setting -> "glowline.redstone." + lowerCase(setting));
        List<String> unnamed = Stream.concat(modes, redstone).filter(key -> !names.has(key)).toList();
        assertTrue(unnamed.isEmpty(), "Without an English name: " + unnamed);
    }

    @Test
    void everyTileHasItsWordsInEveryLangFile() throws IOException {
        List<String> keys = new ArrayList<>();
        for (PanelControls.Page page : PanelControls.Page.values()) {
            for (PanelPart part : PanelPart.values()) {
                PanelControls.controls(page, part).forEach(control -> keys.addAll(keys(control.caption()).toList()));
            }
        }
        for (String format : FORMATS) {
            JsonObject words = lang(format);
            List<String> unworded = keys.stream().distinct().filter(key -> !words.has(key)).toList();
            assertTrue(unworded.isEmpty(), "Not in " + format + "'s lang file: " + unworded);
        }
    }

    /** The lang keys a tile's words take, its own and those of the names within them. */
    private static Stream<String> keys(Component words) {
        if (!(words.getContents() instanceof TranslatableContents translatable)) {
            return Stream.empty();
        }
        Stream<String> within = Arrays.stream(translatable.getArgs()).filter(Component.class::isInstance)
            .map(Component.class::cast).flatMap(PanelNamesTest::keys);
        return Stream.concat(Stream.of(translatable.getKey()), within);
    }

    private static JsonObject lang(String format) throws IOException {
        Path lang = Path.of(System.getProperty("glowline.generated")).resolve(format)
            .resolve("assets/glowline/lang/en_us.json");
        return JsonParser.parseString(Files.readString(lang)).getAsJsonObject();
    }

    private static String lowerCase(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
