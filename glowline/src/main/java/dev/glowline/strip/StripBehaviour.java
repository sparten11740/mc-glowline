package dev.glowline.strip;

import dev.glowline.strip.rules.Glow;
import dev.glowline.strip.rules.HandLaying;
import dev.glowline.strip.rules.Laid;
import dev.glowline.strip.rules.StripLaying;
import dev.glowline.strip.rules.StripShears;
import dev.glowline.config.GlowlineConfig;
import dev.glowline.mc.Mc;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What a strip of either kind does as a block, the same on every Minecraft version: each version's
 * {@link LedStripBlock} hands its block methods here, keeping only their signatures. Laid by a click with a strip's
 * item, it lies as the rules choose ({@link HandLaying}): as a corner strip running on from a corner run, or tucked
 * into an edge where the click lands near one, else on the face clicked. Down, the strips it joins turn to meet it; it
 * stays only while what it lies against holds it; and when it goes, the strips round it look again at the corners
 * they fill. Laid in water it lies under it, as a rail does.
 */
final class StripBehaviour {
    /** How loud the click of a strip made or unmade its own indicator is. */
    private static final float INDICATOR_VOLUME = 0.6F;
    /** Every kind of strip, by which a strip the rules lay finds its block. */
    private static final List<StripKind> KINDS = List.of(FaceKind.INSTANCE, CornerKind.INSTANCE, JunctionKind.INSTANCE);

    private StripBehaviour() {
    }

    /**
     * Where a click with a strip's item lays it, as the game places a block: past the free end of a corner strip it
     * lands on, nearest the point clicked, as the next corner strip along its edge, where the block past that end is
     * itself free and the player is not sneaking (see {@link HandLaying#pastCornerEnd}); else where the game would,
     * beside the face clicked.
     */
    static BlockPlaceContext placing(BlockPlaceContext context) {
        Player player = context.getPlayer();
        BlockPos clicked = context.replacingClickedOnBlock() ? context.getClickedPos()
            : context.getClickedPos().relative(context.getClickedFace().getOpposite());
        Vec3 point = context.getClickLocation().subtract(Vec3.atLowerCornerOf(clicked));
        Direction past = HandLaying.pastCornerEnd(new LevelStrips(context.getLevel()), clicked, point.x, point.y,
            point.z, toward -> movedOn(context, clicked, toward).replacingClickedOnBlock(),
            player != null && player.isShiftKeyDown());
        return past == null ? context : movedOn(context, clicked, past);
    }

    /**
     * A click moved on from the block clicked into the block beside it one way, as on the middle of that block's face
     * beyond: the game lays a strip in that block itself only where it is free, and in the block past it where not.
     */
    private static BlockPlaceContext movedOn(BlockPlaceContext context, BlockPos clicked, Direction toward) {
        return BlockPlaceContext.at(context, clicked.relative(toward), toward);
    }

    /** A click with a strip's item where the space it would lay it in is taken: a thunk and a puff of smoke there. */
    static void taken(BlockPlaceContext context) {
        if (context.getLevel() instanceof ServerLevel server) {
            StripCues.refused(server, context.getClickedPos(), context.getClickedFace().getOpposite());
        }
    }

