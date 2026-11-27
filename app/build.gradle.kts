plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.spectraq.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.spectraq.app"
        minSdk = 28
        targetSdk = 36
        versionCode = providers.gradleProperty("versionCode").orNull?.toIntOrNull() ?: 1
        versionName = providers.gradleProperty("versionName").orNull ?: "1.0"
        buildConfigField("boolean", "DRIVE_MODE", "false")
        buildConfigField("String", "SERVER_URL", "\"${(project.findProperty("spectraq.serverUrl") as String?) ?: ""}\"")
        buildConfigField("String", "SHOP_PIN", "\"${(project.findProperty("spectraq.shopPin") as String?) ?: "000000"}\"")
        buildConfigField("String", "DEMO_PIN", "\"${(project.findProperty("spectraq.demoPin") as String?) ?: "000000"}\"")
        // Fresh screens v1 (Start, Live, Drives, Report; FS-1): Drive build first, normal builds unchanged.
        buildConfigField("boolean", "FRESH_SCREENS", "false")
    }

    // CI signs every build with one stable key (GitHub secrets) so phones update in place.
    // Locally, without SPECTRAQ_KEYSTORE_FILE, Android's default debug key is used as before.
    val ciKeystore = System.getenv("SPECTRAQ_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (ciKeystore != null) {
            create("stable") {
                storeFile = ciKeystore
                storePassword = System.getenv("SPECTRAQ_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SPECTRAQ_KEY_ALIAS")
                keyPassword = System.getenv("SPECTRAQ_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (ciKeystore != null) signingConfig = signingConfigs.getByName("stable")
            buildConfigField("boolean", "DRIVE_MODE", "false")
        }
        release {
            if (ciKeystore != null) signingConfig = signingConfigs.getByName("stable")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("boolean", "DRIVE_MODE", "false")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
      compose = true
      aidl = false
      buildConfig = true
      shaders = false
    }

    packaging {
      resources {
        excludes += "/META-INF/{AL2.0,LGPL2.1}"
      }
    }

    sourceSets {
        getByName("main") {
            // Knowledge pack folder: not part of this repo, so the folder is missing here.
            assets.srcDir("../../contracts")
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation("org.json:json:20240303")

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
}
