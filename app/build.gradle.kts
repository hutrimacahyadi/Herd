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
        versionCode = 1
        versionName = "1.0"
    }
    buildFeatures { compose = true }
    // All exercises, about 300 MB before compression.
    sourceSets["main"].assets.srcDir("../data")
    buildTypes {
        // Signed with the debug key, so the APK from GitHub can be installed right away.
        // Use your own key before you publish the app.
        getByName("release") { signingConfig = signingConfigs.getByName("debug") }
    }
}

dependencies {
    implementation(project(":player"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
}
