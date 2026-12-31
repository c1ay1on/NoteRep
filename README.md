# NoteRep

**Your child's own handwriting, made clear.** NoteRep is an offline-first Android app for dyslexic children aged 6 to 12.
A child writes with a finger on ruled lines. NoteRep reads it, works out what they meant, reads it back so they can
confirm it, and rebuilds the page **in the child's own letters**: even sizes, clear gaps, words never broken across lines.
Then it makes two PDFs to share with parents and the teacher.

> NoteRep never diagnoses anything. It reports observations only.

## The problem

Dyslexic children often know exactly what they want to say, but two kinds of slips get between the idea and the page:

1. **Spelling slips.** Reversals (`bog` for *dog*, `qig` for *pig*), sound-it-out spellings (`wud`, `enoph`,
   `parnick`), missing letters (`mak`) and missing small words (*get pen* for *get a pen*).
2. **Layout slips.** Words run together (`playingon`), one word broken into pieces (`tor nado`), a word split
   across two lines (`brothe` / `r`), letters floating above or sinking below the line, uneven sizes and gaps.

The usual fixes, retyping it or writing it out again, take the work away from the child or make them do it twice.
Teachers and parents see the mess but not the pattern behind it.

## The solution

| Step | What happens |
| --- | --- |
| Teach my letters | Once, the child writes each letter on the pad. NoteRep keeps 1 to 3 versions of each. |
| Write | Finger on 110 dp ruled lines; two fingers scroll. Rub out, undo, landscape all work. |
| Read | Google ML Kit Digital Ink reads each ruled line **on the phone**. |
| Work out what they meant | The rule engine fixes reversals, sound spellings, joins and splits, missing letters and words. |
| Confirm | Every change is shown next to what the child wrote, read aloud with word highlighting. Tap to hear, pick another word, keep the original or write it again. |
| Clean page | The confirmed text, rebuilt from the child's own glyphs on a fresh ruled page. |
| Share | Clean Page PDF, a child transcript and an adult transcript with a pattern summary. Uploaded when online; parents see them in parent mode, teachers on the web dashboard, and teacher comments come back into the child's Library. |

## Screenshots

