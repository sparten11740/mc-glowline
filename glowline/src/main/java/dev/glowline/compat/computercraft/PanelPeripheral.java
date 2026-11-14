package dev.glowline.compat.computercraft;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.GenericPeripheral;
import dan200.computercraft.api.peripheral.PeripheralType;
import dev.glowline.controller.LightSetting;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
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
import java.util.Optional;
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
 * and the getters say what was last asked. A thin translation: the panel knows nothing of computers.
 */
public final class PanelPeripheral implements Runnable, GenericPeripheral {
    /** The peripheral's type, as {@code peripheral.find} names it. */
    private static final String TYPE = "led_panel";
    /** How many of CC's colours there are, one a bit of its {@code colours} numbers, in the dyes' order. */
    private static final int CC_COLOURS = 16;

    @Override
    public void run() {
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

    @LuaFunction(mainThread = true)
    public final void saveScene(PanelBlockEntity panel, int scene) throws LuaException {
        if (scene < 1 || scene > RedstoneSetting.SCENES_KEPT) {
            throw new LuaException("scene " + scene + " is not 1 to " + RedstoneSetting.SCENES_KEPT);
        }
        panel.saveScene(scene - 1);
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
