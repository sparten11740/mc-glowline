// The other mods Glowline works with (docs/plan.md 8), each optional. A node whose gradle.properties names a mod as
// `deps.<mod>=<Modrinth project>:<version>` compiles that mod's integration (src/main/java/dev/glowline/compat/<mod>)
// against the mod's jar from Modrinth's Maven, which never reaches Glowline's jar or its metadata's requirements; a mod
// published elsewhere is named whole, `deps.<mod>=<group>:<artifact>:<version>`, from the repository the tree's
// gradle.properties names for its group, `maven.<group>=<url>`, which tools/boot.mjs reads too. With
// `deps.<mod>.runs=true` as well, its development client and GameTests run with the mod, so the play tests and
// GameTests see the two together: only where the mod's jar starts on its own in development, as Create's does on
// NeoForge, which loads the libraries it carries inside it, and not on Fabric, whose development runs leave those out.
// A node naming none leaves the integration's sources out of its build, so nothing there names the mod's classes.
// Applied by every loader's build after it sets extra["integrationCompile"] and extra["integrationRuntime"], the
// configurations that remap a mod's jar to the development names where its loader needs it.
val integrations = listOf("create", "jade", "computercraft", "sable", "rebornenergy", "modmenu")
// The repositories of mods not on Modrinth, by the group of their coordinates, as the tree's gradle.properties names
// them.
val mavens = parent!!.properties.filterKeys { it.startsWith("maven.") }
    .map { (key, url) -> key.removePrefix("maven.") to url.toString() }

repositories {
    exclusiveContent {
        forRepository {
            maven("https://api.modrinth.com/maven") { name = "Modrinth" }
        }
        filter { includeGroup("maven.modrinth") }
    }
    for ((group, url) in mavens) {
        exclusiveContent {
            forRepository {
                maven(url) { name = "Maven of $group" }
            }
            filter { includeGroup(group) }
        }
    }
}

/** A mod's jar as Gradle names it: a Modrinth project and version, or a whole Maven coordinate as it stands. */
fun modJar(named: String) = if (named.count { it == ':' } == 2) named else "maven.modrinth:$named"

val sourceSets = the<SourceSetContainer>()
val compileConfiguration = extra["integrationCompile"].toString()
val runtimeConfiguration = extra["integrationRuntime"].toString()
for (mod in integrations) {
    val jar = findProperty("deps.$mod")?.toString()?.takeIf { it.isNotBlank() }
    if (jar == null) {
        sourceSets.named("main") { java.exclude("dev/glowline/compat/$mod/**") }
        continue
    }
    dependencies {
        add(compileConfiguration, modJar(jar)) { isTransitive = false }
        if (findProperty("deps.$mod.runs")?.toString() == "true") {
            add(runtimeConfiguration, modJar(jar)) { isTransitive = false }
        }
    }
}

