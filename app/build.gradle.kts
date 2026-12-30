plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
}

android {
    namespace = "app.herd"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.herd"
        minSdk = 31
        targetSdk = 36
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 1
        versionName = "1.$versionCode"
        buildConfigField("String", "UPDATE_REPO", "\"${System.getenv("UPDATE_REPO") ?: ""}\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // The key has to stay the same, or Android refuses the update.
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
    // All exercises, about 300 MB before compression.
    sourceSets["main"].assets.srcDir("../data")
    buildTypes {
        getByName("release") { signingConfig = signingConfigs.getByName(if (keystore != null) "herd" else "debug") }
    }
}

dependencies {
    implementation(project(":player"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
}
