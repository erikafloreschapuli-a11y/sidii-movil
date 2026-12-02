import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val apiDebug = providers.gradleProperty("sidiiApiDebug").get()
val apiRelease = providers.gradleProperty("sidiiApiRelease").get()
// Solo para probar la versión release contra un backend local (http). Nunca para distribuir.
val releasePermiteHttp = providers.gradleProperty("sidiiReleasePermiteHttp").orNull == "true"

// Llave de firma: se lee de keystore.properties (no se sube a GitHub). Sin ese archivo, release sale sin firmar.
val archivoFirma = rootProject.file("keystore.properties")
val firma = Properties().apply { if (archivoFirma.exists()) archivoFirma.inputStream().use { load(it) } }

android {
    namespace = "mx.edu.utpuebla.sidii"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "mx.edu.utpuebla.sidii"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "1.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (archivoFirma.exists()) {
            create("release") {
                storeFile = file(firma.getProperty("storeFile"))
                storePassword = firma.getProperty("storePassword")
                keyAlias = firma.getProperty("keyAlias")
                keyPassword = firma.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"$apiDebug\"")
            // Permite HTTP solo hacia el backend local del emulador (10.0.2.2) y localhost.
            manifestPlaceholders["networkConfig"] = "@xml/network_security_config_debug"
        }
        release {
            buildConfigField("String", "API_BASE_URL", "\"$apiRelease\"")
            manifestPlaceholders["networkConfig"] = if (releasePermiteHttp) "@xml/network_security_config_debug" else "@xml/network_security_config"
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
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
    implementation(libs.androidx.biometric)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
