package dev.glowline.strip.client;

import dev.glowline.client.ClientPlatform;
import dev.glowline.strip.StripLights;
import dev.glowline.strip.Strips;
import dev.glowline.strip.rules.Strip;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * The laying ghost (docs/plan.md 3, decision 8): while a player holds a strip and looks where it could be laid, a faint
 * strip there in the colour held, lying as it would, and the strips it joins as they would turn to meet it, fainter, so
 * a player sees what laying it will do before they do. Worked out on the client by the rule laying keeps, sneaking
 * too, and drawn after the level's translucent blocks each frame by each version's {@link GhostRenderer}.
 */
public final class StripGhost {
    /** A box of the ghost, in the world, and its colour, as alpha, red, green and blue. */
    public record Ghost(AABB box, int argb) {
    }

    /** How strongly the strip laid shows, and the strips it turns, as alpha, 0 to 255. */
    private static final int LAID_ALPHA = 0x99;
    private static final int TURNED_ALPHA = 0x55;
    /** The colour the strips it turns are shown in, as red, green and blue: white. */
    private static final int TURNED = 0xFFFFFF;
    /** How far a ghost's box stands out from the strip it shows, in blocks, so it shows over a strip already there. */
    private static final double COVER = 0.003;
    /** The middle of a face, where a strip's two bars meet, in blocks from its block's corner. */
    private static final double MIDDLE = 0.5;

    private StripGhost() {
    }

    /** Has the ghost drawn after the level's translucent blocks each frame. */
    public static void register(ClientPlatform platform) {
        platform.worldDrawing(GhostRenderer::draw);
    }

    /** The ghost's boxes now, for this client's player; none while they hold no strip or look where none could lie. */
    public static List<Ghost> now() {
        Minecraft game = Minecraft.getInstance();
        Player player = game.player;
        if (player == null || game.level == null || !(game.hitResult instanceof BlockHitResult hit)
            || hit.getType() == HitResult.Type.MISS || !Strips.lays(player.getMainHandItem().getItem())) {
            return List.of();
        }
        ItemStack held = player.getMainHandItem();
        BlockPlaceContext context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, held, hit);
        if (!context.canPlace()) {
            return List.of();
        }
        BlockPos pos = context.getClickedPos();
        Map<BlockPos, Strip> laid = StripLights.laying(game.level, pos, context.getClickedFace().getOpposite(),
            context.getHorizontalDirection(), player.getXRot(), player.isShiftKeyDown());
        if (laid == null) {
            return List.of();
        }
        int colour = LAID_ALPHA << 24 | Strips.colourOf(held.getItem()).rgb();
        List<Ghost> ghosts = new ArrayList<>();
        laid.forEach((at, strip) -> addBoxes(at, strip, at.equals(pos) ? colour : TURNED_ALPHA << 24 | TURNED, ghosts));
        return ghosts;
    }

    /**
     * Adds the boxes of a strip as it would lie in a block, in a colour: each bar from the face's middle to its edge
     * only, so a strip's two bars, which overlap at its middle, show there no stronger than elsewhere.
     */
    private static void addBoxes(BlockPos at, Strip strip, int argb, List<Ghost> ghosts) {
        StripLights.bars(strip).forEach(bar -> ghosts.add(new Ghost(half(bar).move(at.getX(), at.getY(), at.getZ())
            .inflate(COVER), argb)));
    }

    /** A bar's box from the face's middle to the edge it runs to. */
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
