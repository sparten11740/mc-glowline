// Create's tags (docs/plan.md 8), which Create reads where it is installed and nothing reads where it is not, so they
// need no code: each names the blocks of Glowline it covers.
/** Writes Create's tags for a data format. */
export function createResources(out) {
  const { modId, format } = out;
  // The schematicannon keeps the block entity data of these, so a strip printed keeps its colour.
  out.json("main", `data/create/${format.blockTags}/safe_nbt.json`, { values: [`${modId}:led_strip`] });
  // A contraption sets these down after every other block where it stops, so a strip finds what holds it there.
  out.json("main", `data/create/${format.blockTags}/brittle.json`, { values: [`${modId}:led_strip`] });
  // The wrench picks these up whole, sneaking, as it does Create's own blocks.
  out.json("main", `data/create/${format.blockTags}/wrench_pickup.json`,
    { values: [`${modId}:led_strip`, `${modId}:led_panel`] });
}
