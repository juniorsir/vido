plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.hilt.android)
}

android {
  namespace = "io.github.juniorsir.vido"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "io.github.juniorsir.vido"
    minSdk = 26
    targetSdk = 37
    versionCode = 2
    versionName = "1.1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    // Distribution channel flag: direct builds allow controlled pure-Python yt-dlp zipimport updates.
    // Set to false for strict store release channels where engine updates ship with signed app releases.
    buildConfigField("boolean", "ALLOW_RUNTIME_YTDLP_UPDATE", "true")
    buildConfigField("String", "YOUTUBEDL_ANDROID_VERSION", "\"0.18.1\"")
    buildConfigField("String", "DEFAULT_GITHUB_REPO", "\"juniorsir/vido\"")

    // 64-bit ARM phones + x86_64 emulators (drops legacy 32-bit ABIs to slash ~95 MB of APK/extracted bloat)
    ndk {
      abiFilters.addAll(listOf("arm64-v8a", "x86_64"))
    }
  }

  signingConfigs {
    val keystorePath = System.getenv("KEYSTORE_PATH")
    val storePasswordEnv = System.getenv("STORE_PASSWORD")
    val keyPasswordEnv = System.getenv("KEY_PASSWORD")
    val keyAliasEnv = System.getenv("KEY_ALIAS") ?: "upload"
    if (!keystorePath.isNullOrBlank() &&
      file(keystorePath).exists() &&
      !storePasswordEnv.isNullOrBlank() &&
      !keyPasswordEnv.isNullOrBlank()
    ) {
      create("release") {
        storeFile = file(keystorePath)
        storePassword = storePasswordEnv
        keyAlias = keyAliasEnv
        keyPassword = keyPasswordEnv
      }
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
    }
    debug {
      // Uses Android Gradle Plugin default debug keystore automatically
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  androidResources {
    noCompress += listOf("zlib")
    localeFilters.add("en")
  }

  packaging {
    jniLibs {
      useLegacyPackaging = true
      pickFirsts += listOf("lib/*/libc++_shared.so", "lib/*/libpython*.so")
    }
    resources {
      excludes += listOf(
        "META-INF/DEPENDENCIES",
        "META-INF/LICENSE*",
        "META-INF/NOTICE*",
        "META-INF/INDEX.LIST",
        "META-INF/{AL2.0,LGPL2.1}",
        "META-INF/*.SF",
        "META-INF/*.DSA",
        "META-INF/*.RSA"
      )
    }
  }

  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.systemProperty(
          "robolectric.dependency.repo.url",
          "https://maven-central.storage-download.googleapis.com/maven2/"
        )
        it.systemProperty("robolectric.dependency.repo.id", "google-maven-central")
      }
    }
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

configurations.configureEach {
  resolutionStrategy.force("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlin.get()}")
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material3.window.size)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.documentfile)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.lottie.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.okhttp)

  // In-app streaming preview player (no download required)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.exoplayer.hls)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.media3.common)

  // Hilt Dependency Injection (KSP)
  implementation(libs.hilt.android)
  implementation(libs.androidx.hilt.navigation.compose)
  ksp(libs.hilt.compiler)

  // Room Database Compiler (KSP)
  ksp(libs.androidx.room.compiler)

  // Verified Android-native yt-dlp, CPython 3.12, QuickJS, and FFmpeg/FFprobe runtimes
  implementation(libs.youtubedl.library)
  implementation(libs.youtubedl.ffmpeg)

  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
}
