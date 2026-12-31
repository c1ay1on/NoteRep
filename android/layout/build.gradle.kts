plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin { jvmToolchain(17) }

dependencies {
    api(project(":core-model"))
    testImplementation(libs.junit)
    testImplementation(libs.serialization.json)
}

tasks.test { environment("NOTEREP_WRITE_SAMPLE_INK", System.getenv("NOTEREP_WRITE_SAMPLE_INK") ?: "0") }
