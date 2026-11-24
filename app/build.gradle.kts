plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val apiDebug = providers.gradleProperty("sidiiApiDebug").get()
val apiRelease = providers.gradleProperty("sidiiApiRelease").get()

android {
    namespace = "mx.edu.utpuebla.sidii"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "mx.edu.utpuebla.sidii"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"$apiDebug\"")
            // Permite HTTP solo hacia el backend local del emulador (10.0.2.2) y localhost.
            manifestPlaceholders["networkConfig"] = "@xml/network_security_config_debug"
        }
        release {
            buildConfigField("String", "API_BASE_URL", "\"$apiRelease\"")
            manifestPlaceholders["networkConfig"] = "@xml/network_security_config"
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
