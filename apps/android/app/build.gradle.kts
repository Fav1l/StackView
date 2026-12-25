plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

android {
  namespace = "app.stackview.reader"
  compileSdk = 36

  defaultConfig {
    applicationId = "app.stackview.reader"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "0.1.0-M0"
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }
  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
  lint {
    // Lint errors abort the build. Deprecation / API-level misuse is promoted to an
    // error on purpose: the AI failure mode is silently shipping removed or
    // API-36-incompatible APIs, not a stylistic warning.
    abortOnError = true
    warningsAsErrors = false
    error += setOf("Deprecation", "NewApi", "RestrictedApi")
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
    implementation("io.coil-kt:coil-compose:2.6.0")

  debugImplementation(libs.androidx.compose.ui.tooling)
  testImplementation(libs.junit)
}
