plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  id("com.google.gms.google-services")
}

android {
  namespace = "com.example.stockfishchess"
  compileSdk {
    version = release(37)
  }
  ndkVersion = "29.0.14206865"

  defaultConfig {
    applicationId = "com.example.smartchess"
    minSdk = 24
    targetSdk = 37
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    ndk {
      abiFilters += listOf("arm64-v8a", "x86_64")
    }
  }

  externalNativeBuild {
    cmake {
      path = file("src/main/cpp/CMakeLists.txt")
      version = "3.31.6"
    }
  }

  buildTypes {
    release {
      isShrinkResources = true
      optimization {
        enable = true
      }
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
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)

  // Navigation
  implementation("androidx.navigation:navigation-compose:2.8.0")

  // DataStore
  implementation("androidx.datastore:datastore-preferences:1.3.0")

  // Chesslib
  implementation("com.github.bhlangonijr:chesslib:1.3.3")

  // Google Nearby Connections for offline 2-player local multiplayer
  implementation("com.google.android.gms:play-services-nearby:19.3.0")

  // Firebase (Anonymous Auth + Realtime Database) for zero-account online 2P multiplayer
  implementation(platform("com.google.firebase:firebase-bom:34.1.0"))
  implementation("com.google.firebase:firebase-auth")
  implementation("com.google.firebase:firebase-database")

  testImplementation(libs.junit)
  debugImplementation(libs.androidx.compose.ui.tooling)
}