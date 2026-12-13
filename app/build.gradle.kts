plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "org.forestnav.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "org.forestnav.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        // plays touch gestures from a computer (two-finger zoom, drags): app/src/androidTest/.../GestureDriver.kt
        testInstrumentationRunner = "org.forestnav.app.GestureDriver"
    }

    // Release signing is optional. Set these in ~/.gradle/gradle.properties (never commit them):
    //   FORESTNAV_KEYSTORE=/path/to/forest-nav-release.keystore
    //   FORESTNAV_KEY_ALIAS=forestnav
    //   FORESTNAV_STORE_PASSWORD=...
    //   FORESTNAV_KEY_PASSWORD=...
    signingConfigs {
        if (project.hasProperty("FORESTNAV_KEYSTORE")) {
            create("release") {
                storeFile = file(project.property("FORESTNAV_KEYSTORE") as String)
                storePassword = project.property("FORESTNAV_STORE_PASSWORD") as String
                keyAlias = project.property("FORESTNAV_KEY_ALIAS") as String
                keyPassword = project.property("FORESTNAV_KEY_PASSWORD") as String
            }
        }
    }

    // One installer per field device, each built for that device's own Android version. minSdk is the device's
    // version, so an installer cannot be put on the wrong phone by mistake: Android refuses it.
    // The name and model each one is for live in src/<flavour>/java/.../DeviceFlavor.kt (Kotlin: BuildConfig is Java,
    // and this JDK has no jlink to compile it).
    flavorDimensions += "device"
    productFlavors {
        create("bv9800") {
            dimension = "device"
            minSdk = 28
            targetSdk = 28
        }
        create("bv5200") {
            dimension = "device"
            minSdk = 31
            targetSdk = 31
        }
        create("active8") {
            dimension = "device"
            minSdk = 33
            targetSdk = 33
        }
        create("armor30") {
            dimension = "device"
            minSdk = 35
            targetSdk = 35
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (project.hasProperty("FORESTNAV_KEYSTORE")) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":gcap-core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.documentfile)
    implementation(libs.material)
    implementation("org.json:json:20240303")
    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
}
