import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.patrickric.scidpocket"
    compileSdk = 37
    buildToolsVersion = "36.0.0"
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = "io.github.patrickric.scidpocket"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            vcsInfo.include = false
        }
        // Like release (optimised, not debuggable) but signed with the debug key, for speed
        // tests on the phone: ./gradlew assembleFast  ->  app/build/outputs/apk/fast/
        create("fast") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // Screenshot tests on the PC (Robolectric + Roborazzi): pictures go to app/build/shots/.
                it.systemProperty("roborazzi.test.record", "true")
                it.systemProperty("java.library.path", rootProject.file("scidcore/build/host").absolutePath)
                it.systemProperty("scidpocket.root", rootProject.projectDir.absolutePath)
                it.systemProperty("scidpocket.puzzles", rootProject.file("build/extra-assets/puzzles/puzzles").absolutePath)
                System.getProperty("scidpocket.online")?.let { v -> it.systemProperty("scidpocket.online", v) }
                it.systemProperty("scidpocket.books", rootProject.file("build/extra-assets/books").absolutePath)
                it.systemProperty("scidpocket.engine", rootProject.file("engines/build/host/stockfish").absolutePath)
                it.systemProperty("scidpocket.rodent", rootProject.file("engines/build/host/rodent").absolutePath)
                it.systemProperty("scidpocket.rodentHome", rootProject.file("engines/build/host/rodent-home").absolutePath)
                it.maxHeapSize = "2g"
            }
        }
    }

    // The puzzle package (150000 Lichess puzzles as Scid base, 19 MB) is made by tools/make-puzzles.sh.
    sourceSets["main"].assets.srcDir(rootProject.file("build/extra-assets"))

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        // Native libraries are unpacked at install time. Needed from Baustufe 3 on, because the
        // engine is started as a program from the library folder (see ARCHITEKTUR.md 4.1).
        jniLibs { useLegacyPackaging = true }
        resources {
            excludes += listOf("META-INF/*.version", "META-INF/**/*.kotlin_builtins", "kotlin/**")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }
}

dependencies {
    implementation(project(":chess"))
    implementation(project(":scidcore"))
    implementation(project(":uci"))
    implementation(project(":engines"))

    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    // piece sets of DroidFish (SVG), drawn as DroidFish does (Apache 2.0)
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.79.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.79.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
