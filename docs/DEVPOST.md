# Devpost submission draft

**Project name:** NoteRep

**Tagline (max ~60 characters):** A dyslexic child's own handwriting, made clear

**Division:** College+

**Links**
- Code: https://github.com/c1ay1on/NoteRep
- APK: https://github.com/c1ay1on/NoteRep/releases/tag/latest
- Teacher dashboard: `https://<your-service>.onrender.com/teacher` (fill in after deploy; demo class code from the seed, PIN 1234)
- Demo video: (add the YouTube link)

## Inspiration

Dyslexic children often know exactly what they want to say, but two kinds of slips get between the idea and the page.
Spelling: reversals like *bog* for *dog*, sound-it-out spellings like *wud* and *enoph*. Layout: words that run
together, break into pieces, or wrap onto the next line, letters drifting off the line. The usual fixes are to retype
it or write it out again, which either takes the work away from the child or makes them do it twice. We wanted a tool
that keeps the child's own voice and own handwriting, and just makes it clear.

## What it does

A child writes with a finger on ruled lines on an Android phone. NoteRep:

1. reads the handwriting on the phone with ML Kit Digital Ink,
2. works out what the child meant: reversals, phonetic spellings, missing letters and small words, run-together
   words, and words split into pieces or across lines,
3. reads it back with word highlighting and lets the child confirm or change every word ("Keep what I wrote" is
   always an option),
4. rebuilds the text **in the child's own letters** on a clean ruled page, with even sizes, clear gaps and whole-word
   wrapping,
5. makes a Clean Page PDF plus child and adult transcripts, and shares them with parents (parent mode) and teachers
   (a web dashboard with trends and comments that flow back to the child's Library).

It works offline first and never makes diagnosis claims: it reports observations only.

## How we built it

- **Android app** (Kotlin, Jetpack Compose, Room, DataStore, WorkManager, Retrofit) with a finger ink pad on
  110 dp ruled lines, per-line ML Kit recognition, text-to-speech with highlighting and a letter calibration flow.
- **Intent engine** (pure Kotlin, offline): a lattice of every recogniser reading, joins and splits across lines,
  candidates from SymSpell, Double Metaphone and mirrored letters, a dyslexia-weighted channel model, a word n-gram
  language model from children's books, and Viterbi decoding. Every change is labelled with why it was made.
- **Layout engine** (pure Kotlin) that places the child's own glyph variants with baseline snapping, even spacing,
  whole-word wrapping and a little seeded jitter so it still looks hand-written.
- **PDF module** using Android's `PdfDocument` and the Lexend font.
- **Backend** (FastAPI, Postgres, Render) for joining by class or family code, uploads, PDFs, comments, the teacher
  dashboard and the optional LLM refine endpoint.
- Four AI coding agents built the modules in parallel on separate branches against one shared contract
  (data classes, API and coordinate system), and we integrated them on one branch with tests at every layer.

## How we used AI

- ML Kit's on-device model for handwriting recognition.
- Our own explainable rule engine for correction, so it works offline and every change can be shown to the child.
- An optional LLM "Smart help" on the server that can only suggest: the server rejects replies that drop, invent or
  swap words, and the phone's merge keeps the child's original on every change, caps LLM confidence, and never
  deletes a word the child wrote.
- AI coding agents (Claude) wrote most of the code to our contract; we reviewed, integrated and tested it, and say so
  in the README.

## Challenges we ran into

- A word split across two ruled lines (*brothe* / *r*) looks like two words to a recogniser. The engine joins across
  line ends and uses the gaps between word boxes as evidence.
- Being helpful without being wrong: a correctly spelt word is only changed above 0.8 confidence, and a held-out test
  set written by a separate agent showed our honest accuracy (77.5% of sentences) rather than the 98.6% on the set we
  tuned on.
- Making a finger-drawn alphabet look neat: glyphs float above or sink below the line, so the layout snaps letters to
  the baseline while letting descenders hang.
- Integrating four independently built modules onto one Gradle build and a strict shared data model.

## Accomplishments that we're proud of

- The clean page really is in the child's own handwriting, not a font.
- All 8 contract test sentences pass, and correct sentences are left alone (70/70 and 10/10 controls).
- Offline first: recognition, correction, layout and PDFs all run on the phone; about 110 ms for a 45-word page
  excluding recognition on a desktop JVM.
- Privacy by design: first names only, recognition on device, no keys in the app, and one delete button that clears
  the phone and the server.

## What we learned

Measuring on data you did not tune on changes your claims. Explainable corrections build more trust with kids,
parents and teachers than clever ones. And a written contract is what lets parallel builders, human or AI, merge cleanly.

## What's next for NoteRep

- Testing with real children, teachers and occupational therapists, and on a range of low-cost phones.
- Better handling of real-word mix-ups (*form/from*) and missing *a/the*.
- More languages, starting with Hindi and Marathi in Devanagari.
- Stylus and tablet support, and practice games built from each child's own patterns.

## Built with

kotlin, jetpack-compose, android, ml-kit, room, workmanager, retrofit, python, fastapi, sqlalchemy, postgresql,
render, docker, groq, github-actions
