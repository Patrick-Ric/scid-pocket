import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure JVM module: UCI protocol and engine session (Baustufe 3).
// Tested on the PC with "./gradlew :uci:test".
plugins {
    id("java-library")
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(project(":chess"))
    testImplementation("junit:junit:4.13.2")
}
