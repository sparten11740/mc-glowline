// Builds one NeoForge node of the Stonecutter tree (versions/<minecraft>-neoforge); see stonecutter.gradle.kts.
plugins {
    `java-library`
    `maven-publish`
    id("net.neoforged.moddev")
}

// Each property is read from the gradle.properties that declares it: this build's own (Minecraft and loader versions),
// the tree's (the mod's id, name and version) or the repository's (the licence). Gradle 10 drops looking them up
// through parent projects implicitly.
fun prop(name: String) = property(name).toString()
fun treeProp(name: String) = parent!!.property(name).toString()
fun repoProp(name: String) = rootProject.property(name).toString()

val modId = treeProp("mod_id")
val treeDir = parent!!.projectDir

apply(from = treeDir.resolve("common.gradle.kts"))

// Every jar lands in the root build/libs.
tasks.jar {
    destinationDirectory = rootProject.layout.buildDirectory.dir("libs")
}

// The other loaders' halves of the mod (their entry points, event wiring and GameTest glue), left out of this build.
val otherLoaders = arrayOf("dev/glowline/platform/fabric/**", "dev/glowline/platform/forge/**")
sourceSets.main {
    java.exclude(*otherLoaders)
    // What tools/generate_resources.mjs writes for this node's data format.
    resources.srcDir(treeDir.resolve("src/generated/${prop("data_format")}"))
}
// The classes that override Minecraft's for this node's range of versions: one tree per range.
apply(from = treeDir.resolve("version-sources.gradle.kts"))

// The GameTests (src/gametest), in a source set of their own that never reaches the jar and is loaded as part of the
// mod in development: ./gradlew runGameTestServer runs them headless, and check runs that.
val gametest = sourceSets.create("gametest") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
    java.exclude(*otherLoaders)
    resources.srcDir(treeDir.resolve("src/gametest/generated/${prop("data_format")}"))
}

repositories {
    mavenCentral()
}

// Blockpilot in the client run, for tools/playtest.mjs, when asked for with -Pglowline.blockpilot=<version>.
extra["blockpilotConfiguration"] = "runtimeClasspath"
apply(from = treeDir.resolve("blockpilot.gradle.kts"))

neoForge {
    version = prop("neo_version")

    // Parameter names for the obfuscated releases up to 1.21.x; from 26.1 on the game ships with its own.
    if (hasProperty("parchment_mappings_version")) {
        parchment {
            minecraftVersion = prop("parchment_minecraft_version")
            mappingsVersion = prop("parchment_mappings_version")
        }
    }

    runs {
        register("client") {
            client()
        }
        register("server") {
            server()
        }
        register("gameTestServer") {
            type = "gameTestServer"
            sourceSet = gametest
            systemProperty("neoforge.enabledGameTestNamespaces", modId)
            @Suppress("UNCHECKED_CAST")
            (extra["gameTestProperties"] as Map<String, String>).forEach(::systemProperty)
        }
    }

    mods {
        register(modId) {
            sourceSet(sourceSets.main.get())
            sourceSet(gametest)
        }
    }
}
neoForge.addModdingDependenciesTo(gametest)
// The unit tests read Minecraft's directions and positions, without starting the game.
neoForge.addModdingDependenciesTo(sourceSets.test.get())
tasks.named("check") {
    dependsOn("runGameTestServer")
}

val generateModMetadata = tasks.register<ProcessResources>("generateModMetadata") {
    val properties = mapOf(
        "mod_id" to modId,
        "mod_name" to treeProp("mod_name"),
        "mod_version" to treeProp("mod_version"),
        "mod_license" to repoProp("mod_license"),
        "loader_version_range" to prop("loader_version_range"),
        "neo_version" to prop("neo_version"),
        "minecraft_version_range" to prop("minecraft_version_range"),
    )
    inputs.properties(properties)
    expand(properties)
    from(treeDir.resolve("src/main/templates")) {
        include("META-INF/neoforge.mods.toml")
    }
    into(layout.buildDirectory.dir("generated/sources/modMetadata"))
}

sourceSets.main {
    resources.srcDir(generateModMetadata)
}
neoForge.ideSyncTask(generateModMetadata)
