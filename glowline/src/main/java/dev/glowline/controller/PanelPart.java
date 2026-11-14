package dev.glowline.controller;

import java.util.List;
import net.minecraft.util.StringRepresentable;

/**
 * Which part of a panel a block is (docs/plan.md 4.3, decision 14): a panel a block wide (single), or the left or the
 * right half of a wide panel two blocks wide, left and right as a viewer facing its face sees them. The left half is
 * the controller and draws both halves; the right half only takes touches, handing them to it. Each part shows its
 * own pages: a single panel every page, a tab for each; a wide panel's left half always the colours, with no tabs, and
 * its right half the rest, a tab for each, so no tab is drawn twice side by side. A panel's block state keeps it by
 * these names, which saved worlds hold; a world saved before wide panels holds single ones.
 */
public enum PanelPart implements StringRepresentable {
    SINGLE("single", List.of(PanelControls.Page.values())),
    LEFT("left", List.of(PanelControls.Page.COLOURS)),
    RIGHT("right", List.of(PanelControls.Page.LIGHT, PanelControls.Page.REDSTONE));

    private final String name;
    private final List<PanelControls.Page> pages;

    PanelPart(String name, List<PanelControls.Page> pages) {
        this.name = name;
        this.pages = pages;
    }

    /** The pages this part's face can show, in the order of its tabs. */
    public List<PanelControls.Page> pages() {
        return pages;
    }

    /** Whether its face has tabs, and the lamp at their row's end: only where it can show more than one page. */
    public boolean tabbed() {
        return pages.size() > 1;
    }

    /** The page its face shows of the one kept: that page where it can show it, else its first. */
    public PanelControls.Page shown(PanelControls.Page kept) {
        return pages.contains(kept) ? kept : pages.get(0);
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
