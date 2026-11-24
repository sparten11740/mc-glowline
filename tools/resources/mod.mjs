// What belongs to the mod as a whole rather than one feature: the name of its own creative menu tab (GlowlineTab), and
// the player's own settings (GlowlineSettingsScreen, GlowlineCommand): the screen's title, and how far the coloured
// light a light renderer casts from a run reaches (LightReach), as its slider and /glowline reach say it.

/** The mod's own resources, for one format. */
export function modResources(out) {
  out.lang({
    [`itemGroup.${out.modId}`]: "Glowline",
    [`${out.modId}.settings`]: "Glowline Settings",
    [`${out.modId}.reach`]: "Coloured light reach: %s blocks",
    [`${out.modId}.reach.default`]: "Coloured light reach: %s blocks (default)",
    [`${out.modId}.reach.farthest`]: "Coloured light reach: %s blocks, as far as their light",
  });
}
