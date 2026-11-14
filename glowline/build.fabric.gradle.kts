// Builds one Fabric node of the Stonecutter tree (versions/<minecraft>-fabric); see stonecutter.gradle.kts.
plugins {
    `java-library`
    `maven-publish`
    // Applies Fabric Loom: the remapping variant up to 1.21.x, the plain one for the unobfuscated 26.x releases.
    id("dev.kikugie.loom-back-compat")
}

// Each property is read from the gradle.properties that declares it: this build's own (Minecraft and loader versions),
// the tree's (the mod's id, name and version) or the repository's (the licence). Gradle 10 drops looking them up
// through parent projects implicitly.
fun prop(name: String) = property(name).toString()
fun treeProp(name: String) = parent!!.property(name).toString()
fun repoProp(name: String) = rootProject.property(name).toString()

val modId = treeProp("mod_id")
val minecraft = prop("minecraft_version")
val treeDir = parent!!.projectDir

apply(from = treeDir.resolve("common.gradle.kts"))

// Every jar lands in the root build/libs.
loomx.modJar {
    destinationDirectory = rootProject.layout.buildDirectory.dir("libs")
}

// The other loaders' halves of the mod (their entry points, event wiring and GameTest glue), left out of this build.
val otherLoaders = arrayOf("dev/glowline/platform/neoforge/**", "dev/glowline/platform/forge/**",
    "dev/glowline/platform/forgelike/**")
sourceSets.main {
    java.exclude(*otherLoaders)
    // What tools/generate_resources.mjs writes for this node's data format.
    resources.srcDir(treeDir.resolve("src/generated/${prop("data_format")}"))
}
// The classes that override Minecraft's for this node's range of versions: one tree per range.
apply(from = treeDir.resolve("version-sources.gradle.kts"))

// The GameTests (src/gametest), in a source set of their own that never reaches the jar, loaded in development as a
// mod of their own, glowline-gametest: ./gradlew runGameTest runs them headless on Fabric API's GameTest server, and
// check runs that.
fabricApi {
    configureTests {
        createSourceSet = true
        modId = "$modId-gametest"
        enableClientGameTests = false
    }
}

repositories {
    maven("https://maven.parchmentmc.org") {
        content { includeGroup("org.parchmentmc.data") }
    }
    mavenCentral()
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraft")
    // Releases from 26.1 on ship with Mojang's names; older ones are mapped to them, with Parchment's parameter names.
    if (!project.loomx.isUnobfuscated) {
        mappings(loom.layered {
            officialMojangMappings()
            val parchment = "${prop("parchment_minecraft_version")}:${prop("parchment_mappings_version")}"
            parchment("org.parchmentmc.data:parchment-$parchment@zip")
        })
    }
    modImplementation("net.fabricmc:fabric-loader:${prop("fabric_loader_version")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${prop("fabric_api_version")}")
    // @Nullable, which NeoForge and Forge bring along and Fabric does not.
    compileOnly("com.google.code.findbugs:jsr305:3.0.2")
    testCompileOnly("com.google.code.findbugs:jsr305:3.0.2")
}

// Blockpilot in the client run, for tools/playtest.mjs, when asked for with -Pglowline.blockpilot=<version>.
extra["blockpilotConfiguration"] = if (loomx.isUnobfuscated) "localRuntime" else "modLocalRuntime"
apply(from = treeDir.resolve("blockpilot.gradle.kts"))

loom {
    runs {
        named("client") {
            runDirectory = layout.projectDirectory.dir("run")
        }
        named("server") {
            runDirectory = layout.projectDirectory.dir("run-server")
        }
    }
}

val generateModMetadata = tasks.register<ProcessResources>("generateModMetadata") {
    val properties = mapOf(
        "mod_id" to modId,
        "mod_name" to treeProp("mod_name"),
        "mod_version" to treeProp("mod_version"),
        "mod_license" to repoProp("mod_license"),
        "fabric_loader_min_version" to prop("fabric_loader_min_version"),
        "fabric_api_version" to prop("fabric_api_version").substringBefore('+'),
        "minecraft_version_range" to prop("minecraft_version_range"),
        "java_version" to prop("java_version"),
    )
    inputs.properties(properties)
    expand(properties)
    from(treeDir.resolve("src/main/templates")) {
        include("fabric.mod.json")
    }
    into(layout.buildDirectory.dir("generated/sources/modMetadata"))
}

sourceSets.main {
    resources.srcDir(generateModMetadata)
}

// The GameTest mod's fabric.mod.json.
val generateGameTestMetadata = tasks.register<ProcessResources>("generateGameTestMetadata") {
    val properties = mapOf(
        "mod_id" to modId,
        "mod_name" to treeProp("mod_name"),
        "mod_version" to treeProp("mod_version"),
        "mod_license" to repoProp("mod_license"),
    )
    inputs.properties(properties)
    expand(properties)
    from(treeDir.resolve("src/gametest/templates")) {
        include("fabric.mod.json")
    }
    into(layout.buildDirectory.dir("generated/sources/gameTestMetadata"))
}

loom.runs.named("gameTest") {
    @Suppress("UNCHECKED_CAST")
    (extra["gameTestProperties"] as Map<String, String>).forEach(::property)
}

sourceSets.named("gametest") {
    java.exclude(*otherLoaders)
    resources.srcDir(generateGameTestMetadata)
    resources.srcDir(treeDir.resolve("src/gametest/generated/${prop("data_format")}"))
}
