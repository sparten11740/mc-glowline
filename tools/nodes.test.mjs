import assert from "node:assert/strict";
import { test } from "node:test";
import { nodeProperties, supportedReleases } from "./nodes.mjs";

test("the 26.1.2 jars use the matching runtime for every advertised game version", () => {
  for (const [loader, key, runtimes] of [
    ["fabric", "fabric_api_version", ["0.145.1+26.1", "0.145.4+26.1.1", "0.155.3+26.1.2"]],
    ["neoforge", "neo_version", ["26.1.0.19-beta", "26.1.1.15-beta", "26.1.2.124"]],
  ]) {
    const build = nodeProperties(`26.1.2-${loader}`);
    const releases = supportedReleases(build);
    assert.deepEqual(releases.map((release) => release.minecraft_version), ["26.1", "26.1.1", "26.1.2"]);
    assert.deepEqual(releases.map((release) => release[key]), runtimes);
    assert.equal(build.minecraft_version, "26.1.2");
    assert.equal(build.luminel_min_version, "1.2.5");
  }
});

test("unrelated version properties leave a single-release jar unchanged", () => {
  const build = nodeProperties("1.20.1-forge");
  assert.deepEqual(supportedReleases(build), [build]);
});
