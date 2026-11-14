package dev.glowline.controller.client;

import dev.glowline.controller.PanelControls;
import dev.glowline.controller.PanelFace;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Which tile of a controller's face the player's crosshair rests on, worked out by the same tiles the server takes a
 * touch by (see {@link PanelControls}), so what lights up is what touching it does.
 */
public final class PanelLook {
    private PanelLook() {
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
