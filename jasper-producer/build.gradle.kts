plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

dependencies {
    implementation(project(":rmef-model"))
    implementation("net.sf.jasperreports:jasperreports:6.21.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
}
