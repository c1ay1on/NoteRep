# NoteRep intent engine (`:engine`)

Works out what a dyslexic child meant to write. Pure Kotlin JVM, fully offline, depends only on `:core-model`.

```
cd android
./gradlew :engine:test
./gradlew :engine:run --args="I wud ask my Dad to get pen and mak a card"
```

In `--args`, `/` starts a new ruled line and `|` adds another recogniser candidate. Output:

```
wrote:     I wud ask my Dad to get pen and mak a card
meant:     I would ask my Dad to get a pen and make a card
  wud -> would  PHONETIC  1.00
  (nothing) -> a  MISSING_WORD  0.60
  mak -> make  MISSING_LETTER  0.98  also: much, mark, mac
```

Needs JDK 17.

## Accuracy

| Test set | Sentences fully right | Words right | Correct sentences left unchanged |
|---|---|---|---|
| `cases.json`: 71 cases, **the engine was tuned on these** | 70/71 (98.6%) | 99.5% | 15/15 controls |
| `clean.txt`: 70 correct sentences, also tuned on | - | - | 70/70 |
| `heldout.json`: 40 unseen cases, **first run** | 29/40 (72.5%) | 95.5% | 9/10 controls |
| `heldout.json`: after later changes | 31/40 (77.5%) | 96.2% | 10/10 controls |

**Expect about 70-80% of sentences right on new writing, not 98%.** `heldout.json` was written by a separate
agent that never saw the engine. Its first run is the honest figure; after that, one fix came from a failure in it
(a child's name, "Meera", was changed to "More"), so the later figure is not blind.

All 8 sentences in the contract pass. "the bog ran to the bark" passes by a small margin and depends on the
phrase templates, which were adjusted with that sentence in view.

These are typed imitations of errors. **Nothing has been tested on real ML Kit output or real children's writing.**
That is the most useful thing to do next.

## Speed and memory

For a 42-word page with 3 candidates per line, on a 2-core cloud desktop JVM:

| | Time |
|---|---|
| Median, warm | 30 ms |
| First call | about 100 ms |
| Median, one core without the optimising compiler (a rough slow-phone stand-in) | 57 ms |
| Loading data, once per process (`warmUp()`) | 0.4-0.7 s, about 42 MB of heap |

The target is under 150 ms on a phone. **It has not been timed on a phone.** Data files: 3.5 MB.

## Using it from the app

- Create one `RuleIntentEngine`, call `warmUp()` early, and call `infer` off the main thread.
- `RecognizedLine.words` is optional. When the number of words matches the top candidate, the gaps between boxes
  help decide whether two pieces are one word.

Conventions the contract does not spell out:

| Case | Token |
|---|---|
| Unchanged word | `original = null`, `editTypes = []` |
| Inserted word (`MISSING_WORD`) | `original = ""`, confidence at most 0.6 |
| Two pieces joined | one token, `original = "tor nado"` |
| One word split | several tokens, **each** with `original = "playingon"` |
| A lower candidate read it right and the difference is a typical recogniser slip (o/a, rn/m) | treated as what the child wrote |
| Punctuation | its own token, confidence 1 |

- `originalText` is the top candidate of each line, joined with `\n`. `correctedText` is one flowing string.
- Capitals: a sentence start is capitalised when the text has `.`, `!` or `?`. Text with no such mark is treated
  as a phrase and keeps the child's capitals (the contract's examples expect this).
  `EngineOptions(capitaliseFragments = true)` changes it.
- `EngineMerge.mergeLlm(rule, llm)` keeps the child's original on every change, caps LLM confidence at 0.9,
  refuses deletions of the child's words and refuses offensive suggestions.

## How it works

1. **Lattice** (`Lattice.kt`, `Edges.kt`): every candidate is lined up with the top one letter by letter. Edges
   offer each reading, joins (also across lines and line-end hyphens), splits and missing small words.
2. **Candidates** (`CandidateGenerator.kt`): SymSpell (2 edits), Double Metaphone, mirrored letters, whole words
   written backwards, and a short table of common child spellings.
3. **Channel cost** (`ChannelModel.kt`): weighted edit distance. Mirror letters and sound spellings are cheap,
   random substitutions expensive. The cheapest path gives the `editTypes`, so each change can be explained.
4. **Language model** (`Lexicon.kt`): word frequencies plus word pairs and triples from children's books.
5. **Decoding** (`Decoder.kt`): Viterbi, then a softmax over competing readings for confidence and alternatives.
6. **Caution**: a correctly spelt word is changed only above 0.8 confidence. Offensive words are never suggested.
   Once a child has clearly mirrored a letter, other mirror swaps in the same text become more believable.

Data sources and licences: [DATA_LICENSES.md](DATA_LICENSES.md). Note that `words.tsv` is CC BY-SA 4.0.

## Known weak spots (from the unseen set)

- A real word used for another: beech/beach, brake/break, form/from, want/went. This is where the LLM step helps most.
- Two real words that should be one: "home work", "out side". The contract's join rule favours leaving these.
- Missing "a" or "the" is often not restored ("under bed", "and blue ball"); insertion is deliberately strict.
- No grammar: word-pair frequency can produce nonsense such as "there is a dig" becoming "there is a big".
- Days and names typed in lower case are not capitalised ("sunday").
- The books are mostly from 1860-1920, so modern words get little context.
