# Blockers

## App: the Android build has not been run yet (2026-12-30)

**What is blocked.** The session that wrote the app could not reach Google's Maven repository,
Maven Central, the Gradle plugin portal or the Android SDK. So `./gradlew assembleDebug` has never run,
and nothing has been tried on a phone or emulator.

**What was checked.** The pure Kotlin code (`core-model`, `logic`, the fake engine and layouter) was
compiled with a standalone Kotlin compiler and its 21 unit tests passed, using a small stand-in for JUnit.
The compiler reported no syntax errors in the other app files, but could not type-check them.

**What to do.** Push `feat/app`; the Android workflow builds it. Or run
`cd android && ./gradlew testDebugUnitTest assembleDebug` locally. Then walk through on a device:
calibrate, write, recognise, confirm, generate, open the PDFs.

**Most likely places for errors.** Gradle DSL and plugin versions, Compose and ML Kit API signatures.

## Note: contract location

The contract says `docs/CONTRACT.md`, but the file is at the repository root. It was left where it is.

## Engine (feat/engine), 30 Dec 2026

- **Gradle build not verified.** The build machine could not reach Maven Central or the Gradle plugin portal.
  Sources and tests were compiled with `kotlinc` 2.1.0 and run with JUnit 4. `settings.gradle.kts` loads; the
  module `build.gradle.kts` files have never resolved. Run `cd android && ./gradlew :engine:test` first.
- **Not tested on a phone or on real ML Kit output.**

## layout-pdf: not yet verified with Gradle or on a device (2026-12-30)

The build sandbox had no access to Maven Central or Google Maven and had no emulator.

Verified: `core-model`, `layout` and `pdf` sources compile with `kotlinc` 2.0.21 (pdf against the API 23
`android.jar`), and the JVM tests in `layout` and `pdf` pass.

Not verified:
- the Gradle build files;
- `InkPdfInstrumentedTest` (only type-checked against stand-ins for the AndroidX test classes), so no
  real `PdfDocument` output has been seen. The previews are SVG drawings of the same commands.

Robolectric is not an alternative: its source has no support for `android.graphics.pdf.PdfDocument`.

To clear this, run the three commands in `android/layout/README.md`.
