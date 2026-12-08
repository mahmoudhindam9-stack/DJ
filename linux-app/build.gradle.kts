import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.5.0"
    id("org.jetbrains.compose") version "1.13.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}

group = "com.djdesktop"
version = "4.1.1"

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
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
