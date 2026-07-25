plugins {
    kotlin("jvm")
    application
}

dependencies {
    implementation(project(":rmef-model"))
    implementation(project(":crystal-extractor"))
    implementation(project(":transpiler-mapper"))
    implementation(project(":jasper-producer"))
}

application {
    mainClass.set("com.converter.app.MainKt")
}

tasks.withType<Tar> {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.withType<Zip> {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.withType<Copy> {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}
