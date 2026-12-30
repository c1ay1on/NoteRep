# NoteRep Android app

The child writes with a finger on ruled lines, NoteRep works out what they meant, asks them to
confirm it, and rebuilds it in their own letters. The shared rules are in [`CONTRACT.md`](../CONTRACT.md).

## Build

Needs JDK 17 and an Android SDK (API 37.1). Gradle downloads the rest.

```bash
cd android
./gradlew assembleDebug testDebugUnitTest
./gradlew assembleDebug -PBACKEND_URL=https://your-backend.example/
```

`BACKEND_URL` defaults to a placeholder that never resolves, so the app behaves as if it is offline.
It must be `https` (Android blocks plain `http` by default). CI reads a repository variable of the same name.

The first handwriting recognition needs the internet once, to download the ML Kit `en-US` model (about 20 MB).

## Modules

| Module | Owner | State |
| --- | --- | --- |
| `:core-model` | shared | as written in the contract |
| `:app` | app | this code |
| `:engine`, `:layout`, `:pdf` | other branches | empty stubs |

## Swapping in the real modules

The app runs on `FakeIntentEngine`, `FakeLayouter` and `FakePdf`, chosen in
[`di/AppContainer.kt`](app/src/main/kotlin/com/NoteRep/di/AppContainer.kt).

1. Uncomment the module's line in `app/build.gradle.kts`.
2. Change its line in `AppContainer`.
3. For `:pdf`, add a small `PdfService` that forwards to `InkPdf`. The method signatures match.

## Code map (`app/src/main/kotlin/com/NoteRep`)

| Folder | What is there |
| --- | --- |
| `logic` | pure Kotlin: line grouping, word splitting, glyph normalisation, confirm edits |
| `recognition` | ML Kit, one call per ruled line with writing area and pre-context |
| `data` | Room, DataStore, PDF generation and storage |
| `net`, `sync` | Retrofit API, WorkManager upload with retries |
| `ui` | Compose screens and view models |
| `fake` | stand-ins for the other modules |

## Choices worth knowing

- Ink is stored in dp. A ruled line is 110 dp, with the baseline at 75% and the x-height 35% of the pitch above it.
- "Read aloud" off stops automatic prompts. Buttons the child presses still speak.
- "Smart help" is off by default. When on, and the child has joined the backend, the rule-based result is
  sent to `/api/intent/refine`, with a fall back to the on-device result after 6 seconds.
- "Keep what I wrote" sets the token back to the child's word, with `accepted = false`, and leaves it
  out of the pattern summary.
- "Delete all my data" clears this phone only. The contract has no delete endpoint.
- Cloud backup is disabled.
- CI debug builds are signed with a key generated on each runner, so uninstall before installing a newer APK.

## Assumptions about the backend

The contract leaves these open. Please check them against the backend:

- `GET /api/works` returns an array (or an object holding one) with `work_id` or `id`, and optionally
  `title`, `date_iso` or `created_at`.
- Multipart part names are `meta`, `clean_pdf`, `transcript_child_pdf`, `transcript_adult_pdf`, `summary`.
- `meta` is `WorkMeta` and `summary` is `PatternSummary`, both with snake_case field names.
- The teacher dashboard is at `BACKEND_URL` + `teacher`.

## Licences

Lexend is bundled under the SIL Open Font License; see `app/src/main/assets/licenses/Lexend-OFL.txt`.
