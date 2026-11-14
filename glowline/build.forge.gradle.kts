// Builds the Forge node of the Stonecutter tree (versions/1.20.1-forge), with ModDevGradle's legacyforge plugin; see
// stonecutter.gradle.kts. Its jar also runs on NeoForge 47.1 (docs/plan.md 2.1).
plugins {
    `java-library`
    `maven-publish`
    id("net.neoforged.moddev.legacyforge")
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

// Forge 1.20.1 runs on SRG names: the jar the game loads is the reobfuscated one, which lands in the root build/libs
// beside every other node's; the Mojang-named jar it is made from stays in this node's build/devlibs.
// The plugin adds the reobfuscating task only once Forge is set below, so it is configured when it appears.
tasks.matching { it.name == "reobfJar" }.configureEach {
    (this as Jar).destinationDirectory = rootProject.layout.buildDirectory.dir("libs")
}

// The other loaders' halves of the mod (their entry points, event wiring and GameTest glue), left out of this build.
val otherLoaders = arrayOf("dev/glowline/platform/fabric/**", "dev/glowline/platform/neoforge/**")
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

// Blockpilot in the client run, for tools/playtest.mjs, when asked for: remapped from its SRG names to the development
// names, as legacyforge's mod configurations do.
extra["blockpilotConfiguration"] = "modRuntimeOnly"
apply(from = treeDir.resolve("blockpilot.gradle.kts"))

legacyForge {
    version = "$minecraft-${prop("forge_version")}"

    parchment {
        minecraftVersion = prop("parchment_minecraft_version")
        mappingsVersion = prop("parchment_mappings_version")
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
            systemProperty("forge.enabledGameTestNamespaces", modId)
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
legacyForge.addModdingDependenciesTo(gametest)
// The unit tests read Minecraft's directions and positions, without starting the game.
legacyForge.addModdingDependenciesTo(sourceSets.test.get())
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
        "forge_version_range" to prop("forge_version_range"),
        "minecraft_version_range" to prop("minecraft_version_range"),
    )
    inputs.properties(properties)
    expand(properties)
    from(treeDir.resolve("src/main/templates")) {
        include("META-INF/mods.toml")
    }
    into(layout.buildDirectory.dir("generated/sources/modMetadata"))
}

sourceSets.main {
    resources.srcDir(generateModMetadata)
}
legacyForge.ideSyncTask(generateModMetadata)
