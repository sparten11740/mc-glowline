package dev.glowline.compat.computercraft;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.GenericPeripheral;
import dan200.computercraft.api.peripheral.PeripheralType;
import dev.glowline.Platform;
import dev.glowline.config.GlowlineConfig;
import dev.glowline.controller.LightSetting;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.RunPixels;
import dev.glowline.controller.rules.Mode;
import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.mc.Mc;
import dev.glowline.strip.StripColor;
import dev.glowline.strip.StripColors;
import dev.glowline.strip.rules.Glow;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.world.item.DyeColor;

/**
 * Glowline with CC:Tweaked (docs/plan.md 8, decision 11): an LED Panel is a peripheral of type {@code led_panel} to a
 * computer beside it or on a wired modem, which can do whatever a touch on its face can, by name. Colors are named as
 * strips' colors are ("red", "light_blue", "warm_white", or "own" for each strip's own), or given as CC's
 * {@code colors} numbers, which are the dyes; brightness by its sun ("dark", "low", "mid", "full") or a signal 0 to
 * 15, as a dimmer reads one; modes and redstone settings by name; scenes counted 1 to 4. A wrong name is an error
 * naming the right ones; a setter for what redstone sets now returns false, as the face's locked click. What a
 * computer asks comes within a second, the latest winning, with no chime and no wave ({@link PanelBlockEntity#ask}),
 * and the getters say what was last asked. The run's own colors can be set too, strip by strip ({@link #setPixels}).
 * The color functions answer to their British names too (getColour, setColour, getColours), as CC's own color API
 * answers to both spellings, so scripts written before Glowline spelled them the American way keep working. A thin
 * translation: the panel knows nothing of computers.
 */
public final class PanelPeripheral implements Consumer<Platform>, GenericPeripheral {
    /** The peripheral's type, as {@code peripheral.find} names it. */
    private static final String TYPE = "led_panel";
    /** How many of CC's colors there are, one a bit of its {@code colors} numbers, in the dyes' order. */
    private static final int CC_COLORS = 16;

    @Override
    public void accept(Platform platform) {
        ComputerCraftAPI.registerGenericSource(this);
    }

    @Override
    public String id() {
        return Mc.id(TYPE).toString();
    }

    @Override
    public PeripheralType getType() {
        return PeripheralType.ofType(TYPE);
    }

    @LuaFunction(value = {"getColour", "getColor"}, mainThread = true)
    public final String getColor(PanelBlockEntity panel) {
        return panel.asked().colorName();
    }

    @LuaFunction(value = {"setColour", "setColor"}, mainThread = true)
    public final boolean setColor(PanelBlockEntity panel, Object color) throws LuaException {
        return panel.ask(new PanelControls.Swatch(colorOf(color)));
    }

    @LuaFunction(value = {"getColours", "getColors"}, mainThread = true)
    public final List<String> getColors(PanelBlockEntity panel) {
        return colorNames();
    }

    @LuaFunction(mainThread = true)
    public final String getBrightness(PanelBlockEntity panel) {
        return panel.asked().glow().getSerializedName();
    }

    @LuaFunction(mainThread = true)
    public final boolean setBrightness(PanelBlockEntity panel, Object brightness) throws LuaException {
        return panel.ask(new PanelControls.Sun(glowOf(brightness)));
    }

    @LuaFunction(mainThread = true)
    public final String getMode(PanelBlockEntity panel) {
        return panel.asked().modeName();
    }

    @LuaFunction(mainThread = true)
    public final boolean setMode(PanelBlockEntity panel, String mode) throws LuaException {
        return panel.ask(new PanelControls.ModeTile(named(Mode.values(), mode, "mode")));
    }

    @LuaFunction(mainThread = true)
    public final List<String> getModes(PanelBlockEntity panel) {
        return names(Mode.values());
    }

    @LuaFunction(mainThread = true)
    public final String getRedstone(PanelBlockEntity panel) {
        return panel.asked().redstoneName();
    }

    @LuaFunction(mainThread = true)
    public final boolean setRedstone(PanelBlockEntity panel, String redstone) throws LuaException {
        return panel.ask(new PanelControls.RedstoneTile(named(RedstoneSetting.values(), redstone, "redstone setting")));
    }

    @LuaFunction(mainThread = true)
    public final List<String> getRedstones(PanelBlockEntity panel) {
        return names(RedstoneSetting.values());
    }

    @LuaFunction(mainThread = true)
    public final boolean getAlarm(PanelBlockEntity panel) {
        return panel.asked().alarm();
    }

    @LuaFunction(mainThread = true)
    public final boolean setAlarm(PanelBlockEntity panel, boolean armed) {
        return panel.asked().alarm() == armed || panel.ask(new PanelControls.AlarmTile());
    }

    @LuaFunction(mainThread = true)
    public final boolean isAlarmRinging(PanelBlockEntity panel) {
        return panel.alarmed();
    }

    @LuaFunction(mainThread = true)
    public final int getRedstoneInput(PanelBlockEntity panel) {
        return panel.signal();
    }

