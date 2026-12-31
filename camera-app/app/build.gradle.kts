plugins {
    alias(libs.plugins.android.application)
}

android {
    // Share only the QR encoder and certificate helper, without Gallery services or permissions.
    sourceSets.getByName("main").kotlin.srcDir("../transfer/src/wire/java")
    namespace = "com.simoneluconi.gccamera"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.simoneluconi.gccamera"
        // Built for one device: the EK-GC100 on LineageOS 21 (Android 14)
        minSdk = 34
        targetSdk = 34
        versionCode = 46
        versionName = "0.1.0"
        manifestPlaceholders["cameraAppLabel"] = "@string/app_name"
        ndk { abiFilters += "armeabi-v7a" }
    }

    ndkVersion = "30.0.16248370"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.1.2"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sideloaded on the user's own camera, so the debug key is enough for now
            signingConfig = signingConfigs.getByName("debug")
        }
        // Safe side-by-side trial: does not need the upstream APK signing key.
        create("filmTrial") {
            initWith(getByName("release"))
            applicationIdSuffix = ".films"
            versionNameSuffix = "-films-v1.22-alpha1"
            matchingFallbacks += listOf("release")
            manifestPlaceholders["cameraAppLabel"] = "GC Camera Films"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Only the settings screen uses AndroidX; the viewfinder runs on the plain framework (RAM)
    implementation(libs.appcompat)
    implementation(libs.preference)
    implementation(libs.material)
    // Lens, ISO and GPS tags the framework ExifInterface lacks; used only on the writer thread
    implementation(libs.exifinterface)
    testImplementation(libs.junit)
}
