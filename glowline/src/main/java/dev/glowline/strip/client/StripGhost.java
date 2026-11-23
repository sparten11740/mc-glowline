package dev.glowline.strip.client;

import dev.glowline.client.Boxes;
import dev.glowline.client.ClientPlatform;
import dev.glowline.client.LitDrawing;
import dev.glowline.client.OverLight;
import dev.glowline.strip.StripLights;
import dev.glowline.strip.Strips;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * The laying ghost (docs/plan.md 3, decision 8): while a player holds a strip and looks where it could be laid, a faint
 * strip there in the colour held, lying as it would, a corner strip where the click would tuck one into an edge, and
 * the strips it joins as they would turn to meet it, fainter, so a player sees what laying it will do before they do.
 * Worked out on the client by the rule laying keeps, sneaking too, and drawn after the level's translucent blocks each
 * frame by each version's {@link LitDrawing}, so held on stained glass, ice or water it shows in front of it in the
 * colour held; or, while a light renderer lays its light on the picture and draws over it, over that light, as what
 * stands over the world ({@link OverLight#overlay}), so it keeps the colour held beside a run that Luminel lights in
 * another, and shows in front of the glass, ice or water it is held on, as without Luminel, wherever Luminel lays its
 * light ({@link OverLight.Batches}). What of it lies in water is drawn as what lies on faces ({@link
 * OverLight#onFaces}), before translucent blocks, so the water over it shows it through as it shows the floor beneath:
 * drawn after the water, it lay behind the water's surface, which hid it as a block would.
 */
public final class StripGhost {
    /** How strongly the strip laid shows, and the strips it turns, as alpha, 0 to 255. */
    private static final int LAID_ALPHA = 0x99;
    private static final int TURNED_ALPHA = 0x55;
    /** The colour the strips it turns are shown in, as red, green and blue: white. */
    private static final int TURNED = 0xFFFFFF;
    /** How far a ghost's box stands out from the strip it shows, in blocks, so it shows over a strip already there. */
    private static final double COVER = 0.003;
    /** The middle of a face or an edge, where two bars of a strip meet, in blocks from its block's corner. */
    private static final double MIDDLE = 0.5;

    private StripGhost() {
    }

    /**
     * Has the ghost drawn each frame: what of it lies in water before the level's translucent blocks, the rest after
     * them; or each over a light renderer's light, in the batch it belongs to.
     */
    public static void register(ClientPlatform platform) {
        OverLight.onFaces(platform, () -> Boxes.inLevel(now(true)));
        OverLight.overlay(platform, () -> Boxes.inLevel(now(false)));
    }

    /**
     * The ghost's boxes now, for this client's player, of the strips lying in water or of those lying out of it; none
     * while they hold no strip or look where none could lie.
     */
    private static List<Boxes.Lit> now(boolean inWater) {
        Minecraft game = Minecraft.getInstance();
        Player player = game.player;
        if (player == null || game.level == null || !(game.hitResult instanceof BlockHitResult hit)
            || hit.getType() == HitResult.Type.MISS || !Strips.lays(player.getMainHandItem().getItem())) {
            return List.of();
        }
        ItemStack held = player.getMainHandItem();
        Map<BlockPos, BlockState> laid = StripLights.laying(new BlockPlaceContext(player, InteractionHand.MAIN_HAND,
            held, hit));
        if (laid == null) {
            return List.of();
        }
        BlockPos pos = laid.keySet().iterator().next();
        int colour = LAID_ALPHA << 24 | Strips.colourOf(held.getItem()).rgb();
        List<Boxes.Lit> ghosts = new ArrayList<>();
        for (Map.Entry<BlockPos, BlockState> strip : laid.entrySet()) {
            BlockPos at = strip.getKey();
            if (inWater(game.level, at) == inWater) {
                addBoxes(at, strip.getValue(), at.equals(pos) ? colour : TURNED_ALPHA << 24 | TURNED, ghosts);
            }
        }
        return ghosts;
    }

    /** Whether a block holds water, as a strip laid in a pool or a waterlogged strip there does. */
    private static boolean inWater(Level level, BlockPos at) {
        return level.getFluidState(at).is(FluidTags.WATER);
    }

    /**
     * Adds the boxes of a strip of either kind as it would lie in a block, by the state it would have, in a colour:
     * each bar from its middle to its end only, so two bars, which overlap at their middle, show there no stronger than
     * elsewhere.
     */
    private static void addBoxes(BlockPos at, BlockState strip, int argb, List<Boxes.Lit> ghosts) {
        StripLights.bars(strip).forEach(bar -> ghosts.add(new Boxes.Lit(half(bar).move(at.getX(), at.getY(), at.getZ())
            .inflate(COVER), argb)));
    }

    /** A bar's box from its middle to the side it runs to. */
    private static AABB half(StripLights.Bar bar) {
        Direction.Axis along = bar.edge().getAxis();
        boolean toLow = bar.edge().getAxisDirection() == Direction.AxisDirection.NEGATIVE;
        double from = toLow ? bar.box().min(along) : MIDDLE;
        double to = toLow ? MIDDLE : bar.box().max(along);
        AABB box = bar.box();
        return new AABB(along == Direction.Axis.X ? from : box.minX, along == Direction.Axis.Y ? from : box.minY,
            along == Direction.Axis.Z ? from : box.minZ, along == Direction.Axis.X ? to : box.maxX,
            along == Direction.Axis.Y ? to : box.maxY, along == Direction.Axis.Z ? to : box.maxZ);
    }
}
