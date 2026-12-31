plugins {
    alias(libs.plugins.android.library)
}

// Framework-only helpers. No activities, services or permissions in this module.
android {
    namespace = "com.simoneluconi.gcwire"
    compileSdk = 37

    defaultConfig {
        minSdk = 34
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
