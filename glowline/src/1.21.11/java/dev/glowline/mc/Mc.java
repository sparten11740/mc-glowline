package dev.glowline.mc;

import dev.glowline.Glowline;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * How Minecraft 1.21.11 to 26.x names things and sets them up, where versions differ: the one place shared code asks,
 * so it never branches on a version. Each version tree has its own.
 */
public final class Mc {
    private Mc() {
    }

    /** An id in Glowline's namespace. */
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Glowline.MOD_ID, path);
    }

    /** An id written out whole, as "minecraft:stone". */
    public static Identifier parse(String id) {
        return Identifier.parse(id);
    }

    /** A block by its id written out whole, as "minecraft:stone"; air where there is none. */
    public static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(parse(id));
    }

    /** A block's properties as its version needs them to register it by name: carrying its own id, since 1.21.2. */
    public static BlockBehaviour.Properties blockProperties(String name, BlockBehaviour.Properties properties) {
        return properties.setId(ResourceKey.create(Registries.BLOCK, id(name)));
    }

    /** An item's properties as its version needs them to register it by name: carrying its own id, since 1.21.2. */
    public static Item.Properties itemProperties(String name, Item.Properties properties) {
        return properties.setId(ResourceKey.create(Registries.ITEM, id(name)));
    }
}
