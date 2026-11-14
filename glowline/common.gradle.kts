// What every node's build does alike: its identity, Java, licence files and tests, and its maven coordinates. The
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
// What every loader's build tells its GameTest run: the scenarios, the save fixtures frozen at releases, and where this
// node's GameTests record its own (docs/plan.md 10; tools/fixtures.mjs freezes them).
extra["gameTestProperties"] = mapOf(
    "glowline.scenarios" to scenarios,
    "glowline.fixtures" to parent!!.projectDir.resolve("src/test/resources/fixtures").path,
    "glowline.fixtureRecord" to layout.buildDirectory.dir("fixture").get().asFile.path,
)
val sourceSets = the<SourceSetContainer>()
sourceSets.matching { it.name == "gametest" }.all {
    val gametest = this
    sourceSets.named("test") {
        compileClasspath += gametest.output
        runtimeClasspath += gametest.output
    }
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    // The frozen table of strip paths, which StripPathTest checks against, and writes when it is missing.
    systemProperty("glowline.stripPaths", parent!!.projectDir.resolve("src/test/resources/strip_paths.json").path)
    systemProperty("glowline.scenarios", scenarios)
    // What tools/generate_resources.mjs writes, which StripShapesTest holds the strip's outline to.
    systemProperty("glowline.generated", parent!!.projectDir.resolve("src/generated").path)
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
