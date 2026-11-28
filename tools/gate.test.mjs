// node --test tools/*.test.mjs
// The push gate reading what a push sends, and booting the jars for what changes how they load, not for the rest.

import assert from "node:assert/strict";
import { test } from "node:test";
import { needsBoot, pushedCommits } from "./gate.mjs";

const NONE = "0".repeat(40);
const ONE = "1".repeat(40);
const TWO = "2".repeat(40);

test("a push's commits, each with what the remote had, a new ref's with nothing, a deletion's left out", () => {
  const lines = `refs/heads/main ${ONE} refs/heads/main ${TWO}\nrefs/tags/v1 ${TWO} refs/tags/v1 ${NONE}\n`
    + `(delete) ${NONE} refs/heads/old ${ONE}\n`;
  assert.deepEqual(pushedCommits(lines), [
    { ref: "refs/heads/main", local: ONE, remote: TWO },
    { ref: "refs/tags/v1", local: TWO, remote: null },
  ]);
});

test("the jars boot for a build script, a node's versions, a metadata template or a loader's half", () => {
  for (const file of ["settings.gradle.kts", "glowline/build.neoforge.gradle.kts", "gradle/wrapper/gradle-wrapper.jar",
    "glowline/versions/1.20.1-forge/gradle.properties", "glowline/src/main/templates/META-INF/neoforge.mods.toml",
    "glowline/src/main/java/dev/glowline/platform/fabric/FabricEntrypoint.java"]) {
    assert.ok(needsBoot([file], []), file);
  }
});

test("the jars boot for a changed line registering something", () => {
  const strips = "glowline/src/main/java/dev/glowline/strip/Strips.java";
  assert.ok(needsBoot([strips], [strips]));
});

test("the jars do not boot for a rule, a test, a tool or the docs", () => {
  const files = ["glowline/src/main/java/dev/glowline/strip/rules/Laid.java", "tools/playtest.mjs", "docs/plan.md",
    "glowline/src/test/java/dev/glowline/BoundariesTest.java"];
  assert.equal(needsBoot(files, []), false);
});