    /**
     * The state of a strip laid by a click with a strip's item, of the kind the click lays (see {@link #laying});
     * nothing where none can lie there, with a thunk and a puff of smoke.
     */
    @Nullable
    static BlockState placement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Map<BlockPos, BlockState> laid = laying(context);
        if (laid == null) {
            if (context.getLevel() instanceof ServerLevel server) {
                StripCues.refused(server, pos, context.getClickedFace().getOpposite());
            }
            return null;
        }
        boolean underWater = context.getLevel().getFluidState(pos).getType() == Fluids.WATER;
        return laid.get(pos).setValue(StripStates.WATERLOGGED, underWater);
    }

    /**
     * What a click with a strip's item, where it places a block, would change, by the rule laying keeps: of whichever
     * kind the click lays (see {@link HandLaying}), or, laid on a floor for a player by something laying strips for
     * them, a strip on that floor alone (see {@link FloorLaying}); the strip laid first, then each strip it joins, as
     * the state each would have; nothing where none can be laid.
     */
    @Nullable
    static Map<BlockPos, BlockState> laying(BlockPlaceContext context) {
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        Vec3 point = context.getClickLocation().subtract(Vec3.atLowerCornerOf(pos));
        HandLaying.Click click = new HandLaying.Click(pos, context.getClickedFace().getOpposite(), point.x, point.y,
            point.z, context.getHorizontalDirection(), player == null ? 0 : player.getXRot(),
            player != null && player.isShiftKeyDown());
        LevelStrips strips = new LevelStrips(context.getLevel());
        Map<BlockPos, ? extends Laid> laid = context instanceof FloorLaying
            ? StripLaying.lay(strips, pos, click.face(), click.facing(), click.pitch(), click.alone())
            : HandLaying.lay(strips, click);
        if (laid == null) {
            return null;
        }
        return statesOf(context.getLevel(), kindOf(laid.get(pos)), pos, laid);
    }

    /**
     * The states of strips as a strip of a kind laid in a block would leave them: its own, from its kind's block, and
     * each it joins, from the block it lies in now.
     */
    private static Map<BlockPos, BlockState> statesOf(Level level, StripKind kind, BlockPos pos,
        Map<BlockPos, ? extends Laid> laid) {
        Map<BlockPos, BlockState> states = new LinkedHashMap<>();
        laid.forEach((at, strip) -> states.put(at, stateOf(at.equals(pos) ? kind.block().defaultBlockState()
            : level.getBlockState(at), strip)));
        return states;
    }

    /**
     * A strip block's state set to lie as given, in the block of the strip's kind, under the same water and glowing as
     * bright where that is another, as a strip becoming a junction is; any other block's as it is.
     */
    private static BlockState stateOf(BlockState state, Laid strip) {
        if (!(state.getBlock() instanceof StripBlock block)) {
            return state;
        }
        if (block.kind().lays(strip)) {
            return block.with(state, strip);
        }
        StripBlock other = kindOf(strip).block();
        BlockState fresh = other.defaultBlockState().setValue(StripStates.WATERLOGGED,
            state.getValue(StripStates.WATERLOGGED)).setValue(StripStates.GLOW, state.getValue(StripStates.GLOW));
        return other.with(fresh, strip);
    }

    /** The kind a strip, as the rules have it, is of. */
    private static StripKind kindOf(Laid strip) {
        return KINDS.stream().filter(kind -> kind.lays(strip)).findFirst().orElseThrow();
    }

    /**
     * Laid, it takes the colour of the item it was laid from, on the client as well so it shows at once; the strips it
     * joins turn to meet it and fill the corners round to it, with a snap and a glint where it joins; laid sneaking,
     * none turns.
     */
    static void placed(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (level.getBlockEntity(pos) instanceof StripBlockEntity strip) {
            strip.setColour(Strips.colourOf(stack.getItem()));
        }
        if (level instanceof ServerLevel server && state.getBlock() instanceof StripBlock block) {
            boolean alone = placer != null && placer.isShiftKeyDown();
            LevelStrips strips = new LevelStrips(level);
            Map<BlockPos, ? extends Laid> changed = block.kind().meet(strips, pos, state, alone);
            set(level, changed);
            StripCues.laid(server, pos, block.laid(level.getBlockState(pos)).joinedEnds(strips, pos), changed.keySet());
            StripLights.changed(server, pos);
        }
    }

    /**
     * Something used on a strip: shears cut the joint at the end nearest where they touched, or mend it where it was
     * cut, with a snip or a snap; a dye colours it (see {@link #dyed}); redstone dust makes it its own indicator, or
     * not (see {@link #dusted}); anything else does nothing. Whether any was used, so the hand swings.
     */
    static boolean usedOn(Level level, BlockPos pos, BlockState state, Player player, ItemStack stack, Vec3 hit) {
        if (stack.is(Items.REDSTONE)) {
            dusted(level, pos, player, stack);
            return true;
        }
        Optional<String> dye = Mc.dyeColour(stack);
        if (dye.isPresent()) {
            dyed(level, pos, player, stack, StripColours.named(dye.get()));
            return true;
        }
        if (!(stack.getItem() instanceof ShearsItem)) {
            return false;
        }
        if (level instanceof ServerLevel server && state.getBlock() instanceof StripBlock block) {
            double x = hit.x - pos.getX();
            double y = hit.y - pos.getY();
            double z = hit.z - pos.getZ();
            boolean mended = StripShears.mends(block.laid(state), x, y, z);
            Map<BlockPos, Laid> changed = StripShears.shear(new LevelStrips(level), pos, x, y, z);
            set(level, changed);
            StripCues.sheared(server, pos, mended, changed.keySet());
            StripLights.changed(server, pos);
        }
        return true;
    }

    /**
     * An item used on a block while sneaking, which the game passes the block by for: a dye so used on a strip colours
     * that strip alone (see {@link #dyed}). Whether it was, on a client too, so the hand swings and nothing more
     * happens.
     */
    static boolean usedSneaking(Level level, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        Optional<String> dye = Mc.dyeColour(stack);
        if (!player.isSecondaryUseActive() || dye.isEmpty()
            || !(level.getBlockState(hit.getBlockPos()).getBlock() instanceof StripBlock)) {
            return false;
        }
        dyed(level, hit.getBlockPos(), player, stack, StripColours.named(dye.get()));
        return true;
    }

    /**
     * A dye used on a strip: what lights the strip takes its colour, as a controller does, or refuses it with a dull
     * thunk and a puff of smoke, the dye kept, while redstone sets its colour; else the strip's whole run is laid in it
     * from now on, or, sneaking, the strip alone, with the sound of dye; one dye used, but in creative.
     */
    private static void dyed(Level level, BlockPos pos, Player player, ItemStack stack, StripColour colour) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        StripLights.DyeTaken taken = StripLights.dyeTaken(server, pos, colour);
        if (taken == StripLights.DyeTaken.REFUSED) {
            StripCues.refused(server, pos, new LevelStrips(level).laidAt(pos).faces().get(0));
            return;
        }
        if (taken == StripLights.DyeTaken.LEFT) {
            Set<BlockPos> strips = player.isShiftKeyDown() ? Set.of(pos)
                : StripLights.runOf(level, pos, GlowlineConfig.get().runLength()).strips();
            strips.forEach(strip -> recolour(level, strip, colour));
        }
        level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
    }

    /**
     * Redstone dust used on a strip makes it its own indicator, glowing as its holder's power says, with a click; one
     * dust used, but in creative. Used on an indicator, it makes it an ordinary strip again, glowing full, and whatever
     * lights it hears it changed.
     */
    private static void dusted(Level level, BlockPos pos, Player player, ItemStack stack) {
        if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof StripBlockEntity strip)) {
            return;
        }
        boolean on = !strip.indicator();
        strip.setIndicator(on);
        StripLights.setGlow(level, pos, on ? Glow.forSignal(holderSignal(level, pos)) : Glow.FULL);
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, INDICATOR_VOLUME, on ? 1.2F : 0.8F);
        if (on && !player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        StripLights.changed(server, pos);
    }

    /** Something beside a strip changed: an indicator glows anew by its holder's power. */
    static void neighbourChanged(Level level, BlockPos pos) {
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof StripBlockEntity strip
            && strip.indicator()) {
            StripLights.setGlow(level, pos, Glow.forSignal(holderSignal(level, pos)));
        }
    }

    /** The strongest power reaching any block a strip lies against, 0 to 15. */
    private static int holderSignal(Level level, BlockPos pos) {
        return new LevelStrips(level).laidAt(pos).faces().stream()
            .mapToInt(face -> level.getBestNeighborSignal(pos.relative(face))).max().orElse(0);
    }

    /** Lays the strip in a block in a colour from now on, its own. */
    private static void recolour(Level level, BlockPos strip, StripColour colour) {
        if (level.getBlockEntity(strip) instanceof StripBlockEntity entity) {
            entity.setColour(colour);
        }
    }

    /** Whether a strip stays where it is: only while what it lies against holds it (see {@link Laid#survives}). */
    static boolean survives(BlockGetter level, BlockPos pos, BlockState state) {
        return state.getBlock() instanceof StripBlock block && block.laid(state).survives(new LevelStrips(level), pos);
    }

    /** What picking a strip gives, as middle-clicking it does: the item of its colour. */
    static ItemStack picked(BlockGetter level, BlockPos pos) {
        return new ItemStack(Strips.item(StripBlockEntity.colourOf(level.getBlockEntity(pos))));
    }

    /**
     * What a strip drops, as its loot table says (one strip, unless an explosion destroyed it), each strip dropped of
     * its own colour.
     */
    static List<ItemStack> drops(List<ItemStack> dropped, LootParams.Builder params) {
        StripColour colour = StripBlockEntity.colourOf(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY));
        return dropped.stream().map(stack -> Strips.lays(stack.getItem())
            ? new ItemStack(Strips.item(colour), stack.getCount()) : stack).toList();
    }

    /** The water a strip lies under, or none. */
    static FluidState fluid(BlockState state) {
        boolean underWater = state.getValue(StripStates.WATERLOGGED);
        return underWater ? Fluids.WATER.getSource(false) : Fluids.EMPTY.defaultFluidState();
    }

    /**
     * What a strip is once a block beside it changes: itself while every face it lies on is held, else air, which the
     * game takes for the strip broken, so it gives one strip back, and any water it lay under stays.
     */
    static BlockState updated(BlockGetter level, BlockPos pos, BlockState state) {
        return survives(level, pos, state) ? state : Blocks.AIR.defaultBlockState();
    }

    /**
     * Gone, by whatever means, the strips round it look again at the corners they fill, and whatever watches strips
     * hears of it.
     */
    static void removed(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            set(level, StripLaying.cornersAround(new LevelStrips(level), pos));
            StripLights.changed(server, pos);
        }
    }

    /** Sets each strip to lie as given, where it has changed. */
    private static void set(Level level, Map<BlockPos, ? extends Laid> strips) {
        strips.forEach((at, strip) -> set(level, at, strip));
    }

    /**
     * Sets a strip to lie as given, where it has changed; set in a block of another kind, it keeps its colour and all
     * else its block entity held, which the game's new block would otherwise start afresh.
     */
    private static void set(Level level, BlockPos at, Laid strip) {
        BlockState there = level.getBlockState(at);
        BlockState now = stateOf(there, strip);
        if (now == there) {
            return;
        }
        StripBlockEntity.Kept kept = !now.is(there.getBlock())
            && level.getBlockEntity(at) instanceof StripBlockEntity was ? was.kept() : null;
        level.setBlock(at, now, Block.UPDATE_ALL);
        if (kept != null && level.getBlockEntity(at) instanceof StripBlockEntity fresh) {
            fresh.keep(kept);
        }
    }
}