// Luminel, whose coloured light a panel's runs cast (docs/plan.md 4.6, decision 15), has one API jar for every node it
// serves, dev.luminel:luminel-api, in no public repository yet: a node whose gradle.properties says `luminel=true`
// compiles compat/luminel against it from the local Maven repository, where
// `./gradlew :luminel-api:publishToMavenLocal` in Luminel's repository puts it. Without it there, as on CI, the
// integration is left out, and that node's panels keep their halo beside Luminel too. Its unit tests run against
// Luminel's test kit, dev.luminel:luminel-api-testkit, where `./gradlew :luminel-api-testkit:publishToMavenLocal` has
// put it beside the API, and are left out without it. -Pglowline.requireLuminel refuses a build missing either
// instead, for one meant to have the integration and its tests.
val luminelVersion = parent!!.property("luminel_api_version").toString()
val luminelApi = "dev.luminel:luminel-api:$luminelVersion"
val luminelTestKit = "dev.luminel:luminel-api-testkit:$luminelVersion"
val mavenLocalRepository = System.getProperty("maven.repo.local") ?: "${System.getProperty("user.home")}/.m2/repository"
val luminelApiHere = file("$mavenLocalRepository/dev/luminel/luminel-api/$luminelVersion").isDirectory
val luminelTestKitHere = file("$mavenLocalRepository/dev/luminel/luminel-api-testkit/$luminelVersion").isDirectory
val luminelNode = findProperty("luminel")?.toString() == "true"
val luminelRequired = luminelNode && providers.gradleProperty("glowline.requireLuminel").isPresent
if (luminelRequired && !luminelApiHere) {
    throw GradleException("$luminelApi is not in the local Maven repository, $mavenLocalRepository: run ./gradlew " +
        ":luminel-api:publishToMavenLocal in Luminel's repository, or build without -Pglowline.requireLuminel")
}
if (luminelRequired && !luminelTestKitHere) {
    throw GradleException("$luminelTestKit is not in the local Maven repository, $mavenLocalRepository: run " +
        "./gradlew :luminel-api-testkit:publishToMavenLocal in Luminel's repository, or build without " +
        "-Pglowline.requireLuminel")
}
if (luminelNode && luminelApiHere) {
    repositories {
        mavenLocal {
            content { includeGroup("dev.luminel") }
        }
    }
    dependencies { add("compileOnly", luminelApi) }
} else {
    sourceSets.named("main") { java.exclude("dev/glowline/compat/luminel/**") }
}
if (luminelNode && luminelApiHere && luminelTestKitHere) {
    dependencies { add("testImplementation", luminelTestKit) }
} else {
    sourceSets.named("test") { java.exclude("dev/glowline/compat/luminel/**") }
}

// Other mods to run beside Glowline in a node's development runs for a while: Embeddium and Oculus for a look under
// shaders, say, or Luminel's jar for the node, built locally, for its integration's play test.
// -Pglowline.runMods=<Modrinth project>:<version>, a whole Maven coordinate from `mavens` or <a jar's whole path>,...
// (tools/playtest.mjs --mods) names them; nothing names them otherwise, so they never reach a build. Taken this way, a
// mod is remapped where the loader's development runs need it, as on 1.20.1 Forge and Fabric up to 1.21.11, a local
// jar served from its own folder as a module, since legacyforge's remapping takes modules, not files. On NeoForge a mod
// that carries itself inside its own jar, as Sodium does, does not start from here: its jar goes in the node's run/mods
// instead. Only the node whose task the run names takes them (:glowline:<node>:runClient): every node is set up on
// every run, and a jar made for another loader or version would fail another node's setup, as 1.20.1 Fabric remaps the
// mods its runs take as it is set up.
val runModsHere = gradle.startParameter.taskNames.any { it.startsWith("${project.path}:") }
val runMods = findProperty("glowline.runMods")?.toString().orEmpty().split(",").map { it.trim() }
    .filter { it.isNotEmpty() && runModsHere }
val localMods = runMods.filter { it.endsWith(".jar") }.map { file(it) }
if (localMods.isNotEmpty()) {
    repositories {
        exclusiveContent {
            forRepository {
                flatDir {
                    name = "Local mods"
                    dirs(localMods.map { it.parentFile })
                }
            }
            filter { includeGroup("glowline.local") }
        }
    }
}
// A local jar's version: the first 16 hex digits of the SHA-256 of what it holds. Loom keeps a mod's remap by its name
// and version, so a jar built again under the same file name, versioned alike, ran the first one's remap: old code
// under the new build's name, on 1.20.1 and Fabric up to 1.21.11 (26 Nov 2026).
fun heldVersion(jar: File) = java.security.MessageDigest.getInstance("SHA-256").digest(jar.readBytes())
    .joinToString("") { "%02x".format(it) }.take(16)
for (mod in runMods) {
    val jar = file(mod)
    val notation = if (mod.endsWith(".jar")) "glowline.local:${jar.nameWithoutExtension}:${heldVersion(jar)}"
        else modJar(mod)
    dependencies { add(runtimeConfiguration, notation) { isTransitive = false } }
}
