plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    antlr
}

dependencies {
    implementation(project(":rmef-model"))
    antlr("org.antlr:antlr4:4.13.1")
    implementation("org.antlr:antlr4-runtime:4.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
}

tasks.generateGrammarSource {
    arguments = listOf("-visitor", "-no-listener", "-package", "com.converter.mapper.antlr")
}
