// What belongs to the mod as a whole rather than one feature: the name of its own creative menu tab (GlowlineTab).

/** The mod's own resources, for one format. */
export function modResources(out) {
  out.lang({ [`itemGroup.${out.modId}`]: "Glowline" });
}