    @LuaFunction(mainThread = true)
    public final int getRunLength(PanelBlockEntity panel) {
        return panel.stripsLit();
    }

    /**
     * Sets the run's own colors, from a table of colors by each strip's joints from the panel, 1 for the strip
     * beside it, as a color is named to setColor, "own" or nothing for a strip's own; shown with the panel set to
     * its runs' own colors, which the modes move. An empty table clears them.
     */
    @LuaFunction(mainThread = true)
    public final boolean setPixels(PanelBlockEntity panel, Map<?, ?> colors) throws LuaException {
        return panel.askPixels(pixelsOf(colors));
    }

    @LuaFunction(mainThread = true)
    public final List<String> getPixels(PanelBlockEntity panel) {
        return panel.askedPixels().colors().stream()
            .map(color -> color == null ? LightSetting.OWN_COLORS : color.name()).toList();
    }

    @LuaFunction(mainThread = true)
    public final void saveScene(PanelBlockEntity panel, int scene) throws LuaException {
        if (scene < 1 || scene > RedstoneSetting.SCENES_KEPT) {
            throw new LuaException("scene " + scene + " is not 1 to " + RedstoneSetting.SCENES_KEPT);
        }
        panel.saveScene(scene - 1);
    }

    /** A run's own colors from a table of them by each strip's place along it, 1 up to the server's longest run. */
    private static RunPixels pixelsOf(Map<?, ?> table) throws LuaException {
        int most = GlowlineConfig.get().runLength();
        int length = 0;
        for (Object key : table.keySet()) {
            length = Math.max(length, place(key, most));
        }
        StripColor[] colors = new StripColor[length];
        for (Map.Entry<?, ?> entry : table.entrySet()) {
            colors[place(entry.getKey(), most) - 1] = colorOf(entry.getValue());
        }
        return RunPixels.of(Arrays.asList(colors));
    }

    /** A strip's place along a run, as a table's key gives it: a whole number from 1 to the longest run. */
    private static int place(Object key, int most) throws LuaException {
        if (!(key instanceof Number number) || number.doubleValue() != Math.rint(number.doubleValue())
            || number.intValue() < 1 || number.intValue() > most) {
            throw new LuaException("strips are counted 1 to " + most + ", not " + key);
        }
        return number.intValue();
    }

    /** A color from a name, "own" for each strip's own, or one of CC's {@code colors} numbers. */
    @Nullable
    private static StripColor colorOf(Object color) throws LuaException {
        String name = color instanceof Number number ? ccColor(number.intValue()) : String.valueOf(color);
        if (LightSetting.OWN_COLORS.equals(name)) {
            return null;
        }
        Optional<StripColor> named = StripColors.ALL.stream().filter(each -> each.name().equals(name)).findFirst();
        if (named.isEmpty()) {
            throw new LuaException("unknown color '" + name + "': " + String.join(", ", colorNames()));
        }
        return named.get();
    }

    /** The dye a CC {@code colors} number names, by its one bit; a name no color has for any other number. */
    private static String ccColor(int bits) {
        int bit = Integer.numberOfTrailingZeros(bits);
        return Integer.bitCount(bits) == 1 && bit < CC_COLORS ? DyeColor.byId(bit).getSerializedName()
            : Integer.toString(bits);
    }

    /** A brightness from its sun's name, or a signal 0 to 15 read as a dimmer reads it. */
    private static Glow glowOf(Object brightness) throws LuaException {
        if (brightness instanceof Number number) {
            int signal = number.intValue();
            if (signal < 0 || signal > RedstoneSetting.STRONGEST) {
                throw new LuaException("brightness " + signal + " is not 0 to " + RedstoneSetting.STRONGEST);
            }
            return RedstoneSetting.dimmed(signal);
        }
        String name = String.valueOf(brightness);
        return Arrays.stream(Glow.values()).filter(glow -> glow.getSerializedName().equals(name)).findFirst()
            .orElseThrow(() -> new LuaException("unknown brightness '" + name + "': "
                + String.join(", ", Stream.of(Glow.values()).map(Glow::getSerializedName).toList())));
    }

    /** One of an enum's values by its name in lower case, or an error naming them all. */
    private static <T extends Enum<T>> T named(T[] values, String name, String what) throws LuaException {
        return Arrays.stream(values).filter(value -> value.name().toLowerCase(Locale.ROOT).equals(name)).findFirst()
            .orElseThrow(() -> new LuaException("unknown " + what + " '" + name + "': "
                + String.join(", ", names(values))));
    }

    /** An enum's values' names, in lower case. */
    private static List<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(value -> value.name().toLowerCase(Locale.ROOT)).toList();
    }

    /** Every color's name, "own" first. */
    private static List<String> colorNames() {
        List<String> names = new ArrayList<>(List.of(LightSetting.OWN_COLORS));
        StripColors.ALL.forEach(color -> names.add(color.name()));
        return names;
    }
}
