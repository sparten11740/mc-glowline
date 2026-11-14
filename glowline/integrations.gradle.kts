// The other mods Glowline works with (docs/plan.md 8), each optional. A node whose gradle.properties names a mod as
// `deps.<mod>=<Modrinth project>:<version>` compiles that mod's integration (src/main/java/dev/glowline/compat/<mod>)
// against the mod's jar from Modrinth's Maven, which never reaches Glowline's jar or its metadata's requirements. With
// `deps.<mod>.runs=true` as well, its development client and GameTests run with the mod, so the play tests and
// GameTests see the two together: only where the mod's jar starts on its own in development, as Create's does on
// NeoForge, which loads the libraries it carries inside it, and not on Fabric, whose development runs leave those out.
// A node naming none leaves the integration's sources out of its build, so nothing there names the mod's classes.
// Applied by every loader's build after it sets extra["integrationCompile"] and extra["integrationRuntime"], the
// configurations that remap a mod's jar to the development names where its loader needs it.
val integrations = listOf("create", "jade", "computercraft", "sable")

repositories {
    exclusiveContent {
        forRepository {
            maven("https://api.modrinth.com/maven") { name = "Modrinth" }
        }
        filter { includeGroup("maven.modrinth") }
    }
}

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
        add(compileConfiguration, "maven.modrinth:$jar") { isTransitive = false }
        if (findProperty("deps.$mod.runs")?.toString() == "true") {
            add(runtimeConfiguration, "maven.modrinth:$jar") { isTransitive = false }
        }
    }
}
