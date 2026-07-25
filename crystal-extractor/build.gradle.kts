plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

repositories {
    flatDir { dirs("libs") }
}

dependencies {
    implementation(project(":rmef-model"))
    implementation(fileTree("libs") { include("*.jar") })
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
}
