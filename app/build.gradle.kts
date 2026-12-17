import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.devtools.ksp)
    alias(libs.plugins.jetbrains.kotlin.plugin.serialization)
}

val localProperties = Properties().apply {
    val content = providers.fileContents(
        rootProject.layout.projectDirectory.file("local.properties")
    ).asText.orNull
    if (content != null) {
        load(content.reader())
    }
}

fun readSigningProperty(key: String): String? =
    providers.environmentVariable(key).orNull?.takeIf { it.isNotBlank() }
        ?: localProperties.getProperty(key)?.trim()?.takeIf { it.isNotEmpty() }

val releaseStoreFilePath = readSigningProperty("RELEASE_STORE_FILE")
val releaseStorePassword = readSigningProperty("RELEASE_STORE_PASSWORD")
val releaseKeyAlias = readSigningProperty("RELEASE_KEY_ALIAS")
val releaseKeyPassword = readSigningProperty("RELEASE_KEY_PASSWORD")
val releaseSigningEntries = listOf(
    "RELEASE_STORE_FILE" to releaseStoreFilePath,
    "RELEASE_STORE_PASSWORD" to releaseStorePassword,
    "RELEASE_KEY_ALIAS" to releaseKeyAlias,
    "RELEASE_KEY_PASSWORD" to releaseKeyPassword
)
val missingReleaseSigningKeys = releaseSigningEntries.filter { it.second == null }.map { it.first }
val hasReleaseSigning = missingReleaseSigningKeys.isEmpty()
if (!hasReleaseSigning && missingReleaseSigningKeys.size < releaseSigningEntries.size) {
    logger.warn(
        "Release signing is partially configured (missing: {}). Building unsigned release APK.",
        missingReleaseSigningKeys.joinToString(", ")
    )
}

android {
    namespace = "com.example.notepad"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.notepad"
        minSdk = 31
        targetSdk = 37
        // 版本碼採 major * 10000 + minor * 100 + patch 單調遞增（1.34.0 -> 13400）
        versionCode = 13400
        versionName = "1.34.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.layout.projectDirectory.file(requireNotNull(releaseStoreFilePath)).asFile
                storePassword = requireNotNull(releaseStorePassword)
                keyAlias = requireNotNull(releaseKeyAlias)
                keyPassword = requireNotNull(releaseKeyPassword)
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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
    }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
        disable += listOf("NonObservableLocale")
    }
    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.adaptive)
    implementation(libs.androidx.compose.adaptive.layout)
    implementation(libs.androidx.compose.adaptive.navigation3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.moshi.kotlin)
    implementation(libs.okhttp)
    implementation(libs.play.services.auth)
    testImplementation(libs.androidx.core)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.sqlite.jdbc)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    "ksp"(libs.androidx.room.compiler)
}