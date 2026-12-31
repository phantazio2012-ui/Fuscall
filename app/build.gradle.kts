plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "ci.cyrille.fuscall"
    compileSdk = 34
    defaultConfig {
        applicationId = "ci.cyrille.fuscall"
        minSdk = 26
        targetSdk = 34
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 2
        versionName = "1.$versionCode"
    }
    // Clé fixe : indispensable pour qu'une mise à jour s'installe par-dessus l'ancienne.
    val keystore = System.getenv("KEYSTORE_PATH")
    if (keystore != null) {
        signingConfigs {
            create("fuscall") {
                storeFile = file(keystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "fuscall"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
        buildTypes { getByName("debug") { signingConfig = signingConfigs.getByName("fuscall") } }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
