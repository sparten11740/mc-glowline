package dev.glowline.platform.fabric.client;

//? if <1.21.4 {
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A block's tinted faces drawn at full brightness on Fabric before 1.21.4, as Forge's and NeoForge's own model data
 * have them drawn there, and vanilla's light emission from 1.21.4 (docs/plan.md 4.6): each of the block's models, as
 * the game bakes it, is wrapped so its tinted quads take the Fabric Rendering API's emissive material, unshaded and
 * with no ambient occlusion, its untinted ones (a strip's cut-end caps) left lit and shaded as the model has them.
 * Where no renderer draws that API, as Sodium 0.5 does not without Indium, the block is drawn as it is, lit by its own
 * glow.
 */
final class TintGlow {
    private TintGlow() {
    }

    /**
     * Has a block's models wrapped as the game bakes them: those named for it, its block state's and those under
     * {@code block/<its name>/}, as the generator writes them.
     */
    static void register(Supplier<? extends Block> block) {
        ModelLoadingPlugin.register(plugin -> plugin.modifyModelAfterBake().register((model, context) -> glowing(
            model, context, BuiltInRegistries.BLOCK.getKey(block.get()))));
    }

    /** A model as baked, wrapped to glow where it is one of the block's and a renderer can draw it so. */
    private static BakedModel glowing(BakedModel model, ModelModifier.AfterBake.Context context,
        ResourceLocation block) {
        Renderer renderer = RendererAccess.INSTANCE.getRenderer();
        if (renderer == null || model == null || !isOf(context, block)) {
            return model;
        }
        return new Glowing(model, renderer.materialFinder().emissive(true).disableDiffuse(true)
            .ambientOcclusion(TriState.FALSE).find());
    }

    //? if >=1.21 {
    /*private static boolean isOf(ModelModifier.AfterBake.Context context, ResourceLocation block) {
        return context.topLevelId() != null ? isOf(context.topLevelId().id(), block)
            : isOf(context.resourceId(), block);
    }
    *///?} else {
    private static boolean isOf(ModelModifier.AfterBake.Context context, ResourceLocation block) {
        return isOf(context.id(), block);
    }
    //?}

    /** Whether a model is one of a block's: its block state's, or one of the models under its name its states draw. */
    private static boolean isOf(@Nullable ResourceLocation id, ResourceLocation block) {
        return id != null && id.getNamespace().equals(block.getNamespace()) && (id.getPath().equals(block.getPath())
            || id.getPath().startsWith("block/" + block.getPath() + "/"));
    }

    /** One of the block's models, its tinted quads drawn in a glowing material. */
    private static final class Glowing extends ForwardingBakedModel {
        private final RenderMaterial material;

        Glowing(BakedModel model, RenderMaterial material) {
            this.wrapped = model;
            this.material = material;
        }

        @Override
        public boolean isVanillaAdapter() {
            return false;
        }

        @Override
        public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos,
            Supplier<RandomSource> random, RenderContext context) {
            context.pushTransform(this::glow);
            super.emitBlockQuads(level, state, pos, random, context);
            context.popTransform();
        }

        private boolean glow(MutableQuadView quad) {
            if (quad.colorIndex() >= 0) {
                quad.material(material);
            }
            return true;
        }
    }
}
//?}
