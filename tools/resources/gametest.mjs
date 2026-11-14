// The GameTests' resources: the empty site each test stands in, glowline:empty, which never reaches the jar.
import { nbtCompound, nbtFile, nbtInt, nbtList } from "./encoding.mjs";

// The empty site, in blocks across, up and along: room for the save fixture, a strip of every path each walled in
// stone (SaveFixtures), and for a floor, a wall three blocks high with a strip over its top and a ceiling above.
const SITE_SIZE = [26, 6, 26];

/** Writes the site for a data format, at the data version that format's structures are saved at. */
export function gameTestResources(out) {
  const site = nbtFile(nbtCompound({
    DataVersion: nbtInt(out.format.dataVersion),
    size: nbtList(SITE_SIZE.map(nbtInt)),
    palette: nbtList([]),
    blocks: nbtList([]),
    entities: nbtList([]),
  }));
  out.write("gametest", `data/${out.modId}/${out.format.structures}/empty.nbt`, site);
}
