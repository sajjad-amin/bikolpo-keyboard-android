import java.io.File
import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    FileInputStream(localPropertiesFile).use { localProperties.load(it) }
}

fun resolveConfigValue(primaryKey: String, legacyKey: String? = null): String? {
    val keys = listOfNotNull(primaryKey, legacyKey)
    for (key in keys) {
        localProperties.getProperty(key)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        System.getenv(key)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    }
    return null
}

val appVersionCode = resolveConfigValue("VERSION_CODE")?.toIntOrNull() ?: 2
val appVersionName = resolveConfigValue("VERSION_NAME") ?: "1.1.0"

val configuredStorePath = resolveConfigValue("RELEASE_STORE_FILE", "KEYSTORE_FILE")
val configuredStoreFile = configuredStorePath?.let { raw ->
    val candidate = File(raw)
    if (candidate.isAbsolute) candidate else rootProject.file(raw)
}
val configuredStorePassword = resolveConfigValue("RELEASE_STORE_PASSWORD", "KEYSTORE_PASSWORD")
val configuredKeyAlias = resolveConfigValue("RELEASE_KEY_ALIAS", "KEY_ALIAS")
val configuredKeyPassword = resolveConfigValue("RELEASE_KEY_PASSWORD", "KEY_PASSWORD")

val hasReleaseSigning = configuredStoreFile != null &&
    configuredStoreFile.isFile &&
    configuredStorePassword != null &&
    configuredKeyAlias != null &&
    configuredKeyPassword != null

if (!hasReleaseSigning) {
    logger.lifecycle(
        "Bikolpo: Release signing is not configured (keystore file missing or RELEASE_* properties unset). " +
            "Release builds will fall back to debug signing."
    )
}

android {
    namespace = "com.sajjadamin.bikolpo"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.sajjadamin.bikolpo"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        buildConfigField(
            "String",
            "VOICE_MANIFEST_URL",
            "\"https://raw.githubusercontent.com/sajjad-amin/bikolpo-keyboard-android/main/voice-packs.json\""
        )

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = configuredStoreFile
                storePassword = configuredStorePassword
                keyAlias = configuredKeyAlias
                keyPassword = configuredKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }

            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")

    // Jetpack Compose & Material 3
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Networking & JSON
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")


    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Unit Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
