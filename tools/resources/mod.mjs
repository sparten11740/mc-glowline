// What belongs to the mod as a whole rather than one feature: the name of its own creative menu tab (GlowlineTab), and
// the player's own settings (GlowlineSettingsScreen, GlowlineCommand): the screen's title, and how far the colored
// light a light renderer casts from a run reaches (LightReach), as its slider and /glowline reach say it.

/** The mod's own resources, for one format. */
export function modResources(out) {
  out.lang({
    [`itemGroup.${out.modId}`]: "Glowline",
    [`${out.modId}.settings`]: "Glowline Settings",
    [`${out.modId}.reach`]: "Colored light reach: %s blocks",
    [`${out.modId}.reach.default`]: "Colored light reach: %s blocks (default)",
    [`${out.modId}.reach.farthest`]: "Colored light reach: %s blocks, as far as their light",
  });
}
