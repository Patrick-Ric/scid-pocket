import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure JVM module: rules, game tree, PGN, analysis maths. No Android here, so that
// everything can be tested on the PC with "./gradlew :chess:test".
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
    testImplementation("junit:junit:4.13.2")
}

// Smaller Polyglot books (BookPrune), used by tools/build-engines.sh for the books of Rodent IV.
tasks.register<JavaExec>("pruneBooks") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("io.github.patrickric.scidpocket.chess.BookPrune")
}
