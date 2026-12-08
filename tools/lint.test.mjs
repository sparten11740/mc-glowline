// node --test tools/*.test.mjs
// Each of lint.mjs's rules caught on a planted mistake in tools/lint/fixtures, at its line, and quiet on the near
// misses beside it, each fixture linted as if at the path given.

import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { copyFileSync, existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { lintText, vcsVersion } from "./lint.mjs";

const FIXTURES = new URL("./lint/fixtures/", import.meta.url);
const LINT = fileURLToPath(new URL("./lint.mjs", import.meta.url));
const CHECKED_IN = "1.21.1-neoforge";

/** The rules that fire on a fixture, linted as if at a path, each with its line, in order. */
function findings(fixture, path = fixture) {
  const text = readFileSync(new URL(fixture, FIXTURES), "utf8");
  return lintText(path, text, CHECKED_IN).map(({ rule, line }) => `${rule}@${line}`).sort();
}

test("a line one column past 120, not one at it", () => {
  assert.deepEqual(findings("Wide.java"), ["width@3"]);
});

test("a tab, which indents off the grid too", () => {
  assert.deepEqual(findings("Tabbed.java"), ["indent@3", "tabs@3"]);
});

test("an indent off the grid of four, not javadoc's stars, Stonecutter's escaped ends nor a text block's", () => {
  assert.deepEqual(findings("Indented.java"), ["indent@5"]);
});

test("a type without a doc comment, nested ones too, not one documented above its annotation", () => {
  assert.deepEqual(findings("Undocumented.java"), ["javadoc@1", "javadoc@7"]);
});

test("loops and ifs three deep, not two deep with else-ifs, a do's while, a lambda in a condition, a switch or a try",
  () => {
    assert.deepEqual(findings("Nested.java"), ["nesting@7"]);
  });

test("a lambda of two statements in a call, not one assigned, of one statement or a loop, or of an expression", () => {
  assert.deepEqual(findings("LambdaInCall.java"), ["lambda-in-call@5"]);
});

test("an enum saved and loaded by its place, not places used otherwise nor written in a string", () => {
  assert.deepEqual(findings("SavedByPlace.java"), ["save-by-name@5", "save-by-name@6"]);
});

test("a British spelling in a comment and a name, not the British names Glowline keeps nor the save fixtures", () => {
  assert.deepEqual(findings("British.java"), ["spelling@3", "spelling@7"]);
  assert.deepEqual(findings("British.java", "glowline/src/test/resources/fixtures/0.1.0-alpha.6/strips.json"), []);
});

test("Stonecutter's active node switched away from the one the sources are checked in for, not left on it", () => {
  const stonecutter = "glowline/stonecutter.gradle.kts";
  assert.deepEqual(findings("stonecutter-switched.gradle.kts", stonecutter), ["active-node@1"]);
  assert.deepEqual(findings("stonecutter-kept.gradle.kts", stonecutter), []);
});

test("every file named is linted, the first as well as the rest, with no root given", () => {
  const root = mkdtempSync(join(tmpdir(), "glowline-lint-"));
  try {
    writeFileSync(join(root, "settings.gradle.kts"), `vcsVersion = "${CHECKED_IN}"\n`);
    copyFileSync(new URL("Wide.java", FIXTURES), join(root, "Wide.java"));
    writeFileSync(join(root, "Clean.java"), "/** Clean. */\nfinal class Clean {\n}\n");
    for (const named of [["Wide.java", "Clean.java"], ["Clean.java", "Wide.java"]]) {
      const run = spawnSync("node", [LINT, ...named], { cwd: root, encoding: "utf8" });
      assert.equal(run.status, 1, named.join(" "));
      assert.match(run.stdout, /^Wide\.java:3 width/m, named.join(" "));
    }
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test("the node the sources are checked in for, read from settings.gradle.kts, is one of the nodes", () => {
  const node = vcsVersion(readFileSync(new URL("../settings.gradle.kts", import.meta.url), "utf8"));
  assert.ok(existsSync(new URL(`../glowline/versions/${node}/gradle.properties`, import.meta.url)), node);
});
