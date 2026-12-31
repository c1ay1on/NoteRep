# Data used by the engine

Files in `src/main/resources/noterep/`. Rebuild them with `tools/fetch_sources.sh` and `tools/build_data.py`.

| File | Built from | Licence |
|---|---|---|
| `words.tsv` (60,000 words with frequencies) | Frequencies: [wordfreq](https://github.com/rspeer/wordfreq) 3.1.1 by Robyn Speer. Which strings count as words: SCOWL, via the Debian `wamerican-large` and `wbritish-large` 2020.12.07 packages | wordfreq code Apache-2.0, **wordfreq data CC BY-SA 4.0**. SCOWL: permissive, copyright 2000-2011 Kevin Atkinson and contributors (notice below) |
| `bigrams.bin`, and `trigrams.bin` (124,352 word pairs, 157,920 word triples) | Counts from 29 children's books from Project Gutenberg plus the phrase templates in `tools/child_templates.txt`, fetched from the GITenberg mirror and the NLTK `gutenberg` corpus (list in `tools/fetch_sources.sh`) | Public domain in the United States. Only word-pair and word-triple counts are shipped, no text |
| `offensive_en.txt` (words never suggested) | [LDNOOBW list](https://github.com/LDNOOBW/List-of-Dirty-Naughty-Obscene-and-Otherwise-Bad-Words) | CC BY 4.0 |
| `misspellings.tsv` | Written for this project | Same as the project |
| `tools/extra_words.txt` (Indian English words) and `tools/kids_words.txt` | Dolch and Fry sight words and everyday children's words, compiled for this project | Same as the project |

## What this means for the app

- `words.tsv` is adapted from CC BY-SA 4.0 data, so that file must stay under CC BY-SA 4.0.
  The app should credit wordfreq, SCOWL and LDNOOBW on an "About" or licences screen.
  wordfreq's own sources are listed in its [README](https://github.com/rspeer/wordfreq#sources-and-supported-languages).
- The books are old (mostly 1860-1920), so the word-pair and word-triple models lean towards older phrasing.

## SCOWL notice

> Copyright 2000-2011 by Kevin Atkinson. Permission to use, copy, modify, distribute and sell these word
> lists, the associated scripts, the output created from the scripts, and its documentation for any purpose
> is hereby granted without fee, provided that the above copyright notice appears in all copies and that both
> that copyright notice and this permission notice appear in supporting documentation. Kevin Atkinson makes no
> representations about the suitability of this array for any purpose. It is provided "as is" without express
> or implied warranty.
