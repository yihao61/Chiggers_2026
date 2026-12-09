import java.util.Properties

// Reads GEMINI_API_KEY from local.properties or .env in the project root. Neither file goes on GitHub.
// Without a key the app still builds, and the set commands still work.
val geminiApiKey: String = listOf("local.properties", ".env")
    .map { rootProject.file(it) }
    .filter { it.exists() }
    .map { file -> Properties().apply { file.inputStream().use { load(it) } }.getProperty("GEMINI_API_KEY", "") }
    .firstOrNull { it.isNotBlank() }.orEmpty().trim().trim('"')

val routesApiKey = listOf("local.properties", ".env")
    .map { rootProject.file(it) }
    .filter { it.exists() }
    .map { file -> Properties().apply { file.inputStream().use { load(it) } }.getProperty("ROUTES_API_KEY", "") }
    .firstOrNull { it.isNotBlank() }.orEmpty().trim().trim('"')

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.ridervoice"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.ridervoice"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "GEMINI_API_KEY", "\"$geminiApiKey\"")

        buildConfigField("String", "ROUTES_API_KEY", "\"$routesApiKey\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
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
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}