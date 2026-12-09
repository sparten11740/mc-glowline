// node --test tools/*.test.mjs
// An item's inventory icon is refused unless 32 px square with every pixel solid or clear (tools/resources/icons.mjs),
// as the generator reads each: planted here, an icon with one pixel half see-through, and one drawn at 16 px.

import assert from "node:assert/strict";
import { test } from "node:test";
import { png } from "./resources/encoding.mjs";
import { faults } from "./resources/icons.mjs";

/** An icon of a size, solid red but for its pixels clear and one pixel at 5,7 so see-through, as drawn. */
function drawn(size, alphaAt57) {
  return png(size, size, (x, y) => [255, 0, 0, x === 5 && y === 7 ? alphaAt57 : (x + y) % 3 === 0 ? 0 : 255]);
}

test("an icon of solid and clear pixels at 32 px passes", () => {
  assert.deepEqual(faults(drawn(32, 255)), []);
});

test("an icon with one pixel half see-through, and one drawn at 16 px", () => {
  assert.deepEqual(faults(drawn(32, 128)), ["5,7"]);
  assert.deepEqual(faults(drawn(16, 0)), ["16x16"]);
});
