import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.5.0"
    id("org.jetbrains.compose") version "1.13.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}

group = "com.djdesktop"

val baseLinuxVersion = "4.1.5"
val releaseBuildNumber = providers.gradleProperty("releaseBuildNumber").orNull
    ?.takeIf { it.matches(Regex("\\d+")) }
    ?: "0"
val linuxPackageVersion = "$baseLinuxVersion.$releaseBuildNumber"
version = linuxPackageVersion

val generatedLinuxVersionResources = layout.buildDirectory.dir("generated/linux-version-resources")

kotlin {
    jvmToolchain(21)
}

sourceSets.named("main") {
    resources.srcDir(generatedLinuxVersionResources)
}

tasks.register("generateLinuxVersionProperties") {
    val outputFile = generatedLinuxVersionResources.map { it.file("linux-version.properties") }
    outputs.file(outputFile)
    doLast {
        val file = outputFile.get().asFile
        file.parentFile.mkdirs()
        file.writeText("version=${project.version}\n", Charsets.UTF_8)
    }
}

tasks.named("processResources") {
    dependsOn("generateLinuxVersionProperties")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.json:json:20260814")
    implementation("com.googlecode.soundlibs:mp3spi:1.9.5.4")
    implementation("com.googlecode.soundlibs:vorbisspi:1.0.3.3")
    implementation("org.jflac:jflac-codec:1.5.2")
    testImplementation(kotlin("test"))
}

compose.desktop {
    application {
        mainClass = "com.djdesktop.linux.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Deb)
            packageName = "dj-desktop-android-port"
            packageVersion = project.version.toString()
            description = "Linux desktop port of the DJ Android music and DJ studio app"
            vendor = "DJ Desktop"
            modules(
                "java.desktop",
                "java.prefs",
                "java.logging",
                "java.xml",
                "java.management",
                "jdk.crypto.ec",
                "jdk.unsupported"
            )
            linux {
                appCategory = "AudioVideo;Audio;Player;"
                shortcut = true
            }
        }
    }
}

tasks.test {
    useJUnit()
}
