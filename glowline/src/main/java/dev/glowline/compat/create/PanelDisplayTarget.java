package dev.glowline.compat.create;

import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.SingleLineDisplayTarget;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.rules.GaugeText;
import net.minecraft.network.chat.MutableComponent;

/**
 * An LED Panel as a Create Display Link's target (docs/plan.md 8): one line, as many characters wide as the strips it
 * lights, so a progress bar comes a character a strip; a bar of full and shaded blocks, or a percentage, sets how full
 * its gauge reads, which a panel set to gauge lights that share of its run by. What else a link sends is let be.
 */
final class PanelDisplayTarget extends SingleLineDisplayTarget {
    /** The most characters wide it says it is, however long its runs: as wide as Create's display boards go. */
    private static final int WIDEST = 64;

    @Override
    protected void acceptLine(MutableComponent line, DisplayLinkContext context) {
        if (context.getTargetBlockEntity() instanceof PanelBlockEntity panel) {
            GaugeText.share(line.getString()).ifPresent(panel::display);
        }
    }

    @Override
    protected int getWidth(DisplayLinkContext context) {
        return context.getTargetBlockEntity() instanceof PanelBlockEntity panel
            ? Math.max(1, Math.min(WIDEST, panel.stripsLit())) : 1;
    }
}
