plugins {
    // AGP 9 compiles Kotlin itself, so there is no kotlin-android plugin here.
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.NoteRep.pdf"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    api(project(":core-model"))
    implementation(project(":layout"))
    testImplementation(libs.junit)
    testImplementation(project(":engine"))
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}

// Show the timing line from PipelineTimingTest.
tasks.withType<Test>().configureEach { testLogging { showStandardStreams = true } }
