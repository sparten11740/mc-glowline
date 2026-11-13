package dev.glowline.strip;

import dev.glowline.Platform;
import java.util.function.Supplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

/**
 * The strip feature's blocks and items: the LED strip block and the item it is laid from, registered through the
 * loader's platform and listed with the game's coloured blocks.
 */
public final class Strips {
    /** How long a strip takes to break by hand, as a block's strength. */
    private static final float STRENGTH = 0.3F;
    /** How bright a strip glows, as a light level: enough that no monster spawns along it. */
    private static final int LIGHT = 12;

    private static Supplier<LedStripBlock> block;
    private static Supplier<Item> item;

    private Strips() {
    }

    /** Registers the strip's block and item, and lists the item in the creative menu. */
    public static void register(Platform platform) {
        block = platform.block("led_strip", LedStripBlock::new, Strips::properties);
        item = platform.item("led_strip", properties -> new BlockItem(block.get(), properties));
        platform.list(CreativeModeTabs.COLORED_BLOCKS, item);
    }

    /** The LED strip block. */
    public static LedStripBlock block() {
        return block.get();
    }

    /** The item a strip is laid from. */
    public static Item item() {
        return item.get();
    }

    /**
     * A strip's properties: quick to break, glowing, walked over and through as rails are, and pushed off by a piston
     * rather than blocking it.
     */
    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().strength(STRENGTH).sound(SoundType.CANDLE).noOcclusion().noCollission()
            .pushReaction(PushReaction.DESTROY).lightLevel(state -> LIGHT);
    }
}
