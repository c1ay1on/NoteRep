plugins {
    kotlin("jvm")
}

kotlin { jvmToolchain(17) }

dependencies {
    api(project(":core-model"))
    testImplementation("junit:junit:4.13.2")
}
