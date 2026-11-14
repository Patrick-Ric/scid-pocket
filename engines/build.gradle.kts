// Native engines (Stockfish 19 lite as libstockfish.so, later Texel). Empty until Baustufe 3.
plugins {
    id("com.android.library")
}

android {
    namespace = "io.github.patrickric.scidpocket.engines"
    compileSdk = 37
    buildToolsVersion = "36.0.0"
    defaultConfig { minSdk = 24 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
