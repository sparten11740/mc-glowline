package dev.glowline.strip;

/**
 * The corner strip as a block: an LED strip tucked into the edges of its block where two faces meet, such as a ceiling
 * and a wall, in a cove, laid with a strip's own item clicked near such an edge. It is this version's LED strip in all
 * but how it lies ({@link CornerKind}): the same colour and glow, drops and cues, lit by panels in runs of its own
 * kind. A block of its own, as the strip's block state could take no more properties (docs/plan.md, decision 17).
 */
public final class CornerStripBlock extends LedStripBlock {
    public CornerStripBlock(Properties properties) {
        super(properties);
    }

    /** Tucked into an edge where two faces meet. */
    @Override
    StripKind kind() {
        return CornerKind.INSTANCE;
    }
}
