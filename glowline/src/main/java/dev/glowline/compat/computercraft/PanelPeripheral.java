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
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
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
 * computer beside it or on a wired modem, which can do whatever a touch on its face can, by name. Colours are named as
 * strips' colours are ("red", "light_blue", "warm_white", or "own" for each strip's own), or given as CC's
 * {@code colours} numbers, which are the dyes; brightness by its sun ("dark", "low", "mid", "full") or a signal 0 to
 * 15, as a dimmer reads one; modes and redstone settings by name; scenes counted 1 to 4. A wrong name is an error
 * naming the right ones; a setter for what redstone sets now returns false, as the face's locked click. What a
 * computer asks comes within a second, the latest winning, with no chime and no wave ({@link PanelBlockEntity#ask}),
 * and the getters say what was last asked. The run's own colours can be set too, strip by strip ({@link #setPixels}).
 * A thin translation: the panel knows nothing of computers.
 */
public final class PanelPeripheral implements Consumer<Platform>, GenericPeripheral {
    /** The peripheral's type, as {@code peripheral.find} names it. */
    private static final String TYPE = "led_panel";
    /** How many of CC's colours there are, one a bit of its {@code colours} numbers, in the dyes' order. */
    private static final int CC_COLOURS = 16;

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
    public final String getColour(PanelBlockEntity panel) {
        return panel.asked().colourName();
    }

    @LuaFunction(value = {"setColour", "setColor"}, mainThread = true)
    public final boolean setColour(PanelBlockEntity panel, Object colour) throws LuaException {
        return panel.ask(new PanelControls.Swatch(colourOf(colour)));
    }

    @LuaFunction(value = {"getColours", "getColors"}, mainThread = true)
    public final List<String> getColours(PanelBlockEntity panel) {
        return colourNames();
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
     * Sets the run's own colours, from a table of colours by each strip's joints from the panel, 1 for the strip
     * beside it, as a colour is named to setColour, "own" or nothing for a strip's own; shown with the panel set to
     * its runs' own colours, which the modes move. An empty table clears them.
     */
    @LuaFunction(mainThread = true)
    public final boolean setPixels(PanelBlockEntity panel, Map<?, ?> colours) throws LuaException {
        return panel.askPixels(pixelsOf(colours));
    }

    @LuaFunction(mainThread = true)
    public final List<String> getPixels(PanelBlockEntity panel) {
        return panel.askedPixels().colours().stream()
            .map(colour -> colour == null ? LightSetting.OWN_COLOURS : colour.name()).toList();
    }

    @LuaFunction(mainThread = true)
    public final void saveScene(PanelBlockEntity panel, int scene) throws LuaException {
        if (scene < 1 || scene > RedstoneSetting.SCENES_KEPT) {
            throw new LuaException("scene " + scene + " is not 1 to " + RedstoneSetting.SCENES_KEPT);
        }
        panel.saveScene(scene - 1);
    }

    /** A run's own colours from a table of them by each strip's place along it, 1 up to the server's longest run. */
    private static RunPixels pixelsOf(Map<?, ?> table) throws LuaException {
        int most = GlowlineConfig.get().runLength();
        int length = 0;
        for (Object key : table.keySet()) {
            length = Math.max(length, place(key, most));
        }
        StripColour[] colours = new StripColour[length];
        for (Map.Entry<?, ?> entry : table.entrySet()) {
            colours[place(entry.getKey(), most) - 1] = colourOf(entry.getValue());
        }
        return RunPixels.of(Arrays.asList(colours));
    }

    /** A strip's place along a run, as a table's key gives it: a whole number from 1 to the longest run. */
    private static int place(Object key, int most) throws LuaException {
        if (!(key instanceof Number number) || number.doubleValue() != Math.rint(number.doubleValue())
            || number.intValue() < 1 || number.intValue() > most) {
            throw new LuaException("strips are counted 1 to " + most + ", not " + key);
        }
        return number.intValue();
    }

    /** A colour from a name, "own" for each strip's own, or one of CC's {@code colours} numbers. */
    @Nullable
    private static StripColour colourOf(Object colour) throws LuaException {
        String name = colour instanceof Number number ? ccColour(number.intValue()) : String.valueOf(colour);
        if (LightSetting.OWN_COLOURS.equals(name)) {
            return null;
        }
        Optional<StripColour> named = StripColours.ALL.stream().filter(each -> each.name().equals(name)).findFirst();
        if (named.isEmpty()) {
            throw new LuaException("unknown colour '" + name + "': " + String.join(", ", colourNames()));
        }
        return named.get();
    }

    /** The dye a CC {@code colours} number names, by its one bit; a name no colour has for any other number. */
    private static String ccColour(int bits) {
        int bit = Integer.numberOfTrailingZeros(bits);
        return Integer.bitCount(bits) == 1 && bit < CC_COLOURS ? DyeColor.byId(bit).getSerializedName()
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

    /** Every colour's name, "own" first. */
    private static List<String> colourNames() {
        List<String> names = new ArrayList<>(List.of(LightSetting.OWN_COLOURS));
        StripColours.ALL.forEach(colour -> names.add(colour.name()));
        return names;
    }
}
