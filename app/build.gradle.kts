import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}
fun ksValue(key: String): String = keystoreProps.getProperty(key)
    ?: System.getenv(key) ?: ""

android {
    namespace = "com.arch.keyfree"
    compileSdk = 36

    signingConfigs {
        create("release") {
            val storeFilePath = ksValue("storeFile")
            if (storeFilePath.isNotBlank()) {
                storeFile = file(storeFilePath)
                storePassword = ksValue("storePassword")
                keyAlias = ksValue("keyAlias")
                keyPassword = ksValue("keyPassword")
            }
        }
        getByName("debug") {
            // Never ship the debug key for release; debug signing only for debug builds.
            enableV1Signing = false
            enableV2Signing = true
        }
    }

    defaultConfig {
        applicationId = "com.arch.keyfree"
        minSdk = 32
        targetSdk = 36
        versionCode = 5
        versionName = "0.2.3"
        buildConfigField("String", "RELEASE_SIGNER_SHA256",
            "\"" + (project.findProperty("keyfree.releaseSignerSha256")?.toString() ?: "") + "\"")
    }

    buildTypes {
        debug {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            // Signed with Keyfree's OWN release keystore (never the debug key).
            // Configure via keystore.properties (git-ignored) or env vars; see README.
            if (keystorePropsFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation("org.tensorflow:tensorflow-lite:2.17.0")
    debugImplementation(libs.androidx.compose.ui.tooling)
}
