package dev.glowline.controller.client;

import dev.glowline.client.CalmLights;
import dev.glowline.controller.LightSetting;
import dev.glowline.controller.PanelBlock;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.PanelFace;
import dev.glowline.controller.PanelPart;
import dev.glowline.controller.rules.RedstoneSetting;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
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

    /**
     * What the crosshair rests on of a controller's face: the tile of its own face under it, -1 for none; the tile of
     * a wide panel's right half under it, -1 for none; and the control there, or nothing.
     */
    public record Look(int first, int second, @Nullable PanelControls.Control control) {
    }

    /** What the crosshair rests on of a controller's face, either half of a wide panel's. */
    public static Look of(PanelBlockEntity panel) {
        BlockState state = panel.getBlockState();
        PanelPart part = state.getValue(PanelBlock.PART);
        int first = lookedTile(panel.getBlockPos(), state, panel.page());
        int second = part == PanelPart.LEFT ? lookedTile(PanelBlock.partner(state, panel.getBlockPos()),
            state.setValue(PanelBlock.PART, PanelPart.RIGHT), panel.secondPage()) : -1;
        PanelControls.Control control = first >= 0 ? control(panel.page(), part, first)
            : second >= 0 ? control(panel.secondPage(), PanelPart.RIGHT, second) : null;
        return new Look(first, second, control);
    }

    @Nullable
    private static PanelControls.Control control(PanelControls.Page page, PanelPart part, int tile) {
        List<PanelControls.Control> controls = PanelControls.controls(page, part);
        return tile < controls.size() ? controls.get(tile) : null;
    }

    /** What a controller's own face shows, with what the crosshair rests on, at a drawing time. */
    public static PanelArt.View first(PanelBlockEntity panel, Look look, double ticks) {
        return view(panel, panel.page(), panel.getBlockState().getValue(PanelBlock.PART), look.first(), ticks);
    }

    /** What a wide panel's right half shows, drawn by its left half, at a drawing time; nothing for other panels. */
    @Nullable
    public static PanelArt.View second(PanelBlockEntity panel, Look look, double ticks) {
        return panel.getBlockState().getValue(PanelBlock.PART) == PanelPart.LEFT
            ? view(panel, panel.secondPage(), PanelPart.RIGHT, look.second(), ticks) : null;
    }

    private static PanelArt.View view(PanelBlockEntity panel, PanelControls.Page page, PanelPart part, int looked,
        double ticks) {
        return new PanelArt.View(page, part, panel.setting(), panel.shown(), looked, panel.status(), ticks,
            CalmLights.on() || panel.calmWorld(), panel.signal(), scenes(panel), panel.alarmed());
    }

    /** The tile of the face of the controller at a block, showing a page, under the crosshair; -1 for none. */
    public static int lookedTile(BlockPos pos, BlockState state, PanelControls.Page page) {
        if (!(Minecraft.getInstance().hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)) {
            return -1;
        }
        double[] at = PanelFace.of(state).touched(hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)),
            hit.getDirection());
        return at == null ? -1 : PanelControls.layout(page, state.getValue(PanelBlock.PART)).at(at[0], at[1]);
    }
}
