package dev.glowline.controller;

import dev.glowline.mc.Mc;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A controller as a block, the same on every Minecraft version (docs/plan.md 4.3): a slim panel of dark glass in a
 * black casing, a block square, hung on a wall, a floor or a ceiling as a button is, and gone with what holds it; solid
 * where it is drawn. Hung in water, or with water poured on it, it lies under it as a sign does, and the water stays
 * when it goes. Touched on its face, the control there changes its runs (see {@link PanelControls}). A wide panel is
 * two of its blocks side by side ({@link PanelPart}): the left the controller, showing two pages, the right handing
 * its touches to the left; either gone, the other goes too. Each version's {@link LedPanelBlock} adds the overrides
 * whose signatures are that version's own, handing the work here.
 */
public abstract class PanelBlock extends FaceAttachedHorizontalDirectionalBlock
    implements SimpleWaterloggedBlock, EntityBlock {
    /** The rising chime a panel placed sounds, as its light runs out along its runs: a beacon powering up, high. */
    private static final PanelControls.Note PLACED_CHIME = new PanelControls.Note(SoundEvents.BEACON_ACTIVATE, 1.6F);
    /** Which part of a panel a block is: a single panel, or a wide panel's left or right half. */
    public static final EnumProperty<PanelPart> PART = EnumProperty.create("part", PanelPart.class);
    /**
     * How many quarter turns its face is turned clockwise from upright, as seen from in front: none as a player hangs
     * it, and as many as a contraption that turned it round left it with ({@link PanelFace#turned}), so its face stays
     * as it was drawn while it turned. A world saved before panels turned holds none.
     */
    public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, 3);
    /** Whether it lies under water, hung in water or with water poured on it; in a world saved before, never. */
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    protected PanelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACE, AttachFace.WALL).setValue(FACING, Direction.NORTH)
            .setValue(PART, PanelPart.SINGLE).setValue(TURN, 0).setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, FACING, PART, TURN, WATERLOGGED);
    }

    /** Hung as a button is, under the water where it is hung, if any is there. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState hung = super.getStateForPlacement(context);
        return hung == null ? null : inWaterAt(hung, context.getLevel(), context.getClickedPos());
    }

    /** A panel's state, under water where a block holds water, else not: each half of a wide panel by its own block. */
    static BlockState inWaterAt(BlockState panel, BlockGetter level, BlockPos pos) {
        return panel.setValue(WATERLOGGED, level.getFluidState(pos).getType() == Fluids.WATER);
    }

    /** The water it lies under, or none. */
    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : Fluids.EMPTY.defaultFluidState();
    }

    /** Where the other half of a wide panel is, from one half: right of the left half, left of the right half. */
    public static BlockPos partner(BlockState state, BlockPos pos) {
        Direction right = PanelFace.of(state).right();
        return pos.relative(state.getValue(PART) == PanelPart.RIGHT ? right.getOpposite() : right);
    }

    /**
     * Whether a wide panel's half has lost its other half, told of a change beside it the way its other half lies: the
     * block there no longer that half, hung the same way.
     */
    static boolean partnerGone(BlockState state, Direction toward, BlockState there) {
        PanelPart part = state.getValue(PART);
        if (part == PanelPart.SINGLE) {
            return false;
        }
        Direction right = PanelFace.of(state).right();
        if (toward != (part == PanelPart.LEFT ? right : right.getOpposite())) {
            return false;
        }
        return !paired(state, there);
    }

    /** Whether a block is the other half of a wide panel's half: its other part, hung and turned the same way. */
    private static boolean paired(BlockState half, BlockState there) {
        PanelPart wanted = half.getValue(PART) == PanelPart.LEFT ? PanelPart.RIGHT : PanelPart.LEFT;
        return half.getValue(PART) != PanelPart.SINGLE && there.getBlock() instanceof PanelBlock
            && there.getValue(PART) == wanted && there.getValue(FACE) == half.getValue(FACE)
            && there.getValue(FACING) == half.getValue(FACING) && there.getValue(TURN).equals(half.getValue(TURN));
    }

    /**
     * A wide panel's right half about to be broken by a player in creative mode takes its left half with it, dropping
     * nothing, as a door's top takes its bottom: else the left half, going because the right went, would drop the wide
     * panel all the same. Its left half broken so needs nothing: the right half it takes drops nothing. Under water,
     * the left half leaves its water behind, as a small dripleaf's other half does.
     */
    static void breaking(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos other = partner(state, pos);
        BlockState there = level.getBlockState(other);
        if (level.isClientSide() || !player.isCreative() || state.getValue(PART) != PanelPart.RIGHT
            || !paired(state, there)) {
            return;
        }
        level.setBlock(other, there.getFluidState().createLegacyBlock(),
            Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        level.levelEvent(player, LevelEvent.PARTICLES_DESTROY_BLOCK, other, Block.getId(there));
    }

    /** The blocks a controller's panel covers: its own, and a wide panel's right half beside it. */
    public static List<BlockPos> blocksOf(BlockState controller, BlockPos pos) {
        return controller.getValue(PART) == PanelPart.LEFT ? List.of(pos, partner(controller, pos)) : List.of(pos);
    }

    /** The controller of the panel at a block, either half of a wide one; nothing where no panel is. */
    @Nullable
    public static PanelBlockEntity controllerAt(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof PanelBlock ? controllerOf(level, pos, state) : null;
    }

    /** The controller a block of a panel belongs to: its own, or for a wide panel's right half, its left half's. */
    @Nullable
    private static PanelBlockEntity controllerOf(Level level, BlockPos pos, BlockState state) {
        BlockPos at = state.getValue(PART) == PanelPart.RIGHT ? partner(state, pos) : pos;
        return level.getBlockEntity(at) instanceof PanelBlockEntity panel ? panel : null;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.create(PanelFace.of(state).box());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return PanelFace.turned(state, rotation::rotate);
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return PanelFace.turned(state, mirror::mirror);
    }

    /** A wide panel's right half has none: its left half is the controller. */
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == PanelPart.RIGHT ? null : new LedPanelBlockEntity(pos, state);
    }

    /**
     * Placed, it is the newest controller: any placed before it keeps the strips it already lights. It takes the
     * settings its item carries, as {@link PanelItem} took them from another, and sounds a rising chime as the wave of
     * its light runs out along its runs (see the client's {@code RunLights}).
     */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
        ItemStack stack) {
        if (level.getBlockEntity(pos) instanceof PanelBlockEntity panel) {
            Map<String, String> carried = Mc.notes(stack);
            if (!level.isClientSide() && !carried.isEmpty()) {
                panel.copyFrom(carried);
            }
            panel.placedAt(level.getGameTime());
            PLACED_CHIME.play(level, pos);
        }
    }

    /**
     * It ticks on the server, where it lights its runs, and on a client, where what casts its runs' light follows it;
     * clients draw what the server sends them.
     */
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
        BlockEntityType<T> type) {
        return level.isClientSide() ? PanelBlock::clientTick : PanelBlock::tick;
    }

    private static <T extends BlockEntity> void tick(Level level, BlockPos pos, BlockState state, T entity) {
        if (entity instanceof PanelBlockEntity panel && level instanceof ServerLevel server) {
            panel.serverTick(server);
        }
    }

    private static <T extends BlockEntity> void clientTick(Level level, BlockPos pos, BlockState state, T entity) {
        if (entity instanceof PanelBlockEntity panel) {
            panel.clientTick();
        }
    }

    /**
     * A player's touch on it: the control under it, if any, changes its runs, with its sound, on the server; on a wide
     * panel's right half, a control of the page that half shows, changing its left half's runs. Whether it was touched
     * on its face, so the hand swings.
     */
    static boolean touched(Level level, BlockPos pos, BlockState state, BlockHitResult hit) {
        double[] at = PanelFace.of(state).touched(hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)),
            hit.getDirection());
        PanelBlockEntity panel = controllerOf(level, pos, state);
        if (at == null || panel == null) {
            return false;
        }
        boolean second = state.getValue(PART) == PanelPart.RIGHT;
        PanelControls.Control control = PanelControls.at(second ? panel.secondPage() : panel.page(),
            state.getValue(PART), at[0], at[1]);
        if (control == null || level.isClientSide()) {
            return true;
        }
        if (control.locked(panel.setting())) {
            PanelControls.lockedClick().play(level, pos);
            return true;
        }
        panel.touched(control, second);
        control.note().play(level, pos);
        panel.status().dud().ifPresent(dud -> dud.play(level, pos));
        return true;
    }

    /** A comparator reads it: what it gives (see {@link PanelBlockEntity#comparatorSignal}). */
    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** What a comparator reading the controller at a block gives, a wide panel's either half; nothing where none is. */
    static int comparatorSignal(Level level, BlockPos pos) {
        PanelBlockEntity panel = controllerAt(level, pos);
        return panel == null ? 0 : panel.comparatorSignal();
    }

    /** Gone from the world, not merely changed: it hands its strips back (see {@link PanelBlockEntity#gone}). */
    static void gone(Level level, BlockPos pos) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof PanelBlockEntity panel) {
            panel.gone(level);
        }
    }
}
