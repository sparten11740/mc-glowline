#!/usr/bin/env node
// Freezes a release's save fixtures (docs/plan.md 10). Every GameTest run records its node's strips as that build saves
// them into glowline/versions/<node>/build/fixture/ (SaveFixtures); this copies each node's recording to
// glowline/src/test/resources/fixtures/<mod_version>/<node>/, where every later build's GameTests load it on the same
// node and on every newer Minecraft version's. A version's fixtures are frozen once: a version already there is
// refused, so a fixture is never recorded over.
//
//   node tools/fixtures.mjs
//
// Run it on a release's commit straight after `./gradlew build`, so every node's recording is that commit's.
import { cpSync, existsSync, readdirSync } from "node:fs";
import { join, relative } from "node:path";
import { nodes, ROOT, TREE, treeProperties } from "./nodes.mjs";

// The files a recording holds: the structure, and what each strip in it is.
const FILES = ["strips.nbt", "strips.json"];

const version = treeProperties().mod_version;
const frozen = join(TREE, "src", "test", "resources", "fixtures", version);
if (existsSync(frozen)) {
  console.error(`${relative(ROOT, frozen)} is frozen already: a version's fixtures are recorded once`);
  process.exit(1);
}
const missing = nodes().filter((node) => !FILES.every((file) => existsSync(join(recordingOf(node), file))));
if (missing.length > 0) {
  console.error(`No recording for ${missing.join(", ")}: run ./gradlew build first`);
  process.exit(1);
}
for (const node of nodes()) {
  cpSync(recordingOf(node), join(frozen, node), { recursive: true });
}
console.log(`Froze ${nodes().length} nodes' fixtures in ${relative(ROOT, frozen)}: ${readdirSync(frozen).join(", ")}`);

/** Where a node's GameTests record its fixture. */
function recordingOf(node) {
  return join(TREE, "versions", node, "build", "fixture");
}
