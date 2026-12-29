// Minimal settings for building the layout and PDF modules on their own.
// When merging, the full list is: :app, :core-model, :engine, :layout, :pdf
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "NoteRep"
include(":core-model", ":layout", ":pdf")
