package dev.glowline.strip;

import dev.glowline.strip.rules.HandLaying;
import dev.glowline.strip.rules.Laid;
import dev.glowline.strip.rules.StripWorld;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A kind of LED strip, by how it lies in its block: on a face, as the LED strip does ({@link FaceKind}), or tucked into
 * an edge where two faces meet, as the corner strip does ({@link CornerKind}). Each kind's block is a
 * {@link StripBlock} handing what differs to its kind: what its block state keeps, how a strip of it lies, its outline
 * and bars, and how it joins once laid; which kind a click lays is the rules' ({@link HandLaying}). Everything else a
 * strip does, its color, its glow, its drops, is the same for both ({@link StripBehavior}), as are its rules wherever
 * they read {@link Laid}.
 */
interface StripKind {
    /** Its block. */
    StripBlock block();

    /** Adds the properties its block state keeps to its block's states. */
    void define(StateDefinition.Builder<Block, BlockState> builder);

    /** The state its block starts from. */
    BlockState initial(BlockState any);

    /** A strip of it as it lies, from its state. */
    Laid laid(BlockState state);

    /** Its state set to lie as given, by a strip of its own kind. */
    BlockState with(BlockState state, Laid laid);

    /** Its outline, from its state, for aiming at it and breaking it. */
    VoxelShape shape(BlockState state);

    /** The bars of a strip of it, from its state, as its outline has them. */
    List<StripLights.Bar> bars(BlockState state);

    /**
     * The bits past its block that a strip of it fills corners with, from its state; none unless a kind goes on round
     * the outside of a block.
     */
    default List<AABB> corners(BlockState state) {
        return List.of();
    }

    /** Whether a strip, as the rules have it, is of this kind. */
    boolean lays(Laid strip);

    /**
     * What a strip of it, lying as its state says in a block, changes round it once laid: itself first, then each strip
     * it joins, turned to meet it, as each lies afterwards; turning nothing laid alone.
     */
    Map<BlockPos, ? extends Laid> meet(StripWorld world, BlockPos pos, BlockState state, boolean alone);
}
