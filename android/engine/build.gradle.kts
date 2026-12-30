plugins {
    kotlin("jvm")
    application
}

kotlin { jvmToolchain(17) }

dependencies {
    api(project(":core-model"))
    testImplementation(kotlin("test-junit"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}

application {
    mainClass.set("com.NoteRep.engine.CliKt")
}

// Show the accuracy lines the tests print.
tasks.test { testLogging { showStandardStreams = true } }
