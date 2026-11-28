// node --test tools/*.test.mjs
// The git hooks refusing commits with a planted mistake, in a repository of their own made for each test: holding
// copies of the hooks, the lint, the commit message checker and their tests, as the commit stages them, not as the
// working tree has them.

import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { cpSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import { afterEach, beforeEach, test } from "node:test";
import { fileURLToPath } from "node:url";
import { vcsVersion } from "./lint.mjs";

const ROOT = join(dirname(fileURLToPath(import.meta.url)), "..");
const CHECKED_IN = vcsVersion(readFileSync(join(ROOT, "settings.gradle.kts"), "utf8"));
/** What the hooks need to run, from this repository. */
const COPIED = [".githooks", "tools/lint.mjs", "tools/lint.test.mjs", "tools/commit-msg.mjs",
  "tools/commit-msg.test.mjs", "tools/lint/fixtures", "settings.gradle.kts", "glowline/stonecutter.gradle.kts",
  `glowline/versions/${CHECKED_IN}/gradle.properties`];
/**
 * The environment with none of the variables git sets for a hook, so a test run by one never reaches its index, nor
 * the one node's test runner sets for what it runs, which would have the hooks' own run of the tests report to it.
 */
const ENV = {
  ...Object.fromEntries(Object.entries(process.env).filter(([name]) => !/^(GIT_|NODE_TEST_CONTEXT$)/.test(name))),
  GIT_AUTHOR_NAME: "Hooks test", GIT_AUTHOR_EMAIL: "hooks@test.invalid",
  GIT_COMMITTER_NAME: "Hooks test", GIT_COMMITTER_EMAIL: "hooks@test.invalid",
};
const PLANTED = "glowline/src/main/java/dev/glowline/Planted.java";
const CLEAN = "/** A strip's count. */\nfinal class Planted {\n    private int count;\n}\n";
const NESTED = "/** Three deep. */\nfinal class Planted {\n    /** Each. */\n    void each(int[] all) {\n"
  + "        for (int one : all) {\n            if (one > 0) {\n                while (one > 1) {\n"
  + "                    one--;\n                }\n            }\n        }\n    }\n}\n";

let repo;

/** Runs git in the test's repository; its exit code and everything it and the hooks printed. */
function git(...args) {
  const run = spawnSync("git", ["-c", "commit.gpgsign=false", ...args], { cwd: repo, env: ENV, encoding: "utf8" });
  return { status: run.status, output: run.stdout + run.stderr };
}

function write(path, text) {
  mkdirSync(dirname(join(repo, path)), { recursive: true });
  writeFileSync(join(repo, path), text);
}

beforeEach(() => {
  repo = mkdtempSync(join(tmpdir(), "glowline-hooks-"));
  COPIED.forEach((path) => cpSync(join(ROOT, path), join(repo, path), { recursive: true }));
  git("init", "--quiet");
  git("config", "core.hooksPath", ".githooks");
  git("add", ".");
  assert.equal(git("commit", "--quiet", "-m", "chore: the hooks and what they run").status, 0);
});

afterEach(() => {
  rmSync(repo, { recursive: true, force: true });
});

test("a clean file passes", () => {
  write(PLANTED, CLEAN);
  git("add", PLANTED);
  assert.equal(git("commit", "-m", "feat(strip): a strip counts").status, 0);
});

test("a staged loop three deep is refused, naming the rule and the line", () => {
  write(PLANTED, NESTED);
  git("add", PLANTED);
  const commit = git("commit", "-m", "feat(strip): a strip counts");
  assert.notEqual(commit.status, 0);
  assert.match(commit.output, /Planted\.java:7 nesting/);
});

test("the staged file is linted, not the working tree's", () => {
  write(PLANTED, NESTED);
  git("add", PLANTED);
  write(PLANTED, CLEAN);
  assert.notEqual(git("commit", "-m", "feat(strip): a strip counts").status, 0);
  git("add", PLANTED);
  write(PLANTED, NESTED);
  assert.equal(git("commit", "-m", "feat(strip): a strip counts").status, 0);
});

test("a fixture that no longer plants its mistake fails the lint's own tests, which a change to the tools runs", () => {
  write("tools/lint/fixtures/Wide.java", "/** Narrow. */\nfinal class Wide {\n}\n");
  git("add", ".");
  const commit = git("commit", "-m", "test(tools): a narrower fixture");
  assert.notEqual(commit.status, 0);
  assert.match(commit.output, /a line one column past 120/);
});

test("a message without its type is refused", () => {
  write(PLANTED, CLEAN);
  git("add", PLANTED);
  const commit = git("commit", "-m", "a strip counts");
  assert.notEqual(commit.status, 0);
  assert.match(commit.output, /commit-msg: the subject is not/);
});
