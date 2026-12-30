plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

kotlin { jvmToolchain(17) }

dependencies {
    api(project(":core-model"))
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.junit)
    testImplementation(libs.serialization.json)
}

application {
    mainClass.set("com.NoteRep.engine.CliKt")
}

// Show the accuracy lines the tests print.
tasks.test { testLogging { showStandardStreams = true } }
