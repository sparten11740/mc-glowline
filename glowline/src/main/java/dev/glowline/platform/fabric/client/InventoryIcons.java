package dev.glowline.platform.fabric.client;

//? if <1.21.4 {
import dev.glowline.client.ItemIcons;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * An item drawn by its inventory icon in the inventory, the hotbar and the creative tab, and plain everywhere else, on
 * Fabric before 1.21.4 (docs/plan.md 2.4), whose item models cannot say where they are drawn: its icon is loaded beside
 * the game's models, and its model, as the game bakes it, is wrapped to draw its icon's quads instead when the game
 * draws it in a screen, through the Fabric Rendering API. Where no renderer draws that API, as Sodium 0.5 does not
 * without Indium, the item is drawn plain there too.
 */
final class InventoryIcons {
    /** The variant the game names an item's own model by. */
    private static final String INVENTORY = "inventory";

    private InventoryIcons() {
    }

    /** Has an item's icon loaded with the game's models, and its model wrapped as the game bakes it. */
    static void register(Supplier<? extends Item> item) {
        ModelLoadingPlugin.register(plugin -> loading(plugin, item));
    }

    /** At each load of the game's models: the item's icon loaded with them, and its model wrapped once baked. */
    private static void loading(ModelLoadingPlugin.Context plugin, Supplier<? extends Item> item) {
        ResourceLocation icon = ItemIcons.icon(item);
        ResourceLocation id = ItemIcons.id(item);
        plugin.addModels(icon);
        plugin.modifyModelAfterBake().register((model, context) -> model != null && isOf(context, id)
            ? new Iconed(model, icon) : model);
    }

    //? if >=1.21 {
    /** Whether a model is an item's own, the one the game draws it by. */
    private static boolean isOf(ModelModifier.AfterBake.Context context, ResourceLocation item) {
        ModelResourceLocation model = context.topLevelId();
        return model != null && model.variant().equals(INVENTORY) && model.id().equals(item);
    }
    //?} else {
    /*/^* Whether a model is an item's own, the one the game draws it by. ^/
    private static boolean isOf(ModelModifier.AfterBake.Context context, ResourceLocation item) {
        return context.id() instanceof ModelResourceLocation model && model.getVariant().equals(INVENTORY)
            && model.getNamespace().equals(item.getNamespace()) && model.getPath().equals(item.getPath());
    }
    *///?}

    /** An item's model, drawing its icon's quads in place of its own when the game draws it in a screen. */
    private static final class Iconed extends ForwardingBakedModel {
        private final ResourceLocation icon;

        Iconed(BakedModel model, ResourceLocation icon) {
            this.wrapped = model;
            this.icon = icon;
        }

        @Override
        public boolean isVanillaAdapter() {
            return false;
        }

        @Override
        public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
            BakedModel drawn = context.itemTransformationMode() == ItemDisplayContext.GUI
                ? ((FabricBakedModelManager) Minecraft.getInstance().getModelManager()).getModel(icon) : wrapped;
            ((FabricBakedModel) drawn).emitItemQuads(stack, random, context);
        }
    }
}
//?}
