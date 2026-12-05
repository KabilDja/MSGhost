plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.msghost"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.kabildja.msghost"
        minSdk = 26
        targetSdk = 36
        // Releases are versioned by their git tag: CI passes -PverName/-PverCode derived
        // from the tag (v1.2.3 -> 1.2.3 / 123). Local builds use the defaults below.
        versionCode = (project.findProperty("verCode") as String?)?.toIntOrNull() ?: (project.property("zVersionCode") as String).toInt()
        versionName = (project.findProperty("verName") as String?) ?: project.property("zVersion") as String

        // Messenger base version this build is patched onto. CI passes -PmsgrVer=<version>;
        // local builds show "dev". Lets the in-app version line auto-track the base.
        buildConfigField("String", "MESSENGER_VER", "\"${(project.findProperty("msgrVer") as String?) ?: "dev"}\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.preference.ktx)
    testImplementation(libs.junit)
    testImplementation("org.robolectric:robolectric:4.14.1")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    // Added
    implementation(project(":shared"))
    // Modern Xposed API: hooks go through our de.robv shims onto libxposed (API 101+).
    compileOnly(libs.libxposed.api)
    implementation(libs.dexkit) // finds obfuscated Messenger methods by string/signature at runtime
    runtimeOnly(libs.androidx.preference.ktx)
}