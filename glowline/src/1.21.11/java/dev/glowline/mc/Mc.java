package dev.glowline.mc;

import dev.glowline.Glowline;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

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

    /** An item by its id written out whole, as "minecraft:red_dye"; air where there is none. */
    public static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(parse(id));
    }

    /** An entity type by its id written out whole, as "minecraft:zombie"; a pig where there is none. */
    public static net.minecraft.world.entity.EntityType<?> entityType(String id) {
        return BuiltInRegistries.ENTITY_TYPE.getValue(parse(id));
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

    /**
     * The color of dye an item is, by its name ("red"), or nothing for an item that is no dye: a dye's own color up
     * to 1.21.11, the color its dye component gives from 26.1.
     */
    public static Optional<String> dyeColor(ItemStack stack) {
        //? if >=26.1 {
        /*return Optional.ofNullable(stack.get(net.minecraft.core.component.DataComponents.DYE))
            .map(net.minecraft.world.item.DyeColor::getSerializedName);
        *///?} else {
        return stack.getItem() instanceof net.minecraft.world.item.DyeItem dye
            ? Optional.of(dye.getDyeColor().getSerializedName()) : Optional.empty();
        //?}
    }

    /** The strings an item keeps under Glowline's name, by key, in its custom data; none where it keeps none. */
    public static Map<String, String> notes(ItemStack stack) {
        net.minecraft.nbt.CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
            .getCompoundOrEmpty(Glowline.MOD_ID);
        Map<String, String> notes = new LinkedHashMap<>();
        tag.keySet().forEach(key -> notes.put(key, tag.getStringOr(key, "")));
        return notes;
    }

    /** Has an item keep strings under Glowline's name, in its custom data, in place of any it kept. */
    public static void note(ItemStack stack, Map<String, String> notes) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        notes.forEach(tag::putString);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, all -> all.put(Glowline.MOD_ID, tag));
    }

    /**
     * The pose the level is drawn in, for a frame's view, which turns what lies from the camera as the camera looks:
     * none of it, as the game leaves the view to the model view from 1.20.5.
     */
    public static Matrix4f levelPose(Matrix4fc view) {
        return new Matrix4f();
    }
}
