// What every node's build does alike: its identity, Java, license files and tests, and its maven coordinates. The
// loader's own build script applies this and keeps what only that loader needs.
val modId = parent!!.property("mod_id").toString()
val modVersion = parent!!.property("mod_version").toString()
val minecraft = property("minecraft_version").toString()
val loader = name.substringAfterLast('-')

version = "$modVersion+$minecraft-$loader"
group = parent!!.property("mod_group_id").toString()

the<BasePluginExtension>().archivesName = modId

the<JavaPluginExtension>().toolchain.languageVersion =
    JavaLanguageVersion.of(property("java_version").toString().toInt())

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

// Both licenses, named so they can't clash with another jar's.
tasks.named<Jar>("jar") {
    from(rootProject.files("LICENSE-APACHE", "LICENSE-MIT")) { rename { "${it}_$modId" } }
}

dependencies {
    "testImplementation"(platform("org.junit:junit-bom:5.11.4"))
    "testImplementation"("org.junit.jupiter:junit-jupiter")
    "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
}

// The scenarios of src/test/resources/scenarios, which the unit tests and the GameTests both play (docs/plan.md 9),
// through the reader in the gametest source set, which every loader's build makes.
val scenarios = parent!!.projectDir.resolve("src/test/resources/scenarios").path
// What every loader's build tells its GameTest run: the scenarios, the save fixtures frozen at releases, where this
// node's GameTests record its own (docs/plan.md 10; tools/fixtures.mjs freezes them), and where they leave word that
// every test played.
val played = layout.buildDirectory.file("gametest/played").get().asFile
extra["gameTestProperties"] = mapOf(
    "glowline.scenarios" to scenarios,
    "glowline.fixtures" to parent!!.projectDir.resolve("src/test/resources/fixtures").path,
    "glowline.fixtureRecord" to layout.buildDirectory.dir("fixture").get().asFile.path,
    "glowline.played" to played.path,
)
// A GameTest run fails unless its tests left word that they played: a game that never started, or stopped as its mods
// loaded, ends its run without playing a test, and some loaders call that a success.
tasks.matching { it.name == "runGameTestServer" || it.name == "runGameTest" }.configureEach {
    doFirst { played.delete() }
    doLast {
        if (!played.exists()) {
            throw GradleException("The GameTests never played: the game did not start, or stopped as mods loaded")
        }
    }
}
// The halves of dev/glowline/platform each loader's build takes: its own, and forgelike/ for NeoForge and Forge alike.
// The other loaders' halves (their entry points, event wiring and GameTest glue) are left out of the node's build.
val platformHalves = mapOf(
    "fabric" to setOf("fabric"),
    "neoforge" to setOf("neoforge", "forgelike"),
    "forge" to setOf("forge", "forgelike"),
)
val otherLoaders = (platformHalves.values.flatten().toSet() - platformHalves.getValue(loader))
    .map { "dev/glowline/platform/$it/**" }
val treeDir = parent!!.projectDir
// What tools/generate_resources.mjs writes for this node's data format, for the mod and for its GameTests.
val dataFormat = property("data_format").toString()
val sourceSets = the<SourceSetContainer>()
sourceSets.named("main") {
    java.exclude(otherLoaders)
    resources.srcDir(treeDir.resolve("src/generated/$dataFormat"))
}
// The GameTests, whichever way the loader's build makes their source set; the unit tests read its scenario reader.
sourceSets.matching { it.name == "gametest" }.all {
    val gametest = this
    java.exclude(otherLoaders)
    resources.srcDir(treeDir.resolve("src/gametest/generated/$dataFormat"))
    sourceSets.named("test") {
        compileClasspath += gametest.output
        runtimeClasspath += gametest.output
    }
}
// The classes that override Minecraft's for this node's range of versions: one tree per range.
apply(from = treeDir.resolve("version-sources.gradle.kts"))

repositories {
    mavenCentral()
}

// The oldest Luminel the metadata accepts (docs/plan.md decision 15): the node's own where it names one, as
// Luminel came to its Minecraft later, else the version Glowline is built against.
val luminelMinVersion = (findProperty("luminel_min_version") ?: parent!!.property("luminel_api_version")).toString()
// The mod's own properties, which every loader's metadata template takes beside its loader's own.
extra["modMetadata"] = mapOf(
    "mod_id" to modId,
    "mod_name" to parent!!.property("mod_name").toString(),
    "mod_version" to modVersion,
    "mod_license" to rootProject.property("mod_license").toString(),
    "luminel_min_version" to luminelMinVersion,
)

tasks.named<Test>("test") {
    useJUnitPlatform()
    // The frozen tables of strip paths, corner strip paths and junction shapes, which StripPathTest, CornerPathTest
    // and JunctionTest check against, and write when they are missing.
    systemProperty("glowline.stripPaths", parent!!.projectDir.resolve("src/test/resources/strip_paths.json").path)
    systemProperty("glowline.cornerPaths", parent!!.projectDir.resolve("src/test/resources/corner_paths.json").path)
    systemProperty("glowline.junctionShapes",
        parent!!.projectDir.resolve("src/test/resources/junction_shapes.json").path)
    systemProperty("glowline.scenarios", scenarios)
    // The Minecraft version the tests run on, which McTest holds that version's answers to.
    systemProperty("glowline.minecraft", minecraft)
    // What tools/generate_resources.mjs writes, which StripShapesTest holds the strip's outline to.
    systemProperty("glowline.generated", parent!!.projectDir.resolve("src/generated").path)
    // The sources as checked in, which the tests about the code itself read (RenameRulesTest, BoundariesTest): inputs
    // of the task too, so that changing them runs those tests again rather than taking a result from the build cache.
    systemProperty("glowline.project", treeDir.path)
    inputs.files(
        fileTree(treeDir.resolve("src")) { include("**/*.java") },
        treeDir.resolve("stonecutter.gradle.kts"),
        rootProject.file("settings.gradle.kts"),
    ).withPropertyName("sources").withPathSensitivity(PathSensitivity.RELATIVE)
}

// mavenLocal() coordinates for other mods' dev environments: dev.glowline:glowline-<loader>:<version>+<minecraft>.
pluginManager.withPlugin("maven-publish") {
    configure<PublishingExtension> {
        publications {
            register<MavenPublication>("mod") {
                artifactId = "$modId-$loader"
                version = "$modVersion+$minecraft"
                from(components["java"])
            }
        }
    }
}
