package dev.glowline.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.glowline.Glowline;
import dev.glowline.strip.rules.Glow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Glowline's settings for a server, the same on every loader: a small JSON file, config/glowline.json, written with
 * its defaults the first time the game starts, and read once as it starts, so a change takes a restart. Each setting
 * read back falls back to its default when missing or out of range, so an older or hand-edited file still loads.
 *
 * @param runLength     the most strips a controller lights in one run (docs/plan.md 4.1)
 * @param brightestGlow the brightest a controller may make its runs glow, for servers that want dimmer worlds
 * @param calmWorld     whether every player sees runs move in their calm forms, as a parent might set for a child
 * @param power         whether controllers take energy for the strips they light (docs/plan.md 8, Energy)
 * @param powerPerStrip how much energy each strip a controller lights costs it a second, in the energy API's units
 * @param powerMods     the energy mods whose being installed turns power on where it is auto, on NeoForge and Forge
 */
public record GlowlineConfig(int runLength, Glow brightestGlow, boolean calmWorld, Power power, int powerPerStrip,
    List<String> powerMods) {
    /**
     * Well-known mods that make Forge Energy, by the ids their own jars declare (checked 15 Nov 2026): Mekanism
     * Generators (Mekanism alone makes none, so it is not one), Thermal Expansion's dynamos, Powah, Immersive
     * Engineering, Create Crafts &amp; Additions, Industrial Foregoing, Ender IO, Extreme Reactors, RFTools Power,
     * Solar Flux and Actually Additions. Forge Energy itself is part of NeoForge and Forge, so a mod that makes it is
     * what says a world has energy to give.
     */
    private static final List<String> ENERGY_MODS = List.of("mekanismgenerators", "thermal_expansion", "powah",
        "immersiveengineering", "createaddition", "industrialforegoing", "enderio", "bigreactors", "rftoolspower",
        "solarflux", "actuallyadditions");
    /**
     * What each strip lit costs a second by default: 4, so a full run of 256 strips takes 1,024 a second, about 51 a
     * tick, less than one early generator makes, and a dozen strips next to nothing, as LEDs cost little.
     */
    private static final int POWER_PER_STRIP = 4;
    /** The settings when the file says nothing. */
    public static final GlowlineConfig DEFAULTS = new GlowlineConfig(256, Glow.FULL, false, Power.AUTO,
        POWER_PER_STRIP, ENERGY_MODS);
    /** The fewest and the most strips a run may be set to light. */
    private static final int SHORTEST_RUN = 1;
    private static final int LONGEST_RUN = 4096;
    /** The most a strip may be set to cost a second, so a store of a minute of a full run stays within an int. */
    private static final int DEAREST_STRIP = 100_000;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static GlowlineConfig current = DEFAULTS;
    /** The folder the game keeps its mods' settings in, as found when the game started. */
    private static Path folder = Path.of("config");

    /**
     * Whether controllers take energy: auto, by default, where energy is to be had (as {@code PowerSwitch} finds out
     * as the game starts), else on or off whatever is installed. Written by its name in lower case.
     */
    public enum Power {
        AUTO,
        ON,
        OFF;

        /** Whether controllers take energy so set, where an energy mod is installed or not. */
        public boolean required(boolean energyInstalled) {
            return this == ON || this == AUTO && energyInstalled;
        }

        /** The name it is written under in the file. */
        public String saved() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The setting by the name it is written under, or auto where none is so named. */
        static Power named(String name) {
            return Arrays.stream(values()).filter(each -> each.saved().equals(name)).findFirst().orElse(AUTO);
        }
    }

    /** The settings read as the game started. */
    public static GlowlineConfig get() {
        return current;
    }

    /** The folder the game keeps its mods' settings in, where a client's own settings sit too. */
    public static Path folder() {
        return folder;
    }

    /** Reads the settings from the config folder given, writing the file with its defaults where there is none. */
    public static void load(Path settings) {
        folder = settings;
        Path file = folder.resolve("glowline.json");
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(folder);
                Files.writeString(file, GSON.toJson(json(DEFAULTS)) + "\n");
            }
            current = read(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
        } catch (IOException | RuntimeException e) {
            Glowline.LOG.warn("Glowline could not read {}, so it plays by its defaults", file, e);
            current = DEFAULTS;
        }
    }

    /** Settings from the file's JSON, each falling back to its default on its own. */
    static GlowlineConfig read(JsonObject json) {
        int runLength = setting(json, "runLength", JsonElement::getAsInt, DEFAULTS.runLength());
        Glow glow = setting(json, "brightestGlow", element -> glowNamed(element.getAsString()),
            DEFAULTS.brightestGlow());
        boolean calm = setting(json, "calmWorld", JsonElement::getAsBoolean, DEFAULTS.calmWorld());
        Power power = setting(json, "power", element -> Power.named(element.getAsString()), DEFAULTS.power());
        int perStrip = setting(json, "powerPerStrip", JsonElement::getAsInt, DEFAULTS.powerPerStrip());
        List<String> powerMods = setting(json, "powerMods", GlowlineConfig::modIds, DEFAULTS.powerMods());
        return new GlowlineConfig(Math.max(SHORTEST_RUN, Math.min(LONGEST_RUN, runLength)), glow, calm, power,
            Math.max(0, Math.min(DEAREST_STRIP, perStrip)), powerMods);
    }

    /**
     * One setting from the file's JSON, read so; its default where it is missing or cannot be read, saying which, so a
     * slip in one setting leaves the others as written.
     */
    private static <T> T setting(JsonObject json, String key, Function<JsonElement, T> read, T otherwise) {
        if (!json.has(key)) {
            return otherwise;
        }
        try {
            return read.apply(json.get(key));
        } catch (RuntimeException notUnderstood) {
            Glowline.LOG.warn("Glowline could not read {} in glowline.json, so takes its default, {}", key, otherwise);
            return otherwise;
        }
    }

    /** A glow by its name, or the brightest allowed by default where none is so named. */
    private static Glow glowNamed(String name) {
        return Arrays.stream(Glow.values()).filter(each -> each.getSerializedName().equals(name)).findFirst()
            .orElse(DEFAULTS.brightestGlow());
    }

    /** Mods' ids from a list of them in the file; not understood where it is no list of names. */
    private static List<String> modIds(JsonElement list) {
        List<String> ids = new ArrayList<>();
        list.getAsJsonArray().forEach(id -> ids.add(id.getAsString()));
        return List.copyOf(ids);
    }

    private static JsonObject json(GlowlineConfig config) {
        JsonObject json = new JsonObject();
        json.addProperty("runLength", config.runLength());
        json.addProperty("brightestGlow", config.brightestGlow().getSerializedName());
        json.addProperty("calmWorld", config.calmWorld());
        json.addProperty("power", config.power().saved());
        json.addProperty("powerPerStrip", config.powerPerStrip());
        JsonArray mods = new JsonArray();
        config.powerMods().forEach(mods::add);
        json.add("powerMods", mods);
        return json;
    }
}
