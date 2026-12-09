package dev.glowline.platform.forgelike.client;

//? if <1.21.4 {
import com.mojang.blaze3d.vertex.PoseStack;
import dev.glowline.client.ItemIcons;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
//? if neoforge {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
//?} else {
/*import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.eventbus.api.IEventBus;
*///?}

/**
 * An item drawn by its inventory icon in the inventory, the hotbar and the creative tab, and plain everywhere else, on
 * NeoForge and Forge before 1.21.4 (docs/plan.md 2.4), whose item models cannot say where they are drawn: its icon is
 * loaded beside the game's models, and its model, once baked, is wrapped to hand the game its icon instead when the
 * game draws it in a screen.
 */
final class InventoryIcons {
    private InventoryIcons() {
    }

    /** Has an item's icon loaded with the game's models, as nothing else names it, and its model wrapped once baked. */
    static void register(IEventBus modBus, Supplier<? extends Item> item) {
        modBus.addListener((ModelEvent.RegisterAdditional event) -> event.register(icon(item)));
        modBus.addListener((ModelEvent.ModifyBakingResult event) -> wrap(event, item));
    }

    /** Wraps an item's baked model with its baked icon. */
    private static void wrap(ModelEvent.ModifyBakingResult event, Supplier<? extends Item> item) {
        var models = event.getModels();
        models.computeIfPresent(own(item), (key, model) -> iconed(model, models.get(icon(item))));
    }

    //? if neoforge {
    /** An item's icon's model, as the game loads a model no block state or item names. */
    private static ModelResourceLocation icon(Supplier<? extends Item> item) {
        return ModelResourceLocation.standalone(ItemIcons.icon(item));
    }

    /** The model the game draws an item by. */
    private static ModelResourceLocation own(Supplier<? extends Item> item) {
        return ModelResourceLocation.inventory(ItemIcons.id(item));
    }
    //?} else {
    /*/^* An item's icon's model, as the game loads a model no block state or item names. ^/
    private static ResourceLocation icon(Supplier<? extends Item> item) {
        return ItemIcons.icon(item);
    }

    /^* The model the game draws an item by. ^/
    private static ModelResourceLocation own(Supplier<? extends Item> item) {
        return new ModelResourceLocation(ItemIcons.id(item), "inventory");
    }
    *///?}

    /** An item's model wrapped to hand the game its icon in a screen; as it is where the icon is missing. */
    private static BakedModel iconed(BakedModel model, @Nullable BakedModel icon) {
        return icon == null ? model : new Iconed(model, icon);
    }

    /** An item's model, handing the game its icon's in place of its own when the game draws it in a screen. */
    private static final class Iconed extends BakedModelWrapper<BakedModel> {
        private final BakedModel icon;

        Iconed(BakedModel model, BakedModel icon) {
            super(model);
            this.icon = icon;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            return (context == ItemDisplayContext.GUI ? icon : originalModel).applyTransform(context, pose, leftHand);
        }
    }
}
//?}
