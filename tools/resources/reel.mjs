// The light reel's resources (docs/plan.md 6): its item, drawn as a wooden spool wound with a lit strip round a copper
// axle, its recipe and its name.
import { png } from "./encoding.mjs";
import { stripColours } from "../nodes.mjs";
import { CASING } from "./strip.mjs";

// The spool's wood, its dark rim and the copper of its axle, as their colours.
const RIM = [0x5a, 0x3b, 0x22, 255];
const WOOD = [0x8b, 0x5e, 0x34, 255];
const COPPER = [0xc1, 0x6f, 0x4a, 255];
const CLEAR = [0, 0, 0, 0];
// How far out from the spool's middle each part reaches, in pixels: the axle, the strip wound round it, the wood and
// the rim, which is the spool's edge.
const AXLE = 1.6;
const WOUND = 5.5;
const FLANGE = 6.5;
const EDGE = 7.5;
// The undyed strip's light, as the strip's colour table has it, which the wound strip shows.
const WARM_WHITE = stripColours()[0].rgb;

/** What the wound strip shows at a distance from the middle: turns of lit strip with the dark casing between them. */
function wound(distance) {
  if (Math.floor(distance) % 2 === 1) {
    return CASING;
  }
  return [...[0, 2, 4].map((at) => parseInt(WARM_WHITE.slice(at, at + 2), 16)), 255];
}

/** The item's texture: the spool seen face on, its rim, its wood, the strip wound round, and the axle at its middle. */
function itemTexture() {
  return png(16, 16, (x, y) => {
    const distance = Math.hypot(x - 7.5, y - 7.5);
    if (distance > EDGE) {
      return CLEAR;
    }
    if (distance > FLANGE) {
      return RIM;
    }
    if (distance > WOUND) {
      return WOOD;
    }
    return distance > AXLE ? wound(distance) : COPPER;
  });
}

// What a reel is made of: four sticks round a copper ingot, the spool and its axle, needing no trip to the Nether.
const REEL_PATTERN = [" S ", "SCS", " S "];
const REEL_KEY = { S: "minecraft:stick", C: "minecraft:copper_ingot" };

/** Writes the light reel's resources for a data format. */
export function reelResources(out) {
  out.item("light_reel", itemTexture());
  out.lang({ [`item.${out.modId}.light_reel`]: "Light Reel" });
  out.shaped("light_reel", REEL_PATTERN, REEL_KEY, `${out.modId}:light_reel`, 1);
}
