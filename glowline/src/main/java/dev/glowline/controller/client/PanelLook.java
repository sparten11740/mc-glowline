package dev.glowline.controller.client;

import dev.glowline.controller.LightSetting;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.PanelFace;
import dev.glowline.controller.rules.RedstoneSetting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What a client reads of a controller to draw its face: which tile the player's crosshair rests on, worked out by the
 * same tiles the server takes a touch by (see {@link PanelControls}), so what lights up is what touching it does; and
 * its scenes.
 */
public final class PanelLook {
    private PanelLook() {
    }

    /** A controller's scenes, each as saved, or nothing where none is, in order, for its face to show. */
    public static List<LightSetting> scenes(PanelBlockEntity panel) {
        List<LightSetting> scenes = new ArrayList<>();
        for (int scene = 0; scene < RedstoneSetting.SCENES_KEPT; scene++) {
            scenes.add(panel.scene(scene));
        }
        return scenes;
    }

    /** The tile of the face of the controller at a block, showing a page, under the crosshair; -1 for none. */
    public static int lookedTile(BlockPos pos, BlockState state, PanelControls.Page page) {
        if (!(Minecraft.getInstance().hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)) {
            return -1;
        }
        double[] at = PanelFace.of(state).touched(hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)),
            hit.getDirection());
        return at == null ? -1 : PanelControls.layout(page).at(at[0], at[1]);
    }
}
