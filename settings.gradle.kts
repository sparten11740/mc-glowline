pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie" }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("dev.kikugie.stonecutter") version "0.9.8"
}

rootProject.name = "glowline-monorepo"

// Glowline's git hooks (.githooks): each commit linted as staged and its message checked, each push gated by the local
// checks (tools/gate.mjs). Any build in a clone turns them on.
if (settingsDir.resolve(".git").exists()) {
    val hooks = providers.exec {
        workingDir = settingsDir
        commandLine("git", "config", "--get", "core.hooksPath")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim()
    if (hooks != ".githooks") {
        providers.exec {
            workingDir = settingsDir
            commandLine("git", "config", "core.hooksPath", ".githooks")
        }.result.get()
    }
}

// The mod is built once per Minecraft version and loader from the one source tree: each node is named
// <minecraft>-<loader> and built by that loader's script. See glowline/stonecutter.gradle.kts and docs/plan.md 2.1.
stonecutter {
    create("glowline") {
        fun target(minecraft: String, vararg loaders: String) = loaders.forEach { loader ->
            version("$minecraft-$loader", minecraft).buildscript = "build.$loader.gradle.kts"
        }

        // 1.20.1's Forge jar also runs on NeoForge 47.1.
        target("1.20.1", "forge", "fabric")
        target("1.21.1", "neoforge", "fabric")
        target("1.21.11", "neoforge", "fabric")
        target("26.1.2", "neoforge", "fabric")
        target("26.2", "neoforge", "fabric")
        target("26.3", "neoforge", "fabric")
        target("26.4", "neoforge", "fabric")
        target("26.4.1", "fabric")

        vcsVersion = "1.21.1-neoforge"
    }
}
