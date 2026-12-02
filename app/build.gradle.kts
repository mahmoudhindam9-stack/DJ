import java.net.HttpURLConnection
import java.net.URL

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
  alias(libs.plugins.secrets)
}

android {
  lint { abortOnError = false }
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.musicplayer.abcde"
    minSdk = 24
    targetSdk = 36
    versionCode = 67
    versionName = "4.0.0" // Auto-release trigger
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH")
      val ksFile = when {
        !keystorePath.isNullOrBlank() -> if (keystorePath.startsWith("/")) file(keystorePath) else file("${rootDir}/$keystorePath")
        file("${rootDir}/app/release-key.jks").exists() -> file("${rootDir}/app/release-key.jks")
        file("${rootDir}/my-upload-key.jks").exists() -> file("${rootDir}/my-upload-key.jks")
        file("${rootDir}/debug.keystore").exists() -> file("${rootDir}/debug.keystore")
        else -> null
      }

      if (ksFile != null && ksFile.exists() && ksFile.isFile) {
        storeFile = ksFile
      }
      val isDebugFallback = ksFile?.name == "debug.keystore"
      storePassword = System.getenv("STORE_PASSWORD").takeIf { !it.isNullOrBlank() } ?: if (isDebugFallback) "android" else "dummy_store_pass"
      keyAlias = System.getenv("KEY_ALIAS").takeIf { !it.isNullOrBlank() } ?: if (isDebugFallback) "androiddebugkey" else "production-release-key"
      keyPassword = System.getenv("KEY_PASSWORD").takeIf { !it.isNullOrBlank() } ?: if (isDebugFallback) "android" else "dummy_store_pass"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug { signingConfig = signingConfigs.getByName("debug") }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  buildFeatures { compose = true; buildConfig = true }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo { includeInApk = false; includeInBundle = true }
}

val verifyReleaseSigning = tasks.register("verifyReleaseSigning") {
  doFirst {
    val keystorePath = System.getenv("KEYSTORE_PATH")
    val ksFile = when {
      !keystorePath.isNullOrBlank() -> if (keystorePath.startsWith("/")) file(keystorePath) else file("${rootDir}/$keystorePath")
      file("${rootDir}/app/release-key.jks").exists() -> file("${rootDir}/app/release-key.jks")
      file("${rootDir}/my-upload-key.jks").exists() -> file("${rootDir}/my-upload-key.jks")
      else -> file("${rootDir}/debug.keystore")
    }
    if (!ksFile.exists() || !ksFile.isFile) {
      throw GradleException("RELEASE SIGNING CONFIGURATION IS INVALID: Missing keystore at ${ksFile.absolutePath}")
    }
  }
}

tasks.configureEach {
  if (name.startsWith("packageRelease") || name.startsWith("assembleRelease") || name.startsWith("bundleRelease")) dependsOn(verifyReleaseSigning)
}

secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.okhttp)
  implementation("androidx.work:work-runtime-ktx:2.12.0")
  // implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.1")
  implementation("androidx.media3:media3-exoplayer:1.4.1")
  implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
  implementation("androidx.media3:media3-exoplayer-dash:1.4.1")
  implementation("androidx.media3:media3-ui:1.4.1")
  implementation("androidx.media:media:1.7.0")
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
}
