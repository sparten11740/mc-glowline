package dev.glowline.strip;

import dev.glowline.strip.rules.Glow;
import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripLaying;
import dev.glowline.strip.rules.StripPath;
import dev.glowline.strip.rules.StripShears;
import dev.glowline.config.GlowlineConfig;
import dev.glowline.mc.Mc;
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
 * What a strip does as a block, the same on every Minecraft version: each version's {@link LedStripBlock} hands its
 * block methods here, keeping only their signatures. It lies as {@link StripLaying} chooses when laid, has the strips
 * it joins turn to meet it once it is down, stays only while every face it lies on is held, and when it goes, has the
 * strips round it look again at the corners they fill. Laid in water it lies under it, as a rail does.
 */
final class StripBehaviour {
    /** How loud the click of a strip made or unmade its own indicator is. */
    private static final float INDICATOR_VOLUME = 0.6F;

    private StripBehaviour() {
    }

    /** The state of a strip laid against the face clicked, or nothing where no face there can hold one. */
    @Nullable
    static BlockState placement(Block block, BlockPlaceContext context) {
        Player player = context.getPlayer();
        float pitch = player == null ? 0 : player.getXRot();
        boolean alone = player != null && player.isShiftKeyDown();
        BlockPos pos = context.getClickedPos();
        Direction face = context.getClickedFace().getOpposite();
        Map<BlockPos, Strip> laid = StripLaying.lay(new LevelStrips(context.getLevel()), pos, face,
            context.getHorizontalDirection(), pitch, alone);
        if (laid == null) {
            if (context.getLevel() instanceof ServerLevel server) {
                StripCues.refused(server, pos, face);
            }
            return null;
        }
        boolean underWater = context.getLevel().getFluidState(pos).getType() == Fluids.WATER;
        return StripStates.with(block.defaultBlockState(), laid.get(pos)).setValue(StripStates.WATERLOGGED, underWater);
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
        if (level instanceof ServerLevel server) {
            boolean alone = placer != null && placer.isShiftKeyDown();
            LevelStrips strips = new LevelStrips(level);
            StripPath path = StripStates.path(state);
            Map<BlockPos, Strip> changed = StripLaying.meet(strips, pos, path, alone);
            set(level, changed);
            StripCues.laid(server, pos, StripLaying.joinedEnds(strips, pos, path), changed.keySet());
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
        if (level instanceof ServerLevel server) {
            double x = hit.x - pos.getX();
            double y = hit.y - pos.getY();
            double z = hit.z - pos.getZ();
            boolean mended = StripShears.mends(StripStates.strip(state), x, y, z);
            Map<BlockPos, Strip> changed = StripShears.shear(new LevelStrips(level), pos, x, y, z);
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
            StripCues.refused(server, pos, StripStates.path(level.getBlockState(pos)).faces().get(0));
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

    /** The strongest power reaching any block a strip lies on, 0 to 15. */
    private static int holderSignal(Level level, BlockPos pos) {
        return StripStates.path(level.getBlockState(pos)).faces().stream()
            .mapToInt(face -> level.getBestNeighborSignal(pos.relative(face))).max().orElse(0);
    }

    /** Lays the strip in a block in a colour from now on, its own. */
    private static void recolour(Level level, BlockPos strip, StripColour colour) {
        if (level.getBlockEntity(strip) instanceof StripBlockEntity entity) {
            entity.setColour(colour);
        }
    }

    /** Whether a strip stays where it is: only while every face it lies on is held. */
    static boolean survives(BlockGetter level, BlockPos pos, BlockState state) {
        return StripLaying.survives(new LevelStrips(level), pos, StripStates.path(state));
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
    private static void set(Level level, Map<BlockPos, Strip> strips) {
        strips.forEach((at, strip) -> set(level, at, strip));
    }

    private static void set(Level level, BlockPos at, Strip strip) {
        BlockState there = level.getBlockState(at);
        if (there.getBlock() instanceof LedStripBlock) {
            BlockState now = StripStates.with(there, strip);
            if (now != there) {
                level.setBlock(at, now, Block.UPDATE_ALL);
            }
        }
    }
}