| Messy writing in | Clean page and transcripts out |
| --- | --- |
| ![Finger writing with run-together words, a word split into pieces and a word split across lines](docs/images/messy-ink.png) | ![Clean page in the child's own letters, the child transcript and the adult transcript](docs/images/pdfs.webp) |

The left image is the recorded sample used by the end-to-end test. The right is the PDF output for a sample work.

## Architecture

```
                    ┌──────────────────────────── Android phone (offline first) ────────────────────────────┐
 finger ink  ──►    │  :app  InkPad ─► LineGrouper/WordSplitter ─► ML Kit Digital Ink (on device, per line)    │
                    │                                   │                                                     │
                    │                                   ▼  RecognizedLine (candidates + word boxes)           │
                    │  :engine  RuleIntentEngine  lattice ─► channel model ─► n-gram LM ─► Viterbi            │
                    │                                   │                                                     │
                    │       Smart help (optional) ──────┼──► POST /api/intent/refine ──► EngineMerge.mergeLlm │
                    │                                   ▼  Correction (every change keeps the original)       │
                    │  :app  Confirm screen (read aloud, tap to change, keep what I wrote)                    │
                    │                                   ▼                                                     │
                    │  :layout HandwritingLayouter ─► child's own glyphs, baseline snap, whole-word wrap      │
                    │  :pdf    InkPdf ─► clean.pdf, transcript_child.pdf, transcript_adult.pdf                │
                    │  Room + DataStore (local)  ──  WorkManager SyncWorker (uploads when online)             │
                    └──────────────────────────────────────────┬──────────────────────────────────────────────┘
                                                               │ HTTPS, bearer tokens, first names only
                    ┌──────────────────────── backend/ (FastAPI on Render) ───────────────────────────────────┐
                    │  /api/children/join  /api/parents/join  /api/works  /api/intent/refine  /health         │
                    │  Postgres: children, parents, classes, works (PDFs), comments                           │
                    │  /teacher dashboard: class code + PIN, trends, PDFs, comments                           │
                    │  Groq LLM (server only, optional) for refine, with faithfulness checks                  │
                    └─────────────────────────────────────────────────────────────────────────────────────────┘
```

Shared types live in `android/core-model` and are fixed by [CONTRACT.md](CONTRACT.md). Changes to the contract are in
[docs/CONTRACT-CHANGES.md](docs/CONTRACT-CHANGES.md).

| Module | What it is |
| --- | --- |
| `android/core-model` | Pure Kotlin data classes from the contract |
| `android/engine` | Offline intent engine ([README](android/engine/README.md)) |
| `android/layout` | Page layout in the child's glyphs ([README](android/layout/README.md)) |
| `android/pdf` | PDF rendering with Android `PdfDocument` and bundled Lexend |
| `android/app` | Compose app, ML Kit, Room, WorkManager, Retrofit ([README](android/README.md)) |
| `backend` | FastAPI service and teacher dashboard ([README](backend/README.md)) |

## How AI is used

- **On-device handwriting recognition.** Google ML Kit Digital Ink reads each ruled line on the phone and returns up
  to 10 candidates. The model downloads once (about 20 MB); after that recognition works offline.
- **Rule engine, not a black box.** `RuleIntentEngine` builds a lattice from every candidate, scores spellings with a
  dyslexia-weighted edit model (mirror letters and sound spellings are cheap) and Double Metaphone, picks the best
  sentence with a word n-gram language model, and labels each change (`REVERSAL`, `PHONETIC`, `JOINED_SPLIT_WORD`...).
  A correctly spelt word is only changed above 0.8 confidence. It runs fully offline.
- **Optional LLM "Smart help".** Off by default. When on and online, the rule result is sent to `/api/intent/refine`,
  where an LLM may *suggest* changes the rules missed (for example *beech* to *beach*). The server rejects replies
  that drop, invent or swap words, and the phone merges with `EngineMerge.mergeLlm`, which caps LLM confidence at 0.9,
  never deletes a word the child wrote, **always keeps the child's original next to the change**, and never accepts
  an offensive word. A small "Smart help" badge shows when it was used. Any failure silently keeps the rule result.
- **The child decides.** Nothing is final until the child confirms each word; "Keep what I wrote" is always there.

## Privacy

- Handwriting is recognised **on the phone**. Ink, letters and pages are stored on the phone; cloud backup is off.
- **First names only.** The backend stores a first name and age, never a surname, email or phone number.
- Finished pages are uploaded only so the child's parent and teacher can see them. Smart help sends only the
  recognised words, age and language, with no names or IDs.
- **Delete button.** Settings > Delete all my data wipes the phone and, when online, removes the child, their works,
  comments and parent links from the server (`DELETE /api/children/{id}`).
- No API keys in the app. The LLM key lives only on the server.

## How to run

**Download:** the debug APK from CI is on the [latest release](https://github.com/c1ay1on/NoteRep/releases/tag/latest)
([direct link](https://github.com/c1ay1on/NoteRep/releases/download/latest/noterep-debug.apk)).
Uninstall an older copy first: each CI build is signed with a fresh debug key.

**Android** (JDK 17, Android SDK 37.1):

```sh
cd android
./gradlew :engine:test :layout:test testDebugUnitTest assembleDebug -PBACKEND_URL=https://your-backend.onrender.com/
./gradlew :app:connectedDebugAndroidTest        # end-to-end test on a device or emulator
```

**Backend** (Python 3.11):

```sh
cd backend
python -m venv .venv && . .venv/bin/activate
pip install -r requirements-dev.txt
pytest
python -m app.seed            # demo class; prints the class code, PIN 1234
uvicorn app.main:app --reload # dashboard at http://localhost:8000/teacher
```

Deploying to Render: see [backend/README.md](backend/README.md#deploy-on-render). CI reads the repository variable
`BACKEND_URL` when it builds the APK.

## Tests and speed

| Suite | Result |
| --- | --- |
| Engine, development set (tuned on it) | 70/71 sentences, 99.5% of words |
| Engine, unseen set | 31/40 sentences (77.5%), 96.2% of words, 10/10 correct sentences untouched |
| All 8 contract test sentences | pass |
| Layout, PDF composition, app unit tests | pass |
| Backend pytest | 102 passed |
| End-to-end (`EndToEndTest`, emulator) | sample ink, 45 words, to 3 non-empty PDFs |

Speed: engine plus layout plus the three PDF page compositions take a median of about 110 ms for the 45-word sample on
a desktop JVM (`PipelineTimingTest`). The engine's data loads once at app start (`warmUp`), all heavy work runs on
`Dispatchers.Default`, and Pip the cat bounces while it works. The target is under 3 seconds for 40 words on a
mid-range phone; ML Kit recognition is the largest part and has not yet been timed on a real phone.

## Limitations

- Not yet tested with real children or on a range of real phones. The engine was measured on typed imitations of
  errors; expect about 70 to 80% of sentences fully right on new writing.
- English only. Real-word mix-ups (*form/from*, *want/went*) and missing *a/the* are the engine's weak spots; this is
  where Smart help helps most.
- The first recognition needs internet once to download the ML Kit model.
- The free Render database expires after 30 days, and the free service sleeps after 15 idle minutes.
- Rate limits on the backend are in memory and assume one server process.

## Team

- Clayton Dcunha: product, integration and demo

Modules were built with AI coding agents working to the shared contract, then integrated and tested together.

Fonts: Lexend (SIL Open Font License). Engine data sources and licences: [android/engine/DATA_LICENSES.md](android/engine/DATA_LICENSES.md).
