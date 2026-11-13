// Blockpilot in development runs, for the smoke and play tests (tools/playtest.mjs): ./gradlew runClient
// -Pglowline.blockpilot=<version> puts Blockpilot's release jar for this node, from its GitHub releases, on the
// client's runtime classpath only, never in Glowline's jar or its metadata. Blockpilot releases jars for some nodes
// only (1.21.1 and 26.x on NeoForge and Fabric), each marked `blockpilot=true` in its gradle.properties; the others
// leave it out. -Pglowline.blockpilotJar=<path> takes a Blockpilot jar built locally instead, to try one not yet
// released, on the one node its name ends with (blockpilot-<version>+<node>.jar). Applied by every loader's build,
// after it sets extra["blockpilotConfiguration"].
val localJar = providers.gradleProperty("glowline.blockpilotJar").orNull?.let { file(it) }
    ?.takeIf { it.nameWithoutExtension.endsWith("+$name") }
val blockpilotVersion = providers.gradleProperty("glowline.blockpilot").orNull
    ?.takeIf { localJar == null && findProperty("blockpilot")?.toString() == "true" }
val minecraft = property("minecraft_version").toString()
val loader = name.substringAfterLast('-')

if (blockpilotVersion != null) {
    repositories {
        exclusiveContent {
            forRepository {
                ivy {
                    name = "Blockpilot releases"
                    url = uri("https://github.com/sparten11740/mc-blockpilot/releases/download")
                    patternLayout { artifact("v[revision]/[module]-[revision]+[classifier].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup("dev.blockpilot") }
        }
    }
}

// A local jar is served from its own folder as a module, since legacyforge's remapping takes modules, not files.
if (localJar != null) {
    repositories {
        exclusiveContent {
            forRepository {
                flatDir {
                    name = "Local Blockpilot"
                    dirs(localJar.parentFile)
                }
            }
            filter { includeGroup("dev.blockpilot.local") }
        }
    }
}

val blockpilot = localJar?.let { "dev.blockpilot.local:${it.nameWithoutExtension}:local" }
    ?: blockpilotVersion?.let { "dev.blockpilot:blockpilot:$it:$minecraft-$loader@jar" }
if (blockpilot != null) {
    // Fabric remaps a mod to the development names, local to the runs, up to 1.21.x, and Forge 1.20.1 from its SRG
    // names; NeoForge, and Fabric from 26.1, run it as it is.
    val configuration = extra["blockpilotConfiguration"].toString()
    if (configuration == "runtimeClasspath") {
        val blockpilotJar = configurations.create("blockpilotJar") { isTransitive = false }
        dependencies { blockpilotJar(blockpilot) }
        configurations.named("runtimeClasspath") { extendsFrom(blockpilotJar) }
    } else {
        dependencies { add(configuration, blockpilot) }
    }
}
