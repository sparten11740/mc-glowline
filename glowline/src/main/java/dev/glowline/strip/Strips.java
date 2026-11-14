package dev.glowline.strip;

import dev.glowline.Platform;
import dev.glowline.mc.Mc;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

/**
 * The strip feature's blocks and items: the LED strip block, its block entity keeping its colour, and an item for each
 * of its colours (see {@link StripColours}), registered through the loader's platform and listed with the game's
 * coloured blocks.
 */
public final class Strips {
    /** How long a strip takes to break by hand, as a block's strength. */
    private static final float STRENGTH = 0.3F;
    /** How bright a strip glows, as a light level: enough that no monster spawns along it. */
    private static final int LIGHT = 12;
    /** Blocks that hold a strip on any face though no face of theirs is sturdy, for pack makers to fill. */
    public static final TagKey<Block> HOLDS_STRIPS = TagKey.create(Registries.BLOCK, Mc.id("holds_strips"));

    private static Supplier<LedStripBlock> block;
    private static Supplier<BlockEntityType<LedStripBlockEntity>> blockEntityType;
    /** The item a strip of each colour is laid from, by its colour. */
    private static final Map<StripColour, Supplier<Item>> ITEMS = new LinkedHashMap<>();

    private Strips() {
    }

    /**
     * Registers the strip's block, its block entity and its items, and lists the items in the creative menu in the
     * table's order. The undyed item is registered last, so it is the one the game takes for the block itself.
     */
    public static void register(Platform platform) {
        block = platform.block("led_strip", LedStripBlock::new, Strips::properties);
        blockEntityType = platform.blockEntity("led_strip", LedStripBlockEntity::new, block);
        List<StripColour> dyedFirst = new ArrayList<>(StripColours.ALL.subList(1, StripColours.ALL.size()));
        dyedFirst.add(StripColours.WARM_WHITE);
        dyedFirst.forEach(colour -> ITEMS.put(colour, platform.item(colour.item(),
            properties -> new LedStripItem(block.get(), properties))));
        StripColours.ALL.forEach(colour -> platform.list(CreativeModeTabs.COLORED_BLOCKS, ITEMS.get(colour)));
    }

    /** The LED strip block. */
    public static LedStripBlock block() {
        return block.get();
    }

    /** The strip's block entity type. */
    public static BlockEntityType<LedStripBlockEntity> blockEntityType() {
        return blockEntityType.get();
    }

    /** The item an undyed strip is laid from. */
    public static Item item() {
        return item(StripColours.WARM_WHITE);
    }

    /** The item a strip of a colour is laid from. */
    public static Item item(StripColour colour) {
        return ITEMS.get(colour).get();
    }

    /** Whether an item lays a strip, of whatever colour. */
    public static boolean lays(Item item) {
        return ITEMS.values().stream().anyMatch(laid -> laid.get() == item);
    }

    /** The colour of strip an item lays; warm white for any other item. */
    public static StripColour colourOf(Item item) {
        return ITEMS.entrySet().stream().filter(entry -> entry.getValue().get() == item).map(Map.Entry::getKey)
            .findFirst().orElse(StripColours.WARM_WHITE);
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
