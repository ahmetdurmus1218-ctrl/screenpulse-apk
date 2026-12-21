plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.teknoweb.screenpulse"
    minSdk = 24
    targetSdk = 36
    // Play needs a higher versionCode on every upload: CI's run number always grows.
    versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 2
    versionName = "2.2"
    // Which commit this APK was built from (CI sets GITHUB_SHA), shown under the home
    // screen so it's clear whether the newest build is installed.
    buildConfigField("String", "BUILD_ID", "\"${(System.getenv("GITHUB_SHA") ?: "local").take(7)}\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    getByName("debug") {
      // BUG FIX: without this, each machine (and worse, each fresh CI runner with no
      // persisted ~/.android/debug.keystore) auto-generates its OWN random debug key.
      // Every rebuild from a clean CI runner was therefore signed with a different key
      // than the previous one — Android treats that as a different app, silently
      // replaces the old install on update, and any home-screen widget bound to the
      // old install instance is orphaned and renders blank/white. Pointing every debug
      // build at this one committed keystore keeps the signature identical across all
      // future builds, so updates install in place and existing widgets keep working.
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      // R8: shrinks and optimizes the code (Play's DEX rule from 2027-02-15). Its mapping file
      // goes inside the .aab, so Play reads crash traces without a separate upload.
      // Resource shrinking stays off: widgets and the notification look drawables up by name.
      isMinifyEnabled = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Always the real upload key (KEYSTORE_PATH / STORE_PASSWORD / KEY_PASSWORD): a release
      // build without it fails instead of falling back to the committed debug key, which
      // anyone can use to sign a fake "update".
      signingConfig = signingConfigs.getByName("release")
    }
    // The release code (R8) signed with the committed debug key and its own package id, so it
    // installs next to the Play app to check that R8 broke nothing. Not for Play.
    create("r8test") {
      initWith(getByName("release"))
      applicationIdSuffix = ".r8test"
      versionNameSuffix = "-r8test"
      signingConfig = signingConfigs.getByName("debug")
      matchingFallbacks += listOf("release")
    }
    debug {
      // Uses Android Studio's auto-generated debug keystore (~/.android/debug.keystore).
      // No custom debug signing config needed.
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
  testOptions { unitTests { isIncludeAndroidResources = true } }
}


// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation("androidx.core:core-splashscreen:1.0.1")
  implementation("androidx.work:work-runtime-ktx:2.9.1")
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  // implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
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
  // "ksp"(libs.moshi.kotlin.codegen)
}

// Full assertion messages in CI logs (dist/test_log.txt).
tasks.withType<Test>().configureEach {
  testLogging {
    events("failed")
    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
  }
}
