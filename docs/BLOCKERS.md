# Blockers

## Engine (feat/engine), 30 Dec 2026

- **Gradle build not verified.** The build machine could not reach Maven Central or the Gradle plugin portal.
  Sources and tests were compiled with `kotlinc` 2.1.0 and run with JUnit 4. `settings.gradle.kts` loads; the
  module `build.gradle.kts` files have never resolved. Run `cd android && ./gradlew :engine:test` first.
- **Not tested on a phone or on real ML Kit output.**
