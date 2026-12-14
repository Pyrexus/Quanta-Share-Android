import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Unconfigured development/PR builds still compile; production CI requires Firebase.
val hasFirebaseConfiguration = file("google-services.json").exists() ||
    file("src/debug/google-services.json").exists() || file("src/release/google-services.json").exists()
if (hasFirebaseConfiguration) {
    apply(plugin = "com.google.gms.google-services")
}

val signingProperties = Properties().apply {
    val localSigning = rootProject.file(".signing/signing.properties")
    if (localSigning.exists()) localSigning.inputStream().use { load(it) }
}
fun signingValue(name: String): String? = System.getenv(name) ?: signingProperties.getProperty(name)

android {
    namespace = "app.quantashare.android"
    // Compose 1.13 / Material 3 Expressive require API 37.1 for compilation only.
    compileSdk = 37
    compileSdkMinor = 1
    defaultConfig {
        applicationId = "app.quantashare.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 8
        versionName = "1.4.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
        buildConfigField("String", "API_ORIGIN", "\"https://qdrive.100coldice.workers.dev\"")
        buildConfigField("String", "WEB_ORIGIN", "\"https://quanta-share.100coldice.workers.dev\"")
        if (!hasFirebaseConfiguration) {
            resValue("string", "default_web_client_id", "")
        }
    }
    signingConfigs {
        if (signingValue("QS_KEYSTORE_FILE") != null) {
            create("quantaRelease") {
                storeFile = rootProject.file(checkNotNull(signingValue("QS_KEYSTORE_FILE")))
                storePassword = signingValue("QS_KEYSTORE_PASSWORD")
                keyAlias = signingValue("QS_KEY_ALIAS")
                keyPassword = signingValue("QS_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("quantaRelease")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true; resValues = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    testOptions { unitTests.isReturnDefaultValues = true }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
    }
}
kotlin { jvmToolchain(17) }

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.work)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.windowSizeClass)
    implementation(libs.compose.animation)
    implementation(libs.compose.tooling.preview)
    implementation(libs.coroutines.android)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.zxing)
    debugImplementation(libs.compose.tooling)
    debugImplementation(libs.compose.test.manifest)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.okhttp.tls)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.espresso)
}
