plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
}

android {
    namespace = "app.herd.wear"
    compileSdk = 36
    defaultConfig {
        // Same id and signing key as the phone app, or the two cannot talk.
        applicationId = "app.herd"
        minSdk = 30
        targetSdk = 36
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 1
        versionName = "1.$versionCode"
        // The repository whose releases hold the newer watch APKs.
        buildConfigField("String", "UPDATE_REPO", "\"${System.getenv("UPDATE_REPO") ?: ""}\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    val keystore = System.getenv("KEYSTORE_FILE")
    signingConfigs {
        if (keystore != null) create("herd") {
            storeFile = file(keystore)
            storeType = "pkcs12"
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "herd"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        getByName("release") { signingConfig = signingConfigs.getByName(if (keystore != null) "herd" else "debug") }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation("androidx.health:health-services-client:1.0.0")
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    implementation("androidx.core:core:1.15.0")
    implementation("androidx.wear:wear-ongoing:1.1.0")
    implementation("com.google.guava:guava:33.4.0-android")
}
