# layout and pdf

`:layout` (pure Kotlin) rebuilds corrected text in the child's own letters. `:pdf` (Android library) turns the result into PDFs.

## Usage

```kotlin
val spec = PageSpec()                       // A4 defaults
val pages = HandwritingLayouter().layout(correction.correctedText, glyphSet, spec, seed)

// Call the clean page first: it lets the adult transcript list filled-in letters.
file1.outputStream().use { InkPdf.renderCleanPage(pages, spec, meta, it) }
file2.outputStream().use {
    InkPdf.renderTranscript(correction, meta, Audience.PARENT, strokes, bounds, summary, it)
}

val debug: String = toSvg(pages, spec)      // preview without a device
```

Keep the same `seed` (for example `meta.workId.hashCode().toLong()`) to get the same page again.
Render off the main thread. `InkPdf` never closes the stream you pass in.

## Layout behaviour

| Rule | Value |
| --- | --- |
| Glyph scale | 1 glyph unit = `xHeightPt` |
| Gap between letters / words / sentences | 0.18 / 0.9 / 1.4 x-height |
| Pen | 1.6 pt, round caps and joins (`PEN_WIDTH_PT`) |
| Jitter (seeded) | rotation ±2°, baseline ±0.04 x-height, size ±3% |

- **Gaps are between visible ink**, including the pen width.
- **Baseline:** letters, digits and `. ! ? :` are snapped so their lowest point is on the line. `g j p q y J Q` hang as captured, as do `f` and `z` with a clear tail.
- **Words are never split.** A word wider than the page is shrunk on the current line if 70% or more fits, otherwise it gets its own line at whatever size fits.
- **Missing glyph:** the child's other case, resized; then `BuiltInAlphabet`. Both set `synthetic = true`.
- **Text clean-up:** curly quotes and long dashes become plain ones; `\n` starts a new line; emoji are skipped.
- A glyph drawn far outside the guide lines is scaled down so it cannot hit neighbouring lines.

## PDF notes

- The child transcript is limited to 55 characters a line, but at 20 pt the A4 width allows about 40, so width decides.
- "Low confidence" means below 0.7, or listed in `PatternSummary.lowConfidenceWords`.
- The filled-in letter list is held in memory by `workId`. It is left out if the app restarts between the two calls.
- Lexend is bundled in `pdf/src/main/resources/com/NoteRep/pdf/fonts/` with its licence (`OFL.txt`).

## Build and test

Run from `android/` with JDK 17, the Android SDK and Gradle 8.9 or newer (no wrapper is committed here).

```sh
gradle :layout:test                  # also writes layout/build/samples/*.svg
gradle :pdf:testDebugUnitTest        # also writes pdf/build/preview/*.svg
gradle :pdf:connectedDebugAndroidTest   # writes the real PDFs on a device or emulator
```
