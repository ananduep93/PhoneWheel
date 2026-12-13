plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

android {
  namespace = "com.anandu.phonewheel"
  compileSdk {
    version = release(37) { minorApiLevel = 1 }
  }

  defaultConfig {
    applicationId = "com.anandu.phonewheel"
    minSdk = 26
    targetSdk = 37
    // Release builds get these from the release tag (v1.2.3 -> name 1.2.3, code 10203), set by
    // .github/workflows/build.yml, so the in-app updater can tell which version is newer.
    // Other builds (pushes, Android Studio) are "dev" builds with code 1.
    val releaseCode = System.getenv("APP_VERSION_CODE")?.toIntOrNull()
    versionCode = releaseCode ?: 1
    versionName = System.getenv("APP_VERSION_NAME")?.takeIf { releaseCode != null } ?: "1.0-dev"
    // Only builds made from a release check for updates on their own when the app opens.
    buildConfigField("boolean", "FROM_RELEASE", (releaseCode != null).toString())
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      // Signed with the debug key so the APK installs on your own phone without extra setup.
      signingConfig = signingConfigs.getByName("debug")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
}

kotlin {
  jvmToolchain(21)
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.material3)
  implementation(libs.kotlinx.coroutines.android)
}
