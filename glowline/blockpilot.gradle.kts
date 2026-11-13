// Blockpilot in development runs, for the smoke and play tests (tools/playtest.mjs): ./gradlew runClient
// -Pglowline.blockpilot=<version> puts Blockpilot's release jar for this node, from its GitHub releases, on the
// client's runtime classpath only, never in Glowline's jar or its metadata. Blockpilot releases jars for some nodes
// only (1.21.1 and 26.x on NeoForge and Fabric), each marked `blockpilot=true` in its gradle.properties; the others
// leave it out. Applied by the NeoForge and Fabric builds, after they set extra["blockpilotConfiguration"].
val blockpilotVersion = providers.gradleProperty("glowline.blockpilot").orNull
    ?.takeIf { findProperty("blockpilot")?.toString() == "true" }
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
    val coordinates = "dev.blockpilot:blockpilot:$blockpilotVersion:$minecraft-$loader@jar"
    // Fabric remaps a mod to the development names, local to the runs, up to 1.21.x; NeoForge, and Fabric from 26.1,
    // run it as it is.
    val configuration = extra["blockpilotConfiguration"].toString()
    if (configuration == "runtimeClasspath") {
        val blockpilotJar = configurations.create("blockpilotJar") { isTransitive = false }
        dependencies { blockpilotJar(coordinates) }
        configurations.named("runtimeClasspath") { extendsFrom(blockpilotJar) }
    } else {
        dependencies { add(configuration, coordinates) }
    }
}
