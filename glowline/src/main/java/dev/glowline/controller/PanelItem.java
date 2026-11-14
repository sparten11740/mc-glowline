package dev.glowline.controller;

import dev.glowline.mc.Mc;
import dev.glowline.strip.StripLights;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The LED Panel's item (docs/plan.md 4.1, decision 13). Placed, it is a panel, with the settings it carries. Used
 * sneaking on a placed panel, either half of a wide one, it takes that panel's settings, so the next placed is a copy,
 * and remembers it; used sneaking on a strip, it links that strip's run to the panel it remembers, or hands it back, so
 * a panel hidden away can light a whole facade, up to 8 runs within 32 blocks. It glints while it carries settings;
 * each use chimes, a higher note for taking and linking, a lower one for handing back, and a refusal thunks with a
 * puff of smoke.
 */
public final class PanelItem extends BlockItem {
    /** The keys an item keeps the panel it remembers under: where it is, and the level it is in. */
    private static final String PANEL = "panel";
    private static final String LEVEL = "level";
    /** The chime of a use: how loud, and its pitch for taking or linking and for handing back. */
    private static final float CHIME_VOLUME = 1;
    private static final float HIGH = 1.6f;
    private static final float LOW = 0.8f;
    /** The thunk of a refusal: how loud, its pitch, and its puff of smoke. */
    private static final float THUNK_VOLUME = 0.8f;
    private static final float THUNK_PITCH = 0.6f;
    private static final int PUFF_WISPS = 6;
    private static final double PUFF_SCATTER = 0.15;

    public PanelItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        PanelBlockEntity panel = state.getBlock() instanceof PanelBlock ? PanelBlock.controllerOf(level, pos, state)
            : null;
        if (!context.isSecondaryUseActive() || panel == null && !StripLights.isStrip(level, pos)) {
            return super.useOn(context);
        }
        if (level instanceof ServerLevel server && panel != null) {
            remember(context.getItemInHand(), server, panel);
        } else if (level instanceof ServerLevel server) {
            link(context.getItemInHand(), server, pos);
        }
        return InteractionResult.SUCCESS;
    }

    /** It glints while it carries a panel's settings. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return !Mc.notes(stack).isEmpty() || super.isFoil(stack);
    }

    /** Takes a panel's settings, and remembers it, with a high chime. */
    private static void remember(ItemStack stack, ServerLevel level, PanelBlockEntity panel) {
        Map<String, String> notes = panel.copied();
        BlockPos at = panel.getBlockPos();
        notes.put(PANEL, at.getX() + "," + at.getY() + "," + at.getZ());
        notes.put(LEVEL, level.dimension().toString());
        Mc.note(stack, notes);
        chime(level, at, HIGH);
    }

    /** Links the run of a strip to the panel it remembers, or hands it back, as the panel has it; or refuses. */
    private static void link(ItemStack stack, ServerLevel level, BlockPos strip) {
        PanelBlockEntity panel = remembered(stack, level);
        PanelBlockEntity.Linked linked = panel == null ? PanelBlockEntity.Linked.TOO_FAR : panel.link(strip);
        switch (linked) {
            case LINKED -> chime(level, strip, HIGH);
            case UNLINKED -> chime(level, strip, LOW);
            default -> refuse(level, strip);
        }
    }

    /** The panel an item remembers, in the level given and loaded, or nothing. */
    private static PanelBlockEntity remembered(ItemStack stack, ServerLevel level) {
        Map<String, String> notes = Mc.notes(stack);
        String[] at = notes.getOrDefault(PANEL, "").split(",");
        if (at.length != 3 || !level.dimension().toString().equals(notes.get(LEVEL))) {
            return null;
        }
        try {
            BlockPos pos = new BlockPos(Integer.parseInt(at[0]), Integer.parseInt(at[1]), Integer.parseInt(at[2]));
            return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof PanelBlockEntity panel ? panel : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void chime(ServerLevel level, BlockPos at, float pitch) {
        play(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, CHIME_VOLUME, pitch);
    }

    private static void refuse(ServerLevel level, BlockPos at) {
        play(level, at, SoundEvents.WOOD_HIT, THUNK_VOLUME, THUNK_PITCH);
        level.sendParticles(ParticleTypes.SMOKE, at.getX() + 0.5, at.getY() + 0.3, at.getZ() + 0.5, PUFF_WISPS,
            PUFF_SCATTER, PUFF_SCATTER, PUFF_SCATTER, 0);
    }

    private static void play(ServerLevel level, BlockPos at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at, sound, SoundSource.BLOCKS, volume, pitch);
    }
}
