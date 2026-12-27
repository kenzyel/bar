import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.bar.island"
    compileSdk = 36

    defaultConfig {
        applicationId = "id.bar.island"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "1.6.0"
    }

    // Supported languages
    androidResources {
        localeFilters += listOf("en", "in")
    }

    // Lite has no native code, runs anywhere
    flavorDimensions += "tier"
    productFlavors {
        create("lite") {
            dimension = "tier"
            isDefault = true
        }
        create("full") {
            dimension = "tier"
            ndk { abiFilters += listOf("arm64-v8a") }
        }
    }

    // Publisher key lives outside the repo
    val store = providers.gradleProperty("BAR_STORE").orNull
    signingConfigs {
        if (store != null) create("bar") {
            storeFile = file(store)
            storePassword = providers.gradleProperty("BAR_STORE_PASSWORD").get()
            keyAlias = providers.gradleProperty("BAR_KEY_ALIAS").orElse("bar").get()
            keyPassword = providers.gradleProperty("BAR_STORE_PASSWORD").get()
        }
    }

    buildTypes {
        debug {
            if (store != null) signingConfig = signingConfigs.getByName("bar")
        }
        // Local phone build with its own data, label and shortcuts. Never uses a publisher key.
        create("trial") {
            applicationIdSuffix = ".trial"
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "debug"
        }
        release {
            if (store != null) signingConfig = signingConfigs.getByName("bar")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions { unitTests.isIncludeAndroidResources = true }

    buildFeatures {
        buildConfig = true
    }

    // Library leftovers nothing reads at runtime
    packaging {
        resources.excludes += listOf("**/*.kotlin_builtins", "META-INF/*.version", "kotlin-tooling-metadata.json")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Full adds on-device translation; QR scanner runs inside Play services
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    "fullImplementation"("com.google.mlkit:translate:17.0.3")
    "fullImplementation"("com.google.mlkit:language-id:17.0.6")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
}

// One compact APK for phone testing, with the same application ID and signer as the previous Lite.
val phoneVersion = android.defaultConfig.versionName
tasks.register<Copy>("barLite") {
    group = "build"
    description = "Export the compact Bar Lite APK to APK-Uji"
    dependsOn("assembleLiteTrial")
    from(layout.buildDirectory.file("outputs/apk/lite/trial/app-lite-trial.apk"))
    into(rootProject.layout.projectDirectory.dir("APK-Uji"))
    rename { "Bar-$phoneVersion-Lite-Ringkas.apk" }
}
