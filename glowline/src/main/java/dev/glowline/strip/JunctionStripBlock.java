package dev.glowline.strip;

/**
 * The junction as a block: a T, or a cross where four strips meet, flat on one face, which a strip becomes when a strip
 * laid by hand meets its side. It is this version's LED strip in all but how it lies ({@link JunctionKind}): the same
 * colour and glow, drops and cues, lit by panels in the runs it joins. A block of its own, as the strip's block state
 * could take no more properties (docs/plan.md, decision 19).
 */
public final class JunctionStripBlock extends LedStripBlock {
    public JunctionStripBlock(Properties properties) {
        super(properties);
    }

    /** A T or a cross, flat on one face. */
    @Override
    StripKind kind() {
        return JunctionKind.INSTANCE;
    }
}
