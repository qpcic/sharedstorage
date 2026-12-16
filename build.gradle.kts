import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin)
    alias(libs.plugins.fabric.loom)
}

val mcVersion = stonecutter.current.version
val mcLibs = versionCatalogs.named("libs" + mcVersion.replace(".", ""))
fun mcLib(name: String) = mcLibs.findLibrary(name).get()
fun mcVersionOf(name: String) = mcLibs.findVersion(name).get().toString()

base {
    archivesName = "SharedStorage-$mcVersion"
}

repositories {
    fun scopedMaven(url: String, vararg groups: String) = maven(url) { content { groups.forEach(::includeGroupAndSubgroups) } }

    scopedMaven("https://repo.hypixel.net/repository/Hypixel", "net.hypixel")
    scopedMaven("https://api.modrinth.com/maven", "maven.modrinth")
    scopedMaven(
        "https://maven.teamresourceful.com/repository/maven-public/",
        "earth.terrarium",
        "com.teamresourceful",
        "tech.thatgravyboat",
        "me.owdding",
    )
    scopedMaven("https://maven.nucleoid.xyz/", "eu.pb4")
    mavenCentral()
}

dependencies {
    minecraft(mcLib("minecraft"))

    implementation(libs.fabric.loader)
    implementation(mcLib("fabric-api"))
    implementation(libs.fabric.language.kotlin)
    runtimeOnly(libs.hypixel.modapi)

    // Bundled in the jar, so players only need Fabric API and Fabric Language Kotlin.
    fun bundled(dependency: Any, capability: String? = null) {
        listOf("implementation", "include").forEach { configuration ->
            val added = add(configuration, dependency)
            if (capability != null) {
                (added as ModuleDependency).capabilities { requireCapability("$capability-$mcVersion") }
            }
        }
    }
    bundled(libs.skyblockapi.get(), "tech.thatgravyboat:skyblock-api")
    bundled(libs.meowdding.lib.get(), "me.owdding.meowdding-lib:meowdding-lib")
    bundled(libs.rconfigkt.get())
    bundled(mcLib("resourceful-lib").get())
    bundled(mcLib("resourceful-config").get())
    bundled(mcLib("olympus").get())
    bundled(mcLib("placeholders").get())
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
    withSourcesJar()
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget = JvmTarget.JVM_25
        optIn.add("kotlin.time.ExperimentalTime")
        freeCompilerArgs.add("-Xcontext-sensitive-resolution")
    }
}

loom {
    runConfigs["client"].apply {
        generateRunConfig = true
        runDirectory = rootProject.file("run")
    }
}

fabricApi {
    configureTests {
        createSourceSet = true
        modId = "sharedstorage-test"
        enableGameTests = false
        enableClientGameTests = true
    }
}

tasks.processResources {
    val replacements = mapOf(
        "version" to version.toString(),
        "minecraft_range" to mcVersionOf("minecraft-range"),
        "fabric_api" to mcVersionOf("fabric-api"),
        "fabric_lang_kotlin" to libs.versions.fabric.language.kotlin.get(),
        "rlib" to mcVersionOf("resourceful-lib"),
        "rconfig" to mcVersionOf("resourceful-config"),
        "rconfigkt" to libs.versions.rconfigkt.get(),
        "olympus" to mcVersionOf("olympus"),
        "sbapi" to libs.versions.skyblockapi.get(),
        "mlib" to libs.versions.meowdding.lib.get(),
    )
    inputs.properties(replacements)
    filesMatching("fabric.mod.json") { expand(replacements) }
}

tasks.jar {
    from(rootProject.file("LICENSE"))
}

// Dev-only login helper pulled in by skyblock-api; not needed here.
configurations.all { exclude(group = "me.djtheredstoner") }
