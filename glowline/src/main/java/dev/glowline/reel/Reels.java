package dev.glowline.reel;

import dev.glowline.Platform;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;

/**
 * The light reel feature (docs/plan.md 6): a reel that lays strips behind its player as they walk and picks them up as
 * they walk back (see {@link Reeling}), registered through the loader's platform and listed after the strips and the
 * panels. It reaches the strips only through what they offer others: their items, and {@code StripLights}.
 */
public final class Reels {
    /** How many reels a stack holds: one, as a tool. */
    private static final int STACK = 1;

    private static Supplier<Item> reel;

    private Reels() {
    }

    /** Registers the reel's item, lists it, and has Glowline's tab show its coil of lit strip as the tab's icon. */
    public static void register(Platform platform) {
        reel = platform.item("light_reel", properties -> new LightReelItem(properties.stacksTo(STACK)));
        platform.list(reel);
        platform.showAsTabIcon(reel);
    }

    /** The light reel's item. */
    public static Item item() {
        return reel.get();
    }
}
