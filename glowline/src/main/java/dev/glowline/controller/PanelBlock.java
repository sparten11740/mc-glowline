package dev.glowline.controller;

import dev.glowline.mc.Mc;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A controller as a block, the same on every Minecraft version (docs/plan.md 4.3): a slim panel of dark glass in a
 * black casing, a block square, hung on a wall, a floor or a ceiling as a button is, and gone with what holds it; solid
 * where it is drawn. Touched on its face, the control there changes its runs (see {@link PanelControls}). Each
 * version's {@link LedPanelBlock} adds the overrides whose signatures are that version's own, handing the work here.
 */
public abstract class PanelBlock extends FaceAttachedHorizontalDirectionalBlock implements EntityBlock {
    /** The rising chime a panel placed sounds, as its light runs out along its runs: a beacon powering up, high. */
    private static final PanelControls.Note PLACED_CHIME = new PanelControls.Note(SoundEvents.BEACON_ACTIVATE, 1.6F);

    protected PanelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACE, AttachFace.WALL).setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, FACING);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.create(PanelFace.of(state).box());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LedPanelBlockEntity(pos, state);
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

    /** It ticks on the server only, where it lights its runs; clients draw what it sends them. */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
        BlockEntityType<T> type) {
        return level.isClientSide() ? null : PanelBlock::tick;
    }

    private static <T extends BlockEntity> void tick(Level level, BlockPos pos, BlockState state, T entity) {
        if (entity instanceof PanelBlockEntity panel && level instanceof ServerLevel server) {
            panel.serverTick(server);
        }
    }

    /**
     * A player's touch on it: the control under it, if any, changes its runs, with its sound, on the server. Whether it
     * was touched on its face, so the hand swings.
     */
    static boolean touched(Level level, BlockPos pos, BlockState state, BlockHitResult hit) {
        double[] at = PanelFace.of(state).touched(hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)),
            hit.getDirection());
        if (at == null || !(level.getBlockEntity(pos) instanceof PanelBlockEntity panel)) {
            return false;
        }
        PanelControls.Control control = PanelControls.at(panel.page(), at[0], at[1]);
        if (control == null || level.isClientSide()) {
            return true;
        }
        if (control.locked(panel.setting())) {
            PanelControls.lockedClick().play(level, pos);
            return true;
        }
        panel.touched(control);
        control.note().play(level, pos);
        panel.status().dud().ifPresent(dud -> dud.play(level, pos));
        return true;
    }

    /** A comparator reads it: what it gives (see {@link PanelBlockEntity#comparatorSignal}). */
    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** What a comparator reading the controller at a block gives; nothing where none is. */
    static int comparatorSignal(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PanelBlockEntity panel ? panel.comparatorSignal() : 0;
    }

    /** Gone from the world, not merely changed: it hands its strips back (see {@link PanelBlockEntity#gone}). */
    static void gone(Level level, BlockPos pos) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof PanelBlockEntity panel) {
            panel.gone(level);
        }
    }
}
