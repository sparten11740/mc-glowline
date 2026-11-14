package dev.glowline.platform.fabric.client;

//? if <1.21.4 {
import dev.glowline.Glowline;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The strip's faces drawn at full brightness on Fabric before 1.21.4, as Forge's and NeoForge's own model data have
 * them drawn there, and vanilla's light emission from 1.21.4 (docs/plan.md 4.6): each of the strip's models, as the
 * game bakes it, is wrapped so its quads take the Fabric Rendering API's emissive material, unshaded and with no
 * ambient occlusion. Where no renderer draws that API, as Sodium 0.5 does not without Indium, the strip is drawn as it
 * is, lit by its own glow.
 */
final class StripGlow {
    private StripGlow() {
    }

    /** Has the strip's models wrapped as the game bakes them. */
    static void register() {
        ModelLoadingPlugin.register(plugin -> plugin.modifyModelAfterBake().register(StripGlow::glowing));
    }

    /** A model as baked, wrapped to glow where it is one of the strip's and a renderer can draw it so. */
    private static BakedModel glowing(BakedModel model, ModelModifier.AfterBake.Context context) {
        Renderer renderer = RendererAccess.INSTANCE.getRenderer();
        if (renderer == null || model == null || !isStrip(context)) {
            return model;
        }
        return new Glowing(model, renderer.materialFinder().emissive(true).disableDiffuse(true)
            .ambientOcclusion(TriState.FALSE).find());
    }

    //? if >=1.21 {
    /*private static boolean isStrip(ModelModifier.AfterBake.Context context) {
        return context.topLevelId() != null ? isStrip(context.topLevelId().id()) : isStrip(context.resourceId());
    }
    *///?} else {
    private static boolean isStrip(ModelModifier.AfterBake.Context context) {
        return isStrip(context.id());
    }
    //?}

    /** Whether a model is one of the strip's: its block's, by a state, or one of the models its states draw. */
    private static boolean isStrip(@Nullable ResourceLocation id) {
        return id != null && id.getNamespace().equals(Glowline.MOD_ID)
            && (id.getPath().equals("led_strip") || id.getPath().startsWith("block/led_strip/"));
    }

    /** One of the strip's models, its quads drawn in a glowing material. */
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
            quad.material(material);
            return true;
        }
    }
}
//?}
