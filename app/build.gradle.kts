plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}

apply(from = "../gradle/spotdl/spotdl.gradle.kts")
apply(from = "../gradle/quickjs/quickjs.gradle.kts")

android {
    namespace = "me.kotwicha.nspotify"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "me.kotwicha.nspotify"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }

    flavorDimensions += "abi"
    productFlavors {
        create("arm64") {
            dimension = "abi"
            ndk.abiFilters += "arm64-v8a"
        }
        create("x86_64") {
            dimension = "abi"
            ndk.abiFilters += "x86_64"
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDir(layout.buildDirectory.dir("generated/quickjs/android").get().asFile)
        }
    }

    androidResources {
        ignoreAssetsPattern = "!.git:!.DS_Store:!*~"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

chaquopy {
    sourceSets {
        getByName("main") {
            srcDir(layout.buildDirectory.dir("generated/spotdl").get().asFile)
        }
    }
    defaultConfig {
        version = "3.13"
        extractPackages += "pykakasi"
        pip {
            install("wheels/rapidfuzz-3.14.3-py3-none-any.whl")
            install("yt-dlp==2026.12.12")
            install("yt-dlp-ejs==0.9.0")
            install("ytmusicapi==1.12.5")
            install("pykakasi==2.3.0")
            install("python-slugify[unidecode]==8.0.4")
            install("requests==2.34.2")
            install("rich==13.9.4")
            install("typing-extensions==4.16.0")
        }
    }
}

tasks.configureEach {
    if (name.startsWith("merge") && (name.endsWith("PythonSources") || name.endsWith("JniLibFolders"))) dependsOn("spotdl", "quickjs")
}

dependencies {
    implementation("org.mozilla.geckoview:geckoview:162.0.20261218144139")
    implementation("androidx.core:core:1.19.1")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("com.materialkolor:material-kolor:5.0.1")
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20261213")
}
