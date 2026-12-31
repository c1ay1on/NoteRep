# NoteRep demo script (2 to 3 minutes)

Total: about 2 min 45 s. Record the phone with screen mirroring and the laptop with a screen recorder.
Before recording: open `/health` on the live backend to wake it, run the seed, turn Smart help on, and make sure
the child profile has already taught its letters.

---

### 0:00 to 0:15 · Opening (face to camera or title card)

> "Hi, we're NoteRep, entering in the **College+ division**.
> Dyslexic kids often know exactly what they want to say. The trouble is getting it onto the page:
> spellings like *wud* and *enoph*, and words that run together, break apart, or wrap onto the next line.
> NoteRep keeps the child's own handwriting and makes it clear."

### 0:15 to 0:45 · Messy writing (phone)

Show the Home screen, tap **Write something**. Write with a finger, deliberately messy:

- line 1: `I wud ask my Dad to get pen`
- line 2: `and mak a card when I was playingon my`
- end a line with `brothe` and put the `r` at the start of the next line
- write `tor nado` as two pieces

> "This is how a lot of kids actually write: a word broken across two lines, words jammed together,
> letters that drift off the line. Spelling and layout, both at once."

Tap **Done**. Pip the cat bounces for a second while it reads.

### 0:45 to 1:15 · Confirm (phone)

The confirm screen shows each word as a chip; changed words are orange with what the child wrote above them.

> "NoteRep worked out what she meant. *wud* became *would*, *playingon* became *playing on*, *brothe r* is joined
> back into *brother*, and it noticed a missing *a*. Every change keeps the original right above it."

Tap **Read it to me**: words light up as they are spoken. Tap *make*, show the alternatives and
**Keep what I wrote**, then close. Point at the **Smart help** badge:

> "Smart help is optional. An online model can suggest more, but it can never delete a word or hide the original.
> The child always decides."

Tap **Yes, that's it!**

### 1:15 to 1:45 · The clean page in her own handwriting (phone)

The result screen shows the page preview.

> "And here it is. Not a font: these are her own letters, from the minute she spent teaching NoteRep her alphabet.
> Even sizes, clear gaps, on the line, and a word is never split across lines."

Tap **Open my page** to show the Clean Page PDF.

### 1:45 to 2:10 · Transcripts (phone or laptop)

Open **My work**, then **My words** (child transcript) and **For grown-ups** (adult transcript).

> "The child gets a big, friendly transcript. Parents and teachers get what changed and why, a pattern summary,
> and the original writing. These are observations, not a diagnosis."

### 2:10 to 2:30 · Teacher dashboard (laptop)

Open `https://<your-service>.onrender.com/teacher`, log in with the class code and PIN, open the child.

> "The page synced the moment she was online. The teacher sees the work, the patterns over time,
> and can leave a comment..."

Type a comment like "Lovely story! Look how neat your spacing is." Back on the phone, open **My work**: the
comment appears on that page.

### 2:30 to 2:50 · How it was built and how AI was used

> "Under the hood: ML Kit reads the handwriting on the phone. Our own rule engine, with a dyslexia-weighted
> spelling model and a language model built from children's books, works out the meaning offline in about a
> tenth of a second. The layout engine rebuilds the page from the child's glyphs, and a FastAPI backend on
> Render powers sharing and the teacher dashboard.
> We built it with AI coding agents working in parallel on separate modules against one shared contract, then
> integrated and tested it together: unit tests, 102 backend tests and an end-to-end test that turns recorded
> ink into three PDFs. First names only, recognition on the device, and one button deletes everything.
> NoteRep: their words, their writing, made clear."

---

**Backup plan.** If the network is down, skip the dashboard section and show the offline banner instead:
"Everything still works on the phone; it syncs when it's back online."
