# Blockers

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
