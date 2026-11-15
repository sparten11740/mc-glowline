# Releasing

What a release takes, in order (docs/plan.md 10 and 12). Nothing is released until Jan says so: the list of
milestones is done first, then he gives the word.

## Before

1. **The version.** Set `mod_version` in `glowline/gradle.properties`: `0.N.0` for milestone N, `1.0.0` once M4 is
   done, `-alpha.N` for a build handed out to try before it, each in its own `chore(release)` commit. Every node takes
   the one version; jars are `glowline-<version>+<minecraft>-<loader>.jar`.
2. **Docs.** `README.md` says what players find; `docs/plan.md` is up to date, its decisions confirmed or overturned by
   Jan; `docs/checks.md` has been redone where what it looks at changed: shaders (Sodium and Iris, Embeddium and
   Oculus) and Jade.
3. **Locally, on the commit to release, pushed.**
   - `./gradlew build` (every node, its unit tests and GameTests), `node tools/audit.mjs`, `node tools/boot.mjs`.
   - `node tools/generate_resources.mjs` leaves `git status` clean.
   - For a release (not an alpha or beta): `node tools/fixtures.mjs`, straight after `./gradlew build`, freezes every
     node's save fixture into `glowline/src/test/resources/fixtures/<mod_version>/`, so later versions are checked to
     load its saves; commit and push the fixtures now, as the commit to release, before playing it.
   - Last, `node tools/playtest.mjs --nodes all --status` with no dev client running: every check on every Blockpilot
     node, which posts a `playtest/<node>` commit status each on the commit played, which must be the one tagged; the
     release workflow refuses without all of them green.
4. **CI.** The build workflow runs only by hand, as its minutes cost money: at Jan's word, start it on the commit
   (`gh workflow run build.yml --ref main`) and see it green. The release workflow runs it again on the tag.

## Release

5. Tag the commit `v<mod_version>` and push the tag. `.github/workflows/release.yml` checks the tag matches the
   version, builds and checks everything again, refuses unless every node's play-test status is green, and makes the
   GitHub release, a prerelease for an alpha or beta, its notes the `feat` and `fix` subjects since the last tag.
6. CurseForge uploads join at the first public alpha (one row per jar, the integrations as optional dependencies);
   Modrinth later. Luminel is the exception (docs/plan.md decision 15): a required dependency on every row whose node
   says `luminel=true` in its `gradle.properties`, so every row but 1.20.1's. CI builds without the Luminel
   integration, as `dev.luminel:luminel-api` is only in the local Maven repository of a machine that built Luminel, so
   until the API is published where CI can reach it, a release's jars cast no real light even beside Luminel: publish
   it first, or the required dependency asks players for a mod those jars do not use. A local build meant to have the
   integration takes `-Pglowline.requireLuminel`, which fails without the API.

## After

7. Copy the jars where players get them, and try one in a world of its own: strips laid, a panel touched, a run lit.
8. The next build handed out takes the next `-alpha.N`.
