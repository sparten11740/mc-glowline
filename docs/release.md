# Releasing

What a release takes, in order (docs/plan.md 10 and 12). Nothing is released until Jan says so: the list of
milestones is done first, then he gives the word.

## Before

1. **The version.** Set `mod_version` in `glowline/gradle.properties`: `0.N.0` for milestone N, `1.0.0` once M4 is
   done, `-alpha.N` for a build handed out to try before it, each in its own `chore(release)` commit. Every node takes
   the one version; jars are `glowline-<version>+<minecraft>-<loader>.jar`.
2. **Docs.** `README.md` says what players find; `docs/plan.md` is up to date, its decisions confirmed or overturned by
   Jan. `CHANGELOG.md` has a section headed `## <version> (YYYY-MM-DD)`, the date put in place of `unreleased`: up to
   the next level-two heading it is the release's notes, on CurseForge and GitHub alike.
3. **Save fixtures**, for a release (not an alpha or beta): `node tools/fixtures.mjs`, straight after `./gradlew build`,
   freezes every node's save fixture into `glowline/src/test/resources/fixtures/<mod_version>/`, so later versions are
   checked to load its saves; commit them with the version.
4. **CI.** Start the build workflow on the commit to release (`gh workflow run build.yml --ref main`) and see it green:
   the generated resources, every node's build and GameTests, the jar audit, and every jar booted on a server.

## Release

Once only, under **Settings → Environments → release** in GitHub: `CURSEFORGE_TOKEN` as a secret and
`CURSEFORGE_PROJECT_ID` as a variable.

5. Tag the commit `v<mod_version>` and push the tag. `.github/workflows/release.yml`, the flow Blockpilot and Luminel
   release by, checks the tag matches the version, that `CHANGELOG.md` has its section and, for a release, that the
   fixtures are frozen; builds and tests every node and audits the jars; uploads every node's jar to CurseForge, one
   row each; and, once every upload has gone through, makes the GitHub release with them.

   | Version contains | CurseForge | GitHub |
   |---|---|---|
   | `-alpha` | no upload | prerelease |
   | `-beta` | beta | prerelease |
   | neither | release | release |

   The mods Glowline works with are optional dependencies on the rows of the nodes that have them. Luminel is the
   exception (docs/plan.md decision 15): a required one on every row whose node says `luminel=true` in its
   `gradle.properties`, as every node's does. The 26.1.2 jars also cover 26.1 and 26.1.1. Their
   versioned Fabric API and NeoForge properties drive both the extra server boots and the upload labels.
   To publish these two shared jars on Modrinth as well, set the release environment variable
   `MODRINTH_PROJECT_ID` and secret `MODRINTH_TOKEN`. Other jars stay on CurseForge and GitHub.
6. If an upload fails, fix the cause and choose **Re-run failed jobs** on that run, never all jobs: uploads that went
   through stay, and running one again would upload its jar twice.

## After

7. Copy the jars where players get them, and try one in a world of its own: strips laid, a panel touched, a run lit.
8. The next build handed out takes the next `-alpha.N`.
